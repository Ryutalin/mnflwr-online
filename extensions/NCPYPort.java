import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.player.rotation.RotationHelper;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PostGameTickEvent;
import wtf.opal.event.impl.game.packet.ReceivePacketEvent;
import wtf.opal.event.impl.game.player.movement.PostMoveEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.player.MoveUtility;

import java.lang.reflect.Field;

import static wtf.opal.client.Constants.mc;

/**
 * Y-port / lowhop tuned to NoCheatPlus 3.16 (build ~1144) SurvivalFly.
 *
 * Horizontal (SurvivalFly#bunnyHop), base = 0.221 * 1.3 sprint = 0.2873:
 *   lift-off up to 2.15 * base, next move sheds 66% of the excess ("bunnyslope"),
 *   then 1/160 per move ("bunnyfriction"), new hop on landing ("ediblebunny").
 *
 * Vertical: normal moves stay in the vdistrel window (0.98 * lastY - 0.0834 at the lowest).
 * The pulldown uses MagicAir#oddGravity: when lastY < 0.3126 a move may drop up to
 * 0.2709 below lastY, as long as it stays inside +-0.2292. Only once in a row, because the
 * move after it starts below -0.2292 or changes too little.
 *
 * Low jump: if the peak stays under 1.15 above take-off, NCP sets sfLowJump, which blocks
 * the next bunnyhop until one ground-to-ground move clears it. "Full peak" climbs to 1.155
 * first so no ground tick is needed.
 */
public final class NCPYPort extends Extension {

    private static final double SPRINT_BASE = 0.221 * 1.30000002;
    private static final double JUMP = 0.42;
    private static final double ODD_LAST_MAX = 0.3126;
    private static final double ODD_RANGE = 0.2292;
    private static final double ODD_CHANGE_MIN = 0.0624;
    private static final double ODD_CHANGE_MAX = 0.2709;
    private static final double LOWJUMP_PEAK = 1.155;
    // FrictionAxisVelocity: active horizontal velocity decays by 0.93 per tick
    private static final double VELOCITY_FRICTION = 0.93;

    private static final Field EYE;
    private static final Field EYE_OLD;

    static {
        try {
            EYE = Camera.class.getDeclaredField("eyeHeight");
            EYE_OLD = Camera.class.getDeclaredField("eyeHeightOld");
            EYE.setAccessible(true);
            EYE_OLD.setAccessible(true);
        } catch (final ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private final NumberSetting hopMultiplier = new NumberSetting("Hop multiplier", 2.05, 1.4, 2.14, 0.01);
    private final NumberSetting slope = new NumberSetting("Slope loss", 0.7, 0.66, 1.0, 0.01);
    private final NumberSetting friction = new NumberSetting("Air friction", 0.99, 0.9, 0.9937, 0.0001);
    private final NumberSetting gravity = new NumberSetting("Gravity", 0.082, 0.078, 0.0833, 0.0001);
    // 0 = smallest drop NCP's oddGravity exemption accepts, 1 = largest
    private final NumberSetting pullStrength = new NumberSetting("Pull strength", 1.0, 0.0, 1.0, 0.01);
    private final BooleanSetting fullPeak = new BooleanSetting("Full peak", true);
    private final NumberSetting pauseTicks = new NumberSetting("Setback pause", 5, 0, 20, 1);
    private final BooleanSetting damageBoost = new BooleanSetting("Damage boost", true);
    private final NumberSetting boostScale = new NumberSetting("Boost scale", 0.95, 0.1, 1.0, 0.01)
            .hideIf(() -> !damageBoost.getValue());
    private final BooleanSetting flatCamera = new BooleanSetting("Flat camera", false);

    private double speed;
    private double lastY;
    private double takeoffY;
    private int airTicks;
    private boolean pulled;
    private boolean lowJumped;
    private double boost;
    private int boostTicks;
    private Boolean bob;

    // Written from the network thread
    private volatile boolean setback;
    private volatile double pendingVelocity;

    public NCPYPort() {
        super("NCP YPort", "Y-port / lowhop speed tuned to NoCheatPlus limits", null);
        registerSettings(hopMultiplier, slope, friction, gravity, pullStrength, fullPeak, pauseTicks, damageBoost, boostScale, flatCamera);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        resetHop();
        boost = 0;
        boostTicks = 0;
        setback = false;
        pendingVelocity = 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        restoreBob();
    }

    private void restoreBob() {
        if (bob != null) {
            mc.options.bobView().set(bob);
            bob = null;
        }
    }

    @Subscribe
    private void onTick(final PostGameTickEvent event) {
        if (!flatCamera.getValue()) {
            restoreBob();
            return;
        }
        if (mc.player == null) {
            return;
        }
        if (bob == null) {
            bob = mc.options.bobView().get();
            mc.options.bobView().set(false);
        }
        final double height = mc.player.getY() - takeoffY;
        if (mc.player.onGround() && Math.abs(height) > 0.001) {
            return;
        }
        if (pause > 0 || mc.player.isInWater() || mc.player.onClimbable() || Math.abs(height) > 2.0) {
            return;
        }
        final float eye = mc.player.getEyeHeight();
        final Camera camera = mc.gameRenderer.mainCamera();
        try {
            EYE_OLD.setFloat(camera, (float) (eye - (mc.player.yo - takeoffY)));
            EYE.setFloat(camera, (float) (eye - height));
        } catch (final IllegalAccessException ignored) {
        }
    }

    private void resetHop() {
        speed = base();
        lastY = 0;
        airTicks = 0;
        pulled = false;
        lowJumped = false;
    }

    /** NCP's sprint base, times 1 + 0.2 * (amplifier + 1) for Speed (SurvivalFly#setAllowedhDist). */
    private static double base() {
        double base = SPRINT_BASE;
        if (mc.player != null) {
            final MobEffectInstance effect = mc.player.getEffect(MobEffects.SPEED);
            if (effect != null) {
                base *= 1.0 + 0.2 * (effect.getAmplifier() + 1);
            }
        }
        return base;
    }

    @Subscribe
    private void onReceive(final ReceivePacketEvent event) {
        if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            setback = true;
        } else if (event.getPacket() instanceof final ClientboundSetEntityMotionPacket packet
                && mc.player != null && packet.id() == mc.player.getId()) {
            pendingVelocity = packet.movement().horizontalDistance();
        }
    }

    @Subscribe
    private void onPostMove(final PostMoveEvent event) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        updateBoost();
        if (setback) {
            setback = false;
            pause = pauseTicks.getValue().intValue();
            boost = 0;
            boostTicks = 0;
        }
        if (pause > 0) {
            pause--;
            resetHop();
            return;
        }
        if (mc.player.isInWater() || mc.player.onClimbable()) {
            return;
        }
        final double base = base();
        if (!MoveUtility.isMoving()) {
            speed = base;
            return;
        }
        // The server only grants the sprint multiplier if we're flagged sprinting
        mc.player.setSprinting(true);

        final double y;
        if (mc.player.onGround()) {
            if (lowJumped) {
                // One ground-to-ground move clears NCP's low jump flag
                lowJumped = false;
                speed = base;
                y = 0;
            } else {
                speed = base * hopMultiplier.getValue();
                y = JUMP;
                takeoffY = mc.player.getY();
                pulled = false;
            }
            airTicks = 0;
        } else {
            airTicks++;
            speed = airTicks == 1 ? speed - (speed - base) * slope.getValue() : speed * friction.getValue();
            y = airY(mc.player.getY() - takeoffY);
        }
        speed = Math.max(speed, base * 0.9);
        lastY = y;

        // NCP adds active velocity on top of the allowed distance, so it stacks with the hop
        final double total = speed + (boostTicks > 0 ? boost * boostScale.getValue() : 0);
        final double forward = (down(mc.options.keyUp) ? 1 : 0) - (down(mc.options.keyDown) ? 1 : 0);
        final double strafe = (down(mc.options.keyLeft) ? 1 : 0) - (down(mc.options.keyRight) ? 1 : 0);
        final double yaw = MoveUtility.getDirection(RotationHelper.getClientHandler().getYawOr(mc.player.getYRot()), forward, strafe);
        mc.player.setDeltaMovement(-Math.sin(yaw) * total, y, Math.cos(yaw) * total);
    }

