import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.BindSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.subscriber.Subscribe;

import java.util.*;

import static wtf.opal.client.Constants.mc;

public final class RavenCuteVisuals extends Extension {

    final String scriptName = "CuteVisuals";
    final Modules modules = new Modules();
    final Client client = new Client();
    final Render render = new Render();
    final World world = new World();
    final Keybinds keybinds = new Keybinds();
    final Util util = new Util();
    final Inventory inventory = new Inventory();
    final Gl gl = new Gl();

    // === CUTE VISUALS ===
    // Combined bed, heart, and dot visuals for Raven B4 / Minecraft Forge 1.8.9.

    // === CONSTANTS ===
    int MAX_HEARTS = 50;
    int MAX_DOTS = 100;
    int MAX_BED_PARTICLES = 200;
    int MAX_RAINBOWS = 5;

    int TRAIL_HEART_SEGMENTS = 30;
    int BED_HEART_SEGMENTS = 20;
    int DOT_SEGMENTS = 8;
    int DOT_FILL_SEGMENTS = 6;
    int RAINBOW_SEGMENTS = 30;

    double TWO_PI = Math.PI * 2.0;

    double HEART_RADIUS = 1.5;
    double HEART_SIZE = 0.15;
    double HEART_FLOAT_SPEED = 1.0;
    float HEART_LINE_WIDTH = 1.5f;

    double DOT_SIZE = 0.04;
    double DOT_SPREAD = 0.9;
    double DOT_DRIFT_SPEED = 0.3;
    float DOT_LINE_WIDTH = 2.0f;
    int DOT_GLOW_LAYERS = 1;

    double RAINBOW_SIZE = 3.0;
    double RAINBOW_BAND_WIDTH = 0.15;
    boolean RAINBOW_GLOW = true;

    Random random = new Random();

    // === HEART TRAIL STATE ===
    double[] heartX = new double[50];
    double[] heartY = new double[50];
    double[] heartZ = new double[50];
    long[] heartTime = new long[50];
    float[] heartRotY = new float[50];
    float[] heartRotZ = new float[50];
    float[] heartScale = new float[50];
    int[] heartType = new int[50];
    boolean[] heartActive = new boolean[50];
    int activeHeartCount = 0;
    long lastHeartSpawn = 0;

    // === DOT TRAIL STATE ===
    double[] dotX = new double[100];
    double[] dotY = new double[100];
    double[] dotZ = new double[100];
    double[] dotDriftX = new double[100];
    double[] dotDriftY = new double[100];
    double[] dotDriftZ = new double[100];
    long[] dotTime = new long[100];
    float[] dotScale = new float[100];
    int[] dotType = new int[100];
    boolean[] dotActive = new boolean[100];
    int activeDotCount = 0;
    long lastDotSpawn = 0;
    double lastDotPosX = 0;
    double lastDotPosY = 0;
    double lastDotPosZ = 0;
    boolean hasLastDotPos = false;

    // === BED BURST STATE ===
    double[] bedParticleX = new double[200];
    double[] bedParticleY = new double[200];
    double[] bedParticleZ = new double[200];
    double[] bedParticleVX = new double[200];
    double[] bedParticleVY = new double[200];
    double[] bedParticleVZ = new double[200];
    float[] bedParticleScale = new float[200];
    int[] bedParticleType = new int[200];
    long[] bedParticleTime = new long[200];
    boolean[] bedParticleActive = new boolean[200];
    int activeBedParticleCount = 0;

    // === RAINBOW STATE ===
    double[] rainbowX = new double[5];
    double[] rainbowY = new double[5];
    double[] rainbowZ = new double[5];
    float[] rainbowYaw = new float[5];
    long[] rainbowTime = new long[5];
    boolean[] rainbowActive = new boolean[5];
    int activeRainbowCount = 0;

    // === BED BREAK DETECTION ===
    boolean diggingBed = false;
    double bedX = 0;
    double bedY = 0;
    double bedZ = 0;

    // === PRECOMPUTED GEOMETRY ===
    double[] trailHeartShapeX = new double[31];
    double[] trailHeartShapeY = new double[31];
    double[] bedHeartShapeX = new double[21];
    double[] bedHeartShapeY = new double[21];
    double[] dotCircleX = new double[9];
    double[] dotCircleY = new double[9];
    double[] dotFillX = new double[7];
    double[] dotFillY = new double[7];
    double[] starShapeX = new double[9];
    double[] starShapeY = new double[9];
    double[] rainbowArcCos = new double[31];
    double[] rainbowArcSin = new double[31];

    double[] rainbowRed =   {0.85, 0.60, 0.50, 0.50, 1.00, 1.00, 1.00};
    double[] rainbowGreen = {0.50, 0.50, 0.75, 1.00, 0.90, 0.60, 0.40};
    double[] rainbowBlue =  {1.00, 1.00, 1.00, 0.65, 0.50, 0.40, 0.50};

    double[] bedParticleRed =   {1.00, 1.00, 1.00, 0.50, 0.50, 0.60, 0.85};
    double[] bedParticleGreen = {0.40, 0.60, 0.90, 1.00, 0.75, 0.50, 0.50};
    double[] bedParticleBlue =  {0.50, 0.40, 0.50, 0.65, 1.00, 1.00, 1.00};

    void raven_onLoad() {
        modules.registerDescription("dev. frail & chef");
    
        modules.registerButton("Bed Sound", true);
    
        modules.registerDescription("Bed break");
        modules.registerButton("Bed Burst", true);
        modules.registerSlider("Bed Burst Count", "", 20, 5, 40, 1);
        modules.registerSlider("Bed Burst Size", "", 0.20, 0.05, 0.6, 0.01);
        modules.registerSlider("Bed Burst Speed", "", 2.5, 0.5, 7.0, 0.1);
        modules.registerSlider("Bed Burst Lifetime", "ms", 1500, 500, 3000, 100);
        modules.registerButton("Rainbow", true);
        modules.registerSlider("Rainbow Line Width", "", 5.0, 1.0, 12.0, 0.5);
        modules.registerSlider("Rainbow Duration", "ms", 3000, 1000, 6000, 200);

        modules.registerDescription("Hit");
        modules.registerButton("Hit Burst", true);
        modules.registerSlider("Hit Burst Count", "", 8, 1, 30, 1);
        modules.registerButton("Hit Hearts", true);
        modules.registerSlider("Hit Hearts Count", "", 3, 1, 10, 1);

        modules.registerDescription("Trail");
        modules.registerButton("Only While Moving", true);
        modules.registerSlider("Opacity", "%", 85, 20, 100, 5);
        modules.registerButton("Hearts", true);
        modules.registerSlider("Hearts Spawn Rate", "ms", 200, 50, 500, 10);
        modules.registerSlider("Hearts Lifetime", "ms", 1500, 500, 4000, 100);
        modules.registerButton("Dots", true);
        modules.registerSlider("Dots Spawn Rate", "ms", 100, 20, 200, 10);
        modules.registerSlider("Dots Lifetime", "ms", 1500, 500, 5000, 100);
        modules.registerButton("Pulse", false);

        initializeGeometry();
    }

    void initializeGeometry() {
        for (int i = 0; i <= TRAIL_HEART_SEGMENTS; i++) {
            double t = (double) i / TRAIL_HEART_SEGMENTS * TWO_PI;
            double sinT = Math.sin(t);
            trailHeartShapeX[i] = 16.0 * sinT * sinT * sinT;
            trailHeartShapeY[i] = 13.0 * Math.cos(t)
                - 5.0 * Math.cos(2.0 * t)
                - 2.0 * Math.cos(3.0 * t)
                - Math.cos(4.0 * t);
        }

        for (int i = 0; i <= BED_HEART_SEGMENTS; i++) {
            double t = (double) i / BED_HEART_SEGMENTS * TWO_PI;
            double sinT = Math.sin(t);
            bedHeartShapeX[i] = 16.0 * sinT * sinT * sinT;
            bedHeartShapeY[i] = 13.0 * Math.cos(t)
                - 5.0 * Math.cos(2.0 * t)
                - 2.0 * Math.cos(3.0 * t)
                - Math.cos(4.0 * t);
        }

        for (int i = 0; i <= DOT_SEGMENTS; i++) {
            double angle = (double) i / DOT_SEGMENTS * TWO_PI;
            dotCircleX[i] = Math.cos(angle);
            dotCircleY[i] = Math.sin(angle);
        }

        for (int i = 0; i <= DOT_FILL_SEGMENTS; i++) {
            double angle = (double) i / DOT_FILL_SEGMENTS * TWO_PI;
            dotFillX[i] = Math.cos(angle);
            dotFillY[i] = Math.sin(angle);
        }

        for (int i = 0; i <= 8; i++) {
            double angle = i * Math.PI / 4.0 - Math.PI / 2.0;
            double radius = (i % 2 == 0) ? 12.0 : 5.0;
            starShapeX[i] = Math.cos(angle) * radius;
            starShapeY[i] = Math.sin(angle) * radius;
        }
    }

    void raven_onEnable() {
        clearHearts();
        clearDots();
        clearBedParticles();
        clearRainbows();

        lastHeartSpawn = 0;
        lastDotSpawn = 0;
        hasLastDotPos = false;
        diggingBed = false;
    }

    void clearHearts() {
        for (int i = 0; i < MAX_HEARTS; i++) heartActive[i] = false;
        activeHeartCount = 0;
    }

    void clearDots() {
        for (int i = 0; i < MAX_DOTS; i++) dotActive[i] = false;
        activeDotCount = 0;
    }

    void clearBedParticles() {
        for (int i = 0; i < MAX_BED_PARTICLES; i++) bedParticleActive[i] = false;
        activeBedParticleCount = 0;
    }

    void clearRainbows() {
        for (int i = 0; i < MAX_RAINBOWS; i++) rainbowActive[i] = false;
        activeRainbowCount = 0;
    }

    // === SLOT MANAGEMENT ===
    int findFreeHeartSlot() {
        for (int i = 0; i < MAX_HEARTS; i++) {
            if (!heartActive[i]) return i;
        }

        long oldest = Long.MAX_VALUE;
        int oldestIndex = 0;
        for (int i = 0; i < MAX_HEARTS; i++) {
            if (heartTime[i] < oldest) {
                oldest = heartTime[i];
                oldestIndex = i;
            }
        }
        return oldestIndex;
    }

    int findFreeDotSlot() {
        for (int i = 0; i < MAX_DOTS; i++) {
            if (!dotActive[i]) return i;
        }

        long oldest = Long.MAX_VALUE;
        int oldestIndex = 0;
        for (int i = 0; i < MAX_DOTS; i++) {
            if (dotTime[i] < oldest) {
                oldest = dotTime[i];
                oldestIndex = i;
            }
        }
        return oldestIndex;
    }

    int findFreeBedParticleSlot() {
        for (int i = 0; i < MAX_BED_PARTICLES; i++) {
            if (!bedParticleActive[i]) return i;
        }

        long oldest = Long.MAX_VALUE;
        int oldestIndex = 0;
        for (int i = 0; i < MAX_BED_PARTICLES; i++) {
            if (bedParticleTime[i] < oldest) {
                oldest = bedParticleTime[i];
                oldestIndex = i;
            }
        }
        return oldestIndex;
    }

    int findFreeRainbowSlot() {
        for (int i = 0; i < MAX_RAINBOWS; i++) {
            if (!rainbowActive[i]) return i;
        }

        long oldest = Long.MAX_VALUE;
        int oldestIndex = 0;
        for (int i = 0; i < MAX_RAINBOWS; i++) {
            if (rainbowTime[i] < oldest) {
                oldest = rainbowTime[i];
                oldestIndex = i;
            }
        }
        return oldestIndex;
    }

