import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import wtf.opal.client.OpalClient;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.player.mouse.MouseHelper;
import wtf.opal.client.feature.module.impl.utility.FastUseModule;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.client.feature.simulation.DirectionalInput;
import wtf.opal.client.feature.simulation.SimulatedPlayer;
import wtf.opal.client.feature.simulation.SimulatedPlayerInput;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.input.MouseHandleInputEvent;
import wtf.opal.event.impl.game.input.MoveInputEvent;
import wtf.opal.event.impl.game.player.interaction.ItemUseEvent;
import wtf.opal.event.impl.game.player.interaction.block.BlockPlacedEvent;
import wtf.opal.event.impl.render.RenderWorldEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.mixin.MinecraftClientAccessor;
import wtf.opal.utility.player.InputUtility;
import wtf.opal.utility.player.RaycastUtility;

import static wtf.opal.client.Constants.mc;

public final class GodBridge extends Extension {

    private final NumberSetting jumpInterval = new NumberSetting("Jump Interval", 7, 1, 7, 1);
    private final NumberSetting rotationSpeed = new NumberSetting("Rotation Speed", 0.35, 0.05, 1.0, 0.05);
    private final NumberSetting hoverDelay = new NumberSetting("Hover Delay", 500, 100, 2000, 50);
    private final BooleanSetting onlyBlocks = new BooleanSetting("Blocks Only", true);
    private final BooleanSetting autoJump = new BooleanSetting("Auto Jump", true);
    private final BooleanSetting ledgeSneak = new BooleanSetting("Ledge Sneak", true);

    private BlockPos hoverPos;
    private Direction hoverSide;
    private long hoverStart;
    private boolean locked;
    private float lockedYaw;
    private float lockedPitch;
    private float basePitch;
    private int bridgeY;
    private int placed;
    private boolean jumpQueued;
    private boolean jumpHeld;
    private long lastRender;
    private boolean rightSide;
    private boolean paused;
    private int pauseTicks;
    private boolean straight;
    private boolean firstPlaced;
    private int settledTicks;
    private boolean settled;

    public GodBridge() {
        super("God Bridge", "Rotates to the top edge of the block you face and places rapidly", null);
        registerSettings(jumpInterval, rotationSpeed, hoverDelay, onlyBlocks, autoJump, ledgeSneak);
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        reset();
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        reset();
    }

    private void reset() {
        releaseJump();
        clearHover();
        locked = false;
        placed = 0;
        jumpQueued = false;
        lastRender = 0L;
        rightSide = false;
        paused = false;
        pauseTicks = 0;
        straight = false;
        firstPlaced = false;
        settledTicks = 0;
        settled = false;
    }

    @Subscribe
    private void onRenderWorld(final RenderWorldEvent event) {
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;

        if (onlyBlocks.getValue() && !holdingBlock()) {
            unlock();
            clearHover();
            return;
        }

        final boolean engaged = engaged();
        if (!engaged) {
            unlock();
        }

        if (!locked) {
            updateHover();
            if (engaged && hoverReady()) {
                lock();
            }
        }

        if (locked) {
            final long now = System.nanoTime();
            float scale = 1.0f;
            if (lastRender != 0L) {
                scale = Math.min((now - lastRender) / 1.0E9f * 60.0f, 3.0f);
            }
            lastRender = now;
            rotate(scale);
        }
    }

    @Subscribe
    private void onPreTick(final PreGameTickEvent event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) return;

        if (onlyBlocks.getValue() && !holdingBlock()) {
            releaseJump();
            return;
        }

        if (!engaged()) {
            unlock();
            return;
        }

        if (!locked) return;

        settledTicks = rotated() ? settledTicks + 1 : 0;
        settled = settledTicks >= 5;

        if (mc.player.onGround() || straight) {
            lockedPitch = basePitch;
        } else if (firstPlaced) {
            final float pitch = airPitch();
            if (!Float.isNaN(pitch)) {
                lockedPitch = pitch;
            }
        }

        mc.hitResult = RaycastUtility.raycastBlock(mc.player.blockInteractionRange(), false, mc.player.getYRot(), mc.player.getXRot(), mc.player.getEyePosition());

        if (placed >= jumpInterval.getValue() && straight) {
            jumpQueued = true;
            placed = -1;
        }

        if (jumpHeld) {
            releaseJump();
        } else if (jumpQueued && autoJump.getValue() && mc.player.onGround()) {
            mc.options.keyJump.setDown(true);
            jumpHeld = true;
            jumpQueued = false;
        }

