import com.mojang.blaze3d.platform.NativeImage;
import dev.moonbyte.p2p.Peers;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import wtf.opal.client.feature.extension.Extension;
import wtf.opal.event.impl.game.PreGameTickEvent;
import wtf.opal.event.subscriber.Subscribe;
import wtf.opal.utility.misc.log.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static wtf.opal.client.Constants.mc;

public final class CustomPlayerModelsFix extends Extension {

    private record Skin(int[] pixels, int width, boolean slim) {
    }

    private final Map<UUID, Skin> skins = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerSkin> seen = new HashMap<>();

    private volatile Object loader;
    private Field factory;
    private Function<Object, Object> original;
    private Function<Object, Object> wrapper;
    private Method changed;
    private Method uuid;
    private Method textures;
    private Method load;
    private Field map;
    private Object key;
    private Constructor<?> create;
    private Field future;
    private Field url;
    private Field post;
    private Constructor<?> image;
    private Class<?> profile;
    private Field type;

    public static void init() {
        if (!FabricLoader.getInstance().isModLoaded("cpm")) {
            return;
        }
        final CustomPlayerModelsFix fix = new CustomPlayerModelsFix();
        registerModule(fix);
        fix.setEnabled(true);
    }

    public CustomPlayerModelsFix() {
        super("Custom Player Models Fix", "Makes Customizable Player Models read models from skins set in the friends system", null);
    }

    @Override
    public void onDisable() {
        unhook();
        super.onDisable();
    }

    @Subscribe
    private void onTick(final PreGameTickEvent event) {
        if (loader == null && !hook()) {
            return;
        }
        final Map<UUID, PlayerSkin> next = new HashMap<>();
        if (mc.level != null && mc.getConnection() != null) {
            for (final PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
                final UUID id = info.getProfile().id();
                final PlayerSkin skin = Peers.skin(id);
                if (skin != null) {
                    next.put(id, skin);
                }
            }
        }
        final Set<UUID> all = new HashSet<>(seen.keySet());
        all.addAll(next.keySet());
        for (final UUID id : all) {
            final PlayerSkin skin = next.get(id);
            if (skin == seen.get(id)) {
                continue;
            }
            if (skin == null) {
                skins.remove(id);
                seen.remove(id);
            } else {
                final Skin copy = copy(skin);
                if (copy == null) {
                    continue;
                }
                skins.put(id, copy);
                seen.put(id, skin);
            }
            refresh(id);
        }
    }

    private Skin copy(final PlayerSkin skin) {
        final AbstractTexture texture = mc.getTextureManager().getTexture(skin.body().texturePath());
        if (!(texture instanceof DynamicTexture dynamic) || dynamic.getPixels() == null) {
            return null;
        }
        final NativeImage pixels = dynamic.getPixels();
        return new Skin(pixels.getPixels(), pixels.getWidth(), skin.model() == PlayerModelType.SLIM);
    }

    @SuppressWarnings("unchecked")
    private boolean hook() {
        try {
            final Class<?> access = Class.forName("com.tom.cpm.shared.MinecraftClientAccess");
            final Object client = access.getMethod("get").invoke(null);
            if (client == null) {
                return false;
            }
            final Object definitions = access.getMethod("getDefinitionLoader").invoke(client);
            if (definitions == null) {
                return false;
            }
            final Class<?> loaderType = Class.forName("com.tom.cpm.shared.definition.ModelDefinitionLoader");
            factory = open(loaderType.getDeclaredField("playerFactory"));
            changed = loaderType.getMethod("settingsChanged", UUID.class);
            uuid = loaderType.getMethod("getGP_UUID", Object.class);
            textures = Class.forName("com.tom.cpm.shared.config.Player").getMethod("getTextures");
            final Class<?> texturesType = Class.forName("com.tom.cpm.shared.skin.PlayerTextureLoader");
            map = open(texturesType.getDeclaredField("textures"));
            load = texturesType.getMethod("load");
            final Class<?> textureType = Class.forName("com.tom.cpm.shared.skin.TextureType");
            key = null;
            for (final Object value : textureType.getEnumConstants()) {
                if (((Enum<?>) value).name().equals("SKIN")) {
                    key = value;
                }
            }
            if (key == null) {
                throw new IllegalStateException("no SKIN texture type");
            }
            final Class<?> texture = Class.forName("com.tom.cpm.shared.skin.PlayerTextureLoader$Texture");
            create = texture.getDeclaredConstructor(textureType);
            create.setAccessible(true);
            future = open(texture.getDeclaredField("skinFuture"));
            url = open(texture.getDeclaredField("url"));
            post = open(texture.getDeclaredField("postProcessor"));
            image = Class.forName("com.tom.cpl.util.Image").getConstructor(int[].class, int.class);
            profile = Class.forName("com.tom.cpm.client.PlayerProfile");
            type = open(profile.getDeclaredField("skinType"));

            original = (Function<Object, Object>) factory.get(definitions);
            wrapper = gp -> patch(original.apply(gp), gp);
            factory.set(definitions, wrapper);
            loader = definitions;
            return true;
        } catch (final ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("This version of Customizable Player Models isn't supported: " + e, e);
        }
    }

    private static Field open(final Field field) {
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private Object patch(final Object player, final Object gp) {
        try {
            final Skin skin = player == null ? null : skins.get((UUID) uuid.invoke(loader, gp));
            if (skin == null) {
                return player;
            }
            final Object loaded = textures.invoke(player);
            final Object entry = create.newInstance(key);
            final UnaryOperator<Object> fix = (UnaryOperator<Object>) post.get(entry);
            future.set(entry, CompletableFuture.completedFuture(fix.apply(image.newInstance(skin.pixels.clone(), skin.width))));
            url.set(entry, "moonflower:friend");
            ((Map<Object, Object>) map.get(loaded)).put(key, entry);
            if (profile.isInstance(player)) {
                final String model = skin.slim ? "slim" : null;
                model(player, model);
                ((CompletableFuture<?>) load.invoke(loaded)).thenRun(() -> model(player, model));
            }
        } catch (final ReflectiveOperationException | RuntimeException e) {
            Log.warn("Custom Player Models Fix: couldn't apply a friend skin: " + e);
        }
        return player;
    }

    private void model(final Object player, final String model) {
        try {
            type.set(player, model);
        } catch (final IllegalAccessException ignored) {
        }
    }

    private void refresh(final UUID id) {
        final Object current = loader;
        if (current == null) {
            return;
        }
        try {
            changed.invoke(current, id);
        } catch (final ReflectiveOperationException e) {
            Log.warn("Custom Player Models Fix: couldn't reload " + id + ": " + e);
        }
    }

    private void unhook() {
        final Object current = loader;
        if (current != null) {
            try {
                if (factory.get(current) == wrapper) {
                    factory.set(current, original);
                }
            } catch (final IllegalAccessException ignored) {
            }
            for (final UUID id : Set.copyOf(skins.keySet())) {
                refresh(id);
            }
        }
        loader = null;
        skins.clear();
        seen.clear();
    }
}
