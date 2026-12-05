import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.BindSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.subscriber.Subscribe;

import java.util.*;
import java.awt.Color;

import static wtf.opal.client.Constants.mc;

public final class RavenBasketball extends Extension {

    final String scriptName = "Basketball";
    final Modules modules = new Modules();
    final Client client = new Client();
    final Render render = new Render();
    final World world = new World();
    final Keybinds keybinds = new Keybinds();
    final Util util = new Util();
    final Inventory inventory = new Inventory();
    final Gl gl = new Gl();
    final Config config = new Config();

    final String CHANNEL = "BBALL";
    final int BALL_POS = 0, BALL_PREV_POS = 1, BALL_VELOCITY = 2, BALL_THROWER = 3, BALL_SHOT_ORIGIN = 4, BALL_LAST_ACTION = 5, BALL_TOUCHED_RIM = 6, BALL_LIVE = 7, BALL_REST_TICKS = 8, BALL_SPIN = 9, BALL_TRAIL = 10, BALL_SCORED = 11, BALL_COLOR = 12, BALL_ID = 13, BALL_HOLDER = 14, BALL_DRIBBLING = 15, BALL_DRIBBLE_START = 16, BALL_DRIBBLE_BOUNCE = 17, BALL_OUT_TICKS = 18, BALL_REVISION = 19, BALL_REVISION_OWNER = 20;
    final int BALL_FIELDS = 21;
    final int HOOP_RIM = 0, HOOP_YAW = 1, HOOP_FLOOR_Y = 2, HOOP_SIDE = 3;
    final int HOOP_FIELDS = 4;
    final int COLOR_BY_NAME = -1, COLOR_RAINBOW = -2;
    final int MAX_BALLS = 16;
    final long BALL_LIFETIME_COURT_MS = 12000L;
    final long BALL_LIFETIME_FREE_MS = 5000L;
    final int MAX_REST_TICKS = 30;
    final long SHOT_COOLDOWN_MS = 500L;
    final long CHAT_INTERVAL_MS = 1200L;
    final long CHAT_INTERVAL_PRIORITY_MS = 250L;
    final int CHARGE_TICKS = 20;
    final double RIM_RADIUS = 0.55;
    final double AIR_DRAG = 0.992;
    final int RING_SEGMENTS = 24;
    final double GRAVITY = 0.06;
    final double BOUNCE_FACTOR = 0.90;
    final double BACKBOARD_HALF_THICKNESS = 0.06;
    final long DRIBBLE_PERIOD_MS = 460L;
    final double DRIBBLE_HEIGHT = 0.55;
    final double COURT_HALF_WIDTH_FT = 25.00;
    final double COURT_HALF_LENGTH_FT = 47.00;
    final double HOOP_FROM_BASELINE_FT = 5.25;
    final double LANE_HALF_WIDTH_FT = 8.00;
    final double FREE_THROW_LINE_FT = 19.00;
    final double FREE_THROW_CIRCLE_FT = 6.00;
    final double THREE_POINT_RADIUS_FT = 23.75;
    final double THREE_POINT_CORNER_X_FT = 22.00;
    final double THREE_POINT_CORNER_LENGTH_FT = 14.00;
    final double CENTER_CIRCLE_FT = 6.00;
    final double RESTRICTED_AREA_FT = 4.00;
    final double BACKBOARD_OFFSET = RIM_RADIUS + 0.15;
    final double BACKBOARD_HALF_WIDTH = 0.9, BACKBOARD_HALF_HEIGHT = 0.6, BACKBOARD_CENTER_HEIGHT = 0.55;
    final double HOLD_FORWARD = 0.85;
    final double FREE_MODE_THREE_RADIUS = 12.0;
    final double HOLD_SIDE_OFFSET = 0.42;
    final double SOUND_RANGE = 40.0;
    final int TRAIL_LENGTH = 18;
    final double PUNCH_POWER = 0.45;
    final double PUNCH_LIFT = 0.08;
    final double PUNCH_RANGE = 3.0;
    final double GRAB_RANGE = 1.8;
    int[] PLAYER_COLORS = { 0xFFFF8C1A, 0xFF33CCFF, 0xFF66FF66, 0xFFFF66CC, 0xFFFFE044, 0xFFAA66FF };
    final int RIM_COLOR = 0xFFFF4422;
    final int NET_COLOR = 0xCCF0F0F0;
    final int BOARD_LINE_COLOR = 0xFFFFFFFF;
    final int THREE_RING_COLOR = 0x88FFDD55;
    String[] KEY_NAMES = { "Shoot", "Grab / Summon", "Place" };
    String[] keyLabels = { "V", "G", "P" };
    boolean[] keyLabelLearned = { false, false, false };
    boolean[] keyWasDown = new boolean[3];
    final int KEY_SHOOT = 0, KEY_GRAB = 1, KEY_PLACE = 2;
    HashSet<String> PASSABLE_BLOCKS = new HashSet<>(Arrays.asList( "air", "water", "flowing_water", "lava", "flowing_lava", "tallgrass", "deadbush", "yellow_flower", "red_flower", "double_plant", "sapling", "torch", "redstone_torch", "unlit_redstone_torch", "ladder", "vine", "wheat", "carrots", "potatoes", "reeds", "web", "fire", "snow_layer", "rail", "golden_rail", "detector_rail", "activator_rail", "waterlily", "brown_mushroom", "red_mushroom", "lever", "stone_button", "wooden_button", "tripwire", "tripwire_hook", "portal", "redstone_wire", "sign", "wall_sign", "standing_sign", "banner", "wall_banner", "item_frame" ));
    List<Object[]> balls = new ArrayList<>();
    List<Object[]> hoops = new ArrayList<>();
    List<Object[]> popups = new ArrayList<>();
    List<String> chatQueue = new ArrayList<>();
    Map<String, Integer> scores = new HashMap<>();
    int courtMode = 0;
    double courtX = 0, courtY = 0, courtZ = 0;
    int courtFacing = 0;
    double courtWidth = 15.0, courtLength = 29.0;
    double rimHeightSetting = 3.05;
    String courtOwner = "";
    double shotCharge = 0;
    boolean charging = false;
    long lastShotTime = 0;
    long lastChatTime = 0;
    long lastScoreTime = 0;
    int lastScoreColor = 0;
    int swishCount = 0;
    int ballCounter = 0;
    double animationTime = 0;
    boolean leftWasDown = false;
    int lastLocalScoreBallId = -1;
    long lastLocalScoreTime = 0;
    final long SCORE_DEDUP_MS = 3000L;
    Map<String, Object[]> playerSnapshots = new HashMap<>();
    final int SNAP_PREV_POS = 0, SNAP_POS = 1, SNAP_PREV_YAW = 2, SNAP_YAW = 3, SNAP_PREV_PITCH = 4, SNAP_PITCH = 5, SNAP_PREV_EYE = 6, SNAP_EYE = 7;
    final int SNAP_FIELDS = 8;
    int layoutWidth = -1, layoutHeight = -1;
    float chargeBarLeft, chargeBarTop, chargeBarRight, chargeBarBottom;
    double hudOffsetX = 0, hudOffsetY = 0;
    boolean hudDragging = false;
    float hudGrabX = 0, hudGrabY = 0;
    boolean hudEditWasOn = false;

    void raven_onLoad() {
        modules.registerDescription("Holographic Basketball");
        modules.registerMode("Court", ModeCourt.values()[Math.max(0, Math.min(ModeCourt.values().length - 1, (int) (1)))]);
        modules.registerGroup("Settings");
        modules.registerButton("Settings", "Multiplayer", true);
        modules.registerSlider("Settings", "Court Size", " blocks", 15.0, 8.0, 50.0, 0.5);
        modules.registerSlider("Settings", "Rim Height", " blocks", 3.05, 1.50, 8.00, 0.05);
        modules.registerSlider("Settings", "Throw Power", "", 1.00, 0.50, 2.00, 0.05);
        modules.registerSlider("Settings", "Ball Size", "", 0.35, 0.15, 0.80, 0.05);
        modules.registerMode("Hold Side", ModeHoldSide.values()[Math.max(0, Math.min(ModeHoldSide.values().length - 1, (int) (0)))]);
        modules.registerColor("Settings", "Ball Color", 255, 140, 26);
        modules.registerGroup("Display");
        modules.registerButton("Display", "Show Billboard", true);
        modules.registerSlider("Display", "Board Height", " blocks", 3.0, 1.0, 12.0, 0.5);
        modules.registerButton("Display", "Edit HUD", false);
        modules.registerButton("Display", "Sounds", true);
        modules.registerGroup("Keybinds");
        modules.registerKey("Keybinds", "Shoot", 47);
        modules.registerKey("Keybinds", "Grab / Summon", 34);
        modules.registerKey("Keybinds", "Place", 25);
        loadSavedState();
        loadHudOffset();
    }

    void raven_onEnable() {
        client.print("&6[Basketball] &fLoaded. &7Grab &fto pick up and dribble, &7Shoot &fto set and fire, &7left-click &fto punch.");
        client.print("&6[Basketball] &7Press &f" + keyLabel(KEY_PLACE) + " &7to place the court or hoop. Placing again overwrites it.");
        if (!hoops.isEmpty() && courtMode == 0) {
            client.print("&6[Basketball] &7Hoop restored at " + formatBlockPos((Vec3) hoops.get(0)[HOOP_RIM]));
        }
    }

    void raven_onDisable() {
        if (courtMode != 0 && isMe(courtOwner)) queueChat("X");
        sendNextChat();
        balls.clear();
        playerSnapshots.clear();
        popups.clear();
        chatQueue.clear();
        shotCharge = 0;
        charging = false;
        lastScoreTime = 0;
        courtMode = 0;
        lastLocalScoreBallId = -1;
    }

    boolean isBindHeld(int keyIndex) {
        if (!client.getScreen().isEmpty()) return false;
        return modules.getKeyPressed(scriptName, KEY_NAMES[keyIndex]);
    }

    boolean wasBindPressed(int keyIndex) {
        boolean down = isBindHeld(keyIndex);
        boolean pressed = down && !keyWasDown[keyIndex];
        keyWasDown[keyIndex] = down;
        return pressed;
    }

    void raven_onKey(String keyName, int keyCode, boolean state, boolean inGui) {
        if (!state || keyName == null || keyName.equals("")) return;
        for (int i = 0; i < KEY_NAMES.length; i++) {
            if (modules.getKeyPressed(scriptName, KEY_NAMES[i])) {
                keyLabels[i] = keyName.toUpperCase();
                keyLabelLearned[i] = true;
            }
        }
    }

    String keyLabel(int keyIndex) {
        return keyLabelLearned[keyIndex] ? keyLabels[keyIndex] : KEY_NAMES[keyIndex];
    }

    double holdSide() {
        return ((int) modules.getSlider(scriptName, "Hold Side")) == 1 ? 1.0 : -1.0;
    }

    int courtSetting() {
        return (int) modules.getSlider(scriptName, "Court");
    }

    void clearCourtIfDisabled() {
        if (courtSetting() == 0 && courtMode != 0) {
            courtMode = 0;
            hoops.clear();
            courtOwner = "";
            config.set("bball_court", "");
            loadHoop();
        }
    }

    boolean multiplayerEnabled() {
        return modules.getButton(scriptName, "Multiplayer");
    }

    double widthScale() {
        return courtWidth / (COURT_HALF_WIDTH_FT * 2.0);
    }

    double lengthScale() {
        return courtLength / (COURT_HALF_LENGTH_FT * 2.0);
    }

    double forwardX() {
        int quadrant = courtFacing & 3;
        return quadrant == 1 ? -1 : quadrant == 3 ? 1 : 0;
    }

    double forwardZ() {
        int quadrant = courtFacing & 3;
        return quadrant == 0 ? 1 : quadrant == 2 ? -1 : 0;
    }

    double rightX() {
        return -forwardZ();
    }

    double rightZ() {
        return forwardX();
    }

    Vec3 courtToWorld(double across, double along, double height) {
        double scaledAcross = across * widthScale(), scaledAlong = along * lengthScale();
        return new Vec3(courtX + rightX() * scaledAcross + forwardX() * scaledAlong, courtY + height, courtZ + rightZ() * scaledAcross + forwardZ() * scaledAlong);
    }

    double[] worldToCourt(double worldX, double worldZ) {
        double dx = worldX - courtX, dz = worldZ - courtZ;
        double localAcross = dx * rightX() + dz * rightZ();
        double localAlong = dx * forwardX() + dz * forwardZ();
        return new double[] { localAcross / widthScale(), localAlong / lengthScale() };
    }

    double courtMinAlong() {
        return courtMode == 1 ? 0.0 : -COURT_HALF_LENGTH_FT;
    }

    int facingFromYaw(float yaw) {
        int quadrant = (int) Math.round(((yaw % 360f) + 360f) % 360f / 90.0) % 4;
        return quadrant;
    }

    void handlePlaceKey() {
        if (courtSetting() == 0) placeHoop();
        else spawnCourt();
    }

    void spawnCourt() {
        Entity player = client.getPlayer();
        if (player == null) return;
        courtWidth = modules.getSlider(scriptName, "Court Size");
        courtLength = courtWidth * 2.0;
        rimHeightSetting = modules.getSlider(scriptName, "Rim Height");
        courtMode = courtSetting();
        courtFacing = facingFromYaw(player.getYaw());
        Vec3 pos = player.getPosition();
        courtX = Math.floor(pos.x) + 0.5;
        courtY = Math.floor(pos.y);
        courtZ = Math.floor(pos.z) + 0.5;
        courtOwner = myName();
        rebuildCourtHoops();
        saveCourt();
        queueChat("C " + courtMode + " " + format(courtX) + " " + format(courtY) + " " + format(courtZ) + " " + courtFacing + " " + format(courtWidth) + " " + format(courtLength) + " " + format(rimHeightSetting));
        double displayLength = courtMode == 1 ? courtLength / 2.0 : courtLength;
        client.print("&6[Basketball] &aCourt spawned &7- " + util.round(courtWidth, 1) + " x " + util.round(displayLength, 1) + " blocks, rim at " + util.round(rimHeightSetting, 2) + ".");
        playSoundAt("random.orb", 0.9f, 1.4f, new Vec3(courtX, courtY + 1.0, courtZ));
    }

    void rebuildCourtHoops() {
        hoops.clear();
        if (courtMode == 0) return;
        addCourtHoop(COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT, courtFacing * 90.0f, 1);
        if (courtMode == 2) {
            addCourtHoop(-(COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT), courtFacing * 90.0f + 180.0f, -1);
        }
    }

    void addCourtHoop(double along, float yaw, int side) {
        Vec3 base = courtToWorld(0, along, 0);
        Object[] hoop = new Object[HOOP_FIELDS];
        hoop[HOOP_RIM] = new Vec3(base.x, courtY + rimHeightSetting, base.z);
        hoop[HOOP_YAW] = yaw;
        hoop[HOOP_FLOOR_Y] = courtY;
        hoop[HOOP_SIDE] = side;
        hoops.add(hoop);
    }

    boolean isThreePointer(double across, double along, int side) {
        if (side == 0 || courtMode == 0) return false;
        double hoopAlong = (COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT) * side;
        if (along * side >= COURT_HALF_LENGTH_FT - THREE_POINT_CORNER_LENGTH_FT) return Math.abs(across) >= THREE_POINT_CORNER_X_FT;
        double dx = across, dz = along - hoopAlong;
        return Math.sqrt(dx * dx + dz * dz) >= THREE_POINT_RADIUS_FT;
    }

    boolean isInsideCourt(double across, double along) {
        if (Math.abs(across) > COURT_HALF_WIDTH_FT) return false;
        return along <= COURT_HALF_LENGTH_FT && along >= courtMinAlong();
    }

    void saveCourt() {
        if (courtMode == 0) {
            config.set("bball_court", "");
            return;
        }
        config.set("bball_court", courtMode + "," + format(courtX) + "," + format(courtY) + "," + format(courtZ) + "," + courtFacing + "," + format(courtWidth) + "," + format(courtLength) + "," + format(rimHeightSetting));
    }

    void loadCourt() {
        String data = config.get("bball_court");
        if (data == null || data.isEmpty()) return;
        try {
            String[] parts = data.split(",");
            if (parts.length < 8) return;
            courtMode = Integer.parseInt(parts[0]);
            courtX = Double.parseDouble(parts[1]);
            courtY = Double.parseDouble(parts[2]);
            courtZ = Double.parseDouble(parts[3]);
            courtFacing = Integer.parseInt(parts[4]);
            courtWidth = Double.parseDouble(parts[5]);
            courtLength = Double.parseDouble(parts[6]);
            rimHeightSetting = Double.parseDouble(parts[7]);
            rebuildCourtHoops();
        } catch (Exception e) {
            courtMode = 0;
        }
    }