        final FastUseModule fastUse = OpalClient.getInstance().getModuleRepository().getModule(FastUseModule.class);
        if (fastUse == null || !fastUse.isEnabled()) {
            ((MinecraftClientAccessor) mc).setRightClickDelay(0);
        }
    }

    @Subscribe
    private void onBlockPlaced(final BlockPlacedEvent event) {
        if (!locked) return;
        firstPlaced = true;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getDirection() == Direction.UP) {
            bridgeY = hit.getBlockPos().getY() + 1;
        }
        if (straight) {
            placed++;
        }
    }

    @Subscribe
    private void onItemUse(final ItemUseEvent event) {
        if (!locked) return;
        if (paused || (!firstPlaced && !settled) || !isTarget(mc.hitResult)) {
            event.setCancelled();
        }
    }

    @Subscribe
    private void onMoveInput(final MoveInputEvent event) {
        if (!locked || mc.player == null || mc.level == null) return;

        if (!firstPlaced && !settled) {
            event.setForward(0.0f);
            event.setSideways(0.0f);
            event.setJump(false);
            event.setSneak(true);
            return;
        }

        if (!ledgeSneak.getValue() || !mc.player.onGround()) return;

        if (!simulate(event, false).isClipLedged()) return;

        if (holdingBlock() && willPlace(simulate(event, true).pos)) return;

        if (straight && autoJump.getValue() && holdingBlock()) {
            event.setJump(true);
            event.setSneak(false);
            return;
        }

        event.setJump(false);
        event.setSneak(true);
    }

    @Subscribe(priority = 1)
    private void onHandleInput(final MouseHandleInputEvent event) {
        if (!locked || mc.player == null || mc.level == null) return;
        if (!firstPlaced && !settled) return;
        if (paused) return;
        if (InputUtility.mouseDown(GLFW.GLFW_MOUSE_BUTTON_2)) return;
        if (!isTarget(mc.hitResult)) return;

        MouseHelper.getRightButton().setPressed();
    }

    private boolean isTarget(final HitResult hit) {
        return isTarget(hit, mc.player.position(), !mc.player.onGround());
    }

    private boolean isTarget(final HitResult hit, final Vec3 pos, final boolean air) {
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        if (blockHit.getDirection() == Direction.DOWN || !mc.level.getBlockState(blockHit.getBlockPos()).isSolidRender()) {
            return false;
        }
        final BlockPos place = blockHit.getBlockPos().relative(blockHit.getDirection());
        final int dy = place.getY() - bridgeY;
        if ((dy != 0 && !(dy == 1 && air)) || !mc.level.getBlockState(place).canBeReplaced()) {
            return false;
        }
        final int dx = place.getX() - Mth.floor(pos.x);
        final int dz = place.getZ() - Mth.floor(pos.z);
        return Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
    }

    private float airPitch() {
        final Vec3 eye = mc.player.getEyePosition();
        final double range = mc.player.blockInteractionRange();
        final float yaw = mc.player.getYRot();
        final float start = mc.player.getXRot();
        for (float step = 0.0f; step <= 40.0f; step += 0.5f) {
            final float up = start - step;
            final float down = start + step;
            if (down <= 90.0f && isTarget(RaycastUtility.raycastBlock(range, false, yaw, down, eye))) return down;
            if (up >= 50.0f && isTarget(RaycastUtility.raycastBlock(range, false, yaw, up, eye))) return up;
        }
        return Float.NaN;
    }

    private boolean willPlace(final Vec3 pos) {
        final Vec3 eye = pos.add(0.0D, mc.player.getEyeHeight(), 0.0D);
        final HitResult hit = RaycastUtility.raycastBlock(mc.player.blockInteractionRange(), false, mc.player.getYRot(), mc.player.getXRot(), eye);
        return isTarget(hit, pos, false);
    }

    private SimulatedPlayer simulate(final MoveInputEvent event, final boolean unclipped) {
        final DirectionalInput input = new DirectionalInput(
                event.getForward() > 0.0f,
                event.getForward() < 0.0f,
                event.getSideways() > 0.0f,
                event.getSideways() < 0.0f
        );
        final SimulatedPlayer sim = SimulatedPlayer.fromClientPlayer(
                mc.player,
                new SimulatedPlayerInput(input, false, mc.player.isSprinting(), false, unclipped)
        );
        sim.tick();
        return sim;
    }

    private void releaseJump() {
        if (!jumpHeld) return;
        mc.options.keyJump.setDown(false);
        jumpHeld = false;
    }

    private boolean engaged() {
        return mc.options.keyUse.isDown() && moving();
    }

    private boolean moving() {
        return mc.options.keyUp.isDown()
                || mc.options.keyDown.isDown()
                || mc.options.keyLeft.isDown()
                || mc.options.keyRight.isDown();
    }

    private void clearHover() {
        hoverPos = null;
        hoverSide = null;
        hoverStart = 0L;
    }

    private void unlock() {
        releaseJump();
        if (!locked) return;

        locked = false;
        placed = 0;
        jumpQueued = false;
        lastRender = 0L;
        pauseTicks = 0;
        paused = false;
        clearHover();
    }

    private void updateHover() {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            clearHover();
            return;
        }

        final Direction side = hit.getDirection();
        if (!side.getAxis().isHorizontal()) {
            clearHover();
            return;
        }

        final BlockPos pos = hit.getBlockPos();
        if (!pos.equals(hoverPos) || side != hoverSide) {
            hoverPos = pos;
            hoverSide = side;
            hoverStart = System.currentTimeMillis();
        }
    }

    private boolean hoverReady() {
        if (hoverPos == null || hoverSide == null) return false;
        return System.currentTimeMillis() - hoverStart >= hoverDelay.getValue().longValue();
    }

    private void lock() {
        final float yaw = movingYaw();
        straight = Mth.wrapDegrees(yaw) % 90.0f == 0.0f;

        if (straight) {
            updateSide(yaw);
            lockedYaw = yaw + (rightSide ? 45.0f : -45.0f);
            lockedPitch = 75.5f;
        } else {
            lockedYaw = yaw;
            lockedPitch = 75.5f;
        }

        basePitch = lockedPitch;
        bridgeY = hoverPos.getY();
        locked = true;
        placed = 0;
        jumpQueued = false;
        lastRender = 0L;
        firstPlaced = false;
        settledTicks = 0;
        settled = false;
    }

    private float movingYaw() {
        float forward = 0.0f;
        float strafe = 0.0f;
        if (mc.options.keyUp.isDown()) forward += 1.0f;
        if (mc.options.keyDown.isDown()) forward -= 1.0f;
        if (mc.options.keyLeft.isDown()) strafe += 1.0f;
        if (mc.options.keyRight.isDown()) strafe -= 1.0f;

        float direction = mc.player.getYRot();
        if (forward < 0.0f) direction += 180.0f;

        float offset = 90.0f;
        if (forward < 0.0f) offset = -45.0f;
        else if (forward > 0.0f) offset = 45.0f;

        if (strafe > 0.0f) direction -= offset;
        else if (strafe < 0.0f) direction += offset;

        direction += 180.0f;
        return Math.round(direction / 45.0f) * 45.0f;
    }

    private void updateSide(final float yaw) {
        if (!mc.player.onGround()) return;

        final double rad = Math.toRadians(yaw);
        boolean side = Mth.floor(mc.player.getX() + Math.cos(rad) * 0.5) != Mth.floor(mc.player.getX())
                || Mth.floor(mc.player.getZ() + Math.sin(rad) * 0.5) != Mth.floor(mc.player.getZ());

        final BlockPos ahead = BlockPos.containing(mc.player.position().relative(Direction.fromYRot(yaw), 0.6));
        if (mc.level.getBlockState(mc.player.blockPosition().below()).isAir()
                && mc.level.getBlockState(ahead.below()).isAir()) {
            side = !side;
        }

        rightSide = side;
    }

    private void rotate(final float scale) {
        final float yaw = mc.player.getYRot();
        final float pitch = mc.player.getXRot();
        final float yawDiff = Mth.wrapDegrees(lockedYaw - yaw);
        final float pitchDiff = lockedPitch - pitch;

        if (Math.abs(yawDiff) < 0.05f && Math.abs(pitchDiff) < 0.05f) {
            mc.player.setYRot(yaw + yawDiff);
            mc.player.setXRot(lockedPitch);
            return;
        }

        final float speed = 1.0f - (float) Math.pow(1.0f - rotationSpeed.getValue().floatValue(), scale);
        mc.player.setYRot(yaw + yawDiff * speed);
        mc.player.setXRot(Mth.clamp(pitch + pitchDiff * speed, -90.0f, 90.0f));
    }

    private boolean rotated() {
        final float yawDiff = Mth.wrapDegrees(lockedYaw - mc.player.getYRot());
        final float pitchDiff = lockedPitch - mc.player.getXRot();
        return Math.abs(yawDiff) < 0.05f && Math.abs(pitchDiff) < 0.05f;
    }

    private boolean holdingBlock() {
        final ItemStack stack = mc.player.getMainHandItem();
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem;
    }
}
