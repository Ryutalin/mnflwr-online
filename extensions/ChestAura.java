import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.impl.combat.killaura.KillAuraModule;
import wtf.opal.client.feature.module.impl.world.scaffold.ScaffoldModule;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.bool.MultiSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.JoinWorldEvent;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.misc.time.Stopwatch;
import wtf.opal.client.OpalClient;

import java.util.HashSet;
import java.util.Set;

import static wtf.opal.client.Constants.mc;

public final class ChestAura extends Extension {

    private final NumberSetting range = new NumberSetting("Range", " blocks", 4.0, 1.0, 4.5, 0.1);
    private final NumberSetting delay = new NumberSetting("Delay", "ms", 250.0, 0.0, 2000.0, 10.0);
    private final MultiSetting types = new MultiSetting("Containers",
            new BooleanSetting("Chests", true),
            new BooleanSetting("Barrels", true),
            new BooleanSetting("Ender chests", false),
            new BooleanSetting("Shulker boxes", false));
    private final BooleanSetting swing = new BooleanSetting("Swing", true);

    private final Set<BlockPos> opened = new HashSet<>();
    private final Stopwatch openTimer = new Stopwatch();

    public ChestAura() {
        super("Chest Aura", "Opens nearby chests for you.", null);
        registerSettings(range, delay, types, swing);
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        opened.clear();
        openTimer.reset();
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        opened.clear();
    }

    @Subscribe
    private void onJoinWorld(final JoinWorldEvent event) {
        opened.clear();
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
            return;
        }

        final ScaffoldModule scaffold = OpalClient.getInstance().getModuleRepository().getModule(ScaffoldModule.class);
        final KillAuraModule killaura = OpalClient.getInstance().getModuleRepository().getModule(KillAuraModule.class);

        if (scaffold.isEnabled() || killaura.getTargeting().getTarget() != null) return;

        if (!openTimer.hasTimeElapsed(delay.getValue().longValue())) {
            return;
        }

        final BlockPos target = findTarget();
        if (target == null) {
            return;
        }

        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (swing.getValue()) {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }

        markOpened(target);
        openTimer.reset();
    }

    private BlockPos findTarget() {
        final double reach = range.getValue();
        final double reachSq = reach * reach;
        final Vec3 eye = mc.player.getEyePosition();
        final int r = (int) Math.ceil(reach);
        final BlockPos origin = mc.player.blockPosition();

        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (opened.contains(pos)) {
                continue;
            }
            final double dist = Vec3.atCenterOf(pos).distanceToSqr(eye);
            if (dist > reachSq || dist >= bestDist) {
                continue;
            }
            final BlockState state = mc.level.getBlockState(pos);
            if (!isTarget(state) || isOpen(pos, state)) {
                continue;
            }
            best = pos.immutable();
            bestDist = dist;
        }
        return best;
    }

    private boolean isTarget(final BlockState state) {
        final Block block = state.getBlock();
        if (block instanceof EnderChestBlock) {
            return types.getSetting("Ender chests").getValue();
        }
        if (block instanceof ChestBlock) {
            return types.getSetting("Chests").getValue();
        }
        if (block instanceof BarrelBlock) {
            return types.getSetting("Barrels").getValue();
        }
        if (block instanceof ShulkerBoxBlock) {
            return types.getSetting("Shulker boxes").getValue();
        }
        return false;
    }

    private boolean isOpen(final BlockPos pos, final BlockState state) {
        if (state.getBlock() instanceof BarrelBlock) {
            return state.getValue(BarrelBlock.OPEN);
        }

        final BlockEntity entity = mc.level.getBlockEntity(pos);
        if (entity instanceof ShulkerBoxBlockEntity shulker) {
            return shulker.getAnimationStatus() != ShulkerBoxBlockEntity.AnimationStatus.CLOSED;
        }
        return entity instanceof LidBlockEntity lid && lid.getOpenNess(1.0F) > 0.0F;
    }

    private void markOpened(final BlockPos pos) {
        opened.add(pos.immutable());
        final BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            opened.add(pos.relative(ChestBlock.getConnectedDirection(state)).immutable());
        }
    }
}
