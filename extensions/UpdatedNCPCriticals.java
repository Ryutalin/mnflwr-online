import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.player.movement.PreMovementPacketEvent;
import wtf.opal.event.subscriber.Subscribe;

import java.lang.reflect.Field;

import static wtf.opal.client.Constants.mc;

/**
 * Updated NCP criticals. After 3 ticks on solid ground, every position packet claims to be
 * airborne and alternates between a 1.7e-14 and a 1e-17 offset, so the server sees the player
 * hovering a hair above ground.
 */
public final class UpdatedNCPCriticals extends Extension {

    private int groundTicks;
    private Field positionReminder;

    public UpdatedNCPCriticals() {
        super("Updated NCP Criticals", "Criticals by claiming airborne at a negligible height", null);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        groundTicks = 0;
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (mc.player == null) {
            return;
        }
        groundTicks = mc.player.onGround() ? groundTicks + 1 : 0;
    }

    @Subscribe
    private void onMovementPacket(final PreMovementPacketEvent event) {
        if (mc.player == null || mc.level == null || groundTicks < 3) {
            return;
        }
        final BlockPos under = BlockPos.containing(mc.player.getX(), mc.player.getY() - 1.0, mc.player.getZ());
        final Block block = mc.level.getBlockState(under).getBlock();
        if (block instanceof AirBlock || block instanceof SlabBlock || block instanceof StairBlock) {
            return;
        }
        event.setY(event.getY() + (mc.player.tickCount % 2 == 0 ? 1.7E-14 : 1.0E-17));
        event.setOnGround(false);
        forcePositionPacket();
    }

    // The offset is below vanilla's 2e-4 resend threshold, so trip its 20-tick reminder instead
    private void forcePositionPacket() {
        try {
            if (positionReminder == null) {
                positionReminder = LocalPlayer.class.getDeclaredField("positionReminder");
                positionReminder.setAccessible(true);
            }
            positionReminder.setInt(mc.player, 20);
        } catch (final ReflectiveOperationException | RuntimeException ignored) {
            // Without it the onGround=false status packet still goes out
        }
    }
}
