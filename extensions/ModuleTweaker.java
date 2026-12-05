import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import wtf.opal.client.OpalClient;
import wtf.opal.client.feature.helper.impl.player.rotation.RotationHelper;
import wtf.opal.client.feature.helper.impl.player.rotation.handler.RotationMouseHandler;
import wtf.opal.client.feature.helper.impl.player.rotation.model.IRotationModel;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.LocalDataWatch;
import wtf.opal.client.feature.helper.impl.player.mouse.MouseButton;
import wtf.opal.client.feature.helper.impl.player.mouse.MouseHelper;
import wtf.opal.client.feature.module.Module;
import wtf.opal.client.feature.module.impl.combat.block.BlockModule;
import wtf.opal.client.feature.module.impl.combat.killaura.KillAuraModule;
import wtf.opal.client.feature.module.impl.utility.AntiVoidModule;
import wtf.opal.client.feature.module.impl.utility.inventory.manager.InventoryManagerModule;
import wtf.opal.client.feature.module.impl.world.breaker.BreakerModule;
import wtf.opal.client.feature.module.impl.world.scaffold.ScaffoldModule;
import wtf.opal.client.feature.module.impl.world.scaffold.ScaffoldSettings;
import wtf.opal.client.feature.simulation.SimulatedPlayer;
import wtf.opal.event.impl.game.player.interaction.block.BlockPlacedEvent;
import wtf.opal.utility.player.MoveUtility;
import wtf.opal.client.feature.module.setting.Setting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.bool.MultiSetting;
import wtf.opal.client.feature.module.setting.impl.GroupSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PostGameTickEvent;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.input.MouseHandleInputEvent;
import wtf.opal.event.impl.game.input.PostHandleInputEvent;
import wtf.opal.event.impl.game.packet.ReceivePacketEvent;
import wtf.opal.event.impl.game.player.movement.JumpEvent;
import wtf.opal.event.impl.game.player.movement.PostMoveEvent;
import wtf.opal.event.impl.game.player.movement.PostMovementPacketEvent;
import wtf.opal.event.impl.game.player.movement.PreMoveEvent;
import wtf.opal.event.impl.game.player.movement.PreMovementPacketEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.player.RaytracedRotation;
import wtf.opal.utility.player.SlotHelper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static wtf.opal.client.Constants.mc;

public final class ModuleTweaker extends Extension {

    private final BooleanSetting auraTweaks = new BooleanSetting("Killaura Tweaks", true);
    private final MultiSetting attackOn = new MultiSetting("Allow Attacking On",
            new BooleanSetting("Scaffold", true),
            new BooleanSetting("GUI", false),
            new BooleanSetting("Bednuker", true),
            new BooleanSetting("Using Item", false)
    ).hideIf(() -> !auraTweaks.getValue());

    private final BooleanSetting blockTweaks = new BooleanSetting("Block Tweaks", true);
    private final MultiSetting blockOn = new MultiSetting("Allow Blocking On",
            new BooleanSetting("GUI", false)
    ).hideIf(() -> !blockTweaks.getValue());

    private final BooleanSetting voidTweaks = new BooleanSetting("AntiVoid", true);
    private final MultiSetting voidOptions = new MultiSetting("AntiVoid Options",
            new BooleanSetting("Allow Infinite Retries", true),
            new BooleanSetting("Allow In Air", true),
            new BooleanSetting("Always Flag", false)
    ).hideIf(() -> !voidTweaks.getValue());

    private final BooleanSetting scaffoldTweaks = new BooleanSetting("Scaffold Tweaks", true);
    private final MultiSetting scaffoldOptions = new MultiSetting("Scaffold Options",
            new BooleanSetting("Place On Aura Target", true),
            new BooleanSetting("Allow Multi Place", false),
            new BooleanSetting("Only Tower When Standing Still", false),
            new BooleanSetting("Custom Tower Motion", false),
            new BooleanSetting("NCP Tower", false)
    ).hideIf(() -> !scaffoldTweaks.getValue());
    private final NumberSetting maxPlaces = new NumberSetting("Places Per Tick", 2, 2, 5, 1)
            .hideIf(() -> !scaffoldOption("Allow Multi Place"));
    private final NumberSetting towerMotion = new NumberSetting("Tower Motion", 0.42, 0.1, 1.0, 0.01)
            .hideIf(() -> !scaffoldOption("Custom Tower Motion"));