    // === TRAIL UPDATES ===
    void raven_onPreUpdate() {
        Entity player = client.getPlayer();
        if (player == null) return;

        Vec3 position = player.getPosition();
        if (position == null) return;

        boolean heartsEnabled = modules.getButton(scriptName, "Hearts");
        boolean dotsEnabled = modules.getButton(scriptName, "Dots");

        if (!heartsEnabled && activeHeartCount > 0) clearHearts();
        if (!dotsEnabled && activeDotCount > 0) clearDots();

        boolean canSpawnDots = hasLastDotPos;
        if (!hasLastDotPos) {
            lastDotPosX = position.x;
            lastDotPosY = position.y;
            lastDotPosZ = position.z;
            hasLastDotPos = true;
        }

        if (!heartsEnabled && !dotsEnabled) {
            lastDotPosX = position.x;
            lastDotPosY = position.y;
            lastDotPosZ = position.z;
            return;
        }

        if (modules.getButton(scriptName, "Only While Moving") && !client.isMoving()) return;

        long now = client.time();

        if (heartsEnabled) {
            long heartRate = (long) modules.getSlider(scriptName, "Hearts Spawn Rate");
            if (now - lastHeartSpawn >= heartRate) {
                lastHeartSpawn = now;
                spawnHeart(position.x, position.y + 0.5, position.z, now);
            }
        }

        if (dotsEnabled && canSpawnDots) {
            long dotRate = (long) modules.getSlider(scriptName, "Dots Spawn Rate");
            if (now - lastDotSpawn >= dotRate) {
                lastDotSpawn = now;
                spawnDot(position, now);
            }
        }

        lastDotPosX = position.x;
        lastDotPosY = position.y;
        lastDotPosZ = position.z;
    }

    void spawnHeart(double x, double y, double z, long now) {
        int slot = findFreeHeartSlot();
        boolean wasActive = heartActive[slot];

        double angle = random.nextDouble() * TWO_PI;
        double distance = random.nextDouble() * HEART_RADIUS;

        heartX[slot] = x + Math.cos(angle) * distance;
        heartZ[slot] = z + Math.sin(angle) * distance;
        heartY[slot] = y + random.nextDouble() * 0.5;
        heartTime[slot] = now;
        heartRotY[slot] = (float) (random.nextDouble() * 360.0);
        heartRotZ[slot] = (float) (random.nextDouble() * 30.0 - 15.0);
        heartScale[slot] = (float) (HEART_SIZE * (0.6 + random.nextDouble() * 0.8));
        heartType[slot] = random.nextInt(3);
        heartActive[slot] = true;

        if (!wasActive) activeHeartCount++;
    }

    void spawnDot(Vec3 position, long now) {
        int slot = findFreeDotSlot();
        boolean wasActive = dotActive[slot];

        dotX[slot] = lastDotPosX + (random.nextDouble() - 0.5) * DOT_SPREAD;
        dotY[slot] = position.y + 0.3 + random.nextDouble() * 1.2;
        dotZ[slot] = lastDotPosZ + (random.nextDouble() - 0.5) * DOT_SPREAD;

        dotDriftX[slot] = (random.nextDouble() - 0.5) * DOT_DRIFT_SPEED;
        dotDriftY[slot] = (0.3 + random.nextDouble() * 0.7) * DOT_DRIFT_SPEED;
        dotDriftZ[slot] = (random.nextDouble() - 0.5) * DOT_DRIFT_SPEED;

        dotTime[slot] = now;
        dotScale[slot] = (float) (DOT_SIZE * (0.5 + random.nextDouble()));
        dotType[slot] = random.nextInt(4);
        dotActive[slot] = true;

        if (!wasActive) activeDotCount++;
    }

    // === BED BREAK DETECTION ===
    boolean raven_onPacketSent(CPacket packet) {
        if (packet instanceof C02 attackPacket) {
            if (attackPacket.entity != null && "ATTACK".equals(attackPacket.action)) spawnHit(attackPacket.entity);
            return true;
        }

        if (!(packet instanceof C07)) return true;

        C07 diggingPacket = (C07) packet;
        if (diggingPacket.status == null || diggingPacket.position == null) return true;

        String status = diggingPacket.status;

        if (status.equals("START_DESTROY_BLOCK")) {
            Block block = world.getBlockAt(diggingPacket.position);
            boolean isBed = block != null
                && block.name != null
                && block.name.toLowerCase().contains("bed");

            if (!isBed) {
                diggingBed = false;
                return true;
            }

            double x = diggingPacket.position.x + 0.5;
            double y = diggingPacket.position.y + 0.5;
            double z = diggingPacket.position.z + 0.5;

            if (client.isCreative()) {
                // Creative mode only sends START_DESTROY_BLOCK for instant breaks.
                diggingBed = false;
                spawnBedBreak(x, y, z);
            } else {
                diggingBed = true;
                bedX = x;
                bedY = y;
                bedZ = z;
            }
        } else if (status.equals("STOP_DESTROY_BLOCK")) {
            if (diggingBed) {
                spawnBedBreak(bedX, bedY, bedZ);
                diggingBed = false;
            }
        } else if (status.equals("ABORT_DESTROY_BLOCK")) {
            diggingBed = false;
        }

        return true;
    }

    void spawnBedBreak(double x, double y, double z) {
        long now = client.time();

        if (modules.getButton(scriptName, "Rainbow")) {
            int slot = findFreeRainbowSlot();
            boolean wasActive = rainbowActive[slot];

            rainbowX[slot] = x;
            rainbowY[slot] = y;
            rainbowZ[slot] = z;
            rainbowTime[slot] = now;
            rainbowActive[slot] = true;

            Entity player = client.getPlayer();
            if (player != null) {
                Vec3 playerPosition = player.getPosition();
                if (playerPosition != null) {
                    rainbowYaw[slot] = (float) Math.toDegrees(
                        Math.atan2(playerPosition.x - x, playerPosition.z - z)
                    );
                } else {
                    rainbowYaw[slot] = 0;
                }
            } else {
                rainbowYaw[slot] = 0;
            }

            if (!wasActive) activeRainbowCount++;
        }

        if (modules.getButton(scriptName, "Bed Burst")) {
            spawnBurst(x, y, z, now, (int) modules.getSlider(scriptName, "Bed Burst Count"));
        }

        if (modules.getButton(scriptName, "Bed Sound")) {
            client.playSound("entity.experience_orb.pickup", 1.0f, 1.5f);
            client.playSound("entity.player.levelup", 0.5f, 2.0f);
        }
    }

    void spawnBurst(double x, double y, double z, long now, int count) {
        double speed = modules.getSlider(scriptName, "Bed Burst Speed");
        double baseSize = modules.getSlider(scriptName, "Bed Burst Size");

        for (int i = 0; i < count; i++) {
            int slot = findFreeBedParticleSlot();
            boolean wasActive = bedParticleActive[slot];

            bedParticleX[slot] = x;
            bedParticleY[slot] = y;
            bedParticleZ[slot] = z;

            double theta = random.nextDouble() * TWO_PI;
            double phi = random.nextDouble() * Math.PI * 0.67 - Math.PI / 6.0;
            double particleSpeed = (0.8 + random.nextDouble() * 1.2) * speed;
            double cosPhi = Math.cos(phi);

            bedParticleVX[slot] = cosPhi * Math.cos(theta) * particleSpeed;
            bedParticleVY[slot] = Math.sin(phi) * particleSpeed + 1.0;
            bedParticleVZ[slot] = cosPhi * Math.sin(theta) * particleSpeed;

            int typeRoll = random.nextInt(5);
            bedParticleType[slot] = typeRoll < 2 ? 0 : typeRoll - 1;
            bedParticleScale[slot] = (float) (baseSize * (0.6 + random.nextDouble() * 0.8));
            bedParticleTime[slot] = now;
            bedParticleActive[slot] = true;

            if (!wasActive) activeBedParticleCount++;
        }
    }

    void spawnHit(Entity target) {
        Vec3 position = target.getPosition();
        if (position == null) return;

        long now = client.time();
        double y = position.y + target.getHeight() * 0.6;

        if (modules.getButton(scriptName, "Hit Burst")) {
            spawnBurst(position.x, y, position.z, now, (int) modules.getSlider(scriptName, "Hit Burst Count"));
        }

        if (modules.getButton(scriptName, "Hit Hearts")) {
            int count = (int) modules.getSlider(scriptName, "Hit Hearts Count");
            for (int i = 0; i < count; i++) {
                spawnHeart(position.x, y - 0.5, position.z, now);
            }
        }
    }

    // === WORLD RENDERING ===
    void raven_onRenderWorld(float partialTicks) {
        if (activeHeartCount <= 0
            && activeDotCount <= 0
            && activeBedParticleCount <= 0
            && activeRainbowCount <= 0) return;

        Entity player = client.getPlayer();
        if (player == null) return;

        Vec3 camera = render.getPosition();
        if (camera == null) return;

        long now = client.time();

        renderTrail(camera, now);
        renderBedVisuals(camera, now);
    }

    void renderTrail(Vec3 camera, long now) {
        boolean renderHearts = activeHeartCount > 0 && modules.getButton(scriptName, "Hearts");
        boolean renderDots = activeDotCount > 0 && modules.getButton(scriptName, "Dots");
        if (!renderHearts && !renderDots) return;

        double opacity = modules.getSlider(scriptName, "Opacity") / 100.0;

        gl.push();
        gl.texture2d(false);
        gl.depthMask(false);
        gl.blend(true);
        gl.cull(false);

        if (renderHearts) renderHearts(camera, now, opacity);
        if (renderDots) renderDots(camera, now, opacity);

        gl.cull(true);
        gl.depthMask(true);
        gl.texture2d(true);
        gl.blend(false);
        gl.color(1, 1, 1, 1);
        gl.pop();
    }

    void renderHearts(Vec3 camera, long now, double opacity) {
        long lifetime = (long) modules.getSlider(scriptName, "Hearts Lifetime");
        float effectiveLineWidth = Math.max(HEART_LINE_WIDTH * 0.6f, 1.0f);
        gl.lineWidth(effectiveLineWidth);

        for (int i = 0; i < MAX_HEARTS; i++) {
            if (!heartActive[i]) continue;

            long age = now - heartTime[i];
            if (age > lifetime) {
                heartActive[i] = false;
                activeHeartCount--;
                continue;
            }

            double progress = (double) age / (double) lifetime;
            double floatY = HEART_FLOAT_SPEED * progress * 1.5;

            double alpha;
            if (progress < 0.1) alpha = progress / 0.1;
            else if (progress > 0.6) alpha = (1.0 - progress) / 0.4;
            else alpha = 1.0;
            alpha *= opacity;

            double scaleAnimation;
            if (progress < 0.1) scaleAnimation = progress / 0.1;
            else if (progress > 0.8) scaleAnimation = (1.0 - progress) / 0.2;
            else scaleAnimation = 1.0;

            double drawX = heartX[i] + Math.sin(age * 0.002 + i * 1.7) * 0.1 - camera.x;
            double drawY = heartY[i] + floatY - camera.y;
            double drawZ = heartZ[i] + Math.cos(age * 0.0015 + i * 2.3) * 0.1 - camera.z;

            double red;
            double green;
            double blue;
            int type = heartType[i];
            if (type == 0) {
                red = 1.0; green = 0.5; blue = 0.8;
            } else if (type == 1) {
                red = 1.0; green = 0.3; blue = 0.6;
            } else {
                red = 0.9; green = 0.4; blue = 0.9;
            }

            double size = heartScale[i] * scaleAnimation;
            double billboardYaw = Math.toDegrees(Math.atan2(-drawX, -drawZ));
            double spinAngle = (age * 0.1 + heartRotY[i]) % 360.0;

            gl.push();
            gl.translate(drawX, drawY, drawZ);
            gl.rotate(billboardYaw, 0, 1, 0);
            gl.rotate(spinAngle, 0, 1, 0);
            gl.rotate(heartRotZ[i], 0, 0, 1);
            gl.lineWidth(effectiveLineWidth + 3.0f);
            drawTrailHeart(size, alpha, red, green, blue);
            gl.lineWidth(effectiveLineWidth);
            gl.pop();
        }
    }

