import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec2;
import wtf.opal.client.OpalClient;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.player.mouse.MouseHelper;
import wtf.opal.client.feature.helper.impl.player.rotation.RotationHelper;
import wtf.opal.client.feature.helper.impl.player.rotation.model.impl.InstantRotationModel;
import wtf.opal.client.feature.module.impl.movement.flight.FlightModule;
import wtf.opal.client.feature.helper.impl.player.packet.blockage.impl.OutboundNetworkBlockage;
import wtf.opal.client.feature.helper.impl.player.timer.TimerHelper;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.packet.ReceivePacketEvent;
import wtf.opal.event.impl.game.player.movement.PreMoveEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.player.MoveUtility;
import wtf.opal.utility.player.InventoryUtility;
import wtf.opal.utility.player.RotationUtility;
import wtf.opal.utility.player.SlotHelper;

import static wtf.opal.client.Constants.mc;

/**
 * With a pearl or fire charge in the hotbar (pearl first): aim straight down, use it, then run the
 * built-in Flight for "Flight time". Otherwise the Old NCP damage fly, a port of a known working
 * pattern for this server.
 *
 * Stage 0 (optional, "Damage") takes fall damage through 60 pairs of 0.0625 vclips (CraftBukkit only fires
 * PlayerMoveEvent past 1/16 block, so NCP never sees them) and an onGround packet. Then a
 * 0.3999 hop, a boost to base speed x Speed, and flat flight (y motion 0, nudged 1e-14 down
 * each tick) while the speed decays by 1/Decay per tick. A set-back drops back to base speed.
 */
public final class NCPFlight extends Extension {

    private static final double VCLIP = 0.0625;
    private static final int VCLIPS = 60;
    private static final double BASE_SPEED = 0.2873;

    private final NumberSetting speed = new NumberSetting("Speed", 4.2, 3.5, 5.5, 0.05);
    private final NumberSetting decay = new NumberSetting("Decay", 159, 159, 600, 1);
    private final NumberSetting boostTimer = new NumberSetting("Boost timer", 2.0, 1.0, 3.5, 0.05);
    private final NumberSetting boostTicks = new NumberSetting("Boost ticks", 15, 1, 40, 1);
    private final BooleanSetting selfDamage = new BooleanSetting("Damage", true);
    private final BooleanSetting waitForDamage = new BooleanSetting("Wait for damage", false);
    private final BooleanSetting useTimer = new BooleanSetting("Use timer", false);

    // Item mode: pearl or fire charge, then the built-in Flight. Preferred over the damage fly
    private final BooleanSetting useItems = new BooleanSetting("Use pearl/fireball", true);
    private final NumberSetting flightDelay = new NumberSetting("Flight delay", 1, 0, 10, 1)
            .hideIf(() -> !useItems.getValue());
    private final NumberSetting flightTime = new NumberSetting("Flight time", "s", 3, 0.5, 10, 0.5)
            .hideIf(() -> !useItems.getValue());

    private static final float PITCH = 90.0F;
    private static final float ROTATION_TOLERANCE = 2.0F;
    private static final int MAX_AIM_TICKS = 10;

    private enum ItemStage { AIMING, THROWING, DELAY, FLYING }

    private ItemStage itemStage;
    private int itemSlot;
    private int itemTicks;
    private float yaw;

    private volatile boolean damage;
    private volatile boolean setBack;
    private double moveSpeed;
    private int stage;
    private int boostTick;

    public NCPFlight() {
        super("NCP Flight", "Old NCP boost fly with optional self-damage, flat with decaying speed", null);
        registerSettings(useItems, flightDelay, flightTime, selfDamage, speed, decay, boostTimer, boostTicks,
                waitForDamage, useTimer);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        moveSpeed = 0;
        stage = 0;
        boostTick = 0;
        damage = false;
        setBack = false;
        itemStage = null;
        itemTicks = 0;
        if (mc.player != null && useItems.getValue()) {
            int slot = InventoryUtility.findItemInHotbar(Items.ENDER_PEARL);
            if (slot == -1) {
                slot = InventoryUtility.findItemInHotbar(Items.FIRE_CHARGE);
            }
            if (slot != -1) {
                itemSlot = slot;
                yaw = mc.player.getYRot();
                itemStage = ItemStage.AIMING;
            }
        }
    }

    @Override
    public void onDisable() {
        if (itemStage == ItemStage.FLYING) {
            setFlight(false);
        }
        itemStage = null;
        if (mc.player != null) {
            final Vec3 v = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(0, v.y, 0);
        }
        TimerHelper.getInstance().timer = 1F;
        super.onDisable();
    }