    private final BooleanSetting invTweaks = new BooleanSetting("Inventory Tweaks", true);
    private final MultiSetting sortOn = new MultiSetting("Allow Sorting On",
            new BooleanSetting("Killaura", false),
            new BooleanSetting("Scaffold", false)
    ).hideIf(() -> !invTweaks.getValue());

    private final GroupSetting auraSettings = new GroupSetting(auraTweaks, attackOn);
    private final GroupSetting blockSettings = new GroupSetting(blockTweaks, blockOn);
    private final GroupSetting voidSettings = new GroupSetting(voidTweaks, voidOptions);
    private final GroupSetting scaffoldSettings = new GroupSetting(scaffoldTweaks, scaffoldOptions, maxPlaces, towerMotion);
    private final GroupSetting invSettings = new GroupSetting(invTweaks, sortOn);

    private Field enabled, breaking, disabled, missTime;
    private Method startAttack, handleInput;
    private Field value, swing, screen, useDelay;
    private Method startUse, blockInput;
    private Field voidSafe, voidBlink, voidCancelled;
    private Method voidIgnore, voidOver;
    private Field blinkSim, voidFall, flagCooldown, flagTime;
    private Method canRecover, findFlag, place;
    private SimulatedPlayer flagSim;
    private Method updateData;
    private Field forward;
    private Vec2 auraTurn;
    private IRotationModel auraModel;

    private boolean scaffoldHidden, breakerHidden;
    private boolean faking, blockWas, swingWas, rightWas;
    private boolean guiUsing;
    private boolean voidArmed;
    private Vec3 placeMotion;
    private boolean towered;
    private int towerAir;
    private double towerRemoval;
    private volatile boolean towerHit;