    void drawTrailHeart(double size, double baseAlpha, double red, double green, double blue) {
        double scale = size / 16.0;

        for (int layer = 3; layer >= 0; layer--) {
            double glowScale = scale * (1.0 + layer * 0.08);
            double layerAlpha = layer == 0
                ? baseAlpha * 0.9
                : baseAlpha * (0.3 / layer);

            gl.color(red, green, blue, layerAlpha);
            gl.begin(3);
            for (int i = 0; i <= TRAIL_HEART_SEGMENTS; i++) {
                gl.vertex3(
                    trailHeartShapeX[i] * glowScale,
                    trailHeartShapeY[i] * glowScale,
                    0
                );
            }
            gl.end();
        }
    }

    void renderDots(Vec3 camera, long now, double opacity) {
        long lifetime = (long) modules.getSlider(scriptName, "Dots Lifetime");
        boolean pulse = modules.getButton(scriptName, "Pulse");
        gl.lineWidth(DOT_LINE_WIDTH);

        for (int i = 0; i < MAX_DOTS; i++) {
            if (!dotActive[i]) continue;

            long age = now - dotTime[i];
            if (age > lifetime) {
                dotActive[i] = false;
                activeDotCount--;
                continue;
            }

            double progress = (double) age / (double) lifetime;

            double fade;
            if (progress < 0.1) fade = progress / 0.1;
            else if (progress > 0.5) fade = (1.0 - progress) / 0.5;
            else fade = 1.0;

            double pulseFactor = 1.0;
            if (pulse) {
                double flickerSpeed = 3.0 + dotType[i] * 1.5;
                pulseFactor = 0.5 + 0.5 * Math.sin(age * 0.01 * flickerSpeed + i * 2.7);
            }

            double ageSeconds = age / 1000.0;
            double drawX = dotX[i]
                + dotDriftX[i] * ageSeconds
                + Math.sin(ageSeconds * 1.5 + i * 1.3) * 0.15
                - camera.x;
            double drawY = dotY[i] + dotDriftY[i] * ageSeconds - camera.y;
            double drawZ = dotZ[i]
                + dotDriftZ[i] * ageSeconds
                + Math.cos(ageSeconds * 1.2 + i * 2.1) * 0.15
                - camera.z;

            double red;
            double green;
            double blue;
            int type = dotType[i];
            if (type == 0) {
                red = 1.0; green = 0.45; blue = 0.7;
            } else if (type == 1) {
                red = 1.0; green = 0.6; blue = 0.85;
            } else if (type == 2) {
                red = 1.0; green = 0.3; blue = 0.55;
            } else {
                red = 1.0; green = 0.75; blue = 0.95;
            }

            double alpha = fade * pulseFactor * opacity;
            if (alpha < 0.02) continue;

            double size = dotScale[i];
            double billboardYaw = Math.toDegrees(Math.atan2(-drawX, -drawZ));

            gl.push();
            gl.translate(drawX, drawY, drawZ);
            gl.rotate(billboardYaw, 0, 1, 0);
            gl.color(red, green, blue, alpha);

            // DOT_GLOW_LAYERS is intentionally hardcoded to one: a filled core plus outline.
            if (DOT_GLOW_LAYERS == 1) {
                gl.begin(6);
                gl.vertex3(0, 0, 0);
                for (int j = 0; j <= DOT_FILL_SEGMENTS; j++) {
                    gl.vertex3(dotFillX[j] * size, dotFillY[j] * size, 0);
                }
                gl.end();

                gl.begin(3);
                for (int j = 0; j <= DOT_SEGMENTS; j++) {
                    gl.vertex3(dotCircleX[j] * size, dotCircleY[j] * size, 0);
                }
                gl.end();
            }

            gl.pop();
        }
    }

    // === BED RENDERING ===
    void renderBedVisuals(Vec3 camera, long now) {
        if (activeBedParticleCount <= 0 && activeRainbowCount <= 0) return;

        long bedLifetime = activeBedParticleCount > 0
            ? (long) modules.getSlider(scriptName, "Bed Burst Lifetime")
            : 0;
        long rainbowDuration = activeRainbowCount > 0
            ? (long) modules.getSlider(scriptName, "Rainbow Duration")
            : 0;
        float rainbowLineWidth = (float) modules.getSlider(scriptName, "Rainbow Line Width");

        gl.push();
        gl.texture2d(false);
        gl.depth(false);
        gl.depthMask(false);
        gl.blend(true);
        gl.lineSmooth(true);
        gl.cull(false);

        if (activeRainbowCount > 0) {
            renderRainbows(camera, now, rainbowDuration, rainbowLineWidth);
        }

        if (activeBedParticleCount > 0) {
            renderBedParticles(camera, now, bedLifetime, rainbowLineWidth);
        }

        gl.lineSmooth(false);
        gl.cull(true);
        gl.depth(true);
        gl.depthMask(true);
        gl.texture2d(true);
        gl.blend(false);
        gl.color(1, 1, 1, 1);
        gl.pop();
    }

    void renderRainbows(Vec3 camera, long now, long duration, float lineWidth) {
        for (int rainbow = 0; rainbow < MAX_RAINBOWS; rainbow++) {
            if (!rainbowActive[rainbow]) continue;

            long age = now - rainbowTime[rainbow];
            if (age > duration) {
                rainbowActive[rainbow] = false;
                activeRainbowCount--;
                continue;
            }

            double progress = (double) age / (double) duration;

            double alpha;
            if (progress < 0.15) alpha = progress / 0.15;
            else if (progress > 0.6) alpha = (1.0 - progress) / 0.4;
            else alpha = 1.0;

            double arcProgress = progress < 0.2
                ? Math.pow(progress / 0.2, 2.0)
                : 1.0;

            for (int segment = 0; segment <= RAINBOW_SEGMENTS; segment++) {
                double angle = (double) segment / RAINBOW_SEGMENTS * Math.PI * arcProgress;
                rainbowArcCos[segment] = Math.cos(angle);
                rainbowArcSin[segment] = Math.sin(angle);
            }

            double drawX = rainbowX[rainbow] - camera.x;
            double drawY = rainbowY[rainbow] - camera.y;
            double drawZ = rainbowZ[rainbow] - camera.z;

            gl.push();
            gl.translate(drawX, drawY, drawZ);
            gl.rotate(rainbowYaw[rainbow], 0, 1, 0);

            for (int band = 0; band < 7; band++) {
                double radius = RAINBOW_SIZE + (band - 3) * RAINBOW_BAND_WIDTH;
                if (radius < 0.1) continue;

                double red = rainbowRed[band];
                double green = rainbowGreen[band];
                double blue = rainbowBlue[band];

                if (RAINBOW_GLOW) {
                    drawRainbowArc(radius, red, green, blue, alpha * 0.15, lineWidth + 3.0f);
                    drawRainbowArc(radius, red, green, blue, alpha * 0.30, lineWidth + 1.5f);
                }
                drawRainbowArc(radius, red, green, blue, alpha * 0.85, lineWidth);
            }

            if (arcProgress > 0.5) {
                drawRainbowSparkles(now, arcProgress, alpha);
            }

            gl.pop();
        }
    }

    void drawRainbowArc(
        double radius,
        double red,
        double green,
        double blue,
        double alpha,
        float lineWidth
    ) {
        gl.lineWidth(lineWidth);
        gl.color(red, green, blue, alpha);
        gl.begin(3);
        for (int segment = 0; segment <= RAINBOW_SEGMENTS; segment++) {
            gl.vertex3(
                rainbowArcCos[segment] * radius,
                rainbowArcSin[segment] * radius,
                0
            );
        }
        gl.end();
    }

    void drawRainbowSparkles(long now, double arcProgress, double alpha) {
        double sparkleAlpha = alpha * 0.7;
        double sparkleSize = 0.15;
        double rotation = now * 0.003;
        double cosRotation = Math.cos(rotation);
        double sinRotation = Math.sin(rotation);

        gl.color(1.0, 1.0, 0.8, sparkleAlpha);

        for (int end = 0; end < 2; end++) {
            double endAngle = end == 0 ? 0.0 : Math.PI * arcProgress;
            double endX = Math.cos(endAngle) * RAINBOW_SIZE;
            double endY = Math.sin(endAngle) * RAINBOW_SIZE;

            drawSparkleRay(endX, endY, cosRotation, sinRotation, sparkleSize);
            drawSparkleRay(endX, endY, -sinRotation, cosRotation, sparkleSize);
            drawSparkleRay(endX, endY, -cosRotation, -sinRotation, sparkleSize);
            drawSparkleRay(endX, endY, sinRotation, -cosRotation, sparkleSize);
        }
    }

    void drawSparkleRay(double x, double y, double directionX, double directionY, double size) {
        gl.begin(3);
        gl.vertex3(x, y, 0);
        gl.vertex3(x + directionX * size, y + directionY * size, 0);
        gl.end();
    }

    void renderBedParticles(Vec3 camera, long now, long lifetime, float lineWidth) {
        gl.lineWidth(lineWidth);

        for (int i = 0; i < MAX_BED_PARTICLES; i++) {
            if (!bedParticleActive[i]) continue;

            long age = now - bedParticleTime[i];
            if (age > lifetime) {
                bedParticleActive[i] = false;
                activeBedParticleCount--;
                continue;
            }

            double progress = (double) age / (double) lifetime;
            double ageSeconds = age / 1000.0;

            double particleX = bedParticleX[i] + bedParticleVX[i] * ageSeconds;
            double particleY = bedParticleY[i] + bedParticleVY[i] * ageSeconds
                - 1.5 * ageSeconds * ageSeconds;
            double particleZ = bedParticleZ[i] + bedParticleVZ[i] * ageSeconds;

            particleX += Math.sin(age * 0.002 + i * 1.7) * 0.05;
            particleZ += Math.cos(age * 0.0015 + i * 2.3) * 0.05;

            double alpha;
            if (progress < 0.1) alpha = progress / 0.1;
            else if (progress > 0.7) alpha = (1.0 - progress) / 0.3;
            else alpha = 1.0;

            double scaleAnimation;
            if (progress < 0.1) scaleAnimation = progress / 0.1;
            else if (progress > 0.7) scaleAnimation = (1.0 - progress) / 0.3;
            else scaleAnimation = 1.0;

            double drawX = particleX - camera.x;
            double drawY = particleY - camera.y;
            double drawZ = particleZ - camera.z;

            int colorIndex = i % 7;
            double red = bedParticleRed[colorIndex];
            double green = bedParticleGreen[colorIndex];
            double blue = bedParticleBlue[colorIndex];

            double size = bedParticleScale[i] * scaleAnimation;
            double billboardYaw = Math.toDegrees(Math.atan2(drawX, drawZ));

            gl.push();
            gl.translate(drawX, drawY, drawZ);
            gl.rotate(billboardYaw, 0, 1, 0);
            gl.rotate(ageSeconds * 40.0 + i * 60.0, 0, 0, 1);

            int type = bedParticleType[i];
            if (type == 0) {
                drawBedHeart(size, alpha, red, green, blue);
            } else if (type == 1) {
                drawBedStar(size, alpha, red, green, blue);
            } else if (type == 2) {
                drawBedDot(size, alpha, red, green, blue);
            } else {
                drawBedDiamond(size, alpha, red, green, blue);
            }

            gl.pop();
        }
    }

