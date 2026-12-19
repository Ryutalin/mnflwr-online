import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import wtf.opal.client.feature.extension.CustomPacket;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.BindSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.bool.MultiSetting;
import wtf.opal.event.impl.game.packet.CustomPacketEvent;
import wtf.opal.event.impl.press.KeyPressEvent;
import wtf.opal.event.impl.press.MousePressEvent;
import wtf.opal.event.impl.render.Render2DEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.misc.chat.ChatUtility;
import wtf.opal.utility.render.Color;
import wtf.opal.utility.render.ColorUtility;
import wtf.opal.utility.render.mesh.Renderer2D;
import wtf.opal.utility.render.mesh.Texture;
import wtf.opal.utility.render.text.CustomTextRenderer;
import wtf.opal.utility.render.text.FontType;
import wtf.opal.utility.render.text.Fonts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static wtf.opal.client.Constants.mc;

public final class Ping extends Extension {

    private static final String CHANNEL = "ping:place";
    private static final int LIMIT = 2;
    private static final long LIFETIME = 3500;
    private static final int SIZE = 21;

    private record Data(long created, String sender) {
    }

    private record Mark(double x, double y, float alpha, String name, String dist) {
    }

    private final BindSetting key = new BindSetting("Ping Key", 1000 + GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
    private final BooleanSetting distance = new BooleanSetting("Distance", true);
    private final BooleanSetting player = new BooleanSetting("Player", true);
    private final MultiSetting info = new MultiSetting("Show info", distance, player);

    private final Map<BlockPos, Data> pings = new HashMap<>();
    private final float[] out = new float[2];
    private final Matrix4f matrix = new Matrix4f();
    private final Vector4f point = new Vector4f();
    private int used;
    private long refill;
    private Texture icon;
    private boolean missing;

    public Ping() {
        super("Ping", "Ping places in the world for connected friends", null);
        registerSettings(key, info);
    }

    @Override
    public void onDisable() {
        pings.clear();
        used = 0;
        if (icon != null) {
            icon.close();
            icon = null;
        }
        missing = false;
        super.onDisable();
    }

    @Subscribe
    private void onKey(final KeyPressEvent event) {
        if (key.matchesKey(event.getInteractionCode())) {
            ping();
        }
    }

    @Subscribe
    private void onMouse(final MousePressEvent event) {
        if (key.matchesMouseButton(event.getInteractionCode())) {
            ping();
        }
    }

    private void ping() {
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            return;
        }
        final long now = System.currentTimeMillis();
        if (now - refill >= LIFETIME) {
            used = 0;
            refill = now;
        }
        if (used >= LIMIT) {
            ChatUtility.error("Wait " + Math.max(1, (LIFETIME - (now - refill)) / 1000) + " seconds");
            return;
        }
        final Vec3 start = mc.player.getEyePosition(1.0f);
        final Vec3 end = start.add(mc.player.getViewVector(1.0f).scale(1000));
        final BlockHitResult hit = mc.level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        final BlockPos pos = hit.getBlockPos().above();
        used++;
        pings.put(pos, new Data(now, mc.player.getName().getString()));
        mc.player.makeSound(SoundEvents.EXPERIENCE_ORB_PICKUP);
        if (CustomPacket.peers().isEmpty()) {
            return;
        }
        new CustomPacket(CHANNEL)
                .put("x", pos.getX())
                .put("y", pos.getY())
                .put("z", pos.getZ())
                .send();
    }

    @Subscribe
    private void onPacket(final CustomPacketEvent event) {
        if (!event.getChannel().equals(CHANNEL) || mc.player == null) {
            return;
        }
        final CustomPacket packet = event.getPacket();
        final BlockPos pos = new BlockPos(packet.getInt("x", 0), packet.getInt("y", 0), packet.getInt("z", 0));
        pings.put(pos, new Data(System.currentTimeMillis(), event.getSender()));
        mc.player.makeSound(SoundEvents.EXPERIENCE_ORB_PICKUP);
    }

    @Subscribe
    private void onRender2D(final Render2DEvent event) {
        final long now = System.currentTimeMillis();
        pings.values().removeIf(data -> now - data.created() > LIFETIME);
        if (pings.isEmpty() || mc.player == null) {
            return;
        }
        if (icon == null && !missing) {
            icon = Texture.readResource("/assets/opal/icons/ping.png", false, FilterMode.LINEAR);
            missing = icon == null;
        }
        final double scale = mc.getWindow().getGuiScale();
        final double size = SIZE * scale;
        final Color theme = ColorUtility.interpolateColorsBackAndForth(7, 1,
                ColorUtility.getClientTheme().first,
                ColorUtility.getClientTheme().second);
        final Vec3 me = mc.player.position();
        final Vec3 cam = mc.gameRenderer.mainCamera().position();
        mc.gameRenderer.mainCamera().getViewRotationProjectionMatrix(matrix);
        final List<Mark> marks = new ArrayList<>();

        for (final Map.Entry<BlockPos, Data> entry : pings.entrySet()) {
            final BlockPos pos = entry.getKey();
            final Data data = entry.getValue();
            if (!project(Vec3.atCenterOf(pos), cam)) {
                continue;
            }
            final long age = now - data.created();
            final float alpha = Math.min(1f, age / 150f) * Math.min(1f, Math.max(0f, (LIFETIME - age) / 150f));
            if (alpha <= 0.02f) {
                continue;
            }
            final double x = out[0] * event.width() - size / 2;
            final double y = (1 - out[1]) * event.height() - size / 2;
            final int dist = (int) Math.sqrt(Math.pow(pos.getX() + 0.5 - me.x, 2) + Math.pow(pos.getZ() + 0.5 - me.z, 2));
            marks.add(new Mark(x, y, alpha, data.sender(), dist + "m"));
        }
        if (marks.isEmpty()) {
            return;
        }

        final Renderer2D renderer = icon != null ? Renderer2D.TEXTURE : Renderer2D.COLOR;
        renderer.begin();
        for (final Mark mark : marks) {
            final Color tint = theme.copy().a((int) (mark.alpha() * 255));
            if (icon != null) {
                renderer.texQuad(mark.x(), mark.y(), size, size, 0, 0, 0, 1, 1, tint);
            } else {
                renderer.quad(mark.x() + size / 4, mark.y() + size / 4, size / 2, size / 2, tint);
            }
        }
        if (icon != null) {
            renderer.render(icon.getTextureView(), icon.getSampler());
        } else {
            renderer.render();
        }

        final CustomTextRenderer font = Fonts.get(FontType.SPACE_GROTESK);
        font.begin(scale * 0.5);
        for (final Mark mark : marks) {
            final Color white = new Color(255, 255, 255, (int) (mark.alpha() * 255));
            if (player.getValue() && !mark.name().isEmpty()) {
                font.render(mark.name(), mark.x() + size / 2 - font.getWidth(mark.name(), true) / 2, mark.y() - font.getHeight(true), white, true);
            }
            if (distance.getValue()) {
                font.render(mark.dist(), mark.x() + size / 2 - font.getWidth(mark.dist(), true) / 2, mark.y() + size, white, true);
            }
        }
        font.end();
    }

    private boolean project(final Vec3 pos, final Vec3 cam) {
        point.set((float) (pos.x - cam.x), (float) (pos.y - cam.y), (float) (pos.z - cam.z), 1).mul(matrix);
        if (point.w <= 1.0e-4f) {
            return false;
        }
        out[0] = point.x / point.w * 0.5f + 0.5f;
        out[1] = point.y / point.w * 0.5f + 0.5f;
        return true;
    }
}
