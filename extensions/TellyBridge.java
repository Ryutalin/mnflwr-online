import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.input.MouseHandleInputEvent;
import wtf.opal.event.impl.game.input.MoveInputEvent;
import wtf.opal.event.impl.game.packet.ReceivePacketEvent;
import wtf.opal.event.impl.game.player.interaction.ItemUseEvent;
import wtf.opal.event.impl.game.player.interaction.block.BlockPlacedEvent;
import wtf.opal.event.impl.game.player.movement.PreMovementPacketEvent;
import wtf.opal.event.impl.render.Render3DEvent;
import wtf.opal.event.impl.render.RenderWorldEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.mixin.MinecraftClientAccessor;
import wtf.opal.utility.misc.chat.ChatUtility;
import wtf.opal.utility.player.InventoryUtility;
import wtf.opal.utility.player.PlayerUtility;
import wtf.opal.utility.player.RaycastUtility;
import wtf.opal.utility.render.Color;
import wtf.opal.utility.render.mesh.ShapeMode;

import java.util.ArrayList;
import java.util.List;

import static wtf.opal.client.Constants.mc;

public final class TellyBridge extends Extension {

    private static final float[] YAW_CURVE = {
            91.68f, 98.88f, 78.94f, 37.45f, 1.61f, -21.69f, -33.98f,
            -35.80f, -34.64f, -33.85f, -33.06f, -31.55f, -29.26f, -26.65f,
            -24.19f, -21.07f, -18.84f, -17.06f, -8.87f, 2.61f, 41.94f
    };

    private static final float[] PITCH_CURVE = {
            64.31f, 59.95f, 60.57f, 61.46f, 60.64f, 58.89f, 56.91f,
            56.63f, 58.65f, 61.63f, 64.20f, 66.74f, 68.69f, 70.64f,
            73.01f, 75.37f, 77.46f, 78.56f, 78.90f, 77.22f, 72.25f
    };

    private static final float[] FORWARD_CURVE = {
            1.0f, 1.0f, 0.0f, 0.0f, -1.0f, -1.0f, -1.0f,
            -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f,
            -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, 1.0f
    };

    private static final float[] STRAFE_CURVE = {
            -1.0f, -1.0f, -1.0f, -1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f, -1.0f, -1.0f, -1.0f, -1.0f
    };