    @Subscribe
    private void onPacket(final ReceivePacketEvent event) {
        if (mc.player == null || itemStage != null) {
            return;
        }
        if (event.getPacket() instanceof ClientboundSetEntityMotionPacket packet && packet.id() == mc.player.getId()) {
            damage = true;
            event.setCancelled();
        } else if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            setBack = true;
        }
    }

    @Subscribe
    private void onMove(final PreMoveEvent event) {
        if (mc.player == null || mc.level == null || mc.getConnection() == null || itemStage != null) {
            return;
        }
        if (setBack) {
            setBack = false;
            moveSpeed = baseSpeed();
            boostTick = Integer.MAX_VALUE;
        }

        // No vanilla input acceleration, the strafe below sets the whole horizontal motion
        event.setCancelled();
        double dy = mc.player.getDeltaMovement().y;

        if (!damage && stage == 1) {
            mc.player.setDeltaMovement(0, dy, 0);
            return;
        }
        if (mc.player.horizontalCollision || !MoveUtility.isMoving()) {
            moveSpeed = baseSpeed();
        }

        switch (stage) {
            case 0 -> {
                if (!selfDamage.getValue()) {
                    damage = true;
                    break;
                }
                final double x = mc.player.getX();
                final double y = mc.player.getY();
                final double z = mc.player.getZ();
                for (int i = 0; i < VCLIPS; i++) {
                    send(x, y + VCLIP, z, false);
                    send(x, y, z, false);
                }
                send(x, y, z, true);
                if (!waitForDamage.getValue()) {
                    damage = true;
                }
            }
            case 1 -> moveSpeed = 0.3 * speedMultiplier();
            case 2 -> {
                dy = 0.3999;
                moveSpeed *= 2.149;
            }
            case 3 -> {
                moveSpeed = baseSpeed() * speed.getValue();
                boostTick = 0;
            }
            default -> {
                moveSpeed -= moveSpeed / decay.getValue();
                dy = 0;
                if (!mc.player.onGround()) {
                    mc.player.setPos(mc.player.getX(), mc.player.getY() - 1.0E-14, mc.player.getZ());
                }
            }
        }

        if (stage >= 3) {
            final float normal = useTimer.getValue() ? 1.0766F : 1.0F;
            final float boost = boostTimer.getValue().floatValue();
            final int ticks = boostTicks.getValue().intValue();
            TimerHelper.getInstance().timer = boostTick < ticks && boost > normal
                    ? boost - (boost - normal) * (float) boostTick / (float) ticks
                    : normal;
            if (boostTick < Integer.MAX_VALUE) {
                boostTick++;
            }
        }
        stage++;

        final double s = Math.max(moveSpeed, baseSpeed());
        if (MoveUtility.isMoving()) {
            mc.player.setDeltaMovement(0, dy, 0);
            MoveUtility.setSpeed(s);
        } else {
            mc.player.setDeltaMovement(0, dy, 0);
        }
        mc.player.fallDistance = 0;
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (itemStage == null) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            setEnabled(false);
            return;
        }
        itemTicks++;
        switch (itemStage) {
            case AIMING -> {
                rotate();
                if (RotationUtility.getRotationDifference(RotationUtility.getRotation(), new Vec2(yaw, PITCH)) < ROTATION_TOLERANCE
                        || itemTicks >= MAX_AIM_TICKS) {
                    nextItemStage(ItemStage.THROWING);
                }
            }
            case THROWING -> {
                rotate();
                SlotHelper.setCurrentItem(itemSlot).silence(SlotHelper.Silence.NONE);
                MouseHelper.getRightButton().setPressed();
                nextItemStage(ItemStage.DELAY);
            }
            case DELAY -> {
                if (itemTicks > flightDelay.getValue().intValue()) {
                    setFlight(true);
                    nextItemStage(ItemStage.FLYING);
                }
            }
            case FLYING -> {
                if (itemTicks >= flightTime.getValue() * 20) {
                    setEnabled(false);
                }
            }
        }
    }

    private void nextItemStage(final ItemStage next) {
        itemStage = next;
        itemTicks = 0;
    }

    private void rotate() {
        RotationHelper.getHandler().rotate(new Vec2(yaw, PITCH), InstantRotationModel.INSTANCE);
    }

    private static void setFlight(final boolean enabled) {
        final FlightModule flight = OpalClient.getInstance().getModuleRepository().getModule(FlightModule.class);
        if (flight != null && flight.isEnabled() != enabled) {
            flight.setEnabled(enabled);
        }
    }

    private double speedMultiplier() {
        final var effect = mc.player.getEffect(MobEffects.SPEED);
        return effect == null ? 1.0 : 1.0 + 0.2 * (effect.getAmplifier() + 1);
    }

    private double baseSpeed() {
        return BASE_SPEED * speedMultiplier();
    }

    private static void send(final double x, final double y, final double z, final boolean onGround) {
        OutboundNetworkBlockage.sendPacketDirect(new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, false));
    }
}
