import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.BindSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.mode.ModeSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PostGameTickEvent;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.input.MouseHandleInputEvent;
import wtf.opal.event.impl.game.input.MouseUpdateEvent;
import wtf.opal.event.impl.game.input.MoveInputEvent;
import wtf.opal.event.impl.game.input.PostHandleInputEvent;
import wtf.opal.event.impl.render.RenderScreenEvent;
import wtf.opal.event.subscriber.Subscribe;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static wtf.opal.client.Constants.mc;

public final class SpeedTelly extends Extension {

    public enum Turn {
        LEFT("Left"), RIGHT("Right");

        private final String label;

        Turn(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Style {
        SIDE("Side"), CENTER("Center");

        private final String label;

        Style(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final BindSetting holdKey = new BindSetting("Speed Key", GLFW.GLFW_KEY_B);
    private final BindSetting normalKey = new BindSetting("Normal Key", GLFW.GLFW_KEY_M);
    private final BindSetting flatKey = new BindSetting("Flat Key", GLFW.GLFW_KEY_N);
    private final BindSetting gainKey = new BindSetting("Unbraked Key", GLFW.GLFW_KEY_V);
    private final BindSetting missKey = new BindSetting("Queue Miss Key", GLFW.GLFW_KEY_J);
    private final ModeSetting<Turn> turn = new ModeSetting<>("Turn Direction", Turn.LEFT);
    private final ModeSetting<Style> style = new ModeSetting<>("Classic Style", Style.SIDE);
    private final NumberSetting placeTurn = new NumberSetting("Turn While Placing", "%", 94, 0, 100, 1);
    private final BooleanSetting blocks = new BooleanSetting("Blocks Changer", false);

    private boolean sprintForced;

    public SpeedTelly() {
        super("Speed Telly", "Hold a key to run a timed sprint, jump and bridge sequence. Port of Speed Telly Mod by DanielAtias (GPL-3.0-only)", "DanielAtias");
        registerSettings(holdKey, normalKey, flatKey, gainKey, missKey, turn, style, placeTurn, blocks);
    }

    @Override
    public void onEnable() {
        SprintBridge.activate = new Hold(holdKey);
        SprintBridge.normals = new Hold(normalKey);
        SprintBridge.flats = new Hold(flatKey);
        SprintBridge.unbraked = new Hold(gainKey);
        SprintBridge.queueMissKey = new Hold(missKey);
        sync();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        SprintBridge.activate = null;
        if (mc.player != null) SprintBridge.nextInputs(mc);
        SprintBridge.flats = SprintBridge.unbraked = SprintBridge.queueMissKey = SprintBridge.normals = null;
        releaseSprint();
        super.onDisable();
    }

    private void sync() {
        SprintBridge.placeRight = turn.getValue() == Turn.RIGHT;
        SprintBridge.centeredSelected = style.getValue() == Style.CENTER;
        SprintBridge.placementTurnAmount = placeTurn.getValue().intValue();
        if (SprintBridge.changeBlocks != blocks.getValue()) {
            SprintBridge.changeBlocks = blocks.getValue();
            SprintBridge.blockStacks.reset();
        }
    }

    @Subscribe
    private void onPreTick(final PreGameTickEvent event) {
        sync();
        SprintBridge.tickLook();
    }

    @Subscribe
    private void onPostTick(final PostGameTickEvent event) {
        SprintBridge.nextInputs(mc);
        if (!SprintBridge.held()) releaseSprint();
    }

    @Subscribe
    private void onHandleInput(final MouseHandleInputEvent event) {
        if (mc.player == null) return;
        SprintBridge.queueUse(mc);
    }

    @Subscribe
    private void onPostHandleInput(final PostHandleInputEvent event) {
        if (mc.player == null) return;
        SprintBridge.finishUse(mc);
    }

    @Subscribe
    private void onMouse(final MouseUpdateEvent event) {
        if (mc.player == null) return;
        if (SprintBridge.controlsLook()) {
            event.setDeltaX(0);
            event.setDeltaY(0);
        }
    }

    @Subscribe
    private void onRenderScreen(final RenderScreenEvent event) {
        if (mc.player == null) return;
        SprintBridge.frameLook(mc);
    }

    @Subscribe(priority = -10)
    private void onMoveInput(final MoveInputEvent event) {
        if (mc.player == null) return;
        final var o = mc.options;
        final boolean up = SprintBridge.keyState(o.keyUp, event.getForward() > 0);
        final boolean down = SprintBridge.keyState(o.keyDown, event.getForward() < 0);
        final boolean left = SprintBridge.keyState(o.keyLeft, event.getSideways() > 0);
        final boolean right = SprintBridge.keyState(o.keyRight, event.getSideways() < 0);
        event.setForward(up == down ? 0 : up ? 1 : -1);
        event.setSideways(left == right ? 0 : left ? 1 : -1);
        event.setJump(SprintBridge.keyState(o.keyJump, event.isJump()));
        if (SprintBridge.keyState(o.keySprint, false)) {
            o.keySprint.setDown(true);
            sprintForced = true;
        } else {
            releaseSprint();
        }
    }

    private void releaseSprint() {
        if (!sprintForced) return;
        sprintForced = false;
        final InputConstants.Key key = InputConstants.getKey(mc.options.keySprint.saveString());
        mc.options.keySprint.setDown(key.getType() == InputConstants.Type.KEYSYM && key.getValue() != GLFW.GLFW_KEY_UNKNOWN
                && InputConstants.isKeyDown(mc.getWindow(), key.getValue()));
    }

    static Vec3 rot(final float pitch, final float yaw) {
        final float p = pitch * Mth.DEG_TO_RAD, y = -yaw * Mth.DEG_TO_RAD;
        final float cy = Mth.cos(y), sy = Mth.sin(y), cp = Mth.cos(p), sp = Mth.sin(p);
        return new Vec3(sy * cp, -sp, cy * cp);
    }

    static final class Hold {
        private final BindSetting bind;
        private boolean reported;

        Hold(final BindSetting bind) {
            this.bind = bind;
        }

        boolean isDown() {
            if (!bind.isBound() || mc.gui.screen() != null) return false;
            final long window = mc.getWindow().handle();
            return bind.isMouse() ? GLFW.glfwGetMouseButton(window, bind.getKeyCode()) == GLFW.GLFW_PRESS
                    : GLFW.glfwGetKey(window, bind.getKeyCode()) == GLFW.GLFW_PRESS;
        }

        boolean consumeClick() {
            final boolean down = isDown();
            if (!down) {
                reported = false;
                return false;
            }
            if (reported) return false;
            reported = true;
            return true;
        }

        String name() {
            return bind.getKeyName();
        }
    }

    static final class UseClick {
        private static Method startUse, placeState, pick;
        private static String blocker;

        private UseClick() {}

        static String lastBlocker() { return blocker; }

        private static boolean blocked(final String reason) {
            blocker = reason;
            return false;
        }

        static boolean press(final Minecraft client) {
            final KeyMapping use = client.options.keyUse;
            if (client.gui.screen() != null || client.gui.overlay() != null || !client.isWindowActive())
                return blocked("Game window could not accept input");
            if (use.isUnbound()) return blocked("Use Item/Place Block is unbound");
            if (use.isDown()) return blocked("Use Item/Place Block was already held");
            KeyMapping.click(InputConstants.getKey(use.saveString()));
            return true;
        }

        static void update(final Minecraft client) {}

        static void release(final Minecraft client) {}

        static void use(final Minecraft client) {
            try {
                if (startUse == null) {
                    startUse = Minecraft.class.getDeclaredMethod("startUseItem");
                    startUse.setAccessible(true);
                }
                startUse.invoke(client);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static void pick(final Minecraft client) {
            try {
                if (pick == null) {
                    pick = Minecraft.class.getDeclaredMethod("pick", float.class);
                    pick.setAccessible(true);
                }
                pick.invoke(client, 1f);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static BlockState placementState(final BlockItem item, final BlockPlaceContext context) {
            try {
                if (placeState == null) {
                    placeState = BlockItem.class.getDeclaredMethod("getPlacementState", BlockPlaceContext.class);
                    placeState.setAccessible(true);
                }
                return (BlockState) placeState.invoke(item, context);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** One step per movement tick. The platform adapter supplies observations and applies inputs. */
    static final class BridgeCycle {
        public enum Stage {
            IDLE, RUN_UP, RUN_UP_TAKEOFF, RUN_UP_FLIGHT, BRIDGE_TAKEOFF, BRIDGE_FLIGHT,
            PLACING, LANDING, STOPPED
        }

        private BridgeCycle.Stage stage = BridgeCycle.Stage.IDLE;
        private boolean jump;
        private boolean rebound;

        public boolean canFinishOnRelease() {
            return stage == BridgeCycle.Stage.BRIDGE_FLIGHT || stage == BridgeCycle.Stage.PLACING || stage == BridgeCycle.Stage.LANDING
                    || (stage == BridgeCycle.Stage.BRIDGE_TAKEOFF && !rebound);
        }

        public void reset() {
            stage = BridgeCycle.Stage.IDLE;
            jump = false;
            rebound = false;
        }

        public void stop() {
            stage = BridgeCycle.Stage.STOPPED;
            jump = false;
        }

        public void tick(boolean grounded, double verticalVelocity, boolean placedBelow,
                         boolean standingOnPlacement, boolean belowBridge) {
            jump = false;
            rebound = false;
            switch (stage) {
                case IDLE:
                    if (grounded) stage = BridgeCycle.Stage.RUN_UP;
                    break;
                case RUN_UP:
                    if (grounded) tapFor(BridgeCycle.Stage.RUN_UP_TAKEOFF);
                    else stop();
                    break;
                case RUN_UP_TAKEOFF:
                    if (!grounded && verticalVelocity > 0) stage = BridgeCycle.Stage.RUN_UP_FLIGHT;
                    else stop();
                    break;
                case RUN_UP_FLIGHT:
                    if (grounded) tapFor(BridgeCycle.Stage.BRIDGE_TAKEOFF);
                    break;
                case BRIDGE_TAKEOFF:
                    if (!grounded && verticalVelocity > 0) stage = BridgeCycle.Stage.BRIDGE_FLIGHT;
                    else stop();
                    break;
                case BRIDGE_FLIGHT:
                    if (grounded || belowBridge) stop();
                    break;
                case PLACING:
                case LANDING:
                    if (grounded) {
                        if (standingOnPlacement) {
                            tapFor(BridgeCycle.Stage.BRIDGE_TAKEOFF);
                            rebound = true;
                        } else stop();
                    } else if (belowBridge) {
                        stop();
                    } else if (placedBelow) {
                        foundSupport();
                    }
                    break;
                default:
                    break;
            }
        }

        /** A player already on the launch ledge has completed the runway approach. */
        public void approachLedge() {
            if (stage == BridgeCycle.Stage.IDLE) stage = BridgeCycle.Stage.RUN_UP_FLIGHT;
        }

        public void beginPlacement() {
            if (stage == BridgeCycle.Stage.BRIDGE_FLIGHT) stage = BridgeCycle.Stage.PLACING;
        }

        /** A use press can create support before this tick's movement is sampled. */
        public void foundSupport() {
            if (stage == BridgeCycle.Stage.PLACING) stage = BridgeCycle.Stage.LANDING;
        }

        private void tapFor(BridgeCycle.Stage next) {
            jump = true;
            stage = next;
        }

        public BridgeCycle.Stage stage() { return stage; }
        public boolean jump() { return jump; }
        public boolean backward() { return stage == BridgeCycle.Stage.PLACING; }
        public boolean moving() { return stage != BridgeCycle.Stage.IDLE && stage != BridgeCycle.Stage.STOPPED; }
    }

    /** Planned contacts are shared by the input dispatcher and the flat-stroke predictor. */
    static final class ClickCadence {
        private static final int[] RATES = {36, 38, 39};
        private final double[] contacts = new double[32];
        private int head;
        private double spacing;

        public ClickCadence copy() {
            ClickCadence result = new ClickCadence();
            System.arraycopy(contacts, 0, result.contacts, 0, contacts.length);
            result.head = head;
            result.spacing = spacing;
            return result;
        }

        public void start(long sample) {
            start(sample, 0);
        }

        public void start(long sample, int contactsPerTick) {
            spacing = contactsPerTick == 0 ? 0 : TurnPath.SAMPLES_PER_TICK / (double)contactsPerTick;
            head = 0;
            contacts[0] = sample;
            for (int i = 1; i < contacts.length; i++) contacts[i] = contacts[i-1] + interval();
        }

        private double interval() {
            if (spacing > 0) return spacing;
            return 8000.0 / RATES[ThreadLocalRandom.current().nextInt(RATES.length)];
        }

        public long contact(int index) { return (long) Math.ceil(contacts[(head + index) % contacts.length]); }
        public long nextContact() { return contact(0); }

        /** Keep all planned click intervals when moving the opening stroke later. */
        public void shift(long samples) {
            for (int i = 0; i < contacts.length; i++) contacts[i] += samples;
        }

        public void consume() {
            int tail = (head + contacts.length - 1) % contacts.length;
            contacts[head] = contacts[tail] + interval();
            head = (head + 1) % contacts.length;
        }

        public int contactsThrough(long sample) {
            int count = 0;
            while (nextContact() <= sample) { consume(); count++; }
            return count;
        }
    }

    /** Immutable throughout the flat row. A click cannot restart or slow this stroke. */
    static final class FlatLine {
        private final long start;
        private final int duration;
        private final Arc arc;
        private final float fromPitch, toPitch, bias;
        private final long[] contactTimes;
        private final long[] strokeTimes;
        private final float[] contactPitches;
        private final boolean gentleEntry;

        /** A large-radius circle through the endpoints of the stroke in yaw/pitch space. */
        public static final class Arc {
            private final double centerYaw, centerPitch, radiusSquared, rootSign;
            private final float startYaw, startPitch;
            private final boolean bendLate;
            public Arc(float yaw, float pitch, float endYaw, double bend) {
                this(yaw, pitch, endYaw, bend, false);
            }
            public Arc(float yaw, float pitch, float endYaw, double bend, boolean bendLate) {
                startYaw = yaw;
                startPitch = pitch;
                this.bendLate = bendLate;
                double dx=endYaw-yaw, dy=Math.max(8, 86-pitch);
                double chord=Math.hypot(dx,dy);
                double sag=Math.copySign(Math.max(0.08, Math.min(Math.abs(bend), Math.abs(dx)*0.1)), bend);
                double offset=chord*chord/(8*sag)-sag/2;
                centerYaw=yaw+dx/2+dy/chord*offset;
                centerPitch=pitch+dy/2-dx/chord*offset;
                double x=yaw-centerYaw, y=pitch-centerPitch;
                radiusSquared=x*x+y*y;
                rootSign=Math.signum(x);
            }
            public float yaw(float pitch) {
                double y=pitch-centerPitch;
                float yaw = (float)(centerYaw+rootSign*Math.sqrt(Math.max(0,radiusSquared-y*y)));
                if (!bendLate) return yaw;
                // The first five-flat face is far behind the eye. Keep the early
                // part of the stroke inside it, then carry the bend into the turnout.
                double t = Math.max(0, Math.min(1, (pitch - startPitch) / Math.max(8, 86 - startPitch)));
                return startYaw + (float)((yaw - startYaw) * t * t * (3 - 2 * t));
            }
        }

        public FlatLine(long start, int duration, Arc arc, float fromPitch, float toPitch, float bias) {
            this.start = start;
            this.duration = duration;
            this.arc = arc;
            this.fromPitch = fromPitch;
            this.toPitch = toPitch;
            this.bias = bias;
            contactTimes = null;
            strokeTimes = null;
            contactPitches = null;
            gentleEntry = false;
        }

        public FlatLine(Arc arc, long[] times, float[] pitches) {
            this(arc, times, pitches, false);
        }

        public FlatLine(Arc arc, long[] times, float[] pitches, boolean gentleEntry) {
            this(arc, times, times, pitches, gentleEntry);
        }

        /** Contacts retain their poll times; the camera interpolates on the ticks when they are delivered. */
        public static FlatLine queuedOpening(Arc arc, long[] polls, long[] ticks, float[] pitches) {
            return new FlatLine(arc, polls, ticks, pitches, false);
        }

        private FlatLine(Arc arc, long[] polls, long[] times, float[] pitches, boolean gentleEntry) {
            this.arc = arc;
            this.gentleEntry = gentleEntry;
            contactTimes = polls.clone();
            strokeTimes = polls == times ? contactTimes : times.clone();
            contactPitches = pitches.clone();
            start = times[0];
            duration = (int)(times[times.length - 1] - start);
            fromPitch = pitches[0];
            toPitch = pitches[pitches.length - 1];
            bias = 0;
        }

        public float yaw(float pitch) { return arc.yaw(pitch); }

        public boolean hasContactSchedule() { return contactTimes != null; }

        public long firstContact() { return contactTimes[1]; }

        public long lastSample(boolean queued) {
            long end = start + duration;
            return queued && contactTimes != null && strokeTimes == contactTimes
                    ? end + Math.floorMod(-end, (long)TurnPath.SAMPLES_PER_TICK) : end;
        }

        /** Join from the live camera to the first scheduled face on its actual delivery tick. */
        public Entry entry(long from, float pitch, double rate, long nextPoll, boolean queued) {
            long poll = contactTimes == null ? nextPoll : contactTimes[1];
            long end = queued ? poll + Math.floorMod(-poll, (long)TurnPath.SAMPLES_PER_TICK) : poll;
            if (end <= from) return null;
            float at = pitch(queued && contactTimes != null ? queuedSample(end, poll) : poll);
            long after = queued && contactTimes != null ? queuedSample(end + 4, Long.MAX_VALUE) : poll + 4;
            double span = end - from;
            double rise = at - pitch;
            if (rise <= 0) return null;
            double in = Math.max(0, rate * span);
            double out = Math.max(0, (pitch(after) - at) * span / 4);
            double scale = Math.min(1, 3 * rise / Math.max(1e-9, Math.hypot(in, out)));
            return new Entry(from, end, pitch, at, in * scale, out * scale);
        }

        public static final class Entry {
            private final long start, end;
            private final float from, to;
            private final double in, out;

            private Entry(long start, long end, float from, float to, double in, double out) {
                this.start = start;
                this.end = end;
                this.from = from;
                this.to = to;
                this.in = in;
                this.out = out;
            }

            public long end() { return end; }

            public float pitch(long sample) {
                double t = Math.max(0, Math.min(1, (sample - start) / (double)(end - start)));
                double left = 1 - t;
                return (float)(from + (to - from)*t*t*(3 - 2*t) + t*left*(left*in - t*out));
            }
        }

        public boolean contactDue(int index, long sample) {
            return contactTimes == null || index >= 0 && index + 1 < contactTimes.length
                    && sample >= contactTimes[index + 1];
        }

        /** Map a frame to the original stroke. Queued contacts arrive together at the next tick. */
        public long queuedSample(long wallTime, long pressTime) {
            if (strokeTimes != contactTimes) return wallTime;
            long previousWall = start, previousPose = start;
            final int step = TurnPath.SAMPLES_PER_TICK;
            for (int i = 1; i < contactTimes.length; ) {
                long first = contactTimes[i++];
                long boundary = first + Math.floorMod(-first, (long)step);
                long last = first;
                while (i < contactTimes.length && contactTimes[i] <= boundary) last = contactTimes[i++];
                if (wallTime < boundary) {
                    long elapsed = Math.max(0, wallTime - previousWall);
                    return previousPose + elapsed * (first - previousPose) / (boundary - previousWall);
                }
                if (wallTime == boundary) return Math.max(first, Math.min(last, pressTime));
                previousWall = boundary;
                previousPose = last;
            }
            return previousPose;
        }

        public float pitch(long sample) {
            if (contactTimes != null) return openingPitch(sample);
            double t = Math.min(1, Math.max(0, (sample-start) / (double)duration));
            double u = t + bias*t*(1-t);
            // One acceleration and one deceleration across the entire row.
            double progress = u*u*(3-2*u);
            return fromPitch + (float)((toPitch-fromPitch)*progress);
        }

        /** Interpolate along the same arc with a continuous slope through each contact. */
        private float openingPitch(long sample) {
            if (sample <= start) return fromPitch;
            if (sample >= start + duration) return toPitch;
            int i = 0;
            while (sample > strokeTimes[i + 1]) i++;
            double span = strokeTimes[i + 1] - strokeTimes[i];
            double t = (sample - strokeTimes[i]) / span;
            if (gentleEntry && i == 0) {
                // Leave the raised sight with zero velocity and acceleration. Join
                // the first contact with its original position, velocity and curvature.
                double rest = 1 - t;
                t -= t * rest * rest * rest;
            }
            double left = 1 - t;
            return (float)(left * left * (1 + 2*t) * contactPitches[i] + t*t * (3 - 2*t) * contactPitches[i+1]
                    + span * t * left * (left * slope(i) - t * slope(i+1)));
        }

        private double slope(int i) {
            if (i == 0) return 0;
            double a = (double)(contactPitches[i] - contactPitches[i-1]) / (strokeTimes[i] - strokeTimes[i-1]);
            if (i == strokeTimes.length - 1) return a;
            double b = (double)(contactPitches[i+1] - contactPitches[i]) / (strokeTimes[i+1] - strokeTimes[i]);
            return a*b <= 0 ? 0 : 2*a*b/(a+b);
        }

        public float yawSpeed(long sample) { return yaw(pitch(sample))-yaw(pitch(sample-1)); }
    }

    /** The vertical arc across a Classic rebound continues through the horizontal reversal. */
    static final class SpeedPitch {
        private boolean active;
        private long start, end, descent = Long.MAX_VALUE, contact;
        private float lowSight, highSight, placementSight;
        private double remainingDrop, followTime, approachBias;

        public void lift(long start, long end, float from, float to) {
            active = true;
            this.start = start;
            this.end = Math.max(start + 1, end);
            lowSight = from;
            highSight = to;
            remainingDrop = 0;
            approachBias = 0;
            descent = Long.MAX_VALUE;
        }

        /** Reach a single sight without overshooting it. Vary the approach once per turn. */
        public void approach(long start, long by, float from, float target, double bias) {
            lift(start, by, from, target);
            approachBias = bias;
            descent = contact = end;
            placementSight = target;
        }

        /** Approach the ground sight, then keep lowering gently until the turn begins. */
        public void lookTowardGround(long start, long nearGround, float from, float ground, double reserve, double duration) {
            double tail = Math.min(reserve, Math.max(0, ground - from) * .18);
            lift(start, nearGround, from, (float)(ground - tail));
            if (tail == 0) return;
            remainingDrop = tail;
            followTime = Math.max(duration, tail * (end - start) / (2 * (highSight - lowSight)));
        }

        public void settle(long at, long by, float pitch) {
            descent = at;
            contact = Math.max(at + 1, by);
            placementSight = pitch;
        }

        public boolean active() { return active; }
        public void clear() { active = false; }
        public boolean finished(long sample) { return descent != Long.MAX_VALUE && sample >= contact; }

        public float at(long sample) {
            if (sample >= contact && descent == contact) return placementSight;
            float fraction = smooth(sample, start, end);
            fraction += (float)(approachBias * fraction * (1 - fraction));
            float lifted = lowSight + (highSight - lowSight) * fraction;
            if (remainingDrop > 0) {
                if (sample < end) {
                    double t = Math.max(0, (sample - start) / (double)(end - start));
                    lifted += (float)(remainingDrop / followTime * (end - start) * t*t*(t-1));
                } else {
                    double elapsed = sample - end;
                    lifted += (float)(remainingDrop * elapsed / (followTime + elapsed));
                }
            }
            if (sample <= descent) return lifted;
            return lifted + (placementSight - lifted) * smooth(sample, descent, contact);
        }

        private static float smooth(long sample, long from, long to) {
            double t = Math.min(1, Math.max(0, (sample - from) / (double)(to - from)));
            return (float)(t*t*(3 - 2*t));
        }
    }

    /** Overlap adjacent directions as the camera crosses each 45-degree input sector. */
    static final class TurnKeys {
        private int sector;
        private int direction;
        private long due;

        public void begin(long now, boolean toPlacement, double currentAngle) {
            sector = Math.max(0, Math.min(4, (int) Math.round(currentAngle / 45)));
            direction = toPlacement ? 1 : -1;
            schedule(now);
        }

        private void schedule(long now) {
            due = now + ThreadLocalRandom.current().nextInt(400, 801);
        }

        public void update(long now, double angle) {
            while (direction != 0 && sector + direction >= 0 && sector + direction <= 4) {
                double boundary = 45 * (sector + direction * 0.5);
                double beyond = (angle - boundary) * direction;
                // A fast sweep can exhaust a direction's useful angular window before its timer.
                if (beyond < -3 || (now < due && beyond < 3)) break;
                sector += direction;
                schedule(now);
            }
        }

        public boolean forward() { return sector <= 1; }
        public boolean back() { return sector >= 3; }
        public boolean right() { return sector > 0 && sector < 4; }
    }

    /** Integrated angular speed, indexed in 125-microsecond samples at the normal game tick rate. */
    static final class TurnPath {
        public static final int SAMPLES_PER_TICK = 400;
        private long start;
        private int length;
        private double peakTime = 0.65, entrySpeed, pitchBow;
        private float yaw, pitch, yawDistance, pitchDistance;
        private boolean openingReturn;
        private double pitchCrestTime;
        private float pitchCrest;
        private int openingLead;
        private boolean evenSpeed, sweepSpeed;
        private double rampFraction;
        private double forwardBias;
        // 127 packed steps are still directional; 128 is an ambiguous half-turn.
        public static final float MAX_SAMPLED_SWEEP = 178f;
        private double entryYawRate, entryPitchRate, tangentLength;
        // Normalized angular travel at eighths of several visible turns in the reference rush.
        // The camera accelerates later on the way out than on the way back to the bridge.
        private static final double[][] TO_FORWARD = {
            {0,.008,.048,.150,.335,.559,.831,.974,1},
            {0,.016,.059,.173,.351,.573,.805,.935,1},
            {0,.042,.126,.281,.473,.695,.910,.994,1}
        };
        private static final double[][] TO_BLOCKS = {
            {0,.006,.079,.232,.514,.729,.921,.989,1},
            {0,.027,.128,.255,.523,.772,.933,.993,1},
            {0,.040,.149,.389,.617,.823,.960,.998,1}
        };
        private final double[] controls = new double[13];
        private final double[] work = new double[13];
        private boolean sampledStroke, reboundStroke;
        private double jumpFraction, sourceSlope, carriedYawRate, timeBias;
        private double placementCruise, placementRamp;
        private double accelerationSpan, brakingSpan, reversalSpan, sourceAcceleration;

        public void begin(long sample, int duration, float fromYaw, float fromPitch, float toYaw, float toPitch) {
            begin(sample, duration, fromYaw, fromPitch, toYaw, toPitch, 0, 0.65, 0);
        }

        public void begin(long sample, int duration, float fromYaw, float fromPitch, float toYaw, float toPitch,
                          double incomingYawSpeed, double peakTime, double pitchBow) {
            openingReturn = false;
            pitchCrestTime = 0;
            openingLead = 0;
            sampledStroke = reboundStroke = evenSpeed = sweepSpeed = false;
            carriedYawRate = 0;
            reversalSpan = 0;
            timeBias = 0;
            placementCruise = 0;
            forwardBias = 0;
            this.peakTime = peakTime;
            this.pitchBow = pitchBow;
            double rate = Math.max(0, incomingYawSpeed * duration / Math.max(1, Math.abs(toYaw - fromYaw)));
            double area = peakTime / 2 + 0.05 + (0.83 - peakTime) * 0.25 + 0.01125;
            entrySpeed = Math.min(0.3, rate * area / Math.max(0.1, 1 - rate * peakTime / 2));
            start = sample;
            length = Math.max(1, duration);
            yaw = fromYaw;
            pitch = fromPitch;
            yawDistance = toYaw - fromYaw;
            pitchDistance = toPitch - fromPitch;
        }

        /** Round the opener's downward stroke into the return while preserving both angular velocities. */
        public void beginOpeningReturn(long sample, int duration, float fromYaw, float fromPitch,
                                       float toYaw, float toPitch, FlatLine line) {
            beginOpeningReturn(sample, duration, fromYaw, fromPitch, toYaw, toPitch, line, sample);
        }

        public void beginOpeningReturn(long sample, int duration, float fromYaw, float fromPitch,
                                       float toYaw, float toPitch, FlatLine line, long lastStrokeSample) {
            beginOpeningReturn(sample, duration, fromYaw, fromPitch, toYaw, toPitch, line, lastStrokeSample, 0);
        }

        public void beginOpeningReturn(long sample, int duration, float fromYaw, float fromPitch,
                                       float toYaw, float toPitch, FlatLine line, long lastStrokeSample, double peak) {
            begin(sample, duration, fromYaw, fromPitch, toYaw, toPitch);
            if (peak > 0) useSweepSpeed(peak);
            openingReturn = true;
            entryYawRate = line.yawSpeed(lastStrokeSample);
            entryPitchRate = line.pitch(lastStrokeSample) - line.pitch(lastStrokeSample - 1);
            tangentLength = length * 0.65;
            if (entryPitchRate > 0) {
                // Leave room to round the corner before Minecraft's straight-down pitch limit.
                tangentLength = Math.min(tangentLength, (90.0 - fromPitch) / entryPitchRate);
            }
            if (length > 2) {
                // Very short sweeps can visibly accelerate within a single sample. Carry the
                // incoming finite difference across that first sample, then ease to the same deadline.
                double progress = openingProgress(start + 1);
                double tail = tangentWeight(start + 1) - 1;
                if (Math.abs(yawDistance * progress + entryYawRate * tail) > 0.001
                        || Math.abs(pitchDistance * progress + entryPitchRate * tail) > 0.001) {
                    openingLead = 1;
                    tangentLength = Math.max(0, tangentLength - 1);
                }
            }
        }

        private double openingProgress(long sample) {
            double t = Math.max(0, Math.min(1, (sample - start - openingLead) / (double)(length - openingLead)));
            return sweepSpeed ? sweepProgress(t) : t*t*t*(10 + t*(6*t - 15));
        }

        private double tangentWeight(long sample) {
            if (sample <= start) return 0;
            double elapsed = sample - start - openingLead;
            double lead = openingLead == 0 ? 0 : 1 - openingProgress(sample);
            if (elapsed <= 0 || elapsed >= tangentLength) return lead;
            double t = elapsed / tangentLength, left = 1 - t;
            return lead + elapsed * left*left*left * (1 + 3*t);
        }

        public float yawAt(long sample) {
            if (!openingReturn) {
                long yawSample = sample;
                if (pitchCrestTime > 0 && sample > start && sample < start + length) {
                    // Keep the first steering step. Bring the row into view before
                    // pitch drops, then meet the original pose and speed at contact.
                    double t = (sample - start) / (double)length;
                    double u = Math.max(0, (3*t - 1) / 2);
                    double bend = u*(1-u);
                    yawSample += Math.round(2.58 * length * bend*bend);
                }
                double progress = progress(yawSample);
                float value = yaw(progress);
                if (carriedYawRate == 0 || sample <= start) return value;
                double elapsed = sample - start;
                if (reversalSpan > 0) {
                    // Brake the outgoing sweep once. The inward stroke picks up the
                    // resulting heading and arrives at the original block face.
                    double u = Math.min(1, elapsed / reversalSpan);
                    double offset = carriedYawRate * reversalSpan * (u - u*u*u * (1 - .5*u));
                    return value + (float)(offset * (1 - progress));
                }
                double t = Math.min(1, elapsed / (SAMPLES_PER_TICK * .4));
                double left = 1 - t;
                return value + (float)(carriedYawRate * elapsed * left*left*left * (1 + 3*t));
            }
            return yaw(openingProgress(sample)) + (float)(entryYawRate * tangentWeight(sample));
        }

        /** Sight above a repeated opening flat, keeping a continuous pitch velocity through the sight. */
        public void passThroughPitch(double fraction, float sight) {
            pitchCrestTime = fraction;
            pitchCrest = sight;
        }

        public float pitchAt(long sample) {
            if (pitchCrestTime > 0) {
                double t = Math.max(0, Math.min(1, (sample - start) / (double)length));
                double front = pitchCrest - pitch, back = pitch + pitchDistance - pitchCrest;
                double a = front / pitchCrestTime, b = back / (1 - pitchCrestTime);
                double tangent = a*b > 0 ? 2*a*b / (a+b) : 0;
                if (t <= pitchCrestTime)
                    return pitch + (float)smoothSegment(t / pitchCrestTime, front, 0, tangent * pitchCrestTime);
                return pitchCrest + (float)smoothSegment((t - pitchCrestTime) / (1 - pitchCrestTime),
                        back, tangent * (1 - pitchCrestTime), 0);
            }
            if (!openingReturn) return pitch(progress(sample));
            return pitch(openingProgress(sample)) + (float)(entryPitchRate * tangentWeight(sample));
        }

        public void clear() { length = 0; }
        public void useEvenSpeed() { useEvenSpeed(0.22); }
        public void useEvenSpeed(double rampFraction) {
            sweepSpeed = false;
            this.rampFraction = rampFraction;
            evenSpeed = true;
        }
        /** Integrate a single rise and fall in angular velocity, with the peak at this fraction of the turn. */
        public void useSweepSpeed(double peak) {
            peakTime = Math.max(.1, Math.min(.9, peak));
            sweepSpeed = true;
            evenSpeed = false;
        }

        /** Blend two observed sweeps once, then interpolate monotonically at render time. */
        public void useReferenceStroke(boolean toBlocks, double mix) {
            useReferenceStroke(toBlocks, mix, true);
        }

        public void useReferenceStroke(boolean toBlocks, double mix, boolean evenEntry) {
            double[][] family = toBlocks ? TO_BLOCKS : TO_FORWARD;
            mix = Math.max(0, Math.min(2, mix));
            // A three-tick turn needs appreciable travel on both outer samples.
            // Keep the sampled sweep's variation and round both ends of the cruise.
            placementCruise = toBlocks ? (evenEntry ? .80 : .68) : 0;
            placementRamp = .075 + .015 * mix;
            int first = Math.min(1, (int)mix);
            for (int i = 0; i < family[first].length; i++) {
                double position = family[first][i] + (mix - first) * (family[first + 1][i] - family[first][i]);
                if (toBlocks && evenEntry) {
                    position = .55 * position + .45 * i / (family[first].length - 1);
                }
                controls[i + 2] = position;
            }
            // Repeated endpoints give this single Bézier zero velocity and acceleration
            // at rest. Ordered control points preserve the measured sweep direction.
            controls[0] = controls[1] = 0;
            controls[11] = controls[12] = 1;
            sampledStroke = true;
        }

        public void carryYawRate(double degreesPerSample) { carriedYawRate = degreesPerSample; }
        public void roundReversal(double rate, double remainingYaw) {
            if (rate * remainingYaw <= 0 || rate * yawDistance >= 0) return;
            carriedYawRate = rate;
            reversalSpan = Math.min(SAMPLES_PER_TICK, 2 * remainingYaw / rate);
        }
        public void setTimeBias(double bias) { timeBias = bias; }

        /** Continue an existing turn in the same direction, preserving its starting angular speed. */
        public void continueReferenceStroke(double degreesPerSample) {
            continueReferenceStroke(degreesPerSample, 0);
        }

        public void continueReferenceStroke(double degreesPerSample, double degreesPerSampleSquared) {
            if (!sampledStroke || yawDistance == 0) return;
            int degree = controls.length - 1;
            double tangent = Math.max(0, Math.min(1, degreesPerSample * length / yawDistance));
            double acceleration = Math.max(0, Math.min(2, degreesPerSampleSquared * length * length / yawDistance));
            controls[1] = tangent / degree;
            double step = controls[1] + acceleration / (degree * (degree - 1));
            controls[2] = controls[1] + step;
            // Preserve the arriving speed until the rising reference curve overtakes it.
            for (int i = 3; i < controls.length; i++) {
                controls[i] = Math.max(controls[i], controls[i-1] + (i <= degree / 2 ? step : 0));
            }
        }
        /** A grounded sprint rebound needs a forward component at the next physics sample. */
        public void useReboundStroke(double atJump) {
            useReboundStroke(atJump, 0);
        }

        public void useReboundStroke(double atJump, double incomingRate) {
            useReboundStroke(atJump, incomingRate, 1);
        }

        public void useReboundStroke(double atJump, double incomingRate, double strokeMix) {
            useReboundStroke(atJump, incomingRate, 0, strokeMix);
        }

        public void useReboundStroke(double atJump, double incomingRate, double incomingAcceleration, double strokeMix) {
            jumpFraction = atJump;
            sourceSlope = Math.min(.5 * atJump, Math.max(0, incomingRate * .5));
            // The impulse is halfway through this path. Convert the derivatives
            // to that half's local time and keep the ramp monotone.
            sourceAcceleration = Math.min(atJump, Math.max(0, incomingAcceleration * .25));
            accelerationSpan = .30 + .065 * strokeMix;
            brakingSpan = .22 - .030 * strokeMix;
            reboundStroke = true;
        }

        // Integral of a smooth velocity ramp, followed by a cruise and a smooth brake.
        // The area fixes the heading at the sprint impulse regardless of the stroke timing.
        private double beforeImpulse(double t, double endSpeed) {
            // Integrate the initial acceleration as well as the incoming speed,
            // then subtract its area so the takeoff heading is still exact.
            double curvatureArea = sourceAcceleration * accelerationSpan * accelerationSpan / 12;
            double peak = (jumpFraction - curvatureArea - .5 * (accelerationSpan * sourceSlope + brakingSpan * endSpeed))
                    / (1 - .5 * (accelerationSpan + brakingSpan));
            if (t < accelerationSpan) {
                double u = t / accelerationSpan;
                return sourceSlope * t + (peak - sourceSlope) * accelerationSpan * u*u*u * (1 - .5*u)
                        + curvatureArea * u*u * (6 - 8*u + 3*u*u);
            }
            if (t > 1 - brakingSpan) {
                double u = (1 - t) / brakingSpan;
                return jumpFraction - endSpeed * (1 - t) - (peak - endSpeed) * brakingSpan * u*u*u * (1 - .5*u);
            }
            return peak * t - .5 * accelerationSpan * (peak - sourceSlope) + curvatureArea;
        }

        private static double smoothSegment(double t, double distance, double v0, double v1) {
            double u = 1 - t;
            return distance*t*t*t*(10 + t*(6*t - 15))
                    + v0*t*u*u*u*(1+3*t) - v1*u*t*t*t*(1+3*u);
        }

        private double strokePosition(double t) {
            if (t <= 0 || t >= 1) return t;
            System.arraycopy(controls, 0, work, 0, controls.length);
            for (int n = work.length - 1; n > 0; n--)
                for (int i = 0; i < n; i++) work[i] += (work[i+1] - work[i]) * t;
            return work[0];
        }

        private double sweepProgress(double t) {
            if (t <= 0 || t >= 1) return t;
            if (t <= peakTime) return t - peakTime / Math.PI * Math.sin(Math.PI * t / peakTime);
            double tail = 1 - peakTime;
            return t + tail / Math.PI * Math.sin(Math.PI * (t - peakTime) / tail);
        }

        public void carryForwardIntoEntry() {
            forwardBias = .85;
        }
        public boolean active() { return length != 0; }
        public boolean finished(long sample) { return sample >= start + length; }

        /** Limit an already unwrapped signed sweep so a spectator can infer its direction from the endpoints. */
        public static float boundedHeading(float from, float to) {
            return from + Math.max(-MAX_SAMPLED_SWEEP, Math.min(MAX_SAMPLED_SWEEP, to - from));
        }
        public float yaw(double progress) { return yaw + (float) (yawDistance * progress); }

        /** Round the end of the opening turn into the existing downward stroke. */
        public float openingCornerPitch(long sample, float base, double radius, double entryRate) {
            if (radius <= 0 || Math.abs(yawDistance) < 5 * radius || sample < start || sample >= start + length) return base;
            if (entryRate <= 0) return base;
            // Blend by elapsed time. Using the last few degrees of yaw compressed this
            // bend into one frame on a fast turn. The correction starts at rest and
            // arrives at the raised sight with the downward stroke's angular velocity.
            double span = Math.min(Math.min(1.6 * SAMPLES_PER_TICK, .45 * length), 8 * radius / entryRate);
            double remaining = start + length - sample;
            if (remaining >= span) return base;
            double t = 1 - remaining / span;
            return (float)(base - entryRate * remaining * t*t*t);
        }
        public float pitch(double progress) { return pitch + (float) (pitchDistance * (progress + pitchBow * progress * (1 - progress))); }

        public double progress(long sample) {
            double t = Math.max(0, Math.min(1, (sample - start) / (double) length));
            if (reboundStroke) {
                double tail = 1 - jumpFraction, atImpulse = 2.1 * tail;
                return t <= .5 ? beforeImpulse(2*t, atImpulse)
                        : jumpFraction + smoothSegment(2*t - 1, tail, atImpulse, 0);
            }
            if (sampledStroke) {
                t -= timeBias * t * (1 - t);
                double reference = strokePosition(t);
                return placementCruise == 0 ? reference
                        : reference + placementCruise * (rampedTravel(t, placementRamp) - reference);
            }
            if (sweepSpeed) return sweepProgress(t);
            if (evenSpeed) {
                t -= forwardBias * t * (1 - t);
                return rampedTravel(t, rampFraction);
            }
            // Integral of a piecewise-linear speed envelope. Peak to quarter speed takes 8% of the sweep.
            final double peak = peakTime, brakeEnd = peak + 0.08, finalBrake = 0.91;
            final double rampArea = (1 + entrySpeed) * peak / 2, brakeArea = (brakeEnd - peak) * 0.625;
            final double coastArea = (finalBrake - brakeEnd) * 0.25;
            final double total = rampArea + brakeArea + coastArea + (1 - finalBrake) * 0.125;
            if (t <= peak) return (entrySpeed * t + (1 - entrySpeed) * t * t / (2 * peak)) / total;
            if (t <= brakeEnd) {
                double dt = t - peak;
                return (rampArea + dt - 0.375 * dt * dt / (brakeEnd - peak)) / total;
            }
            if (t <= finalBrake) return (rampArea + brakeArea + 0.25 * (t - brakeEnd)) / total;
            double left = 1 - t;
            return 1 - 0.125 * left * left / ((1 - finalBrake) * total);
        }

        private static double rampedTravel(double t, double ramp) {
            double area = 1 - ramp;
            double edge = Math.min(t, 1 - t);
            if (edge < ramp) {
                double distance = (edge - ramp / Math.PI * Math.sin(Math.PI * edge / ramp)) / (2 * area);
                return t < .5 ? distance : 1 - distance;
            }
            return (t - ramp / 2) / area;
        }
    }

    /** Select the next hotbar slot using the same local selection as the scroll wheel. */
    static final class BlockStackCycle {
        private int slot = -1;
        private int switchAt, visitLeft;
        private final Item[] items = new Item[Inventory.getSelectionSize()];
        private final int[] remaining = new int[items.length];
        private final long[] lastUse = new long[items.length];

        void reset() {
            slot = -1;
            Arrays.fill(items, null);
            Arrays.fill(lastUse, -100);
        }

        void placed(Inventory inventory, long tick, boolean creative) {
            int selected = inventory.getSelectedSlot();
            if (slot == selected && visitLeft > 0) visitLeft--;
            if (!creative) remaining[selected] = Math.max(0, remaining[selected] - 1);
            lastUse[selected] = tick;
            update(inventory, tick);
        }

        boolean update(Inventory inventory, long tick) {
            int selected = inventory.getSelectedSlot();
            for (int i = 0; i < items.length; i++) {
                ItemStack observed = inventory.getItem(i);
                // Between inventory acknowledgements the client can briefly show a
                // count from before the last use. Keep our own count of confirmed
                // placements. An idle slot can resync after a pickup or refill.
                boolean idle = tick - lastUse[i] > 20;
                if ((!observed.isEmpty() && observed.getItem() != items[i]) || idle) {
                    if (i == slot && observed.getItem() != items[i]) slot = -1;
                    items[i] = observed.getItem();
                    remaining[i] = observed.getCount();
                } else {
                    remaining[i] = Math.min(remaining[i], observed.getCount());
                }
            }
            ItemStack stack = inventory.getItem(selected);
            if (!stack.isEmpty()) {
                if (!(stack.getItem() instanceof BlockItem)) {
                    slot = -1;
                    return false;
                }
                if (selected != slot) track(selected);
                if (remaining[selected] > switchAt && visitLeft > 0) return true;
            }
            for (int offset = 1; offset < items.length; offset++) {
                int next = (selected + offset) % items.length;
                if (remaining[next] > 0 && items[next] instanceof BlockItem) {
                    inventory.setSelectedSlot(next);
                    track(next);
                    return true;
                }
            }
            return remaining[selected] > 0;
        }

        private void track(int selected) {
            slot = selected;
            int count = remaining[selected];
            // Consume small remnants on this visit so every stack can eventually finish.
            switchAt = count <= 4 ? 0 : (int)Math.round(count * ThreadLocalRandom.current().nextDouble(.40, .60));
            visitLeft = count - switchAt;
        }
    }

    /** Pitch-only targeting along the placement heading. The actual use still uses the vanilla crosshair. */
    static record BridgeAim(BlockPos ledge, Direction outward, Vec3 back) {
        // Three blocks of travel plus half of the last block, measured from the takeoff center.
        static final double CLASSIC_FRONT_EDGE = 3.5;
        private static final double[] SIDE_HEIGHTS = {0.55, 0.85, 0.25, 0.96};
        private static final double[] TOP_DEPTHS = {0.5, 0.15, 0.85, 0.03, 0.97};

        record Face(BlockPos anchor, Direction side) {
            BlockPos destination() { return anchor.relative(side); }

            boolean matches(BlockHitResult hit) {
                return hit != null && hit.getType() == HitResult.Type.BLOCK
                        && anchor.equals(hit.getBlockPos()) && hit.getDirection() == side;
            }
        }

        Face flatFace(int index) { return new Face(ledge.relative(outward, index), outward); }

        // Two supports below a level row of three, rising one block over the jump.
        Face flatSpeedFace(int index) {
            BlockPos first = ledge.relative(outward);
            BlockPos second = first.relative(outward);
            return switch (index) {
                case 0 -> new Face(ledge, outward);
                case 1 -> new Face(first, Direction.UP);
                case 2 -> new Face(first, outward);
                case 3 -> new Face(second, Direction.UP);
                case 4 -> new Face(second.above(), outward);
                default -> throw new IllegalArgumentException("Flat speed placement index " + index);
            };
        }

        // Five blocks observed on a normal speed, relative to the takeoff ledge.
        Face speedFace(int index) {
            BlockPos first = ledge.relative(outward);
            return switch (index) {
                case 0 -> new Face(ledge, outward);
                case 1 -> new Face(first, Direction.UP);
                case 2 -> new Face(first.above(), outward);
                case 3 -> new Face(first.above().relative(outward), outward);
                case 4 -> new Face(first.above().relative(outward), Direction.UP);
                default -> throw new IllegalArgumentException("Speed placement index " + index);
            };
        }

        boolean needsCenterBlock(Set<BlockPos> placed) {
            if (placed.size() != 4) return false;
            for (int i = 0; i < 4; i++) {
                if (!placed.contains(speedFace(i).destination())) return false;
            }
            return true;
        }

        float pitch(ClientLevel world, LocalPlayer player, Face target, Vec3 heading, double preferred) {
            return pitch(world, player, target, heading, preferred, Float.NaN);
        }

        float pitch(ClientLevel world, LocalPlayer player, Face target, Vec3 heading, double preferred, float currentPitch) {
            return pitch(world, player, player.getEyePosition(), target, heading, preferred, currentPitch);
        }

        float pitch(ClientLevel world, LocalPlayer player, Vec3 eye, Face target, Vec3 heading, double preferred, float currentPitch) {
            float closest = Float.NaN;
            Vec3 outer = Vec3.atCenterOf(target.anchor()).add(outward.getUnitVec3().scale(0.5));
            double reach = player.blockInteractionRange();
            boolean top = target.side() == Direction.UP;
            double[] fractions = top ? TOP_DEPTHS : SIDE_HEIGHTS;
            for (int index = -1; index < fractions.length; index++) {
                double fraction = index < 0 ? preferred : fractions[index];
                Vec3 point = top ? outer.subtract(outward.getUnitVec3().scale(fraction)) : outer;
                double run = outward.getAxis() == Direction.Axis.X ? (point.x - eye.x) / heading.x : (point.z - eye.z) / heading.z;
                if (!(run > 0 && run < reach)) continue;
                double rise = target.anchor().getY() + (top ? 1 : fraction) - eye.y;
                Vec3 ray = heading.scale(run).add(0, rise, 0);
                if (ray.lengthSqr() > reach * reach) continue;
                BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(ray.normalize().scale(reach)),
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                if (target.matches(hit)) {
                    float pitch = (float) Math.toDegrees(Math.atan2(-rise, run));
                    if (!Float.isFinite(currentPitch)) return pitch;
                    if (!Float.isFinite(closest) || Math.abs(pitch-currentPitch) < Math.abs(closest-currentPitch)) closest = pitch;
                }
            }
            return closest;
        }
    }

    /** Plan a rebound in row coordinates. Positive sideways is the mirrored turnout direction. */
    static final class ClassicRebound {
        record Launch(double yaw, boolean diagonal, boolean firstAirDiagonal, boolean thirdAirBack, boolean secondAirSide) {}

        static boolean needsStraightInput(double projectedSide) {
            // On this side the usual placement diagonal carries the feet away from
            // the next attachment face. S retains the forward component of the jump.
            return projectedSide < -.06;
        }

        static double centerAngle(double side) {
            return Math.clamp(Math.toDegrees(Math.atan2(side, 2.1)), -10, 10);
        }

        static Launch choose(double along, double side, double alongSpeed, double sideSpeed,
                             double maxYaw, double tail, double sideTarget, double lead, double preferredYaw, double inset, boolean centered) {
            double bestCost = Double.POSITIVE_INFINITY;
            Launch best = new Launch(0, false, false, false, false);
            // Shortening the sweep is feasible once the runner can sight diagonally
            // across the row. Until then, favor steering toward that side at takeoff.
            double angleWeight = centered ? .001 : .004 + .037 * Math.clamp((side - .23) / .18, 0, 1);
            for (int keys = 0; keys < 16; keys++) {
                boolean diagonal = (keys & 1) != 0;
                boolean airDiagonal = (keys & 2) != 0;
                boolean thirdBack = (keys & 4) != 0;
                boolean secondSide = (keys & 8) != 0;
                for (double yaw = maxYaw; yaw >= Math.min(-34, maxYaw - 6); yaw -= 1.5) {
                    double cost = score(along, side, alongSpeed, sideSpeed, yaw, tail,
                            diagonal, airDiagonal, thirdBack, secondSide, sideTarget, lead, inset, centered);
                    cost += angleWeight * Math.abs(yaw - preferredYaw);
                    if (cost < bestCost) {
                        bestCost = cost;
                        best = new Launch(yaw, diagonal, airDiagonal, thirdBack, secondSide);
                    }
                }
            }
            return best;
        }

        private static double score(double z, double x, double vz, double vx, double yaw, double tail,
                                    boolean diagonal, boolean airDiagonal, boolean thirdBack, boolean secondSide, double sideTarget, double lead, double inset, boolean centered) {
            double takeoffSide = x + 4 * vx;
            // The sprint impulse follows the camera. Ground acceleration follows W or W+D.
            double view = Math.toRadians(yaw);
            double keys = Math.toRadians(yaw + (diagonal ? 45 : 0));
            vz += .2 * Math.cos(view) + .1274 * Math.cos(keys);
            vx += .2 * Math.sin(view) + .1274 * Math.sin(keys);
            z += vz;
            x += vx;
            vz *= .546;
            vx *= .546;
            double oblique = centered ? centerAngle(takeoffSide) : Math.clamp(Math.toDegrees(Math.atan2(.425 + takeoffSide, 1.8)) - 1.5, 1, 34);
            oblique = Math.max(oblique, yaw + tail + 2);
            double back = -180 + oblique;
            double rayPenalty = 0;
            double capClearancePenalty = 0;
            boolean sprint = true;
            for (int tick = 1; tick <= 8; tick++) {
                // Estimate the two interior headings of the three-tick placement turn.
                double fraction = switch (tick) { case 1 -> 0; case 2 -> .29; case 3 -> .70; default -> 1; };
                double heading = yaw + tail + fraction * (back - yaw - tail);
                int sector = (int)Math.round(Math.abs(heading) / 45);
                if (tick == 1 && airDiagonal) sector = Math.max(sector, 1);
                if (tick == 2 && secondSide) sector = 2;
                if (tick == 3 && thirdBack) sector = 4;
                if (tick >= 4) sector = centered || Double.isFinite(inset) && needsStraightInput(takeoffSide) ? 4 : 3;
                if (tick == 8) {
                    heading += lead;
                    sector = 4;
                }
                if (sector >= 2) sprint = false;
                double movement = Math.toRadians(heading + sector * 45);
                double acceleration = sprint ? .02548 : .0196;
                vz += acceleration * Math.cos(movement);
                vx += acceleration * Math.sin(movement);
                z += vz;
                x += vx;
                vz *= .91;
                vx *= .91;
                if (tick == 3) {
                    double raySide = x - (z - .5) * Math.tan(Math.toRadians(oblique));
                    rayPenalty = 7 * Math.max(0, Math.abs(raySide) - .40);
                }
                if (tick == 6) {
                    // The fourth contact can only add the raised center once the
                    // feet clear its front or side, one movement before touchdown.
                    double clearance = Math.max(z - 2.5, Math.abs(x) - .5);
                    capClearancePenalty = 12 * Math.max(0, .355 - clearance);
                }
            }
            // Carry landing velocity into the score. A short landing followed by a slow
            // launch can miss the raised center even when the current five blocks fit.
            double forwardCost = 2 * Math.abs(z + 4 * (vz - .25) - 3.60);
            if (Double.isFinite(inset) && (centered || takeoffSide >= .14)) {
                // The final one or two air inputs can trim an overshoot. A short launch
                // cannot add those same centimeters back once the fifth block is down.
                double shortfall = BridgeAim.CLASSIC_FRONT_EDGE - inset - z;
                forwardCost = 20 * Math.max(0, shortfall - .012) + 20 * Math.max(0, -shortfall - .032)
                        + 2 * Math.abs(shortfall);
            }
            double lateralError = x + 1.4 * vx - sideTarget;
            return forwardCost + 12 * Math.max(0, .26 - vz) + (centered ? 7 : 2.3) * Math.abs(lateralError) + rayPenalty + capClearancePenalty
                    + 6 * Math.max(0, 3.45 - z) + 5 * Math.max(0, z - 3.76)
                    + 3 * Math.max(0, Math.abs(x) - .58) + .0015 * (yaw + 24);
        }

        private ClassicRebound() {}
    }

    /** A straight row of side-face placements. Each click is checked against the real crosshair. */
    static final class FlatBridge {
        private final BridgeAim aim;

        FlatBridge(BridgeAim aim) { this.aim = aim; }

        BlockPos block(int index) { return aim.ledge().relative(aim.outward(), index); }

        static boolean canReachFive(LocalPlayer player, OpeningLedge ledge) {
            return fiveAdvance(player, ledge, false) >= 4.85;
        }

        static int fiveEntryDelay(LocalPlayer player, OpeningLedge ledge) {
            double clearance = fiveAdvance(player, ledge, true) - 4.5;
            return Math.clamp((int)Math.ceil((.10 - clearance) / .04), 0, 3);
        }

        private static double fiveAdvance(LocalPlayer player, OpeningLedge ledge, boolean beforeLanding) {
            Vec3 outward = ledge.outward().getUnitVec3();
            Vec3 facing = rot(0, player.getYRot());
            Vec3 start = player.position().subtract(Vec3.atCenterOf(ledge.ledge()));
            double alignment = facing.dot(outward);
            if (alignment < 0.94 || player.getDeltaMovement().dot(outward) <= 0) return 0;

            // Predict the powered sprint jump from the actual launch position. The first
            // move uses ground friction, then the remaining moves use air acceleration.
            Vec3 move = player.getDeltaMovement().add(facing.scale(0.2 + 0.1274));
            Vec3 travel = start.add(move);
            Vec3 velocity = move.scale(0.546);
            double feet = player.getY() + 0.42;
            double rise = (0.42 - 0.08) * 0.98;
            double floor = ledge.ledge().getY() + 1;
            for (int tick = 2; tick <= 20; tick++) {
                move = velocity.add(outward.scale(tick <= 3 ? 0.02548 : 0.0196));
                feet += rise;
                if (beforeLanding && rise <= 0 && feet <= floor) break;
                travel = travel.add(move);
                if (rise <= 0 && feet <= floor) break;
                velocity = move.scale(0.91);
                rise = (rise - 0.08) * 0.98;
            }
            // Block five starts 4.5 blocks from the launch block's center. Allow some
            // room on its top for the final face contact and the first-grounded jump.
            double lateral = ledge.outward().getStepX() == 0 ? travel.x : travel.z;
            return Math.abs(lateral) <= 0.55 ? travel.dot(outward) : 0;
        }

        static int ticksToFloor(LocalPlayer player, int floorY) {
            double y = player.getY(), v = player.getDeltaMovement().y;
            for (int tick = 1; tick <= 20; tick++) {
                y += v;
                if (v < 0 && y <= floorY) return tick;
                v = (v - 0.08) * 0.98;
            }
            return 21;
        }

        boolean wouldOvershoot(LocalPlayer player, int ticks) {
            Vec3 position = player.getEyePosition(), velocity = player.getDeltaMovement();
            for (int t = ticks; t > 0; t--) {
                double acceleration = t > 4 || t == 1 ? 0.02548 : 0.0196;
                Vec3 step = velocity.subtract(aim.back().scale(acceleration));
                position = position.add(step);
                velocity = step.scale(0.91);
            }
            Vec3 front = Vec3.atCenterOf(block(4)).add(aim.outward().getUnitVec3().scale(0.5));
            // Let the feet approach the edge, keeping a strip of the footprint on the block.
            double safeOverhang = player.getBbWidth() / 2.0 - .07;
            return position.subtract(front).dot(aim.outward().getUnitVec3()) > safeOverhang;
        }

    }

    /** Fit one stroke to the future visible faces, without modifying the world or player. */
    static final class FlatStrokePlanner {
        private static final int STEP = TurnPath.SAMPLES_PER_TICK;
        private static final int HORIZON = 7;
        private static final float[] BIASES = {-0.85f, -0.60f, -0.35f, 0, 0.35f, 0.60f, 0.85f};
        private record Window(float low, float high) {
            double margin(float angle) {
                return Math.min(angle-low, high-angle) / Math.max(0.03, high-low);
            }
        }

        static FlatLine plan(LocalPlayer player, BridgeAim aim, long start, long firstMove, float endYaw, double bow, int first, ClickCadence clicks, boolean classicOpening) {
            return plan(player, aim, start, firstMove, endYaw, bow, first, clicks, classicOpening, 4, false);
        }

        static FlatLine plan(LocalPlayer player, BridgeAim aim, long start, long firstMove, float endYaw,
                             double bow, int first, ClickCadence clicks, boolean classicOpening, int blocks,
                             boolean fastOpening) {
            FlatLine guide = blocks == 5 ? planStroke(player, aim, start, firstMove, endYaw, bow, first,
                    clicks.copy(), classicOpening, blocks, fastOpening, null) : null;
            return planStroke(player, aim, start, firstMove, endYaw, bow, first, clicks, classicOpening,
                    blocks, fastOpening, guide);
        }

        private static FlatLine planStroke(LocalPlayer player, BridgeAim aim, long start, long firstMove,
                             float endYaw, double bow, int first, ClickCadence clicks, boolean classicOpening,
                             int blocks, boolean fastOpening, FlatLine guide) {
            float initial = player.getXRot(), yaw = player.getYRot();
            boolean partialOpening = first == 0 && OpeningLedge.partial(player.level(), player, aim.ledge());
            FlatLine.Arc arc = new FlatLine.Arc(yaw, initial, endYaw, bow, blocks == 5);
            Window[][] faces = new Window[blocks][HORIZON+1];
            Vec3 eye = player.getEyePosition(), initialEye = eye, velocity = player.getDeltaMovement();
            double feet = player.getY(), floor = aim.ledge().getY()+1;
            Vec3 outward = aim.outward().getUnitVec3();
            Vec3 penultimateEdge = Vec3.atCenterOf(aim.flatFace(blocks - 1).anchor()).add(outward.scale(0.5));
            int[] supportNeeded = new int[HORIZON+1];
            int landingTick = HORIZON;
            boolean shortLanding = false;
            boolean grounded = player.onGround();
            for (int tick=1; tick<=HORIZON; tick++) {
                // S accelerates toward the row during the entire stroke.
                float predictedYaw = arc.yaw(Math.min(87, initial + 8*tick));
                if (guide != null) {
                    long movement = firstMove + (long)(tick - 1) * STEP;
                    long pose = SprintBridge.queueNextTickSelected() ? guide.queuedSample(movement, Long.MAX_VALUE) : movement;
                    predictedYaw = guide.yaw(guide.pitch(pose));
                }
                Vec3 forward = rot(0, predictedYaw).reverse();
                Vec3 move = velocity.add(forward.scale(grounded ? 0.098 : 0.0196));
                // Vertical collision uses the footprint before horizontal movement. Until the
                // last click succeeds, the penultimate block is the end of the available floor.
                boolean supported = eye.subtract(penultimateEdge).dot(outward) < player.getBbWidth() / 2;
                supportNeeded[tick] = supportNeeded[tick-1];
                if (move.y <= 0 && feet + move.y <= floor) {
                    if (tick <= landingTick && first == 0 && blocks == 4) {
                        // On the inner part of block four the final face moves rapidly below the eye.
                        shortLanding = eye.add(move).subtract(penultimateEdge).dot(outward) < .96;
                    }
                    landingTick = Math.min(landingTick, tick);
                    // Vertical collision uses the footprint before this move. The predicted
                    // floor exists only if a matching row block has already been placed.
                    double rear = eye.subtract(penultimateEdge).dot(outward) + (blocks - 1) - player.getBbWidth()/2;
                    supportNeeded[tick] = Math.max(supportNeeded[tick], (int)Math.floor(rear + 0.025) + 1);
                }
                double newFeet = supported ? Math.max(floor, feet + move.y) : feet + move.y;
                eye = eye.add(move.x, newFeet-feet, move.z);
                boolean lands = supported && newFeet <= floor && move.y <= 0;
                velocity = new Vec3(move.x*(grounded ? 0.546 : 0.91), ((lands ? 0 : move.y)-0.08)*0.98, move.z*(grounded ? 0.546 : 0.91));
                grounded = lands;
                feet = newFeet;
                AABB body = player.getBoundingBox().move(eye.subtract(initialEye));
                for (int i=first; i<blocks; i++) {
                    var face = aim.flatFace(i);
                    if (!body.intersects(new AABB(face.destination()))
                            && !(partialOpening && i == blocks - 1 && tick > landingTick)) {
                        double minimumDistance = .015;
                        if (i == blocks - 1) {
                            if (partialOpening && tick == landingTick) minimumDistance = .004;
                            else if (first == 0 && blocks != 5 && (partialOpening || fastOpening
                                    || !SprintBridge.queueNextTickSelected())) minimumDistance = .14;
                        }
                        faces[i][tick] = window(player, eye, face, arc, i == 0, partialOpening && i == 0, minimumDistance);
                    }
                }
            }

            // On a bottom slab the flat is half a block higher than the launch surface.
            // The older Classic stroke can hit its first face and run out of separate
            // movement ticks for the rest. Fit all four into the shortened flight.
            boolean shortClassic = classicOpening && partialOpening && OpeningLedge.bottomSlab(player.level(), aim.ledge());
            FlatLine line = chooseStroke(arc, initial, faces, supportNeeded, landingTick, start, firstMove,
                    first, clicks, partialOpening, classicOpening, fastOpening || shortClassic);
            if (line != null && first == 0 && blocks == 4 && SprintBridge.queueNextTickSelected()) {
                line = delayOpening(line, arc, initial, faces, supportNeeded, landingTick, start, firstMove, clicks, fastOpening);
                if (shortLanding) return smoothShortOpening(line, arc, initial, faces, start, firstMove, clicks);
            }
            return line;
        }

        private static FlatLine delayOpening(FlatLine original, FlatLine.Arc arc, float pitch, Window[][] faces,
                                             int[] support, int landing, long start, long move, ClickCadence clicks, boolean fast) {
            if (!original.hasContactSchedule()) return original;
            int first = contactTick(original.firstContact(), move) + 1;
            int last = first + 3;
            // Four separate contacts must precede touchdown so the immediate jump
            // still receives its forward sprint impulse.
            if (last >= landing || support[last] >= 4) return original;
            FlatLine later = spacedOpening(arc, pitch, faces, support, landing, start, move, clicks, fast, landing - 1, first);
            return later == null ? original : later;
        }

        private static FlatLine chooseStroke(FlatLine.Arc arc, float initial, Window[][] faces, int[] supportNeeded,
                                             int landingTick, long start, long firstMove, int first, ClickCadence clicks,
                                             boolean partialOpening, boolean classicOpening, boolean fastOpening) {
            int blocks = faces.length;
            if (blocks == 4 && !fastOpening && (first > 0 || !partialOpening && (classicOpening || SprintBridge.queueNextTickSelected()))) {
                FlatLine early = beforeRebound(arc, initial, faces, supportNeeded, landingTick, start, firstMove, first, clicks);
                if (early != null) return early;
            }
            if (blocks == 5 || fastOpening) {
                FlatLine beforeLanding = spacedOpening(arc, initial, faces, supportNeeded, landingTick, start, firstMove, clicks, fastOpening, landingTick - 1);
                if (beforeLanding != null) return beforeLanding;
                return spacedOpening(arc, initial, faces, supportNeeded, landingTick, start, firstMove, clicks, fastOpening, landingTick);
            }
            if (first == 0 && !classicOpening) {
                FlatLine opening = latestOpening(arc, initial, faces, supportNeeded, landingTick, start, firstMove, clicks, partialOpening);
                if (opening != null) return opening;
            }
            if (classicOpening) {
                for (long offset = (long)(landingTick - 3) * STEP; offset > 0; offset -= STEP / 2) {
                    FlatLine line = fitStroke(arc, initial, faces, start + offset, firstMove, first, clicks, offset, supportNeeded);
                    if (line != null) {
                        clicks.shift(offset);
                        return line;
                    }
                }
            }
            return fitStroke(arc, initial, faces, start, firstMove, first, clicks, 0, null);
        }

        private static FlatLine smoothShortOpening(FlatLine original, FlatLine.Arc arc, float initial, Window[][] faces,
                                                   long start, long firstMove, ClickCadence clicks) {
            long[] times = new long[5];
            float[] pitches = new float[5];
            Window[] windows = new Window[5];
            int next = 1, previousTick = 0;
            for (int slot = 0; slot < 32 && next <= 4; slot++) {
                long at = clicks.contact(slot);
                int tick = contactTick(at, firstMove);
                if (tick > HORIZON) break;
                if (tick <= previousTick || at <= start || !original.contactDue(next - 1, at)) continue;
                Window face = faces[next - 1][tick];
                float pitch = original.pitch(at);
                if (face == null || face.margin(pitch) < 0) continue;
                times[next] = at;
                pitches[next] = pitch;
                windows[next] = face;
                previousTick = tick;
                next++;
            }
            if (next <= 4) return original;

            // Spread the descent across all four contacts. Near the inner edge the
            // third and fourth faces can be almost directly below the player.
            // Each intermediate angle must still hit its own face on its original tick.
            long[] ticks = times.clone();
            for (int i = 1; i <= 4; i++) ticks[i] += Math.floorMod(-ticks[i], (long)STEP);
            times[0] = ticks[0] = openingStrokeStart(start, ticks[1]);
            pitches[0] = initial;
            // The camera starts from rest. Give the approach half the travel per
            // sample of the following stroke, then carry one rate across the row.
            double lead = .5 * (ticks[1] - ticks[0]);
            float entry = initial + (float)(lead / (lead + ticks[4] - ticks[1])) * (pitches[4] - initial);
            // Pick one descent rate through the interiors of all four face windows.
            // Moving a single contact to its midpoint can otherwise slow the camera
            // down on block two and abruptly accelerate it again on block three.
            float low = initial, high = pitches[4];
            for (int i = 1; i < 4; i++) {
                float u = (float)(ticks[i] - ticks[1]) / (ticks[4] - ticks[1]);
                Window face = windows[i];
                float inset = .12f * (face.high - face.low);
                low = Math.max(low, (face.low + inset - u * pitches[4]) / (1 - u));
                high = Math.min(high, (face.high - inset - u * pitches[4]) / (1 - u));
            }
            if (low <= high) entry = Math.clamp(entry, low, high);
            for (int i = 1; i < 4; i++) {
                float fraction = (float)(ticks[i] - ticks[1]) / (ticks[4] - ticks[1]);
                float desired = entry + fraction * (pitches[4] - entry);
                Window face = windows[i];
                float inset = (face.high - face.low) * (low <= high ? .12f : .18f);
                pitches[i] = Math.clamp(desired, face.low + inset, face.high - inset);
                if (i == 1) entry = pitches[1];
            }
            for (int i = 1; i <= 4; i++) if (pitches[i] <= pitches[i - 1]) return original;
            return FlatLine.queuedOpening(arc, times, ticks, pitches);
        }

        private static FlatLine beforeRebound(FlatLine.Arc arc, float pitch, Window[][] faces, int[] support, int landingTick,
                                              long start, long firstMove, int first, ClickCadence clicks) {
            int remaining = faces.length - first;
            // Finish early enough to carry the stroke into the return. Prefer the latest
            // first contact that still leaves one real movement between successive faces.
            for (int deadline = Math.max(1, landingTick - 2); deadline <= landingTick; deadline++) {
                for (int skip = 3; skip >= 0; skip--) {
                    long[] times = new long[remaining + 1];
                    float[] pitches = new float[remaining + 1];
                    times[0] = start;
                    pitches[0] = pitch;
                    int placed = 0;
                    int previousTick = -1;
                    for (int slot = skip; slot < 15 && placed < remaining; slot++) {
                        long at = clicks.contact(slot);
                        int tick = contactTick(at, firstMove);
                        if (tick > deadline) break;
                        if (tick < 0 || tick <= previousTick || at <= times[placed]
                                || placed > 0 && !separateContacts(times[placed], at, firstMove)) continue;
                        // A chained row starts at its confirmed first placement. With
                        // render-time delivery, two closely spaced polls on opposite
                        // sides of a boundary can be handled in the same game tick.
                        if (first > 0 && !SprintBridge.queueNextTickSelected() && at - times[placed] < STEP) continue;
                        int index = first + placed;
                        Window window = faces[index][tick];
                        if (window == null || support[tick] > index) continue;
                        float midpoint = (window.low + window.high) * 0.5f;
                        if (midpoint <= pitches[placed] + 0.015f) continue;
                        previousTick = tick;
                        placed++;
                        times[placed] = at;
                        pitches[placed] = midpoint;
                    }
                    if (placed == remaining) {
                        // Reserve the opening's raised sight until the downward approach
                        // actually needs to start. Planning the contacts can happen earlier.
                        if (first == 0) times[0] = openingStrokeStart(start, times[1]);
                        for (int i = 0; i < skip; i++) clicks.consume();
                        return new FlatLine(arc, times, pitches, first == 0);
                    }
                }
            }
            return null;
        }

        private static FlatLine fitStroke(FlatLine.Arc arc, float initial, Window[][] faces, long start, long firstMove,
                                          int first, ClickCadence clicks, long offset, int[] supportNeeded) {
            FlatLine best = null;
            double bestScore = -Double.MAX_VALUE;
            for (int tick=faces.length-first; tick<=HORIZON; tick++) {
                Window last = faces[faces.length-1][tick];
                if (last == null) continue;
                for (float fraction : new float[]{0.25f, 0.5f, 0.75f}) {
                    float end = last.low + (last.high-last.low)*fraction;
                    if (end <= initial) continue;
                    int base = (int)(firstMove-start) + (tick-1)*STEP;
                    for (int shift=-STEP; shift<=STEP; shift+=STEP/5) {
                        int length = Math.max(STEP, base+shift);
                        for (float bias : BIASES) {
                            var line = new FlatLine(start,length,arc,initial,end,bias);
                            double score = score(line,faces,firstMove,first,clicks,offset,supportNeeded) - 0.04*tick;
                            if (score > bestScore) { best = line; bestScore = score; }
                        }
                    }
                }
            }
            return best;
        }

        private static FlatLine latestOpening(FlatLine.Arc arc, float initial, Window[][] faces, int[] supportNeeded,
                                              int landingTick, long start, long firstMove, ClickCadence clicks, boolean partialOpening) {
            for (int delay = landingTick - 1; delay >= 0; delay--) {
                long shift = (long)delay * STEP;
                long[] times = new long[faces.length + 1];
                float[] pitches = new float[faces.length + 1];
                pitches[0] = initial;
                int firstContact = 0;
                int placed = 0;
                for (int i = 0; i < 16 && placed < faces.length; i++) {
                    long at = clicks.contact(i) + shift;
                    int tick = (int)Math.ceil((at - firstMove) / (double)STEP);
                    if (tick < 1 || placed > 0 && !separateContacts(times[placed], at, firstMove)) continue;
                    if (tick > Math.min(HORIZON, landingTick + 1) || supportNeeded[tick] > placed) break;
                    Window face = faces[placed][tick];
                    if (face == null) continue;
                    if (placed == 0) {
                        times[0] = openingStrokeStart(start, at);
                        firstContact = i;
                    }
                    float pitch = Math.max((face.low + face.high) / 2, pitches[placed] + 0.02f);
                    if (face.margin(pitch) < 0.16 || at <= times[placed]) continue;
                    placed++;
                    times[placed] = at;
                    pitches[placed] = pitch;
                }
                if (placed == faces.length) {
                    for (int i = 0; i < firstContact; i++) clicks.consume();
                    clicks.shift(shift);
                    if (partialOpening && pitches[placed] > 88) {
                        // The final side can be almost directly below a lower slab launch.
                        // Ease out before the contact so the continuing return stays below 90 degrees.
                        times = java.util.Arrays.copyOf(times, times.length + 1);
                        pitches = java.util.Arrays.copyOf(pitches, pitches.length + 1);
                        times[placed + 1] = times[placed];
                        times[placed] -= 2;
                        pitches[placed + 1] = pitches[placed];
                    }
                    return new FlatLine(arc, times, pitches, true);
                }
            }
            return null;
        }

        // Fit all intermediate contacts on a single progressing stroke. A greedy sequence can
        // spend its first three clicks near vertical, then hold still while the last face arrives.
        private static FlatLine spacedOpening(FlatLine.Arc arc, float initial, Window[][] faces, int[] supportNeeded,
                                              int landingTick, long start, long firstMove, ClickCadence clicks, boolean fast, int lastTick) {
            return spacedOpening(arc, initial, faces, supportNeeded, landingTick, start, firstMove, clicks, fast, lastTick, -1);
        }

        private static FlatLine spacedOpening(FlatLine.Arc arc, float initial, Window[][] faces, int[] supportNeeded,
                                              int landingTick, long start, long firstMove, ClickCadence clicks,
                                              boolean fast, int lastTick, int requiredFirst) {
            int blocks = faces.length;
            int latestFirst = blocks == 5 ? landingTick - (fast ? 5 : 6) : landingTick - 1;
            lastTick = Math.min(HORIZON, lastTick);
            latestFirst = Math.min(latestFirst, lastTick - (blocks - 1));
            FlatLine chosenLine = null;
            int chosenFirst = -1, chosenTick = -1;
            double chosenError = Double.POSITIVE_INFINITY;
            // Standard five-block openings poll three times per tick. Target the first
            // poll of each movement so a late render cannot bunch two required uses
            // onto the same client tick. The remaining button polls keep their cadence.
            int stride = blocks == 5 && !SprintBridge.queueNextTickSelected() ? 3 : 1;
            for (int firstSlot = 23 - 23 % stride; firstSlot >= 0; firstSlot -= stride) {
                long first = clicks.contact(firstSlot);
                int firstTick = contactTick(first, firstMove);
                if (requiredFirst >= 0 && firstTick != requiredFirst) continue;
                if (chosenLine != null && firstTick < chosenTick) break;
                if (firstTick < 1 || firstTick > Math.max(1, latestFirst) || supportNeeded[firstTick] > 0) continue;
                Window firstFace = faces[0][firstTick];
                if (firstFace == null) continue;
                float firstPitch = Math.max((firstFace.low + firstFace.high)/2, initial + .05f);
                if (firstFace.margin(firstPitch) < .12) continue;
                FlatLine best = null;
                double bestError = Double.POSITIVE_INFINITY;
                for (int lastSlot = firstSlot + (blocks - 1) * stride; lastSlot < 24; lastSlot += stride) {
                    long last = clicks.contact(lastSlot);
                    int tick = contactTick(last, firstMove);
                    if (tick > lastTick) break;
                    if (tick - firstTick < blocks - 1) continue;
                    Window lastFace = faces[blocks - 1][tick];
                    if (lastFace == null || supportNeeded[tick] >= blocks) continue;
                    // Near the lip the last face can be a fraction of a degree wide.
                    // Its midpoint leaves room on both sides of the real contact.
                    float lastPitch = (lastFace.low + lastFace.high) * .5f;
                    if (lastPitch <= firstPitch) continue;
                    long[] times = new long[blocks + 1];
                    float[] pitches = new float[blocks + 1];
                    times[0] = blocks == 4 ? openingStrokeStart(start, first) : Math.max(start, first - STEP * 3/2);
                    times[1] = first;
                    times[blocks] = last;
                    pitches[0] = initial;
                    pitches[1] = firstPitch;
                    pitches[blocks] = lastPitch;
                    int prevSlot = firstSlot;
                    double error = .1 * (lastTick - tick);
                    for (int index = 1; index < blocks - 1; index++) {
                        double closest = Double.POSITIVE_INFINITY;
                        int chosen = -1;
                        for (int slot = prevSlot + stride; slot <= lastSlot - (blocks - 1 - index) * stride; slot += stride) {
                            long at = clicks.contact(slot);
                            int t = contactTick(at, firstMove);
                            if (!separateContacts(times[index], at, firstMove) || !separateContacts(at, last, firstMove)
                                    || tick - t < blocks - 1 - index) continue;
                            Window face = faces[index][t];
                            if (face == null || supportNeeded[t] > index) continue;
                            double u = (at-first)/(double)(last-first);
                            float target = (float)(firstPitch + (lastPitch-firstPitch)*u);
                            float margin = (face.high - face.low)*.18f;
                            float p = Math.max(pitches[index]+.05f, Math.max(face.low + margin, Math.min(face.high-margin, target)));
                            if (p > face.high-margin || p >= lastPitch) continue;
                            double deviation = Math.abs(p - target) + 3*Math.abs(u - index/(double)(blocks-1));
                            if (deviation >= closest) continue;
                            closest = deviation;
                            chosen = slot;
                            times[index+1] = at;
                            pitches[index+1] = p;
                        }
                        if (chosen < 0) { error = Double.POSITIVE_INFINITY; break; }
                        prevSlot = chosen;
                        error += closest;
                    }
                    if (error < bestError) {
                        best = new FlatLine(arc, times, pitches, blocks == 4);
                        bestError = error;
                    }
                }
                if (best != null) {
                    if (bestError < chosenError) {
                        chosenError = bestError;
                        chosenFirst = firstSlot;
                        chosenTick = firstTick;
                        chosenLine = best;
                    }
                }
            }
            for (int i = 0; i < chosenFirst; i++) clicks.consume();
            return chosenLine;
        }

        private static long openingStrokeStart(long available, long firstContact) {
            return Math.max(available, firstContact - STEP * 9 / 4);
        }

        private static boolean separateContacts(long previous, long next, long firstMove) {
            if (contactTick(previous, firstMove) >= contactTick(next, firstMove)) return false;
            return SprintBridge.queueNextTickSelected() || previous / STEP != next / STEP;
        }

        private static int contactTick(long sample, long firstMove) {
            return (int)Math.ceil((sample - firstMove)/(double)STEP);
        }

        private static Window window(LocalPlayer player, Vec3 eye, BridgeAim.Face face, FlatLine.Arc arc,
                                     boolean realAnchor, boolean partialFace, double minimumDistance) {
            Vec3 normal = face.side().getUnitVec3();
            Vec3 center = Vec3.atCenterOf(face.anchor()).add(normal.scale(0.5));
            double distance = eye.subtract(center).dot(normal);
            if (distance <= minimumDistance) return null;
            float low = 90, high = -90;
            Window bestPatch = null;
            int previousHeight = -1;
            double previousPlane = Double.NaN;
            // Use actual face heights instead of an angular grid: the last face can subtend less than one degree.
            for (int n=1; n<20; n++) {
                double drop = eye.y-face.anchor().getY()-n/20.0;
                float pitch = (float)Math.toDegrees(Math.atan2(drop, distance));
                Vec3 direction = rot(0, arc.yaw(pitch));
                double run = distance / -direction.dot(normal);
                pitch = (float)Math.toDegrees(Math.atan2(drop,run));
                Vec3 point = eye.add(direction.scale(run));
                if (run<=0 || run*run+drop*drop > player.blockInteractionRange()*player.blockInteractionRange()) continue;
                double width = face.side().getStepX()!=0 ? point.z-face.anchor().getZ() : point.x-face.anchor().getX();
                if (width<0.025 || width>0.975) continue;
                if (realAnchor) {
                    Vec3 ray=rot(pitch,arc.yaw(pitch)).scale(player.blockInteractionRange());
                    var hit=player.level().clip(new ClipContext(eye,eye.add(ray),
                            ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                    if (hit.getType()!=HitResult.Type.BLOCK || !face.matches(hit)) continue;
                    if (partialFace) {
                        // A stair's upper and lower risers can both face us with a tread
                        // between them. A midpoint spanning both can hit the tread.
                        double plane = hit.getLocation().dot(normal);
                        if (n != previousHeight + 1 || Math.abs(plane - previousPlane) > 1e-5) {
                            low = 90;
                            high = -90;
                        }
                        previousHeight = n;
                        previousPlane = plane;
                    }
                }
                low = Math.min(low,pitch);
                high = Math.max(high,pitch);
                if (partialFace && (bestPatch == null || high - low > bestPatch.high - bestPatch.low))
                    bestPatch = new Window(low, high);
            }
            if (partialFace) return bestPatch;
            return low<=high ? new Window(low,high) : null;
        }

        private static double score(FlatLine line, Window[][] faces, long firstMove, int first, ClickCadence clicks, long offset, int[] supportNeeded) {
            int index=first, previousTick=0;
            long previousClientTick=Long.MIN_VALUE;
            double worst=1, sum=0, carry=0;
            for(int i=0; i<16 && index<faces.length; i++) {
                long t=clicks.contact(i) + offset;
                int tick=(int)Math.ceil((t-firstMove)/(double)STEP);
                if(tick<=previousTick) continue;
                if(tick>HORIZON) break;
                if (supportNeeded != null && supportNeeded[tick] > index) break;
                if (!SprintBridge.queueNextTickSelected() && t / STEP == previousClientTick) continue;
                Window face=faces[index][tick];
                if(face==null) continue;
                double margin=face.margin(line.pitch(t));
                if(margin < (supportNeeded == null ? 0 : 0.10)) continue;
                if (first == 0 && index == faces.length - 1) {
                    // Among feasible openers, prefer a fourth click while the arc is still moving.
                    carry = Math.min(0.18, Math.abs(line.pitch(t)-line.pitch(t-32)) * 0.25);
                }
                if (first > 0 && index == faces.length - 1) {
                    // Prefer a broad fourth-face window. If the first contact arrives late,
                    // the next ordinary click can still hit along the very same stroke.
                    long next = clicks.contact(i + 1);
                    int nextTick = (int)Math.ceil((next - firstMove) / (double)STEP);
                    Window nextFace = nextTick <= HORIZON ? faces[index][nextTick] : null;
                    if (nextFace != null) carry = Math.max(0, Math.min(0.4, nextFace.margin(line.pitch(next))));
                }
                worst=Math.min(worst, margin);
                sum+=margin;
                index++;
                previousTick=tick;
                previousClientTick=t / STEP;
            }
            if (supportNeeded != null && index != faces.length) return Double.NEGATIVE_INFINITY;
            return 10*index + worst + sum*0.15 - previousTick*0.12 + carry;
        }
    }

    /** Read-only full-block preview. Every real placement still goes through the use key. */
    static final class LandingPreview {
        private static final List<AABB> FULL_CUBE = List.of(new AABB(0, 0, 0, 1, 1, 1));
        private static final double[] FACE_HEIGHTS = {0.25, 0.05, 0.45, 0.15, 0.35, 0.01, 0.49, 0.10, 0.20, 0.30, 0.40, 0.025, 0.475};

        record Tap(BlockHitResult hit, BlockPos destination, double margin, boolean keepYaw) {}
        // Compare landing types first, then use the edge margin to break ties.
        private static final double NORMAL_RISE = 10;
        private static final double EMERGENCY_RISE = 8;

        private final ClientLevel world;
        private final LocalPlayer player;
        private final Vec3 back;
        private final Vec3 straightInput, diagonalInput, side;
        private final double reach;
        private final int raisedBlockY;
        private final boolean allowSixth;
        private final float returnArc;

        LandingPreview(ClientLevel world, LocalPlayer player, Vec3 back, int takeoffBlockY, boolean allowSixth, float returnArc) {
            this.world = world;
            this.player = player;
            this.back = back;
            this.allowSixth = allowSixth;
            this.returnArc = returnArc;
            side = new Vec3(back.z, 0, -back.x).scale(Math.signum(returnArc));
            straightInput = back.scale(-0.0196);
            diagonalInput = side.subtract(back).scale(0.0196 / Math.sqrt(2));
            reach = player.blockInteractionRange();
            raisedBlockY = takeoffBlockY + 1;
        }

        record Touchdown(double advanceFromCenter, int ticks) {}

        Touchdown touchdown(BlockPos origin) {
            Vec3 position = player.getBoundingBox().getCenter();
            Vec3 velocity = player.getDeltaMovement();
            double feet = player.getY();
            int ticks = 0;
            do {
                Vec3 move = velocity.add(straightInput);
                position = position.add(move);
                feet += move.y;
                velocity = drag(move);
                ticks++;
            } while ((velocity.y >= 0 || feet > raisedBlockY + 1) && ticks < 14);
            Vec3 offset = position.subtract(Vec3.atCenterOf(origin));
            return new Touchdown(-offset.dot(back), ticks);
        }

        int brakeDuration(BlockPos origin, Touchdown touchdown) {
            // Keep momentum until the projected center is within 0.22 blocks of the
            // front edge. Retain all three braking ticks when an overhang is likely.
            double distanceToEdge = 3.5 - touchdown.advanceFromCenter;
            int requested = (int) Math.ceil((0.22 - distanceToEdge) * 6);
            requested = Math.max(0, Math.min(Math.min(3, touchdown.ticks), requested));
            // A diagonal key also produces real sideways movement. Leave room for the drift
            // that persists after the key comes up, especially on a one-block-wide ledge.
            double drift = player.getBoundingBox().getCenter().subtract(Vec3.atCenterOf(origin)).dot(side)
                    + player.getDeltaMovement().dot(side) / (1 - 0.91);
            int room = (int) Math.floor((0.45 - drift) / (0.0196 / Math.sqrt(2) / (1 - 0.91)));
            return Math.max(0, Math.min(requested, room));
        }

        record Plan(float pitch, int brakeTicks, double score) {}

        Plan choosePlan(BlockHitResult face, double horizontal, int requested) {
            Plan best = new Plan(Float.NaN, 0, Double.NEGATIVE_INFINITY);
            for (int ticks = requested; ticks >= 0; ticks--) {
                Plan option = choosePitch(face, horizontal, ticks);
                if (option.score > best.score) best = option;
                if (option.score >= NORMAL_RISE - 0.65) break;
            }
            return best;
        }

        private Plan choosePitch(BlockHitResult face, double horizontal, int brakeTicks) {
            double best = Double.NEGATIVE_INFINITY;
            float pitch = Float.NaN;
            for (double height : FACE_HEIGHTS) {
                double rise = player.getEyeY() - face.getBlockPos().getY() - height;
                double radians = Math.atan2(rise, horizontal);
                Vec3 ray = back.scale(Math.cos(radians)).add(0, -Math.sin(radians), 0).scale(reach);
                double score = trace(ray, List.of(), true, brakeTicks);
                if (score > best) {
                    best = score;
                    pitch = (float) Math.toDegrees(radians);
                }
            }
            return new Plan(pitch, brakeTicks, best);
        }

        float variedPitch(Plan plan, BlockHitResult first, double horizontal, double bias) {
            if (!Float.isFinite(plan.pitch())) return plan.pitch();
            double rise = player.getEyeY() - first.getBlockPos().getY();
            double height = rise - horizontal * Math.tan(Math.toRadians(plan.pitch()));
            double offset = Math.max(0.015, Math.min(0.485, height + (bias - 0.5) * 0.24));
            float varied = (float) Math.toDegrees(Math.atan2(rise - offset, horizontal));
            List<BlockPos> original = new ArrayList<>(), trial = new ArrayList<>();
            double oldScore = trace(pitchRay(plan.pitch()), List.of(), true, plan.brakeTicks(), original);
            double newScore = trace(pitchRay(varied), List.of(), true, plan.brakeTicks(), trial);
            return trial.equals(original) && newScore >= oldScore ? varied : plan.pitch();
        }

        private Vec3 pitchRay(float pitch) {
            double radians = Math.toRadians(pitch);
            return back.scale(Math.cos(radians)).add(0, -Math.sin(radians), 0).scale(reach);
        }

        Tap liveTap(Collection<BlockPos> placed) {
            Vec3 ray = player.getViewVector(1).scale(reach);
            if (trace(ray, placed, false, 0) >= EMERGENCY_RISE) return null;
            return findTap(player.getEyePosition(), player.getBoundingBox(), player.getDeltaMovement(), placed, List.of());
        }

        private double trace(Vec3 ray, Collection<BlockPos> existing, boolean testTap, int brakeTicks) {
            return trace(ray, existing, testTap, brakeTicks, new ArrayList<>());
        }

        private double trace(Vec3 ray, Collection<BlockPos> existing, boolean testTap, int brakeTicks, List<BlockPos> added) {
            AABB body = player.getBoundingBox();
            Vec3 eye = player.getEyePosition(), velocity = player.getDeltaMovement();
            List<BlockPos> supports = new ArrayList<>(existing);
            Tap correction = null;
            for (int tick = 0; tick < 16; tick++) {
                if (allowSixth && testTap && added.size() == 5 && correction == null) {
                    correction = findTap(eye, body, velocity, added, added);
                }
                BlockHitResult hit = pick(eye, eye.add(ray), added);
                if ((allowSixth || supports.size() < 5) && hit.getType() == HitResult.Type.BLOCK) {
                    BlockPos next = hit.getBlockPos().relative(hit.getDirection());
                    if (!supports.contains(next) && world.getBlockState(next).canBeReplaced()
                            && !body.intersects(new AABB(next))) {
                        added.add(next);
                        supports.add(next);
                    }
                }
                Vec3 move = velocity.add(tick < brakeTicks ? diagonalInput : straightInput);
                AABB nextBody = body.move(move);
                double best = Double.NEGATIVE_INFINITY;
                for (BlockPos block : supports) {
                    if (touchesOnDescent(body, nextBody, block)) {
                        double margin = landingMargin(nextBody, block);
                        double score = block.getY() >= raisedBlockY ? NORMAL_RISE : 0;
                        // An overhanging center can leave support by the next movement sample.
                        if (margin < -0.8) score -= 4;
                        best = Math.max(best, score + margin);
                    }
                }
                if (Double.isFinite(best)) return result(best, correction);
                body = nextBody;
                eye = eye.add(move);
                velocity = drag(move);
            }
            return result(Double.NEGATIVE_INFINITY, correction);
        }

        private static double result(double normal, Tap correction) {
            return correction == null ? normal : Math.max(normal, EMERGENCY_RISE + correction.margin);
        }

        private BlockHitResult pick(Vec3 eye, Vec3 end, Collection<BlockPos> virtual) {
            BlockHitResult closest = world.clip(new ClipContext(eye, end,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            double distance = eye.distanceToSqr(closest.getLocation());
            for (BlockPos pos : virtual) {
                BlockHitResult hit = AABB.clip(FULL_CUBE, eye, end, pos);
                if (hit != null && eye.distanceToSqr(hit.getLocation()) < distance) {
                    closest = hit;
                    distance = eye.distanceToSqr(hit.getLocation());
                }
            }
            return closest;
        }

        private Tap findTap(Vec3 eye, AABB body, Vec3 velocity, Collection<BlockPos> placed,
                            Collection<BlockPos> virtual) {
            AABB landing = body;
            AABB after = body;
            // The destination must support the feet on the descending part of this jump.
            for (int t = 0; t < 14; t++) {
                Vec3 move = velocity.add(straightInput);
                after = landing.move(move);
                if (move.y < 0 && after.minY <= raisedBlockY + 1) break;
                velocity = drag(move);
                landing = after;
            }
            Tap best = null;
            for (BlockPos base : placed) {
                for (Direction side : Direction.values()) {
                    BlockPos dest = base.relative(side);
                    if (dest.getY() != raisedBlockY || !touchesOnDescent(landing, after, dest)
                            || placed.contains(dest) || !world.getBlockState(dest).canBeReplaced()
                            || body.intersects(new AABB(dest))) continue;
                    double margin = landingMargin(after, dest);
                    if (best != null && margin <= best.margin) continue;
                    Vec3 center = Vec3.atCenterOf(base).add(side.getUnitVec3().scale(0.5));
                    // Prefer a pitch-only correction. The center of a face can lie on
                    // the other side of the yaw boundary even when its surface is directly below.
                    Vec3 offset = center.subtract(eye);
                    double distance = switch (side.getAxis()) {
                        case X -> offset.x / back.x;
                        case Z -> offset.z / back.z;
                        case Y -> Math.max(0.001, offset.dot(back));
                    };
                    if (distance > 0 && distance <= reach) {
                        Vec3 alongHeading = new Vec3(back.x * distance, offset.y, back.z * distance);
                        BlockHitResult hit = tapHit(eye, alongHeading, base, side, virtual);
                        if (hit != null) {
                            best = new Tap(hit, dest, margin, true);
                            continue;
                        }
                    }
                    // A side correction must stay inside the arc back toward the jump heading.
                    double rightTurn = Math.toDegrees(Math.atan2(back.x * offset.z - back.z * offset.x,
                            back.dot(offset)));
                    if (rightTurn * returnArc < 0 || Math.abs(rightTurn) > Math.abs(returnArc)) continue;
                    BlockHitResult hit = tapHit(eye, offset, base, side, virtual);
                    if (hit != null) best = new Tap(hit, dest, margin, false);
                }
            }
            return best;
        }

        private BlockHitResult tapHit(Vec3 eye, Vec3 delta, BlockPos base, Direction side,
                                      Collection<BlockPos> virtual) {
            if (delta.y >= 0 || delta.lengthSqr() > reach * reach) return null;
            BlockHitResult hit = pick(eye, eye.add(delta.normalize().scale(reach)), virtual);
            return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(base)
                    && hit.getDirection() == side ? hit : null;
        }

        private static Vec3 drag(Vec3 move) {
            return new Vec3(move.x * 0.91, (move.y - 0.08) * 0.98, move.z * 0.91);
        }

        private static boolean touchesOnDescent(AABB before, AABB after, BlockPos pos) {
            return after.minY < before.minY && before.minY >= pos.getY() + 1 && after.minY <= pos.getY() + 1
                    && before.maxX > pos.getX() && before.minX < pos.getX() + 1
                    && before.maxZ > pos.getZ() && before.minZ < pos.getZ() + 1;
        }

        private double landingMargin(AABB after, BlockPos pos) {
            Vec3 center = after.getCenter();
            return (center.x - pos.getX() - 0.5) * back.x + (center.z - pos.getZ() - 0.5) * back.z;
        }
    }

    /** First 4BF attachment, selected from exposed surfaces of the launch block. */
    static record OpeningLedge(BlockPos ledge, Direction outward) {
        private static final double[] WIDTHS = {0.5, 0.25, 0.75, 0.125, 0.875, 0.02, 0.98};
        private static final double[] HEIGHTS = {0.5, 0.25, 0.75, 0.05, 0.95, 0.01, 0.99};
        private static final double[] APPROACH_DISTANCES = {2.25, 2.75, 1.75};
        record Angles(float yaw, float pitch) {}

        float approachYaw(LocalPlayer player, float laneYaw) {
            Vec3 pos = player.position();
            Vec3 side = rot(0, laneYaw + 90);
            double offset = pos.subtract(Vec3.atCenterOf(ledge)).dot(side);
            // The first sprint jump starts while the view is still turning onto the lane.
            // Its sideways impulse and the existing velocity carry into the approach.
            double initialStrafe = rot(0, player.getYRot()).dot(side);
            double drift = offset + 1.75 * initialStrafe + 4 * player.getDeltaMovement().dot(side);
            double inward = Mth.clamp(drift, -0.18, 0.18) - drift;
            double runway = Vec3.atCenterOf(ledge).subtract(pos).dot(outward.getUnitVec3()) + 0.5;
            // Keep most of the second jump's sprint impulse along the row.
            float correction = (float)Math.toDegrees(Math.atan2(inward, Math.max(2, runway)));
            return laneYaw + Mth.clamp(correction, -5, 5);
        }

        static boolean partial(net.minecraft.world.level.Level world, LocalPlayer player, BlockPos pos) {
            return !Block.isShapeFullBlock(world.getBlockState(pos).getShape(world, pos, CollisionContext.of(player)));
        }

        // Check the visible runway before claiming the player's keys. A longer runway is
        // checked again at takeoff, when its actual supporting block is known.
        static OpeningLedge upcoming(ClientLevel world, LocalPlayer player, float approachYaw) {
            var footing = player.mainSupportingBlockPos.orElseGet(player::getOnPos);
            Surface last = new Surface(footing, player.getY());
            Vec3 direction = rot(0, approachYaw);
            for (double distance = 0.25; distance <= 10.0; distance += 0.25) {
                Vec3 sample = player.position().add(direction.scale(distance));
                Surface next = supportAt(world, player, sample, last);
                if (next == null) return along(last.block(), player, direction);
                last = next;
            }
            return null;
        }

        record Surface(BlockPos block, double height) {}

        record LandingSight(int ticks, float pitch) {}

        enum RunUpStep { JUMP, FORWARD, FORWARD_LEFT, FORWARD_RIGHT }

        /** Use the first setup jump whose touchdown carries into the next takeoff. */
        RunUpStep nextRunUpStep(ClientLevel world, LocalPlayer player, float approachYaw, boolean placeRight) {
            Vec3 normal = outward.getUnitVec3();
            double edge = Vec3.atCenterOf(ledge).dot(normal) + .5;
            if (edge - player.position().dot(normal) < 1) return RunUpStep.JUMP;
            AABB bounds = player.getBoundingBox();
            Vec3 forward = rot(0, approachYaw);
            Vec3 launch = rot(0, player.getYRot());
            var floor = world.getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock();
            float friction = floor.getFriction();
            double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            double groundInput = .98 * speed * .21600002 / (friction * friction * friction);
            double rise = player.getAttributeValue(Attributes.JUMP_STRENGTH)
                    * floor.getJumpFactor() + player.getJumpBoostPower();
            boolean lowerSlab = bottomSlab(world, ledge) && player.getY() > ledge.getY() + .99;
            boolean levelRunway = !partial(world, player, ledge) && Math.abs(player.getY() - ledge.getY() - 1) < .001;
            if ((lowerSlab || levelRunway) && player.isSprinting()) {
                if (edge - player.position().dot(normal) > 5) return RunUpStep.FORWARD;
                var step = planApproach(player, approachYaw, rise, groundInput, friction, placeRight, lowerSlab);
                if (step != null) return step;
            }
            Vec3 velocity = player.getDeltaMovement().multiply(1, 0, 1)
                    .add(launch.scale((player.isSprinting() ? .2 : 0) + groundInput)).add(0, rise, 0);
            double airInput = player.isSprinting() ? .02548 : .0196;
            double gravity = player.getGravity();
            for (int tick = 0; tick < 40; tick++) {
                Vec3 step = Entity.collideBoundingBox(player, velocity, bounds, world, List.of());
                bounds = bounds.move(step);
                double overhang = bounds.getCenter().dot(normal) - edge;
                if (velocity.y < 0 && step.y > velocity.y + 1e-7) {
                    double target = launchOverhang(world, player, bounds.minY);
                    if (overhang >= target) return RunUpStep.JUMP;
                    return RunUpStep.FORWARD;
                }
                if (overhang > player.getBbWidth() || bounds.minY < ledge.getY() - 1) return RunUpStep.JUMP;
                double drag = tick == 0 ? friction * .91 : .91;
                velocity = new Vec3(step.x * drag, ((step.y == velocity.y ? velocity.y : 0) - gravity) * .98,
                        step.z * drag).add(forward.scale(airInput));
            }
            return RunUpStep.JUMP;
        }

        // Pick the shortest grounded approach that clears the raised Classic center
        // after the flat, with the last runway tile still supporting the setup landing.
        private RunUpStep planApproach(LocalPlayer player, float yaw, double rise, double acceleration,
                                       double friction, boolean placeRight, boolean lowerSlab) {
            Vec3 forward = rot(0, yaw), right = rot(0, yaw + 90);
            Vec3 along = outward.getUnitVec3(), cross = new Vec3(-along.z, 0, along.x);
            Vec3 straight = forward.scale(acceleration);
            Vec3[] inputs = {straight, forward.subtract(right).scale(acceleration / Math.sqrt(2)),
                    forward.add(right).scale(acceleration / Math.sqrt(2))};
            double drag = friction * .91, gravity = player.getGravity();
            int flight = 0;
            double y = player.getY(), floor = ledge.getY() + (lowerSlab ? .5 : 1);
            do {
                y += rise;
                rise = (rise - gravity) * .98;
                flight++;
            } while (flight < 40 && y > floor);
            double retention = Math.pow(.91, flight - 1);
            double carry = (1 - retention) / (1 - .91);
            double airTravel = .02548 * ((flight - 1) - .91 * carry) / (1 - .91);
            // Includes the sprint impulse and ground acceleration on the takeoff tick.
            Vec3 jumpInput = rot(0, player.getYRot()).scale(.2 + acceleration);
            Vec3 origin = player.position().subtract(Vec3.atCenterOf(ledge));
            for (int steps = 0, alternatives = 1; steps <= 4; steps++, alternatives *= 3) {
                double best = Double.POSITIVE_INFINITY;
                RunUpStep first = null;
                for (int keys = 0; keys < alternatives; keys++) {
                    Vec3 pos = origin, velocity = player.getDeltaMovement();
                    int sequence = keys;
                    for (int t = 0; t < steps; t++, sequence /= 3) {
                        Vec3 step = velocity.add(inputs[sequence % 3]);
                        pos = pos.add(step);
                        velocity = step.scale(drag);
                    }
                    Vec3 launch = velocity.add(jumpInput);
                    Vec3 landing = pos.add(launch.scale(1 + drag * carry)).add(forward.scale(airTravel));
                    double overhang = landing.dot(along) - .5;
                    double finalSpeed = launch.dot(along) * drag * retention + .02548 * .91 * carry;
                    // A bottom slab ends the opening jump two ticks earlier as the
                    // feet meet the full-height row. Reserve room for the next rebound.
                    double min = (lowerSlab ? .515 : .415) + 3.5 * Math.max(0, .258 - finalSpeed);
                    double max = player.getBbWidth() * .5 + finalSpeed / .91 - (lowerSlab ? .006 : .04);
                    double side = landing.dot(cross);
                    if (overhang < min || overhang > max || Math.abs(side) > .43) continue;
                    double cost = Math.abs(overhang - (lowerSlab ? .55 : .465)) + Math.abs(side) * .45;
                    if (Math.abs(side) > .15 && (side > 0) == placeRight) cost += .5;
                    if (cost >= best) continue;
                    best = cost;
                    first = steps == 0 ? RunUpStep.JUMP : switch (keys % 3) {
                        case 1 -> RunUpStep.FORWARD_LEFT;
                        case 2 -> RunUpStep.FORWARD_RIGHT;
                        default -> RunUpStep.FORWARD;
                    };
                }
                if (first != null) return first;
            }
            return null;
        }

        boolean readyOnLanding(ClientLevel world, LocalPlayer player, BlockPos footing) {
            if (!footing.equals(ledge)) return false;
            double overhang = player.position().subtract(Vec3.atCenterOf(ledge)).dot(outward.getUnitVec3()) - .5;
            return overhang >= launchOverhang(world, player, player.getY());
        }

        private double launchOverhang(ClientLevel world, LocalPlayer player, double feetY) {
            if (partial(world, player, ledge) && feetY < ledge.getY() + .99) return .435;
            return -.08;
        }

        static boolean bottomSlab(net.minecraft.world.level.Level world, BlockPos pos) {
            var state = world.getBlockState(pos);
            return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
        }

        /** Project the airborne footprint through the actual collision shapes, including overhead blocks. */
        static LandingSight landingSight(ClientLevel world, LocalPlayer player, float heading, double ahead, double runwayY) {
            AABB bounds = player.getBoundingBox();
            Vec3 velocity = player.getDeltaMovement();
            Vec3 forward = rot(0, heading);
            Vec3 input = forward.scale(player.isSprinting() ? .02548 : .0196);
            double gravity = player.getGravity();
            int levelCrossing = 0;
            Vec3 crossing = player.position();
            for (int ticks = 1; ticks <= 40; ticks++) {
                Vec3 travel = velocity.add(input);
                Vec3 step = Entity.collideBoundingBox(player, travel, bounds, world, List.of());
                bounds = bounds.move(step);
                Vec3 center = bounds.getCenter();
                Vec3 feet = new Vec3(center.x, bounds.minY, center.z);
                if (travel.y < 0 && step.y > travel.y + 1e-7)
                    return sightAt(world, player, forward, feet, ahead, ticks);
                if (levelCrossing == 0 && travel.y < 0 && feet.y <= runwayY) {
                    levelCrossing = ticks;
                    crossing = new Vec3(feet.x, runwayY, feet.z);
                }
                velocity = new Vec3(step.x * .91, ((step.y == travel.y ? step.y : 0) - gravity) * .98, step.z * .91);
            }
            // The row the opener will build does not exist in the world yet.
            return sightAt(world, player, forward, crossing, ahead, levelCrossing > 0 ? levelCrossing : 40);
        }

        private static LandingSight sightAt(ClientLevel world, LocalPlayer player, Vec3 forward, Vec3 feet, double ahead, int ticks) {
            var footing = new Surface(BlockPos.containing(feet.x, feet.y - .001, feet.z), feet.y);
            Vec3 sight = feet.add(forward.scale(ahead));
            Surface nearby = supportAt(world, player, sight, footing);
            double height = nearby == null ? footing.height() : nearby.height();
            double eye = feet.y + player.getEyePosition().y - player.getY();
            return new LandingSight(ticks, (float)Math.toDegrees(Math.atan2(eye - height, ahead)));
        }

        static boolean runwayContinues(ClientLevel world, LocalPlayer player, Surface footing, Vec3 rear, float laneYaw) {
            if (supportAt(world, player, rear, footing) != null) return true;
            Direction lane = Direction.fromYRot(laneYaw);
            if (Math.abs(Mth.wrapDegrees(laneYaw - lane.toYRot())) > 0.01f) return false;
            // The center of the feet can overhang the side while the player is still
            // standing on the runway. Check the supported strip at the same forward distance.
            BlockPos block = footing.block();
            boolean alongX = lane.getAxis() == Direction.Axis.X;
            double cross = alongX ? rear.z : rear.x;
            int cell = alongX ? block.getZ() : block.getX();
            if (cross >= cell && cross < cell + 1) return false;
            double inside = Mth.clamp(cross, cell + .001, cell + .999);
            Vec3 supportedRear = alongX ? new Vec3(rear.x, rear.y, inside) : new Vec3(inside, rear.y, rear.z);
            return supportAt(world, player, supportedRear, footing) != null;
        }

        static Surface supportAt(ClientLevel world, LocalPlayer player, Vec3 sample, Surface from) {
            BlockPos cell = BlockPos.containing(sample.x, from.block().getY(), sample.z);
            Surface best = null;
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos candidate = cell.above(dy);
                var shape = world.getBlockState(candidate).getCollisionShape(world, candidate);
                for (AABB box : shape.toAabbs()) {
                    double top = candidate.getY() + box.maxY;
                    double x = sample.x - candidate.getX(), z = sample.z - candidate.getZ();
                    if (x < box.minX || x > box.maxX || z < box.minZ || z > box.maxZ
                            || Math.abs(top - from.height()) > 0.601 || (best != null && top <= best.height())) continue;
                    // At a tread boundary, sample just inside this surface. A box centered
                    // on the seam would also collide with the neighboring, higher tread.
                    double px = candidate.getX() + Mth.clamp(x, box.minX + 0.002, box.maxX - 0.002);
                    double pz = candidate.getZ() + Mth.clamp(z, box.minZ + 0.002, box.maxZ - 0.002);
                    AABB headroom = new AABB(px - 0.001, top + 0.001, pz - 0.001,
                            px + 0.001, top + player.getBbHeight(), pz + 0.001);
                    if (world.noCollision(player, headroom)) best = new Surface(candidate, top);
                }
            }
            return best;
        }

        static OpeningLedge atTakeoff(BlockPos footing, LocalPlayer player, OpeningLedge runwayEnd) {
            Vec3 heading = rot(0, player.getYRot());
            OpeningLedge actual = along(footing, player, heading);
            if (runwayEnd == null || actual.outward != runwayEnd.outward) return actual;

            // At a seam vanilla reports one supporting block even when both rows
            // support the player. Keep the planned row if the jump is moving into it.
            Direction.Axis cross = actual.outward.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
            int offset = runwayEnd.ledge.get(cross) - footing.get(cross);
            if (Math.abs(offset) != 1 || !footing.relative(cross, offset).equals(runwayEnd.ledge)) return actual;
            var world = player.level();
            if (partial(world, player, footing) || partial(world, player, runwayEnd.ledge)
                    || !world.getBlockState(runwayEnd.ledge.relative(runwayEnd.outward)).canBeReplaced()) return actual;
            double edge = Math.max(footing.get(cross), runwayEnd.ledge.get(cross));
            AABB feet = player.getBoundingBox();
            if (feet.min(cross) >= edge || feet.max(cross) <= edge) return actual;
            double lateral = player.getDeltaMovement().get(cross);
            return lateral * offset > 0 && heading.get(cross) * offset >= 0 ? runwayEnd : actual;
        }

        private static OpeningLedge along(BlockPos pos, LocalPlayer player, Vec3 heading) {
            double tx = Math.abs(heading.x) < 1e-6 ? Double.POSITIVE_INFINITY
                    : (pos.getX() + (heading.x > 0 ? 1 : 0) - player.getX()) / heading.x;
            double tz = Math.abs(heading.z) < 1e-6 ? Double.POSITIVE_INFINITY
                    : (pos.getZ() + (heading.z > 0 ? 1 : 0) - player.getZ()) / heading.z;
            Direction xSide = heading.x > 0 ? Direction.EAST : Direction.WEST;
            Direction zSide = heading.z > 0 ? Direction.SOUTH : Direction.NORTH;
            Direction side = tx < tz ? xSide : zSide;
            Direction other = tx < tz ? zSide : xSide;
            // Near a runway corner the ray can cross into the adjacent runway block
            // before it crosses the exposed front face used by the four-block row.
            if (!player.level().getBlockState(pos.relative(side)).canBeReplaced()
                    && heading.dot(other.getUnitVec3()) > 0.7
                    && player.level().getBlockState(pos.relative(other)).canBeReplaced()) side = other;
            return new OpeningLedge(pos, side);
        }

        boolean canApproach(ClientLevel world, LocalPlayer player, float approachYaw) {
            Vec3 forward = rot(0, approachYaw);
            Vec3 normal = outward.getUnitVec3();
            double along = forward.dot(normal);
            if (along <= 0) return false;
            double toFace = Vec3.atCenterOf(ledge).subtract(player.getEyePosition()).dot(normal) + 0.5;
            // Preview the descending approach from beyond the ledge. The live click
            // repeats the raycast and the item-specific placement check from the real eye.
            for (double run : APPROACH_DISTANCES) {
                Vec3 point = player.getEyePosition().add(forward.scale((toFace + run) / along));
                Vec3 eye = new Vec3(point.x, ledge.getY() + 3.35, point.z);
                if (find(world, player, eye, approachYaw - 180, false) != null) return true;
            }
            return false;
        }

        Angles find(ClientLevel world, LocalPlayer player, Vec3 eye, float backYaw, boolean live) {
            return find(world, player, eye, backYaw, live, 0.5);
        }

        Angles find(ClientLevel world, LocalPlayer player, Vec3 eye, float backYaw, boolean live, double preferredHeight) {
            if (!(player.getMainHandItem().getItem() instanceof BlockItem)) return null;
            var face = new BridgeAim.Face(ledge, outward);
            VoxelShape shape = world.getBlockState(ledge).getShape(world, ledge, CollisionContext.of(player));
            boolean xNormal = outward.getAxis() == Direction.Axis.X;
            Vec3 back = rot(0, backYaw);
            double reach = player.blockInteractionRange();
            Angles best = null;
            double bestScore = Double.POSITIVE_INFINITY;
            for (AABB box : shape.toAabbs()) {
                double plane = outward.getAxisDirection() == Direction.AxisDirection.POSITIVE
                        ? box.max(outward.getAxis()) : box.min(outward.getAxis());
                double run = xNormal ? (ledge.getX() + plane - eye.x) / back.x : (ledge.getZ() + plane - eye.z) / back.z;
                if (!(run > 0)) continue;
                double lo = xNormal ? box.minZ : box.minX, hi = xNormal ? box.maxZ : box.maxX;
                double aligned = xNormal ? eye.z + back.z * run - ledge.getZ() : eye.x + back.x * run - ledge.getX();
                for (int i = -1; i < WIDTHS.length; i++) {
                    double width = i < 0 ? Mth.clamp(aligned, lo + 0.001, hi - 0.001) : lo + (hi - lo) * WIDTHS[i];
                    for (int j = -1; j < HEIGHTS.length; j++) {
                        double fraction = j < 0 ? preferredHeight : HEIGHTS[j];
                        double height = box.minY + (box.maxY - box.minY) * fraction;
                        Vec3 target = new Vec3(ledge.getX() + (xNormal ? plane : width), ledge.getY() + height,
                                ledge.getZ() + (xNormal ? width : plane));
                        Vec3 delta = target.subtract(eye);
                        if (delta.lengthSqr() > reach * reach) continue;
                        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
                        double score = Math.abs(Mth.wrapDegrees(yaw - backYaw)) + Math.abs(fraction - preferredHeight) * 0.01;
                        if (score >= bestScore) continue;
                        BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(delta.normalize().scale(reach)),
                                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                        if (!face.matches(hit) || hit.getLocation().distanceToSqr(target) > 1.0e-6
                                || !placeable(player, hit, live)) continue;
                        bestScore = score;
                        best = new Angles(yaw, (float) Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
                    }
                }
            }
            return best;
        }

        boolean placeable(LocalPlayer player, BlockHitResult hit, boolean live) {
            if (!(player.getMainHandItem().getItem() instanceof BlockItem item)) return false;
            var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit);
            if (!context.canPlace()) return false;
            context = item.updatePlacementContext(context);
            BlockPos destination = ledge.relative(outward);
            if (context == null || !context.getClickedPos().equals(destination)) return false;
            // At takeoff the player can still overhang the future placement cell.
            // Check that collision from the actual pose before sending the first Use.
            if (!live && player.getBoundingBox().intersects(new AABB(destination))) return true;
            return UseClick.placementState(item, context) != null;
        }
    }

    /** Predict visible block faces using ordinary movement before committing the next input. */
    static final class SpeedFinish {
        record Window(float low, float high) {}
        private final BridgeAim aim;
        private final Vec3[] eyes;
        private final AABB[] bodies;
        private final Vec3 heading;
        private final int touchdown;
        private final double reach;
        private final float sightFraction, preferredDip;

        SpeedFinish(BridgeAim aim, LocalPlayer player, float yaw, int coastTicks, int lateCoast, int brakeTicks, int sign,
                    float sightFraction, float preferredDip, Vec3[] turningInputs) {
            this.aim = aim;
            this.sightFraction = sightFraction;
            this.preferredDip = preferredDip;
            reach = player.blockInteractionRange();
            heading = rot(0, yaw);
            touchdown = player.onGround() ? 0 : FlatBridge.ticksToFloor(player, aim.ledge().getY() + 2);
            eyes = new Vec3[touchdown + 4];
            bodies = new AABB[eyes.length];
            Vec3 diagonal = rot(0, yaw + 180 - sign * 45);
            eyes[0] = player.getEyePosition();
            bodies[0] = player.getBoundingBox();
            Vec3 velocity = player.getDeltaMovement();
            for (int t = 1; t < eyes.length; t++) {
                double acceleration = t > touchdown ? 0.098 : .0196;
                Vec3 input = heading.reverse();
                if (t <= brakeTicks) input = input.add(heading.z * sign, 0, -heading.x * sign).normalize();
                if (t <= touchdown && (t <= coastTicks || t > touchdown - lateCoast)) acceleration = 0;
                Vec3 movement = turningInputs != null && t <= turningInputs.length && acceleration != 0 && t <= touchdown
                        ? turningInputs[t - 1] : input.scale(acceleration);
                // A press is consumed before movement. From the first Classic use
                // onward the entire placement phase holds the mirrored diagonal.
                if (turningInputs != null && t >= turningInputs.length)
                    movement = diagonal.scale(t > touchdown ? .098 : .0196);
                if (t <= touchdown && t > touchdown - lateCoast) movement = Vec3.ZERO;
                Vec3 step = velocity.add(movement);
                if (t >= touchdown) step = new Vec3(step.x, aim.ledge().getY() + 2 - bodies[t-1].minY, step.z);
                eyes[t] = eyes[t-1].add(step);
                bodies[t] = bodies[t-1].move(step);
                double drag = t > touchdown ? 0.546 : 0.91;
                velocity = new Vec3(step.x * drag, (step.y - 0.08) * 0.98, step.z * drag);
            }
        }

        double landingAdvance() {
            return bodies[touchdown].getCenter().subtract(Vec3.atCenterOf(aim.ledge())).dot(aim.outward().getUnitVec3());
        }

        int ticksToLanding() { return touchdown; }

        double sideExitCost(int sign, boolean centered) {
            Vec3 row = aim.outward().getUnitVec3();
            Vec3 side = new Vec3(-row.z * sign, 0, row.x * sign);
            Vec3 relative = bodies[touchdown].getCenter().subtract(Vec3.atCenterOf(aim.ledge()));
            double velocity = touchdown == 0 ? 0 : .91 * eyes[touchdown].subtract(eyes[touchdown - 1]).dot(side);
            double exit = relative.dot(side) + 3 * velocity;
            if (centered) return .12 * Math.abs(exit) + 2 * Math.max(0, Math.abs(exit) - .25);
            return 3 * Math.max(0, -.20 - exit) + 3 * Math.max(0, exit - .62);
        }

        double forwardSpeedAtLanding() {
            if (touchdown == 0) return 0;
            return eyes[touchdown].subtract(eyes[touchdown - 1]).dot(aim.outward().getUnitVec3()) * .91;
        }

        record ClassicLook(float pitch, int turnTicks, float dip, boolean capLast, int dipFrom, int dipUntil,
                           int fourthTick) {
            boolean gradualDip() { return dipFrom < fourthTick; }
        }

        enum FirstContact { EXACT, WIDEST }

        ClassicLook classicLook(int entryTicks, FirstContact contact) {
            ClassicLook look = classicLook(entryTicks, false, false, contact);
            if (entryTicks == 0 || (look != null && (contact != FirstContact.EXACT || look.dipUntil() == entryTicks + 4))) return look;
            ClassicLook otherOrder = classicLook(entryTicks, true, false, contact);
            if (otherOrder != null && (look == null || otherOrder.dipUntil() < look.dipUntil())) look = otherOrder;
            if (look == null) look = classicLook(entryTicks, false, true, contact);
            if (look == null) look = classicLook(entryTicks, true, true, contact);
            return look;
        }

        private ClassicLook classicLook(int entryTicks, boolean capLast, boolean allowLanding, FirstContact contact) {
            int[] order = capLast ? new int[]{0, 1, 2, 3, 4} : new int[]{0, 1, 2, 4, 3};
            boolean supported = touchdown > 0 && (supports(bodies[touchdown-1], aim.speedFace(2).destination())
                    || capLast && supports(bodies[touchdown-1], aim.speedFace(3).destination()));
            int limit = touchdown + (allowLanding && supported ? 1 : 0);
            Window[][] windows = new Window[order.length][limit];
            for (int index = 0; index < order.length; index++) {
                var face = aim.speedFace(order[index]);
                AABB block = new AABB(face.destination());
                for (int tick = index; tick < limit; tick++) {
                    if (tick == touchdown && index != order.length - 1) continue;
                    if ((entryTicks > 0 ? bodies[tick].inflate(.035, 0, .035) : bodies[tick]).intersects(block)) continue;
                    Window fit = entryTicks > 0
                            ? window(aim, face, eyes[tick], heading, reach, .045, .06)
                            : window(face, eyes[tick]);
                    windows[index][tick] = fit;
                }
            }
            // Plan the high sight and the final dip together. The first four real
            // contacts share one angle. The last samples a slightly steeper ray.
            int firstTick = entryTicks == 0 ? 2 : entryTicks - 1;
            int earliestTick = entryTicks == 0 ? 0 : firstTick;
            for (int first = firstTick; first >= earliestTick; first--) {
                for (int end = first + 4; end < limit; end++) {
                    Window last = windows[4][end];
                    if (last == null) continue;
                    for (int fourth = end - 1; fourth >= first + 3; fourth--) {
                        Window penultimate = windows[3][fourth];
                        if (penultimate == null) continue;
                        ClassicLook best = fitFirstThree(windows, first, fourth, end, capLast, contact, entryTicks == 0);
                        if (best != null) return best;
                    }
                }
            }
            return null;
        }

        private ClassicLook fitFirstThree(Window[][] windows, int first, int fourth, int end,
                                          boolean capLast, FirstContact contact, boolean allowEarlyDip) {
            Window penultimate = windows[3][fourth], last = windows[4][end];
            ClassicLook best = null, gradual = null;
            float bestMargin = 0;
            int lastFirst = contact == FirstContact.EXACT ? first : fourth - 3;
            for (int t = first; t <= lastFirst; t++) {
                Window firstFace = windows[0][t];
                if (firstFace == null) continue;
                for (int second = t+1; second < fourth-1; second++) {
                    Window w2 = windows[1][second];
                    if (w2 == null) continue;
                    for (int third = second+1; third < fourth; third++) {
                        Window w3 = windows[2][third];
                        if (w3 == null) continue;
                        float baseLow = Math.max(firstFace.low, Math.max(w2.low, w3.low));
                        float baseHigh = Math.min(firstFace.high, Math.min(w2.high, w3.high));
                        if (baseLow >= baseHigh) continue;
                        float low = Math.max(baseLow, penultimate.low), high = Math.min(baseHigh, penultimate.high);
                        if (allowEarlyDip && gradual == null && entryCanDip(baseLow, baseHigh, penultimate, last)) {
                            gradual = fitGradualDip(baseLow, baseHigh, penultimate, last, t, third, fourth, end, capLast);
                        }
                        // Prefer a modest dip. A tight face may permit less; both endpoints must fit.
                        if (low > high || low > last.high) continue;
                        float dip = Math.min(12, Math.max(0, Math.min(last.high - low,
                                Math.max(preferredDip, last.low - high + .8f))));
                        low = Math.max(low, last.low - dip);
                        high = Math.min(high, last.high - dip);
                        if (high - low <= bestMargin) continue;
                        bestMargin = high - low;
                        best = new ClassicLook(low + sightFraction * (high - low), t + 1, dip, capLast, fourth + 1,
                                end + 1, fourth + 1);
                    }
                }
            }
            return best != null ? best : gradual;
        }

        private static boolean entryCanDip(float low, float high, Window fourth, Window last) {
            return low <= fourth.high && low <= last.high && high + 12 >= last.low;
        }

        /** Keep a fixed pitch through contact three, then follow one downward curve through four and five. */
        private ClassicLook fitGradualDip(float low, float high, Window fourth, Window last,
                                          int firstTick, int thirdTick, int fourthTick, int endTick, boolean capLast) {
            double t = (fourthTick - thirdTick) / (double)(endTick - thirdTick);
            double progress = t * t * (3 - 2 * t);
            // At the last two contacts the pitch must be base + progress*dip and base + dip.
            // Intersect the allowed separations for each pair of face windows first.
            double minDip = Math.max(0, Math.max(last.low - high,
                    Math.max((fourth.low - high) / progress, (last.low - fourth.high) / (1 - progress))));
            double maxDip = Math.min(12, Math.min(last.high - low,
                    Math.min((fourth.high - low) / progress, (last.high - fourth.low) / (1 - progress))));
            if (minDip >= maxDip) return null;
            double margin = .2 * (maxDip - minDip);
            float dip = (float)Math.clamp(preferredDip, minDip + margin, maxDip - margin);
            float lo = (float)Math.max(low, Math.max(fourth.low - progress * dip, last.low - dip));
            float hi = (float)Math.min(high, Math.min(fourth.high - progress * dip, last.high - dip));
            if (hi <= lo) return null;
            return new ClassicLook(lo + sightFraction * (hi - lo), firstTick + 1, dip, capLast, thirdTick + 1,
                    endTick + 1, fourthTick + 1);
        }

        // Ease from the fourth contact through the fifth, then carry that rate into the turnout.
        static double placementProgress(double t, double ease) {
            return t*t*t * (1 - (1-ease)*t*(1-t));
        }

        static double placementSlope(double t, double ease) {
            return t*t * (3 + (1-ease)*t*(5*t - 4));
        }

        static double placementAcceleration(double t, double ease) {
            return t * (6 + (1-ease)*t*(20*t - 12));
        }

        private boolean supports(AABB body, BlockPos pos) {
            return pos.getY() == aim.ledge().getY() + 1 && body.maxX > pos.getX() && body.minX < pos.getX() + 1
                    && body.maxZ > pos.getZ() && body.minZ < pos.getZ() + 1;
        }

        private Window window(BridgeAim.Face face, Vec3 eye) {
            return window(face, eye, .035);
        }

        private Window window(BridgeAim.Face face, Vec3 eye, double inset) {
            return window(aim, face, eye, heading, reach, inset);
        }

        static Window window(BridgeAim aim, BridgeAim.Face face, Vec3 eye, Vec3 heading, double reach, double inset) {
            return window(aim, face, eye, heading, reach, inset, .02);
        }

        static Window window(BridgeAim aim, BridgeAim.Face face, Vec3 eye, Vec3 heading, double reach, double inset, double sideInset) {
            Vec3 outward = aim.outward().getUnitVec3();
            Vec3 front = Vec3.atCenterOf(face.anchor()).add(outward.scale(0.5));
            double toward = -heading.dot(outward);
            double run = eye.subtract(front).dot(outward) / toward;
            boolean top = face.side() == Direction.UP;
            if (toward <= 0 || run <= 0 && !top) return null;
            double drop = eye.y - face.anchor().getY() - 1;
            double near = top ? Math.max(0.001, run + inset / toward) : run;
            double far = top ? run + (1 - inset) / toward : run;
            if (far <= near && top || far <= 0 || drop <= 0) return null;
            boolean alongX = aim.outward().getStepX() == 0;
            double start = alongX ? eye.x - face.anchor().getX() : eye.z - face.anchor().getZ();
            double drift = alongX ? heading.x : heading.z;
            if (Math.abs(drift) > 0.0001) {
                double lo = (sideInset - start) / drift, hi = (1 - sideInset - start) / drift;
                near = Math.max(near, Math.min(lo, hi));
                far = Math.min(far, Math.max(lo, hi));
            } else if (start < sideInset || start > 1 - sideInset) return null;
            if (far < near || near * near + drop * drop > reach * reach) return null;
            double lo = Math.toDegrees(Math.atan2(drop + (top ? 0 : inset), far));
            double hi = Math.toDegrees(Math.atan2(drop + (top ? 0 : 1 - inset), near));
            return new Window((float)lo + 0.08f, (float)hi - 0.08f);
        }
    }

    static final class SprintBridge {

        public static final BridgeCycle CYCLE = new BridgeCycle();
        static Hold activate, unbraked, flats, queueMissKey, normals;
        private static boolean normalRun, hopJump, hopAir, hopGround;
        private static final int[] HOP_ORDER = {0, 1, 2, 4, 3};
        private static final int[] HOP_SHORT = {0, 1, 2};
        private static int[] hopOrder = HOP_SHORT;
        private static int hop, hopWait, hopIndex;
        private static BlockPos hopEnd, hopLedge;
        private static Direction hopOut;
        private static BridgeAim.Face hopFace;
        private static double hopHeight;
        private static float hopBias;
        private static long hopTurnEnd;
        private static LocalPlayer queuedMissPlayer;
        private static boolean missThisSegment, missedClick;
        private static long missStart = -1, missExit;
        private static float missYaw, missPitch, missOffset;
        static final BlockStackCycle blockStacks = new BlockStackCycle();
        static boolean changeBlocks;
        static boolean centeredSelected;
        private static boolean centeredClassic;
        private static String openingUseIssue;
        private static String lastOpenerResult = "No attempt yet";
        static final int DEFAULT_PLACEMENT_TURN = 94;
        static int placementTurnAmount = DEFAULT_PLACEMENT_TURN;
        private static int segmentTurnAmount;
        private static boolean segmentPlacementTurn;
        private static double placementEase;
        private static long sideAirEnd, approachSideTick, approachBackTick;
        private static long lastUseTick = Long.MIN_VALUE;
        private static long clientTick;
        private static boolean drainingTickInputs;
        static boolean placeRight, steeringLeft;
        // Positive yaw is right. The return and placement turns use opposite signs.
        private static int returnSign = 1;
        private static boolean finishOnThisTick;
        private static int finishWait;
        private static boolean opener = true, flatJump, queuedFlat, flatWasHeld, shapedSpeed, flatCoast;
        private enum GainPhase { OFF, AFTER_SIX, BUILDING }
        private static GainPhase gainPhase = GainPhase.OFF;
        private static final float PACKED_ANGLE = 360f / 256;
        private static float gainForwardYaw, gainForwardPitch;
        private static boolean flatSpeed, recoveringAfterFlat;
        private static boolean secondSpeedAfterFlat, straightPlacement;
        private static FlatBridge flat;
        private static OpeningLedge openingLedge, openingRunwayEnd, setupLedge;
        private static OpeningLedge.RunUpStep setupStep = OpeningLedge.RunUpStep.FORWARD;
        private static final int FLAT_BLOCKS = 4;
        private static boolean openingFlatChain;
        private static boolean waitForRelease;
        private static BridgeAim bridgeAim;
        private static BridgeAim.Face targetFace;
        private static ClientLevel world;
        private static LocalPlayer runner;
        private static BlockPos takeoff, firstFace, candidate;
        private static Direction firstSide;
        private static BlockState beforeUse;
        private static final Set<BlockPos> placed = new HashSet<>();
        private static float forwardYaw, forwardPitch, placementYaw, speedForwardEnd;
        private static boolean firstClick, tapAttempted;
        private static LandingPreview preview;
        private static LandingPreview.Tap pendingTap;
        private static float fixedPitch;
        private static final TurnPath sweep = new TurnPath();
        private static final TurnKeys turnKeys = new TurnKeys();
        private static final ClickCadence clicks = new ClickCadence();
        private static long tickSample, sample;
        private static boolean usedGain, leavingGain;
        private static boolean facingBack, returning, inputReady, beforePhysics;
        private static float classicPitch;
        private static BlockPos confirmedLaunch;
        private static long speedCoastUntil, classicBrakeUntil;
        private static long coastBeforeLanding = Long.MAX_VALUE, coastLandingEnd;
        private static float sideBias, flatEntryYaw, speedYaw;
        private static double strokeLean, leanFrom, leanTo;
        private static int leanStep, leanLength;
        private static final float[] faceHeights = new float[6];
        private static FlatLine flatLine;
        private static FlatLine.Entry flatEntry;
        private static long flatTurnEnd;
        private static float flatTurnPitch;
        private static double flatEntryRate, openingFloor, openingCornerRadius;
        private static long flatStrokeSample, flatStrokeWall;
        private static double returnPeak, returnPitchBow, placementPeak, openingLift, rowBow;
        private static boolean openingLowered, counterNext;
        private static long raisedAt, dropAt;
        private static int requestedHold;
        private static Vec3 highPoint;
        private static float headingBias;
        private static int turnSamples;
        private static final int STEP = TurnPath.SAMPLES_PER_TICK;
        private static boolean ordinarySpeed, classicAfterFlat, earlyClassicAfterFlat, capLast, gradualFinalDip;
        private static float finalDip, finalYawLead, finalDipFromYaw;
        private static long finalLeadStart, finalLeadEnd;
        private static final SpeedPitch pitchArc = new SpeedPitch();
        private static float sightFraction, preferredDip;
        private static double firstFaceFraction;
        private static final double MIN_FOOT_OVERLAP = .018;
        private static final double FOOT_OVERLAP_VARIATION = .03;
        private static double landingInset, nextClassicInset;
        private static boolean buildingLandingMomentum;
        private static long finalDipStart, finalDipEnd;
        private static boolean earlyFlatContacts, rebuildClassic;
        private static long speedEntryContact;
        private static long pendingEntryStart = -1;
        private static float pendingEntryPitch;
        private static boolean tightRebound, reboundDiagonal, reboundAirDiagonal, reboundAirBack, reboundAirSide;
        private static final int ENTRY_TICKS = 3;
        private static final int FIRST_CONTACT_TICKS = 4;
        private static double speedStrokeMix;

        public static void tickLook() {
            ++clientTick;
            drainingTickInputs = true;
            if (queueNextTickSelected() && held() && flatJump && CYCLE.backward()) {
                // All contacts from this interval see the same eye position until the next movement.
                advance(tickSample + STEP - 1);
            }
            tickSample += STEP;
            beforePhysics = true;
            advance(tickSample);
            if (held() && hop == 0 && flatJump && CYCLE.stage() == BridgeCycle.Stage.LANDING && runner.onGround() && overlapsFlatEnd()) {
                // A last contact after the landing move can put the last block under the feet.
                // supportingBlockPos still identifies the previous block until the next move.
                confirmedLaunch = flat.block(FLAT_BLOCKS);
                CYCLE.tick(true, runner.getDeltaMovement().y, false, true, false);
                startSegment();
            }
            beforePhysics = false;
            drainingTickInputs = false;
        }

        public static boolean controlsLook() {
            return held() && (hop > 0 || sweep.active() || CYCLE.backward() || pitchArc.active() && (opener || openingLedge != null));
        }

        public static void frameLook(Minecraft client) {
            UseClick.update(client);
            if (!held()) return;
            advance(tickSample + Math.min(STEP - 1, (int) (client.getDeltaTracker().getGameTimeDeltaPartialTick(false) * STEP)));
        }

        private static void advance(long now) {
            now = Math.max(sample, now);
            if (held() && missStart >= 0) {
                sample = now;
                animateMiss();
                return;
            }
            if (!held() || usedGain) {
                sample = now;
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (queueNextTickSelected() && !drainingTickInputs && flatJump && CYCLE.backward()
                    && flatLine != null && !flatLine.hasContactSchedule()) {
                // A free-running stroke has no explicit face times to interpolate between.
                long span = Math.clamp(clicks.nextContact() - tickSample, 0L, (long) STEP);
                long elapsed = Math.clamp(now - tickSample, 0L, (long) STEP);
                now = Math.max(sample, tickSample + elapsed * span / STEP);
            }
            if (flatJump && (!queueNextTickSelected() || drainingTickInputs)) {
                while (CYCLE.backward() && clicks.nextContact() <= now) {
                    long press = clicks.nextContact();
                    sample = Math.max(sample, press);
                    clicks.consume();
                    applySample(client, press);
                    boolean due = inputReady && (flatLine == null
                            || flatLine.contactDue(placed.size() - (openingLedge == null ? 1 : 0), press));
                    KeyMapping use = client.options.keyUse;
                    boolean delivered = !missThisSegment && UseClick.press(client);
                    boolean bound = delivered && use.consumeClick();
                    if (due) {
                        if (bound || missThisSegment) useIfReady(client);
                        else noteOpeningIssue(delivered ? "Use binding missed the press" : UseClick.lastBlocker());
                    }
                    if (!held() || missStart >= 0) break;
                }
            }
            sample = now;
            if (held()) {
                if (missStart >= 0) animateMiss();
                else applySample(client);
            }
        }

        private static void applySample(Minecraft client) {
            applySample(client, Long.MAX_VALUE);
        }

        private static void applySample(Minecraft client, long press) {
            if (pendingEntryStart >= 0 && sample >= pendingEntryStart) {
                long start = pendingEntryStart;
                pendingEntryStart = -1;
                if (sweep.active()) applyLook(sweep.yawAt(start), pitchArc.active() ? pitchArc.at(start) : sweep.pitchAt(start));
                beginSpeedEntry(start, pendingEntryPitch);
            }
            boolean joiningFlat = flatJump && facingBack && flatLine == null && flatTurnEnd > 0;
            if (sweep.active() || pitchArc.active() || joiningFlat) {
                float pitch = pitchArc.active() ? pitchArc.at(sample)
                        : sweep.active() ? sweep.pitchAt(sample) : runner.getXRot();
                if (joiningFlat) {
                    double ticks = (sample - flatTurnEnd) / (double)STEP;
                    if (ticks >= 0) {
                        pitch = flatTurnPitch + (float)(flatEntryRate * STEP * ticks / (1 + ticks * .5));
                    } else if (openingLedge != null && highPoint != null && sweep.active()) {
                        pitch = sweep.openingCornerPitch(sample, pitch, openingCornerRadius, flatEntryRate);
                    } else if (ticks > -1) {
                        double u = 1 + ticks;
                        pitch += (float)(flatEntryRate * STEP * ticks * u*u*(3-2*u));
                    }
                }
                applyLook(sweep.active() ? sweep.yawAt(sample) : runner.getYRot(), pitch);
                if (sweep.active() && sweep.finished(sample)) sweep.clear();
            }
            if (pitchArc.active() && pitchArc.finished(sample)) pitchArc.clear();
            if (finalDipStart >= 0 && placed.size() >= 3 && ordinarySpeed && CYCLE.backward() && !returning && !sweep.active()) {
                double t = Math.clamp((sample - finalDipStart) / (double)Math.max(1, finalDipEnd - finalDipStart), 0, 1);
                float pitch = gradualFinalDip || placed.size() >= 4 ? classicPitch + finalDip * (float)(t*t*(3-2*t)) : classicPitch;
                applyLook(lastBlockYaw(sample), pitch);
            }
            if (highPoint != null && !openingLowered && CYCLE.stage() == BridgeCycle.Stage.BRIDGE_FLIGHT && sample >= dropAt) {
                beginOpeningStroke();
            }
            if (flatLine != null && (CYCLE.backward() || CYCLE.stage() == BridgeCycle.Stage.BRIDGE_FLIGHT)) {
                long pose = sample;
                long wall = press == Long.MAX_VALUE || !queueNextTickSelected() ? sample : press + Math.floorMod(-press, (long)STEP);
                // A queued press can observe a tick boundary before the last
                // render sample of the preceding tick is drained.
                flatStrokeWall = Math.max(flatStrokeWall, wall);
                if (queueNextTickSelected() && flatLine.hasContactSchedule()) {
                    pose = flatLine.queuedSample(wall, press);
                }
                flatStrokeSample = Math.max(flatStrokeSample, pose);
                float pitch = flatLine.pitch(flatStrokeSample);
                if (flatEntry != null) {
                    if (flatStrokeWall < flatEntry.end()) pitch = flatEntry.pitch(flatStrokeWall);
                    else flatEntry = null;
                }
                applyLook(flatLine.yaw(pitch), pitch);
            }
        }

        public static void nextInputs(Minecraft client) {
            inputReady = false;
            boolean wasPlacing = CYCLE.backward();
            beforePick(client);
            if (held() && flatJump && CYCLE.backward()) {
                if (!wasPlacing && flatLine == null) {
                    if (queueNextTickSelected() && openingLedge == null) clicks.start(tickSample + STEP, 1);
                    else clicks.start(sample);
                }
                inputReady = true;
                advance(sample);
            }
        }

        private static void useIfReady(Minecraft client) {
            if (!CYCLE.backward()) return;
            if (client.player.isUsingItem() || client.gui.overlay() != null) {
                noteOpeningIssue(client.player.isUsingItem() ? "Already using an item" : "Game overlay was open");
                return;
            }
            UseClick.pick(client);
            if (!beforeInput(client)) return;
            UseClick.use(client);
            afterInput(client);
        }

        public static void queueUse(Minecraft client) {
            UseClick.release(client);
            if (hop > 0) {
                hopUse(client);
                return;
            }
            if (flatJump || missStart >= 0 || lastUseTick == clientTick) return;
            candidate = null;
            if (!held() || !CYCLE.backward() || client.player.isUsingItem() || client.gui.overlay() != null
                    || client.options.keyUse.isDown()) return;
            UseClick.pick(client);
            if (!beforeInput(client)) return;
            if (!UseClick.press(client)) candidate = null;
        }

        public static void finishUse(Minecraft client) {
            if (candidate == null) return;
            beforePhysics = true;
            afterInput(client);
            beforePhysics = false;
        }

        public static boolean keyState(KeyMapping key, boolean physical) {
            Minecraft client = Minecraft.getInstance();
            if (runner == null || client == null || client.options == null) return physical;
            var options = client.options;
            if (key != options.keyUp && key != options.keyDown && key != options.keyLeft
                    && key != options.keyRight && key != options.keySprint && key != options.keyJump) return physical;
            if (!held() || !CYCLE.moving()) return physical;
            if (hop > 0) return hopKey(key, options);
            if (ordinarySpeed && !runner.onGround() && landingCoastAt(tickSample)
                    && key != options.keyJump && key != options.keySprint) return false;
            if (ordinarySpeed && tickSample == approachSideTick && !coastingSpeed() && !placingClassicDiagonal()) {
                if (key == options.keyUp || key == options.keyDown) return false;
                if (key == options.keyRight || key == options.keyLeft)
                    return key == (returnSign > 0 ? options.keyRight : options.keyLeft);
            }
            if (ordinarySpeed && ((tickSample == approachBackTick && !coastingSpeed() && !placingClassicDiagonal())
                    || returning && !runner.onGround() && !CYCLE.jump() && placed.size() == 5)) {
                if (key == options.keyDown) return true;
                if (key == options.keyUp || key == options.keyLeft || key == options.keyRight) return false;
            }
            if (placingClassicDiagonal()) {
                if (key == options.keyUp) return false;
                if (key == options.keyDown) return true;
                if (key == options.keyLeft || key == options.keyRight)
                    return !straightPlacement && key == (returnSign > 0 ? options.keyRight : options.keyLeft);
            }
            if (key == options.keyUp) return forward();
            if (key == options.keyDown) return backwardKey();
            if (key == options.keyJump) return jumpKey();
            if (key == options.keySprint) return true;
            if (CYCLE.stage() == BridgeCycle.Stage.RUN_UP && (setupStep == OpeningLedge.RunUpStep.FORWARD_LEFT
                    || setupStep == OpeningLedge.RunUpStep.FORWARD_RIGHT))
                return key == (setupStep == OpeningLedge.RunUpStep.FORWARD_LEFT ? options.keyLeft : options.keyRight);
            if (steeringSideways()) return key == (steeringLeft ? options.keyLeft : options.keyRight);
            if (strafe() > 0) return key == (returnSign > 0 ? options.keyLeft : options.keyRight);
            return physical;
        }

        public static boolean jumpKey() { return CYCLE.jump(); }

        private static double turnAngle() {
            return Math.abs(Mth.wrapDegrees(runner.getYRot() - forwardYaw));
        }
        private static boolean steering() {
            return !usedGain && takeoff != null && (sweep.active() || facingBack || returning);
        }
        private static boolean placingClassicDiagonal() {
            return ordinarySpeed && CYCLE.backward() && !returning && speedEntryContact > 0
                    && sample >= speedEntryContact && placed.size() < 5;
        }

        private static boolean coastingSpeed() {
            return ordinarySpeed && CYCLE.backward()
                    && !runner.onGround() && coastAt(tickSample);
        }

        private static boolean coastAt(long at) {
            return at <= speedCoastUntil || landingCoastAt(at);
        }

        private static boolean landingCoastAt(long at) {
            return at >= coastBeforeLanding && at <= coastLandingEnd;
        }

        public static boolean backwardKey() {
            if (coastingSpeed()) return false;
            return steering() ? turnKeys.back() : CYCLE.backward();
        }
        private static boolean steeringSideways() {
            if (!runner.onGround() && !coastingSpeed() && approachSideSector(turnAngle(), tickSample) > 0) return true;
            if (tightRebound && reboundDiagonal && returning && runner.onGround() && CYCLE.jump()) return true;
            return !coastingSpeed() && steering() && turnKeys.right();
        }

        private static int approachSideSector(double angle, long time) {
            if (!ordinarySpeed || time > sideAirEnd || angle >= 67.5) return 0;
            return angle < 32 ? 1 : 2;
        }

        private static void beginTurnKeys(boolean toPlacement) {
            steeringLeft = returnSign < 0;
            turnKeys.begin(sample, toPlacement, turnAngle());
        }

        static void queueMiss() { queuedMissPlayer = Minecraft.getInstance().player; }
        static boolean missQueued() { return queuedMissPlayer != null; }

        static boolean queueNextTickSelected() {
            return true;
        }

        private static String lastSpeed;
        private static int lastSpeedBlocks;

        static String lastSpeed() {
            return lastSpeed == null ? "None yet" : lastSpeed + " / " + lastSpeedBlocks + " blocks";
        }

        static String lastOpener() {
            return lastOpenerResult == null ? "In progress" : lastOpenerResult;
        }

        private static void noteOpeningIssue(String reason) {
            if (openingLedge != null && openingUseIssue == null) openingUseIssue = reason;
        }

        public static boolean forward() {
            if (ordinarySpeed && !runner.onGround() && approachSideSector(turnAngle(), tickSample) == 2) return false;
            return !coastingSpeed() && !(flatJump && CYCLE.stage() == BridgeCycle.Stage.BRIDGE_FLIGHT && flatCoast)
                    && (steering() ? turnKeys.forward() : !CYCLE.backward());
        }

        public static int strafe() {
            return !usedGain && CYCLE.backward() && backwardKey() && !steeringSideways() && !unbraked.isDown() && (!flatJump && !flatSpeed && tickSample <= classicBrakeUntil) ? 1 : 0;
        }

        private static boolean activeWorld(Minecraft client) {
            return activate != null && client.isWindowActive()
                    && client.gui.screen() == null && !client.isPaused()
                    && client.player != null && client.level != null && client.player.isAlive()
                    && client.getCameraEntity() == client.player && !client.player.isSpectator()
                    && !client.player.isPassenger() && !client.player.getAbilities().flying;
        }

        public static boolean held() {
            Minecraft client = Minecraft.getInstance();
            return runner != null && runner == client.player && world == client.level && activeWorld(client);
        }

        private static void clear() {
            missThisSegment = false;
            missStart = -1;
            if (runner != null && lastOpenerResult == null) {
                lastOpenerResult = placed.size() + "/4  " + (openingUseIssue == null ? "Run interrupted" : openingUseIssue);
            }
            pendingEntryStart = -1;
            tightRebound = false;
            normalRun = hopJump = false;
            hop = 0;
            hopFace = null;
            blockStacks.reset();
            openingUseIssue = null;
            confirmedLaunch = null;
            CYCLE.reset();
            segmentPlacementTurn = false;
            pitchArc.clear();
            sweep.clear();
            facingBack = returning = inputReady = false;
            highPoint = null;
            counterNext = false;
            headingBias = 0;
            clicks.start(sample);
            placed.clear();
            takeoff = firstFace = candidate = null;
            firstSide = null;
            beforeUse = null;
            firstClick = tapAttempted = false;
            pendingTap = null;
            preview = null;
            opener = true;
            usedGain = leavingGain = classicAfterFlat = rebuildClassic = false;
            flatJump = queuedFlat = flatWasHeld = shapedSpeed = flatCoast = finishOnThisTick = false;
            gainPhase = GainPhase.OFF;
            recoveringAfterFlat = false;
            flatSpeed = false;
            bridgeAim = null;
            targetFace = null;
            flat = null;
            flatLine = null;
            flatEntry = null;
            flatTurnEnd = 0;
            openingLedge = null;
            openingRunwayEnd = setupLedge = null;
            openingFlatChain = false;
            setupStep = OpeningLedge.RunUpStep.FORWARD;
            runner = null;
            world = null;
        }

        private static void beforePick(Minecraft client) {
            if (queueMissKey != null) while (queueMissKey.consumeClick()) queueMiss();
            if (queuedMissPlayer != client.player) queuedMissPlayer = null;
            // This binding is level-triggered. Drain its vanilla press counter as well.
            if (activate != null) while (activate.consumeClick()) { }
            if (unbraked != null) while (unbraked.consumeClick()) { }
            boolean flatPress = false;
            if (flats != null) while (flats.consumeClick()) flatPress = true;
            if (activate != null && !activate.isDown() && (normals == null || !normals.isDown())) waitForRelease = false;
            if (!activeWorld(client)) {
                if (runner != null) clear();
                return;
            }
            if (runner != null && (runner != client.player || world != client.level)) clear();
            if (missStart >= 0) {
                tryLateClick(client);
                return;
            }
            boolean mainHeld = activate.isDown() || normals != null && normals.isDown();
            boolean flatHeld = flats.isDown();
            if (runner == null) {
                if (!mainHeld || waitForRelease || !client.player.onGround()) return;
                lastOpenerResult = null;
                normalRun = !activate.isDown();
                if (changeBlocks) blockStacks.update(client.player.getInventory(), clientTick);
                float initialYaw = client.player.getYRot();
                Direction lane = client.player.getDirection();
                float laneYaw = near(initialYaw, lane.toYRot());
                float laneAngle = Math.abs(laneYaw - initialYaw);
                // A view closer to straight than to diagonal indicates a cardinal row.
                // With an oblique run-up the sideways sprint impulse can otherwise
                // carry the first four contacts past that row, even on a wide platform.
                boolean align = laneAngle <= 22.5f;
                // Probe the same lane the approach will travel. An off-center view
                // can point off the side of a narrow runway before the turn begins.
                var upcoming = OpeningLedge.upcoming(client.level, client.player, align ? laneYaw : initialYaw);
                boolean followLane = align && upcoming != null && upcoming.outward() == lane;
                float approachYaw = followLane ? upcoming.approachYaw(client.player, laneYaw) : initialYaw;
                if (upcoming != null && !upcoming.canApproach(client.level, client.player, approachYaw)) {
                    logOpeningStop(client, "No placeable face from the runway");
                    waitForRelease = true;
                    return;
                }
                runner = client.player;
                world = client.level;
                openingRunwayEnd = followLane ? upcoming : null;
                setupLedge = upcoming;
                forwardYaw = followLane ? laneYaw : initialYaw;
                int approachTicks = followLane && laneAngle > 15 ? 3 : 5;
                sweep.begin(sample, STEP * approachTicks, runner.getYRot(), runner.getXRot(), approachYaw, runner.getXRot());
                sweep.useEvenSpeed(.45);
                if (upcoming != null && runner.mainSupportingBlockPos.filter(upcoming.ledge()::equals).isPresent()
                        && OpeningLedge.partial(world, runner, upcoming.ledge())) {
                    CYCLE.approachLedge();
                }
            }
            // One tap requests one segment. A held modifier is sampled again at each takeoff.
            if (!flatWasHeld && (flatPress || flatHeld)) queuedFlat = true;
            flatWasHeld = flatHeld;
            if (CYCLE.stage() == BridgeCycle.Stage.STOPPED) {
                queuedFlat = false;
                if (!mainHeld) {
                    clear();
                    return;
                }
            }
            if (hop > 0) {
                hopTick(mainHeld);
                return;
            }
            boolean finish = CYCLE.canFinishOnRelease() || (flatJump && CYCLE.stage() == BridgeCycle.Stage.BRIDGE_TAKEOFF);
            if (!mainHeld && !flatHeld && !finish && !queuedFlat) {
                clear();
                return;
            }
            // Spend any extra runway before the setup jump, so the 4BF can jump on touchdown.
            if (opener && CYCLE.stage() == BridgeCycle.Stage.RUN_UP && runner.onGround()) {
                float approach = sweep.active() ? sweep.yaw(1) : runner.getYRot();
                if (setupLedge == null) setupLedge = OpeningLedge.upcoming(world, runner, approach);
                if (setupLedge == null) return;
                setupStep = setupLedge.nextRunUpStep(world, runner, approach, placeRight);
                if (setupStep != OpeningLedge.RunUpStep.JUMP) return;
            }
            // Start the opener close enough to reach the outer face of the fourth block.
            if (opener && CYCLE.stage() == BridgeCycle.Stage.RUN_UP_FLIGHT && runner.onGround()) {
                BlockPos footing = runner.mainSupportingBlockPos.orElseGet(runner::getOnPos);
                boolean halfStep = runner.getY() < footing.getY() + 0.99;
                // A normal flat needs the runway approach to carry through to its lip.
                double probe = -runner.getBbWidth() * .49;
                if (OpeningLedge.partial(world, runner, footing)) probe = halfStep ? -0.01 : 0.18;
                Vec3 ahead = rot(0, runner.getYRot()).scale(probe);
                var surface = new OpeningLedge.Surface(footing, runner.getY());
                if ((setupLedge == null || !setupLedge.readyOnLanding(world, runner, footing))
                        && OpeningLedge.runwayContinues(world, runner, surface, runner.position().add(ahead), forwardYaw)) return;
                openingLedge = OpeningLedge.atTakeoff(footing, runner, openingRunwayEnd);
                if (!openingLedge.canApproach(world, runner, runner.getYRot())) {
                    abandonOpeningLedge("No placeable face at takeoff");
                    return;
                }
                confirmedLaunch = openingLedge.ledge();
            }
            BridgeCycle.Stage previous = CYCLE.stage();
            boolean standingOnPlacement = runner.onGround()
                    && runner.mainSupportingBlockPos.filter(SprintBridge::isLandingBlock).isPresent();
            if (flatJump && runner.onGround() && previous == BridgeCycle.Stage.LANDING && overlapsFlatEnd()) {
                standingOnPlacement = true;
                confirmedLaunch = flat.block(FLAT_BLOCKS);
            }
            if (ordinarySpeed && !flatSpeed && runner.onGround() && previous == BridgeCycle.Stage.LANDING && placed.size() == 5) {
                BlockPos end = bridgeAim.speedFace(3).destination();
                if (runner.getBoundingBox().move(0, -0.01, 0).intersects(new AABB(end))) {
                    standingOnPlacement = true;
                    confirmedLaunch = end;
                }
            }
            // From a low slab the new row is half a block higher. The feet can touch
            // block three one tick before its outer face comes into view for click four.
            if (!standingOnPlacement && flatJump && flat != null && runner.onGround()
                    && (previous == BridgeCycle.Stage.PLACING || previous == BridgeCycle.Stage.LANDING)
                    && runner.mainSupportingBlockPos.filter(flat.block(FLAT_BLOCKS - 1)::equals).isPresent()) {
                if (placed.size() == FLAT_BLOCKS - 1) aimNextBlock();
                return;
            }
            // A slightly slower sweep may put the feet on block two just before the
            // outer face opens. Use that face as soon as the live ray can reach it.
            if (previous == BridgeCycle.Stage.PLACING && shapedSpeed && runner.onGround() && !standingOnPlacement
                    && runner.mainSupportingBlockPos.filter(p->placed.contains(p) && p.getY()==takeoff.getY()+1).isPresent()) {
                aimNextBlock();
                return;
            }
            boolean belowBridge = takeoff != null && runner.getY() < takeoff.getY() - 0.01;
            // The final top face is clear once our feet are on the new end block. Sample
            // that click before the normal right turn and rebound, in the very same game tick.
            if (!usedGain && shapedSpeed && !flatSpeed && previous == BridgeCycle.Stage.PLACING && standingOnPlacement
                    && placed.size() == 4) {
                finishOnThisTick = true;
                aimNextBlock();
                return;
            }
            if (usedGain && shapedSpeed && !flatSpeed && previous == BridgeCycle.Stage.PLACING && standingOnPlacement && placed.size() == 4) {
                if (++finishWait > 3) {
                    turnForward();
                    CYCLE.stop();
                    return;
                }
                finishOnThisTick = true;
                aimNextBlock();
                return;
            }
            CYCLE.tick(runner.onGround(), runner.getDeltaMovement().y, !flatJump && !shapedSpeed && landingSupportBelow(),
                    standingOnPlacement, belowBridge);
            if (opener && CYCLE.jump()) openingFloor = runner.getY();
            if (previous == BridgeCycle.Stage.RUN_UP_TAKEOFF && CYCLE.stage() == BridgeCycle.Stage.RUN_UP_FLIGHT
                    || previous == BridgeCycle.Stage.BRIDGE_TAKEOFF && CYCLE.stage() == BridgeCycle.Stage.BRIDGE_FLIGHT
                    && openingLedge != null && !pitchArc.active()) beginOpeningLookDown();
            if (ordinarySpeed && CYCLE.stage() == BridgeCycle.Stage.STOPPED && previous == BridgeCycle.Stage.BRIDGE_FLIGHT && placed.isEmpty()) {
                lastSpeed = "Classic: no five-block line";
                lastSpeedBlocks = 0;
            }
            if (openingLedge != null && CYCLE.stage() == BridgeCycle.Stage.STOPPED) {
                String reason = openingUseIssue != null ? openingUseIssue
                        : flatLine == null && placed.isEmpty() ? "No placement stroke fit the launch" : "Flight ended before next contact";
                if (previous == BridgeCycle.Stage.PLACING) turnForward();
                abandonOpeningLedge(reason);
                return;
            }

            if (CYCLE.stage() == BridgeCycle.Stage.BRIDGE_TAKEOFF) {
                if (previous == BridgeCycle.Stage.PLACING) turnForward();
                startSegment();
            }
            if (CYCLE.stage() == BridgeCycle.Stage.BRIDGE_FLIGHT) {
                if (aimAtTakeoffFace()) CYCLE.beginPlacement();
                else if (runner != null && !usedGain) anticipatePlacement();
            } else if (CYCLE.backward() && (flatJump || shapedSpeed)) {
                aimNextBlock();
            } else if (CYCLE.backward() && usedGain && placed.size() == 5 && !tapAttempted) {
                pendingTap = preview.liveTap(placed);
                if (pendingTap != null) {
                    Vec3 delta = pendingTap.hit().getLocation().subtract(runner.getEyePosition());
                    float yaw = pendingTap.keepYaw() ? placementYaw
                            : (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
                    gainLookBack(yaw, (float)Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
                    tapAttempted = true;
                }
            } else if (previous == BridgeCycle.Stage.PLACING && (CYCLE.stage() == BridgeCycle.Stage.LANDING || CYCLE.stage() == BridgeCycle.Stage.STOPPED || CYCLE.jump())) {
                turnForward();
            }
        }

        private static boolean isLandingBlock(BlockPos pos) {
            if (!placed.contains(pos)) return false;
            if (flatJump) return placed.size() == FLAT_BLOCKS && flat.block(FLAT_BLOCKS).equals(pos);
            if (flatSpeed) return placed.size() == 5 && bridgeAim.flatSpeedFace(4).destination().equals(pos);
            if (shapedSpeed) return placed.size() >= 4 && bridgeAim.speedFace(3).destination().equals(pos);
            return true;
        }

        private static boolean overlapsFlatEnd() {
            if (flat == null || placed.size() != FLAT_BLOCKS) return false;
            BlockPos end = flat.block(FLAT_BLOCKS);
            return placed.contains(end) && runner.getBoundingBox().move(0, -0.01, 0).intersects(new AABB(end));
        }

        private static void beginOpeningLookDown() {
            var random = ThreadLocalRandom.current();
            float from = runner.getXRot();
            double ahead = random.nextDouble(.32, .54);
            var sight = OpeningLedge.landingSight(world, runner, forwardYaw, ahead, openingFloor);
            long landing = sample + (long)sight.ticks() * STEP;
            double variation = (ahead - .32) / .22;
            long nearLanding = landing - random.nextInt(STEP / 4 + 1);
            float ground = Math.max(from, sight.pitch());
            // Smoothstep peaks at 1.5 times its average rate. A short flight or a
            // level starting view must never force the camera to rush to the ground.
            double degreesPerTick = 3.6 + .6 * variation;
            long gradual = sample + (long)Math.ceil(1.5 * (ground - from) * STEP / degreesPerTick);
            pitchArc.lookTowardGround(sample, Math.max(nearLanding, gradual), from, ground,
                    1.8 + 1.2 * variation, STEP * (5 + 3 * variation));
        }

        private static void startSegment() {
            boolean followsOpener = !opener && openingLedge != null;
            if (followsOpener) {
                openingLedge = null;
            }
            finishWait = 0;
            takeoff = confirmedLaunch != null ? confirmedLaunch : runner.mainSupportingBlockPos.orElseGet(runner::getOnPos);
            confirmedLaunch = null;
            classicPitch = Float.NaN;
            speedCoastUntil = classicBrakeUntil = 0;
            coastBeforeLanding = Long.MAX_VALUE;
            var random = ThreadLocalRandom.current();
            boolean previousWasFlat = flatJump;
            int previousReturnSign = returnSign;
            speedEntryContact = 0;
            earlyClassicAfterFlat = false;
            speedStrokeMix = Double.NaN;
            sideAirEnd = approachSideTick = approachBackTick = -1;
            flatJump = opener || flats.isDown() || queuedFlat || normalRun;
            openingFlatChain = flatJump && (opener || openingFlatChain);
            missThisSegment = queuedMissPlayer == runner;
            queuedMissPlayer = null;
            if (missThisSegment) {
                // Most misses are timing only. Pick a single signed error for the entire stroke.
                missOffset = random.nextInt(3) != 0 ? 0 : (random.nextBoolean() ? 1 : -1) * (float)random.nextDouble(5, 11);
            }
            if (flatJump || unbraked.isDown()) rebuildClassic = false;
            else if (previousWasFlat) rebuildClassic = true;
            returnSign = placeRight ? -1 : 1;
            // Anchor every segment to the launch line, so small variations never accumulate.
            placementYaw = forwardYaw - returnSign * 180;
            forwardPitch = flatJump && !opener ? (float) random.nextDouble(52, 61) : (float) random.nextDouble(20, 34);
            if (opener || (!flatJump && previousWasFlat)) {
                strokeLean = random.nextDouble(.38, .52);
                leanTo = 0;
                leanStep = leanLength;
            }
            if (leanStep == leanLength) {
                leanFrom = strokeLean;
                leanTo = leanTo < .5 ? random.nextDouble(.76, .96) : random.nextDouble(.08, .29);
                leanLength = random.nextInt(3, 5);
                leanStep = 0;
            }
            // The sight moves across the lane and back over successive jumps. Choose one
            // heading from that arc per jump; every horizontal placement in it shares the same yaw.
            double phase = ++leanStep / (double)leanLength;
            strokeLean = leanFrom + (leanTo - leanFrom) * phase * phase * (3 - 2 * phase);
            sideBias = returnSign * (float) (flatJump && !opener ? 3.0 + 5.5 * strokeLean : 5.5 + 4.5 * strokeLean);
            speedYaw = placementYaw + Mth.clamp(returnSign * (float) random.nextDouble(-3.5, 3.5),
                    headingBias - 9.8f, headingBias + 9.8f);
            flatEntryYaw = placementYaw - returnSign * (float) random.nextDouble(3.0, 7.5);
            if (flatJump) {
                float from = near(forwardYaw, returning && sweep.active() ? sweep.yaw(1) : runner.getYRot());
                float offset = (float) (opener ? random.nextDouble(2.5, 6.5) : 1.4 + 2.3 * strokeLean);
                float entry = placementYaw + returnSign * offset;
                flatEntryYaw = TurnPath.boundedHeading(from, entry);
                // An angled takeoff can put the bounded endpoint outside the first face.
                // Choose the in-lane endpoint before starting the opening turn.
                if (openingLedge != null) flatEntryYaw = openingHeading(flatEntryYaw);
            }
            earlyFlatContacts = false;
            if (flatJump && !opener) {
                Vec3 outward = rot(0, forwardYaw);
                double advance = runner.position().subtract(Vec3.atCenterOf(takeoff)).dot(outward);
                double velocity = runner.getDeltaMovement().dot(outward);
                earlyFlatContacts = advance + 4 * (velocity - .245) > (queueNextTickSelected() ? .45 : .38);
            }
            openingLowered = false;
            highPoint = null;
            requestedHold = random.nextInt(2400, 4801);
            rowBow = returnSign * random.nextDouble(0.55, 1.3) * (random.nextBoolean() ? 1 : -1);
            openingLift = random.nextDouble(1.3, 1.7);
            placementPeak = random.nextDouble(0.59, 0.69);
            returnPeak = random.nextDouble(0.56, 0.70);
            returnPitchBow = random.nextDouble(-0.42, -0.15);
            for (int i = 0; i < faceHeights.length; i++) {
                faceHeights[i] = (float) random.nextDouble(0.16, 0.86);
            }
            if (flatJump) flatEntryRate = (4.0 + 3.0 * faceHeights[0]) / STEP;
            turnSamples = STEP + random.nextInt(STEP, STEP * 2 + 1);
            facingBack = false;
            boolean gainHeld = unbraked.isDown();
            // On release the new jump is already a normal speed. The previous
            // jump's gain flag is still needed below to preserve its exit velocity.
            ordinarySpeed = !flatJump && !gainHeld;
            centeredClassic = ordinarySpeed && centeredSelected;
            segmentTurnAmount = ordinarySpeed ? placementTurnAmount : 0;
            segmentPlacementTurn = segmentTurnAmount > 0;
            if (ordinarySpeed) placementEase = random.nextDouble(.40, .64);
            straightPlacement = false;
            if (ordinarySpeed) {
                Vec3 side = rot(0, forwardYaw + 90);
                double lane = runner.position().subtract(Vec3.atCenterOf(takeoff))
                        .add(runner.getDeltaMovement().scale(4)).dot(side) * returnSign;
                buildingLandingMomentum = previousWasFlat || !centeredClassic && lane < .14;
                straightPlacement = centeredClassic || ClassicRebound.needsStraightInput(lane);
                sightFraction = (float)random.nextDouble(.20, .56);
                preferredDip = (float)random.nextDouble(3.0, 7.2);
                landingInset = nextClassicInset;
            } else if (!opener) {
                pitchArc.clear();
            }
            // Both planners use one draw per jump. A negative center inset is safe while
            // the back of the footprint still overlaps the block.
            nextClassicInset = MIN_FOOT_OVERLAP + random.nextDouble(FOOT_OVERLAP_VARIATION) - .5 * runner.getBbWidth();
            if (ordinarySpeed || flatJump) {
                placementPeak = .39 + .12 * strokeLean + random.nextDouble(-.03, .03);
                returnPeak = .34 + .13 * strokeLean + random.nextDouble(-.025, .025);
            }
            boolean enteringGain = !flatJump && gainHeld && !usedGain;
            leavingGain = !flatJump && !gainHeld && (usedGain || leavingGain);
            usedGain = !flatJump && gainHeld;
            if (usedGain) {
                // Straddle the packed heading boundary in the selected direction.
                float packedYaw = Math.round(forwardYaw / PACKED_ANGLE) * PACKED_ANGLE;
                gainForwardYaw = packedYaw - returnSign * 0.01f;
                placementYaw = packedYaw - returnSign * (180 - 0.01f);
                if (returning && sweep.active()) gainForwardPitch = sweep.pitch(1);
                else gainForwardPitch = runner.getXRot();
                sweep.clear();
                // Finish the preceding segment's turnout before the new direction takes effect.
                gainLookForward(previousReturnSign);
            } else if (leavingGain) {
                Vec3 side = rot(0, forwardYaw + 90);
                double drift = runner.position().subtract(Vec3.atCenterOf(takeoff))
                        .add(runner.getDeltaMovement().scale(5)).dot(side);
                // A runner crossing the middle can still carry enough lateral speed to leave the row.
                if (ordinarySpeed && Math.abs(drift) < 0.07 && Math.abs(runner.getDeltaMovement().dot(side)) < 0.006
                        && Math.abs(Mth.wrapDegrees(runner.getYRot() - forwardYaw)) < 2)
                    leavingGain = false;
                speedYaw = placementYaw + (float)Mth.clamp(-Math.toDegrees(Math.atan2(drift, 1.5)), -15, 15);
            }
            if (ordinarySpeed) {
                speedForwardEnd = near(placementYaw + returnSign * 180,
                        returning && sweep.active() ? sweep.yaw(1) : runner.getYRot());
                firstFaceFraction = random.nextDouble();
                if (!leavingGain) {
                    // Leave the next forward turnout room to correct lateral drift. A fixed
                    // placement directly opposite the lane would clip every inward correction
                    // on the same side of a long chain.
                    Vec3 right = rot(0, forwardYaw + 90);
                    double drift = runner.position().subtract(Vec3.atCenterOf(takeoff))
                            .add(runner.getDeltaMovement().scale(4)).dot(right);
                    // A fixed oblique ray must still land inside the far edge of the same
                    // face when the eye reaches the first Classic contact.
                    double lateralRoom = Math.max(0, 0.5 + drift * returnSign - 0.075);
                    double faceLimit = Math.toDegrees(Math.atan2(lateralRoom, 1.80));
                    double high = Math.min(faceLimit, 34);
                    double inside = Math.toDegrees(Math.atan2(drift * returnSign + .18, 2.15));
                    double low = Math.min(high - 1, Math.max(high - 3.8, Math.max(4, inside)));
                    // Draw inside the reachable interval. Clipping after the draw
                    // made several consecutive first clicks use the same yaw.
                    double turnLimit = returnSign * (speedForwardEnd - placementYaw) - TurnPath.MAX_SAMPLED_SWEEP;
                    low = Math.min(high, Math.max(low, turnLimit));
                    double faceFraction = .70 * strokeLean + .30 * firstFaceFraction;
                    double angle = low + (high - low) * faceFraction;
                    if (centeredClassic) angle = ClassicRebound.centerAngle(drift * returnSign) + 3 * (faceFraction - .5);
                    speedYaw = placementYaw + returnSign * (float)angle;
                }
                speedYaw = ordinaryPlacementHeading(speedYaw);
            }
            // Use the actual five-block finish to decide when normal braking can resume.
            // A queued or repeated flat starts a new recovery on its first following speed.
            if (flatJump || unbraked.isDown()) recoveringAfterFlat = false;
            else if (previousWasFlat) recoveringAfterFlat = true;
            else if (placed.size() == 5 && placed.contains(takeoff)) recoveringAfterFlat = false;
            if (flatJump) {
                for (int i = 1; i < FLAT_BLOCKS - 1; i++)
                    faceHeights[i] = Mth.lerp(i / (float)(FLAT_BLOCKS - 1), faceHeights[0], faceHeights[FLAT_BLOCKS - 1]);
            }
            if (flatJump || !unbraked.isDown()) gainPhase = GainPhase.OFF;
            else if (placed.size() == 6 && placed.contains(takeoff)) gainPhase = GainPhase.AFTER_SIX;
            // A 1.3.2 flat or normal speed can hand over with less runway than a
            // classic jump. Use the same recovery already used after a six-block jump.
            else if (enteringGain || gainPhase == GainPhase.AFTER_SIX) gainPhase = GainPhase.BUILDING;
            // Every tap builds the raised-center Classic. Gain evaluates its own landing separately.
            flatSpeed = false;
            secondSpeedAfterFlat = ordinarySpeed && classicAfterFlat;
            classicAfterFlat = ordinarySpeed && previousWasFlat && !flatSpeed;
            capLast = false;
            gradualFinalDip = false;
            finalDip = 0;
            finalYawLead = 0;
            finalLeadStart = -1;
            finalDipStart = -1;
            shapedSpeed = !flatJump && previousWasFlat && !unbraked.isDown();
            opener = queuedFlat = false;
            bridgeAim = null;
            targetFace = null;
            flat = null;
            flatLine = null;
            flatEntry = null;
            flatTurnEnd = 0;
            flatStrokeSample = flatStrokeWall = 0;
            placed.clear();
            if (!flatJump) lastSpeedBlocks = 0;
            tapAttempted = false;
            pendingTap = null;
        }

        private static void anticipatePlacement() {
            boolean opening = flatJump && openingLedge != null;
            // Delayed Classic starts once, with the pitch and contact time of its five-block plan.
            if (ordinarySpeed) return;
            if (facingBack && (!opening || openingLowered)) return;
            int until;
            if (flatJump) {
                int first = earlyFlatContacts || openingLedge != null && OpeningLedge.partial(world, runner, takeoff) ? 5 : 4;
                until = FlatBridge.ticksToFloor(runner, takeoff.getY() + 1) - first;
            } else {
                double vy = runner.getDeltaMovement().y;
                until = 0;
                while (vy > 0.10) { until++; vy = (vy - 0.08) * 0.98; }
            }
            // The opening takeoff must still receive a forward sprint impulse. Start
            // the raised look immediately after that impulse if the runway is short.
            if (facingBack) return;
            if (!opening && until > (flatJump ? 2 : !flatSpeed ? 5 : 3)) return;
            if (!flatJump && returning && sweep.active() && until > 1) return;
            int window = Math.max(STEP, until * STEP);
            int duration = opening ? Math.min(window, STEP * 7 / 4) : flatJump ? window + STEP : window;
            if (!flatJump) {
                duration = Math.max(STEP, window - STEP / 2);
                if (unbraked.isDown()) duration = duration * 8 / 9;
            }
            long start;
            if (opening) {
                dropAt = sample + Math.max(duration, window - STEP / 2);
                start = Math.max(sample, dropAt - requestedHold - duration);
                boolean partial = OpeningLedge.partial(world, runner, takeoff);
                if (!partial) {
                    // Keep the sprint impulse through the early ascent before sighting the edge.
                    start = Math.max(start, Math.min(dropAt - duration, sample + 5L * STEP));
                }
                raisedAt = start + duration;
                // Use the airtime before the downward placement stroke. A partial
                // ledge often has reserve time after the old short opening turn.
                int fullTurn = ThreadLocalRandom.current().nextInt(15 * STEP / 4, 17 * STEP / 4 + 1);
                if (partial) raisedAt = Math.max(raisedAt, Math.min(dropAt, sample + fullTurn));
                duration = (int)Math.min(raisedAt - sample, fullTurn);
                start = raisedAt - duration;
            } else {
                start = flatJump ? sample + Math.max(0, window - turnSamples) : sample + window - duration;
            }
            beginTurnKeys(true);
            float yaw = flatJump ? flatEntryYaw : speedYaw;
            float pitch = flatJump ? 56 : 72;
            if (!opening && until > 0) {
                Vec3 back = rot(0, placementYaw);
                Direction side = Math.abs(back.x) > Math.abs(back.z)
                        ? (back.x < 0 ? Direction.EAST : Direction.WEST)
                        : (back.z < 0 ? Direction.SOUTH : Direction.NORTH);
                BridgeAim approach = new BridgeAim(takeoff, side, back);
                Vec3 eye = predictedAirEye(back, until);
                float preferredPitch = flatJump ? pitch : runner.getXRot();
                float firstPitch = approach.pitch(world, runner, eye, approach.flatFace(0),
                        rot(0, yaw), faceHeights[0], preferredPitch);
                if (Float.isFinite(firstPitch)) pitch = firstPitch;
            }
            if (opening) {
                // Predict the eye at the end of the approach turn, then sight above
                // the actual slab, stair tread or full-block face the opener can use.
                Vec3 eye = runner.getEyePosition(), velocity = runner.getDeltaMovement();
                for (int tick = 0; tick < Math.round((raisedAt - sample) / (float) STEP); tick++) {
                    eye = eye.add(velocity);
                    velocity = new Vec3(velocity.x, (velocity.y - 0.08) * 0.98, velocity.z);
                }
                var aim = openingLedge.find(world, runner, eye, flatEntryYaw, false, faceHeights[0]);
                if (aim != null) {
                    var ray = rot(aim.pitch(), aim.yaw()).scale(runner.blockInteractionRange());
                    var face = world.clip(new ClipContext(eye, eye.add(ray),
                            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, runner));
                    highPoint = face.getLocation().add(0, openingLift, 0);
                    Vec3 above = highPoint.subtract(eye);
                    yaw = aim.yaw();
                    pitch = (float) Math.toDegrees(Math.atan2(-above.y, above.horizontalDistance()));
                    double topPitch = Math.toDegrees(Math.atan2(-(above.y + 1.75 - openingLift), above.horizontalDistance()));
                    openingCornerRadius = Math.min(2.3 + 2 * faceHeights[1], Math.max(0, pitch - topPitch));
                }
            }
            if (opening && pitchArc.active()) pitchArc.settle(start, raisedAt, pitch);
            if (flatJump) {
                flatTurnEnd = start + duration;
                flatTurnPitch = pitch;
            }
            float end = directedYaw(yaw, -returnSign);
            sweep.begin(start, duration, runner.getYRot(), runner.getXRot(),
                    end, pitch, 0, placementPeak, 0);
            if (openingFlatChain && !opening) {
                // A repeated flat has its own takeoff face and a shorter return.
                // Sight above that face on the way to the scheduled first contact.
                double crest = .65 + .03 * faceHeights[0];
                Vec3 back = rot(0, placementYaw);
                Vec3 eye = predictedAirEye(back, Math.max(1, (int)Math.round(duration * crest / STEP)));
                Direction out = Direction.fromYRot(forwardYaw);
                Vec3 target = Vec3.atCenterOf(takeoff).add(out.getUnitVec3().scale(.5))
                        .add(0, openingLift + faceHeights[0] - .5, 0);
                Vec3 sight = target.subtract(eye);
                float raisedPitch = (float)Math.toDegrees(Math.atan2(-sight.y, sight.horizontalDistance()));
                sweep.passThroughPitch(crest, raisedPitch);
            }
            if (opening) sweep.useSweepSpeed(placementPeak + .23);
            else if (flatJump) sweep.useSweepSpeed(placementPeak);
            else if (!flatJump) sweep.useEvenSpeed();
            facingBack = true;
            returning = false;
        }

        private static float openingHeading(float requested) {
            // The first face is farthest away. At a lateral runway start, keep the entire
            // stroke inside the lane instead of steering back to individual blocks.
            Vec3 side = rot(0, placementYaw + 90);
            double lateral = runner.position().subtract(Vec3.atCenterOf(openingLedge.ledge())).dot(side);
            double lateralSpeed = runner.getDeltaMovement().dot(side);
            // At takeoff the sprint impulse still lies ahead. Account for its
            // sideways travel before choosing the fixed entry arc from an angled runway.
            double offset = runner.onGround()
                    ? lateral + 4.5 * (lateralSpeed + .3274 * rot(0, runner.getYRot()).dot(side))
                    : lateral + 3 * lateralSpeed;
            double left = Math.toDegrees(Math.atan2(-.46 - offset, 3.4));
            double right = Math.toDegrees(Math.atan2(.46 - offset, 3.4));
            return placementYaw + (float)Mth.clamp(Mth.wrapDegrees(requested - placementYaw), left, right);
        }

        private static void beginOpeningStroke() {
            if (flatLine != null || bridgeAim == null) return;
            openingLowered = true;
            sweep.clear();
            long move = beforePhysics ? tickSample : tickSample + STEP;
            // Plan the first contact and the stroke against the same descent.
            clicks.start(move, 1);
            float destination = openingHeading(placementYaw + sideBias);
            float end = near(runner.getYRot(), destination);
            flatLine = FlatStrokePlanner.plan(runner, bridgeAim, sample, move, end, rowBow, 0, clicks, false, FLAT_BLOCKS, false);
            joinFlatStroke();
        }

        private static void joinFlatStroke() {
            if (flatLine == null || flatTurnEnd == 0) return;
            double elapsed = Math.max(0, (sample - flatTurnEnd) / (double)STEP);
            double decay = 1 + elapsed * .5;
            flatEntry = flatLine.entry(sample, runner.getXRot(), flatEntryRate / (decay * decay),
                    clicks.nextContact(), queueNextTickSelected());
            flatTurnEnd = 0;
        }

        private static void planChainedStroke(long start) {
            float yaw = runner.getYRot();
            Vec3 side = rot(0, forwardYaw + 90);
            double lastSide = returnSign * runner.position().subtract(Vec3.atCenterOf(takeoff))
                    .add(runner.getDeltaMovement().scale(3)).dot(side);
            // The fourth face is close to the eye horizontally. When the feet overhang
            // the side, the same continuous stroke needs to look farther into the row.
            double inward = Math.toDegrees(Math.atan2(lastSide - .42, .55));
            double offset = Math.max(returnSign * sideBias, Math.min(25, 1.4 * inward));
            float end = near(yaw, placementYaw + returnSign * (float)offset);
            end = returnSign > 0 ? Math.max(yaw, end) : Math.min(yaw, end);
            long nextMovement = beforePhysics ? tickSample : tickSample + STEP;
            flatLine = FlatStrokePlanner.plan(runner, bridgeAim, start, nextMovement, end, rowBow, 1, clicks, false);
        }

        private static float near(float from, float target) {
            return from + Mth.wrapDegrees(target - from);
        }

        private static void turnForward() {
            if (returning) return;
            // The last use can arrive before this tick polls the modifier. A short tap
            // must select the same destination for the sprint impulse and the next jump.
            if (!flatWasHeld) {
                while (flats.consumeClick()) queuedFlat = true;
                if (flats.isDown()) {
                    queuedFlat = true;
                    flatWasHeld = true;
                }
            }
            if (usedGain && missStart < 0) {
                gainLookForward(returnSign);
                return;
            }
            if (openingLedge != null && placed.size() == FLAT_BLOCKS) {
                // A flat row has a fixed axis. Carry that axis into the speed chain so
                // a small error in the original view does not compound on each jump.
                forwardYaw = near(forwardYaw, openingLedge.outward().toYRot());
            }
            Vec3 right = rot(0, forwardYaw + 90);
            double lanePosition = runner.position().subtract(Vec3.atCenterOf(takeoff)).dot(right)
                    + 4 * runner.getDeltaMovement().dot(right);
            boolean classicSelected = !flats.isDown() && !queuedFlat && !unbraked.isDown();
            boolean nextIsSpeed = classicSelected && activate.isDown();
            // Releasing mid-Classic still finishes this turn. Use the same lane and
            // landing target we would have used with the key held through block five.
            boolean completedClassic = ordinarySpeed && placed.size() == 5 && missStart < 0;
            boolean planClassicHeading = nextIsSpeed || (completedClassic && classicSelected);
            boolean nextCentered = planClassicHeading && centeredSelected;
            boolean offsetLane = !nextCentered && (placementTurnAmount > 0 || flatJump) && planClassicHeading && !leavingGain && missStart < 0
                    && (ordinarySpeed || flatJump && placed.size() == FLAT_BLOCKS);
            double laneTarget = 0;
            if (offsetLane && targetFace != null) {
                Vec3 toBlock = Vec3.atCenterOf(targetFace.anchor()).subtract(runner.getEyePosition());
                Vec3 viewRight = new Vec3(-toBlock.z, 0, toBlock.x).normalize();
                // Opposite the turnout as seen from the player looking at this block.
                // Project onto the row so the side preference adds no forward displacement.
                double distance = flatJump ? .15 + .026 * (strokeLean - .5)
                        : (.235 + .026 * (strokeLean - .5)) * placementStrength();
                laneTarget = -returnSign * distance * viewRight.dot(right);
            }
            double drift = lanePosition - laneTarget;
            float correction = (float) -Math.toDegrees(Math.atan2(drift, offsetLane && flatJump ? 1.8 : 2.8));
            if (leavingGain) {
                correction = (float)Mth.clamp(-Math.toDegrees(Math.atan2(drift, 1.5)), -10, 10);
                headingBias = correction;
                counterNext = false;
            } else if (!flats.isDown() && !queuedFlat) {
                var random = ThreadLocalRandom.current();
                float variation;
                if (counterNext) {
                    variation = -headingBias * (float) random.nextDouble(0.78, 1.13);
                } else {
                    float sign = random.nextBoolean() ? 1 : -1;
                    if (Math.abs(drift) > 0.09) sign = -Math.signum((float) drift);
                    variation = sign * (float) random.nextDouble(3.5, 9.5);
                }
                counterNext = !counterNext;
                // The sprint impulse carries a lateral component through the whole jump.
                // Limit its projected excursion around the chosen position across the lane.
                double spread = offsetLane ? .09 : .21;
                double low = Math.toDegrees(Math.atan2(-spread - drift, 1.9));
                double high = Math.toDegrees(Math.atan2(spread - drift, 1.9));
                correction = (float) Mth.clamp(correction + variation * (flatJump ? .45 : 1), low, high);
                headingBias = Mth.clamp(correction, -10, 10);
            } else {
                counterNext = false;
            }
            correction = Mth.clamp(correction, -10, 10);
            if (flatJump && openingLedge == null && missStart < 0) {
                // End a level row with room to aim at either another row or a raised Classic.
                // Uncorrected sideways velocity at this handoff can carry the following ray outside the row.
                double targetSide = nextCentered ? 0 : .22 + .045 * (strokeLean - .5);
                correction = (float)Math.clamp(Math.toDegrees(Math.atan2(returnSign * targetSide - lanePosition, 2.7)), -12, 12);
            }
            float current = runner.getYRot();
            float travel = Math.min(returnSign * (directedYaw(forwardYaw + correction, returnSign) - current), 189.9f);
            if (!flatJump && unbraked.isDown()) {
                travel = Mth.clamp(travel, 182, 185);
            }
            float end = current + returnSign * travel;
            if (ordinarySpeed || flatJump) {
                // The last contacts of Two Supports can already have moved a few degrees
                // into the return. A two-tick spectator sample can include that lead-in.
                float back = near(current, flatJump ? flatEntryYaw : speedYaw);
                float furthestBack = returnSign > 0 ? Math.min(current, back) : Math.max(current, back);
                end = TurnPath.boundedHeading(furthestBack, end);
                if (ordinarySpeed) {
                    float lead = (float)ThreadLocalRandom.current().nextDouble(3.5, 5.5);
                    float extended = TurnPath.boundedHeading(furthestBack, end + returnSign * lead);
                    end = extended;
                }
            }
            // A wide forward finish also limits where the next backwards turn can reach.
            // Reserve the angle needed to keep its first ray inside this one-block lane.
            float laneLimit = Float.POSITIVE_INFINITY;
            if (planClassicHeading && missStart < 0) {
                double room = Math.max(0, .5 + returnSign * lanePosition - (offsetLane ? .16 : .11));
                laneLimit = (float)Math.toDegrees(Math.atan2(room, 2.35)) - (180 - TurnPath.MAX_SAMPLED_SWEEP) - 1;
                float forward = near(end, forwardYaw);
                end -= returnSign * Math.max(0, returnSign * (end - forward) - laneLimit);
            }
            // The next movement sample is the sprint-jump deadline on a grounded rebound.
            int movesToSupport = runner.onGround() ? 1 : FlatBridge.ticksToFloor(runner, takeoff.getY() + (flatJump ? 1 : 2));
            long deadline = tickSample + (long)(movesToSupport + (beforePhysics ? 0 : 1)) * STEP;
            if (flatJump && runner.onGround()) deadline = beforePhysics ? tickSample + 1 : tickSample + STEP;
            if (CYCLE.jump() || finishOnThisTick && !lateGroundClick()) {
                deadline = tickSample + STEP;
            }
            int duration = (int)Math.max(1, Math.min(turnSamples, deadline - sample));
            if (flatJump) duration = Math.min(duration, STEP * 7 / 4);
            boolean gaining = !flatJump && unbraked.isDown();
            if (gaining) duration = Math.max(1,duration * 8 / 9);
            if (missStart >= 0) duration = Math.max(duration, 2 * STEP);
            // Start at the confirmed last use. A late fifth block may leave only
            // one tick before takeoff; keep animating through that rebound.
            tightRebound = ordinarySpeed && duration < 2 * STEP;
            if (ordinarySpeed && !tightRebound) duration = 2 * STEP;
            double impulseFraction = .9;
            if (tightRebound) {
                duration = 2 * STEP;
                Vec3 along = rot(0, forwardYaw);
                Vec3 position = runner.position().subtract(Vec3.atCenterOf(bridgeAim.speedFace(3).destination()));
                double z = position.dot(along), x = returnSign * position.dot(right);
                double vz = runner.getDeltaMovement().dot(along), vx = returnSign * runner.getDeltaMovement().dot(right);
                float forward = near(end, forwardYaw);
                double relativeYaw = returnSign * (current - forward);
                if (!runner.onGround()) {
                    // The fifth click usually precedes touchdown by one movement sample.
                    double direction = Math.toRadians(relativeYaw + 180);
                    if (!landingCoastAt(coastLandingEnd)) {
                        vz += .0196 * Math.cos(direction);
                        vx += .0196 * Math.sin(direction);
                    }
                    z += vz;
                    x += vx;
                    vz *= .91;
                    vx *= .91;
                }
                // Reserve part of the same sweep for the airborne tick after the impulse.
                // The movement forecast includes both headings before choosing the launch.
                double laneRoom = Math.clamp((x - .20) / .23, 0, 1);
                double tail = ThreadLocalRandom.current().nextDouble(3.2 + 1.2 * laneRoom, 4.6 + 2.9 * laneRoom);
                double placementHeading = returnSign * (near(current, speedYaw) - forward);
                double runway = z + 4 * (vz - .25);
                // The earlier entry can leave this first rebound closer to the middle.
                // Give its sprint impulse room to bring the following speed into the lane.
                double laneCorrection = classicAfterFlat ? Math.clamp((.32 - x - 3 * vx) * 85, 0, 23) : 0;
                // The shorter diagonal turnout is useful in the side lane. An S-only
                // launch near the center needs room to finish facing down the row.
                double allowedTurn = classicAfterFlat && !nextCentered
                        ? Math.clamp(153 + 325 * (.49 - runway) + laneCorrection, 150, TurnPath.MAX_SAMPLED_SWEEP)
                        : TurnPath.MAX_SAMPLED_SWEEP;
                double maxYaw = Math.min(14, placementHeading + allowedTurn - tail);
                // A flat travels four level blocks. Carry the sprint along the row
                // and bring the feet back inside it before the first side contact.
                var launch = flats.isDown() || queuedFlat
                        ? new ClassicRebound.Launch(Math.clamp(Math.toDegrees(Math.atan2(.16 - x - 5 * vx, 2.8)),
                                -22, Math.min(14, placementHeading + TurnPath.MAX_SAMPLED_SWEEP - tail)), false, false, false, false)
                        : ClassicRebound.choose(z, x, vz, vx, maxYaw, tail,
                                nextCentered ? 0 : .49 + .025 * (strokeLean - .5), 7 + .08 * segmentTurnAmount,
                                nextCentered ? 0 : placementHeading + 135 - tail, planClassicHeading ? nextClassicInset : Double.NaN, nextCentered);
                reboundDiagonal = launch.diagonal();
                reboundAirDiagonal = launch.firstAirDiagonal();
                reboundAirBack = launch.thirdAirBack();
                reboundAirSide = launch.secondAirSide();
                end = forward + returnSign * (float)(launch.yaw() + tail);
                impulseFraction = 1 - tail / Math.max(1, Math.abs(end - current));
            }
            beginTurnKeys(false);
            float endPitch = flatJump && !nextIsSpeed ? forwardPitch : runner.getXRot();
            if (ordinarySpeed) {
                float sight = Float.isFinite(classicPitch) ? Math.min(runner.getXRot(), classicPitch) : runner.getXRot();
                endPitch = sight - (float)ThreadLocalRandom.current().nextDouble(.6, 2.6);
                if (nextIsSpeed) {
                    pitchArc.lift(sample, sample + duration + STEP, runner.getXRot(), endPitch);
                }
            }
            if (flatLine != null && (placed.size() == FLAT_BLOCKS || missStart >= 0)) {
                long start = sample;
                if (missStart < 0 && queueNextTickSelected() && drainingTickInputs && !beforePhysics) {
                    // This press is being delivered just before the new tick. Dating the
                    // return to the original poll would skip its first frames.
                    start = tickSample + STEP;
                    duration = (int)Math.max(1, Math.min(duration, deadline - start));
                }
                // A use contact can arrive between two movement ticks. Even on the ground,
                // the next movement must sample the new support before it schedules the jump.
                // Leave the last face with the stroke's existing velocity, including on chained flats.
                sweep.beginOpeningReturn(start, duration, runner.getYRot(), runner.getXRot(), end, endPitch, flatLine, flatStrokeSample,
                        returnPeak);
            } else {
                double initialSpeed = flatLine == null ? 0.006 : Math.max(0.001, returnSign * flatLine.yawSpeed(sample));
                sweep.begin(sample, duration, runner.getYRot(), runner.getXRot(), end, endPitch,
                        initialSpeed, returnPeak, returnPitchBow);
                if (tightRebound) {
                    double signedTravel = end - current;
                    double scale = Math.abs(signedTravel) >= 1 ? duration / signedTravel : 0;
                    sweep.useReboundStroke(Math.clamp(impulseFraction, .76, .985), scale * lastBlockYawRate(),
                            scale * duration * lastBlockYawAcceleration(), speedStrokeMix);
                }
                else if (ordinarySpeed) {
                    sweep.useReferenceStroke(false, ThreadLocalRandom.current().nextDouble(2));
                    sweep.continueReferenceStroke(lastBlockYawRate(), lastBlockYawAcceleration());
                }
                else if (!flatJump) sweep.useEvenSpeed(.36);
            }
            flatLine = null;
            returning = true;
            facingBack = false;
        }

        private static boolean aimAtTakeoffFace() {
            flatCoast = false;
            // Pick the exposed face along the same leftward heading that movement and use will see.
            Vec3 eye = runner.getEyePosition();
            double yaw = Math.toRadians(placementYaw);
            if (openingLedge != null) {
                bridgeAim = new BridgeAim(openingLedge.ledge(), openingLedge.outward(),
                        new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)));
                flat = new FlatBridge(bridgeAim);
                int ticks = FlatBridge.ticksToFloor(runner, takeoff.getY() + 1);
                boolean level = !OpeningLedge.partial(world, runner, openingLedge.ledge());
                if (facingBack && sample < raisedAt) {
                    // A full sprint approach can afford one more coast early in the
                    // ascent. Leave the descent powered so the rebound keeps its speed.
                    flatCoast = level && ticks >= 10 && flat.wouldOvershoot(runner, ticks);
                    return false;
                }
                if (ticks >= 5 && level)
                    flatCoast = flat.wouldOvershoot(runner, ticks);
                if (ticks > 5) return false;
                var aim = openingLedge.find(world, runner, eye, flatEntryYaw, true, faceHeights[0]);
                if (ticks >= 5 && aim == null) return false;
                if (aim == null) {
                    abandonOpeningLedge("First attachment face out of reach");
                    return false;
                }
                firstClick = false;
                if (flatLine == null) beginOpeningStroke();
                if (flatLine == null) return false;
                targetFace = bridgeAim.flatFace(0);
                return true;
            }
            double reach = runner.blockInteractionRange();
            // Find the takeoff face even if the player's feet overhang the side of the row.
            // The timing forecast and the actual click still use the real eye position.
            boolean alongZ = Math.abs(Math.cos(yaw)) > Math.abs(Math.sin(yaw));
            double faceY = takeoff.getY() + .25;
            Vec3 start = alongZ
                    ? new Vec3(Mth.clamp(eye.x, takeoff.getX() + .05, takeoff.getX() + .95), faceY, eye.z)
                    : new Vec3(eye.x, faceY, Mth.clamp(eye.z, takeoff.getZ() + .05, takeoff.getZ() + .95));
            if (ordinarySpeed || flatJump) {
                Vec3 outward = alongZ ? new Vec3(0, 0, -Math.signum(Math.cos(yaw)))
                        : new Vec3(Math.signum(Math.sin(yaw)), 0, 0);
                double along = start.subtract(Vec3.atCenterOf(takeoff)).dot(outward);
                if (along < .51) start = start.add(outward.scale(.51 - along));
            }
            Vec3 end = start.add(-Math.sin(yaw) * reach, 0, Math.cos(yaw) * reach);
            BlockHitResult face = world.clip(new ClipContext(start, end,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, runner));
            if (face.getType() != HitResult.Type.BLOCK || face.isInside()
                    || !face.getDirection().getAxis().isHorizontal()
                    || (!flatJump && eye.distanceToSqr(face.getLocation()) > reach * reach)) return false;
            if (!flatJump) {
                Direction side = face.getDirection();
                boolean xFace = side.getStepX() != 0;
                double along = xFace ? eye.z - takeoff.getZ() : eye.x - takeoff.getX();
                if (!ordinarySpeed && (along < 0.16 || along > 0.84)) {
                    Vec3 point = Vec3.atCenterOf(face.getBlockPos()).add(side.getUnitVec3().scale(0.5));
                    if (!flatSpeed || unbraked.isDown() || leavingGain) {
                        double lane = Mth.clamp(along,0.08,0.92)-0.5;
                        point = point.add(xFace ? 0 : lane,0,xFace ? lane : 0);
                    }
                    Vec3 offset = point.subtract(eye);
                    speedYaw = ordinaryPlacementHeading(near(placementYaw,(float)Math.toDegrees(Math.atan2(-offset.x,offset.z))));
                }
            }
            if (flatJump) {
                bridgeAim = new BridgeAim(face.getBlockPos(), face.getDirection(), new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)));
                flat = new FlatBridge(bridgeAim);
                int ticks = FlatBridge.ticksToFloor(runner, takeoff.getY() + 1);
                if (ticks > (earlyFlatContacts || !queueNextTickSelected() ? 5 : 4)) {
                    flatCoast = flat.wouldOvershoot(runner, ticks);
                    return false;
                }
                firstClick = false;
                return aimNextBlock();
            }
            double horizontal = Math.hypot(face.getLocation().x - eye.x, face.getLocation().z - eye.z);
            // Start during the last few ticks of ascent. When a landing carries us past the
            // edge, start sooner if another forward tick would leave only a shallow angle.
            Vec3 velocity = runner.getDeltaMovement();
            double nextRise = eye.y + velocity.y - face.getLocation().y;
            double nextRun = horizontal + velocity.horizontalDistance();
            if ((flatSpeed && !ordinarySpeed || usedGain) && velocity.y > (usedGain ? 0.17 : 0.10)
                    && nextRise > nextRun * Math.tan(Math.toRadians(usedGain ? 66 : 62))) return false;
            if (!ordinarySpeed && horizontal < 0.3 && runner.getDeltaMovement().y > 0) return false;
            Vec3 back = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            preview = new LandingPreview(world, runner, back, takeoff.getY(), usedGain || unbraked.isDown(),
                    (usedGain ? gainForwardYaw : forwardYaw) - placementYaw);
            LandingPreview.Touchdown touchdown = preview.touchdown(takeoff);
            if (usedGain) {
                double advance = touchdown.advanceFromCenter();
                double halfWidth = runner.getBbWidth() / 2.0;
                shapedSpeed = gainPhase != GainPhase.OFF && advance < 3.5 + halfWidth;
                flatSpeed = shapedSpeed && (gainPhase == GainPhase.AFTER_SIX || advance < 3.5 - halfWidth);
                if (shapedSpeed) {
                    bridgeAim = new BridgeAim(takeoff, face.getDirection(), back);
                    return aimNextBlock();
                }
                fixedPitch = preview.choosePlan(face, horizontal, 0).pitch();
                if (!Float.isFinite(fixedPitch)) return false;
                firstFace = face.getBlockPos();
                firstSide = face.getDirection();
                firstClick = true;
                gainLookBack(placementYaw, fixedPitch);
                return true;
            }
            shapedSpeed = true;
            firstClick = false;
            bridgeAim = new BridgeAim(takeoff, face.getDirection(), back);
            return aimNextBlock();
        }

        private static boolean carryOpeningMomentum() {
            return rebuildClassic;
        }

        private static boolean aimNextBlock() {
            targetFace = null;
            if (usedGain) {
                int index = placed.size();
                if (index >= 5 || (!flatSpeed && index == 4 && !finishOnThisTick)) return false;
                var face = flatSpeed ? bridgeAim.flatSpeedFace(index) : bridgeAim.speedFace(index);
                float pitch = bridgeAim.pitch(world, runner, face, bridgeAim.back(), face.side() == Direction.UP ? 0.5 : 0.55);
                if (!Float.isFinite(pitch)) return false;
                targetFace = face;
                gainLookBack(placementYaw, pitch);
                return true;
            }
            if (openingLedge != null && placed.isEmpty()) {
                targetFace = bridgeAim.flatFace(0);
                if (flatLine == null) beginOpeningStroke();
                return flatLine != null;
            }
            if (placed.size() >= (flatJump ? FLAT_BLOCKS : 5)) return false;
            if (!flatJump && !flatSpeed) {
                // Plan the steady sight and its last downward contact before the first press.
                if (placed.isEmpty() && !Float.isFinite(classicPitch)) {
                    if (ordinarySpeed && !classicAfterFlat && tightRebound && !runner.onGround()) {
                        if (reboundAirDiagonal) sideAirEnd = tickSample + STEP;
                        if (reboundAirSide) approachSideTick = tickSample + 2L * STEP;
                        if (reboundAirBack) approachBackTick = tickSample + 3L * STEP;
                    }
                    if (ordinarySpeed && classicAfterFlat && !runner.onGround()) {
                        // Enter the diagonal lane on the first speed after a flat.
                        // These are airborne approach inputs; the flat has already ended.
                        Vec3 along = rot(0, forwardYaw);
                        if (runner.position().subtract(Vec3.atCenterOf(takeoff)).dot(along) > 1.02)
                            sideAirEnd = tickSample + STEP;
                    }
                    float preferredYaw = speedYaw;
                    ClassicPlan plan = null;
                    if (ordinarySpeed && !leavingGain) {
                        if (classicAfterFlat) {
                            // Keep the lateral approach if the earlier contact still leaves
                            // enough forward reach for the next launch.
                            long previousSideEnd = sideAirEnd;
                            plan = chooseClassicHeading(preferredYaw, true);
                            if (plan == null && previousSideEnd >= tickSample) {
                                sideAirEnd = -1;
                                plan = chooseClassicHeading(preferredYaw, true);
                                if (plan == null) sideAirEnd = previousSideEnd;
                            }
                            earlyClassicAfterFlat = plan != null;
                        }
                        if (plan == null) plan = chooseClassicHeading(preferredYaw, false);
                    } else {
                        plan = planClassic();
                    }
                    if (plan == null && approachSideTick >= tickSample) {
                        approachSideTick = -1;
                        plan = planClassic();
                    }
                    if (plan == null && sideAirEnd >= tickSample) {
                        // On a shallow launch the early W+D step can cost the clearance
                        // for the raised center. Test the straight W approach before turning.
                        sideAirEnd = -1;
                        plan = planClassic();
                    }
                    if (plan == null && approachBackTick >= tickSample) {
                        approachBackTick = -1;
                        plan = planClassic();
                    }
                    if (plan == null && ordinarySpeed) {
                        // Pick an in-lane heading before the first render sample of the turn.
                        Vec3 cross = rot(0, placementYaw + 90);
                        double lateral = runner.position().subtract(Vec3.atCenterOf(takeoff))
                                .add(runner.getDeltaMovement().scale(5)).dot(cross);
                        float laneYaw = ordinaryPlacementHeading(placementYaw - (float)Math.toDegrees(Math.atan2(lateral, 1.9)));
                        if (Math.abs(Mth.wrapDegrees(laneYaw - preferredYaw)) > .25) {
                            speedYaw = laneYaw;
                            plan = planClassic();
                        }
                    }
                    if (plan == null && !centeredClassic && (straightPlacement || classicAfterFlat || secondSpeedAfterFlat)) {
                        // On a short rebound the diagonal can cost the few centimeters
                        // needed to clear the cap. Test the same stroke with straight S.
                        boolean original = straightPlacement;
                        straightPlacement = !original;
                        plan = chooseClassicHeading(preferredYaw, classicAfterFlat);
                        if (classicAfterFlat && plan != null) earlyClassicAfterFlat = true;
                        else if (classicAfterFlat) plan = chooseClassicHeading(preferredYaw, false);
                        if (plan == null) straightPlacement = original;
                    }
                    if (plan == null) {
                        speedYaw = preferredYaw;
                        return false;
                    }
                    var look = plan.look();
                    capLast = look.capLast();
                    gradualFinalDip = look.gradualDip();
                    finalDip = look.dip();
                    finalDipStart = tickSample + (long)look.dipFrom() * STEP;
                    finalDipEnd = tickSample + (long)look.dipUntil() * STEP;
                    classicPitch = look.pitch();
                    int turnDuration = Math.min(turnSamples, look.turnTicks() * STEP);
                    int firstClickTicks = look.turnTicks();
                    speedCoastUntil = plan.earlyCoast() == 0 ? 0 : tickSample + (long)plan.earlyCoast() * STEP;
                    coastLandingEnd = tickSample + (long)plan.landingTicks() * STEP;
                    coastBeforeLanding = plan.lateCoast() == 0 ? Long.MAX_VALUE : coastLandingEnd - (long)(plan.lateCoast()-1) * STEP;
                    classicBrakeUntil = plan.brake() == 0 ? 0 : tickSample + (long)plan.brake() * STEP;
                    if (!classicAfterFlat) rebuildClassic = false;
                    if (ordinarySpeed) {
                        scheduleSpeedEntry(firstClickTicks, classicPitch);
                    } else {
                        beginTurnKeys(true);
                        sweep.begin(sample, turnDuration, runner.getYRot(), runner.getXRot(),
                                directedYaw(speedYaw, -returnSign), classicPitch, 0, placementPeak, 0);
                        sweep.useEvenSpeed();
                        facingBack = true;
                        returning = false;
                    }
                }
                targetFace = null;
                for (int index : capLast ? new int[]{0,1,2,3,4} : new int[]{0,1,2,4,3}) {
                    var face = bridgeAim.speedFace(index);
                    if (!placed.contains(face.destination())) { targetFace = face; break; }
                }
                return targetFace != null;
            }
            if (!flatJump) return false;

            int index = placed.size();
            var face = bridgeAim.flatFace(index);
            targetFace = face;
            if (index > 0) return flatLine != null;

            boolean queued = queueNextTickSelected();
            float yaw = flatEntryYaw;
            // Keep the ongoing approach when its endpoint already hits the first face.
            if (facingBack && sweep.active() && sweep.finished(sample + STEP)
                    && Math.abs(Mth.wrapDegrees(sweep.yaw(1) - yaw)) < 0.1f
                    && hits(face, yaw, sweep.pitch(1))) return true;
            float height = queued ? 0.35f + faceHeights[0] * 0.36f : faceHeights[0];
            float current = runner.getXRot();
            float pitch = hits(face, yaw, current) ? current : bridgeAim.pitch(world, runner, face,
                    rot(0, yaw), height);
            if (!Float.isFinite(pitch)) {
                yaw = placementYaw;
                pitch = bridgeAim.pitch(world, runner, face, bridgeAim.back(), height);
            }
            if (!Float.isFinite(pitch)) return false;
            aimAtFlatEntry(yaw, pitch, queued ? STEP : STEP / 3);
            return true;
        }

        private record ClassicPlan(SpeedFinish.ClassicLook look, int earlyCoast, int lateCoast, int brake,
                                   int landingTicks, double launchReserve, double sideCost, double landingAdvance) {}

        private static ClassicPlan chooseClassicHeading(float preferred, boolean immediate) {
            float bestYaw = preferred;
            ClassicPlan best = null;
            double bestError = Double.POSITIVE_INFINITY;
            double variation = .5 + 2.8 * (firstFaceFraction - .5);
            int firstOffset = immediate ? 17 : 11;
            for (int step = 0; 2 * step <= firstOffset + 8; step++) {
                int offset = centeredClassic ? (step % 2 == 0 ? -step : step + 1) : firstOffset - 2 * step;
                speedYaw = ordinaryPlacementHeading(preferred + returnSign * (float)(offset + variation));
                ClassicPlan fit = planClassic(immediate);
                if (fit == null || immediate && fit.launchReserve() < -.115) continue;
                double error = buildingLandingMomentum ? -fit.launchReserve()
                        : classicLandingError(fit.landingAdvance(), fit.launchReserve()) + fit.sideCost();
                if (error < bestError) {
                    best = fit;
                    bestError = error;
                    bestYaw = speedYaw;
                    if (buildingLandingMomentum ? fit.launchReserve() >= -.045 : bestError < .006) break;
                }
            }
            speedYaw = best == null ? preferred : bestYaw;
            return best;
        }

        private static ClassicPlan planClassic() {
            return planClassic(false);
        }

        private static double classicLandingError(double advance, double launchReserve) {
            // The final click turns the player slightly forward before touchdown.
            double target = BridgeAim.CLASSIC_FRONT_EDGE - landingInset - .003;
            double limit = BridgeAim.CLASSIC_FRONT_EDGE + .5 * runner.getBbWidth() - MIN_FOOT_OVERLAP;
            return Math.abs(advance - target) + 6 * Math.max(0, advance - limit)
                    + 4 * Math.max(0, -.10 - launchReserve);
        }

        private static ClassicPlan planClassic(boolean immediate) {
            int oldBrake = straightPlacement || recoveringAfterFlat || leavingGain || carryOpeningMomentum()
                    ? 0 : preview.brakeDuration(takeoff, preview.touchdown(takeoff));
            int entryTicks = ordinarySpeed ? (immediate ? ENTRY_TICKS : FIRST_CONTACT_TICKS) : 0;
            SpeedFinish.FirstContact contact = immediate || ordinarySpeed ? SpeedFinish.FirstContact.EXACT : SpeedFinish.FirstContact.WIDEST;
            Vec3[] turningInputs = ordinarySpeed ? predictEntryInputs(entryTicks - ENTRY_TICKS) : null;
            Vec3[] delayedInputs = ordinarySpeed && !immediate ? predictEntryInputs(FIRST_CONTACT_TICKS + 1 - ENTRY_TICKS) : null;
            ClassicPlan best = null;
            double bestError = Double.POSITIVE_INFINITY;
            for (int input = -oldBrake; input <= (ordinarySpeed && !buildingLandingMomentum ? 8 : 4); input++) {
                int brake = Math.max(0, -input);
                int earlyCoast = input <= 4 ? Math.max(0, input) : (input - 5) / 2;
                int lateCoast = input <= 4 ? 0 : 1 + (input - 5) % 2;
                int strafeDirection = straightPlacement ? 0 : returnSign;
                var model = new SpeedFinish(bridgeAim, runner, speedYaw, earlyCoast, lateCoast, brake, strafeDirection,
                        ordinarySpeed ? sightFraction : .5f, ordinarySpeed ? preferredDip : 1.8f, turningInputs);
                var look = model.classicLook(entryTicks, contact);
                double timingCost = 0;
                if (delayedInputs != null && look == null) {
                    model = new SpeedFinish(bridgeAim, runner, speedYaw, earlyCoast, lateCoast, brake, strafeDirection,
                            sightFraction, preferredDip, delayedInputs);
                    look = model.classicLook(FIRST_CONTACT_TICKS + 1, contact);
                    timingCost = 5;
                }
                if (look == null) continue;
                // Center Classics keep S through all five clicks. Only coast at the
                // end of the flight if the last placement has already finished.
                if (centeredClassic && lateCoast > 0 && look.dipUntil() > model.ticksToLanding() - lateCoast) continue;
                double advance = model.landingAdvance();
                double launchMargin = advance - 3.5 + 4 * (model.forwardSpeedAtLanding() - .255);
                double sideCost = ordinarySpeed ? model.sideExitCost(returnSign, centeredClassic) : 0;
                double error = timingCost;
                if (ordinarySpeed) {
                    error += classicLandingError(advance, launchMargin) + sideCost + .002 * (earlyCoast + lateCoast);
                    error += 10 * Math.max(0, .245 - model.forwardSpeedAtLanding());
                    if (buildingLandingMomentum)
                        error += 4 * Math.max(0, .14 - launchMargin) + (classicAfterFlat ? 8 : .012) * earlyCoast;
                    error += .75 * Math.max(0, look.dipUntil() - (model.ticksToLanding() - 1));
                } else error += Math.abs(advance - 3.58) + .012 * earlyCoast;
                if (error < bestError) {
                    bestError = error;
                    best = new ClassicPlan(look, earlyCoast, lateCoast, brake, model.ticksToLanding(), launchMargin, sideCost, advance);
                }
            }
            return best;
        }

        private static float placementStrength() { return Math.min(1f, segmentTurnAmount / (float)DEFAULT_PLACEMENT_TURN); }

        private static void scheduleSpeedEntry(int ticksToContact, float pitch) {
            speedEntryContact = tickSample + (long) ticksToContact * STEP;
            int duration = ENTRY_TICKS * STEP;
            long start = speedEntryContact - duration;
            if (start > sample) {
                pendingEntryStart = start;
                pendingEntryPitch = pitch;
                return;
            }
            beginSpeedEntry(start, pitch);
        }

        private static double entryTimeBias(boolean waited) {
            // Both replay endpoints need a visible change after angle quantization.
            return .11 * (speedStrokeMix - 1) + (classicAfterFlat ? (waited ? -.20 : .10) : 0);
        }

        private static int postFlatLeadIn(boolean waited) {
            // Put back about 15 ms of forward sight while keeping the first use on tick three.
            return classicAfterFlat && !waited ? (int)Math.round(STEP * (.28 + .04 * firstFaceFraction)) : 0;
        }

        private static Vec3[] predictEntryInputs(int waitTicks) {
            if (Double.isNaN(speedStrokeMix)) speedStrokeMix = ThreadLocalRandom.current().nextDouble(2);
            TurnPath path = new TurnPath();
            long start = (long)waitTicks * STEP;
            float initialYaw = waitTicks > 0 && sweep.active() ? sweep.yawAt(tickSample + start) : runner.getYRot();
            float end = directedYaw(initialYaw, speedYaw, -returnSign);
            int leadIn = postFlatLeadIn(waitTicks > 0);
            path.begin(start + leadIn, ENTRY_TICKS * STEP - leadIn, initialYaw, 0, end, 0);
            path.useReferenceStroke(true, speedStrokeMix);
            path.setTimeBias(entryTimeBias(waitTicks > 0));
            if (returning && tightRebound && sweep.active()) {
                long handoff = tickSample + start;
                path.roundReversal(sweep.yawAt(handoff) - sweep.yawAt(handoff - 1),
                        sweep.yaw(1) - sweep.yawAt(handoff));
            }
            Vec3[] inputs = new Vec3[ENTRY_TICKS + waitTicks];
            boolean sprint = runner.isSprinting();
            for (int i = 0; i < inputs.length; i++) {
                long time = (long)(i + 1) * STEP;
                float yaw = time <= start && sweep.active() ? sweep.yawAt(tickSample + time) : path.yawAt(time);
                int sector = Math.round(Math.abs(Mth.wrapDegrees(yaw - forwardYaw)) / 45);
                sector = Math.max(sector, approachSideSector(Math.abs(Mth.wrapDegrees(yaw - forwardYaw)), tickSample + time));
                if (tickSample + time == approachSideTick) sector = 2;
                if (tickSample + time == approachBackTick) sector = 4;
                if (sector >= 2) sprint = false;
                inputs[i] = rot(0, yaw + returnSign * sector * 45)
                        .scale(sprint ? .02548 : .0196);
            }
            return inputs;
        }

        private static void beginSpeedEntry(long start, float pitch) {
            boolean fromRebound = returning && tightRebound && sweep.active();
            tightRebound = false;
            // Both endpoints belong to one continuous curve. Frames between ticks sample
            // its absolute progress, so resampling a frame cannot restart the turn.
            int duration = Math.toIntExact(speedEntryContact - start);
            int leadIn = postFlatLeadIn(!earlyClassicAfterFlat);
            long motionStart = start + leadIn;
            double incomingRate = returning && sweep.active() ? sweep.yawAt(start) - sweep.yawAt(start - 1) : 0;
            double remainingYaw = fromRebound ? sweep.yaw(1) - sweep.yawAt(start) : 0;
            beginTurnKeys(true);
            sweep.begin(motionStart, duration - leadIn, runner.getYRot(), runner.getXRot(), directedYaw(speedYaw, -returnSign),
                    pitch, 0, placementPeak, 0);
            var random = ThreadLocalRandom.current();
            sweep.useReferenceStroke(true, speedStrokeMix);
            sweep.setTimeBias(entryTimeBias(!earlyClassicAfterFlat));
            if (fromRebound) sweep.roundReversal(incomingRate, remainingYaw);
            else sweep.carryYawRate(incomingRate);
            long descent = motionStart + (long)((duration - leadIn) * random.nextDouble(.20, .39));
            if (pitchArc.active()) {
                pitchArc.settle(descent, speedEntryContact, pitch);
            } else {
                // On the first speed after a flat the camera is already coming from
                // below. Follow the existing turn directly to its chosen placement sight.
                pitchArc.approach(motionStart, speedEntryContact, runner.getXRot(), pitch, random.nextDouble(-.16, .16));
            }
            facingBack = true;
            returning = false;
        }

        private static float ordinaryPlacementHeading(float target) {
            return ordinarySpeed ? TurnPath.boundedHeading(speedForwardEnd, target) : target;
        }

        private static Vec3 predictedAirEye(Vec3 heading, int ticks) {
            Vec3 eye = runner.getEyePosition(), velocity = runner.getDeltaMovement();
            Vec3 acceleration = ordinarySpeed
                    ? rot(0, speedYaw + 180 - (straightPlacement ? 0 : returnSign * 45)).scale(.0196)
                    : heading.scale(-.0196);
            for (int i = 0; i < ticks; i++) {
                boolean coast = ordinarySpeed && landingCoastAt(tickSample + (i + 1L) * STEP);
                Vec3 movement = coast ? velocity : velocity.add(acceleration);
                eye = eye.add(movement);
                velocity = new Vec3(movement.x * 0.91, (movement.y - 0.08) * 0.98, movement.z * 0.91);
            }
            return eye;
        }

        private static boolean hits(BridgeAim.Face face, float yaw, float pitch) {
            return hits(face,runner.getEyePosition(),yaw,pitch);
        }

        private static boolean hits(BridgeAim.Face face, Vec3 eye, float yaw, float pitch) {
            Vec3 ray = rot(pitch, yaw).scale(runner.blockInteractionRange());
            return face.matches(world.clip(new ClipContext(eye, eye.add(ray),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, runner)));
        }

        private static void aimAtFlatEntry(float yaw, float pitch, int duration) {
            flatTurnPitch = pitch;
            flatTurnEnd = sample + duration;
            if (!facingBack || returning) beginTurnKeys(true);
            sweep.begin(sample, duration, runner.getYRot(), runner.getXRot(), directedYaw(yaw, -returnSign), pitch);
            facingBack = true;
            returning = false;
        }

        private static float directedYaw(float target, int direction) {
            return directedYaw(runner.getYRot(), target, direction);
        }

        private static float directedYaw(float current, float target, int direction) {
            float end = near(current, target);
            return direction * (end - current) < -90 ? end + direction * 360 : end;
        }

        private static void gainLookBack(float yaw, float pitch) {
            float end = facingBack ? near(runner.getYRot(), yaw) : directedYaw(yaw, -returnSign);
            steeringLeft = returnSign < 0;
            applyLook(end, pitch);
            facingBack = true;
            returning = false;
        }

        private static void gainLookForward(int direction) {
            steeringLeft = direction < 0;
            float end = directedYaw(gainForwardYaw, direction);
            applyLook(end, gainForwardPitch);
            facingBack = false;
            returning = true;
        }

        private static void applyLook(float yaw, float pitch) {
            // changeLookDirection consumes scaled mouse deltas (0.15 degrees per unit).
            if (!flatJump && !usedGain && CYCLE.backward() && !returning && !placed.isEmpty()) {
                pitch = Math.max(pitch, runner.getXRot());
            }
            float delta = yaw - runner.getYRot();
            runner.turn(delta / 0.15, (pitch - runner.getXRot()) / 0.15);
            turnKeys.update(sample, turnAngle());
        }

        private static void logOpeningStop(Minecraft client, String reason) {
            var stack = client.player.getMainHandItem();
            int count = runner == null ? 0 : placed.size();
            if (count == FLAT_BLOCKS) reason = "Placed locally; missed rebound";
            else if (!(stack.getItem() instanceof BlockItem)) reason = "No block selected in main hand";
            lastOpenerResult = count + "/4  " + reason;
            com.mojang.logging.LogUtils.getLogger().info(
                    "Speed Telly opener stopped: {}; blocks={}, opener={}, placement={}, mainKey={}, useKey={}, item={}, count={}",
                    reason, count, "current", "next-tick",
                    activate.name(), client.options.keyUse.getName(), stack.getItem(), stack.getCount());
        }

        private static void abandonOpeningLedge(String reason) {
            logOpeningStop(Minecraft.getInstance(), reason);
            if (CYCLE.backward()) turnForward();
            clear();
            waitForRelease = true;
        }

        private static boolean beforeInput(Minecraft client) {
            candidate = null;
            if (!held() || !CYCLE.backward() || missStart >= 0) return false;
            if (ordinarySpeed && placed.isEmpty()) {
                if (tickSample < speedEntryContact) return false;
                if (tickSample > speedEntryContact) {
                    // If the first use was interrupted, its planned face and eye
                    // position are no longer valid. Give control back to the player.
                    clear();
                    waitForRelease = true;
                    return false;
                }
            }
            if (!flatJump && !usedGain && !flatSpeed && placed.isEmpty() && sweep.active()) return false;
            if (lastUseTick == clientTick) return false;
            if (placed.size() >= 5 && !usedGain && !unbraked.isDown()) return false;
            if ((changeBlocks && !blockStacks.update(runner.getInventory(), clientTick))
                    || !(runner.getMainHandItem().getItem() instanceof BlockItem)) {
                if (openingLedge != null) {
                    abandonOpeningLedge("No usable block stack");
                    return false;
                }
                turnForward();
                CYCLE.stop();
                return false;
            }

            BlockHitResult hit = client.hitResult instanceof BlockHitResult block
                    && block.getType() == HitResult.Type.BLOCK ? block : null;
            if ((flatJump || shapedSpeed) && (targetFace == null || !targetFace.matches(hit))) {
                if (openingLedge != null) {
                    String reason = targetFace == null ? "No attachment face selected"
                            : client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY ? "Entity under crosshair"
                            : hit == null ? "Crosshair missed the block"
                            : targetFace.anchor().equals(hit.getBlockPos()) ? "Crosshair hit the wrong face" : "Crosshair hit a different block";
                    if (flatLine == null && !sweep.active() && placed.isEmpty() && targetFace != null) abandonOpeningLedge(reason);
                    else noteOpeningIssue(reason);
                }
                return false;
            }
            if (openingLedge != null && placed.isEmpty() && !openingLedge.placeable(runner, hit, true)) {
                if (flatLine == null && !sweep.active()) abandonOpeningLedge("Block cannot attach here");
                else noteOpeningIssue("Block cannot attach here");
                return false;
            }
            if (pendingTap != null && (hit == null || !hit.getBlockPos().equals(pendingTap.hit().getBlockPos())
                    || hit.getDirection() != pendingTap.hit().getDirection())) {
                if (!sweep.active()) finishTap(false);
                return false;
            }
            if (firstClick) {
                if (sweep.active()) return false;
                firstClick = false;
                // Vanilla's actual camera ray must agree with the side and lower half we aimed at.
                if (hit == null || !firstFace.equals(hit.getBlockPos()) || firstSide != hit.getDirection()
                        || hit.getLocation().y - firstFace.getY() >= 0.5) {
                    turnForward();
                    CYCLE.stop();
                    return false;
                }
            }
            if (shapedSpeed && placed.size() == 4 && targetFace != null && runner.getBoundingBox().intersects(
                    new AABB(targetFace.destination()))) return false;
            if (hit == null) return false;
            var context = new BlockPlaceContext(runner, InteractionHand.MAIN_HAND, runner.getMainHandItem(), hit);
            candidate = context.getClickedPos().immutable();
            if ((flatJump || shapedSpeed) && !candidate.equals(targetFace.destination())) {
                noteOpeningIssue("Item targets a different block");
                candidate = null;
                return false;
            }
            if (missThisSegment) {
                candidate = null;
                beginMiss();
                return false;
            }
            beforeUse = world.getBlockState(candidate);
            lastUseTick = clientTick;
            return true;
        }

        private static void beginMiss() {
            missStart = flatLine == null ? sample : Math.max(sample, flatStrokeWall);
            missYaw = runner.getYRot();
            missPitch = runner.getXRot();
            missedClick = false;
            if (flatJump && flatLine == null) planChainedStroke(missStart);
            missExit = flatLine != null ? Math.max(missStart + STEP, flatLine.lastSample(queueNextTickSelected()))
                    : missStart + (flatJump ? 3L : 4L) * STEP;
            lastUseTick = clientTick;
            if (openingLedge != null) lastOpenerResult = "0/4  Queued miss";
            if (!flatJump) { lastSpeed = "Queued miss"; lastSpeedBlocks = 0; }
        }

        private static void animateMiss() {
            if (!returning) {
                long now = Math.clamp(sample, missStart, missExit);
                double progress = (now - missStart) / (double)(missExit - missStart);
                double glide = progress * progress * (3 - 2 * progress);
                float yaw = missYaw, pitch = missPitch;
                if (flatLine != null) {
                    flatStrokeSample = Math.max(flatStrokeSample, flatLine.hasContactSchedule()
                            ? flatLine.queuedSample(now, Long.MAX_VALUE) : now);
                    pitch = flatLine.pitch(flatStrokeSample);
                    yaw = flatLine.yaw(pitch);
                } else if (flatJump) {
                    pitch += (float)((Math.max(77, missPitch) - missPitch) * glide);
                } else {
                    double dip = Math.max(0, 2 * progress - 1);
                    pitch += (float)(1.7 * dip * dip * (3 - 2 * dip));
                }
                applyLook(yaw + (float)(missOffset * glide), pitch);
                if (sample < missExit) return;
                turnForward();
            }
            applyLook(sweep.yawAt(sample), pitchArc.active() ? pitchArc.at(sample) : sweep.pitchAt(sample));
            if (sweep.finished(sample)) {
                clear();
                waitForRelease = true;
            }
        }

        private static void tryLateClick(Minecraft client) {
            if (missedClick || sample < missStart + 2L * STEP || !runner.getOffhandItem().isEmpty()
                    || !(runner.getMainHandItem().getItem() instanceof BlockItem) || runner.isUsingItem()
                    || client.options.keyUse.isDown()) return;
            UseClick.pick(client);
            if (client.hitResult == null || client.hitResult.getType() != HitResult.Type.MISS) return;
            if (UseClick.press(client)) {
                missedClick = true;
                if (client.options.keyUse.consumeClick()) UseClick.use(client);
                UseClick.release(client);
            }
        }

        private static void afterInput(Minecraft client) {
            observeUse(client);
            if (!finishOnThisTick || placed.size() != 5) return;
            boolean waitForMovement = !usedGain && lateGroundClick();
            finishOnThisTick = false;
            if (!held()) {
                clear();
                return;
            }
            turnForward();
            // If the contact arrived on the physics boundary, the new surface and
            // forward turn must be sampled before the rebound can take its impulse.
            if (waitForMovement) return;
            CYCLE.tick(true, runner.getDeltaMovement().y, false, true, false);
            startSegment();
        }

        private static boolean lateGroundClick() {
            if (beforePhysics) return true;
            if (tickSample + STEP - sample >= STEP / 2 || bridgeAim == null) return false;
            AABB support = new AABB(bridgeAim.speedFace(3).destination());
            AABB next = runner.getBoundingBox().move(runner.getDeltaMovement());
            return next.maxX > support.minX && next.minX < support.maxX
                    && next.maxZ > support.minZ && next.minZ < support.maxZ;
        }

        private static float lastBlockYaw(long time) {
            if (finalLeadStart < 0) return speedYaw;
            double t = placementFraction(time);
            return finalDipFromYaw + finalYawLead * (float)SpeedFinish.placementProgress(t, placementEase);
        }

        private static double placementFraction(long time) {
            return Math.clamp((time - finalLeadStart) / (double)Math.max(1, finalLeadEnd - finalLeadStart), 0, 1);
        }

        private static double lastBlockYawRate() {
            if (finalLeadStart < 0 || sample > finalLeadEnd || finalLeadEnd <= finalLeadStart) return 0;
            double span = finalLeadEnd - finalLeadStart;
            double t = placementFraction(sample);
            double rate = SpeedFinish.placementSlope(t, placementEase);
            return finalYawLead * rate / span;
        }

        private static double lastBlockYawAcceleration() {
            if (finalLeadStart < 0 || sample > finalLeadEnd || finalLeadEnd <= finalLeadStart) return 0;
            double span = finalLeadEnd - finalLeadStart;
            double t = placementFraction(sample);
            double acceleration = SpeedFinish.placementAcceleration(t, placementEase);
            return finalYawLead * acceleration / (span * span);
        }

        private static void planLastClassicClick() {
            long remaining = finalDipEnd - sample;
            if (remaining <= 0) return;
            int ticks = (int)Math.max(1, (finalDipEnd - tickSample + STEP - 1) / STEP);
            var face = bridgeAim.speedFace(capLast ? 4 : 3);
            float from = runner.getYRot();
            Vec3 eye = predictedAirEye(rot(0, speedYaw), ticks);
            float maxLead = (float)((12 + 4 * firstFaceFraction) + (6 + 3 * firstFaceFraction) * segmentTurnAmount / 100);
            // The fourth block now exists. Fit the small lead-in against its actual
            // neighbor before beginning the fifth-block stroke.
            for (float lead = maxLead; ; lead = Math.max(0, lead - 1)) {
                float yaw = from + returnSign * lead;
                var window = SpeedFinish.window(bridgeAim, face, eye, rot(0, yaw),
                        runner.blockInteractionRange(), .07, .10);
                if (window != null) {
                    float low = Math.max(runner.getXRot(), Math.max(classicPitch, window.low()));
                    float high = Math.min(classicPitch + 12, window.high());
                    if (low <= high) {
                        float margin = Math.min(.35f, (high - low) / 4);
                        float pitch = Mth.clamp(classicPitch + finalDip, low + margin, high - margin);
                        if (hits(face, eye, yaw, pitch)) {
                            finalDip = pitch - classicPitch;
                            if (!gradualFinalDip) finalDipStart = sample;
                            finalDipFromYaw = from;
                            finalYawLead = returnSign * lead;
                            finalLeadStart = sample;
                            finalLeadEnd = finalDipEnd;
                            return;
                        }
                    }
                }
                if (lead == 0) return;
            }
        }

        private static void observeUse(Minecraft client) {
            if (candidate == null || world != client.level) return;
            if (!held()) {
                if (client.gui.screen() != null) noteOpeningIssue("Use opened a screen");
                return;
            }
            BlockState after = world.getBlockState(candidate);
            if (!after.equals(beforeUse) && !after.getCollisionShape(world, candidate).isEmpty()) {
                placed.add(candidate);
                if (openingLedge != null) {
                    openingUseIssue = null;
                    if (placed.size() == FLAT_BLOCKS) lastOpenerResult = "4/4  Placed on client";
                }
                if (changeBlocks) blockStacks.placed(runner.getInventory(), clientTick, runner.getAbilities().instabuild);
                inputReady = false;
                if (ordinarySpeed && placed.size() == 4) planLastClassicClick();
                if (!flatJump) {
                    lastSpeed = usedGain ? "Gain" : flatSpeed ? "Two supports" : "Classic";
                    lastSpeedBlocks = placed.size();
                }
                if (openingLedge != null && flatLine != null && flatLine.hasContactSchedule() && placed.size() < FLAT_BLOCKS) {
                    targetFace = bridgeAim.flatFace(placed.size());
                    inputReady = true;
                } else if (flatJump && flatLine == null && placed.size() == 1) {
                    sweep.clear();
                    // Continue the placement stroke toward the upcoming return.
                    planChainedStroke(sample);
                    joinFlatStroke();
                }
                // Fixed aim can finish the middle row before the player clears its center.
                // Reserve the fifth click for that top face before turning for the rebound.
                if (!flatJump && !shapedSpeed && !unbraked.isDown()
                        && bridgeAim != null && bridgeAim.needsCenterBlock(placed)) {
                    shapedSpeed = true;
                }
                if (pendingTap != null && candidate.equals(pendingTap.destination())) {
                    finishTap(true);
                } else if (placementComplete()) {
                    CYCLE.foundSupport();
                    if (normalRun && flatJump) startHop();
                    else turnForward();
                }
            } else if (openingLedge != null) {
                // The ray and hand passed validation. This is more specific than an earlier missed ray.
                if (client.gameMode != null && client.gameMode.isDestroying()) {
                    openingUseIssue = "Mining blocked Use";
                } else if (!runner.getAbilities().mayBuild && !runner.getMainHandItem().canPlaceOnBlockInAdventureMode(
                        new BlockInWorld(world, targetFace.anchor(), false))) {
                    openingUseIssue = "Item lacks build permission here";
                } else {
                    openingUseIssue = "Use ran; no local block appeared";
                }
            }
            if (pendingTap != null) finishTap(false);
            candidate = null;
        }

        private static void startHop() {
            var random = ThreadLocalRandom.current();
            hop = 1;
            hopAir = hopJump = false;
            hopWait = 0;
            hopEnd = flat.block(FLAT_BLOCKS);
            hopLedge = hopEnd;
            hopIndex = 0;
            hopOrder = HOP_SHORT;
            hopOut = bridgeAim.outward();
            hopFace = null;
            hopHeight = random.nextDouble(.3, .75);
            hopBias = (float)random.nextDouble(-3, 3);
            hopTurnEnd = 0;
            flatLine = null;
            flatEntry = null;
            flatTurnEnd = 0;
            pitchArc.clear();
            sweep.clear();
        }

        private static void hopTick(boolean mainHeld) {
            boolean ground = runner.onGround();
            if (runner.getY() < hopEnd.getY() - .5) {
                clear();
                waitForRelease = true;
                return;
            }
            if (ground && !mainHeld) {
                clear();
                return;
            }
            if (hop == 1 && ground) {
                normalJump();
            } else if (hop == 5 && ground && hopAir) {
                normalJump();
            } else if (hop == 5) {
                hopAir = true;
            } else if (hop == 2) {
                if (!ground) hopAir = true;
                if (ground && hopAir || hopAir && landingSoon()) {
                    flick();
                } else if (ground && ++hopWait > 10) {
                    clear();
                    waitForRelease = true;
                    return;
                }
            } else if (hop == 4) {
                if (ground) hopGround = true;
                else if (hopGround) sprintAir();
            }
            hopJump = hop == 2 && !hopAir || hop == 4;
            if (hop != 4 && sample >= hopTurnEnd) hopAim();
        }

        private static void normalJump() {
            hop = 2;
            hopAir = false;
            hopWait = 0;
            hopFace = null;
            hopShape(HOP_SHORT);
        }

        private static void hopShape(int[] order) {
            hopLedge = hopEnd;
            hopIndex = 0;
            hopOrder = order;
        }

        private static void flick() {
            var random = ThreadLocalRandom.current();
            hop = 4;
            hopShape(HOP_ORDER);
            hopGround = runner.onGround();
            hopFace = null;
            Vec3 unit = hopOut.getUnitVec3();
            Vec3 center = Vec3.atCenterOf(hopEnd);
            double along = runner.position().subtract(center).dot(unit);
            Vec3 ahead = center.add(unit.scale(along + 3)).subtract(runner.position());
            float forward = hopOut.toYRot();
            float aim = (float)Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
            float yaw = forward + Mth.clamp(Mth.wrapDegrees(aim - forward), -10f, 10f) + (float)random.nextDouble(-2, 2);
            int ticks = hopGround ? 1 : 2;
            sweep.begin(sample, STEP * ticks, runner.getYRot(), runner.getXRot(), directedYaw(yaw, returnSign),
                    (float)random.nextDouble(52, 62));
            sweep.useEvenSpeed();
            hopTurnEnd = sample + (long)STEP * ticks;
        }

        private static void sprintAir() {
            var random = ThreadLocalRandom.current();
            hop = 5;
            hopAir = true;
            hopFace = null;
            int ticks = random.nextInt(2, 4);
            float back = hopOut.toYRot() + 180 + hopBias;
            sweep.begin(sample, STEP * ticks, runner.getYRot(), runner.getXRot(), directedYaw(back, -returnSign),
                    (float)random.nextDouble(74, 80));
            sweep.useEvenSpeed();
            hopTurnEnd = sample + (long)STEP * ticks;
        }

        private static int ticksTo(double floor) {
            double y = runner.getY(), vy = runner.getDeltaMovement().y;
            for (int n = 1; n <= 20; n++) {
                y += vy;
                if (y <= floor) return n;
                vy = (vy - .08) * .98;
            }
            return 20;
        }

        private static double hopAlong() {
            return runner.position().subtract(Vec3.atCenterOf(hopEnd)).dot(hopOut.getUnitVec3());
        }

        private static double hopSpeed() {
            return runner.getDeltaMovement().dot(hopOut.getUnitVec3());
        }

        private static boolean landingSoon() {
            double top = hopEnd.getY() + 1;
            if (runner.getDeltaMovement().y >= 0 || runner.getY() <= top) return false;
            int n = ticksTo(top);
            return n <= 2 && hopAlong() + hopSpeed() * n < .7;
        }

        private static void hopAim() {
            Vec3 eye = runner.getEyePosition();
            var face = hopIndex < hopOrder.length ? new BridgeAim(hopLedge, hopOut, Vec3.ZERO).speedFace(hopOrder[hopIndex]) : null;
            float yaw = near(runner.getYRot(), hopOut.toYRot() + 180 + hopBias);
            float pitch = face == null ? Float.NaN : bridgeAim.pitch(world, runner, eye, face, rot(0, yaw), hopHeight, runner.getXRot());
            hopFace = Float.isFinite(pitch) ? face : null;
            if (hopFace == null) pitch = Mth.clamp(runner.getXRot(), 74, 84);
            sweep.begin(sample, STEP, runner.getYRot(), runner.getXRot(), yaw, pitch);
            sweep.useEvenSpeed();
        }

        private static int hopSide() {
            Vec3 unit = hopOut.getUnitVec3();
            Vec3 cross = new Vec3(-unit.z, 0, unit.x);
            double error = runner.position().subtract(Vec3.atCenterOf(hopEnd)).dot(cross)
                    + 3 * runner.getDeltaMovement().dot(cross);
            if (Math.abs(error) < .1) return 0;
            double yaw = Math.toRadians(runner.getYRot());
            double left = Math.cos(yaw) * cross.x + Math.sin(yaw) * cross.z;
            if (Math.abs(left) < .3) return 0;
            return -error * left > 0 ? 1 : -1;
        }

        private static boolean hopKey(KeyMapping key, net.minecraft.client.Options options) {
            if (key == options.keyJump) return hopJump;
            double angle = Math.abs(Mth.wrapDegrees(runner.getYRot() - hopOut.toYRot()));
            if (key == options.keyUp || key == options.keySprint) return angle < 60;
            if (key == options.keyDown) return angle > 120;
            int side = hopSide();
            return key == options.keyLeft ? side > 0 : side < 0;
        }

        private static void hopUse(Minecraft client) {
            if (hopFace == null || hop == 4 || lastUseTick == clientTick || !held()) return;
            if (client.player.isUsingItem() || client.gui.overlay() != null || client.options.keyUse.isDown()) return;
            BlockPos dest = hopFace.destination();
            if (runner.getBoundingBox().intersects(new AABB(dest))) return;
            if ((changeBlocks && !blockStacks.update(runner.getInventory(), clientTick))
                    || !(runner.getMainHandItem().getItem() instanceof BlockItem)) return;
            UseClick.pick(client);
            BlockHitResult hit = client.hitResult instanceof BlockHitResult block
                    && block.getType() == HitResult.Type.BLOCK ? block : null;
            if (!hopFace.matches(hit)) return;
            BlockState before = world.getBlockState(dest);
            if (!UseClick.press(client) || !client.options.keyUse.consumeClick()) return;
            lastUseTick = clientTick;
            UseClick.use(client);
            BlockState after = world.getBlockState(dest);
            if (after.equals(before) || after.getCollisionShape(world, dest).isEmpty()) return;
            if (changeBlocks) blockStacks.placed(runner.getInventory(), clientTick, runner.getAbilities().instabuild);
            targetFace = hopFace;
            if (hopOrder[hopIndex] != 4) hopEnd = dest;
            hopIndex++;
            hopFace = null;
        }

        private static boolean placementComplete() {
            if (flatJump) return placed.size() == FLAT_BLOCKS;
            if (usedGain) return flatSpeed ? placed.size() == 5 : !shapedSpeed && landingSupportBelow();
            if (shapedSpeed || flatSpeed) return placed.size() == 5;
            return !shapedSpeed && landingSupportBelow();
        }

        private static void finishTap(boolean landedBlock) {
            pendingTap = null;
            if (landedBlock) {
                CYCLE.foundSupport();
                turnForward();
            } else {
                gainLookBack(placementYaw, fixedPitch);
            }
        }

        private static boolean landingSupportBelow() {
            // A block directly below at the apex may be several blocks behind us at touchdown.
            // Keep extending until the descending feet can actually reach a new block this tick.
            double nextFootY = runner.getY() + runner.getDeltaMovement().y;
            for (BlockPos pos : placed) {
                if (pos.getX() != runner.getBlockX() || pos.getZ() != runner.getBlockZ()) continue;
                var shape = world.getBlockState(pos).getCollisionShape(world, pos);
                for (var box : shape.toAabbs()) {
                    double x = runner.getX() - pos.getX(), z = runner.getZ() - pos.getZ();
                    if (x >= box.minX && x <= box.maxX && z >= box.minZ && z <= box.maxZ
                            && nextFootY <= pos.getY() + box.maxY
                            && pos.getY() + box.maxY <= runner.getY() + 1.0e-5) return true;
                }
            }
            return false;
        }
    }
}
