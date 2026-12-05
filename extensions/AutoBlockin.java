import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import wtf.opal.client.OpalClient;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.player.mouse.MouseHelper;
import wtf.opal.client.feature.helper.impl.player.rotation.RotationHelper;
import wtf.opal.client.feature.helper.impl.player.rotation.model.impl.InstantRotationModel;
import wtf.opal.client.feature.module.impl.world.scaffold.ScaffoldModule;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.core.RotationSetting;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import wtf.opal.client.feature.helper.impl.player.timer.TimerHelper;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.impl.game.input.MouseHandleInputEvent;
import wtf.opal.event.impl.render.Render2DEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.player.InventoryUtility;
import wtf.opal.utility.player.RaycastUtility;
import wtf.opal.utility.player.RotationUtility;
import wtf.opal.utility.player.SlotHelper;
import wtf.opal.utility.render.Color;
import wtf.opal.utility.render.text.CustomTextRenderer;
import wtf.opal.utility.render.text.FontType;
import wtf.opal.utility.render.text.Fonts;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import static wtf.opal.client.Constants.mc;

public final class AutoBlockin extends Extension {

    private static final Direction[] ORDER = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN};
    private static final Direction[] ORDER_UP = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};
    private static final Direction[] DEFAULT_FACINGS = {Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH};
    private static final int PLACES = 5;
    private static final int AIM_LIMIT = 20;
    private static final long FADE = 125L;

    private record Node(BlockPos pos, int score) {
    }

    private final BooleanSetting disableInCreative = new BooleanSetting("Disable in creative", true);
    private final BooleanSetting disableObsidian = new BooleanSetting("Disable obsidian", true);
    private final BooleanSetting strongerBlocks = new BooleanSetting("Prioritize stronger blocks", false);
    private final BooleanSetting showPercentage = new BooleanSetting("Show percentage", true);
    private final BooleanSetting silentSwing = new BooleanSetting("Silent swing", false);
    private final BooleanSetting skipNearBed = new BooleanSetting("Skip near bed", true);
    private final RotationSetting rotation = new RotationSetting(InstantRotationModel.INSTANCE);

    private final Deque<BlockPos> retry = new ArrayDeque<>();
    private final Set<BlockPos> retrySet = new HashSet<>();
    private final Set<BlockPos> failed = new HashSet<>();
    private final BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();

    private List<BlockPos> path;
    private Direction[] facings;
    private BlockPos against;
    private BlockPos targetPos;
    private Direction face;
    private Vec2 lastAim;
    private int aimTicks;
    private int blockSlot = -1;
    private boolean active;
    private boolean full;
    private long startedAt;
    private long stoppedAt;
    private String percentText;

    public AutoBlockin() {
        super("AutoBlockin", "Places blocks around you until you are fully enclosed", null);
        registerSettings(disableInCreative, disableObsidian, strongerBlocks, showPercentage, silentSwing, skipNearBed, rotation.get());
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        reset();
        full = false;
        percentText = null;
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        if (active) {
            stop();
        } else {
            reset();
        }
    }

    @Subscribe
    private void onInput(final MouseHandleInputEvent event) {
        if (!active || mc.player == null) {
            return;
        }
        while (mc.options.keyPickItem.consumeClick()) {
        }
        MouseHelper.getRightButton().setDisabled();
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            if (active) {
                reset();
            }
            return;
        }
        if (!allowed()) {
            if (active) {
                stop();
            }
            return;
        }
        if (!active && !start()) {
            return;
        }
        place();
        if (active) {
            updateEnclosure();
        }
    }

    @Subscribe
    private void onRender2D(final Render2DEvent event) {
        if (!showPercentage.getValue() || percentText == null || mc.player == null || mc.gui.screen() != null) {
            return;
        }
        final long age = System.currentTimeMillis() - (active ? startedAt : stoppedAt);
        final int alpha;
        if (active) {
            alpha = (int) (Math.min(age, FADE) / (float) FADE * 240.0F);
        } else if (age >= FADE) {
            percentText = null;
            return;
        } else {
            alpha = (int) (240.0F - age / (float) FADE * 240.0F);
        }
        if (alpha <= 0) {
            return;
        }
        final double scale = mc.getWindow().getGuiScale();
        final CustomTextRenderer text = Fonts.get(FontType.JETBRAINS_MONO);
        text.begin(scale);
        final double width = text.getWidth(percentText, true);
        final Color color = full ? new Color(85, 255, 85, alpha) : new Color(255, 255, 255, alpha);
        text.render(percentText, event.width() / 2.0 - width / 2.0, event.height() / 2.0 + 11.0 * scale, color, true);
        text.end();
    }

    private boolean allowed() {
        final GameType mode = mc.gameMode.getPlayerMode();
        if (mode == GameType.ADVENTURE || mode == GameType.SPECTATOR) {
            return false;
        }
        if (mode == GameType.CREATIVE && disableInCreative.getValue()) {
            return false;
        }
        if (mc.gui.screen() != null || mc.player.isUsingItem() || mc.gameMode.isDestroying()) {
            return false;
        }
        return !OpalClient.getInstance().getModuleRepository().getModule(ScaffoldModule.class).isEnabled();
    }

    private boolean start() {
        final int slot = findSlot();
        if (slot == -1) {
            return false;
        }
        blockSlot = slot;
        active = true;
        startedAt = System.currentTimeMillis();
        lastAim = null;
        aimTicks = 0;
        final Direction facing = mc.player.getDirection();
        facings = new Direction[]{facing, facing.getClockWise(), facing.getOpposite(), facing.getCounterClockWise()};
        return true;
    }

    private void stop() {
        if (active && SlotHelper.getInstance().isActive() && mc.player != null) {
            SlotHelper.getInstance().stop();
        }
        reset();
    }

    private void reset() {
        if (active) {
            active = false;
            stoppedAt = System.currentTimeMillis();
        }
        blockSlot = -1;
        path = null;
        retry.clear();
        retrySet.clear();
        failed.clear();
        lastAim = null;
        facings = null;
        clearTarget();
    }

    private void clearTarget() {
        against = null;
        face = null;
        targetPos = null;
        aimTicks = 0;
    }

    private void place() {
        int slot = blockSlot;
        if (slot < 0 || !usable(stackAt(slot))) {
            slot = findSlot();
            if (slot == -1) {
                stop();
                return;
            }
            blockSlot = slot;
        }
        SlotHelper.setCurrentItem(slot).silence(SlotHelper.Silence.NONE);
        final ItemStack held = mc.player.getMainHandItem();
        final Vec3 eye = mc.player.getEyePosition();

        failed.clear();
        for (int i = 0; i < PLACES; i++) {
            if (!(hasTarget() || findTarget() || retryTarget())) {
                clearTarget();
                break;
            }
            final Vec2 sorting = lastAim != null ? lastAim : RotationUtility.getRotation();
            final BlockHitResult faceHit = RaycastUtility.findFaceHit(against, face, eye, sorting);
            if (faceHit == null) {
                fail();
                continue;
            }
            final Vec2 aim = RotationUtility.getVanillaRotation(RotationUtility.getRotationFromPosition(eye, faceHit.getLocation()));
            final BlockHitResult planned = trace(aim, eye);
            if (planned == null || !canPlace(planned, held)) {
                fail();
                continue;
            }
            lastAim = aim;
            RotationHelper.getHandler().rotate(aim, rotation.createModel());

            final BlockHitResult current = trace(RotationUtility.getRotation(), eye);
            if (current == null) {
                if (++aimTicks > AIM_LIMIT) {
                    fail();
                    continue;
                }
                return;
            }
            if (mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, current).consumesAction()) {
                swing();
                if (path != null && !path.isEmpty() && path.getFirst().equals(targetPos)) {
                    path.removeFirst();
                }
                clearTarget();
                return;
            }
            fail();
        }
        if (lastAim != null) {
            RotationHelper.getHandler().rotate(lastAim, rotation.createModel());
        }
    }

    private void swing() {
        if (silentSwing.getValue()) {
            if (!TimerHelper.getInstance().attacksPaused) mc.player.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
        } else {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    private BlockHitResult trace(final Vec2 rot, final Vec3 eye) {
        final HitResult hit = RaycastUtility.raycastBlock(mc.player.blockInteractionRange(), false, rot.x, rot.y, eye);
        if (hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(against) && block.getDirection() == face) {
            return block;
        }
        return null;
    }

    private boolean canPlace(final BlockHitResult hit, final ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem)) {
            return false;
        }
        return new BlockPlaceContext(mc.player, InteractionHand.MAIN_HAND, stack, hit).canPlace();
    }

    private void updateEnclosure() {
        final BlockPos own = playerPos();
        final int x = own.getX();
        final int y = own.getY();
        final int z = own.getZ();
        int count = 0;
        if (solid(x, y + 2, z)) count++;
        if (solid(x + 1, y, z)) count++;
        if (solid(x - 1, y, z)) count++;
        if (solid(x, y, z + 1)) count++;
        if (solid(x, y, z - 1)) count++;
        if (solid(x + 1, y + 1, z)) count++;
        if (solid(x - 1, y + 1, z)) count++;
        if (solid(x, y + 1, z + 1)) count++;
        if (solid(x, y + 1, z - 1)) count++;
        final int percent = Math.round(count / 9.0F * 100.0F);
        percentText = percent + "%";
        full = percent == 100;
        if (full) {
            setEnabled(false);
        }
    }

    private boolean solid(final int x, final int y, final int z) {
        return support(mc.level.getBlockState(scratch.set(x, y, z)));
    }

    private ItemStack stackAt(final int slot) {
        return mc.player.getInventory().getNonEquipmentItems().get(slot);
    }

    private int findSlot() {
        int slot = -1;
        int most = 0;
        float best = -1.0F;
        for (int i = 0; i < 9; i++) {
            final ItemStack stack = stackAt(i);
            if (!usable(stack)) {
                continue;
            }
            final int size = stack.getCount();
            if (strongerBlocks.getValue()) {
                final float ticks = breakTicks(((BlockItem) stack.getItem()).getBlock());
                if (ticks > best || ticks == best && size > most) {
                    best = ticks;
                    most = size;
                    slot = i;
                }
                continue;
            }
            if (size > most) {
                most = size;
                slot = i;
            }
        }
        return slot;
    }

    private float breakTicks(final Block block) {
        final BlockState state = block.defaultBlockState();
        final float hardness = state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (hardness < 0.0F) {
            return 0.0F;
        }
        return hardness * (state.requiresCorrectToolForDrops() ? 100.0F : 30.0F);
    }

    private boolean usable(final ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item) || stack.getCount() <= 0) {
            return false;
        }
        final Block block = item.getBlock();
        if (block == Blocks.PUMPKIN || disableObsidian.getValue() && block == Blocks.OBSIDIAN) {
            return false;
        }
        return InventoryUtility.isGoodBlock(block);
    }

    private BlockPos playerPos() {
        return mc.player.blockPosition();
    }

    private boolean playerBlock(final BlockPos pos) {
        final BlockPos own = playerPos();
        return pos.equals(own) || pos.equals(own.above());
    }

    private BlockState stateAt(final BlockPos pos) {
        return mc.level.getBlockState(pos);
    }

    private boolean replaceable(final BlockPos pos) {
        return stateAt(pos).canBeReplaced();
    }

    private boolean support(final BlockState state) {
        return !state.isAir() && !state.canBeReplaced() && !InventoryUtility.isBlockInteractable(state.getBlock());
    }

    private boolean passable(final BlockPos pos) {
        final BlockState state = stateAt(pos);
        if (state.canBeReplaced()) {
            return true;
        }
        if (state.getBlock() instanceof SlabBlock) {
            return state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
        }
        return state.is(Blocks.SNOW);
    }

    private boolean hasSupport(final BlockPos pos) {
        for (final Direction dir : Direction.values()) {
            if (support(stateAt(pos.relative(dir)))) {
                return true;
            }
        }
        return false;
    }

    private boolean bedAdjacent(final BlockPos pos) {
        return stateAt(pos.east()).getBlock() instanceof BedBlock
                || stateAt(pos.west()).getBlock() instanceof BedBlock
                || stateAt(pos.south()).getBlock() instanceof BedBlock
                || stateAt(pos.north()).getBlock() instanceof BedBlock
                || stateAt(pos.below()).getBlock() instanceof BedBlock;
    }

    private int horizontalDistance(final BlockPos a, final BlockPos b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getZ() - b.getZ()));
    }

    private int nearestDistance(final BlockPos pos, final Set<BlockPos> set) {
        int best = Integer.MAX_VALUE;
        for (final BlockPos other : set) {
            final int dx = Math.abs(pos.getX() - other.getX());
            final int dz = Math.abs(pos.getZ() - other.getZ());
            final int dy = Math.abs(pos.getY() - other.getY());
            best = Math.min(best, Math.max(dx, dz) + dy * 2);
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    private boolean skip(final BlockPos pos) {
        return failed.contains(pos) || playerBlock(pos) || skipNearBed.getValue() && bedAdjacent(pos);
    }

    private boolean ownVertical(final BlockPos pos, final Direction dir) {
        return pos.equals(playerPos()) && (dir == Direction.UP || dir == Direction.DOWN);
    }

    private Direction[] facings() {
        return facings != null ? facings : DEFAULT_FACINGS;
    }

    private boolean hasTarget() {
        return against != null && face != null && targetPos != null && !playerBlock(targetPos) && replaceable(targetPos);
    }

    private void fail() {
        markFailed();
        clearTarget();
    }

    private void markFailed() {
        if (targetPos == null) {
            return;
        }
        failed.add(targetPos);
        if (path != null && !path.isEmpty() && targetPos.equals(path.getFirst())) {
            if (!retrySet.contains(targetPos)) {
                addRetry(targetPos);
            }
            path = null;
        }
        if (!retrySet.contains(targetPos) && !playerBlock(targetPos)) {
            addRetry(targetPos);
        }
    }

    private void addRetry(final BlockPos pos) {
        if (retry.size() >= 3) {
            final BlockPos old = retry.pollFirst();
            if (old != null) {
                retrySet.remove(old);
            }
        }
        retry.addLast(pos);
        retrySet.add(pos);
    }

    private boolean retryTarget() {
        int left = retry.size();
        while (left-- > 0 && !retry.isEmpty()) {
            final BlockPos pos = retry.pollFirst();
            if (pos == null) {
                continue;
            }
            if (skip(pos) || !replaceable(pos)) {
                retrySet.remove(pos);
                continue;
            }
            if (findSupport(pos)) {
                retrySet.remove(pos);
                return true;
            }
            retry.addLast(pos);
        }
        return false;
    }

    private boolean followPath(final List<BlockPos> list) {
        if (list == null || list.isEmpty()) {
            return false;
        }
        path = list;
        while (!path.isEmpty() && playerBlock(path.getFirst())) {
            path.removeFirst();
        }
        if (path.isEmpty()) {
            return false;
        }
        final BlockPos next = path.getFirst();
        return !skip(next) && findSupport(next);
    }

    private boolean findTarget() {
        final BlockPos own = playerPos();
        final BlockPos roof = own.above(2);
        if (path != null && !path.isEmpty()) {
            while (!path.isEmpty() && (retrySet.contains(path.getFirst()) || playerBlock(path.getFirst()))) {
                path.removeFirst();
            }
            if (!path.isEmpty() && !skip(path.getFirst()) && findSupport(path.getFirst())) {
                return true;
            }
        }
        if (replaceable(roof) && hasSupport(roof) && !skip(roof) && findSupport(roof)) {
            return true;
        }
        if (replaceable(roof) && followPath(findPath(roof, own, 8, -2, 6))) {
            return true;
        }
        for (final Direction facing : facings()) {
            final BlockPos below = own.below().relative(facing);
            final BlockPos feet = own.relative(facing);
            final BlockPos head = feet.above();
            if (replaceable(below)) {
                if (hasSupport(below)) {
                    if (!skip(below) && findSupport(below, ORDER_UP)) {
                        return true;
                    }
                } else if (followPath(findPath(below, own, 4, -6, 0))) {
                    return true;
                }
            }
            if (replaceable(feet)) {
                if (!skip(feet) && findSupportBeside(feet, own, facing)) {
                    return true;
                }
                if (!hasSupport(feet)) {
                    if (followPath(findPath(feet, own, 4, -3, 1))) {
                        return true;
                    }
                } else if (!skip(feet) && findSupport(feet, ORDER)) {
                    return true;
                }
            }
            if (!replaceable(head)) {
                continue;
            }
            if (hasSupport(head)) {
                if (!skip(head) && findSupport(head, ORDER)) {
                    return true;
                }
                continue;
            }
            if (followPath(findPath(head, own, 4, -2, 2))) {
                return true;
            }
        }
        return replaceable(roof) && hasSupport(roof) && !skip(roof) && findSupport(roof);
    }

    private boolean findSupport(final BlockPos pos) {
        final BlockPos own = playerPos();
        if (pos.equals(own.north()) || pos.equals(own.south())) {
            return false;
        }
        final BlockPos below = own.below();
        if (pos.equals(below.east()) || pos.equals(below.west()) || pos.equals(below.north()) || pos.equals(below.south())) {
            return findSupport(pos, ORDER_UP);
        }
        return findSupport(pos, ORDER);
    }

    private boolean findSupport(final BlockPos pos, final Direction[] order) {
        if (playerBlock(pos)) {
            return false;
        }
        for (final Direction dir : order) {
            final BlockPos neighbor = pos.relative(dir.getOpposite());
            if (ownVertical(neighbor, dir)) {
                continue;
            }
            if (support(stateAt(neighbor))) {
                against = neighbor;
                face = dir;
                targetPos = pos;
                return true;
            }
        }
        return false;
    }

    private boolean findSupportBeside(final BlockPos pos, final BlockPos own, final Direction facing) {
        if (playerBlock(pos)) {
            return false;
        }
        if (pos.getY() == own.getY()) {
            if (!ownVertical(own, facing) && support(stateAt(own))) {
                against = own;
                face = facing;
                targetPos = pos;
                return true;
            }
            final BlockPos below = pos.below();
            if (!ownVertical(below, Direction.UP) && support(stateAt(below))) {
                against = below;
                face = Direction.UP;
                targetPos = pos;
                return true;
            }
        }
        return findSupport(pos, ORDER);
    }

    private void scan(final Set<BlockPos> solids, final Set<BlockPos> open, final BlockPos center, final int r, final int minY, final int maxY) {
        final int x = center.getX();
        final int y = center.getY();
        final int z = center.getZ();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                for (int k = minY - 1; k <= maxY + 1; k++) {
                    cursor.set(x + i, y + k, z + j);
                    if (playerBlock(cursor)) {
                        continue;
                    }
                    if (support(stateAt(cursor))) {
                        solids.add(cursor.immutable());
                        continue;
                    }
                    if (k < minY || k > maxY || !passable(cursor)) {
                        continue;
                    }
                    final BlockPos pos = cursor.immutable();
                    if (!retrySet.contains(pos)) {
                        open.add(pos);
                    }
                }
            }
        }
    }

    private List<BlockPos> findPath(final BlockPos pos, final BlockPos own, final int r, final int minY, final int maxY) {
        final Set<BlockPos> solids = new HashSet<>();
        final Set<BlockPos> open = new HashSet<>();
        scan(solids, open, own, r, minY, maxY);
        if (open.isEmpty()) {
            return null;
        }
        for (final Direction dir : Direction.values()) {
            if (solids.contains(pos.relative(dir.getOpposite()))) {
                return null;
            }
        }
        final List<BlockPos> starts = new ArrayList<>();
        for (final BlockPos candidate : open) {
            if (horizontalDistance(candidate, own) > 3) {
                continue;
            }
            for (final Direction dir : Direction.values()) {
                if (solids.contains(candidate.relative(dir))) {
                    starts.add(candidate);
                    break;
                }
            }
        }
        if (starts.isEmpty()) {
            return null;
        }
        final Set<BlockPos> goals = new HashSet<>();
        for (final Direction dir : Direction.values()) {
            final BlockPos goal = pos.relative(dir.getOpposite());
            if (open.contains(goal) && !retrySet.contains(goal)) {
                goals.add(goal);
            }
        }
        if (goals.isEmpty()) {
            return null;
        }
        final int size = open.size();
        final int limit = Math.min(8000, Math.max(500, size * 2));
        final PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingInt(Node::score));
        final Map<BlockPos, Integer> cost = new HashMap<>(size);
        final Map<BlockPos, BlockPos> parent = new HashMap<>(size);
        for (final BlockPos start : starts) {
            cost.put(start, 0);
            parent.put(start, null);
            queue.add(new Node(start, nearestDistance(start, goals)));
        }
        final Set<BlockPos> closed = new HashSet<>();
        int visited = 0;
        BlockPos found = null;
        while (!queue.isEmpty()) {
            final BlockPos current = queue.poll().pos();
            if (!closed.add(current)) {
                continue;
            }
            if (goals.contains(current)) {
                found = current;
                break;
            }
            if (++visited > limit) {
                break;
            }
            final int base = cost.get(current);
            for (final Direction dir : Direction.values()) {
                final BlockPos next = current.relative(dir);
                if (!open.contains(next) || closed.contains(next)) {
                    continue;
                }
                final int total = base + 1 + (current.getY() != next.getY() ? 1 : 0);
                final Integer old = cost.get(next);
                if (old == null || total < old) {
                    cost.put(next, total);
                    parent.put(next, current);
                    queue.add(new Node(next, total + nearestDistance(next, goals)));
                }
            }
        }
        if (found == null) {
            return null;
        }
        final List<BlockPos> route = new ArrayList<>();
        for (BlockPos step = found; step != null; step = parent.get(step)) {
            route.add(step);
        }
        Collections.reverse(route);
        final List<BlockPos> out = new ArrayList<>();
        for (final BlockPos step : route) {
            if (!support(stateAt(step)) && !playerBlock(step)) {
                out.add(step);
            }
        }
        return out;
    }
}
