import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import dev.moonbyte.UiServer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.helper.impl.target.TargetResolver;
import wtf.opal.client.feature.module.setting.impl.ColorSetting;
import wtf.opal.client.feature.module.setting.impl.GroupSetting;
import wtf.opal.client.feature.module.setting.impl.StringSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.mode.ModeSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.misc.INameable;

import java.io.InputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static wtf.opal.client.Constants.mc;

public final class MoonHud extends Extension {

    public enum ColorMode implements INameable {
        STATIC("Static"),
        GRADIENT("Gradient"),
        PULSING("Pulsing"),
        MOON("Moon"),
        ASTOLFO("Astolfo");

        private final String name;

        ColorMode(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    public enum WatermarkMode implements INameable {
        LOGO("Logo"),
        TEXT("Text"),
        INFORMATIVE("Informative");

        private final String name;

        WatermarkMode(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    public enum Sidebar implements INameable {
        RIGHT("Right"),
        LEFT("Left"),
        OUTLINE("Outline"),
        NONE("None");

        private final String name;

        Sidebar(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    public enum Suffix implements INameable {
        SPACE("Space"),
        DASH("Dash (-)"),
        BRACES("Braces ()"),
        NONE("None");

        private final String name;

        Suffix(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    public enum Font implements INameable {
        ROBOTO("Roboto"),
        INTER("Inter"),
        VERDANA("Verdana"),
        TAHOMA("Tahoma");

        private final String name;

        Font(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    public enum Design implements INameable {
        MOON("Moon"),
        BASIC("Basic");

        private final String name;

        Design(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    private final ModeSetting<Font> font = new ModeSetting<>("Font", Font.ROBOTO);
    private final ModeSetting<ColorMode> colorMode = new ModeSetting<>("Color Mode", ColorMode.GRADIENT);
    private final BooleanSetting accentColor = new BooleanSetting("Use Click GUI Color", false);
    private final ColorSetting color = new ColorSetting("Color", 0xFF62E6FE);
    private final ColorSetting secondColor = new ColorSetting("Second Color", 0xFF8E32FE);
    private final NumberSetting fadeOffset = new NumberSetting("Fade Offset", 0.8, 0.1, 1.5, 0.1);
    private final GroupSetting colors = new GroupSetting("Colors", colorMode, accentColor, color, secondColor, fadeOffset);

    private final ModeSetting<WatermarkMode> watermarkMode = new ModeSetting<>("Watermark Mode", WatermarkMode.LOGO);
    private final StringSetting clientName = new StringSetting("Client Name", "Moon");
    private final GroupSetting watermark = new GroupSetting("Watermark", watermarkMode, clientName);

    private final ModeSetting<Sidebar> sidebar = new ModeSetting<>("Sidebar", Sidebar.RIGHT);
    private final ModeSetting<Suffix> suffix = new ModeSetting<>("Suffix Style", Suffix.SPACE);
    private final BooleanSetting lowercase = new BooleanSetting("Lowercase", false);
    private final BooleanSetting rounded = new BooleanSetting("Rounded", false);
    private final BooleanSetting glow = new BooleanSetting("Colored Glow", false);
    private final NumberSetting spacing = new NumberSetting("Vertical Spacing", 3, 1, 10, 1);
    private final GroupSetting moduleList = new GroupSetting("Module List", sidebar, suffix, lowercase, rounded, glow, spacing);

    private final BooleanSetting showFps = new BooleanSetting("Show FPS", true);
    private final BooleanSetting showBps = new BooleanSetting("Show BPS", true);
    private final BooleanSetting showBuild = new BooleanSetting("Show Build", true);
    private final GroupSetting information = new GroupSetting("Information", showFps, showBps, showBuild);

    private final BooleanSetting potionIcons = new BooleanSetting("Show Icons", true);
    private final GroupSetting potions = new GroupSetting("Potions", potionIcons);

    private final ModeSetting<Design> design = new ModeSetting<>("Design", Design.MOON);
    private final BooleanSetting syncTarget = new BooleanSetting("Sync With Module List", true);
    private final ColorSetting targetColor = new ColorSetting("Target Color", 0xFFFF0000);
    private final BooleanSetting playersOnly = new BooleanSetting("Players Only", true);
    private final GroupSetting targetHud = new GroupSetting("Target HUD", design, syncTarget, targetColor, playersOnly);

    private final Map<String, String> iconCache = new HashMap<>();
    private final Map<String, String> skinCache = new HashMap<>();
    private Set<String> lastEffects = new HashSet<>();
    private double lastX;
    private double lastZ;
    private double bps;
    private int ticks;

    public MoonHud() {
        super("Moon HUD", "Feeds potion effects, targets and openmoon HUD settings to the moon theme", null);
        registerSettings(font, colors, watermark, moduleList, information, potions, targetHud);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        ticks = 0;
        lastEffects = new HashSet<>();
        if (mc.player != null) {
            lastX = mc.player.getX();
            lastZ = mc.player.getZ();
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        final JsonObject event = new JsonObject();
        event.addProperty("active", false);
        UiServer.broadcast("moonHud", event);
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        ticks++;
        final JsonObject payload = new JsonObject();
        payload.addProperty("active", true);
        payload.add("config", config());
        payload.addProperty("fps", mc.getFps());
        payload.addProperty("username", mc.getUser().getName());
        payload.addProperty("server", server());
        payload.addProperty("chatOpen", mc.gui.screen() instanceof ChatScreen);

        if (mc.player == null || mc.level == null) {
            payload.addProperty("inGame", false);
            payload.add("effects", new JsonArray());
            payload.add("target", JsonNull.INSTANCE);
            UiServer.broadcast("moonHud", payload);
            return;
        }

        payload.addProperty("inGame", true);
        final double dx = mc.player.getX() - lastX;
        final double dz = mc.player.getZ() - lastZ;
        lastX = mc.player.getX();
        lastZ = mc.player.getZ();
        bps = Math.sqrt(dx * dx + dz * dz) * 20.0;
        payload.addProperty("bps", bps);
        payload.addProperty("x", mc.player.getX());
        payload.addProperty("y", mc.player.getY());
        payload.addProperty("z", mc.player.getZ());
        payload.addProperty("ping", ping());
        payload.add("effects", effects());
        payload.add("target", target());
        UiServer.broadcast("moonHud", payload);
    }

    private JsonObject config() {
        final JsonObject config = new JsonObject();
        config.addProperty("font", font.getValue().getName());
        config.addProperty("colorMode", colorMode.getValue().getName());
        config.addProperty("useAccent", accentColor.getValue());
        config.addProperty("color", color.getValue());
        config.addProperty("secondColor", secondColor.getValue());
        config.addProperty("fadeOffset", fadeOffset.getValue());
        config.addProperty("watermarkMode", watermarkMode.getValue().getName());
        config.addProperty("clientName", clientName.getValue());
        config.addProperty("sidebar", sidebar.getValue().getName());
        config.addProperty("suffix", suffix.getValue().name());
        config.addProperty("lowercase", lowercase.getValue());
        config.addProperty("rounded", rounded.getValue());
        config.addProperty("glow", glow.getValue());
        config.addProperty("spacing", spacing.getValue());
        config.addProperty("showFps", showFps.getValue());
        config.addProperty("showBps", showBps.getValue());
        config.addProperty("showBuild", showBuild.getValue());
        config.addProperty("potionIcons", potionIcons.getValue());
        config.addProperty("design", design.getValue().getName());
        config.addProperty("syncTarget", syncTarget.getValue());
        config.addProperty("targetColor", targetColor.getValue());
        return config;
    }

    private static String server() {
        final ServerData data = mc.getCurrentServer();
        if (data != null) return data.ip;
        return mc.getSingleplayerServer() != null ? "Singleplayer" : "Menu";
    }

    private static int ping() {
        if (mc.getConnection() == null || mc.player == null) return 0;
        final PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : info.getLatency();
    }

    private JsonArray effects() {
        final JsonArray array = new JsonArray();
        final Set<String> ids = new HashSet<>();
        for (final MobEffectInstance instance : mc.player.getActiveEffects()) {
            ids.add(instance.getEffect().getRegisteredName());
        }
        final boolean sendIcons = ticks % 20 == 0 || !ids.equals(lastEffects);
        lastEffects = ids;

        for (final MobEffectInstance instance : mc.player.getActiveEffects()) {
            final String id = instance.getEffect().getRegisteredName();
            final JsonObject json = new JsonObject();
            json.addProperty("id", id);
            json.addProperty("name", instance.getEffect().value().getDisplayName().getString());
            json.addProperty("amplifier", instance.getAmplifier());
            json.addProperty("duration", instance.getDuration());
            json.addProperty("infinite", instance.isInfiniteDuration());
            json.addProperty("ambient", instance.isAmbient());
            json.addProperty("color", instance.getEffect().value().getColor());
            json.addProperty("beneficial", instance.getEffect().value().isBeneficial());
            if (sendIcons) {
                final String icon = icon(id);
                if (icon != null) json.addProperty("icon", icon);
            }
            array.add(json);
        }
        return array;
    }

    private String icon(final String id) {
        if (iconCache.containsKey(id)) return iconCache.get(id);
        final Identifier key = Identifier.parse(id);
        final String data = png(Identifier.fromNamespaceAndPath(key.getNamespace(), "textures/mob_effect/" + key.getPath() + ".png"));
        iconCache.put(id, data);
        return data;
    }

    private static String png(final Identifier path) {
        try {
            final Optional<net.minecraft.server.packs.resources.Resource> resource = mc.getResourceManager().getResource(path);
            if (resource.isEmpty()) return null;
            try (InputStream stream = resource.get().open()) {
                return "data:image/png;base64," + Base64.getEncoder().encodeToString(stream.readAllBytes());
            }
        } catch (final Exception e) {
            return null;
        }
    }

    private Picked pick() {
        if (mc.gui.screen() instanceof ChatScreen) return new Picked(mc.player, true);
        final LivingEntity target = TargetResolver.getCurrentTarget();
        if (target == null || !target.isAlive()) return null;
        if (playersOnly.getValue() && !(target instanceof Player)) return null;
        return new Picked(target, false);
    }

    private record Picked(LivingEntity entity, boolean self) {
    }

    private com.google.gson.JsonElement target() {
        final Picked holder = pick();
        if (holder == null) return JsonNull.INSTANCE;
        final LivingEntity entity = holder.entity();
        final JsonObject json = new JsonObject();
        json.addProperty("name", entity.getName().getString());
        json.addProperty("uuid", entity.getUUID().toString());
        json.addProperty("health", entity.getHealth());
        json.addProperty("maxHealth", entity.getMaxHealth());
        json.addProperty("absorption", entity.getAbsorptionAmount());
        json.addProperty("hurtTime", entity.hurtTime);
        json.addProperty("distance", mc.player.distanceTo(entity));
        json.addProperty("self", holder.self());
        json.addProperty("player", entity instanceof Player);
        json.addProperty("winning", mc.player.getHealth() >= entity.getHealth());

        final JsonArray armor = new JsonArray();
        for (final EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            final ItemStack stack = entity.getItemBySlot(slot);
            armor.add(stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        json.add("equipment", armor);

        if (entity instanceof AbstractClientPlayer player) {
            final ClientAsset.Texture body = player.getSkin().body();
            if (body instanceof ClientAsset.DownloadedTexture downloaded) {
                json.addProperty("skin", downloaded.url());
            } else {
                final String path = body.texturePath().toString();
                json.addProperty("skin", skinCache.computeIfAbsent(path, ignored -> png(body.texturePath())));
            }
        }
        return json;
    }
}