    void placeHoop() {
        Object[] hit = client.raycastBlock(6.0);
        if (hit == null) {
            client.print("&6[Basketball] &cLook at a block within 6 blocks to place a hoop.");
            return;
        }
        Vec3 blockPos = (Vec3) hit[0];
        Entity player = client.getPlayer();
        if (player == null) return;
        double rimHeight = modules.getSlider(scriptName, "Rim Height");
        Vec3 rimPos = new Vec3(Math.floor(blockPos.x) + 0.5, Math.floor(blockPos.y) + 1.0 + rimHeight, Math.floor(blockPos.z) + 0.5);
        hoops.clear();
        Object[] hoop = new Object[HOOP_FIELDS];
        hoop[HOOP_RIM] = rimPos;
        hoop[HOOP_YAW] = player.getYaw();
        hoop[HOOP_FLOOR_Y] = Math.floor(blockPos.y) + 1.0;
        hoop[HOOP_SIDE] = 0;
        hoops.add(hoop);
        saveHoop();
        queueChat("H " + format(rimPos.x) + " " + format(rimPos.y) + " " + format(rimPos.z) + " " + format(player.getYaw()) + " " + format((Double) hoop[HOOP_FLOOR_Y]));
        client.print("&6[Basketball] &aHoop placed at " + formatBlockPos(rimPos));
        playSoundAt("random.orb", 0.8f, 1.6f, rimPos);
    }

    void saveHoop() {
        if (hoops.isEmpty()) return;
        Object[] hoop = hoops.get(0);
        Vec3 pos = (Vec3) hoop[HOOP_RIM];
        config.set("bball_hoop", format(pos.x) + "," + format(pos.y) + "," + format(pos.z) + "," + format((Float) hoop[HOOP_YAW]) + "," + format((Double) hoop[HOOP_FLOOR_Y]));
    }

    void loadSavedState() {
        loadCourt();
        if (courtMode != 0) return;
        loadHoop();
    }

    void loadHoop() {
        String data = config.get("bball_hoop");
        if (data == null || data.isEmpty()) return;
        try {
            String[] parts = data.split(",");
            if (parts.length < 5) return;
            Object[] hoop = new Object[HOOP_FIELDS];
            hoop[HOOP_RIM] = new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
            hoop[HOOP_YAW] = Float.parseFloat(parts[3]);
            hoop[HOOP_FLOOR_Y] = Double.parseDouble(parts[4]);
            hoop[HOOP_SIDE] = 0;
            hoops.clear();
            hoops.add(hoop);
        } catch (Exception e) {
            hoops.clear();
        }
    }

    void raven_onPreUpdate() {
        if (!world.exists()) return;
        animationTime += 0.05;
        clearCourtIfDisabled();
        flushChat();
        updateSnapshots();
        handleKeys();
        handleShootKey();
        enforceSingleBall();
        tickBalls();
        flushChat();
    }

    void handleKeys() {
        handlePunch();
        if (wasBindPressed(KEY_GRAB)) handleGrab();
        if (wasBindPressed(KEY_PLACE)) handlePlaceKey();
    }

    void handlePunch() {
        boolean down = !client.getScreen().isEmpty() ? false : keybinds.isMouseDown(0);
        boolean clicked = down && !leftWasDown;
        leftWasDown = down;
        if (!clicked || balls.isEmpty()) return;
        Entity player = client.getPlayer();
        if (player == null) return;
        Vec3 eye = player.getPosition().translate(0, player.getEyeHeight(), 0);
        Vec3 look = lookVector(player);
        Object[] ball = findPunchTarget(eye, look);
        if (ball == null) return;
        Vec3 point = ball[BALL_HOLDER] != null ? heldBallPosition(ball, 1.0f) : (Vec3) ball[BALL_POS];
        double punchPower = PUNCH_POWER * modules.getSlider(scriptName, "Throw Power");
        ball[BALL_HOLDER] = null;
        ball[BALL_DRIBBLING] = Boolean.FALSE;
        ball[BALL_POS] = point;
        ball[BALL_PREV_POS] = point;
        ball[BALL_SHOT_ORIGIN] = point;
        ball[BALL_VELOCITY] = new Vec3(look.x * punchPower, look.y * punchPower + PUNCH_LIFT, look.z * punchPower);
        ball[BALL_THROWER] = myName();
        ball[BALL_LIVE] = Boolean.TRUE;
        ball[BALL_LAST_ACTION] = client.time();
        ball[BALL_SCORED] = Boolean.FALSE;
        ball[BALL_TOUCHED_RIM] = Boolean.FALSE;
        ball[BALL_REST_TICKS] = 0;
        ball[BALL_OUT_TICKS] = 0;
        ((List<Vec3>) ball[BALL_TRAIL]).clear();
        lastLocalScoreBallId = (Integer) ball[BALL_ID];
        lastLocalScoreTime = client.time();
        bumpRevision(ball);
        broadcastBall(ball);
        playSoundAt("random.pop", 1.0f, 0.85f, point);
    }

    boolean isTouchingPlayer(Entity player, String targetName) {
        Entity other = findPlayer(targetName);
        if (other == null || player == null) return false;
        Vec3 myPos = player.getPosition(), otherPos = other.getPosition();
        double dx = myPos.x - otherPos.x, dz = myPos.z - otherPos.z;
        double combinedRadius = player.getWidth() / 2.0 + other.getWidth() / 2.0;
        if (dx * dx + dz * dz > combinedRadius * combinedRadius) return false;
        return myPos.y < otherPos.y + other.getHeight() && otherPos.y < myPos.y + player.getHeight();
    }