    private int pause;

    private static boolean down(final KeyMapping key) {
        if (mc.gui.screen() == null) {
            return key.isDown();
        }
        final InputConstants.Key bound = InputConstants.getKey(key.saveString());
        return bound.getType() == InputConstants.Type.KEYSYM
                && GLFW.glfwGetKey(mc.getWindow().handle(), bound.getValue()) == GLFW.GLFW_PRESS;
    }

    /** Mirrors NCP's horizontal velocity entry: value = |v_xz|, lasts max(20, 1 + 10v) moves. */
    private void updateBoost() {
        final double incoming = pendingVelocity;
        if (incoming > 0) {
            pendingVelocity = 0;
            if (damageBoost.getValue()) {
                boost = incoming;
                boostTicks = Math.max(20, 1 + (int) Math.round(incoming * 10.0));
                return;
            }
        }
        if (boostTicks > 0) {
            boostTicks--;
            boost *= VELOCITY_FRICTION;
            if (boost <= 0.001) {
                boostTicks = 0;
            }
        }
    }

    private double airY(final double height) {
        final double normal = lastY * 0.98 - gravity.getValue();
        // Normal arc while knockback is active (vertical velocity changes NCP's envelope)
        if (pulled || boostTicks > 0 || lastY <= 0 || lastY >= ODD_LAST_MAX) {
            return normal;
        }
        if (fullPeak.getValue() && height < LOWJUMP_PEAK) {
            // Top up to the low jump threshold with the smallest move NCP still accepts
            return Math.min(normal, Math.max(0.001, LOWJUMP_PEAK - height + 0.001));
        }
        pulled = true;
        if (height < LOWJUMP_PEAK) {
            lowJumped = true;
        }
        // oddGravity band: drop by more than GRAVITY_MIN, at most 2.5 * GRAVITY_MAX + GRAVITY_MIN,
        // and stay above -(2 * GRAVITY_MAX + GRAVITY_MIN)
        final double minY = Math.max(lastY - ODD_CHANGE_MAX, -ODD_RANGE) + 0.0005;
        final double maxY = lastY - ODD_CHANGE_MIN - 0.0005;
        return maxY - (maxY - minY) * pullStrength.getValue();
    }
}