    private static final int[] NUDGE = {0, 1, -1, 2, -2};
    private static final double[] OFFSETS = {0.5, 0.25, 0.75, 0.15, 0.85, 0.35, 0.65, 0.05, 0.95};
    private static final Direction[] FACES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP};

    private final NumberSetting zoneSize = new NumberSetting("Zone Size", 0.4, 0.1, 1.0, 0.05);
    private final NumberSetting hoverDelay = new NumberSetting("Hover Delay", "ms", 250, 0, 1000, 25);
    private final NumberSetting godPitch = new NumberSetting("God Pitch", 75.8, 70, 85, 0.1);
    private final NumberSetting turnTime = new NumberSetting("Turn Time", "ms", 110, 40, 300, 5);
    private final BooleanSetting silentPitch = new BooleanSetting("Silent Pitch", true);
    private final BooleanSetting showZone = new BooleanSetting("Show Zone", true);

    private BlockPos zonePos;
    private Direction zoneFace;
    private boolean inZone;
    private long hoverStart;

    private boolean running;
    private boolean god;
    private boolean settled;
    private boolean picked;
    private long startTime;
    private int placed;
    private Direction dir;
    private int baseY;
    private int lane;
    private int startProgress;
    private float forwardYaw;
    private int side;
    private int phase;
    private volatile boolean teleported;

    private float recYaw;
    private float recForward;
    private float recStrafe;
    private float lastForward;
    private float lastStrafe;
    private boolean moveJump;
    private boolean moveSprint;
    private boolean window;

    private boolean firstPending;
    private boolean adaptiveValid;
    private float adaptiveYaw;
    private float adaptivePitch;
    private long adaptiveAt;
    private BlockPos latest;
    private Direction lastFace;

    private BlockHitResult candidate;
    private boolean silent;
    private float silentValue;
    private boolean used;

    private final boolean[] holds = new boolean[6];
    private long takeoverAt;
    private boolean takeoverValid;
    private float takeoverSum;
    private long takeoverLast;

    private boolean rotActive;
    private long rotStart;
    private long rotDuration;
    private float rotStartYaw;
    private float rotStartPitch;
    private float rotTargetYaw;
    private float rotTargetPitch;
    private float scriptYaw;
    private float scriptPitch;
    private int steps;
    private int ticks;

    public TellyBridge() {
        super("Telly Bridge", "Aim at the square on the edge block and hold right click to telly bridge", null);
        registerSettings(zoneSize, hoverDelay, godPitch, turnTime, silentPitch, showZone);
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        clearZone();
        running = false;
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        stop();
        clearZone();
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (mc.player == null || mc.level == null) {
            stop();
            clearZone();
            return;
        }

        if (running) {
            tickRun();
        } else {
            tickIdle();
        }
    }

    private void tickIdle() {
        if (mc.gui.screen() != null || !holdingBlock()) {
            clearZone();
            return;
        }

        updateZone();

        if (zonePos != null && inZone && ready() && mc.options.keyUse.isDown()) {
            start();
        }
    }

    private void tickRun() {
        ticks++;
        trace();
        final String reason;
        if (teleported) {
            reason = "server moved you";
        } else if (mc.gui.screen() != null) {
            reason = "screen opened";
        } else if (!holdingBlock()) {
            reason = "no blocks in hand";
        } else if (!mc.options.keyUse.isDown()) {
            reason = "right click released";
        } else if (mc.player.fallDistance > 7.0 || mc.player.getY() < baseY + 0.5) {
            reason = "fell at phase " + phase + ", y " + Mth.floor(mc.player.getY());
        } else {
            reason = null;
        }

        if (reason != null) {
            stop(reason);
            return;
        }

        used = false;
        silent = false;
        candidate = null;
        applyRotation();
        ((MinecraftClientAccessor) mc).setRightClickDelay(0);

        final float nextYaw;
        final float nextPitch;
        long duration = 50L;

        if (god) {
            if (!picked) {
                final int keys = keySide();
                if (keys != 0) {
                    side = keys;
                }
                if (keys == 0 && System.currentTimeMillis() - startTime < 500L) {
                    window = false;
                    return;
                }
                picked = true;
            }

            final int keys = keySide();
            if (keys != 0 && keys != side) {
                side = keys;
                settled = false;
            }

            if (placed >= 3 && mc.player.onGround()) {
                beginCycle();
                nextYaw = base() + side * YAW_CURVE[19];
                nextPitch = PITCH_CURVE[19];
            } else {
                window = true;
                nextYaw = base();
                nextPitch = godPitch.getValue().floatValue();
                if (Math.abs(Mth.wrapDegrees(nextYaw - mc.player.getYRot())) < 2.0f && Math.abs(nextPitch - mc.player.getXRot()) < 2.0f) {
                    settled = true;
                }
                if (!settled) {
                    duration = turnTime.getValue().longValue();
                }
            }
        } else {
            if (manualInput()) {
                stop("movement key pressed");
                return;
            }

            final int p = phase;
            recYaw = base() + side * YAW_CURVE[p];
            recForward = FORWARD_CURVE[p];
            recStrafe = STRAFE_CURVE[p] * side;
            moveJump = p >= 1 && p <= 19;
            moveSprint = p == 0 || p == 1;
            window = (p + YAW_CURVE.length - 1) % YAW_CURVE.length >= 7;

            final int next = (p + 1) % YAW_CURVE.length;
            nextYaw = base() + side * YAW_CURVE[next];
            nextPitch = PITCH_CURVE[next];
            phase = next;
        }

        if (!god) {
            mc.options.keySprint.setDown(moveSprint);
            if (!moveSprint) {
                mc.player.setSprinting(false);
            }
        }

        if (window) {
            findCandidate();
        }

        if (!god && firstPending) {
            updateAdaptive();
        }

        if (god && rotActive && Math.abs(Mth.wrapDegrees(rotTargetYaw - nextYaw)) < 1.0f && Math.abs(rotTargetPitch - nextPitch) < 1.0f) {
            return;
        }
        setTarget(nextYaw, nextPitch, duration);
    }

    private void trace() {
        final BlockPos feet = BlockPos.containing(mc.player.getX(), mc.player.getY(), mc.player.getZ()).below();
        final String target = candidate == null ? "none" : candidate.getBlockPos().relative(candidate.getDirection()).toShortString() + (used ? " used" : " unused");
        System.out.println(String.format("[Telly] t=%d god=%s phase=%d ground=%s y=%.3f vy=%.3f base=%d feet=%s window=%s placed=%d jump=%s yaw=%.1f pitch=%.1f last=%s",
                ticks, god, phase, mc.player.onGround(), mc.player.getY(), mc.player.getDeltaMovement().y, baseY,
                replaceable(feet) ? "air" : "solid", window, placed, moveJump, mc.player.getYRot(), mc.player.getXRot(), target));
    }

    private void beginCycle() {
        System.out.println("[Telly] t=" + ticks + " begin cycle");
        god = false;
        phase = 19;
        firstPending = true;
        adaptiveValid = false;
        takeoverAt = System.currentTimeMillis() + 125L;
        takeoverValid = false;
        captureHolds();
        recYaw = base();
        recForward = -1.0f;
        recStrafe = -side;
        moveJump = true;
        moveSprint = false;
        window = true;
    }

    private float base() {
        return forwardYaw + 180.0f + side * 45.0f;
    }

    @Subscribe
    private void onRenderWorld(final RenderWorldEvent event) {
        if (!running || mc.player == null) {
            return;
        }

        if (!god && takeover()) {
            stop("mouse moved");
            return;
        }

        applyRotation();
    }

    private void setTarget(final float yaw, final float pitch, final long duration) {
        applyRotation();
        rotStartYaw = mc.player.getYRot();
        rotStartPitch = mc.player.getXRot();

        float targetYaw = yaw;
        float targetPitch = pitch;
        if (!god && window && firstPending && adaptiveValid && System.currentTimeMillis() - adaptiveAt <= 125L) {
            targetYaw = adaptiveYaw;
            targetPitch = adaptivePitch;
        }

        steps++;
        targetYaw += quantum() * NUDGE[steps % NUDGE.length];

        rotTargetYaw = rotStartYaw + Mth.wrapDegrees(targetYaw - rotStartYaw);
        rotTargetPitch = Mth.clamp(targetPitch, -90.0f, 90.0f);
        rotStart = System.currentTimeMillis();
        rotDuration = Math.max(1L, duration);
        rotActive = true;
    }

    private void applyRotation() {
        if (!rotActive || mc.player == null) {
            return;
        }

        final float progress = Mth.clamp((System.currentTimeMillis() - rotStart) / (float) rotDuration, 0.0f, 1.0f);
        final float yaw = rotStartYaw + (rotTargetYaw - rotStartYaw) * progress;
        final float pitch = rotStartPitch + (rotTargetPitch - rotStartPitch) * progress;

        scriptYaw = quantize(rotStartYaw, yaw);
        scriptPitch = Mth.clamp(quantize(rotStartPitch, pitch), -90.0f, 90.0f);
        mc.player.setYRot(scriptYaw);
        mc.player.setXRot(scriptPitch);

        if (progress >= 1.0f) {
            rotActive = false;
        }
    }

    private float quantum() {
        final double sens = mc.options.sensitivity().get() * 0.6 + 0.2;
        return (float) (sens * sens * sens * 8.0 * 0.15);
    }

    private float quantize(final float origin, final float value) {
        final float q = quantum();
        return origin + Math.round((value - origin) / q) * q;
    }

    private boolean takeover() {
        final long now = System.currentTimeMillis();
        if (now < takeoverAt) {
            return false;
        }

        if (!takeoverValid) {
            takeoverValid = true;
            takeoverSum = 0.0f;
            takeoverLast = now;
            return false;
        }

        final float yawInput = Math.abs(Mth.wrapDegrees(mc.player.getYRot() - scriptYaw));
        final float pitchInput = Math.abs(mc.player.getXRot() - scriptPitch);
        final float noise = quantum() * 0.45f;

        final long elapsed = Math.max(0L, now - takeoverLast);
        takeoverLast = now;
        takeoverSum = Math.max(0.0f, takeoverSum - elapsed * 0.045f);
        if (yawInput > noise || pitchInput > noise) {
            takeoverSum += yawInput + pitchInput;
        }

        return takeoverSum >= 25.0f;
    }

    @Subscribe
    private void onMoveInput(final MoveInputEvent event) {
        if (!running || mc.player == null) {
            return;
        }

        event.setSneak(false);

        if (!god) {
            follow(event);
            event.setJump(moveJump);
            return;
        }

        event.setJump(false);

        if (!settled) {
            event.setForward(0.0f);
            event.setSideways(0.0f);
            event.setSneak(true);
            return;
        }

        if (keySide() != 0) {
            return;
        }

        steer(event);
    }

    @Subscribe(priority = -100)
    private void onMoveRecord(final MoveInputEvent event) {
        lastForward = event.getForward();
        lastStrafe = event.getSideways();
    }

    private boolean straightMode() {
        return lastForward != 0.0f && lastStrafe != 0.0f;
    }

    private void follow(final MoveInputEvent event) {
        final double recRad = Math.toRadians(recYaw);
        double wx = recStrafe * Math.cos(recRad) - recForward * Math.sin(recRad);
        double wz = recForward * Math.cos(recRad) + recStrafe * Math.sin(recRad);
        final double recLen = Math.sqrt(wx * wx + wz * wz);
        wx /= recLen;
        wz /= recLen;

        final int dx = dir.getStepX();
        final int dz = dir.getStepZ();
        final int px = -dz;
        final int pz = dx;
        final double error = (mc.player.getX() - (lane + 0.5)) * px + (mc.player.getZ() - (lane + 0.5)) * pz;
        final double push = Mth.clamp(-error * 2.0, -1.0, 1.0);
        wx += px * push;
        wz += pz * push;

        final double rad = Math.toRadians(mc.player.getYRot());
        final double sin = Math.sin(rad);
        final double cos = Math.cos(rad);

        float bestForward = recForward;
        float bestSide = recStrafe;
        double bestScore = -Double.MAX_VALUE;
        for (int f = -1; f <= 1; f++) {
            for (int s = -1; s <= 1; s++) {
                if (f == 0 && s == 0) {
                    continue;
                }
                final double len = Math.sqrt(f * f + s * s);
                final double x = (s * cos - f * sin) / len;
                final double z = (f * cos + s * sin) / len;
                if (x * dx + z * dz < 0.0) {
                    continue;
                }
                final double score = x * wx + z * wz;
                if (score > bestScore) {
                    bestScore = score;
                    bestForward = f;
                    bestSide = s;
                }
            }
        }

        event.setForward(bestForward);
        event.setSideways(bestSide);
    }

    private void steer(final MoveInputEvent event) {
        final float rad = mc.player.getYRot() * Mth.DEG_TO_RAD;
        final float sin = Mth.sin(rad);
        final float cos = Mth.cos(rad);
        final int dx = dir.getStepX();
        final int dz = dir.getStepZ();
        final int px = -dz;
        final int pz = dx;
        final double error = (mc.player.getX() - (lane + 0.5)) * px + (mc.player.getZ() - (lane + 0.5)) * pz;

        float bestForward = 0.0f;
        float bestSide = 0.0f;
        double bestScore = Double.MAX_VALUE;
        for (int f = -1; f <= 1; f++) {
            for (int s = -1; s <= 1; s++) {
                if (f == 0 && s == 0) {
                    continue;
                }
                final double len = Math.sqrt(f * f + s * s);
                final double x = (s * cos - f * sin) / len;
                final double z = (f * cos + s * sin) / len;
                final double ahead = x * dx + z * dz;
                if (ahead < 0.5) {
                    continue;
                }
                final double drift = x * px + z * pz;
                final double score = Math.abs(error + drift * 0.25) + 0.3 * (1.0 - ahead);
                if (score < bestScore) {
                    bestScore = score;
                    bestForward = f;
                    bestSide = s;
                }
            }
        }

        event.setForward(bestForward);
        event.setSideways(bestSide);
    }

    @Subscribe(priority = 1)
    private void onHandleInput(final MouseHandleInputEvent event) {
        if (!running || mc.player == null || mc.level == null) {
            return;
        }

        if (candidate != null && !used) {
            mc.hitResult = candidate;
        }
    }

    @Subscribe
    private void onItemUse(final ItemUseEvent event) {
        if (mc.player == null || mc.level == null) {
            return;
        }

        if (running) {
            if (candidate == null || used || mc.hitResult != candidate) {
                event.setCancelled();
            } else {
                used = true;
            }
        } else if (zonePos != null && inZone) {
            event.setCancelled();
        }
    }

    @Subscribe
    private void onBlockPlaced(final BlockPlacedEvent event) {
        if (!running) {
            return;
        }

        latest = event.getPlacedPos();
        System.out.println("[Telly] t=" + ticks + " placed " + latest.toShortString());
        lastFace = event.getBlockHitResult().getDirection();

        if (god) {
            placed++;
        } else if (firstPending) {
            firstPending = false;
            adaptiveValid = false;
        }
    }

    @Subscribe
    private void onMovementPacket(final PreMovementPacketEvent event) {
        if (running && silent) {
            event.setPitch(silentValue);
        }
    }

    @Subscribe
    private void onReceivePacket(final ReceivePacketEvent event) {
        if (running && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            teleported = true;
        }
    }

    private void findCandidate() {
        final BlockPos feet = BlockPos.containing(mc.player.getX(), mc.player.getY(), mc.player.getZ()).below();
        if (!replaceable(feet)) {
            return;
        }

        final float yaw = mc.player.getYRot();
        final float pitch = mc.player.getXRot();
        final Vec3 eye = mc.player.getEyePosition();

        final BlockHitResult direct = ray(yaw, pitch, eye);
        if (direct != null && available(direct.getBlockPos().relative(direct.getDirection())) && support(direct.getBlockPos())) {
            candidate = direct;
            return;
        }

        if (!silentPitch.getValue()) {
            return;
        }

        final int current = currentY();
        final int strict = strictY();
        final int previous = Mth.floor(mc.player.yo) - 1;
        final int fx = Mth.floor(mc.player.getX());
        final int fz = Mth.floor(mc.player.getZ());
        final List<BlockPos> targets = new ArrayList<>();

        addTarget(targets, new BlockPos(fx, current, fz));
        addTarget(targets, new BlockPos(fx, current, fz).relative(Direction.fromYRot(yaw)));
        addTarget(targets, new BlockPos(fx, strict, fz));
        addTarget(targets, new BlockPos(fx, previous, fz));
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                addTarget(targets, new BlockPos(fx + x, current, fz + z));
                if (strict != current) {
                    addTarget(targets, new BlockPos(fx + x, strict, fz + z));
                }
                if (previous != current && previous != strict) {
                    addTarget(targets, new BlockPos(fx + x, previous, fz + z));
                }
            }
        }
        if (!mc.player.onGround()) {
            final Vec3 motion = mc.player.getDeltaMovement();
            final int mx = Mth.floor(mc.player.getX() + motion.x);
            final int mz = Mth.floor(mc.player.getZ() + motion.z);
            addTarget(targets, new BlockPos(mx, current, mz));
            if (previous != current && previous != strict) {
                addTarget(targets, new BlockPos(mx, previous, mz));
            }
        }

        BlockHitResult best = null;
        float bestPitch = 0.0f;
        double bestScore = Double.MAX_VALUE;

        for (final BlockPos target : targets) {
            if (!available(target)) {
                continue;
            }

            for (final Direction face : FACES) {
                final BlockPos pos = target.relative(face.getOpposite());
                if (!support(pos) || !inReach(pos, eye)) {
                    continue;
                }

                for (final double a : OFFSETS) {
                    for (final double b : OFFSETS) {
                        final float p = pitchTo(eye, faceVec(pos, face, a, b));
                        final BlockHitResult hit = ray(yaw, p, eye);
                        if (hit == null || !hit.getBlockPos().equals(pos) || hit.getDirection() != face) {
                            continue;
                        }

                        double score = Math.abs(Mth.wrapDegrees(p - pitch)) + (Math.abs(a - 0.5) + Math.abs(b - 0.5)) * 2.0;
                        if (face != Direction.UP) {
                            score += 0.35;
                        }
                        if (straightMode() && lastFace != null && lastFace.getAxis().isHorizontal() && face != lastFace) {
                            score += 0.8;
                        }
                        if (score < bestScore) {
                            bestScore = score;
                            best = hit;
                            bestPitch = p;
                        }
                    }
                }
            }
        }

        if (best != null) {
            candidate = best;
            silent = true;
            silentValue = bestPitch;
        }
    }

    private void addTarget(final List<BlockPos> targets, final BlockPos pos) {
        if (oneBelow(pos) && !targets.contains(pos)) {
            targets.add(pos);
        }
    }

    private double refY() {
        final Vec3 motion = mc.player.getDeltaMovement();
        double y = mc.player.getY();
        if (!mc.player.onGround() && motion.y > -0.12 && motion.y <= 0.0) {
            y = Math.max(y, mc.player.yo);
        }
        return y;
    }

    private int currentY() {
        return Mth.floor(refY()) - 1;
    }

    private int strictY() {
        if (!straightMode()) {
            return currentY();
        }
        double y = refY();
        final Vec3 motion = mc.player.getDeltaMovement();
        if (!mc.player.onGround() && motion.y < -0.12) {
            y = mc.player.getY() + motion.y * 0.75;
        }
        return Mth.floor(y) - 1;
    }

    private boolean oneBelow(final BlockPos pos) {
        final int y = pos.getY();
        final int current = currentY();
        if (y == current || y == strictY() || y == Mth.floor(mc.player.yo) - 1) {
            return true;
        }
        final boolean ascending = mc.player.getDeltaMovement().y > 0.0 || mc.player.getY() > mc.player.yo + 1.0E-4;
        return ascending && y == current + 1;
    }

    private boolean straight(final BlockPos pos) {
        final int across = dir.getAxis() == Direction.Axis.X ? pos.getZ() : pos.getX();
        return across == lane && progress(pos) >= startProgress;
    }

    private int progress(final BlockPos pos) {
        return pos.getX() * dir.getStepX() + pos.getZ() * dir.getStepZ();
    }

    private boolean available(final BlockPos pos) {
        return pos.getY() == baseY
                && straight(pos)
                && oneBelow(pos)
                && replaceable(pos)
                && !intersects(pos);
    }

    private boolean intersects(final BlockPos pos) {
        if (new AABB(pos).intersects(mc.player.getBoundingBox())) {
            return true;
        }
        final int px = Mth.floor(mc.player.getX());
        final int py = Mth.floor(mc.player.getY());
        final int pz = Mth.floor(mc.player.getZ());
        return pos.getX() == px && pos.getZ() == pz && (pos.getY() == py || pos.getY() == py + 1);
    }

    private boolean replaceable(final BlockPos pos) {
        return mc.level.getBlockState(pos).canBeReplaced();
    }

    private boolean support(final BlockPos pos) {
        return !replaceable(pos) && !InventoryUtility.isBlockInteractable(mc.level.getBlockState(pos).getBlock());
    }

    private boolean inReach(final BlockPos pos, final Vec3 eye) {
        final double x = Mth.clamp(eye.x, pos.getX(), pos.getX() + 1.0);
        final double y = Mth.clamp(eye.y, pos.getY(), pos.getY() + 1.0);
        final double z = Mth.clamp(eye.z, pos.getZ(), pos.getZ() + 1.0);
        final double range = mc.player.blockInteractionRange();
        return eye.distanceToSqr(x, y, z) <= range * range;
    }

    private BlockHitResult ray(final float yaw, final float pitch, final Vec3 eye) {
        final HitResult hit = RaycastUtility.raycastBlock(mc.player.blockInteractionRange(), false, yaw, pitch, eye);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK || block.getDirection() == Direction.DOWN) {
            return null;
        }
        return block;
    }

    private float pitchTo(final Vec3 eye, final Vec3 point) {
        final double dx = point.x - eye.x;
        final double dy = point.y - eye.y;
        final double dz = point.z - eye.z;
        final double horizontal = Math.sqrt(dx * dx + dz * dz);
        return Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, horizontal)), -89.0f, 89.0f);
    }

    private Vec3 faceVec(final BlockPos pos, final Direction face, final double a, final double b) {
        final double x = pos.getX();
        final double y = pos.getY();
        final double z = pos.getZ();
        return switch (face) {
            case NORTH -> new Vec3(x + a, y + b, z + 0.001);
            case SOUTH -> new Vec3(x + a, y + b, z + 0.999);
            case EAST -> new Vec3(x + 0.999, y + a, z + b);
            case WEST -> new Vec3(x + 0.001, y + a, z + b);
            case DOWN -> new Vec3(x + a, y + 0.001, z + b);
            default -> new Vec3(x + a, y + 0.999, z + b);
        };
    }

    private void updateAdaptive() {
        if (candidate != null && straight(candidate.getBlockPos().relative(candidate.getDirection()))) {
            aimAt(candidate.getLocation());
            return;
        }

        if (latest == null || !straight(latest)) {
            return;
        }

        final BlockPos next = latest.relative(dir);
        if (!straight(next) || !replaceable(next)) {
            return;
        }

        aimAt(faceVec(latest, dir, 0.5, 0.5));
    }

    private void aimAt(final Vec3 point) {
        final Vec3 eye = mc.player.getEyePosition();
        final double dx = point.x - eye.x;
        final double dy = point.y - eye.y;
        final double dz = point.z - eye.z;
        final double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-5 && Math.abs(dy) < 1.0E-5) {
            return;
        }

        adaptiveYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        adaptivePitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, horizontal)), -89.0f, 89.0f);
        adaptiveAt = System.currentTimeMillis();
        adaptiveValid = true;
    }

    private void captureHolds() {
        holds[0] = mc.options.keyUp.isDown();
        holds[1] = mc.options.keyDown.isDown();
        holds[2] = mc.options.keyLeft.isDown();
        holds[3] = mc.options.keyRight.isDown();
        holds[4] = mc.options.keyJump.isDown();
        holds[5] = mc.options.keyShift.isDown();
    }

    private boolean manualInput() {
        final boolean[] down = {
                mc.options.keyUp.isDown(),
                mc.options.keyDown.isDown(),
                mc.options.keyLeft.isDown(),
                mc.options.keyRight.isDown(),
                mc.options.keyJump.isDown(),
                mc.options.keyShift.isDown()
        };

        for (int i = 0; i < down.length; i++) {
            if (!down[i]) {
                holds[i] = false;
            } else if (!holds[i]) {
                return true;
            }
        }
        return false;
    }

    @Subscribe
    private void onRender3D(final Render3DEvent event) {
        if (running || zonePos == null || !showZone.getValue() || mc.player == null) {
            return;
        }

        final double half = zoneSize.getValue() / 2.0;
        final double min = 0.5 - half;
        final double max = 0.5 + half;
        final double y1 = zonePos.getY() + min;
        final double y2 = zonePos.getY() + max;
        final double x1;
        final double x2;
        final double z1;
        final double z2;

        if (zoneFace.getAxis() == Direction.Axis.X) {
            x1 = zonePos.getX() + (zoneFace == Direction.EAST ? 1.002 : -0.002);
            x2 = x1;
            z1 = zonePos.getZ() + min;
            z2 = zonePos.getZ() + max;
        } else {
            z1 = zonePos.getZ() + (zoneFace == Direction.SOUTH ? 1.002 : -0.002);
            z2 = z1;
            x1 = zonePos.getX() + min;
            x2 = zonePos.getX() + max;
        }

        final Color fill;
        final Color line;
        if (!inZone) {
            fill = new Color(255, 255, 255, 45);
            line = new Color(255, 255, 255, 170);
        } else if (ready()) {
            fill = new Color(60, 255, 90, 70);
            line = new Color(60, 255, 90, 230);
        } else {
            fill = new Color(255, 80, 80, 60);
            line = new Color(255, 80, 80, 220);
        }

        event.depthRenderer().sideVertical(x1, y1, z1, x2, y2, z2, fill, line, ShapeMode.Both);
    }

    private void updateZone() {
        final HitResult hit = mc.hitResult;
        if (!mc.player.onGround() || !(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            clearZone();
            return;
        }

        final Direction face = block.getDirection();
        final BlockPos pos = block.getBlockPos();
        if (!face.getAxis().isHorizontal()
                || pos.getY() != mc.player.blockPosition().getY() - 1
                || mc.level.getBlockState(pos).canBeReplaced()
                || !mc.level.getBlockState(pos.relative(face)).canBeReplaced()) {
            clearZone();
            return;
        }

        final Vec3 center = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, 0.0, face.getStepZ() * 0.5);
        final double depth = (center.x - mc.player.getX()) * face.getStepX() + (center.z - mc.player.getZ()) * face.getStepZ();
        final double offset = Math.abs((center.x - mc.player.getX()) * face.getStepZ() + (center.z - mc.player.getZ()) * face.getStepX());
        if (depth < -0.3 || depth > 1.5 || offset > 0.7) {
            clearZone();
            return;
        }

        if (!pos.equals(zonePos) || face != zoneFace) {
            zonePos = pos;
            zoneFace = face;
            hoverStart = 0L;
        }

        final Vec3 loc = block.getLocation();
        final double across = face.getAxis() == Direction.Axis.X ? loc.z - pos.getZ() : loc.x - pos.getX();
        final double height = loc.y - pos.getY();
        final double half = zoneSize.getValue() / 2.0;
        inZone = Math.abs(across - 0.5) <= half && Math.abs(height - 0.5) <= half;

        if (!inZone) {
            hoverStart = 0L;
        } else if (hoverStart == 0L) {
            hoverStart = System.currentTimeMillis();
        }
    }

    private boolean ready() {
        return hoverStart != 0L && System.currentTimeMillis() - hoverStart >= hoverDelay.getValue().longValue();
    }

    private void clearZone() {
        zonePos = null;
        zoneFace = null;
        inZone = false;
        hoverStart = 0L;
    }

    private void start() {
        running = true;
        god = true;
        settled = false;
        picked = false;
        startTime = System.currentTimeMillis();
        placed = 0;
        dir = zoneFace;
        baseY = zonePos.getY();
        lane = dir.getAxis() == Direction.Axis.X ? zonePos.getZ() : zonePos.getX();
        startProgress = progress(zonePos);
        forwardYaw = dir.toYRot();
        side = Mth.wrapDegrees(mc.player.getYRot() - forwardYaw) >= 0.0f ? 1 : -1;
        phase = 19;
        teleported = false;
        moveJump = false;
        moveSprint = false;
        window = false;
        firstPending = false;
        adaptiveValid = false;
        latest = zonePos;
        lastFace = null;
        candidate = null;
        silent = false;
        used = false;
        rotActive = false;
        steps = 0;
        ticks = 0;
        scriptYaw = mc.player.getYRot();
        scriptPitch = mc.player.getXRot();
        takeoverValid = false;
        clearZone();
    }

    private void stop(final String reason) {
        if (running) {
            ChatUtility.print("Telly stopped: " + reason);
            System.out.println("[Telly] t=" + ticks + " stopped: " + reason);
        }
        stop();
    }

    private void stop() {
        if (!running) {
            return;
        }

        running = false;
        god = false;
        rotActive = false;
        candidate = null;
        silent = false;
        window = false;
        mc.options.keySprint.setDown(PlayerUtility.isKeyPressed(mc.options.keySprint));
    }

    private int keySide() {
        if (!mc.options.keyDown.isDown() || mc.options.keyUp.isDown()) {
            return 0;
        }

        final boolean left = mc.options.keyLeft.isDown();
        final boolean right = mc.options.keyRight.isDown();
        if (left == right) {
            return 0;
        }
        return left ? -1 : 1;
    }

    private boolean holdingBlock() {
        return mc.player.getMainHandItem().getItem() instanceof BlockItem;
    }
}