    void drawBedHeart(double size, double baseAlpha, double red, double green, double blue) {
        double scale = size / 16.0;
        for (int layer = 2; layer >= 0; layer--) {
            double glowScale = scale * (1.0 + layer * 0.1);
            double layerAlpha = layer == 0
                ? baseAlpha * 0.9
                : baseAlpha * (0.25 / layer);

            gl.color(red, green, blue, layerAlpha);
            gl.begin(3);
            for (int i = 0; i <= BED_HEART_SEGMENTS; i++) {
                gl.vertex3(
                    bedHeartShapeX[i] * glowScale,
                    bedHeartShapeY[i] * glowScale,
                    0
                );
            }
            gl.end();
        }
    }

    void drawBedStar(double size, double baseAlpha, double red, double green, double blue) {
        double scale = size / 16.0;
        for (int layer = 2; layer >= 0; layer--) {
            double glowScale = scale * (1.0 + layer * 0.1);
            double layerAlpha = layer == 0
                ? baseAlpha * 0.9
                : baseAlpha * (0.25 / layer);

            gl.color(red, green, blue, layerAlpha);
            gl.begin(3);
            for (int i = 0; i <= 8; i++) {
                gl.vertex3(starShapeX[i] * glowScale, starShapeY[i] * glowScale, 0);
            }
            gl.end();
        }
    }

    void drawBedDot(double size, double baseAlpha, double red, double green, double blue) {
        double scale = size / 2.0;
        for (int layer = 2; layer >= 0; layer--) {
            double glowScale = scale * (1.0 + layer * 0.15);
            double layerAlpha = layer == 0
                ? baseAlpha * 0.9
                : baseAlpha * (0.25 / layer);

            gl.color(red, green, blue, layerAlpha);
            gl.begin(6);
            gl.vertex3(0, 0, 0);
            for (int i = 0; i <= DOT_SEGMENTS; i++) {
                gl.vertex3(dotCircleX[i] * glowScale, dotCircleY[i] * glowScale, 0);
            }
            gl.end();
        }
    }

    void drawBedDiamond(double size, double baseAlpha, double red, double green, double blue) {
        double scale = size / 16.0;
        for (int layer = 2; layer >= 0; layer--) {
            double glowScale = scale * (1.0 + layer * 0.1);
            double layerAlpha = layer == 0
                ? baseAlpha * 0.9
                : baseAlpha * (0.25 / layer);

            gl.color(red, green, blue, layerAlpha);
            gl.begin(3);
            gl.vertex3(0, 14.0 * glowScale, 0);
            gl.vertex3(8.0 * glowScale, 0, 0);
            gl.vertex3(0, -14.0 * glowScale, 0);
            gl.vertex3(-8.0 * glowScale, 0, 0);
            gl.vertex3(0, 14.0 * glowScale, 0);
            gl.end();
        }
    }

    public RavenCuteVisuals() {
        super("CuteVisuals", "dev. frail & chef", null);
        raven_onLoad();
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        if (mc.player == null) return;
        raven_onEnable();
    }

    @Subscribe
    private void ev_onPreUpdate(final wtf.opal.event.impl.game.PreGameTickEvent event) {
        if (mc.player == null) return;
        raven_onPreUpdate();
    }

    @Subscribe
    private void ev_onPacketSent(final wtf.opal.event.impl.game.packet.SendPacketEvent event) {
        if (mc.player == null) return;
        if (!raven_onPacketSent(CPacket.wrap(event.getPacket()))) event.setCancelled();
    }

    @Subscribe
    private void ev_onRenderWorld(final wtf.opal.event.impl.render.Render3DEvent event) {
        if (mc.player == null) return;
        render.event3D = event;
        try {
            raven_onRenderWorld(event.tickDelta());
        } finally {
            render.event3D = null;
        }
    }

    static final int[] KEYS = {
        1, 256, 2, 49, 3, 50, 4, 51, 5, 52, 6, 53, 7, 54, 8, 55, 9, 56, 10, 57, 11, 48, 12, 45, 13, 61, 14, 259, 15, 258,
        16, 81, 17, 87, 18, 69, 19, 82, 20, 84, 21, 89, 22, 85, 23, 73, 24, 79, 25, 80, 26, 91, 27, 93, 28, 257, 29, 341,
        30, 65, 31, 83, 32, 68, 33, 70, 34, 71, 35, 72, 36, 74, 37, 75, 38, 76, 39, 59, 40, 39, 41, 96, 42, 340, 43, 92,
        44, 90, 45, 88, 46, 67, 47, 86, 48, 66, 49, 78, 50, 77, 51, 44, 52, 46, 53, 47, 54, 344, 56, 342, 57, 32, 58, 280,
        59, 290, 60, 291, 61, 292, 62, 293, 63, 294, 64, 295, 65, 296, 66, 297, 67, 298, 68, 299, 87, 300, 88, 301,
        157, 345, 184, 346, 199, 268, 200, 265, 201, 266, 203, 263, 205, 262, 207, 269, 208, 264, 209, 267, 210, 260, 211, 261
    };

    static int glfw(final int key) {
        for (int i = 0; i < KEYS.length; i += 2) if (KEYS[i] == key) return KEYS[i + 1];
        return -1;
    }

    static int lwjgl(final int key) {
        for (int i = 0; i < KEYS.length; i += 2) if (KEYS[i + 1] == key) return KEYS[i];
        return 0;
    }

    static final String[] SOUNDS = {
        "random.orb", "entity.experience_orb.pickup",
        "random.levelup", "entity.player.levelup",
        "random.click", "ui.button.click",
        "random.pop", "entity.item.pickup",
        "random.successful_hit", "entity.arrow.hit_player",
        "random.bow", "entity.arrow.shoot",
        "random.bowhit", "entity.arrow.hit",
        "random.explode", "entity.generic.explode",
        "random.anvil_land", "block.anvil.land",
        "random.anvil_use", "block.anvil.use",
        "random.anvil_break", "block.anvil.destroy",
        "random.break", "entity.item.break",
        "random.chestopen", "block.chest.open",
        "random.chestclosed", "block.chest.close",
        "random.door_open", "block.wooden_door.open",
        "random.door_close", "block.wooden_door.close",
        "random.fizz", "block.fire.extinguish",
        "random.drink", "entity.generic.drink",
        "random.eat", "entity.generic.eat",
        "random.burp", "entity.player.burp",
        "random.hurt", "entity.player.hurt",
        "random.splash", "entity.generic.splash",
        "random.swim", "entity.generic.swim",
        "random.wood_click", "block.wooden_button.click_on",
        "random.fuse", "entity.tnt.primed",
        "random.glass", "block.glass.break",
        "random.classic_hurt", "entity.player.hurt",
        "random.toast", "entity.player.levelup",
        "game.player.hurt", "entity.player.hurt",
        "game.player.die", "entity.player.death",
        "game.player.hurt.fall.big", "entity.player.big_fall",
        "game.player.hurt.fall.small", "entity.player.small_fall",
        "game.player.swim", "entity.player.swim",
        "game.player.swim.splash", "entity.player.splash",
        "game.tnt.primed", "entity.tnt.primed",
        "note.harp", "block.note_block.harp",
        "note.bass", "block.note_block.bass",
        "note.bassattack", "block.note_block.bass",
        "note.bd", "block.note_block.basedrum",
        "note.snare", "block.note_block.snare",
        "note.hat", "block.note_block.hat",
        "note.pling", "block.note_block.pling",
        "mob.endermen.portal", "entity.enderman.teleport",
        "mob.endermen.hit", "entity.enderman.hurt",
        "mob.endermen.death", "entity.enderman.death",
        "mob.endermen.scream", "entity.enderman.scream",
        "mob.endermen.stare", "entity.enderman.stare",
        "mob.cat.meow", "entity.cat.ambient",
        "mob.cat.purr", "entity.cat.purr",
        "mob.cat.hiss", "entity.cat.hiss",
        "mob.wolf.bark", "entity.wolf.ambient",
        "mob.wolf.growl", "entity.wolf.growl",
        "mob.wolf.howl", "entity.wolf.howl",
        "mob.chicken.plop", "entity.chicken.egg",
        "mob.chicken.say", "entity.chicken.ambient",
        "mob.cow.say", "entity.cow.ambient",
        "mob.pig.say", "entity.pig.ambient",
        "mob.sheep.say", "entity.sheep.ambient",
        "mob.villager.yes", "entity.villager.yes",
        "mob.villager.no", "entity.villager.no",
        "mob.villager.idle", "entity.villager.ambient",
        "mob.villager.haggle", "entity.villager.trade",
        "mob.zombie.say", "entity.zombie.ambient",
        "mob.zombie.hurt", "entity.zombie.hurt",
        "mob.zombie.death", "entity.zombie.death",
        "mob.zombie.woodbreak", "entity.zombie.break_wooden_door",
        "mob.zombie.wood", "entity.zombie.attack_wooden_door",
        "mob.skeleton.say", "entity.skeleton.ambient",
        "mob.skeleton.hurt", "entity.skeleton.hurt",
        "mob.skeleton.death", "entity.skeleton.death",
        "mob.creeper.say", "entity.creeper.hurt",
        "mob.creeper.death", "entity.creeper.death",
        "mob.spider.say", "entity.spider.ambient",
        "mob.spider.death", "entity.spider.death",
        "mob.blaze.hit", "entity.blaze.hurt",
        "mob.blaze.death", "entity.blaze.death",
        "mob.blaze.breathe", "entity.blaze.ambient",
        "mob.ghast.scream", "entity.ghast.scream",
        "mob.ghast.fireball", "entity.ghast.shoot",
        "mob.ghast.charge", "entity.ghast.warn",
        "mob.slime.big", "entity.slime.squish",
        "mob.slime.small", "entity.slime.squish_small",
        "mob.slime.attack", "entity.slime.attack",
        "mob.irongolem.hit", "entity.iron_golem.hurt",
        "mob.irongolem.death", "entity.iron_golem.death",
        "mob.irongolem.throw", "entity.iron_golem.attack",
        "mob.wither.spawn", "entity.wither.spawn",
        "mob.wither.shoot", "entity.wither.shoot",
        "mob.wither.death", "entity.wither.death",
        "mob.wither.hurt", "entity.wither.hurt",
        "mob.enderdragon.growl", "entity.ender_dragon.growl",
        "mob.enderdragon.wings", "entity.ender_dragon.flap",
        "mob.enderdragon.end", "entity.ender_dragon.death",
        "mob.enderdragon.hit", "entity.ender_dragon.hurt",
        "mob.guardian.curse", "entity.elder_guardian.curse",
        "mob.bat.takeoff", "entity.bat.takeoff",
        "mob.horse.gallop", "entity.horse.gallop",
        "mob.horse.idle", "entity.horse.ambient",
        "mob.silverfish.say", "entity.silverfish.ambient",
        "mob.magmacube.big", "entity.magma_cube.squish",
        "mob.witch.idle", "entity.witch.ambient",
        "fireworks.blast", "entity.firework_rocket.blast",
        "fireworks.blast_far", "entity.firework_rocket.blast_far",
        "fireworks.largeBlast", "entity.firework_rocket.large_blast",
        "fireworks.largeBlast_far", "entity.firework_rocket.large_blast_far",
        "fireworks.launch", "entity.firework_rocket.launch",
        "fireworks.twinkle", "entity.firework_rocket.twinkle",
        "fireworks.twinkle_far", "entity.firework_rocket.twinkle_far",
        "ambient.weather.thunder", "entity.lightning_bolt.thunder",
        "ambient.weather.rain", "weather.rain",
        "ambient.cave.cave", "ambient.cave",
        "liquid.splash", "entity.generic.splash",
        "liquid.water", "block.water.ambient",
        "liquid.lava", "block.lava.ambient",
        "liquid.lavapop", "block.lava.pop",
        "liquid.swim", "entity.generic.swim",
        "fire.fire", "block.fire.ambient",
        "fire.ignite", "item.flintandsteel.use",
        "portal.portal", "block.portal.ambient",
        "portal.travel", "block.portal.travel",
        "portal.trigger", "block.portal.trigger",
        "tile.piston.out", "block.piston.extend",
        "tile.piston.in", "block.piston.contract",
        "minecart.base", "entity.minecart.riding",
        "minecart.inside", "entity.minecart.inside",
        "dig.stone", "block.stone.break",
        "dig.wood", "block.wood.break",
        "dig.gravel", "block.gravel.break",
        "dig.grass", "block.grass.break",
        "dig.sand", "block.sand.break",
        "dig.snow", "block.snow.break",
        "dig.cloth", "block.wool.break",
        "dig.glass", "block.glass.break",
        "step.stone", "block.stone.step",
        "step.wood", "block.wood.step",
        "step.gravel", "block.gravel.step",
        "step.grass", "block.grass.step",
        "step.sand", "block.sand.step",
        "step.snow", "block.snow.step",
        "step.cloth", "block.wool.step",
        "step.ladder", "block.ladder.step",
        "gui.button.press", "ui.button.click",
        "records.13", "music_disc.13",
        "records.cat", "music_disc.cat"
    };