    Object[] findPunchTarget(Vec3 eye, Vec3 look) {
        Entity player = client.getPlayer();
        Object[] best = null;
        double bestDistSq = PUNCH_RANGE * PUNCH_RANGE;
        for (Object[] ball : balls) {
            if (isMe((String) ball[BALL_HOLDER])) continue;
            boolean hasHolder = ball[BALL_HOLDER] != null;
            boolean touching = hasHolder && isTouchingPlayer(player, (String) ball[BALL_HOLDER]);
            if (hasHolder && !touching) continue;
            Vec3 pos = hasHolder ? heldBallPosition(ball, 1.0f) : (Vec3) ball[BALL_POS];
            double dx = pos.x - eye.x, dy = pos.y - eye.y, dz = pos.z - eye.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > bestDistSq) continue;
            if (!touching) {
                double dist = Math.sqrt(distSq);
                if (dist > 0.0001 && (dx * look.x + dy * look.y + dz * look.z) / dist < 0.35) continue;
            }
            bestDistSq = distSq;
            best = ball;
        }
        return best;
    }

    Object[] findMyBall() {
        String me = myName();
        for (Object[] ball : balls) {
            if (me.equals(ball[BALL_HOLDER])) return ball;
        }
        return null;
    }

    Object[] findBallById(int id) {
        for (Object[] ball : balls) {
            if (((Integer) ball[BALL_ID]).intValue() == id) return ball;
        }
        return null;
    }

    Object[] findNearestLooseBall(double range) {
        Entity player = client.getPlayer();
        if (player == null) return null;
        Vec3 eye = player.getPosition().translate(0, player.getEyeHeight(), 0);
        Object[] best = null;
        double bestDistSq = range * range;
        for (Object[] ball : balls) {
            if (ball[BALL_HOLDER] != null) continue;
            Vec3 pos = (Vec3) ball[BALL_POS];
            double dx = pos.x - eye.x, dy = pos.y - eye.y, dz = pos.z - eye.z;
            double dist = dx * dx + dy * dy + dz * dz;
            if (dist < bestDistSq) {
                bestDistSq = dist;
                best = ball;
            }
        }
        return best;
    }

    void handleGrab() {
        if (!world.exists()) return;
        Object[] held = findMyBall();
        if (held != null) {
            releaseBall(held, new Vec3(0, -0.02, 0), false);
            return;
        }
        Object[] ball = findNearestLooseBall(GRAB_RANGE);
        if (ball == null) {
            if (!canSummonBall()) {
                printBallLocation();
                return;
            }
            ball = summonBall();
            if (ball == null) return;
        }
        attachBall(ball, myName());
        clearScoreDedup((Integer) ball[BALL_ID]);
        bumpRevision(ball);
        queueChat("G " + ball[BALL_ID] + " " + encodeColor((Integer) ball[BALL_COLOR]) + " " + ball[BALL_REVISION], true);
        playSoundAt("random.pop", 0.7f, 1.4f, (Vec3) ball[BALL_POS]);
    }

    boolean canSummonBall() {
        return courtMode == 0 || balls.isEmpty();
    }

    void printBallLocation() {
        if (balls.isEmpty()) return;
        Object[] ball = balls.get(0);
        if (ball[BALL_HOLDER] != null) {
            client.print("&6[Basketball] &c" + ball[BALL_HOLDER] + " &7has the ball.");
        } else {
            client.print("&6[Basketball] &7The ball is loose at &f" + formatBlockPos((Vec3) ball[BALL_POS]) + "&7.");
        }
    }

    void removeOtherBalls(Object[] keep) {
        if (!multiplayerEnabled() || courtMode == 0) return;
        Iterator<Object[]> it = balls.iterator();
        while (it.hasNext()) {
            if (it.next() != keep) it.remove();
        }
    }

    void enforceSingleBall() {
        if (!multiplayerEnabled() || courtMode == 0 || balls.size() <= 1) return;
        Object[] keep = null;
        for (Object[] ball : balls) {
            if (keep == null) {
                keep = ball;
                continue;
            }
            boolean hasHolder = ball[BALL_HOLDER] != null, keepHasHolder = keep[BALL_HOLDER] != null;
            if (hasHolder != keepHasHolder) {
                if (hasHolder) keep = ball;
                continue;
            }
            if ((Integer) ball[BALL_ID] < (Integer) keep[BALL_ID]) keep = ball;
        }
        removeOtherBalls(keep);
        if (findMyBall() == null && charging) {
            charging = false;
            shotCharge = 0;
        }
    }

    Object[] summonBall() {
        Entity player = client.getPlayer();
        if (player == null) return null;
        Vec3 eye = player.getPosition().translate(0, player.getEyeHeight(), 0);
        return createBall(nextBallId(), myName(), eye, new Vec3(0, 0, 0), true, ballColorSetting());
    }

    void attachBall(Object[] ball, String holderName) {
        takeFromOtherHolders(holderName, ball);
        ball[BALL_HOLDER] = holderName;
        ball[BALL_THROWER] = holderName;
        ball[BALL_LIVE] = isMe(holderName);
        ball[BALL_VELOCITY] = new Vec3(0, 0, 0);
        ball[BALL_REST_TICKS] = 0;
        ball[BALL_SCORED] = Boolean.FALSE;
        ball[BALL_TOUCHED_RIM] = Boolean.FALSE;
        ball[BALL_LAST_ACTION] = client.time();
        ball[BALL_DRIBBLING] = Boolean.TRUE;
        ball[BALL_DRIBBLE_START] = client.time();
        ball[BALL_DRIBBLE_BOUNCE] = -1;
        ball[BALL_OUT_TICKS] = 0;
        ((List<Vec3>) ball[BALL_TRAIL]).clear();
    }

    void takeFromOtherHolders(String holderName, Object[] keep) {
        if (holderName == null) return;
        for (Object[] other : balls) {
            if (other == keep || !holderName.equals(other[BALL_HOLDER])) continue;
            Vec3 point = heldBallPosition(other, 1.0f);
            other[BALL_HOLDER] = null;
            other[BALL_DRIBBLING] = Boolean.FALSE;
            other[BALL_POS] = point;
            other[BALL_PREV_POS] = point;
            other[BALL_VELOCITY] = new Vec3(0, -0.02, 0);
            other[BALL_LAST_ACTION] = client.time();
            other[BALL_SCORED] = Boolean.TRUE;
            other[BALL_REST_TICKS] = 0;
        }
    }

    void handleShootKey() {
        boolean down = isBindHeld(KEY_SHOOT);
        Object[] held = findMyBall();
        if (down) {
            if (!charging && held != null && ((Boolean) held[BALL_DRIBBLING]).booleanValue()) {
                setDribbling(held, false);
                playSoundAt("random.pop", 0.5f, 1.5f, (Vec3) held[BALL_POS]);
            }
            charging = true;
            shotCharge = Math.min(1.0, shotCharge + 1.0 / CHARGE_TICKS);
        } else if (charging) {
            charging = false;
            boolean canShoot = shotCharge > 0.08 && client.time() - lastShotTime > SHOT_COOLDOWN_MS;
            if (canShoot) shoot(shotCharge);
            if (!canShoot && held != null) setDribbling(held, true);
            shotCharge = 0;
        }
    }

    void setDribbling(Object[] ball, boolean dribbling) {
        if (((Boolean) ball[BALL_DRIBBLING]).booleanValue() == dribbling) return;
        ball[BALL_DRIBBLING] = dribbling;
        ball[BALL_DRIBBLE_START] = client.time();
        ball[BALL_DRIBBLE_BOUNCE] = -1;
        queueChat("D " + ball[BALL_ID] + " " + (dribbling ? 1 : 0));
    }

    void shoot(double charge) {
        Entity player = client.getPlayer();
        if (player == null) return;
        lastShotTime = client.time();
        Vec3 look = lookVector(player);
        double power = (0.30 + 0.65 * charge) * modules.getSlider(scriptName, "Throw Power");
        Vec3 velocity = new Vec3(look.x * power, look.y * power, look.z * power);
        Object[] ball = findMyBall();
        if (ball == null) {
            if (!canSummonBall()) return;
            Vec3 eye = player.getPosition().translate(0, player.getEyeHeight(), 0);
            Vec3 spawnPos = holdPosition(eye, look);
            ball = createBall(nextBallId(), player.getName(), spawnPos, velocity, true, ballColorSetting());
            bumpRevision(ball);
            broadcastBall(ball);
        } else {
            releaseBall(ball, velocity, true);
        }
        playSoundAt("random.bow", 0.9f, 1.1f + (float) charge * 0.4f, (Vec3) ball[BALL_POS]);
    }

    void releaseBall(Object[] ball, Vec3 velocity, boolean thrown) {
        ball[BALL_DRIBBLING] = Boolean.FALSE;
        Vec3 point = heldBallPosition(ball, 1.0f);
        ball[BALL_HOLDER] = null;
        ball[BALL_POS] = point;
        ball[BALL_PREV_POS] = point;
        ball[BALL_SHOT_ORIGIN] = point;
        ball[BALL_VELOCITY] = velocity;
        ball[BALL_LAST_ACTION] = client.time();
        ball[BALL_SCORED] = thrown ? Boolean.FALSE : Boolean.TRUE;
        ball[BALL_TOUCHED_RIM] = Boolean.FALSE;
        ball[BALL_LIVE] = Boolean.TRUE;
        ball[BALL_OUT_TICKS] = 0;
        bumpRevision(ball);
        broadcastBall(ball);
    }

    int bumpRevision(Object[] ball) {
        int revision = (Integer) ball[BALL_REVISION] + 1;
        ball[BALL_REVISION] = revision;
        ball[BALL_REVISION_OWNER] = myName();
        return revision;
    }

    boolean acceptRevision(Object[] ball, int revision, String sender) {
        int currentRevision = (Integer) ball[BALL_REVISION];
        String currentOwner = (String) ball[BALL_REVISION_OWNER];
        if (revision > currentRevision) {
            ball[BALL_REVISION] = revision;
            ball[BALL_REVISION_OWNER] = sender;
            return true;
        }
        if (revision < currentRevision) return false;
        if (sender.equals(currentOwner)) return false;
        if (sender.compareTo(currentOwner) < 0) {
            ball[BALL_REVISION_OWNER] = sender;
            return true;
        }
        return false;
    }

    void broadcastBall(Object[] ball) {
        Vec3 pos = (Vec3) ball[BALL_POS];
        Vec3 vel = (Vec3) ball[BALL_VELOCITY];
        queueChat("R " + ball[BALL_ID] + " " + format(pos.x) + " " + format(pos.y) + " " + format(pos.z) + " " + format(vel.x) + " " + format(vel.y) + " " + format(vel.z) + " " + encodeColor((Integer) ball[BALL_COLOR]) + " " + ball[BALL_REVISION] + " @" + client.time(), true);
    }

    Vec3 lookVector(Entity entity) {
        double yawRad = Math.toRadians(entity.getYaw());
        double pitchRad = Math.toRadians(entity.getPitch());
        return new Vec3(-Math.sin(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad), Math.cos(yawRad) * Math.cos(pitchRad));
    }

    Entity findPlayer(String name) {
        if (name == null) return null;
        Entity player = client.getPlayer();
        if (player != null && name.equals(player.getName())) return player;
        List<Entity> players = world.getPlayerEntities();
        if (players == null) return null;
        for (Entity entity : players) {
            if (entity != null && !entity.isDead() && name.equals(entity.getName())) return entity;
        }
        return null;
    }

    void updateSnapshots() {
        HashSet<String> seen = new HashSet<>();
        for (Object[] ball : balls) {
            String name = (String) ball[BALL_HOLDER];
            if (name == null) continue;
            seen.add(name);
            Entity entity = findPlayer(name);
            if (entity == null) continue;
            Object[] snapshot = playerSnapshots.get(name);
            if (snapshot == null) {
                snapshot = new Object[SNAP_FIELDS];
                snapshot[SNAP_PREV_POS] = entity.getPosition();
                snapshot[SNAP_PREV_YAW] = entity.getYaw();
                snapshot[SNAP_PREV_PITCH] = entity.getPitch();
                snapshot[SNAP_PREV_EYE] = (double) entity.getEyeHeight();
                playerSnapshots.put(name, snapshot);
            } else {
                snapshot[SNAP_PREV_POS] = snapshot[SNAP_POS];
                snapshot[SNAP_PREV_YAW] = snapshot[SNAP_YAW];
                snapshot[SNAP_PREV_PITCH] = snapshot[SNAP_PITCH];
                snapshot[SNAP_PREV_EYE] = snapshot[SNAP_EYE];
            }
            snapshot[SNAP_POS] = entity.getPosition();
            snapshot[SNAP_YAW] = entity.getYaw();
            snapshot[SNAP_PITCH] = entity.getPitch();
            snapshot[SNAP_EYE] = (double) entity.getEyeHeight();
        }
        Iterator<String> it = playerSnapshots.keySet().iterator();
        while (it.hasNext()) {
            if (!seen.contains(it.next())) it.remove();
        }
    }

    float lerpAngle(float from, float to, float t) {
        float delta = ((to - from) % 360f + 540f) % 360f - 180f;
        return from + delta * t;
    }

    Vec3 heldBallPosition(Object[] ball, float partialTicks) {
        Entity holder = findPlayer((String) ball[BALL_HOLDER]);
        if (holder == null) return (Vec3) ball[BALL_POS];
        double ballRadius = modules.getSlider(scriptName, "Ball Size");
        Vec3 pos = holder.getPosition();
        float yaw = holder.getYaw(), pitch = holder.getPitch();
        double eyeHeight = holder.getEyeHeight();
        Object[] snapshot = playerSnapshots.get((String) ball[BALL_HOLDER]);
        if (snapshot != null && snapshot[SNAP_POS] != null && snapshot[SNAP_PREV_POS] != null) {
            Vec3 prevPos = (Vec3) snapshot[SNAP_PREV_POS], currentPos = (Vec3) snapshot[SNAP_POS];
            pos = lerp(prevPos, currentPos, partialTicks);
            yaw = lerpAngle((Float) snapshot[SNAP_PREV_YAW], (Float) snapshot[SNAP_YAW], partialTicks);
            pitch = (Float) snapshot[SNAP_PREV_PITCH] + ((Float) snapshot[SNAP_PITCH] - (Float) snapshot[SNAP_PREV_PITCH]) * partialTicks;
            eyeHeight = (Double) snapshot[SNAP_PREV_EYE] + ((Double) snapshot[SNAP_EYE] - (Double) snapshot[SNAP_PREV_EYE]) * partialTicks;
        }
        double yawRad = Math.toRadians(yaw), pitchRad = Math.toRadians(pitch);
        Vec3 look = new Vec3(-Math.sin(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad), Math.cos(yawRad) * Math.cos(pitchRad));
        if (((Boolean) ball[BALL_DRIBBLING]).booleanValue()) {
            double dirX = look.x, dirZ = look.z;
            double dirLength = Math.sqrt(dirX * dirX + dirZ * dirZ);
            if (dirLength < 0.0001) {
                dirX = 0;
                dirZ = 1;
                dirLength = 1;
            }
            dirX /= dirLength;
            dirZ /= dirLength;
            double handSide = holdSide();
            double perpX = -dirZ * handSide, perpZ = dirX * handSide;
            double phase = dribblePhase(ball);
            double bounceHeight = DRIBBLE_HEIGHT * 4.0 * phase * (1.0 - phase);
            return new Vec3(pos.x + dirX * 0.62 + perpX * 0.34, pos.y + ballRadius + bounceHeight, pos.z + dirZ * 0.62 + perpZ * 0.34);
        }
        return holdPosition(new Vec3(pos.x, pos.y + eyeHeight, pos.z), look);
    }

    Vec3 holdPosition(Vec3 eye, Vec3 look) {
        double dirX = look.x, dirZ = look.z;
        double dirLength = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (dirLength < 0.0001) {
            dirX = 0;
            dirZ = 1;
            dirLength = 1;
        }
        dirX /= dirLength;
        dirZ /= dirLength;
        double handSide = holdSide();
        double perpX = -dirZ * handSide, perpZ = dirX * handSide;
        return new Vec3(eye.x + look.x * HOLD_FORWARD + perpX * HOLD_SIDE_OFFSET, eye.y + look.y * HOLD_FORWARD - 0.18, eye.z + look.z * HOLD_FORWARD + perpZ * HOLD_SIDE_OFFSET);
    }

    double dribblePhase(Object[] ball) {
        long elapsed = client.time() - ((Long) ball[BALL_DRIBBLE_START]).longValue();
        if (elapsed < 0) elapsed = 0;
        return (elapsed % DRIBBLE_PERIOD_MS) / (double) DRIBBLE_PERIOD_MS;
    }

    Object[] createBall(int id, String owner, Vec3 pos, Vec3 velocity, boolean live, int color) {
        if (balls.size() >= MAX_BALLS) evictBall();
        Object[] ball = new Object[BALL_FIELDS];
        ball[BALL_ID] = id;
        ball[BALL_COLOR] = color;
        ball[BALL_POS] = pos;
        ball[BALL_PREV_POS] = pos;
        ball[BALL_VELOCITY] = velocity;
        ball[BALL_THROWER] = owner;
        ball[BALL_SHOT_ORIGIN] = pos;
        ball[BALL_LAST_ACTION] = client.time();
        ball[BALL_TOUCHED_RIM] = Boolean.FALSE;
        ball[BALL_LIVE] = live;
        ball[BALL_REST_TICKS] = 0;
        ball[BALL_SPIN] = 0.0;
        ball[BALL_TRAIL] = new ArrayList<Vec3>();
        ball[BALL_SCORED] = Boolean.FALSE;
        ball[BALL_HOLDER] = null;
        ball[BALL_DRIBBLING] = Boolean.FALSE;
        ball[BALL_DRIBBLE_START] = client.time();
        ball[BALL_DRIBBLE_BOUNCE] = -1;
        ball[BALL_OUT_TICKS] = 0;
        ball[BALL_REVISION] = 0;
        ball[BALL_REVISION_OWNER] = owner;
        balls.add(ball);
        return ball;
    }

    void evictBall() {
        for (int i = 0; i < balls.size(); i++) {
            if (balls.get(i)[BALL_HOLDER] == null) {
                balls.remove(i);
                return;
            }
        }
        balls.remove(0);
    }

    int nextBallId() {
        ballCounter++;
        return Math.abs((myName().hashCode() & 0xFFFF) * 64 + (ballCounter & 63)) % 1000000;
    }

    void tickBalls() {
        double gravity = GRAVITY;
        double bounce = BOUNCE_FACTOR;
        double ballRadius = modules.getSlider(scriptName, "Ball Size");
        int trailLength = TRAIL_LENGTH;
        long now = client.time();
        Iterator<Object[]> it = balls.iterator();
        while (it.hasNext()) {
            Object[] ball = it.next();
            if (ball[BALL_HOLDER] != null) {
                Vec3 point = heldBallPosition(ball, 1.0f);
                ball[BALL_PREV_POS] = ball[BALL_POS];
                ball[BALL_POS] = point;
                ball[BALL_VELOCITY] = new Vec3(0, 0, 0);
                ball[BALL_REST_TICKS] = 0;
                if (((Boolean) ball[BALL_DRIBBLING]).booleanValue()) {
                    ball[BALL_SPIN] = (Double) ball[BALL_SPIN] + 0.35;
                    long bounceIndex = (now - ((Long) ball[BALL_DRIBBLE_START]).longValue()) / DRIBBLE_PERIOD_MS;
                    if (((Integer) ball[BALL_DRIBBLE_BOUNCE]).intValue() != (int) bounceIndex) {
                        ball[BALL_DRIBBLE_BOUNCE] = (int) bounceIndex;
                        playSoundAt("random.pop", 0.55f, 0.62f, (Vec3) ball[BALL_POS]);
                    }
                }
                List<Vec3> t = (List<Vec3>) ball[BALL_TRAIL];
                if (!t.isEmpty()) t.clear();
                continue;
            }
            long lifetime = courtMode == 0 ? BALL_LIFETIME_FREE_MS : BALL_LIFETIME_COURT_MS;
            if (now - (Long) ball[BALL_LAST_ACTION] > lifetime || (Integer) ball[BALL_REST_TICKS] > MAX_REST_TICKS) {
                if (isMe((String) ball[BALL_THROWER])) broadcastRemove(ball);
                it.remove();
                continue;
            }
            ball[BALL_PREV_POS] = (Vec3) ball[BALL_POS];
            stepPhysics(ball, ballRadius, gravity, bounce, true);
            Vec3 newPos = (Vec3) ball[BALL_POS];
            boolean ownBall = isMe((String) ball[BALL_THROWER]);
            if (ownBall && checkOutOfBounds(ball, newPos)) {
                broadcastRemove(ball);
                it.remove();
                continue;
            }
            List<Vec3> trail = (List<Vec3>) ball[BALL_TRAIL];
            trail.add(newPos);
            while (trail.size() > trailLength) trail.remove(0);
            if (!(Boolean) ball[BALL_SCORED] && (Boolean) ball[BALL_LIVE]) checkScore(ball);
        }
    }

    final long NETWORK_DELAY_MS = 80L;
    final int MAX_CATCHUP_TICKS = 12;

    void catchUp(Object[] ball, long elapsedMs) {
        int ticks = (int) (elapsedMs / 50L);
        if (ticks <= 0) return;
        if (ticks > MAX_CATCHUP_TICKS) ticks = MAX_CATCHUP_TICKS;
        double ballRadius = modules.getSlider(scriptName, "Ball Size");
        for (int i = 0; i < ticks; i++) {
            ball[BALL_PREV_POS] = (Vec3) ball[BALL_POS];
            stepPhysics(ball, ballRadius, GRAVITY, BOUNCE_FACTOR, false);
            if ((Integer) ball[BALL_REST_TICKS] > MAX_REST_TICKS) break;
        }
    }

    boolean stepPhysics(Object[] ball, double ballRadius, double gravity, double bounce, boolean playSounds) {
        Vec3 ballPos = (Vec3) ball[BALL_POS];
        Vec3 velocity = (Vec3) ball[BALL_VELOCITY];
        velocity = new Vec3(velocity.x * AIR_DRAG, (velocity.y - gravity) * AIR_DRAG, velocity.z * AIR_DRAG);
        double x = ballPos.x, y = ballPos.y, z = ballPos.z;
        double vx = velocity.x, vy = velocity.y, vz = velocity.z;
        boolean landed = false;
        double nextX = x + vx;
        if (isSolid(nextX + Math.signum(vx) * ballRadius, y, z)) {
            vx = -vx * bounce;
        } else {
            x = nextX;
        }
        double nextY = y + vy;
        if (isSolid(x, nextY + Math.signum(vy) * ballRadius, z)) {
            if (vy < 0) landed = true;
            vy = -vy * bounce;
        } else {
            y = nextY;
        }
        double nextZ = z + vz;
        if (isSolid(x, y, nextZ + Math.signum(vz) * ballRadius)) {
            vz = -vz * bounce;
        } else {
            z = nextZ;
        }
        Vec3 newPos = new Vec3(x, y, z);
        velocity = new Vec3(vx, vy, vz);
        if (playSounds && landed && Math.abs(vy) > 0.12) playSoundAt("random.pop", 0.4f, 0.7f, newPos);
        for (int hoopIndex = 0; hoopIndex < hoops.size(); hoopIndex++) {
            Object[] rimHit = collideRim(hoops.get(hoopIndex), ballPos, newPos, velocity, ballRadius, bounce);
            if (rimHit != null) {
                newPos = (Vec3) rimHit[0];
                velocity = (Vec3) rimHit[1];
                if ((Boolean) rimHit[2]) ball[BALL_TOUCHED_RIM] = Boolean.TRUE;
            }
        }
        Object[] playerHit = collidePlayers(newPos, velocity, ballRadius, bounce, (String) ball[BALL_THROWER]);
        if (playerHit != null) {
            newPos = (Vec3) playerHit[0];
            velocity = (Vec3) playerHit[1];
        }
        double horizontalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        if (landed && Math.abs(velocity.y) < 0.06 && horizontalSpeed < 0.04) {
            ball[BALL_REST_TICKS] = (Integer) ball[BALL_REST_TICKS] + 1;
            velocity = new Vec3(velocity.x * 0.6, 0, velocity.z * 0.6);
        } else {
            ball[BALL_REST_TICKS] = 0;
        }
        ball[BALL_POS] = newPos;
        ball[BALL_VELOCITY] = velocity;
        ball[BALL_SPIN] = (Double) ball[BALL_SPIN] + horizontalSpeed * 6.0 + 0.05;
        return landed;
    }

    boolean checkOutOfBounds(Object[] ball, Vec3 ballPos) {
        if (courtMode == 0) return false;
        double[] local = worldToCourt(ballPos.x, ballPos.z);
        boolean outOfBounds = Math.abs(local[0]) > COURT_HALF_WIDTH_FT + 3.0 || local[1] > COURT_HALF_LENGTH_FT + 3.0 || local[1] < courtMinAlong() - 3.0 || ballPos.y < courtY - 4.0;
        if (!outOfBounds) {
            ball[BALL_OUT_TICKS] = 0;
            return false;
        }
        ball[BALL_OUT_TICKS] = (Integer) ball[BALL_OUT_TICKS] + 1;
        if ((Integer) ball[BALL_OUT_TICKS] < 40) return false;
        popups.add(new Object[] { util.color("&cOUT OF BOUNDS"), client.time(), 0xFFFF6655 });
        playSoundAt("note.bass", 0.7f, 0.8f, ballPos);
        return true;
    }

    boolean isSolid(double worldX, double worldY, double worldZ) {
        Block blockPos = world.getBlockAt((int) Math.floor(worldX), (int) Math.floor(worldY), (int) Math.floor(worldZ));
        if (blockPos == null || blockPos.name == null) return false;
        return !PASSABLE_BLOCKS.contains(blockPos.name.toLowerCase());
    }

    Object[] collideRim(Object[] hoop, Vec3 prevBallPos, Vec3 ballPos, Vec3 velocity, double ballRadius, double bounce) {
        Vec3 rim = (Vec3) hoop[HOOP_RIM];
        double dx = ballPos.x - rim.x;
        double dz = ballPos.z - rim.z;
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        if (Math.abs(ballPos.y - rim.y) < ballRadius + 0.06 && horizontalDist > 0.0001) {
            if (Math.abs(horizontalDist - RIM_RADIUS) < ballRadius * 0.75) {
                double normalX = dx / horizontalDist, normalZ = dz / horizontalDist;
                double sideSign = (horizontalDist < RIM_RADIUS) ? -1 : 1;
                double pushDist = RIM_RADIUS + sideSign * ballRadius * 0.8;
                Vec3 contact = new Vec3(rim.x + normalX * pushDist, ballPos.y, rim.z + normalZ * pushDist);
                double dot = velocity.x * normalX + velocity.z * normalZ;
                Vec3 reflected = new Vec3((velocity.x - 2 * dot * normalX) * bounce, velocity.y * bounce, (velocity.z - 2 * dot * normalZ) * bounce);
                return new Object[] { contact, reflected, Boolean.TRUE };
            }
        }
        return collideBackboard(hoop, prevBallPos, ballPos, velocity, ballRadius, bounce);
    }

    double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }

    double backboardHalfWidth() {
        if (courtMode == 0) return BACKBOARD_HALF_WIDTH;
        return Math.max(RIM_RADIUS + 0.25, 3.00 * widthScale());
    }

    double backboardHalfHeight() {
        if (courtMode == 0) return BACKBOARD_HALF_HEIGHT;
        return Math.max(0.45, 1.75 * widthScale());
    }

    Object[] collideBackboard(Object[] hoop, Vec3 prevBallPos, Vec3 ballPos, Vec3 velocity, double ballRadius, double bounce) {
        Vec3 rim = (Vec3) hoop[HOOP_RIM];
        Vec3 facing = yawVector((Float) hoop[HOOP_YAW]);
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 boardCenter = new Vec3(rim.x + facing.x * BACKBOARD_OFFSET, rim.y + BACKBOARD_CENTER_HEIGHT, rim.z + facing.z * BACKBOARD_OFFSET);
        double dx = ballPos.x - prevBallPos.x, dy = ballPos.y - prevBallPos.y, dz = ballPos.z - prevBallPos.z;
        double travel = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = (int) Math.ceil(travel / Math.max(0.05, ballRadius * 0.5));
        if (steps < 1) steps = 1;
        if (steps > 16) steps = 16;
        for (int i = 1; i <= steps; i++) {
            double frac = (double) i / steps;
            double x = prevBallPos.x + dx * frac, y = prevBallPos.y + dy * frac, z = prevBallPos.z + dz * frac;
            double localForward = (x - boardCenter.x) * facing.x + (z - boardCenter.z) * facing.z;
            double localRight = (x - boardCenter.x) * right.x + (z - boardCenter.z) * right.z;
            double localUp = y - boardCenter.y;
            double clampedForward = clamp(localForward, -BACKBOARD_HALF_THICKNESS, BACKBOARD_HALF_THICKNESS);
            double clampedRight = clamp(localRight, -backboardHalfWidth(), backboardHalfWidth());
            double clampedUp = clamp(localUp, -backboardHalfHeight(), backboardHalfHeight());
            double offsetForward = localForward - clampedForward, offsetRight = localRight - clampedRight, offsetUp = localUp - clampedUp;
            double distSq = offsetForward * offsetForward + offsetRight * offsetRight + offsetUp * offsetUp;
            if (distSq >= ballRadius * ballRadius) continue;
            double dist = Math.sqrt(distSq);
            double normalForward, normalRight, normalUp;
            if (dist > 1.0E-6) {
                normalForward = offsetForward / dist;
                normalRight = offsetRight / dist;
                normalUp = offsetUp / dist;
            } else {
                normalForward = localForward >= 0 ? 1 : -1;
                normalRight = 0;
                normalUp = 0;
            }
            double normalX = facing.x * normalForward + right.x * normalRight;
            double normalY = normalUp;
            double normalZ = facing.z * normalForward + right.z * normalRight;
            Vec3 contact = new Vec3(boardCenter.x + facing.x * clampedForward + right.x * clampedRight + normalX * ballRadius, boardCenter.y + clampedUp + normalY * ballRadius, boardCenter.z + facing.z * clampedForward + right.z * clampedRight + normalZ * ballRadius);
            double dot = velocity.x * normalX + velocity.y * normalY + velocity.z * normalZ;
            Vec3 reflected = dot < 0 ? new Vec3((velocity.x - 2 * dot * normalX) * bounce, (velocity.y - 2 * dot * normalY) * bounce, (velocity.z - 2 * dot * normalZ) * bounce) : velocity;
            return new Object[] { contact, reflected, Boolean.TRUE };
        }
        return null;
    }

    Object[] collidePlayers(Vec3 ballPos, Vec3 velocity, double ballRadius, double bounce, String throwerName) {
        List<Entity> players = world.getPlayerEntities();
        if (players == null) return null;
        for (Entity entity : players) {
            if (entity == null || entity.isDead()) continue;
            String name = entity.getName();
            if (name == null) continue;
            if (name.equals(throwerName)) continue;
            Vec3 pos = entity.getPosition();
            double dx = ballPos.x - pos.x;
            double dz = ballPos.z - pos.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double combinedRadius = entity.getWidth() / 2.0 + ballRadius;
            if (dist < combinedRadius && dist > 0.0001 && ballPos.y > pos.y - 0.2 && ballPos.y < pos.y + entity.getHeight() + 0.2) {
                Vec3 contact = new Vec3(pos.x + (dx / dist) * combinedRadius, ballPos.y, pos.z + (dz / dist) * combinedRadius);
                double dot = (velocity.x * dx + velocity.z * dz) / dist;
                Vec3 reflected = new Vec3((velocity.x - 2 * dot * (dx / dist)) * bounce, velocity.y * 0.95, (velocity.z - 2 * dot * (dz / dist)) * bounce);
                return new Object[] { contact, reflected };
            }
        }
        return null;
    }

    void dropThroughHoop(int ballId, int hoopIndex) {
        Object[] ball = findBallById(ballId);
        if (ball == null) return;
        if (hoopIndex < 0 || hoopIndex >= hoops.size()) {
            balls.remove(ball);
            return;
        }
        Vec3 rim = (Vec3) hoops.get(hoopIndex)[HOOP_RIM];
        Vec3 dropPos = new Vec3(rim.x, rim.y + 0.25, rim.z);
        ball[BALL_HOLDER] = null;
        ball[BALL_DRIBBLING] = Boolean.FALSE;
        ball[BALL_POS] = dropPos;
        ball[BALL_PREV_POS] = new Vec3(rim.x, rim.y + 0.6, rim.z);
        ball[BALL_VELOCITY] = new Vec3(0, -0.22, 0);
        ball[BALL_SCORED] = Boolean.TRUE;
        ball[BALL_LIVE] = Boolean.FALSE;
        ball[BALL_REST_TICKS] = 0;
        ball[BALL_OUT_TICKS] = 0;
        ((List<Vec3>) ball[BALL_TRAIL]).clear();
    }

    void checkScore(Object[] ball) {
        Vec3 prevBallPos = (Vec3) ball[BALL_PREV_POS];
        Vec3 ballPos = (Vec3) ball[BALL_POS];
        Vec3 velocity = (Vec3) ball[BALL_VELOCITY];
        for (int hoopIndex = 0; hoopIndex < hoops.size(); hoopIndex++) {
            Object[] hoop = hoops.get(hoopIndex);
            Vec3 rim = (Vec3) hoop[HOOP_RIM];
            boolean through = false;
            if (prevBallPos.y > rim.y && ballPos.y <= rim.y) {
                double fallDistance = prevBallPos.y - ballPos.y;
                if (fallDistance > 0.0001) {
                    double t = (prevBallPos.y - rim.y) / fallDistance;
                    double crossX = prevBallPos.x + (ballPos.x - prevBallPos.x) * t;
                    double crossZ = prevBallPos.z + (ballPos.z - prevBallPos.z) * t;
                    double dist = Math.sqrt((crossX - rim.x) * (crossX - rim.x) + (crossZ - rim.z) * (crossZ - rim.z));
                    if (dist <= RIM_RADIUS * 0.92) through = true;
                }
            }
            if (!through && velocity.y < 0 && Math.abs(ballPos.y - rim.y) < RIM_RADIUS * 0.9) {
                double dist = Math.sqrt((ballPos.x - rim.x) * (ballPos.x - rim.x) + (ballPos.z - rim.z) * (ballPos.z - rim.z));
                if (dist <= RIM_RADIUS * 0.75) through = true;
            }
            if (!through) continue;
            ball[BALL_SCORED] = Boolean.TRUE;
            int points = shotPoints((Vec3) ball[BALL_SHOT_ORIGIN], hoop, rim);
            boolean swish = !(Boolean) ball[BALL_TOUCHED_RIM];
            if (swish) points += 1;
            awardPoints((String) ball[BALL_THROWER], points, swish, true);
            queueChat("S " + points + " " + (swish ? 1 : 0) + " " + ball[BALL_ID] + " " + hoopIndex, true);
            return;
        }
    }

    int shotPoints(Vec3 shotOrigin, Object[] hoop, Vec3 rim) {
        int side = (Integer) hoop[HOOP_SIDE];
        if (courtMode != 0 && side != 0) {
            double[] local = worldToCourt(shotOrigin.x, shotOrigin.z);
            return isThreePointer(local[0], local[1], side) ? 3 : 2;
        }
        double distance = Math.sqrt((shotOrigin.x - rim.x) * (shotOrigin.x - rim.x) + (shotOrigin.z - rim.z) * (shotOrigin.z - rim.z));
        return distance >= FREE_MODE_THREE_RADIUS ? 3 : 2;
    }

    void broadcastRemove(Object[] ball) {
        if (courtMode == 0 || !multiplayerEnabled()) return;
        bumpRevision(ball);
        queueChat("K " + ball[BALL_ID] + " " + ball[BALL_REVISION], true);
    }

    void clearScoreDedup(int ballId) {
        if (lastLocalScoreBallId == ballId) lastLocalScoreBallId = -1;
    }

    void awardPoints(String playerName, int points, boolean swish, boolean isLocal) {
        scores.put(playerName, scores.getOrDefault(playerName, 0) + points);
        if (swish) swishCount++;
        int argb = swish ? 0xFFFFE044 : 0xFF66FF66;
        String label = (swish ? "&eSWISH! " : "&a") + "+" + points;
        popups.add(new Object[] { util.color(label + " &7" + playerName), client.time(), argb });
        lastScoreTime = client.time();
        lastScoreColor = argb;
        if (isLocal) {
            if (swish) {
                playSound("note.pling", 1.0f, 2.0f);
                playSound("random.levelup", 0.7f, 1.8f);
            } else {
                playSound("random.levelup", 0.6f, 1.4f);
            }
        } else {
            Vec3 point = hoops.isEmpty() ? null : (Vec3) hoops.get(0)[HOOP_RIM];
            playSoundAt("random.pop", 0.5f, 1.5f, point);
        }
    }

    void queueChat(String message) {
        queueChat(message, false);
    }

    void queueChat(String message, boolean priority) {
        if (!multiplayerEnabled()) return;
        if (priority) {
            Iterator<String> it = chatQueue.iterator();
            while (it.hasNext()) {
                if (it.next().startsWith("D ")) it.remove();
            }
            while (chatQueue.size() > 7) chatQueue.remove(chatQueue.size() - 1);
            chatQueue.add(0, message);
            flushChat();
            return;
        }
        if (chatQueue.size() > 8) chatQueue.remove(0);
        chatQueue.add(message);
    }

    void flushChat() {
        if (chatQueue.isEmpty()) return;
        long now = client.time();
        long interval = isPriorityMessage() ? CHAT_INTERVAL_PRIORITY_MS : CHAT_INTERVAL_MS;
        if (now - lastChatTime < interval) return;
        sendNextChat();
    }

    boolean isPriorityMessage() {
        if (chatQueue.isEmpty()) return false;
        String first = chatQueue.get(0);
        return first.startsWith("R ") || first.startsWith("G ") || first.startsWith("S ") || first.startsWith("K ") || first.startsWith("C ") || first.startsWith("H ") || first.startsWith("X");
    }

    void sendNextChat() {
        if (chatQueue.isEmpty() || !multiplayerEnabled()) return;
        lastChatTime = client.time();
        String message = chatQueue.remove(0);
        int separator = message.indexOf(" @");
        if (separator >= 0) {
            long sentAt = parseLongOr(message.substring(separator + 2), client.time());
            long latency = client.time() - sentAt;
            if (latency < 0) latency = 0;
            message = message.substring(0, separator) + " " + latency;
        }
        client.chat("/pc " + CHANNEL + " " + message);
    }

    boolean raven_onChat(String rawMessage, int type) {
        String plain = util.strip(rawMessage);
        int channelIndex = plain.indexOf(CHANNEL + " ");
        if (channelIndex < 0) return true;
        String sender = extractSender(plain.substring(0, channelIndex));
        String payload = plain.substring(channelIndex + CHANNEL.length() + 1).trim();
        if (sender == null || sender.isEmpty()) return true;
        if (sender.equals(myName())) return false;
        try {
            handleMessage(sender, payload);
        } catch (Exception e) {
            return true;
        }
        return false;
    }

    String extractSender(String text) {
        int colon = text.lastIndexOf(':');
        if (colon < 0) return null;
        String prefix = text.substring(0, colon).trim();
        int bracket = prefix.lastIndexOf(']');
        if (bracket >= 0 && bracket < prefix.length() - 1) prefix = prefix.substring(bracket + 1).trim();
        int space = prefix.lastIndexOf(' ');
        if (space >= 0) prefix = prefix.substring(space + 1).trim();
        return prefix;
    }

    void handleMessage(String sender, String payload) {
        String[] parts = payload.split(" ");
        if (parts.length == 0) return;
        if (parts[0].equals("G") && parts.length >= 2) {
            int id = Integer.parseInt(parts[1]);
            int color = parts.length >= 3 ? decodeColor(parts[2]) : COLOR_BY_NAME;
            int revision = parts.length >= 4 ? parseIntOr(parts[3], -1) : -1;
            Object[] ball = findBallById(id);
            if (ball == null) {
                Entity senderEntity = findPlayer(sender);
                Vec3 spawnPos = senderEntity == null ? new Vec3(0, 0, 0) : senderEntity.getPosition().translate(0, 1.4, 0);
                ball = createBall(id, sender, spawnPos, new Vec3(0, 0, 0), false, color);
            }
            if (isMe((String) ball[BALL_HOLDER]) && myName().compareTo(sender) < 0) return;
            if (revision >= 0 && !acceptRevision(ball, revision, sender)) return;
            if (sender.equals(ball[BALL_HOLDER])) {
                clearScoreDedup(id);
                return;
            }
            attachBall(ball, sender);
            ball[BALL_LIVE] = Boolean.FALSE;
            clearScoreDedup(id);
            removeOtherBalls(ball);
        } else if (parts[0].equals("R") && parts.length >= 8) {
            int id = Integer.parseInt(parts[1]);
            Vec3 ballPos = new Vec3(Double.parseDouble(parts[2]), Double.parseDouble(parts[3]), Double.parseDouble(parts[4]));
            Vec3 velocity = new Vec3(Double.parseDouble(parts[5]), Double.parseDouble(parts[6]), Double.parseDouble(parts[7]));
            int color = parts.length >= 9 ? decodeColor(parts[8]) : COLOR_BY_NAME;
            int revision = parts.length >= 10 ? parseIntOr(parts[9], -1) : -1;
            long latency = parts.length >= 11 ? parseLongOr(parts[10], 0L) : 0L;
            long elapsed = latency + NETWORK_DELAY_MS;
            Object[] ball = findBallById(id);
            if (ball == null) {
                ball = createBall(id, sender, ballPos, velocity, false, color);
            }
            if (revision >= 0 && !acceptRevision(ball, revision, sender)) return;
            ball[BALL_HOLDER] = null;
            ball[BALL_DRIBBLING] = Boolean.FALSE;
            ball[BALL_POS] = ballPos;
            ball[BALL_PREV_POS] = ballPos;
            ball[BALL_SHOT_ORIGIN] = ballPos;
            ball[BALL_VELOCITY] = velocity;
            ball[BALL_THROWER] = sender;
            ball[BALL_LIVE] = Boolean.FALSE;
            ball[BALL_LAST_ACTION] = client.time();
            ball[BALL_SCORED] = Boolean.FALSE;
            ball[BALL_TOUCHED_RIM] = Boolean.FALSE;
            ball[BALL_REST_TICKS] = 0;
            ball[BALL_OUT_TICKS] = 0;
            catchUp(ball, elapsed);
            removeOtherBalls(ball);
            playSoundAt("random.bow", 0.5f, 1.2f, (Vec3) ball[BALL_POS]);
        } else if (parts[0].equals("D") && parts.length >= 3) {
            Object[] ball = findBallById(Integer.parseInt(parts[1]));
            if (ball != null) {
                ball[BALL_DRIBBLING] = parts[2].equals("1");
                ball[BALL_DRIBBLE_START] = client.time();
                ball[BALL_DRIBBLE_BOUNCE] = -1;
            }
        } else if (parts[0].equals("K") && parts.length >= 2) {
            int id = Integer.parseInt(parts[1]);
            int revision = parts.length >= 3 ? parseIntOr(parts[2], -1) : -1;
            Object[] target = findBallById(id);
            if (target != null && revision >= 0 && !acceptRevision(target, revision, sender)) return;
            if (target != null) balls.remove(target);
            clearScoreDedup(id);
        } else if (parts[0].equals("S") && parts.length >= 3) {
            int scoredPoints = Integer.parseInt(parts[1]);
            boolean swish = parts[2].equals("1");
            int scoredBallId = parts.length >= 4 ? Integer.parseInt(parts[3]) : -1;
            int hoopIndex = parts.length >= 5 ? Integer.parseInt(parts[4]) : 0;
            if (scoredBallId != -1 && scoredBallId == lastLocalScoreBallId && client.time() - lastLocalScoreTime < SCORE_DEDUP_MS) {
                return;
            }
            awardPoints(sender, scoredPoints, swish, false);
            if (scoredBallId != -1) dropThroughHoop(scoredBallId, hoopIndex);
        } else if (parts[0].equals("C") && parts.length >= 9) {
            courtMode = Integer.parseInt(parts[1]);
            courtX = Double.parseDouble(parts[2]);
            courtY = Double.parseDouble(parts[3]);
            courtZ = Double.parseDouble(parts[4]);
            courtFacing = Integer.parseInt(parts[5]);
            courtWidth = Double.parseDouble(parts[6]);
            courtLength = Double.parseDouble(parts[7]);
            rimHeightSetting = Double.parseDouble(parts[8]);
            courtOwner = sender;
            modules.setSlider(scriptName, "Court", courtMode);
            rebuildCourtHoops();
            saveCourt();
            client.print("&6[Basketball] &f" + sender + " &7spawned a " + (courtMode == 1 ? "half" : "full") + " court at " + formatBlockPos(new Vec3(courtX, courtY, courtZ)));
        } else if (parts[0].equals("X")) {
            if (courtMode != 0 || !hoops.isEmpty()) {
                client.print("&6[Basketball] &f" + sender + " &7cleared the " + (courtMode != 0 ? "court" : "hoop") + ".");
            }
            courtMode = 0;
            hoops.clear();
            courtOwner = "";
            config.set("bball_court", "");
            config.set("bball_hoop", "");
        } else if (parts[0].equals("H") && parts.length >= 6) {
            Object[] hoop = new Object[HOOP_FIELDS];
            hoop[HOOP_RIM] = new Vec3(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
            hoop[HOOP_YAW] = Float.parseFloat(parts[4]);
            hoop[HOOP_FLOOR_Y] = Double.parseDouble(parts[5]);
            hoop[HOOP_SIDE] = 0;
            if (courtMode == 0) {
                hoops.clear();
                hoops.add(hoop);
                saveHoop();
                client.print("&6[Basketball] &f" + sender + " &7placed a hoop at " + formatBlockPos((Vec3) hoop[HOOP_RIM]));
            }
        }
    }

    void raven_onRenderWorld(float partialTicks) {
        if (!world.exists()) return;
        boolean active = courtMode != 0 || courtSetting() != 0 || !hoops.isEmpty() || !balls.isEmpty();
        if (!active) return;
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        render.line3D(cam.x, cam.y, cam.z, cam.x, cam.y, cam.z, 1.0f, 0);
        beginWorldRender();
        if (courtMode != 0) drawCourt();
        else if (courtSetting() != 0) drawCourtPreview();
        for (int i = 0; i < hoops.size(); i++) drawHoop(hoops.get(i));
        for (Object[] ball : balls) drawBall(ball, partialTicks);
        if (courtMode != 0 && modules.getButton(scriptName, "Show Billboard")) drawScoreboard(partialTicks);
        endWorldRender();
    }

    void beginWorldRender() {
        gl.push();
        gl.depth(true);
        gl.depthMask(false);
        gl.blend(false);
        gl.alpha(false);
        gl.disable(2912);
        gl.cull(false);
        gl.texture2d(false);
        gl.lighting(false);
        gl.color(255, 255, 255, 255);
    }

    void endWorldRender() {
        gl.resetColor();
        gl.enable(2912);
        gl.alpha(true);
        gl.lighting(true);
        gl.texture2d(true);
        gl.cull(true);
        gl.blend(false);
        gl.depthMask(true);
        gl.pop();
    }

    void drawCourt() {
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        double minAlong = courtMinAlong();
        gl.push();
        gl.translate(-cam.x, -cam.y, -cam.z);
        gl.blend(true);
        gl.color(150, 96, 44, 70);
        drawQuad(courtToWorld(-COURT_HALF_WIDTH_FT, minAlong, 0.012), courtToWorld(COURT_HALF_WIDTH_FT, minAlong, 0.012), courtToWorld(COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.012), courtToWorld(-COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.012));
        drawThreePointFill(1);
        if (courtMode == 2) drawThreePointFill(-1);
        drawLaneFill(1);
        if (courtMode == 2) drawLaneFill(-1);
        gl.lineWidth(3.0f);
        gl.color(242, 242, 242, 235);
        gl.begin(2);
        vertex(courtToWorld(-COURT_HALF_WIDTH_FT, minAlong, 0.035));
        vertex(courtToWorld( COURT_HALF_WIDTH_FT, minAlong, 0.035));
        vertex(courtToWorld( COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.035));
        vertex(courtToWorld(-COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.035));
        gl.end();
        if (courtMode == 2) {
            gl.begin(1);
            vertex(courtToWorld(-COURT_HALF_WIDTH_FT, 0, 0.035));
            vertex(courtToWorld( COURT_HALF_WIDTH_FT, 0, 0.035));
            gl.end();
        }
        drawLaneLines(1);
        if (courtMode == 2) drawLaneLines(-1);
        drawThreePointLine(1);
        if (courtMode == 2) drawThreePointLine(-1);
        gl.color(242, 242, 242, 200);
        gl.lineWidth(2.0f);
        if (courtMode == 2) {
            drawArc(0, 0, CENTER_CIRCLE_FT, CENTER_CIRCLE_FT, 0, 360, 40, 0.035);
        } else {
            drawArc(0, 0, CENTER_CIRCLE_FT, CENTER_CIRCLE_FT, 0, 180, 24, 0.035);
        }
        drawFreeThrowCircles(1);
        if (courtMode == 2) drawFreeThrowCircles(-1);
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    void drawThreePointFill(int side) {
        double hoopAlong = (COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT) * side;
        double baselineAlong = COURT_HALF_LENGTH_FT * side;
        double cornerAlong = (COURT_HALF_LENGTH_FT - THREE_POINT_CORNER_LENGTH_FT) * side;
        gl.color(214, 132, 46, 74);
        gl.begin(6);
        vertex(courtToWorld(0, hoopAlong, 0.020));
        vertex(courtToWorld(-THREE_POINT_CORNER_X_FT, baselineAlong, 0.020));
        vertex(courtToWorld(-THREE_POINT_CORNER_X_FT, cornerAlong, 0.020));
        for (int i = 0; i <= 40; i++) {
            double angle = Math.PI + (Math.PI * i / 40.0);
            double across = Math.cos(angle) * THREE_POINT_RADIUS_FT;
            double along = hoopAlong + Math.sin(angle) * THREE_POINT_RADIUS_FT * side;
            if (Math.abs(across) > THREE_POINT_CORNER_X_FT) continue;
            vertex(courtToWorld(across, along, 0.020));
        }
        vertex(courtToWorld(THREE_POINT_CORNER_X_FT, cornerAlong, 0.020));
        vertex(courtToWorld(THREE_POINT_CORNER_X_FT, baselineAlong, 0.020));
        gl.end();
    }

    void drawLaneFill(int side) {
        double baselineAlong = COURT_HALF_LENGTH_FT * side;
        double freeThrowAlong = (COURT_HALF_LENGTH_FT - FREE_THROW_LINE_FT) * side;
        gl.color(52, 92, 168, 96);
        drawQuad(courtToWorld(-LANE_HALF_WIDTH_FT, baselineAlong, 0.026), courtToWorld(LANE_HALF_WIDTH_FT, baselineAlong, 0.026), courtToWorld(LANE_HALF_WIDTH_FT, freeThrowAlong, 0.026), courtToWorld(-LANE_HALF_WIDTH_FT, freeThrowAlong, 0.026));
    }

    void drawLaneLines(int side) {
        double baselineAlong = COURT_HALF_LENGTH_FT * side;
        double freeThrowAlong = (COURT_HALF_LENGTH_FT - FREE_THROW_LINE_FT) * side;
        gl.color(242, 242, 242, 235);
        gl.lineWidth(3.0f);
        gl.begin(2);
        vertex(courtToWorld(-LANE_HALF_WIDTH_FT, baselineAlong, 0.038));
        vertex(courtToWorld( LANE_HALF_WIDTH_FT, baselineAlong, 0.038));
        vertex(courtToWorld( LANE_HALF_WIDTH_FT, freeThrowAlong, 0.038));
        vertex(courtToWorld(-LANE_HALF_WIDTH_FT, freeThrowAlong, 0.038));
        gl.end();
        gl.color(255, 236, 150, 255);
        gl.lineWidth(4.5f);
        gl.begin(1);
        vertex(courtToWorld(-LANE_HALF_WIDTH_FT, freeThrowAlong, 0.042));
        vertex(courtToWorld( LANE_HALF_WIDTH_FT, freeThrowAlong, 0.042));
        gl.end();
    }

    void drawFreeThrowCircles(int side) {
        double freeThrowAlong = (COURT_HALF_LENGTH_FT - FREE_THROW_LINE_FT) * side;
        gl.color(242, 242, 242, 190);
        gl.lineWidth(2.0f);
        drawArc(0, freeThrowAlong, FREE_THROW_CIRCLE_FT, FREE_THROW_CIRCLE_FT, 0, 360, 32, 0.038);
        gl.color(255, 255, 255, 110);
        drawArc(0, (COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT) * side, RESTRICTED_AREA_FT, RESTRICTED_AREA_FT, 0, 360, 20, 0.038);
    }

    void drawThreePointLine(int side) {
        double hoopAlong = (COURT_HALF_LENGTH_FT - HOOP_FROM_BASELINE_FT) * side;
        double baselineAlong = COURT_HALF_LENGTH_FT * side;
        double cornerAlong = (COURT_HALF_LENGTH_FT - THREE_POINT_CORNER_LENGTH_FT) * side;
        boolean highlight = false;
        Entity player = client.getPlayer();
        if (player != null) {
            Vec3 pos = player.getPosition();
            double[] local = worldToCourt(pos.x, pos.z);
            highlight = isInsideCourt(local[0], local[1]) && isThreePointer(local[0], local[1], side);
        }
        if (highlight) {
            double pulse = 0.72 + 0.28 * Math.sin(animationTime * 2.2);
            gl.color(255, 226, 90, (int) (255 * pulse));
            gl.lineWidth(5.0f);
        } else {
            gl.color(255, 196, 60, 235);
            gl.lineWidth(3.5f);
        }
        gl.begin(3);
        vertex(courtToWorld(-THREE_POINT_CORNER_X_FT, baselineAlong, 0.044));
        vertex(courtToWorld(-THREE_POINT_CORNER_X_FT, cornerAlong, 0.044));
        for (int i = 0; i <= 48; i++) {
            double angle = Math.PI + (Math.PI * i / 48.0);
            double across = Math.cos(angle) * THREE_POINT_RADIUS_FT;
            double along = hoopAlong + Math.sin(angle) * THREE_POINT_RADIUS_FT * side;
            if (Math.abs(across) > THREE_POINT_CORNER_X_FT) continue;
            vertex(courtToWorld(across, along, 0.044));
        }
        vertex(courtToWorld(THREE_POINT_CORNER_X_FT, cornerAlong, 0.044));
        vertex(courtToWorld(THREE_POINT_CORNER_X_FT, baselineAlong, 0.044));
        gl.end();
    }

    void drawArc(double centerAcross, double centerAlong, double radiusAcross, double radiusAlong, double startDeg, double endDeg, int segments, double height) {
        gl.begin(3);
        for (int i = 0; i <= segments; i++) {
            double angle = Math.toRadians(startDeg + (endDeg - startDeg) * i / segments);
            vertex(courtToWorld(centerAcross + Math.cos(angle) * radiusAcross, centerAlong + Math.sin(angle) * radiusAlong, height));
        }
        gl.end();
    }

    void drawQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        gl.begin(7);
        vertex(a);
        vertex(b);
        vertex(c);
        vertex(d);
        gl.end();
    }

    void vertex(Vec3 v) {
        gl.vertex3(v.x, v.y, v.z);
    }

    void drawCourtPreview() {
        Entity player = client.getPlayer();
        if (player == null) return;
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        int savedMode = courtMode;
        double savedX = courtX, savedY = courtY, savedZ = courtZ, savedWidth = courtWidth, savedLength = courtLength;
        int savedFacing = courtFacing;
        courtMode = courtSetting();
        courtWidth = modules.getSlider(scriptName, "Court Size");
        courtLength = courtWidth * 2.0;
        courtFacing = facingFromYaw(player.getYaw());
        Vec3 pos = player.getPosition();
        courtX = Math.floor(pos.x) + 0.5;
        courtY = Math.floor(pos.y);
        courtZ = Math.floor(pos.z) + 0.5;
        double minAlong = courtMinAlong();
        gl.push();
        gl.translate(-cam.x, -cam.y, -cam.z);
        gl.blend(true);
        gl.color(90, 220, 255, 40);
        drawQuad(courtToWorld(-COURT_HALF_WIDTH_FT, minAlong, 0.02), courtToWorld(COURT_HALF_WIDTH_FT, minAlong, 0.02), courtToWorld(COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.02), courtToWorld(-COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.02));
        gl.lineWidth(2.5f);
        gl.color(90, 220, 255, 220);
        gl.begin(2);
        vertex(courtToWorld(-COURT_HALF_WIDTH_FT, minAlong, 0.05));
        vertex(courtToWorld( COURT_HALF_WIDTH_FT, minAlong, 0.05));
        vertex(courtToWorld( COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.05));
        vertex(courtToWorld(-COURT_HALF_WIDTH_FT, COURT_HALF_LENGTH_FT, 0.05));
        gl.end();
        gl.blend(false);
        gl.resetColor();
        gl.pop();
        courtMode = savedMode;
        courtX = savedX;
        courtY = savedY;
        courtZ = savedZ;
        courtWidth = savedWidth;
        courtLength = savedLength;
        courtFacing = savedFacing;
    }

    void drawBall(Object[] ball, float partialTicks) {
        Vec3 prevBallPos = (Vec3) ball[BALL_PREV_POS];
        Vec3 ballPos = (Vec3) ball[BALL_POS];
        Vec3 renderPos = ball[BALL_HOLDER] != null ? heldBallPosition(ball, partialTicks) : lerp(prevBallPos, ballPos, partialTicks);
        double radius = modules.getSlider(scriptName, "Ball Size");
        int argb = ballColor(ball);
        double spin = (Double) ball[BALL_SPIN];
        if (ball[BALL_HOLDER] == null) drawTrail((List<Vec3>) ball[BALL_TRAIL], prevBallPos, renderPos, argb);
        drawBallMesh(renderPos, radius, argb, spin);
    }

    void drawBallMesh(Vec3 center, double radius, int argb, double spin) {
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        final int QUAD_STRIP = 8, LINE_STRIP = 3;
        int red = (argb >> 16) & 0xFF, green = (argb >> 8) & 0xFF, blue = argb & 0xFF;
        gl.push();
        gl.translate(center.x - cam.x, center.y - cam.y, center.z - cam.z);
        gl.rotate(Math.toDegrees(spin), 0.35, 1.0, 0.0);
        gl.depthMask(true);
        int stacks = 12, slices = 18;
        for (int i = 0; i < stacks; i++) {
            double lat0 = Math.PI * i / stacks, lat1 = Math.PI * (i + 1) / stacks;
            double y0 = Math.cos(lat0) * radius, ring0 = Math.sin(lat0) * radius;
            double y1 = Math.cos(lat1) * radius, ring1 = Math.sin(lat1) * radius;
            gl.begin(QUAD_STRIP);
            for (int k = 0; k <= slices; k++) {
                double lon = 2 * Math.PI * k / slices;
                double cosLon = Math.cos(lon), sinLon = Math.sin(lon);
                shadedColor(red, green, blue, 255, y0 / radius);
                gl.vertex3(cosLon * ring0, y0, sinLon * ring0);
                shadedColor(red, green, blue, 255, y1 / radius);
                gl.vertex3(cosLon * ring1, y1, sinLon * ring1);
            }
            gl.end();
        }
        gl.lineWidth(2.0);
        gl.color(32, 16, 8, 255);
        double seamRadius = radius * 1.01;
        for (int seam = 0; seam < 2; seam++) {
            double axisX = seam == 0 ? 1 : 0, axisZ = seam == 0 ? 0 : 1;
            gl.begin(LINE_STRIP);
            for (int j = 0; j <= 24; j++) {
                double angle = 2 * Math.PI * j / 24;
                double ringRadius = Math.cos(angle) * seamRadius;
                gl.vertex3(ringRadius * axisX, Math.sin(angle) * seamRadius, ringRadius * axisZ);
            }
            gl.end();
        }
        gl.depthMask(false);
        gl.resetColor();
        gl.pop();
    }

    void shadedColor(int r, int g, int b, int a, double light) {
        double shade = 0.55 + 0.45 * (light * 0.5 + 0.5);
        gl.color((int) Math.min(255, r * shade), (int) Math.min(255, g * shade), (int) Math.min(255, b * shade), a);
    }

    void drawLine(Vec3 a, Vec3 b, float width, int lineArgb) {
        int alpha = (lineArgb >>> 24) & 0xFF;
        if (alpha == 0) alpha = 255;
        gl.lineWidth(width);
        gl.color((lineArgb >> 16) & 0xFF, (lineArgb >> 8) & 0xFF, lineArgb & 0xFF, alpha);
        gl.begin(1);
        gl.vertex3(a.x, a.y, a.z);
        gl.vertex3(b.x, b.y, b.z);
        gl.end();
    }

    void drawTrail(List<Vec3> trail, Vec3 prevBallPos, Vec3 current, int argb) {
        if (trail.size() < 2) return;
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        gl.push();
        gl.translate(-cam.x, -cam.y, -cam.z);
        gl.blend(true);
        for (int i = 1; i < trail.size() - 1; i++) {
            float t = (float) i / trail.size();
            drawLine(trail.get(i - 1), trail.get(i), 1.0f + t * 1.5f, withAlpha(argb, t * 0.75f));
        }
        drawLine(prevBallPos, current, 2.5f, withAlpha(argb, 0.8f));
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    Vec3 yawVector(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0, Math.cos(radians));
    }

    void drawHoop(Object[] hoop) {
        Vec3 rim = (Vec3) hoop[HOOP_RIM];
        float yaw = (Float) hoop[HOOP_YAW];
        double floorY = (Double) hoop[HOOP_FLOOR_Y];
        drawHoopModel(rim, yaw, floorY);
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        gl.push();
        gl.translate(-cam.x, -cam.y, -cam.z);
        gl.blend(true);
        double netDepth = 0.65, netBottomRadius = RIM_RADIUS * 0.55;
        Vec3 prevBottom = null;
        for (int j = 0; j <= 12; j++) {
            double angle = 2 * Math.PI * j / 12;
            Vec3 dropPos = new Vec3(rim.x + Math.cos(angle) * RIM_RADIUS, rim.y, rim.z + Math.sin(angle) * RIM_RADIUS);
            Vec3 bottom = new Vec3(rim.x + Math.cos(angle) * netBottomRadius, rim.y - netDepth, rim.z + Math.sin(angle) * netBottomRadius);
            drawLine(dropPos, bottom, 1.2f, NET_COLOR);
            if (prevBottom != null) drawLine(prevBottom, bottom, 1.0f, withAlpha(NET_COLOR, 0.6f));
            prevBottom = bottom;
        }
        if (courtMode == 0) {
            double threeRadius = FREE_MODE_THREE_RADIUS;
            Vec3 prevPoint = null;
            for (int j = 0; j <= 48; j++) {
                double angle = 2 * Math.PI * j / 48;
                Vec3 pos = new Vec3(rim.x + Math.cos(angle) * threeRadius, floorY + 0.03, rim.z + Math.sin(angle) * threeRadius);
                if (prevPoint != null) drawLine(prevPoint, pos, 1.5f, THREE_RING_COLOR);
                prevPoint = pos;
            }
        }
        long elapsed = client.time() - lastScoreTime;
        if (elapsed < 700) {
            float t = elapsed / 700f;
            for (int i = 0; i < 3; i++) {
                double ringRadius = RIM_RADIUS + t * 2.5 + i * 0.35;
                int ringColor = withAlpha(lastScoreColor, (1f - t) * 0.7f);
                Vec3 prevRingPoint = null;
                for (int j = 0; j <= RING_SEGMENTS; j++) {
                    double angle = 2 * Math.PI * j / RING_SEGMENTS;
                    Vec3 pos = new Vec3(rim.x + Math.cos(angle) * ringRadius, rim.y - t * 0.5, rim.z + Math.sin(angle) * ringRadius);
                    if (prevRingPoint != null) drawLine(prevRingPoint, pos, 2.0f, ringColor);
                    prevRingPoint = pos;
                }
            }
        }
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    void drawHoopFallback(Vec3 rim, float yaw) {
        Vec3 cam = render.getPosition();
        if (cam == null) return;
        gl.push();
        gl.translate(-cam.x, -cam.y, -cam.z);
        gl.blend(true);
        Vec3 prevRimPoint = null;
        for (int j = 0; j <= RING_SEGMENTS; j++) {
            double angle = 2 * Math.PI * j / RING_SEGMENTS;
            Vec3 pos = new Vec3(rim.x + Math.cos(angle) * RIM_RADIUS, rim.y, rim.z + Math.sin(angle) * RIM_RADIUS);
            if (prevRimPoint != null) drawLine(prevRimPoint, pos, 3.0f, RIM_COLOR);
            prevRimPoint = pos;
        }
        Vec3 facing = yawVector(yaw);
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 boardCenter = new Vec3(rim.x + facing.x * BACKBOARD_OFFSET, rim.y + BACKBOARD_CENTER_HEIGHT, rim.z + facing.z * BACKBOARD_OFFSET);
        Vec3 topLeft = new Vec3(boardCenter.x - right.x * backboardHalfWidth(), boardCenter.y + backboardHalfHeight(), boardCenter.z - right.z * backboardHalfWidth());
        Vec3 topRight = new Vec3(boardCenter.x + right.x * backboardHalfWidth(), boardCenter.y + backboardHalfHeight(), boardCenter.z + right.z * backboardHalfWidth());
        Vec3 bottomLeft = new Vec3(boardCenter.x - right.x * backboardHalfWidth(), boardCenter.y - backboardHalfHeight(), boardCenter.z - right.z * backboardHalfWidth());
        Vec3 bottomRight = new Vec3(boardCenter.x + right.x * backboardHalfWidth(), boardCenter.y - backboardHalfHeight(), boardCenter.z + right.z * backboardHalfWidth());
        drawLine(topLeft, topRight, 2.0f, BOARD_LINE_COLOR);
        drawLine(topRight, bottomRight, 2.0f, BOARD_LINE_COLOR);
        drawLine(bottomRight, bottomLeft, 2.0f, BOARD_LINE_COLOR);
        drawLine(bottomLeft, topLeft, 2.0f, BOARD_LINE_COLOR);
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    void drawHoopModel(Vec3 rim, float yaw, double floorY) {
        Vec3 cam = render.getPosition();
        if (cam == null) {
            drawHoopFallback(rim, yaw);
            return;
        }
        final int QUAD_STRIP = 8, QUADS = 7;
        Vec3 facing = yawVector(yaw);
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        double boardAcross = facing.x * BACKBOARD_OFFSET, boardAlong = facing.z * BACKBOARD_OFFSET;
        gl.push();
        gl.translate(rim.x - cam.x, rim.y - cam.y, rim.z - cam.z);
        int rimSegments = 28, tubeSegments = 8;
        double tubeRadius = 0.055;
        int rimRed = (RIM_COLOR >> 16) & 0xFF, rimGreen = (RIM_COLOR >> 8) & 0xFF, rimBlue = RIM_COLOR & 0xFF;
        for (int i = 0; i < rimSegments; i++) {
            double angle0 = 2 * Math.PI * i / rimSegments, angle1 = 2 * Math.PI * (i + 1) / rimSegments;
            gl.begin(QUAD_STRIP);
            for (int k = 0; k <= tubeSegments; k++) {
                double tubeAngle = 2 * Math.PI * k / tubeSegments;
                double ringR = RIM_RADIUS + tubeRadius * Math.cos(tubeAngle);
                double tubeY = tubeRadius * Math.sin(tubeAngle);
                shadedColor(rimRed, rimGreen, rimBlue, 255, Math.sin(tubeAngle));
                gl.vertex3(Math.cos(angle0) * ringR, tubeY, Math.sin(angle0) * ringR);
                gl.vertex3(Math.cos(angle1) * ringR, tubeY, Math.sin(angle1) * ringR);
            }
            gl.end();
        }
        drawCylinder(facing.x * (BACKBOARD_OFFSET + 0.13), facing.z * (BACKBOARD_OFFSET + 0.13), floorY - rim.y, BACKBOARD_CENTER_HEIGHT + backboardHalfHeight(), 0.07, 10, 74, 74, 82);
        gl.blend(true);
        gl.begin(QUADS);
        gl.color(230, 232, 240, 92);
        gl.vertex3(boardAcross - right.x * backboardHalfWidth(), BACKBOARD_CENTER_HEIGHT + backboardHalfHeight(), boardAlong - right.z * backboardHalfWidth());
        gl.vertex3(boardAcross + right.x * backboardHalfWidth(), BACKBOARD_CENTER_HEIGHT + backboardHalfHeight(), boardAlong + right.z * backboardHalfWidth());
        gl.vertex3(boardAcross + right.x * backboardHalfWidth(), BACKBOARD_CENTER_HEIGHT - backboardHalfHeight(), boardAlong + right.z * backboardHalfWidth());
        gl.vertex3(boardAcross - right.x * backboardHalfWidth(), BACKBOARD_CENTER_HEIGHT - backboardHalfHeight(), boardAlong - right.z * backboardHalfWidth());
        gl.end();
        gl.blend(false);
        gl.lineWidth(2.5);
        drawRectOutline(boardAcross, boardAlong, right, backboardHalfWidth(), backboardHalfHeight(), BACKBOARD_CENTER_HEIGHT, 255, 255, 255, 255);
        drawRectOutline(boardAcross, boardAlong, right, 0.30, 0.22, 0.22, 255, 130, 70, 255);
        gl.resetColor();
        gl.pop();
    }

    void drawCylinder(double centerX, double centerZ, double y0, double y1, double radius, int segments, int r, int g, int b) {
        final int QUAD_STRIP = 8;
        gl.begin(QUAD_STRIP);
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            double cos = Math.cos(angle), sin = Math.sin(angle);
            shadedColor(r, g, b, 255, cos * 0.6);
            gl.vertex3(centerX + cos * radius, y0, centerZ + sin * radius);
            gl.vertex3(centerX + cos * radius, y1, centerZ + sin * radius);
        }
        gl.end();
    }

    void drawRectOutline(double centerX, double centerZ, Vec3 right, double halfWidth, double halfHeight, double centerY, int r, int g, int b, int a) {
        final int LINE_STRIP = 3;
        gl.color(r, g, b, a);
        gl.begin(LINE_STRIP);
        gl.vertex3(centerX - right.x * halfWidth, centerY + halfHeight, centerZ - right.z * halfWidth);
        gl.vertex3(centerX + right.x * halfWidth, centerY + halfHeight, centerZ + right.z * halfWidth);
        gl.vertex3(centerX + right.x * halfWidth, centerY - halfHeight, centerZ + right.z * halfWidth);
        gl.vertex3(centerX - right.x * halfWidth, centerY - halfHeight, centerZ - right.z * halfWidth);
        gl.vertex3(centerX - right.x * halfWidth, centerY + halfHeight, centerZ - right.z * halfWidth);
        gl.end();
    }

    void drawDisc(double centerX, double centerY, double radius, double z) {
        gl.begin(6);
        gl.vertex3(centerX, centerY, z);
        for (int i = 0; i <= 360; i += 20) {
            gl.vertex3(centerX + Math.cos(Math.toRadians(i)) * radius, centerY + Math.sin(Math.toRadians(i)) * radius, z);
        }
        gl.end();
    }

    void drawFlatRect(double x0, double y0, double x1, double y1, double z) {
        gl.begin(7);
        gl.vertex3(x0, y0, z);
        gl.vertex3(x1, y0, z);
        gl.vertex3(x1, y1, z);
        gl.vertex3(x0, y1, z);
        gl.end();
    }

    String digitPattern(int digit) {
        if (digit == 0) return "XXXX.XX.XX.XXXX";
        if (digit == 1) return ".X.XX..X..X.XXX";
        if (digit == 2) return "XXX..XXXXX..XXX";
        if (digit == 3) return "XXX..XXXX..XXXX";
        if (digit == 4) return "X.XX.XXXX..X..X";
        if (digit == 5) return "XXXX..XXX..XXXX";
        if (digit == 6) return "XXXX..XXXX.XXXX";
        if (digit == 7) return "XXX..X..X..X..X";
        if (digit == 8) return "XXXX.XXXXX.XXXX";
        if (digit == 9) return "XXXX.XXXX..XXXX";
        return "...............";
    }

    void drawDigit(String pattern, double size, double x, double y, double z) {
        double cell = size / 5.0;
        for (int i = 0; i < 15; i++) {
            if (pattern.charAt(i) != 'X') continue;
            double cellX = x + ((i % 3) - 1) * cell;
            double cellY = y - ((i / 3) - 2) * cell;
            gl.vertex3(cellX - cell / 2, cellY - cell / 2, z);
            gl.vertex3(cellX + cell / 2, cellY - cell / 2, z);
            gl.vertex3(cellX + cell / 2, cellY + cell / 2, z);
            gl.vertex3(cellX - cell / 2, cellY + cell / 2, z);
        }
    }

    void drawNumber(int number, double rightX, double y, double size, int r, int g, int b, int a) {
        String digits = "" + Math.max(0, number);
        double spacing = size * 0.78;
        gl.color(r, g, b, a);
        gl.begin(7);
        for (int i = digits.length() - 1; i >= 0; i--) {
            double x = rightX - (digits.length() - 1 - i) * spacing - spacing / 2.0;
            drawDigit(digitPattern(digits.charAt(i) - '0'), size, x, y, 0.006);
        }
        gl.end();
    }

    void drawBillboardTorches(double width, double time) {
        double[] torchXs = { -width / 2.0 + 0.26, width / 2.0 - 0.26 };
        for (int torch = 0; torch < 2; torch++) {
            double torchX = torchXs[torch];
            gl.color(66, 70, 78, 255);
            drawFlatRect(torchX - 0.07, -0.115, torchX + 0.07, 0.03, 0.0);
            gl.color(124, 130, 140, 255);
            drawFlatRect(torchX - 0.078, -0.132, torchX + 0.078, -0.10, 0.001);
            double flicker = 0.64 + Math.sin(time * 3.1 + torch * 2.0) * 0.16 + Math.sin(time * 7.9 + torch) * 0.08;
            double flameHeight = 0.32 * flicker;
            gl.color(255, 148, 28, 170);
            gl.begin(7);
            gl.vertex3(torchX - 0.06, -0.132, -0.002);
            gl.vertex3(torchX + 0.06, -0.132, -0.002);
            gl.vertex3(torchX + 0.016, -0.132 - flameHeight, -0.002);
            gl.vertex3(torchX - 0.016, -0.132 - flameHeight, -0.002);
            gl.end();
            gl.color(255, 234, 138, 220);
            gl.begin(7);
            gl.vertex3(torchX - 0.031, -0.132, -0.001);
            gl.vertex3(torchX + 0.031, -0.132, -0.001);
            gl.vertex3(torchX + 0.007, -0.132 - flameHeight * 0.6, -0.001);
            gl.vertex3(torchX - 0.007, -0.132 - flameHeight * 0.6, -0.001);
            gl.end();
            for (int i = 0; i < 5; i++) {
                double phase = ((time * 0.10) + (i * 0.2) + (torch * 0.09)) % 1.0;
                if (phase < 0) phase += 1.0;
                int alpha = (int) (140 * (1.0 - phase));
                if (alpha <= 4) continue;
                gl.color(188, 188, 194, alpha);
                drawDisc(torchX + Math.sin(time * 0.6 + i * 2.1) * phase * 0.13, -0.17 - phase * 0.8, 0.032 + phase * 0.07, -0.003);
            }
        }
    }

    Vec3 billboardAnchor() {
        double boardHeight = modules.getSlider(scriptName, "Board Height");
        if (courtMode != 0) {
            Vec3 local = courtToWorld(0, (courtMinAlong() + COURT_HALF_LENGTH_FT) / 2.0, 0);
            return new Vec3(local.x, courtY + rimHeightSetting + boardHeight, local.z);
        }
        if (!hoops.isEmpty()) {
            Vec3 rim = (Vec3) hoops.get(0)[HOOP_RIM];
            return new Vec3(rim.x, rim.y + boardHeight, rim.z);
        }
        return null;
    }

    void drawScoreboard(float partialTicks) {
        Vec3 anchor = billboardAnchor();
        if (anchor == null) return;
        Entity viewer = client.getPlayer();
        Vec3 cam = render.getPosition();
        if (viewer == null || cam == null) return;
        String me = myName();
        List<String> names = new ArrayList<>();
        List<Integer> scoredPoints = new ArrayList<>();
        for (String key : scores.keySet()) {
            names.add(key);
            scoredPoints.add(scores.get(key));
        }
        if (!scores.containsKey(me)) {
            names.add(0, me);
            scoredPoints.add(0, scores.getOrDefault(me, 0));
        }
        for (int i = 1; i < names.size(); i++) {
            String entryName = names.get(i);
            int entryScore = scoredPoints.get(i);
            int k = i - 1;
            while (k >= 0 && scoredPoints.get(k) < entryScore) {
                names.set(k + 1, names.get(k));
                scoredPoints.set(k + 1, scoredPoints.get(k));
                k--;
            }
            names.set(k + 1, entryName);
            scoredPoints.set(k + 1, entryScore);
        }
        int rows = Math.min(4, Math.max(1, names.size()));
        double rowHeight = 0.34, padding = 0.13;
        double width = 2.30;
        double panelHeight = padding * 2 + 0.22 + rows * rowHeight;
        double halfWidth = width / 2.0;
        double time = animationTime + partialTicks * 0.09;
        double bobY = anchor.y + Math.sin(time) * 0.10;
        gl.push();
        gl.translate(anchor.x - cam.x, bobY - cam.y, anchor.z - cam.z);
        gl.rotate(180.0f - viewer.getYaw(), 0.0f, 1.0f, 0.0f);
        gl.blend(true);
        drawBillboardTorches(width, time);
        gl.color(0, 0, 0, 120);
        drawFlatRect(-halfWidth - 0.03, -0.03, halfWidth + 0.03, panelHeight + 0.03, -0.0015);
        gl.color(15, 17, 21, 215);
        drawFlatRect(-halfWidth, 0, halfWidth, panelHeight, 0.0);
        gl.color(214, 122, 40, 235);
        drawFlatRect(-halfWidth, panelHeight - 0.11, halfWidth, panelHeight, 0.001);
        gl.color(255, 150, 40, 255);
        drawDisc(-halfWidth + 0.11, panelHeight - 0.055, 0.036, 0.003);
        gl.color(30, 20, 14, 255);
        drawFlatRect(-halfWidth + 0.148, panelHeight - 0.058, -halfWidth + 0.152, panelHeight - 0.052, 0.004);
        if (swishCount > 0) drawNumber(swishCount, halfWidth - 0.09, panelHeight - 0.055, 0.07, 255, 236, 150, 255);
        double rowY = panelHeight - 0.11 - padding - rowHeight / 2.0;
        for (int i = 0; i < rows; i++) {
            String name = i < names.size() ? names.get(i) : me;
            int score = i < scoredPoints.size() ? scoredPoints.get(i) : scores.getOrDefault(me, 0);
            boolean isLocal = name.equals(me);
            int color = colorForName(name);
            int red = (color >> 16) & 0xFF, green = (color >> 8) & 0xFF, blue = color & 0xFF;
            gl.color(255, 255, 255, isLocal ? 26 : 12);
            drawFlatRect(-halfWidth + 0.06, rowY - rowHeight / 2 + 0.03, halfWidth - 0.06, rowY + rowHeight / 2 - 0.03, 0.002);
            gl.color(red, green, blue, 255);
            drawFlatRect(-halfWidth + 0.11, rowY - 0.10, -halfWidth + 0.30, rowY + 0.10, 0.004);
            gl.color(255, 255, 255, isLocal ? 210 : 70);
            drawFlatRect(-halfWidth + 0.105, rowY - 0.105, -halfWidth + 0.305, rowY - 0.09, 0.005);
            if (isLocal) {
                gl.color(255, 255, 255, 235);
                drawDisc(-halfWidth + 0.38, rowY, 0.028, 0.005);
            }
            drawNumber(score, halfWidth - 0.13, rowY, 0.185, 255, 255, 255, 245);
            rowY -= rowHeight;
        }
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    void raven_onRenderTick(float partialTicks) {
        if (!world.exists()) return;
        flushChat();
        updateHudEdit();
        int[] display = client.getDisplaySize();
        drawScoreFlash(display[0], display[1]);
        if (!client.getScreen().isEmpty() && !hudEditEnabled()) return;
        if (display[0] != layoutWidth || display[1] != layoutHeight) layoutChargeBar(display[0], display[1]);
        drawChargeBar();
        drawPopups(display[0], display[1]);
        drawStatusLine(display[0], display[1]);
        if (hudEditEnabled()) drawHudEditOverlay(display[0], display[1]);
    }

    boolean hudEditEnabled() {
        return modules.getButton(scriptName, "Edit HUD");
    }

    void updateHudEdit() {
        boolean editOn = hudEditEnabled();
        if (editOn && !hudEditWasOn) {
            render.showGui();
        } else if (!editOn && hudEditWasOn) {
            hudDragging = false;
            saveHudOffset();
            if (client.getScreen().equals("EmptyGuiScreen")) client.closeScreen();
        }
        hudEditWasOn = editOn;
        if (editOn) dragHud();
    }

    void dragHud() {
        int[] mouse = keybinds.getMousePosition();
        int[] display = client.getDisplaySize();
        float scale = (display.length >= 3 && display[2] > 0) ? display[2] : 1;
        float mouseX = mouse[0] / scale;
        float mouseY = display[1] - (mouse[1] / scale) - 1.0f;
        boolean down = keybinds.isMouseDown(0);
        float centerX = display[0] / 2.0f, centerY = display[1] / 2.0f;
        if (down && !hudDragging) {
            hudDragging = true;
            hudGrabX = (float) hudOffsetX - (mouseX - centerX);
            hudGrabY = (float) hudOffsetY - (mouseY - centerY);
        } else if (!down && hudDragging) {
            hudDragging = false;
            saveHudOffset();
        }
        if (hudDragging) {
            hudOffsetX = (mouseX - centerX) + hudGrabX;
            hudOffsetY = (mouseY - centerY) + hudGrabY;
            if (hudOffsetX < -centerX) hudOffsetX = -centerX;
            if (hudOffsetX > centerX) hudOffsetX = centerX;
            if (hudOffsetY < -centerY) hudOffsetY = -centerY;
            if (hudOffsetY > centerY) hudOffsetY = centerY;
            layoutWidth = -1;
        }
    }

    float hudX() {
        return (float) hudOffsetX;
    }

    float hudY() {
        return (float) hudOffsetY;
    }

    void loadHudOffset() {
        try {
            hudOffsetX = Double.parseDouble(config.get("bball_hud_x"));
        } catch (Exception e) {
            hudOffsetX = 0;
        }
        try {
            hudOffsetY = Double.parseDouble(config.get("bball_hud_y"));
        } catch (Exception e) {
            hudOffsetY = 0;
        }
    }

    void saveHudOffset() {
        try {
            config.set("bball_hud_x", String.valueOf(Math.round(hudOffsetX)));
            config.set("bball_hud_y", String.valueOf(Math.round(hudOffsetY)));
        } catch (Exception e) {
        }
    }

    void drawHudEditOverlay(int width, int height) {
        String plain = util.color("&e[Basketball] Drag to move the HUD - turn off HUD Position when done");
        float textWidth = render.getFontWidth(util.strip(plain));
        render.text(plain, (width - textWidth) / 2f, 8f, 1.0f, 0xFFFFFF00, true);
        float boxX = width / 2f + hudX(), boxY = height - 78f + hudY();
        render.rect(boxX - 40, boxY - 2, boxX + 40, boxY + 12, 0x66FFFF00);
    }

    void layoutChargeBar(int width, int height) {
        float barWidth = 120f, barHeight = 6f;
        chargeBarLeft = (width - barWidth) / 2f + hudX();
        chargeBarRight = chargeBarLeft + barWidth;
        chargeBarBottom = height - 58f + hudY();
        chargeBarTop = chargeBarBottom - barHeight;
        layoutWidth = width;
        layoutHeight = height;
    }

    void drawChargeBar() {
        if (shotCharge <= 0.001) return;
        render.roundedRect(chargeBarLeft - 2, chargeBarTop - 2, chargeBarRight + 2, chargeBarBottom + 2, 3f, 0xAA000000);
        float fillRight = chargeBarLeft + (float) ((chargeBarRight - chargeBarLeft) * shotCharge);
        int color = shotCharge > 0.92 ? 0xFFFF4444 : blendColor(0xFFFFE044, 0xFFFF8C1A, (float) shotCharge);
        render.roundedRect(chargeBarLeft, chargeBarTop, fillRight, chargeBarBottom, 2f, color);
        String label = "POWER " + (int) (shotCharge * 100) + "%";
        render.text(util.color("&f" + label), chargeBarLeft + ((chargeBarRight - chargeBarLeft) - render.getFontWidth(label)) / 2f, chargeBarTop - render.getFontHeight() - 3, 1.0f, 0xFFFFFFFF, true);
    }

    void drawScoreFlash(int width, int height) {
        long elapsed = client.time() - lastScoreTime;
        if (elapsed >= 250) return;
        render.rect(0, 0, width, height, withAlpha(lastScoreColor, (1f - elapsed / 250f) * 0.16f));
    }

    void drawPopups(int width, int height) {
        Iterator<Object[]> it = popups.iterator();
        int row = 0;
        while (it.hasNext()) {
            Object[] popup = it.next();
            long age = client.time() - (Long) popup[1];
            if (age > 2200) {
                it.remove();
                continue;
            }
            float progress = age / 2200f;
            String text = (String) popup[0];
            float textX = (width - render.getFontWidth(text) * 1.4f) / 2f + hudX();
            float textY = height / 2f - 40 - row * 12 - progress * 24f + hudY();
            render.text(text, textX, textY, 1.4f, withAlpha((Integer) popup[2], 1f - progress), true);
            row++;
        }
    }

    void drawStatusLine(int width, int height) {
        Object[] held = findMyBall();
        String status;
        if (held != null) {
            boolean isDribbling = ((Boolean) held[BALL_DRIBBLING]).booleanValue();
            String zoneLabel = "";
            Entity player = client.getPlayer();
            if (courtMode != 0 && player != null) {
                Vec3 pos = player.getPosition();
                double[] local = worldToCourt(pos.x, pos.z);
                int side = courtMode == 1 ? 1 : (local[1] >= 0 ? 1 : -1);
                if (!isInsideCourt(local[0], local[1])) zoneLabel = " &c* OUT OF BOUNDS";
                else if (isThreePointer(local[0], local[1], side)) zoneLabel = " &e* 3PT";
                else zoneLabel = " &a* 2PT";
            }
            status = (isDribbling ? "&aDRIBBLING" : "&eSET - release to shoot") + " &7[" + keyLabel(KEY_SHOOT) + "] shoot &8| &7[" + keyLabel(KEY_GRAB) + "] drop" + zoneLabel;
        } else if (courtMode == 0 && courtSetting() != 0) {
            status = "&7Press &f[" + keyLabel(KEY_PLACE) + "] &7to spawn the court";
        } else {
            status = "&7[" + keyLabel(KEY_GRAB) + "] grab or summon &8| &7left-click to punch";
        }
        String coloredStatus = util.color(status);
        float textWidth = render.getFontWidth(util.strip(coloredStatus));
        render.text(coloredStatus, (width - textWidth) / 2f + hudX(), height - 78f + hudY(), 1.0f, 0xFFFFFFFF, true);
    }

    String myName() {
        Entity player = client.getPlayer();
        return player == null || player.getName() == null ? "" : player.getName();
    }

    boolean isMe(String name) {
        return name != null && name.equals(myName());
    }

    int colorForName(String name) {
        if (name == null || name.isEmpty()) return PLAYER_COLORS[0];
        return PLAYER_COLORS[Math.abs(name.hashCode()) % PLAYER_COLORS.length];
    }

    int ballColorSetting() {
        return modules.getColor(scriptName, "Ball Color") & 0xFFFFFF;
    }

    int hueColor(double degrees) {
        float hue = (float) (((degrees % 360.0) + 360.0) % 360.0 / 360.0);
        return Color.getHSBColor(hue, 0.85f, 1.0f).getRGB() & 0xFFFFFF;
    }

    int ballColor(Object[] ball) {
        int colorCode = (Integer) ball[BALL_COLOR];
        if (colorCode == COLOR_RAINBOW) return 0xFF000000 | hueColor((client.time() % 2400L) * 360.0 / 2400.0);
        if (colorCode == COLOR_BY_NAME) return colorForName((String) ball[BALL_THROWER]);
        return 0xFF000000 | colorCode;
    }

    int parseIntOr(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    long parseLongOr(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    String encodeColor(int colorCode) {
        if (colorCode == COLOR_RAINBOW) return "R";
        if (colorCode == COLOR_BY_NAME) return "A";
        return Integer.toHexString(0x1000000 | (colorCode & 0xFFFFFF)).substring(1);
    }

    int decodeColor(String text) {
        if (text.equals("R")) return COLOR_RAINBOW;
        if (text.equals("A")) return COLOR_BY_NAME;
        try {
            return Integer.parseInt(text, 16) & 0xFFFFFF;
        } catch (Exception e) {
            return COLOR_BY_NAME;
        }
    }

    Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
    }

    int withAlpha(int argb, float factor) {
        int alpha = (int) Math.max(0, Math.min(255, ((argb >> 24) & 0xFF) * factor));
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    int blendColor(int from, int to, float t) {
        int r = (int) (((from >> 16) & 0xFF) * (1 - t) + ((to >> 16) & 0xFF) * t);
        int g = (int) (((from >> 8) & 0xFF) * (1 - t) + ((to >> 8) & 0xFF) * t);
        int b = (int) ((from & 0xFF) * (1 - t) + (to & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    void playSound(String sound, float volume, float pitch) {
        if (!modules.getButton(scriptName, "Sounds")) return;
        try {
            client.playSound(sound, volume, pitch);
        } catch (Exception e) {
        }
    }

    void playSoundAt(String name, float volume, float pitch, Vec3 point) {
        if (!modules.getButton(scriptName, "Sounds")) return;
        if (point == null) {
            playSound(name, volume, pitch);
            return;
        }
        Entity player = client.getPlayer();
        double dist = 0;
        if (player != null) {
            Vec3 pos = player.getPosition();
            double dx = point.x - pos.x, dy = point.y - (pos.y + player.getEyeHeight()), dz = point.z - pos.z;
            dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        if (dist >= SOUND_RANGE) return;
        double falloff = 1.0 - dist / SOUND_RANGE;
        float scaledVolume = (float) (volume * falloff * falloff);
        float finalVolume = scaledVolume + (float) (dist / 16.0);
        if (finalVolume > 4.0f) finalVolume = 4.0f;
        try {
            world.playSound(name, finalVolume, pitch, point.x, point.y, point.z);
        } catch (Exception e) {
            playSound(name, volume, pitch);
        }
    }

    String format(double value) {
        return "" + util.round(value, 2);
    }

    String formatBlockPos(Vec3 pos) {
        return (int) pos.x + ", " + (int) pos.y + ", " + (int) pos.z;
    }

    enum ModeCourt {
        FREE_STYLE("Free Style"), HALF_COURT("Half Court"), FULL_COURT("Full Court");

        final String label;

        ModeCourt(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum ModeHoldSide {
        LEFT("Left"), RIGHT("Right");

        final String label;

        ModeHoldSide(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public RavenBasketball() {
        super("basketball", "Holographic Basketball", null);
        raven_onLoad();
    }

    @Override
    protected void onEnable() {
        super.onEnable();
        if (mc.player == null) return;
        raven_onEnable();
    }

    @Override
    protected void onDisable() {
        super.onDisable();
        if (mc.player == null) return;
        raven_onDisable();
    }

    @Subscribe
    private void ev_onKey(final wtf.opal.event.impl.press.KeyPressEvent event) {
        if (mc.player == null) return;
        final int code = event.getInteractionCode();
        final String name = org.lwjgl.glfw.GLFW.glfwGetKeyName(code, 0);
        raven_onKey(name == null ? "" : name.toUpperCase(), lwjgl(code), true, mc.gui.screen() != null);
    }

    @Subscribe
    private void ev_onPreUpdate(final wtf.opal.event.impl.game.PreGameTickEvent event) {
        if (mc.player == null) return;
        raven_onPreUpdate();
    }

    @Subscribe
    private void ev_onChat(final wtf.opal.event.impl.game.chat.ChatReceivedEvent event) {
        if (!raven_onChat(event.getText().getString(), 0)) event.setCancelled();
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

    @Subscribe
    private void ev_onRenderTick(final wtf.opal.event.impl.render.Render2DEvent event) {
        if (mc.player == null) return;
        render.begin2D();
        render.in2D = true;
        try {
            raven_onRenderTick(event.tickDelta());
        } finally {
            render.in2D = false;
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
        public final boolean isUser;

        Entity(final net.minecraft.world.entity.Entity e) {
            raw = e;
            entityId = e.getId();
            type = e.getClass().getSimpleName();
            isUser = e == mc.player;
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

    static final String[] PACKETS = {
        "ServerboundKeepAlivePacket", "C00PacketKeepAlive", "ServerboundChatPacket", "C01PacketChatMessage", "ServerboundChatCommandPacket", "C01PacketChatMessage",
        "ServerboundAttackPacket", "C02PacketUseEntity", "ServerboundInteractPacket", "C02PacketUseEntity", "StatusOnly", "C03PacketPlayer", "Pos", "C04PacketPlayerPosition",
        "Rot", "C05PacketPlayerLook", "PosRot", "C06PacketPlayerPosLook", "ServerboundPlayerActionPacket", "C07PacketPlayerDigging",
        "ServerboundUseItemOnPacket", "C08PacketPlayerBlockPlacement", "ServerboundUseItemPacket", "C08PacketPlayerBlockPlacement", "ServerboundSetCarriedItemPacket", "C09PacketHeldItemChange",
        "ServerboundSwingPacket", "C0APacketAnimation", "ServerboundPlayerCommandPacket", "C0BPacketEntityAction", "ServerboundPlayerInputPacket", "C0BPacketEntityAction",
        "ServerboundContainerClosePacket", "C0DPacketCloseWindow", "ServerboundContainerClickPacket", "C0EPacketClickWindow", "ServerboundPongPacket", "C0FPacketConfirmTransaction",
        "ServerboundPlayerAbilitiesPacket", "C13PacketPlayerAbilities", "ServerboundClientCommandPacket", "C16PacketClientStatus",
        "ClientboundKeepAlivePacket", "S00PacketKeepAlive", "ClientboundLoginPacket", "S01PacketJoinGame", "ClientboundSystemChatPacket", "S02PacketChat", "ClientboundPlayerChatPacket", "S02PacketChat",
        "ClientboundSetTimePacket", "S03PacketTimeUpdate", "ClientboundSetHealthPacket", "S06PacketUpdateHealth", "ClientboundRespawnPacket", "S07PacketRespawn",
        "ClientboundPlayerPositionPacket", "S08PacketPlayerPosLook", "ClientboundSetHeldSlotPacket", "S09PacketHeldItemChange", "ClientboundAnimatePacket", "S0BPacketAnimation",
        "ClientboundAddEntityPacket", "S0EPacketSpawnObject", "ClientboundSetEntityMotionPacket", "S12PacketEntityVelocity", "ClientboundRemoveEntitiesPacket", "S13PacketDestroyEntities",
        "ClientboundTeleportEntityPacket", "S18PacketEntityTeleport", "ClientboundEntityPositionSyncPacket", "S18PacketEntityTeleport", "ClientboundEntityEventPacket", "S19PacketEntityStatus",
        "ClientboundBlockUpdatePacket", "S23PacketBlockChange", "ClientboundBlockDestructionPacket", "S25PacketBlockBreakAnim", "ClientboundExplodePacket", "S27PacketExplosion",
        "ClientboundSoundPacket", "S29PacketSoundEffect", "ClientboundLevelParticlesPacket", "S2APacketParticles", "ClientboundGameEventPacket", "S2BPacketChangeGameState",
        "ClientboundOpenScreenPacket", "S2DPacketOpenWindow", "ClientboundContainerClosePacket", "S2EPacketCloseWindow", "ClientboundContainerSetSlotPacket", "S2FPacketSetSlot",
        "ClientboundContainerSetContentPacket", "S30PacketWindowItems", "ClientboundPingPacket", "S32PacketConfirmTransaction", "ClientboundPlayerAbilitiesPacket", "S39PacketPlayerAbilities",
        "ClientboundDisconnectPacket", "S40PacketDisconnect", "ClientboundSetTitleTextPacket", "S45PacketTitle", "ClientboundSetSubtitleTextPacket", "S45PacketTitle",
        "ClientboundTabListPacket", "S47PacketPlayerListHeaderFooter"
    };

    static String legacy(final net.minecraft.network.protocol.Packet<?> p) {
        final String n = p.getClass().getSimpleName();
        for (int i = 0; i < PACKETS.length; i += 2) if (PACKETS[i].equals(n)) return PACKETS[i + 1];
        return n;
    }

    public static class CPacket {
        public final net.minecraft.network.protocol.Packet<?> raw;
        public String name;

        CPacket(final net.minecraft.network.protocol.Packet<?> p, final String n) {
            raw = p;
            name = n;
        }

        static CPacket wrap(final net.minecraft.network.protocol.Packet<?> p) {
            if (p instanceof net.minecraft.network.protocol.game.ServerboundMovePlayerPacket m) {
                final C03 c = new C03(m.isOnGround());
                c.raw2 = m;
                c.name = legacy(m);
                c.rotating = m.hasRotation();
                c.moving = m.hasPosition();
                if (m.hasPosition()) c.position = new Vec3(m.getX(0), m.getY(0), m.getZ(0));
                c.x = m.getX(0);
                c.y = m.getY(0);
                c.z = m.getZ(0);
                c.yaw = m.getYRot(0);
                c.pitch = m.getXRot(0);
                return c;
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundChatPacket m) return new C01(m.message(), p);
            if (p instanceof net.minecraft.network.protocol.game.ServerboundSwingPacket) return new C0A(p);
            if (p instanceof net.minecraft.network.protocol.game.ServerboundAttackPacket m) {
                final C02 c = new C02(mc.level == null ? null : Entity.of(mc.level.getEntity(m.entityId())), "ATTACK", null);
                c.id = m.entityId();
                return c;
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundInteractPacket m) {
                final C02 c = new C02(mc.level == null ? null : Entity.of(mc.level.getEntity(m.entityId())), m.location() == null ? "INTERACT" : "INTERACT_AT", Vec3.of(m.location()));
                c.id = m.entityId();
                return c;
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundUseItemOnPacket m) {
                final net.minecraft.world.phys.BlockHitResult h = m.getHitResult();
                final net.minecraft.core.BlockPos b = h.getBlockPos();
                final net.minecraft.world.phys.Vec3 l = h.getLocation();
                return new C08(mc.player == null ? null : ItemStack.of(mc.player.getItemInHand(m.getHand())), new Vec3(b.getX(), b.getY(), b.getZ()), h.getDirection().get3DDataValue(), new Vec3(l.x - b.getX(), l.y - b.getY(), l.z - b.getZ()));
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundUseItemPacket m) {
                return new C08(mc.player == null ? null : ItemStack.of(mc.player.getItemInHand(m.getHand())), new Vec3(-1, -1, -1), 255, new Vec3(0, 0, 0));
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket m) {
                final String a = m.getAction().name();
                return new C0B(a.equals("START_RIDING_JUMP") ? "RIDING_JUMP" : a, m.getData());
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerInputPacket m) {
                return new C0B(m.input().shift() ? "START_SNEAKING" : "STOP_SNEAKING", 0);
            }
            if (p instanceof net.minecraft.network.protocol.game.ServerboundPlayerActionPacket m) {
                final net.minecraft.core.BlockPos b = m.getPos();
                final C07 c = new C07(new Vec3(b.getX(), b.getY(), b.getZ()), m.getAction().name(), m.getDirection().name());
                c.original = m;
                return c;
            }
            return new CPacket(p, legacy(p));
        }

        net.minecraft.network.protocol.Packet<?> build() {
            return raw;
        }
    }

    public static class C01 extends CPacket {
        public String message;

        public C01(final String message) { this(message, null); }

        C01(final String message, final net.minecraft.network.protocol.Packet<?> p) {
            super(p, "C01PacketChatMessage");
            this.message = message;
        }
    }

    public static class C03 extends CPacket {
        net.minecraft.network.protocol.game.ServerboundMovePlayerPacket raw2;
        public double x, y, z;
        public Vec3 position;
        public float yaw, pitch;
        public boolean ground;
        boolean rotating;
        public boolean moving;

        public C03(final boolean ground) {
            super(null, "C03PacketPlayer");
            this.ground = ground;
        }

        public C03(final Vec3 position, final boolean ground) {
            this(ground);
            name = "C04PacketPlayerPosition";
            this.position = position;
            moving = true;
        }

        public C03(final float yaw, final float pitch, final boolean ground) {
            this(ground);
            name = "C05PacketPlayerLook";
            this.yaw = yaw;
            this.pitch = pitch;
            rotating = true;
        }

        public C03(final Vec3 position, final float yaw, final float pitch, final boolean ground) {
            this(yaw, pitch, ground);
            name = "C06PacketPlayerPosLook";
            this.position = position;
            moving = true;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            final boolean h = mc.player != null && mc.player.horizontalCollision;
            if (position != null && rotating) return new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(position.x, position.y, position.z, yaw, pitch, ground, h);
            if (position != null) return new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(position.x, position.y, position.z, ground, h);
            if (rotating) return new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot(yaw, pitch, ground, h);
            return new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.StatusOnly(ground, h);
        }
    }

    public static class C02 extends CPacket {
        int id = -1;
        public Entity entity;
        public String action;
        public Vec3 hitVec;

        public C02(final Entity entity, final String action, final Vec3 hitVec) {
            super(null, "C02PacketUseEntity");
            this.entity = entity;
            this.action = action;
            this.hitVec = hitVec;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            final int target = entity != null ? entity.entityId : id;
            if ("ATTACK".equalsIgnoreCase(action)) return new net.minecraft.network.protocol.game.ServerboundAttackPacket(target);
            final net.minecraft.world.phys.Vec3 at = hitVec == null ? net.minecraft.world.phys.Vec3.ZERO : mcv(hitVec);
            return new net.minecraft.network.protocol.game.ServerboundInteractPacket(target, net.minecraft.world.InteractionHand.MAIN_HAND, at, mc.player != null && mc.player.isShiftKeyDown());
        }
    }

    public static class C08 extends CPacket {
        public ItemStack itemStack;
        public Vec3 position, offset;
        public int direction;

        public C08(final ItemStack itemStack, final Vec3 position, final int direction, final Vec3 offset) {
            super(null, "C08PacketPlayerBlockPlacement");
            this.itemStack = itemStack;
            this.position = position;
            this.direction = direction;
            this.offset = offset;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            if (position == null || direction < 0 || direction > 5) {
                final float yaw = mc.player == null ? 0 : mc.player.getYRot(), pitch = mc.player == null ? 0 : mc.player.getXRot();
                return new net.minecraft.network.protocol.game.ServerboundUseItemPacket(net.minecraft.world.InteractionHand.MAIN_HAND, 0, yaw, pitch);
            }
            final net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(position.x, position.y, position.z);
            final Vec3 o = offset == null ? new Vec3(0.5, 0.5, 0.5) : offset;
            final net.minecraft.world.phys.BlockHitResult h = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(b.getX() + o.x, b.getY() + o.y, b.getZ() + o.z), net.minecraft.core.Direction.from3DDataValue(direction), b, false);
            return new net.minecraft.network.protocol.game.ServerboundUseItemOnPacket(net.minecraft.world.InteractionHand.MAIN_HAND, h, 0);
        }
    }

    public static class C0B extends CPacket {
        public String action;
        public int horsePower;

        public C0B(final String action, final int horsePower) {
            super(null, "C0BPacketEntityAction");
            this.action = action;
            this.horsePower = horsePower;
        }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            final String a = action.toUpperCase(Locale.ROOT);
            if (a.equals("START_SNEAKING") || a.equals("STOP_SNEAKING")) {
                final net.minecraft.client.Options o = mc.options;
                return new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(new net.minecraft.world.entity.player.Input(o.keyUp.isDown(), o.keyDown.isDown(), o.keyLeft.isDown(), o.keyRight.isDown(), o.keyJump.isDown(), a.equals("START_SNEAKING"), mc.player != null && mc.player.isSprinting()));
            }
            final net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action act = net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.valueOf(a.equals("RIDING_JUMP") ? "START_RIDING_JUMP" : a);
            return new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player, act, horsePower);
        }
    }

    public static class C07 extends CPacket {
        net.minecraft.network.protocol.game.ServerboundPlayerActionPacket original;
        public Vec3 position;
        public String status, facing;

        public C07(final Vec3 position, final String status, final String facing) {
            super(null, "C07PacketPlayerDigging");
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

        C0A(final net.minecraft.network.protocol.Packet<?> p) { super(p, "C0APacketAnimation"); }

        @Override
        net.minecraft.network.protocol.Packet<?> build() {
            return new net.minecraft.network.protocol.game.ServerboundSwingPacket(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    public static class SPacket {
        public final net.minecraft.network.protocol.Packet<?> raw;
        public String name;

        SPacket(final net.minecraft.network.protocol.Packet<?> p) {
            raw = p;
            name = p == null ? "" : legacy(p);
        }

        static SPacket wrap(final net.minecraft.network.protocol.Packet<?> p) {
            if (p instanceof net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket m) {
                final net.minecraft.core.BlockPos b = m.getPos();
                return new S23(new Vec3(b.getX(), b.getY(), b.getZ()), new Block(m.getBlockState(), b));
            }
            return new SPacket(p);
        }
    }

    public static class S23 extends SPacket {
        public Vec3 position;
        public Block block;

        public S23(final Vec3 position, final Block block) {
            super(null);
            name = "S23PacketBlockChange";
            this.position = position;
            this.block = block;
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
        public void registerColor(final String name, final int r, final int g, final int b) {
            final int rgb = 0xFF000000 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
            final wtf.opal.client.feature.module.setting.impl.ColorSetting setting = new wtf.opal.client.feature.module.setting.impl.ColorSetting(name, rgb);
            setting.applyValue(rgb);
            registerSettings(setting);
        }
        public void registerColor(final String group, final String name, final int r, final int g, final int b) { registerColor(name, r, g, b); }
        public int getColor(final String module, final String name) { return findSetting(module, name) instanceof wtf.opal.client.feature.module.setting.impl.ColorSetting c ? c.getValue() & 0xFFFFFF : 0; }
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
        public String getSliderString(final String module, final String name) {
            final wtf.opal.client.feature.module.setting.Setting<?> s = findSetting(module, name);
            if (s instanceof NumberSetting n) {
                final double v = n.getValue();
                return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
            }
            if (s instanceof wtf.opal.client.feature.module.setting.impl.mode.ModeSetting<?> m) return String.valueOf(m.getValue());
            return "";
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
        public void swingReset() { mc.player.swinging = false; mc.player.swingTime = 0; mc.player.resetAttackStrengthTicker(); }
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
        public boolean placeBlock(final Vec3 target, final String side, final Vec3 hitVec) {
            if (mc.player == null || mc.gameMode == null || target == null) return false;
            final net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(target.x, target.y, target.z);
            final net.minecraft.core.Direction dir = side == null ? net.minecraft.core.Direction.UP : net.minecraft.core.Direction.valueOf(side.toUpperCase(Locale.ROOT));
            final net.minecraft.world.phys.Vec3 hit = hitVec == null ? net.minecraft.world.phys.Vec3.atCenterOf(pos) : mcv(hitVec);
            final net.minecraft.world.InteractionResult r = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(hit, dir, pos, false));
            if (r.consumesAction()) swing();
            return r.consumesAction();
        }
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
        public Object[] raycastBlock(final double distance) { return raycastBlock(distance, mc.player.getYRot(), mc.player.getXRot()); }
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

        public void showGui() { mc.gui.setScreen(new EmptyGuiScreen()); }

        final List<Object[]> texts = new ArrayList<>();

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
            texts.add(new Object[]{util.strip(text), x, y, size, color, shadow});
        }
        public void text(final String text, final float x, final float y, final double size, final int color, final boolean shadow) { text2d(text, x, y, (float) size, color, shadow); }
        public void text(final String text, final float x, final float y, final int color, final boolean shadow) { text2d(text, x, y, 1, color, shadow); }
        void flush(final net.minecraft.client.gui.GuiGraphicsExtractor g) {
            for (final Object[] t : texts) {
                final float size = (float) t[3];
                g.pose().pushMatrix();
                g.pose().translate((float) t[1], (float) t[2]);
                g.pose().scale(size, size);
                g.text(mc.font, (String) t[0], 0, 0, (int) t[4], (boolean) t[5]);
                g.pose().popMatrix();
            }
            texts.clear();
        }
        public int getFontHeight() { return mc.font.lineHeight; }
        public int getFontWidth(final String text) { return mc.font.width(util.strip(text)); }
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
        public double[] getRotations() { return mc.player == null ? new double[]{0, 0} : new double[]{mc.player.getYRot(), mc.player.getXRot()}; }
        public double[] getCameraRotations() { final net.minecraft.client.Camera c = mc.gameRenderer.mainCamera(); return new double[]{c.yRot(), c.xRot()}; }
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
        public void color(final int r, final int g, final int b, final int a) { color(r / 255.0, g / 255.0, b / 255.0, a / 255.0); }
        public void resetColor() { color(1.0, 1.0, 1.0, 1.0); }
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

    static final class EmptyGuiScreen extends net.minecraft.client.gui.screens.Screen {
        EmptyGuiScreen() { super(net.minecraft.network.chat.Component.empty()); }
    }

    public final class Config {
        final java.io.File file = new java.io.File(wtf.opal.client.Constants.DIRECTORY, "raven_config.properties");

        synchronized Properties read() {
            final Properties p = new Properties();
            if (file.exists()) try (final java.io.InputStream in = new java.io.FileInputStream(file)) { p.load(in); } catch (final java.io.IOException ignored) { }
            return p;
        }

        public synchronized String get(final String key) { return read().getProperty(key, ""); }
        public synchronized void set(final String key, final String value) {
            final Properties p = read();
            p.setProperty(key, value == null ? "" : value);
            file.getParentFile().mkdirs();
            try (final java.io.OutputStream out = new java.io.FileOutputStream(file)) { p.store(out, null); } catch (final java.io.IOException ignored) { }
        }
        public synchronized void remove(final String key) {
            final Properties p = read();
            p.remove(key);
            try (final java.io.OutputStream out = new java.io.FileOutputStream(file)) { p.store(out, null); } catch (final java.io.IOException ignored) { }
        }
    }

    public final class World {
        public boolean exists() { return mc.level != null && mc.player != null; }
        public void playSound(final String name, final double volume, final double pitch, final double x, final double y, final double z) {
            if (mc.level == null) return;
            final String n = sound(name);
            final net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.parse(n.contains(":") ? n : "minecraft:" + n);
            mc.level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id), net.minecraft.sounds.SoundSource.PLAYERS, (float) volume, (float) pitch, false);
        }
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
        public boolean isKeyDown(final int key) { final int g = glfw(key); return g > 0 && org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().handle(), g) == 1; }
        public boolean isMouseDown(final int button) { return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(), button) == 1; }
        public int getKeycode(final String key) {
            final net.minecraft.client.KeyMapping m = map(key);
            if (m != null) { final com.mojang.blaze3d.platform.InputConstants.Key b = com.mojang.blaze3d.platform.InputConstants.getKey(m.saveString()); return b.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM ? lwjgl(b.getValue()) : 0; }
            final String k = key.toUpperCase(Locale.ROOT);
            if (k.length() == 1) return lwjgl(k.charAt(0));
            try { return lwjgl(org.lwjgl.glfw.GLFW.class.getField("GLFW_KEY_" + k).getInt(null)); } catch (final Exception e) { return 0; }
        }
        public int getKeyIndex(final String key) { return getKeycode(key); }
        public int getKeyCode(final String key) { return getKeycode(key); }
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