    public ModuleTweaker() {
        super("Module Tweaker", "Changes how built-in modules behave through reflection", null);
        registerSettings(auraSettings, blockSettings, voidSettings, scaffoldSettings, invSettings);
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        try {
            enabled = field(Module.class, "enabled");
            breaking = field(BreakerModule.class, "breaking");
            disabled = field(MouseButton.class, "disabled");
            missTime = field(Minecraft.class, "missTime");
            startAttack = Minecraft.class.getDeclaredMethod("startAttack");
            startAttack.setAccessible(true);
            handleInput = KillAuraModule.class.getDeclaredMethod("onHandleInput", MouseHandleInputEvent.class);
            handleInput.setAccessible(true);
            value = field(Setting.class, "value");
            swing = field(BlockModule.class, "allowSwingWhileBlocking");
            screen = field(Gui.class, "screen");
            useDelay = field(Minecraft.class, "rightClickDelay");
            startUse = Minecraft.class.getDeclaredMethod("startUseItem");
            startUse.setAccessible(true);
            blockInput = BlockModule.class.getDeclaredMethod("onHandleInput", MouseHandleInputEvent.class);
            blockInput.setAccessible(true);

            voidSafe = field(AntiVoidModule.class, "safe");
            voidBlink = field(AntiVoidModule.class, "blink");
            voidCancelled = field(AntiVoidModule.class, "cancelled");
            voidIgnore = AntiVoidModule.class.getDeclaredMethod("shouldIgnore");
            voidIgnore.setAccessible(true);
            voidOver = AntiVoidModule.class.getDeclaredMethod("isOverVoid", Vec3.class);
            voidOver.setAccessible(true);
            blinkSim = field(voidBlink.getType(), "sim");
            voidFall = field(AntiVoidModule.class, "fallDistance");
            flagCooldown = field(AntiVoidModule.class, "flagCooldown");
            flagTime = field(AntiVoidModule.class, "flagTime");
            canRecover = AntiVoidModule.class.getDeclaredMethod("canRecover");
            canRecover.setAccessible(true);
            findFlag = AntiVoidModule.class.getDeclaredMethod("findFlag", Vec3.class);
            findFlag.setAccessible(true);
            place = AntiVoidModule.class.getDeclaredMethod("place", SimulatedPlayer.class, Vec3.class);
            place.setAccessible(true);
            updateData = ScaffoldModule.class.getDeclaredMethod("updateData");
            updateData.setAccessible(true);
            forward = field(RotationMouseHandler.class, "forward");
        } catch (final ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    protected void onDisable() {
        restore();
        unfake();
        voidArmed = false;
        flagSim = null;
        guiUsing = false;
        super.onDisable();
    }

    @Subscribe(priority = 3)
    private void onTickStart(final PreGameTickEvent event) throws IllegalAccessException {
        restore();
        hide();
    }

    @Subscribe(priority = 2)
    private void onTickAfterAura(final PreGameTickEvent event) throws ReflectiveOperationException {
        restore();
        final RotationMouseHandler handler = RotationHelper.getHandler();
        auraTurn = forward.getBoolean(handler) ? handler.getTargetRotation() : null;
        auraModel = auraTurn == null ? null : handler.getRotationModel();
        if (mc.player == null || mc.gui.screen() == null) {
            guiUsing = false;
            return;
        }
        final boolean block = guiBlock();
        final boolean attack = guiAttack();
        if (block) {
            guiUse();
        }
        if (block || attack) {
            MouseHelper.getInstance().tick();
        }
    }

    @Subscribe
    private void onInputEnd(final PostHandleInputEvent event) {
        unfake();
    }

    @Subscribe
    private void onTickEnd(final PostGameTickEvent event) throws IllegalAccessException {
        restore();
        unfake();
    }

    @Subscribe(priority = 1)
    private void onInput(final MouseHandleInputEvent event) throws IllegalAccessException {
        unfake();
        if (mc.player == null) {
            return;
        }
        final KillAuraModule aura = module(KillAuraModule.class);
        if (!aura.isEnabled() || aura.getTargeting().getTarget() == null) {
            return;
        }
        final BreakerModule breaker = module(BreakerModule.class);
        if (allowed("Bednuker") && breaker.isEnabled() && breaker.isBreaking()) {
            disabled.setBoolean(MouseHelper.getLeftButton(), false);
        }
        if (allowed("Using Item") && mc.player.isUsingItem()) {
            fake();
        }
    }

    @Subscribe
    private void onInputAfterAura(final MouseHandleInputEvent event) throws ReflectiveOperationException {
        if (!faking) {
            return;
        }
        unfake();
        if (MouseHelper.getLeftButton().wasPressed()) {
            startAttack.invoke(mc);
        }
    }

    @Subscribe
    private void onTickAfterScaffold(final PreGameTickEvent event) throws ReflectiveOperationException {
        if (mc.player == null || !scaffoldOption("Place On Aura Target")) {
            return;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        final KillAuraModule aura = module(KillAuraModule.class);
        if (!scaffold.isEnabled() || !aura.isEnabled() || aura.getTargeting().getTarget() == null) {
            return;
        }
        if (scaffold.blockCache == null) {
            updateData.invoke(scaffold);
        }
        if (scaffold.blockCache != null) {
            scaffold.getCurrentMode().updateRotation();
            return;
        }
        if (auraTurn != null && auraModel != null) {
            RotationHelper.getHandler().rotate(auraTurn, auraModel);
        }
    }

    @Subscribe(priority = -1)
    private void onInputAfterScaffold(final MouseHandleInputEvent event) throws ReflectiveOperationException {
        if (mc.player == null || mc.gameMode == null || !scaffoldTweaks.getValue()) {
            return;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        final MouseButton right = MouseHelper.getRightButton();
        if (!scaffold.isEnabled() || scaffold.blockCache == null || !right.isForcePressed()) {
            return;
        }
        final KillAuraModule aura = module(KillAuraModule.class);
        final boolean target = aura.isEnabled() && aura.getTargeting().getTarget() != null;
        final boolean multi = scaffoldOption("Allow Multi Place");
        if (!(target && scaffoldOption("Place On Aura Target")) && !multi) {
            return;
        }
        final InteractionHand hand = blockHand();
        if (hand == null) {
            return;
        }
        final HitResult open = mc.hitResult;
        final int max = multi ? maxPlaces.getValue().intValue() : 1;
        BlockPos last = null;
        int placed = 0;
        for (int i = 0; i < max; i++) {
            if (i > 0) {
                updateData.invoke(scaffold);
            }
            final RaytracedRotation rotation = scaffold.getCurrentRotation();
            if (scaffold.blockCache == null || rotation == null || !(rotation.hitResult() instanceof BlockHitResult hit)) {
                break;
            }
            final BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
            if (pos.equals(last) || !mc.level.getBlockState(pos).canBeReplaced()) {
                break;
            }
            final InteractionResult result = mc.gameMode.useItemOn(mc.player, hand, hit);
            if (!result.consumesAction()) {
                break;
            }
            mc.player.swing(hand);
            last = pos;
            placed++;
        }
        mc.hitResult = open;
        if (placed > 0) {
            right.setDisabled();
        }
    }

    @Subscribe(priority = 1)
    private void onPlaceBefore(final BlockPlacedEvent event) {
        placeMotion = mc.player == null ? null : mc.player.getDeltaMovement();
    }

    @Subscribe(priority = -1)
    private void onPlaceAfter(final BlockPlacedEvent event) {
        final Vec3 before = placeMotion;
        placeMotion = null;
        if (before == null || mc.player == null || !scaffoldTweaks.getValue() || ncpTowering()) {
            return;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        if (!scaffold.isEnabled() || scaffold.getCurrentMode().getEnumValue() != ScaffoldSettings.Mode.VANILLA) {
            return;
        }
        final Vec3 now = mc.player.getDeltaMovement();
        if (now.equals(before)) {
            return;
        }
        if (scaffoldOption("Only Tower When Standing Still") && MoveUtility.isMoving()) {
            mc.player.setDeltaMovement(before);
            return;
        }
        if (scaffoldOption("Custom Tower Motion")) {
            mc.player.setDeltaMovement(now.x, towerMotion.getValue(), now.z);
        }
    }

    private boolean ncpTowering() {
        if (mc.player == null || !scaffoldOption("NCP Tower") || mc.options.keyUse.isDown()) {
            return false;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        return scaffold.isEnabled() && scaffold.getBlockCount() > 0 && !mc.player.isInWater() && !mc.player.isInLava()
                && !mc.player.hasEffect(MobEffects.JUMP_BOOST) && LocalDataWatch.get().ticksSinceTeleport > 60
                && !(scaffoldOption("Only Tower When Standing Still") && MoveUtility.isMoving());
    }

    @Subscribe
    private void onTowerMove(final PostMoveEvent event) {
        if (mc.player == null) {
            return;
        }
        towerAir = mc.player.onGround() ? 0 : towerAir + 1;
        if (towerHit) {
            towerHit = false;
            towered = false;
        }
        if (!ncpTowering()) {
            towered = false;
            return;
        }
        final boolean jump = mc.options.keyJump.isDown();
        final Vec3 now = mc.player.getDeltaMovement();
        if (towered) {
            if (jump && !mc.player.onGround() && !mc.player.verticalCollision) {
                if (towerAir == 1) {
                    mc.player.setDeltaMovement(now.x, now.y - towerRemoval, now.z);
                } else if (towerAir == 2) {
                    final double above = mc.player.getY() - Math.floor(mc.player.getY());
                    final double left = 1.0 - above;
                    if (above > left) {
                        mc.player.setDeltaMovement(now.x, left, now.z);
                    }
                }
            } else {
                towered = false;
            }
        }
        if (!towered && mc.player.onGround() && jump) {
            mc.player.setDeltaMovement(now.x, 0.42F, now.z);
            towerRemoval = 7.5E-4 + Math.random() * 5.0E-4;
            towered = true;
        }
        if (towered) {
            if (!MoveUtility.isMoving()) {
                MoveUtility.setSpeed(0);
            } else if (towerAir <= 1) {
                MoveUtility.setSpeed(MoveUtility.getSwiftnessSpeed(0.2872));
            }
        }
    }

    @Subscribe(priority = -2)
    private void onTowerPlace(final BlockPlacedEvent event) {
        if (!towered || !mc.options.keyJump.isDown() || !ncpTowering()) {
            return;
        }
        final BlockPos pos = event.getPlacedPos();
        final double above = mc.player.getY() - Math.floor(mc.player.getY());
        if (pos.getY() == (int) Math.floor(mc.player.getY()) - 1 && above <= 0.001335979112141672
                && mc.player.getBoundingBox().expandTowards(0, -0.0625, 0).intersects(new AABB(pos))) {
            final Vec3 now = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(now.x, -0.0784000015258789, now.z);
            mc.player.setOnGround(true);
            towerAir = 0;
            towered = false;
        }
    }

    @Subscribe
    private void onTowerJump(final JumpEvent event) {
        if (ncpTowering()) {
            event.setCancelled();
        }
    }

    @Subscribe
    private void onTowerPacket(final ReceivePacketEvent event) {
        if (event.getPacket() instanceof final ClientboundSetEntityMotionPacket packet
                && mc.player != null && packet.id() == mc.player.getId()) {
            towerHit = true;
        }
    }

    @Subscribe(priority = -1)
    private void onTowerGround(final PreMovementPacketEvent event) {
        if (towered && towerAir == 3 && event.getY() % 1.0 == 0.0) {
            event.setOnGround(true);
        }
    }

    @Subscribe(priority = -1)
    private void onInvTick(final PreGameTickEvent event) throws IllegalAccessException {
        if (mc.player == null || !invTweaks.getValue()) {
            return;
        }
        final InventoryManagerModule manager = module(InventoryManagerModule.class);
        final KillAuraModule aura = module(KillAuraModule.class);
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        if (!manager.isEnabled()) {
            return;
        }
        final boolean auraBlocks = aura.isEnabled() && aura.getTargeting().isTargetSelected();
        final boolean scaffoldBlocks = scaffold.isEnabled();
        if (!auraBlocks && !scaffoldBlocks) {
            return;
        }
        if (auraBlocks && !sortOn.getSetting("Killaura").getValue() || scaffoldBlocks && !sortOn.getSetting("Scaffold").getValue()) {
            return;
        }
        try {
            if (auraBlocks) {
                enabled.setBoolean(aura, false);
            }
            if (scaffoldBlocks) {
                enabled.setBoolean(scaffold, false);
            }
            manager.onPreGameTickEvent(event);
        } finally {
            if (auraBlocks) {
                enabled.setBoolean(aura, true);
            }
            if (scaffoldBlocks) {
                enabled.setBoolean(scaffold, true);
            }
        }
    }

    private InteractionHand blockHand() {
        if (SlotHelper.getInstance().getMainHandStack(mc.player).getItem() instanceof BlockItem) {
            return InteractionHand.MAIN_HAND;
        }
        if (mc.player.getOffhandItem().getItem() instanceof BlockItem) {
            return InteractionHand.OFF_HAND;
        }
        return null;
    }

    private boolean scaffoldOption(final String name) {
        return scaffoldTweaks.getValue() && scaffoldOptions.getSetting(name).getValue();
    }

    @Subscribe(priority = 1)
    private void onMotionStart(final PreMovementPacketEvent event) throws ReflectiveOperationException {
        restore();
        hide();
    }

    @Subscribe
    private void onMotionAfter(final PreMovementPacketEvent event) throws IllegalAccessException {
        restore();
        tower();
    }

    private void tower() {
        if (mc.player == null || !scaffoldOption("Custom Tower Motion") || ncpTowering() || !mc.options.keyJump.isDown() || mc.options.keyUse.isDown()) {
            return;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        if (!scaffold.isEnabled() || !scaffold.getSettings().isTowerEnabled() || scaffold.blockCache == null
                || scaffold.getCurrentMode().getEnumValue() != ScaffoldSettings.Mode.VANILLA) {
            return;
        }
        if (scaffoldOption("Only Tower When Standing Still") && MoveUtility.isMoving()) {
            return;
        }
        final Vec3 now = mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(now.x, towerMotion.getValue(), now.z);
    }

    @Subscribe
    private void onMotionEnd(final PostMovementPacketEvent event) throws IllegalAccessException {
        restore();
    }

    private void hide() throws IllegalAccessException {
        if (mc.player == null || !module(KillAuraModule.class).isEnabled()) {
            return;
        }
        final ScaffoldModule scaffold = module(ScaffoldModule.class);
        if (allowed("Scaffold") && scaffold.isEnabled()) {
            enabled.setBoolean(scaffold, false);
            scaffoldHidden = true;
        }
        final BreakerModule breaker = module(BreakerModule.class);
        if (allowed("Bednuker") && breaker.isBreaking()) {
            breaking.setBoolean(breaker, false);
            breakerHidden = true;
        }
    }

    private void restore() {
        try {
            if (scaffoldHidden) {
                enabled.setBoolean(module(ScaffoldModule.class), true);
            }
            if (breakerHidden) {
                breaking.setBoolean(module(BreakerModule.class), true);
            }
        } catch (final IllegalAccessException e) {
            throw new RuntimeException(e);
        } finally {
            scaffoldHidden = false;
            breakerHidden = false;
        }
    }

    private boolean guiAttack() throws ReflectiveOperationException {
        if (!allowed("GUI")) {
            return false;
        }
        final KillAuraModule aura = module(KillAuraModule.class);
        if (!aura.isEnabled()) {
            return false;
        }
        if (aura.getTargeting().getTarget() == null) {
            return true;
        }
        if (allowed("Using Item") && mc.player.isUsingItem()) {
            fake();
        }
        try {
            handleInput.invoke(aura, new MouseHandleInputEvent());
        } finally {
            unfake();
        }
        if (MouseHelper.getLeftButton().wasPressed()) {
            missTime.setInt(mc, 0);
            startAttack.invoke(mc);
        }
        return true;
    }

    private boolean guiBlock() throws ReflectiveOperationException {
        if (!blockTweaks.getValue() || !blockOn.getSetting("GUI").getValue()) {
            return false;
        }
        final BlockModule block = module(BlockModule.class);
        if (!block.isEnabled()) {
            return false;
        }
        final Object open = screen.get(mc.gui);
        screen.set(mc.gui, null);
        try {
            blockInput.invoke(block, new MouseHandleInputEvent());
        } finally {
            screen.set(mc.gui, open);
        }
        if (block.isBlocking()) {
            guiUsing = true;
        }
        return true;
    }

    private void guiUse() throws ReflectiveOperationException {
        final MouseButton right = MouseHelper.getRightButton();
        if (mc.player.isUsingItem()) {
            if (guiUsing && !right.isPressed()) {
                mc.gameMode.releaseUsingItem(mc.player);
                guiUsing = false;
            }
            return;
        }
        guiUsing = false;
        if (right.wasPressed() || right.isPressed() && useDelay.getInt(mc) == 0) {
            startUse.invoke(mc);
            guiUsing = mc.player.isUsingItem();
        }
    }

    private void fake() throws IllegalAccessException {
        final BlockModule block = module(BlockModule.class);
        final BooleanSetting right = block.getRequireKey().getSetting("Right Click");
        if (faking || block.isEnabled() && block.isSwingAllowed() && right.getValue()) {
            return;
        }
        final Object multi = swing.get(block);
        blockWas = block.isEnabled();
        swingWas = (Boolean) value.get(multi);
        rightWas = (Boolean) value.get(right);
        enabled.setBoolean(block, true);
        value.set(multi, true);
        value.set(right, true);
        faking = true;
    }

    private void unfake() {
        if (!faking) {
            return;
        }
        faking = false;
        try {
            final BlockModule block = module(BlockModule.class);
            enabled.setBoolean(block, blockWas);
            value.set(swing.get(block), swingWas);
            value.set(block.getRequireKey().getSetting("Right Click"), rightWas);
        } catch (final IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    @Subscribe(priority = 1)
    private void onFlagMove(final PreMoveEvent event) throws ReflectiveOperationException {
        flagSim = null;
        if (mc.player == null || !voidTweaks.getValue() || !voidOption("Always Flag")) {
            return;
        }
        final AntiVoidModule antiVoid = module(AntiVoidModule.class);
        final Object blink = voidBlink.get(antiVoid);
        if (!antiVoid.isEnabled() || blink == null || flagCooldown.getInt(antiVoid) > 1) {
            return;
        }
        final double fall = ((NumberSetting) voidFall.get(antiVoid)).getValue();
        if (mc.player.fallDistance <= fall + 0.0005 || !(Boolean) canRecover.invoke(antiVoid)) {
            return;
        }
        final SimulatedPlayer sim = (SimulatedPlayer) blinkSim.get(blink);
        final Vec3 target = (Vec3) findFlag.invoke(antiVoid, sim.pos);
        if (target == null) {
            return;
        }
        place.invoke(null, sim, target);
        flagSim = sim;
    }

    @Subscribe(priority = -1)
    private void onFlagAfter(final PreMoveEvent event) throws IllegalAccessException {
        final SimulatedPlayer sim = flagSim;
        flagSim = null;
        if (sim == null || mc.player == null) {
            return;
        }
        final AntiVoidModule antiVoid = module(AntiVoidModule.class);
        if (voidBlink.get(antiVoid) == null && mc.player.position().equals(sim.pos)) {
            flagTime.setLong(antiVoid, System.currentTimeMillis());
        }
    }

    @Subscribe(priority = 1)
    private void onVoidMove(final PreMoveEvent event) throws ReflectiveOperationException {
        if (mc.player == null || mc.level == null || !voidTweaks.getValue()) {
            return;
        }
        final AntiVoidModule antiVoid = module(AntiVoidModule.class);
        if (!antiVoid.isEnabled() || mc.player.onGround()) {
            voidArmed = false;
            return;
        }
        if (voidBlink.get(antiVoid) != null) {
            voidArmed = true;
            return;
        }
        if (antiVoid.isCycleActive() || voidSafe.get(antiVoid) != null || (Boolean) voidIgnore.invoke(antiVoid)) {
            return;
        }
        if (!(Boolean) voidOver.invoke(antiVoid, mc.player.position())) {
            return;
        }
        if (!voidOption(voidArmed ? "Allow Infinite Retries" : "Allow In Air")) {
            return;
        }
        voidSafe.set(antiVoid, mc.player.position());
        voidCancelled.setBoolean(antiVoid, false);
    }

    private boolean allowed(final String name) {
        return auraTweaks.getValue() && attackOn.getSetting(name).getValue();
    }

    private boolean voidOption(final String name) {
        return voidOptions.getSetting(name).getValue();
    }

    private static <T extends Module> T module(final Class<T> type) {
        return OpalClient.getInstance().getModuleRepository().getModule(type);
    }

    private static Field field(final Class<?> owner, final String name) throws NoSuchFieldException {
        final Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}