    static String sound(final String name) {
        final String n = name.startsWith("minecraft:") ? name.substring(10) : name;
        for (int i = 0; i < SOUNDS.length; i += 2) if (SOUNDS[i].equalsIgnoreCase(n)) return SOUNDS[i + 1];
        return name;
    }

    String getScriptName() {
        return getName();
    }

    static net.minecraft.world.phys.Vec3 mcv(final Vec3 v) {
        return new net.minecraft.world.phys.Vec3(v.x, v.y, v.z);
    }

    static wtf.opal.utility.render.Color col(final int c) {
        return new wtf.opal.utility.render.Color(c);
    }

    static String norm(final String s) {
        return s.toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "");
    }

    static wtf.opal.client.feature.module.Module findModule(final String name) {
        final String n = norm(name);
        for (final wtf.opal.client.feature.module.Module m : wtf.opal.client.OpalClient.getInstance().getModuleRepository().getModules()) {
            if (norm(m.getName()).equals(n)) return m;
        }
        return null;
    }

    static wtf.opal.client.feature.module.setting.Setting<?> findSetting(final String module, final String name) {
        final wtf.opal.client.feature.module.Module m = findModule(module);
        if (m == null) return null;
        final String n = norm(name);
        for (final wtf.opal.client.feature.module.setting.Setting<?> s : m.getSettingsList()) {
            if (norm(s.getName()).equals(n)) return s;
        }
        return null;
    }

    public static class Vec3 {
        public double x, y, z;

        public Vec3(final double x, final double y, final double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        static Vec3 of(final net.minecraft.world.phys.Vec3 v) {
            return v == null ? null : new Vec3(v.x, v.y, v.z);
        }

        public Vec3 offset(final Vec3 o) { return new Vec3(x + o.x, y + o.y, z + o.z); }
        public Vec3 offset(final double a, final double b, final double c) { return new Vec3(x + a, y + b, z + c); }
        public Vec3 translate(final Vec3 o) { return offset(o); }
        public Vec3 translate(final double a, final double b, final double c) { return offset(a, b, c); }
        public Vec3 floor() { return new Vec3(Math.floor(x), Math.floor(y), Math.floor(z)); }
        public Vec3 ceil() { return new Vec3(Math.ceil(x), Math.ceil(y), Math.ceil(z)); }
        public Vec3 inverse() { return new Vec3(-x, -y, -z); }
        public double distanceToSq(final Vec3 o) { final double a = x - o.x, b = y - o.y, c = z - o.z; return a * a + b * b + c * c; }
        public double distanceTo(final Vec3 o) { return Math.sqrt(distanceToSq(o)); }
        public boolean equals(final Vec3 o) { return o != null && x == o.x && y == o.y && z == o.z; }
        @Override public String toString() { return x + ", " + y + ", " + z; }
    }

    public static class ItemStack {
        public final net.minecraft.world.item.ItemStack raw;
        public String type, name, displayName;
        public int stackSize, maxStackSize, durability, maxDurability, meta;
        public boolean isBlock;

        ItemStack(final net.minecraft.world.item.ItemStack s) {
            raw = s;
            type = s.getItem().getClass().getSimpleName();
            name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            displayName = s.getHoverName().getString();
            stackSize = s.getCount();
            maxStackSize = s.getMaxStackSize();
            maxDurability = s.getMaxDamage();
            durability = maxDurability - s.getDamageValue();
            isBlock = s.getItem() instanceof net.minecraft.world.item.BlockItem;
        }

        static ItemStack of(final net.minecraft.world.item.ItemStack s) {
            return s == null || s.isEmpty() ? null : new ItemStack(s);
        }
    }

    public static class Block {
        public String type, name;
        public boolean interactable;
        public int variant;
        public double height, width, length, x, y, z;

        Block(final net.minecraft.world.level.block.state.BlockState s, final net.minecraft.core.BlockPos p) {
            type = s.getBlock().getClass().getSimpleName();
            name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            x = p.getX();
            y = p.getY();
            z = p.getZ();
            width = height = length = s.isAir() ? 0 : 1;
        }
    }

    public static class MovementInput {
        public float forward, strafe;
        public boolean jump, sneak;
    }

    public static class PlayerState {
        public double x, y, z;
        public float yaw, pitch;
        public boolean onGround, isSprinting, isSneaking;
    }

    public static class Entity {
        public final net.minecraft.world.entity.Entity raw;
        public final int entityId;
        public final String type;

        Entity(final net.minecraft.world.entity.Entity e) {
            raw = e;
            entityId = e.getId();
            type = e.getClass().getSimpleName();
        }

        static Entity of(final net.minecraft.world.entity.Entity e) {
            return e == null ? null : new Entity(e);
        }

        net.minecraft.world.entity.LivingEntity living() {
            return raw instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
        }

        net.minecraft.world.entity.player.Player player() {
            return raw instanceof net.minecraft.world.entity.player.Player p ? p : null;
        }

        public Vec3 getPosition() { return Vec3.of(raw.position()); }
        public Vec3 getLastPosition() { return new Vec3(raw.xo, raw.yo, raw.zo); }
        public Vec3 getServerPosition() { return getPosition(); }
        public Vec3 getBlockPosition() { final net.minecraft.core.BlockPos p = raw.blockPosition(); return new Vec3(p.getX(), p.getY(), p.getZ()); }
        public String getName() { return raw.getName().getString(); }
        public String getDisplayName() { return raw.getDisplayName().getString(); }
        public float getYaw() { return raw.getYRot(); }
        public float getPitch() { return raw.getXRot(); }
        public float getPrevYaw() { return raw.yRotO; }
        public float getPrevPitch() { return raw.xRotO; }
        public void setYaw(final float v) { raw.setYRot(v); }
        public void setPitch(final float v) { raw.setXRot(v); }
        public void setPosition(final Vec3 v) { raw.setPos(v.x, v.y, v.z); }
        public void setPosition(final double a, final double b, final double c) { raw.setPos(a, b, c); }
        public float getHeight() { return raw.getBbHeight(); }
        public float getWidth() { return raw.getBbWidth(); }
        public float getEyeHeight() { return raw.getEyeHeight(); }
        public float getFallDistance() { return (float) raw.fallDistance; }
        public int getTicksExisted() { return raw.tickCount; }
        public int getAir() { return raw.getAirSupply(); }
        public float getHealth() { return living() == null ? 0 : living().getHealth(); }
        public float getMaxHealth() { return living() == null ? 0 : living().getMaxHealth(); }
        public float getAbsorption() { return living() == null ? 0 : living().getAbsorptionAmount(); }
        public int getHurtTime() { return living() == null ? 0 : living().hurtTime; }
        public int getMaxHurtTime() { return living() == null ? 0 : living().hurtDuration; }
        public int getSwingProgress() { return living() == null ? 0 : living().swingTime; }
        public ItemStack getHeldItem() { return living() == null ? null : ItemStack.of(living().getMainHandItem()); }
        public ItemStack getArmorInSlot(final int slot) {
            if (living() == null) return null;
            final net.minecraft.world.entity.EquipmentSlot[] s = {net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD};
            return slot < 0 || slot > 3 ? null : ItemStack.of(living().getItemBySlot(s[slot]));
        }
        public int getHunger() { return player() == null ? 0 : player().getFoodData().getFoodLevel(); }
        public float getSaturation() { return player() == null ? 0 : player().getFoodData().getSaturationLevel(); }
        public int getExperienceLevel() { return player() == null ? 0 : player().experienceLevel; }
        public float getExperience() { return player() == null ? 0 : player().experienceProgress; }
        public double getSpeed() { final net.minecraft.world.phys.Vec3 d = raw.getDeltaMovement(); return Math.hypot(d.x, d.z); }
        public double getBPS() { return Math.hypot(raw.getX() - raw.xo, raw.getZ() - raw.zo) * 20; }
        public String getFacing() { return raw.getDirection().getName(); }
        public Entity getRidingEntity() { return of(raw.getVehicle()); }
        public Entity getRiddenByEntity() { return of(raw.getFirstPassenger()); }
        public double distanceToGround() {
            for (int i = 0; i < 256; i++) {
                final net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(raw.getX(), raw.getY() - i - 0.01, raw.getZ());
                if (!raw.level().getBlockState(p).isAir()) return Math.max(0, raw.getY() - (p.getY() + 1));
            }
            return -1;
        }
        public boolean onGround() { return raw.onGround(); }
        public boolean isSneaking() { return raw.isShiftKeyDown(); }
        public boolean isSprinting() { return raw.isSprinting(); }
        public boolean isInvisible() { return raw.isInvisible(); }
        public boolean isBurning() { return raw.isOnFire(); }
        public boolean isInWater() { return raw.isInWater(); }
        public boolean isInLava() { return raw.isInLava(); }
        public boolean isInLiquid() { return raw.isInWater() || raw.isInLava(); }
        public boolean isRiding() { return raw.isPassenger(); }
        public boolean isDead() { return !raw.isAlive(); }
        public boolean isCollided() { return raw.horizontalCollision || raw.verticalCollision; }
        public boolean isCollidedHorizontally() { return raw.horizontalCollision; }
        public boolean isCollidedVertically() { return raw.verticalCollision; }
        public boolean isSleeping() { return living() != null && living().isSleeping(); }
        public boolean isUsingItem() { return living() != null && living().isUsingItem(); }
        public boolean isConsuming() { return isUsingItem(); }
        public boolean isOnLadder() { return living() != null && living().onClimbable(); }
        public boolean isCreative() { return player() != null && player().isCreative(); }
        public boolean isHoldingBlock() { final ItemStack s = getHeldItem(); return s != null && s.isBlock; }
        public boolean isHoldingWeapon() { final ItemStack s = getHeldItem(); return s != null && (s.name.endsWith("_sword") || s.name.endsWith("_axe")); }
        public boolean isOnEdge() { return raw.onGround() && raw.level().getBlockState(net.minecraft.core.BlockPos.containing(raw.getX(), raw.getY() - 0.5, raw.getZ())).isAir(); }
        @Override public boolean equals(final Object o) { return o instanceof Entity e && e.raw == raw; }
        @Override public int hashCode() { return entityId; }
    }

    public static class CPacket {
        public final net.minecraft.network.protocol.Packet<?> raw;
        public final String name;

        CPacket(final net.minecraft.network.protocol.Packet<?> p, final String n) {
            raw = p;
            name = n;
        }

        static CPacket wrap(final net.minecraft.network.protocol.Packet<?> p) {
            if (p instanceof net.minecraft.network.protocol.game.ServerboundMovePlayerPacket m) {
                final C03 c = new C03(m.isOnGround());
                c.raw2 = m;
                c.x = m.getX(0);
                c.y = m.getY(0);
                c.z = m.getZ(0);
                c.yaw = m.getYRot(0);
                c.pitch = m.getXRot(0);
                return c;
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundChatPacket m) return new C01(m.message(), p);
            if (p instanceof net.minecraft.network.protocol.game.ServerboundSwingPacket) return new C0A(p);
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerActionPacket m) {
                final net.minecraft.core.BlockPos b = m.getPos();
                final C07 c = new C07(new Vec3(b.getX(), b.getY(), b.getZ()), m.getAction().name(), m.getDirection().name());
                c.original = m;
                return c;
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundAttackPacket m) {
                return new C02(Entity.of(mc.level == null ? null : mc.level.getEntity(m.entityId())), "ATTACK", null, p);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundInteractPacket m) {
                return new C02(Entity.of(mc.level == null ? null : mc.level.getEntity(m.entityId())), "INTERACT_AT", Vec3.of(m.location()), p);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundUseItemOnPacket m) {
                final net.minecraft.world.phys.BlockHitResult h = m.getHitResult();
                final net.minecraft.core.BlockPos b = h.getBlockPos();
                final net.minecraft.world.phys.Vec3 l = h.getLocation();
                return new C08(ItemStack.of(mc.player.getItemInHand(m.getHand())), new Vec3(b.getX(), b.getY(), b.getZ()), h.getDirection().name(), new Vec3(l.x - b.getX(), l.y - b.getY(), l.z - b.getZ()), p);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundUseItemPacket m) {
                return new C08(ItemStack.of(mc.player.getItemInHand(m.getHand())), new Vec3(-1, -1, -1), null, new Vec3(0, 0, 0), p);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket m) {
                final String a = m.getAction() == net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_RIDING_JUMP ? "RIDING_JUMP" : m.getAction().name();
                return new C0B(a, m.getData(), p);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerInputPacket m) {
                final boolean shift = m.input().shift();
                if (shift != C0B.shift) {
                    C0B.shift = shift;
                    return new C0B(shift ? "START_SNEAKING" : "STOP_SNEAKING", 0, p);
                }
            }
            return new CPacket(p, p.getClass().getSimpleName());
        }

        net.minecraft.network.protocol.Packet<?> build() {
            return raw;
        }
    }

    public static class C01 extends CPacket {
        public String message;

        public C01(final String message) { this(message, null); }

        C01(final String message, final net.minecraft.network.protocol.Packet<?> p) {
            super(p, "C01");
            this.message = message;
        }
    }

    public static class C03 extends CPacket {
        net.minecraft.network.protocol.game.ServerboundMovePlayerPacket raw2;
        public double x, y, z;
        public float yaw, pitch;
        public boolean ground;

        public C03(final boolean ground) {
            super(null, "C03");
            this.ground = ground;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            return new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.StatusOnly(ground, mc.player != null && mc.player.horizontalCollision);
        }
    }

    public static class C07 extends CPacket {
        net.minecraft.network.protocol.game.ServerboundPlayerActionPacket original;
        public Vec3 position;
        public String status, facing;

        public C07(final Vec3 position, final String status, final String facing) {
            super(null, "C07");
            this.position = position;
            this.status = status;
            this.facing = facing;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            final net.minecraft.core.BlockPos pos = position == null ? net.minecraft.core.BlockPos.ZERO : net.minecraft.core.BlockPos.containing(position.x, position.y, position.z);
            final net.minecraft.core.Direction dir = facing == null ? net.minecraft.core.Direction.DOWN : net.minecraft.core.Direction.valueOf(facing.toUpperCase(Locale.ROOT));
            return new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.valueOf(status.toUpperCase(Locale.ROOT)), pos, dir);
        }
    }

    public static class C0A extends CPacket {
        public C0A() { this(null); }

        C0A(final net.minecraft.network.protocol.Packet<?> p) { super(p, "C0A"); }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            return new net.minecraft.network.protocol.game.ServerboundSwingPacket(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    public static class C02 extends CPacket {
        public Entity entity;
        public String action;
        public Vec3 hitVec;

        public C02(final Entity entity, final String action, final Vec3 hitVec) { this(entity, action, hitVec, null); }

        C02(final Entity entity, final String action, final Vec3 hitVec, final net.minecraft.network.protocol.Packet<?> p) {
            super(p, "C02");
            this.entity = entity;
            this.action = action;
            this.hitVec = hitVec;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            if (entity == null) return null;
            if (action == null || action.equalsIgnoreCase("ATTACK")) return new net.minecraft.network.protocol.game.ServerboundAttackPacket(entity.entityId);
            final net.minecraft.world.phys.Vec3 v = hitVec == null ? net.minecraft.world.phys.Vec3.ZERO : new net.minecraft.world.phys.Vec3(hitVec.x, hitVec.y, hitVec.z);
            return new net.minecraft.network.protocol.game.ServerboundInteractPacket(entity.entityId, net.minecraft.world.InteractionHand.MAIN_HAND, v, mc.player != null && mc.player.isShiftKeyDown());
        }
    }

    public static class C08 extends CPacket {
        public ItemStack itemStack;
        public Vec3 position, offset;
        public String direction;

        public C08(final ItemStack itemStack, final Vec3 position, final String direction, final Vec3 offset) { this(itemStack, position, direction, offset, null); }

        C08(final ItemStack itemStack, final Vec3 position, final String direction, final Vec3 offset, final net.minecraft.network.protocol.Packet<?> p) {
            super(p, "C08");
            this.itemStack = itemStack;
            this.position = position;
            this.direction = direction;
            this.offset = offset;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            if (position == null || direction == null || position.y < 0 && position.x == -1 && position.z == -1) {
                return new net.minecraft.network.protocol.game.ServerboundUseItemPacket(net.minecraft.world.InteractionHand.MAIN_HAND, 0, mc.player == null ? 0 : mc.player.getYRot(), mc.player == null ? 0 : mc.player.getXRot());
            }
            final net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(position.x, position.y, position.z);
            final net.minecraft.core.Direction d = net.minecraft.core.Direction.valueOf(direction.toUpperCase(Locale.ROOT));
            final double ox = offset == null ? 0.5 : offset.x, oy = offset == null ? 0.5 : offset.y, oz = offset == null ? 0.5 : offset.z;
            final net.minecraft.world.phys.BlockHitResult h = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(b.getX() + ox, b.getY() + oy, b.getZ() + oz), d, b, false);
            return new net.minecraft.network.protocol.game.ServerboundUseItemOnPacket(net.minecraft.world.InteractionHand.MAIN_HAND, h, 0);
        }
    }

    public static class C0B extends CPacket {
        static boolean shift;
        public String action;
        public int auxData;

        public C0B(final String action, final int auxData) { this(action, auxData, null); }

        C0B(final String action, final int auxData, final net.minecraft.network.protocol.Packet<?> p) {
            super(p, "C0B");
            this.action = action;
            this.auxData = auxData;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            if (mc.player == null || action == null) return null;
            final String a = action.toUpperCase(Locale.ROOT);
            if (a.equals("START_SNEAKING") || a.equals("STOP_SNEAKING")) {
                final net.minecraft.world.entity.player.Input i = mc.player.input.keyPresses;
                return new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(new net.minecraft.world.entity.player.Input(i.forward(), i.backward(), i.left(), i.right(), i.jump(), a.equals("START_SNEAKING"), i.sprint()));
            }
            final net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action c = net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.valueOf(a.equals("RIDING_JUMP") ? "START_RIDING_JUMP" : a);
            return new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player, c, auxData);
        }
    }

    public static class SPacket {
        public final net.minecraft.network.protocol.Packet<?> raw;
        public final String name;

        SPacket(final net.minecraft.network.protocol.Packet<?> p) {
            raw = p;
            name = p.getClass().getSimpleName();
        }
    }

    public final class Modules {
        public void registerButton(final String name, final boolean value) { registerSettings(new BooleanSetting(name, value)); }
        public void registerButton(final String group, final String name, final boolean value) { registerButton(name, value); }
        public void registerSlider(final String name, final String suffix, final double value, final double min, final double max, final double step) { registerSettings(new NumberSetting(name, suffix, value, min, max, step)); }
        public void registerSlider(final String group, final String name, final String suffix, final double value, final double min, final double max, final double step) { registerSlider(name, suffix, value, min, max, step); }
        public void registerSlider(final String name, final String suffix, final int value, final String[] options) { registerSettings(new NumberSetting(name, suffix, value, 0, Math.max(1, options.length - 1), 1)); }
        public void registerSlider(final String group, final String name, final String suffix, final int value, final String[] options) { registerSlider(name, suffix, value, options); }
        public void registerKey(final String name, final int key) { registerSettings(key <= 0 ? new BindSetting(name) : new BindSetting(name, glfw(key))); }
        public void registerKey(final String group, final String name, final int key) { registerKey(name, key); }
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void registerMode(final String name, final Enum<?> value) { registerSettings(new wtf.opal.client.feature.module.setting.impl.mode.ModeSetting(name, (Enum) value)); }
        public void registerGroup(final String group) { }
        public void registerDescription(final String description) { }
        public void enable(final String name) { final wtf.opal.client.feature.module.Module m = findModule(name); if (m != null) m.setEnabled(true); }
        public void disable(final String name) { final wtf.opal.client.feature.module.Module m = findModule(name); if (m != null) m.setEnabled(false); }
        public boolean isEnabled(final String name) { final wtf.opal.client.feature.module.Module m = findModule(name); return m != null && m.isEnabled(); }
        public boolean isHidden(final String name) { final wtf.opal.client.feature.module.Module m = findModule(name); return m != null && !m.isVisible(); }
        public boolean getButton(final String module, final String name) { return findSetting(module, name) instanceof BooleanSetting b && b.getValue(); }
        public void setButton(final String module, final String name, final boolean value) { if (findSetting(module, name) instanceof BooleanSetting b) b.setValue(value); }
        public double getSlider(final String module, final String name) {
            final wtf.opal.client.feature.module.setting.Setting<?> s = findSetting(module, name);
            if (s instanceof NumberSetting n) return n.getValue();
            if (s instanceof wtf.opal.client.feature.module.setting.impl.mode.ModeSetting<?> m) return m.getValue().ordinal();
            return 0;
        }
        public void setSlider(final String module, final String name, final double value) {
            final wtf.opal.client.feature.module.setting.Setting<?> s = findSetting(module, name);
            if (s instanceof NumberSetting n) n.setValue(value);
            else if (s instanceof wtf.opal.client.feature.module.setting.impl.mode.ModeSetting<?> m) m.setValueOrdinal((int) value);
        }
        public boolean getKeyPressed(final String module, final String name) {
            if (!(findSetting(module, name) instanceof BindSetting b) || !b.isBound()) return false;
            final long w = mc.getWindow().handle();
            return b.isMouse() ? org.lwjgl.glfw.GLFW.glfwGetMouseButton(w, b.getKeyCode()) == 1 : org.lwjgl.glfw.GLFW.glfwGetKey(w, b.getKeyCode()) == 1;
        }
        public void setKey(final String module, final String name, final int code) { if (findSetting(module, name) instanceof BindSetting b) b.setKey(glfw(code)); }
        public Map<String, Object> getSettings(final String module) {
            final Map<String, Object> out = new LinkedHashMap<>();
            final wtf.opal.client.feature.module.Module m = findModule(module);
            if (m != null) for (final wtf.opal.client.feature.module.setting.Setting<?> s : m.getSettingsList()) out.put(s.getName(), s.getValue());
            return out;
        }
        public Map<String, List<String>> getCategories() {
            final Map<String, List<String>> out = new LinkedHashMap<>();
            for (final wtf.opal.client.feature.module.Module m : wtf.opal.client.OpalClient.getInstance().getModuleRepository().getModules()) {
                out.computeIfAbsent(m.getCategory().toString(), k -> new ArrayList<>()).add(m.getName());
            }
            return out;
        }
        public Entity getKillAuraTarget() { return null; }
        public boolean isScaffolding() { return isEnabled("Scaffold"); }
        public boolean isTowering() { return false; }
    }

    public final class Client {
        public Entity getPlayer() { return Entity.of(mc.player); }
        public void print(final Object o) { wtf.opal.utility.misc.chat.ChatUtility.display(wtf.opal.utility.misc.chat.ChatUtility.translateAlternateColorCodes(String.valueOf(o))); }
        public void chat(final String s) { if (s.startsWith("/")) wtf.opal.utility.misc.chat.ChatUtility.sendCommand(s.substring(1)); else wtf.opal.utility.misc.chat.ChatUtility.send(s); }
        public void log(final Object o) { System.out.println("[" + getName() + "] " + o); }
        public Vec3 getMotion() { return Vec3.of(mc.player.getDeltaMovement()); }
        public void setMotion(final Vec3 v) { mc.player.setDeltaMovement(v.x, v.y, v.z); }
        public void setMotion(final double x, final double y, final double z) { mc.player.setDeltaMovement(x, y, z); }
        public float getForward() { return mc.player.zza; }
        public float getStrafe() { return mc.player.xxa; }
        public void setForward(final float v) { mc.player.zza = v; }
        public void setStrafe(final float v) { mc.player.xxa = v; }
        public boolean isMoving() { return mc.player.zza != 0 || mc.player.xxa != 0; }
        public double moveYaw() {
            float yaw = mc.player.getYRot();
            final float f = mc.player.zza, s = mc.player.xxa;
            if (f < 0) yaw += 180;
            final float m = f == 0 ? 1 : f < 0 ? -0.5f : 0.5f;
            if (s > 0) yaw -= 90 * m;
            if (s < 0) yaw += 90 * m;
            return Math.toRadians(yaw);
        }
        public void setSpeed(final double speed) {
            if (!isMoving()) { mc.player.setDeltaMovement(0, mc.player.getDeltaMovement().y, 0); return; }
            final double y = moveYaw();
            mc.player.setDeltaMovement(-Math.sin(y) * speed, mc.player.getDeltaMovement().y, Math.cos(y) * speed);
        }
        public void setSpeedForward(final double speed) {
            final double y = Math.toRadians(mc.player.getYRot());
            mc.player.setDeltaMovement(-Math.sin(y) * speed, mc.player.getDeltaMovement().y, Math.cos(y) * speed);
        }
        public String getDirection() { return mc.player.getDirection().getName(); }
        public boolean isDiagonal() { return mc.player.zza != 0 && mc.player.xxa != 0; }
        public boolean isFacingDiagonal() { final float y = ((mc.player.getYRot() % 90) + 90) % 90; return y > 22.5f && y < 67.5f; }
        public boolean isFlying() { return mc.player.getAbilities().flying; }
        public void setFlying(final boolean b) { mc.player.getAbilities().flying = b; }
        public boolean isJump() { return mc.options.keyJump.isDown(); }
        public void setJump(final boolean b) { mc.options.keyJump.setDown(b); }
        public boolean isSneak() { return mc.options.keyShift.isDown(); }
        public void setSneak(final boolean b) { mc.options.keyShift.setDown(b); }
        public void setSprinting(final boolean b) { mc.player.setSprinting(b); }
        public boolean isRiding() { return mc.player.isPassenger(); }
        public boolean isSpectator() { return mc.player.isSpectator(); }
        public boolean isCreative() { return mc.player.isCreative(); }
        public boolean allowFlying() { return mc.player.getAbilities().mayfly; }
        public boolean allowEditing() { return mc.player.getAbilities().mayBuild; }
        public void jump() { mc.player.jumpFromGround(); }
        public void setTimer(final float t) { wtf.opal.client.feature.helper.impl.player.timer.TimerHelper.getInstance().timer = t; }
        public void swing() { mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND); }
        public void attack(final Entity e) { if (e != null) { mc.gameMode.attack(mc.player, e.raw); swing(); } }
        public void dropItem(final boolean stack) { mc.player.drop(stack); }
        public float[] getRotations(final Vec3 p) {
            final net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
            final double dx = p.x - eye.x, dy = p.y - eye.y, dz = p.z - eye.z;
            final float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
            final float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            return new float[]{yaw, pitch};
        }
        public float[] getRotationsToBlock(final Vec3 p) { return getRotations(new Vec3(p.x + 0.5, p.y + 0.5, p.z + 0.5)); }
        public float[] getRotationsToBlock(final Vec3 p, final String face) { return getRotationsToBlock(p); }
        public float[] getRotationsToEntity(final Entity e) { final net.minecraft.world.phys.AABB b = e.raw.getBoundingBox(); return getRotations(Vec3.of(b.getCenter())); }
        public void enableMovementFix() { }
        public void sendPacket(final CPacket p) { final net.minecraft.network.protocol.Packet<?> b = p instanceof C01 c ? null : p.build(); if (p instanceof C01 c) chat(c.message); else if (b != null) mc.getConnection().send(b); }
        public void sendPacketNoEvent(final CPacket p) { sendPacket(p); }
        public void ping() { }
        public void playSound(final String name, final double volume, final double pitch) {
            final String n = sound(name);
            final net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.parse(n.contains(":") ? n : "minecraft:" + n);
            mc.player.playSound(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id), (float) volume, (float) pitch);
        }
        public void closeScreen() { mc.gui.setScreen(null); }
        public String getScreen() { return mc.gui.screen() == null ? "" : mc.gui.screen().getClass().getSimpleName(); }
        public String getServerIP() { return mc.getCurrentServer() == null ? "" : mc.getCurrentServer().ip; }
        public boolean isSinglePlayer() { return mc.isLocalServer(); }
        public boolean inFocus() { return mc.isWindowActive(); }
        public int[] getDisplaySize() { return new int[]{mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), mc.getWindow().getGuiScale()}; }
        public int getFPS() { return mc.getFps(); }
        public long getFreeMemory() { return Runtime.getRuntime().freeMemory(); }
        public long getMaxMemory() { return Runtime.getRuntime().maxMemory(); }
        public long getTotalMemory() { return Runtime.getRuntime().totalMemory(); }
        public String getUser() { return mc.getUser().getName(); }
        public int getUID() { return 0; }
        public long time() { return System.currentTimeMillis(); }
        public void sleep(final int ms) { try { Thread.sleep(ms); } catch (final InterruptedException ignored) { } }
        public void async(final Runnable r) { final Thread t = new Thread(() -> { try { r.run(); } catch (final Throwable e) { e.printStackTrace(); } }); t.setDaemon(true); t.start(); }
        public Object[] raycastBlock(final double distance, final float yaw, final float pitch) {
            final net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
            final net.minecraft.world.phys.Vec3 end = eye.add(net.minecraft.world.phys.Vec3.directionFromRotation(pitch, yaw).scale(distance));
            final net.minecraft.world.phys.BlockHitResult r = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (r.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
            final net.minecraft.core.BlockPos p = r.getBlockPos();
            final net.minecraft.world.phys.Vec3 l = r.getLocation();
            return new Object[]{new Vec3(p.getX(), p.getY(), p.getZ()), new Vec3(l.x - p.getX(), l.y - p.getY(), l.z - p.getZ()), r.getDirection().getName().toUpperCase(Locale.ROOT)};
        }
        public void addFriend(final String n) { }
        public void removeFriend(final String n) { }
        public boolean isFriend(final String n) { return false; }
        public void addEnemy(final String n) { }
        public void removeEnemy(final String n) { }
        public boolean isEnemy(final String n) { return false; }
    }

    public final class Render {
        wtf.opal.event.impl.render.Render3DEvent event3D;
        boolean in2D;
        double scale = 1;

        void begin2D() { scale = mc.getWindow().getGuiScale(); }

        wtf.opal.utility.render.text.CustomTextRenderer font() { return wtf.opal.utility.render.text.Fonts.get(wtf.opal.utility.render.text.FontType.JETBRAINS_MONO); }

        public void rect(final float x1, final float y1, final float x2, final float y2, final int color) {
            final wtf.opal.utility.render.mesh.Renderer2D r = wtf.opal.utility.render.mesh.Renderer2D.COLOR;
            r.begin();
            r.quad(Math.min(x1, x2) * scale, Math.min(y1, y2) * scale, Math.abs(x2 - x1) * scale, Math.abs(y2 - y1) * scale, col(color));
            r.render();
        }
        public void roundedRect(final float x1, final float y1, final float x2, final float y2, final float radius, final int color) {
            final wtf.opal.utility.render.mesh.Renderer2D r = wtf.opal.utility.render.mesh.Renderer2D.COLOR;
            r.begin();
            r.roundedRect(Math.min(x1, x2) * scale, Math.min(y1, y2) * scale, Math.abs(x2 - x1) * scale, Math.abs(y2 - y1) * scale, radius * scale, col(color));
            r.render();
        }
        public void line2D(final double x1, final double y1, final double x2, final double y2, final float width, final int color) {
            final wtf.opal.utility.render.mesh.Renderer2D r = wtf.opal.utility.render.mesh.Renderer2D.COLOR;
            r.begin();
            r.line(x1 * scale, y1 * scale, x2 * scale, y2 * scale, col(color));
            r.render();
        }
        public void text2d(final String text, final float x, final float y, final float size, final int color, final boolean shadow) {
            final wtf.opal.utility.render.text.CustomTextRenderer t = font();
            t.begin(scale * size);
            t.render(util.strip(text), x * scale, y * scale, col(color), shadow);
            t.end();
        }
        public int getFontHeight() { return (int) Math.ceil(font().getHeight(false)); }
        public int getFontWidth(final String text) { return (int) Math.ceil(font().getWidth(util.strip(text), false)); }
        public void block(final Vec3 p, final int color, final boolean outline, final boolean shade) { block((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z), color, outline, shade); }
        public void block(final int x, final int y, final int z, final int color, final boolean outline, final boolean shade) {
            if (event3D == null) return;
            final wtf.opal.utility.render.Color c = col(color);
            event3D.renderer().box(new net.minecraft.core.BlockPos(x, y, z), shade ? c : wtf.opal.utility.render.Color.CLEAR, outline ? c : wtf.opal.utility.render.Color.CLEAR, wtf.opal.utility.render.mesh.ShapeMode.Both, 0);
        }
        public void entity(final Entity e, final int color, final float pt, final boolean outline, final boolean shade) {
            if (event3D == null || e == null) return;
            final net.minecraft.world.entity.Entity en = e.raw;
            final double dx = net.minecraft.util.Mth.lerp(pt, en.xo, en.getX()) - en.getX();
            final double dy = net.minecraft.util.Mth.lerp(pt, en.yo, en.getY()) - en.getY();
            final double dz = net.minecraft.util.Mth.lerp(pt, en.zo, en.getZ()) - en.getZ();
            final wtf.opal.utility.render.Color c = col(color);
            event3D.renderer().box(en.getBoundingBox().move(dx, dy, dz), shade ? c : wtf.opal.utility.render.Color.CLEAR, outline ? c : wtf.opal.utility.render.Color.CLEAR, wtf.opal.utility.render.mesh.ShapeMode.Both, 0);
        }
        public void line3D(final Vec3 a, final Vec3 b, final float width, final int color) { line3D(a.x, a.y, a.z, b.x, b.y, b.z, width, color); }
        public void line3D(final double x1, final double y1, final double z1, final double x2, final double y2, final double z2, final float width, final int color) {
            if (event3D == null) return;
            event3D.renderer().line(x1, y1, z1, x2, y2, z2, col(color));
        }
        public void tracer(final Entity e, final float width, final int color, final float pt) {
            if (event3D == null || e == null) return;
            final net.minecraft.world.entity.Entity en = e.raw;
            final org.joml.Vector3fc fw = mc.gameRenderer.mainCamera().forwardVector();
            final net.minecraft.world.phys.Vec3 look = new net.minecraft.world.phys.Vec3(fw.x(), fw.y(), fw.z()).scale(0.5).add(event3D.cameraX(), event3D.cameraY(), event3D.cameraZ());
            line3D(look.x, look.y, look.z, net.minecraft.util.Mth.lerp(pt, en.xo, en.getX()), net.minecraft.util.Mth.lerp(pt, en.yo, en.getY()) + en.getBbHeight() / 2, net.minecraft.util.Mth.lerp(pt, en.zo, en.getZ()), width, color);
        }
        public Vec3 getPosition() { return event3D == null ? Vec3.of(mc.gameRenderer.mainCamera().position()) : new Vec3(event3D.cameraX(), event3D.cameraY(), event3D.cameraZ()); }
        public boolean isInView(final Entity e) { return true; }
    }

    public final class Gl {
        final ArrayDeque<org.joml.Matrix4f> stack = new ArrayDeque<>();
        final List<double[]> verts = new ArrayList<>();
        org.joml.Matrix4f matrix = new org.joml.Matrix4f();
        float r = 1, g = 1, b = 1, a = 1;
        boolean depth = false;
        boolean mask = true;
        int mode = -1;

        wtf.opal.utility.render.Color color() {
            return new wtf.opal.utility.render.Color((int) (r * 255), (int) (g * 255), (int) (b * 255), (int) (a * 255));
        }

        public void color(final double r, final double g, final double b, final double a) { this.r = (float) r; this.g = (float) g; this.b = (float) b; this.a = (float) a; }
        public void push() { stack.push(new org.joml.Matrix4f(matrix)); }
        public void pop() { if (!stack.isEmpty()) matrix = stack.pop(); }
        public void translate(final double x, final double y, final double z) { matrix.translate((float) x, (float) y, (float) z); }
        public void rotate(final double angle, final double x, final double y, final double z) { if (x != 0 || y != 0 || z != 0) matrix.rotate((float) Math.toRadians(angle), new org.joml.Vector3f((float) x, (float) y, (float) z).normalize()); }
        public void scale(final double x, final double y, final double z) { matrix.scale((float) x, (float) y, (float) z); }
        public void depth(final boolean v) { depth = v; }
        public void enable(final int cap) { if (cap == 2929) depth = true; }
        public void disable(final int cap) { if (cap == 2929) depth = false; }
        public void begin(final int mode) { this.mode = mode; verts.clear(); }
        public void vertex2(final double x, final double y) { vertex3(x, y, 0); }
        public void vertex3(final double x, final double y, final double z) {
            if (mode < 0) return;
            final org.joml.Vector3f v = matrix.transformPosition(new org.joml.Vector3f((float) x, (float) y, (float) z));
            verts.add(new double[]{v.x, v.y, v.z, r, g, b, a});
        }
        public void end() {
            final int m = mode;
            mode = -1;
            if (verts.isEmpty()) return;
            if (render.in2D) draw2D(m);
            else if (render.event3D != null) draw3D(m);
            verts.clear();
        }

        wtf.opal.utility.render.Color vc(final double[] v) {
            return new wtf.opal.utility.render.Color((int) (v[3] * 255), (int) (v[4] * 255), (int) (v[5] * 255), (int) (v[6] * 255));
        }

        List<int[]> lines(final int m) {
            final List<int[]> out = new ArrayList<>();
            final int n = verts.size();
            if (m == 1) for (int i = 0; i + 1 < n; i += 2) out.add(new int[]{i, i + 1});
            else if (m == 2 || m == 3) {
                for (int i = 0; i + 1 < n; i++) out.add(new int[]{i, i + 1});
                if (m == 2 && n > 2) out.add(new int[]{n - 1, 0});
            }
            return out;
        }

        List<int[]> triangles(final int m) {
            final List<int[]> out = new ArrayList<>();
            final int n = verts.size();
            switch (m) {
                case 4 -> { for (int i = 0; i + 2 < n; i += 3) out.add(new int[]{i, i + 1, i + 2}); }
                case 5 -> { for (int i = 0; i + 2 < n; i++) out.add(i % 2 == 0 ? new int[]{i, i + 1, i + 2} : new int[]{i + 1, i, i + 2}); }
                case 6, 9 -> { for (int i = 1; i + 1 < n; i++) out.add(new int[]{0, i, i + 1}); }
                case 7 -> { for (int i = 0; i + 3 < n; i += 4) { out.add(new int[]{i, i + 1, i + 2}); out.add(new int[]{i, i + 2, i + 3}); } }
                case 8 -> { for (int i = 0; i + 3 < n; i += 2) { out.add(new int[]{i, i + 1, i + 3}); out.add(new int[]{i, i + 3, i + 2}); } }
                default -> { }
            }
            return out;
        }

        void draw2D(final int m) {
            final double s = render.scale;
            final wtf.opal.utility.render.mesh.Renderer2D q = wtf.opal.utility.render.mesh.Renderer2D.COLOR;
            q.begin();
            for (final int[] l : lines(m)) {
                final double[] p = verts.get(l[0]), o = verts.get(l[1]);
                q.line(p[0] * s, p[1] * s, o[0] * s, o[1] * s, vc(p));
            }
            for (final int[] t : triangles(m)) {
                final double[] p = verts.get(t[0]), o = verts.get(t[1]), k = verts.get(t[2]);
                q.triangle(p[0] * s, p[1] * s, o[0] * s, o[1] * s, k[0] * s, k[1] * s, vc(p));
            }
            if (m == 0) for (final double[] p : verts) q.quad(p[0] * s - 1, p[1] * s - 1, 2, 2, vc(p));
            q.render();
        }

        void draw3D(final int m) {
            final wtf.opal.event.impl.render.Render3DEvent e = render.event3D;
            final wtf.opal.utility.render.mesh.Renderer3D q = depth ? (mask ? e.solidRenderer() : e.depthRenderer()) : e.renderer();
            final double cx = e.cameraX(), cy = e.cameraY(), cz = e.cameraZ();
            for (final int[] l : lines(m)) {
                final double[] p = verts.get(l[0]), o = verts.get(l[1]);
                q.line(p[0] + cx, p[1] + cy, p[2] + cz, o[0] + cx, o[1] + cy, o[2] + cz, vc(p), vc(o));
            }
            for (final int[] t : triangles(m)) {
                final double[] p = verts.get(t[0]), o = verts.get(t[1]), k = verts.get(t[2]);
                q.quad(p[0] + cx, p[1] + cy, p[2] + cz, o[0] + cx, o[1] + cy, o[2] + cz, k[0] + cx, k[1] + cy, k[2] + cz, k[0] + cx, k[1] + cy, k[2] + cz, vc(p), vc(o), vc(k), vc(k));
            }
        }

        public void alpha(final boolean v) { }
        public void blend(final boolean v) { }
        public void cull(final boolean v) { }
        public void depthMask(final boolean v) { mask = v; }
        public void lighting(final boolean v) { }
        public void lineSmooth(final boolean v) { }
        public void lineWidth(final double width) { }
        public void normal(final double x, final double y, final double z) { }
        public void texture2d(final boolean v) { }
        public void scissor(final boolean v) { }
        public void scissor(final int x, final int y, final int width, final int height) { }
        public void enableItemLighting(final boolean gui) { }
        public void disableItemLighting() { }
    }

    public final class World {
        public List<Entity> getEntities() {
            final List<Entity> out = new ArrayList<>();
            if (mc.level != null) for (final net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) out.add(Entity.of(e));
            return out;
        }
        public List<Entity> getPlayerEntities() {
            final List<Entity> out = new ArrayList<>();
            if (mc.level != null) for (final net.minecraft.world.entity.player.Player p : mc.level.players()) out.add(Entity.of(p));
            return out;
        }
        public Entity getEntityById(final int id) { return mc.level == null ? null : Entity.of(mc.level.getEntity(id)); }
        public Block getBlockAt(final Vec3 v) { return getBlockAt((int) Math.floor(v.x), (int) Math.floor(v.y), (int) Math.floor(v.z)); }
        public Block getBlockAt(final int x, final int y, final int z) { final net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(x, y, z); return new Block(mc.level.getBlockState(p), p); }
        public String getDimension() { return mc.level == null ? "" : mc.level.dimension().identifier().getPath(); }
    }

    public final class Keybinds {
        public boolean isKeyDown(final int key) { return org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().handle(), glfw(key)) == 1; }
        public boolean isMouseDown(final int button) { return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(), button) == 1; }
        public int getKeycode(final String key) {
            final String k = key.toUpperCase(Locale.ROOT);
            if (k.length() == 1) return lwjgl(k.charAt(0));
            try { return lwjgl(org.lwjgl.glfw.GLFW.class.getField("GLFW_KEY_" + k).getInt(null)); } catch (final Exception e) { return 0; }
        }
        public int getKeyIndex(final String key) { return getKeycode(key); }
        net.minecraft.client.KeyMapping map(final String key) {
            return switch (key.toLowerCase(Locale.ROOT)) {
                case "forward" -> mc.options.keyUp;
                case "back" -> mc.options.keyDown;
                case "left" -> mc.options.keyLeft;
                case "right" -> mc.options.keyRight;
                case "jump" -> mc.options.keyJump;
                case "sneak" -> mc.options.keyShift;
                case "sprint" -> mc.options.keySprint;
                case "use" -> mc.options.keyUse;
                case "attack" -> mc.options.keyAttack;
                case "drop" -> mc.options.keyDrop;
                default -> null;
            };
        }
        public boolean isPressed(final String key) { final net.minecraft.client.KeyMapping m = map(key); return m != null && m.isDown(); }
        public void setPressed(final String key, final boolean b) { final net.minecraft.client.KeyMapping m = map(key); if (m != null) m.setDown(b); }
        public int[] getMousePosition() { return new int[]{(int) (mc.mouseHandler.xpos() / mc.getWindow().getGuiScale()), (int) (mc.mouseHandler.ypos() / mc.getWindow().getGuiScale())}; }
        public void leftClick() { net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getDefaultKey()); }
        public void rightClick() { net.minecraft.client.KeyMapping.click(mc.options.keyUse.getDefaultKey()); }
    }

    public final class Util {
        public final String colorSymbol = "§";
        public String color(final String s) { return s.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1"); }
        public String strip(final String s) { return s.replaceAll("[§&][0-9a-fk-orA-FK-OR]", ""); }
        public double round(final double v, final int d) { final double p = Math.pow(10, d); return Math.round(v * p) / p; }
        public int randomInt(final int min, final int max) { return min + (int) (Math.random() * (max - min + 1)); }
        public double randomDouble(final double min, final double max) { return min + Math.random() * (max - min); }
    }

    public final class Inventory {
        public int getSlot() { return mc.player.getInventory().getSelectedSlot(); }
        public void setSlot(final int slot) { mc.player.getInventory().setSelectedSlot(slot); }
        public int getSize() { return mc.player.getInventory().getContainerSize(); }
        public ItemStack getStackInSlot(final int slot) { return ItemStack.of(mc.player.getInventory().getItem(slot)); }
        public void open() { mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
        public String getContainer() { return mc.gui.screen() == null ? "" : mc.gui.screen().getClass().getSimpleName(); }
        public String getChest() { return mc.gui.screen() == null ? "" : mc.gui.screen().getTitle().getString(); }
        public int getChestSize() { return mc.player.containerMenu == null ? 0 : mc.player.containerMenu.slots.size() - 36; }
        public ItemStack getStackInChestSlot(final int slot) { return ItemStack.of(mc.player.containerMenu.getSlot(slot).getItem()); }
        public void click(final int slot, final int button, final int mode) {
            mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, button, net.minecraft.world.inventory.ContainerInput.values()[mode], mc.player);
        }
    }
}
