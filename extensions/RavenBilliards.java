import wtf.opal.client.feature.extension.Extension;
import wtf.opal.client.feature.module.setting.impl.BindSetting;
import wtf.opal.client.feature.module.setting.impl.bool.BooleanSetting;
import wtf.opal.client.feature.module.setting.impl.number.NumberSetting;
import wtf.opal.event.subscriber.Subscribe;

import java.util.*;

import static wtf.opal.client.Constants.mc;

public final class RavenBilliards extends Extension {

    final String scriptName = "Billiards";
    final Modules modules = new Modules();
    final Client client = new Client();
    final Render render = new Render();
    final World world = new World();
    final Keybinds keybinds = new Keybinds();
    final Util util = new Util();
    final Inventory inventory = new Inventory();
    final Gl gl = new Gl();

    double startX = 0, startY = 0, startZ = 0;
    boolean isSpawned = false;

    double tW = 10.0, tL = 20.0; 
    double inW = 0.5, outW = 0.4, cH = 0.35; 
    double tH = 0.6; 

    double r = 0.70; 
    double gap = 0.8; 
    double bRadius = 0.23; 

    double[][] balls; 
    double[][] confetti; 

    int gameState = 0; 
    double chargePower = 0;
    double smoothCharge = 0; 

    boolean wasMiddleDown = false;
    boolean wasJumpDown = false;
    boolean wasSneakDown = false;
    int lockedSlot = -1;

    boolean myTurn = true;
    int myID = -1;
    boolean isHost = false;

    double hitX = 0, hitZ = 0;
    boolean placementValid = false;

    boolean pocketedRegular = false;
    boolean pocketedCue = false;
    boolean pocketedEight = false;

    boolean turnIsHost = true;
    int botTimer = 0;

    String winMessage = "";
    long winMessageUntil = 0;

    String myName = "";
    String hostName = "";
    String guestName = "";

    String spawnKey = "P";

    void raven_onLoad() {
        modules.registerMode("Mode", ModeMode.values()[Math.max(0, Math.min(ModeMode.values().length - 1, (int) (0)))]);
        modules.registerMode("Bot Intelligence", ModeBotIntelligence.values()[Math.max(0, Math.min(ModeBotIntelligence.values().length - 1, (int) (1)))]);
        modules.registerSlider("Table Length", " blocks", 20.0, 5.0, 25.0, 1.0);
        modules.registerSlider("Table Width", " blocks", 10.0, 5.0, 20.0, 1.0);
    }

    void raven_onEnable() {
        if (myID == -1) {
            myID = util.randomInt(100000, 999999);
        }
        myName = client.getUser();
        isSpawned = false;
    }

    void raven_onDisable() {
        if (isSpawned && isMultiplayer()) {
            client.chat("/pc !BLD_RM " + myID + " " + (isHost ? "1" : "0"));
        }
        isSpawned = false;
        confetti = null;
    }

    boolean isMultiplayer() {
        return modules.getSliderString(scriptName, "Mode").startsWith("Multiplayer");
    }

    boolean isHostMode() {
        return modules.getSliderString(scriptName, "Mode").equals("Multiplayer (Host)");
    }

    boolean isGuestMode() {
        return modules.getSliderString(scriptName, "Mode").equals("Multiplayer (Guest)");
    }

    boolean isSingleplayer() {
        return modules.getSliderString(scriptName, "Mode").equals("Singleplayer");
    }

    boolean isBotMode() {
        return modules.getSliderString(scriptName, "Mode").equals("Bots");
    }

    void raven_onKey(String keyName, int keyCode, boolean state, boolean inGui) {
        if (state && !inGui && keyName.equalsIgnoreCase(spawnKey)) {
            if (isGuestMode()) {
                client.print(util.color("&7[&dBLD&7] &cYou are in Guest mode. Wait for the host to spawn the table!"));
                return;
            }

            Entity player = client.getPlayer();
            if (player != null) {
                tL = modules.getSlider(scriptName, "Table Length");
                tW = modules.getSlider(scriptName, "Table Width");

                Vec3 pos = player.getPosition();
                double tempX = Math.floor(pos.x);
                double tempY = Math.floor(pos.y);
                double tempZ = Math.floor(pos.z);
            
                if (!checkCollision(tempX, tempY, tempZ)) {
                    client.print(util.color("&7[&dBLD&7] &cNot enough space!"));
                    return; 
                }

                startX = tempX; startY = tempY; startZ = tempZ;

                if (isSingleplayer()) {
                    isHost = true;
                    hostName = myName;
                    guestName = "";
                    myTurn = true;
                } else if (isBotMode()) {
                    isHost = true;
                    hostName = myName;
                    guestName = modules.getSliderString(scriptName, "Bot Intelligence") + " (Bot)";
                    myTurn = true;
                } else if (isHostMode()) {
                    isHost = true;
                    hostName = myName;
                    guestName = "Guest";
                    myTurn = true;
                }
            
                spawnTable(startX, startY, startZ);

                if (isHostMode()) {
                    client.chat("/pc !BLD_SP " + myID + " " + startX + " " + startY + " " + startZ + " " + myName + " " + tW + " " + tL);
                }
            }
            return;
        }

        if (state && !inGui && gameState == 1 && lockedSlot != -1 && keyName.length() == 1) {
            char c = keyName.charAt(0);
            if (c >= '1' && c <= '9') lockedSlot = c - '1'; 
        }
    }

    boolean raven_onPacketSent(CPacket packet) {
        if (packet instanceof C01) {
            C01 c01 = (C01) packet;
            if (c01.message.startsWith("!")) {
                if (c01.message.toLowerCase().startsWith("!bld spawn ")) {
                    String[] parts = c01.message.split(" ");
                    if (parts.length >= 3) {
                        spawnKey = parts[2].toUpperCase();
                        client.print(util.color("&7[&dBLD&7] &fSpawn keybind set to: &d" + spawnKey));
                    }
                } else {
                    client.print(util.color("&7[&dBLD&7] &cFailsafe triggered! Message was not sent into the chat!"));
                }
                return false;
            }
        }
        return true;
    }

    boolean raven_onChat(String msg, int type) {
        if (!isMultiplayer()) return true;

        String clean = util.strip(msg);

        if (clean.contains("!BLD_")) {
            try {
                String commandBlock = clean.substring(clean.indexOf("!BLD_"));
                String[] args = commandBlock.split(" ");

                if (args.length < 2) return true;
            
                int msgID = Integer.parseInt(args[1]);
            
                if (msgID == myID) {
                    return false; 
                }

                if (args[0].equals("!BLD_RM")) {
                    isSpawned = false;
                    if (args.length > 2 && args[2].equals("0")) {
                        client.print(util.color("&7[&dBLD&7] &f" + guestName + " turned off the module"));
                    } else {
                        client.print(util.color("&7[&dBLD&7] &f" + hostName + " turned off the module"));
                    }
                    return false;
                }

                if (args[0].equals("!BLD_SP")) {
                    if (!isGuestMode()) return false;
                
                    isHost = false;
                    startX = Double.parseDouble(args[2]);
                    startY = Double.parseDouble(args[3]);
                    startZ = Double.parseDouble(args[4]);
                    if (args.length > 5) hostName = args[5];
                    if (args.length >= 8) {
                        tW = Double.parseDouble(args[6]);
                        tL = Double.parseDouble(args[7]);
                    }
                    spawnTable(startX, startY, startZ);
                    myTurn = false; 
                    guestName = myName;
                    client.chat("/pc !BLD_JN " + myID + " " + args[1] + " " + myName);
                    return false; 
                }

                if (args[0].equals("!BLD_JN")) {
                    if (!isHostMode()) return false;
                
                    int targetHost = Integer.parseInt(args[2]);
                    if (targetHost == myID) {
                        if (args.length > 3) guestName = args[3];
                        client.print(util.color("&7[&dBLD&7] &f" + guestName + " joined your game!"));
                    }
                    return false;
                }

                if (args[0].equals("!BLD_SH")) {
                    double dx = Double.parseDouble(args[2]);
                    double dz = Double.parseDouble(args[3]);
                    balls[0][7] = dx;
                    balls[0][8] = dz;
                    pocketedRegular = false;
                    pocketedCue = false; pocketedEight = false;
                    gameState = 2; 
                    myTurn = true; 
                    client.playSound("entity.arrow.shoot", 1.0f, 1.0f);
                    return false;
                }

                if (args[0].equals("!BLD_PL")) {
                    double px = Double.parseDouble(args[2]);
                    double pz = Double.parseDouble(args[3]);
                    balls[0][0] = px;
                    balls[0][1] = startY + tH + 0.05 + bRadius;
                    balls[0][2] = pz;
                    balls[0][7] = 0; balls[0][8] = 0; balls[0][9] = 1; balls[0][17] = 0;
                    balls[0][10] = px; balls[0][11] = pz;
                    gameState = 0;
                    return false;
                }

                if (args[0].equals("!BLD_WN")) {
                    String wName = args.length > 2 ? args[2] : "Someone";
                    winMessage = wName + " has won the game!";
                    winMessageUntil = client.time() + 5000;
                    isSpawned = false;
                    return false;
                }

            } catch (Exception e) {}
        }
        return true;
    }

    int[] getColorForNum(int num) {
        if (num == 8) return new int[]{30, 30, 30}; 
        int r = 255, g = 255, b = 255;
        if (num == 1) { r = 240; g = 200; b = 20; } 
        else if (num == 2) { r = 20; g = 50; b = 220; } 
        else if (num == 3) { r = 220; g = 20; b = 20; } 
        else if (num == 4) { r = 100; g = 20; b = 150; } 
        else if (num == 5) { r = 255; g = 100; b = 20; } 
        else if (num == 6) { r = 20; g = 150; b = 20; } 
        else if (num == 7) { r = 120; g = 40; b = 20; } 
        return new int[]{r, g, b};
    }

    void spawnTable(double sX, double sY, double sZ) {
        double tableX = sX + outW + inW;
        double tableZ = sZ + outW + inW;
        double py = sY + tH;
        double ballY = py + 0.05 + bRadius;
        double cX = tableX + (tW/2); 

        pocketedRegular = false;
        pocketedCue = false;
        pocketedEight = false;
        turnIsHost = true;
        winMessage = "";
        winMessageUntil = 0;
        botTimer = 0;
    
        if (isSingleplayer() || isBotMode()) {
            myTurn = true;
        } else {
            myTurn = isHost;
        }

        balls = new double[9][18];
        balls[0] = new double[]{cX, ballY, tableZ + (tL*0.75), 255, 255, 255, 0, 0, 0, 1, cX, tableZ + (tL*0.75), 0, 0, 0, 0, 0, 0};
    
        int[] numbers = {1, 2, 3, 4, 8, 5, 6, 7};
        double d = bRadius * 2.01;
        double rowZ = d * 0.866;
        double startZRack = tableZ + (tL*0.25);
    
        double[][] positions = {
            {0, 0},
            {-0.5, 1}, {0.5, 1},
            {-1, 2}, {0, 2}, {1, 2},
            {-0.5, 3}, {0.5, 3}
        };

        for(int i = 0; i < 8; i++) {
            double bx = cX + positions[i][0] * d;
            double bz = startZRack - positions[i][1] * rowZ;
            int num = numbers[i];
            int[] c = getColorForNum(num);
            balls[i+1] = new double[]{bx, ballY, bz, c[0], c[1], c[2], num, 0, 0, 1, bx, bz, 0, 0, 0, 0, 0, 0};
        }

        confetti = new double[500][16]; 
        isSpawned = true;
        gameState = 0;
    }

    boolean raven_onMouse(int button, boolean state, int mouseX, int mouseY) {
        if (gameState == 1 && button == -1) {
            if (state) {
                chargePower += 3.0;
                if (chargePower > 100) chargePower = 100;
            } else {
                chargePower -= 3.0;
                if (chargePower < 1) chargePower = 1;
            }
            return false; 
        }
        return true;
    }

    boolean checkCollision(double x, double y, double z) {
        double bW = tW + (inW*2) + (outW*2), bL = tL + (inW*2) + (outW*2);
        int airFloorCount = 0, blockCount = 0;
        for(int ix = (int)x; ix <= (int)(x+bW); ix += 2) {
            for(int iz = (int)z; iz <= (int)(z+bL); iz += 2) {
                Block floor = world.getBlockAt(ix, (int)y - 1, iz);
                if(floor == null || floor.name.contains("air")) airFloorCount++;
                blockCount++;
            }
        }
        if(airFloorCount > blockCount / 2) return false;
        for(int ix = (int)x; ix <= (int)(x+bW); ix++) {
            for(int iy = (int)y; iy <= (int)(y+1); iy++) {
                for(int iz = (int)z; iz <= (int)(z+bL); iz++) {
                    Block b = world.getBlockAt(ix, iy, iz);
                    if(b != null && !b.name.contains("air") && !b.name.contains("tallgrass") && !b.name.contains("flower") && !b.name.contains("water")) return false;
                }
            }
        }
        return true;
    }

    double distPointLine(double px, double pz, double l1x, double l1z, double l2x, double l2z) {
        double l2 = (l2x - l1x)*(l2x - l1x) + (l2z - l1z)*(l2z - l1z);
        if (l2 == 0) return Math.sqrt((px - l1x)*(px - l1x) + (pz - l1z)*(pz - l1z));
        double t = Math.max(0.0, Math.min(1.0, ((px - l1x)*(l2x - l1x) + (pz - l1z)*(l2z - l1z)) / l2));
        double projX = l1x + t * (l2x - l1x);
        double projZ = l1z + t * (l2z - l1z);
        return Math.sqrt((px - projX)*(px - projX) + (pz - projZ)*(pz - projZ));
    }

    void raven_onPreUpdate() {
        if (!isSpawned || balls == null) return;
        boolean guiOpen = !client.getScreen().equals("");
        if (guiOpen) {
            if (gameState == 1) { gameState = 0; chargePower = 0; smoothCharge = 0; lockedSlot = -1; }
        }

        boolean isMiddleDown = keybinds.isMouseDown(2);
        boolean isJumpDown = client.isJump();
        boolean isSneakDown = client.isSneak();
    
        if (gameState == 0 && isBotMode() && !myTurn) {
            botTimer++;
            if (botTimer > 40) {
                int[] validB = new int[9];
                int vC = 0;
                boolean oE = true;
                int eightIdx = -1;
            
                for (int i = 1; i < 9; i++) {
                    if (balls[i][17] == 0) {
                        if (balls[i][6] == 8) {
                            eightIdx = i;
                        } else {
                            validB[vC++] = i;
                            oE = false;
                        }
                    }
                }
            
                if (oE && eightIdx != -1) validB[vC++] = eightIdx;

                if (vC > 0) {
                    String diff = modules.getSliderString(scriptName, "Bot Intelligence");
                    double cx = balls[0][0], cz = balls[0][2];
                    double bestDx = 0, bestDz = 0, force = 0.5;
                
                    double tX = startX + outW + inW, tZ = startZ + outW + inW;
                    double[][] pcks = {
                        {tX, tZ}, {tX + tW, tZ}, {tX, tZ + tL/2}, 
                        {tX + tW, tZ + tL/2}, {tX, tZ + tL}, {tX + tW, tZ + tL}
                    };

                    if (diff.equals("Raven BS User")) {
                        int tIdx = validB[(int)(Math.random() * vC)];
                        double tx = balls[tIdx][0], tz = balls[tIdx][2];
                        int pIdx = (int)(Math.random() * 6);
                        double px = pcks[pIdx][0], pz = pcks[pIdx][1];
                    
                        double dx = px - tx, dz = pz - tz;
                        double dist = Math.sqrt(dx*dx + dz*dz);
                        double gx = tx - (dx/dist)*(bRadius*2);
                        double gz = tz - (dz/dist)*(bRadius*2);
                    
                        bestDx = gx - cx + (Math.random() - 0.5) * 1.5;
                        bestDz = gz - cz + (Math.random() - 0.5) * 1.5;
                        force = 0.4 + Math.random() * 0.6;
                    } else {
                        double bestScore = -9999;
                        boolean foundShot = false;
                    
                        for (int v = 0; v < vC; v++) {
                            int i = validB[v];
                            double tx = balls[i][0], tz = balls[i][2];
                        
                            for (int p = 0; p < 6; p++) {
                                double px = pcks[p][0], pz = pcks[p][1];
                                double dx = px - tx, dz = pz - tz;
                                double distTP = Math.sqrt(dx*dx + dz*dz);
                                if (distTP == 0) continue;
                            
                                double dirX = dx/distTP, dirZ = dz/distTP;
                                double gx = tx - dirX * (bRadius * 2.0);
                                double gz = tz - dirZ * (bRadius * 2.0);
                            
                                double cxG = gx - cx, czG = gz - cz;
                                double distCG = Math.sqrt(cxG*cxG + czG*czG);
                                if (distCG == 0) continue;
                            
                                double ctX = tx - cx, ctZ = tz - cz;
                                double distCT = Math.sqrt(ctX*ctX + ctZ*ctZ);
                                double dot = (ctX/distCT) * dirX + (ctZ/distCT) * dirZ;
                            
                                if (dot < -0.2) continue; 
                            
                                boolean blocked = false;
                                for (int j = 1; j < balls.length; j++) {
                                    if (j == i || balls[j][9] == 0 || balls[j][17] == 1) continue;
                                    double bx = balls[j][0], bz = balls[j][2];
                                    if (distPointLine(bx, bz, cx, cz, gx, gz) < bRadius * 2.0) blocked = true;
                                    if (distPointLine(bx, bz, tx, tz, px, pz) < bRadius * 2.0) blocked = true;
                                }
                                if (distPointLine(cx, cz, tx, tz, px, pz) < bRadius * 2.0) blocked = true;

                                if (blocked) continue;
                            
                                double score = dot * 10.0 - (distCG + distTP);
                                if (score > bestScore) {
                                    bestScore = score;
                                    bestDx = cxG;
                                    bestDz = czG;
                                    force = Math.min(1.0, 0.3 + (distCG + distTP) * 0.04);
                                    foundShot = true;
                                }
                            }
                        }
                    
                        if (!foundShot) {
                            int tIdx = validB[0];
                            double minDist = 9999;
                            for(int v=0; v<vC; v++) {
                                int i = validB[v];
                                double d = Math.sqrt(Math.pow(balls[i][0]-cx,2) + Math.pow(balls[i][2]-cz,2));
                                if(d < minDist) { minDist = d; tIdx = i; }
                            }
                            bestDx = balls[tIdx][0] - cx;
                            bestDz = balls[tIdx][2] - cz;
                            force = 0.5;
                        }
                    
                        if (diff.equals("Myau User")) {
                            bestDx += (Math.random() - 0.5) * 0.15;
                            bestDz += (Math.random() - 0.5) * 0.15;
                            force *= (0.8 + Math.random() * 0.4);
                        }
                    }
                
                    double len = Math.sqrt(bestDx*bestDx + bestDz*bestDz);
                    if (len > 0) { bestDx /= len; bestDz /= len; } else { bestDx = 1; bestDz = 0; }
                
                    balls[0][7] = bestDx * force * 1.5;
                    balls[0][8] = bestDz * force * 1.5;
                    pocketedRegular = false; pocketedCue = false; pocketedEight = false;
                    gameState = 2;
                    client.playSound("entity.arrow.shoot", 1.0f, 1.0f);
                }
                botTimer = 0;
            }
        } else if (gameState == 3 && isBotMode() && !myTurn) {
            botTimer++;
            if (botTimer > 30) {
                double nx = startX + outW + inW + tW/2;
                double nz = startZ + outW + inW + tL*0.75;
                balls[0][0] = nx; balls[0][1] = startY + tH + 0.05 + bRadius; balls[0][2] = nz;
                balls[0][7] = 0; balls[0][8] = 0; balls[0][9] = 1; balls[0][17] = 0;
                balls[0][10] = nx; balls[0][11] = nz; balls[0][12] = 0; balls[0][13] = 0; balls[0][16] = 0;
                gameState = 0;
                botTimer = 0;
            }
        }

        if (gameState == 3 && myTurn) {
            double pY = Math.toRadians(client.getPlayer().getYaw());
            double pP = Math.toRadians(client.getPlayer().getPitch());
            double dirX = -Math.sin(pY) * Math.cos(pP);
            double dirY = -Math.sin(pP);
            double dirZ = Math.cos(pY) * Math.cos(pP);

            Entity player = client.getPlayer();
            double cpx = player.getPosition().x;
            double cpy = player.getPosition().y + player.getEyeHeight();
            double cpz = player.getPosition().z;

            double planeY = startY + tH + 0.05 + bRadius;
        
            if (dirY < -0.01) {
                double tDist = (planeY - cpy) / dirY;
                hitX = cpx + dirX * tDist;
                hitZ = cpz + dirZ * tDist;
            
                placementValid = true;
                double tableX = startX + outW + inW;
                double tableZ = startZ + outW + inW;
                double minX = tableX + bRadius, maxX = tableX + tW - bRadius;
                double minZ = tableZ + bRadius, maxZ = tableZ + tL - bRadius;
            
                if (hitX < minX || hitX > maxX || hitZ < minZ || hitZ > maxZ) placementValid = false;
            
                if (placementValid) {
                    for (int i = 1; i < balls.length; i++) {
                        if (balls[i][9] == 1 && balls[i][17] == 0) {
                            double distSq = (hitX - balls[i][0]) * (hitX - balls[i][0]) + (hitZ - balls[i][2]) * (hitZ - balls[i][2]);
                            if (distSq <= (bRadius * 2.0) * (bRadius * 2.0)) {
                                placementValid = false; break;
                            }
                        }
                    }
                }
            
                if (placementValid) {
                    double[][] pockets = {
                        {tableX, tableZ}, {tableX + tW, tableZ}, {tableX, tableZ + tL/2}, 
                        {tableX + tW, tableZ + tL/2}, {tableX, tableZ + tL}, {tableX + tW, tableZ + tL}
                    };
                    for (int p = 0; p < 6; p++) {
                        double pdx = hitX - pockets[p][0], pdz = hitZ - pockets[p][1];
                        if (pdx*pdx + pdz*pdz < (r * 1.0)*(r * 1.0)) { 
                            placementValid = false; break;
                        }
                    }
                }
            } else {
                placementValid = false;
            }
        }

        boolean moving = false;
        if (gameState != 3) {
            for (int i = 0; i < balls.length; i++) {
                if (balls[i][9] == 1) {
                    if (balls[i][17] == 1 || Math.abs(balls[i][7]) > 0.0005 || Math.abs(balls[i][8]) > 0.0005) {
                        moving = true;
                        break;
                    }
                }
            }
        }

        if (gameState == 2 && !moving) {
            if (isSingleplayer()) {
                if (pocketedEight) {
                    int remaining = 0;
                    for (int i = 1; i < 9; i++) {
                        if (balls[i][17] == 0 && balls[i][6] != 8) remaining++;
                    }
                    if (remaining == 0 && !pocketedCue) {
                        winMessage = myName + " has won the game!";
                    } else {
                        winMessage = "You lost the game!";
                    }
                    winMessageUntil = client.time() + 5000;
                    isSpawned = false;
                    gameState = 0;
                } else {
                    if (pocketedCue) gameState = 3;
                    else gameState = 0;
                    myTurn = true;
                }
            } else {
                boolean shooterWasHost = turnIsHost;
                boolean isWin = false;
                boolean isLoss = false;

                if (pocketedEight) {
                    int remaining = 0;
                    for (int i = 1; i < 9; i++) {
                        if (balls[i][17] == 0 && balls[i][6] != 8) remaining++;
                    }
                    if (remaining == 0 && !pocketedCue) isWin = true;
                    else isLoss = true;

                    if (isWin) {
                        if ((isHost && shooterWasHost) || (!isHost && !shooterWasHost)) {
                            winMessage = myName + " has won the game!";
                            if (isMultiplayer()) client.chat("/pc !BLD_WN " + myID + " " + myName);
                        } else {
                            winMessage = (isHost ? guestName : hostName) + " has won the game!";
                        }
                    } else if (isLoss) {
                        if ((isHost && shooterWasHost) || (!isHost && !shooterWasHost)) {
                            winMessage = (isHost ? guestName : hostName) + " has won the game!";
                        } else {
                            winMessage = myName + " has won the game!";
                            if (isMultiplayer()) client.chat("/pc !BLD_WN " + myID + " " + myName);
                        }
                    }
                    if (winMessage.startsWith(" has")) winMessage = "Someone" + winMessage;
                    winMessageUntil = client.time() + 5000;
                    isSpawned = false;
                    gameState = 0;
                } else {
                    if (pocketedCue) {
                        turnIsHost = !turnIsHost;
                        gameState = 3; 
                    } else if (pocketedRegular) {
                        gameState = 0;
                    } else {
                        turnIsHost = !turnIsHost;
                        gameState = 0;
                    }
                
                    if (isBotMode()) {
                        myTurn = turnIsHost; 
                    } else {
                        myTurn = (isHost == turnIsHost);
                    }
                }
            }
        } else if (gameState == 0 || gameState == 1) {
            if (moving) {
                gameState = 2;
            }
        }

        if (!guiOpen) {
            if (gameState == 0 && myTurn) {
                if (isMiddleDown && !wasMiddleDown && balls[0][9] == 1 && balls[0][17] == 0) {
                    if (Math.abs(balls[0][7]) < 0.005 && Math.abs(balls[0][8]) < 0.005) {
                        gameState = 1; chargePower = 1; smoothCharge = 1; lockedSlot = inventory.getSlot(); 
                    }
                }
            } else if (gameState == 1 && myTurn) {
                if (lockedSlot != -1 && inventory.getSlot() != lockedSlot) inventory.setSlot(lockedSlot);

                if (isMiddleDown && !wasMiddleDown) { 
                    pocketedRegular = false;
                    pocketedCue = false; pocketedEight = false;

                    double playerYaw = render.getRotations()[0];
                    double dx = -Math.sin(Math.toRadians(playerYaw)), dz = Math.cos(Math.toRadians(playerYaw));
                    double force = (chargePower / 100.0) * 1.5; 
                
                    balls[0][7] = dx * force; 
                    balls[0][8] = dz * force;
                
                    if (isMultiplayer()) client.chat("/pc !BLD_SH " + myID + " " + (dx * force) + " " + (dz * force));
                
                    gameState = 2; 
                    myTurn = false; 
                    if (isSingleplayer()) myTurn = true; 
                
                    chargePower = 0; smoothCharge = 0; lockedSlot = -1;
                    client.playSound("entity.arrow.shoot", 1.0f, 1.0f); 
                } else if (isJumpDown && !wasJumpDown) { 
                    gameState = 0; chargePower = 0; smoothCharge = 0; lockedSlot = -1;
                }
            } else if (gameState == 3 && myTurn) {
                if ((isMiddleDown && !wasMiddleDown || isSneakDown && !wasSneakDown) && placementValid) {
                    balls[0][0] = hitX;
                    balls[0][1] = startY + tH + 0.05 + bRadius;
                    balls[0][2] = hitZ;
                    balls[0][7] = 0; balls[0][8] = 0; 
                    balls[0][9] = 1; balls[0][17] = 0;
                    balls[0][10] = hitX; balls[0][11] = hitZ;
                    balls[0][12] = 0; balls[0][13] = 0; balls[0][16] = 0;
                
                    if (isMultiplayer()) client.chat("/pc !BLD_PL " + myID + " " + hitX + " " + hitZ);
                    gameState = 0; 
                }
            }
        }

        if (gameState != 1) lockedSlot = -1;

        wasMiddleDown = isMiddleDown; 
        wasJumpDown = isJumpDown;
        wasSneakDown = isSneakDown;

        if (balls != null) {
            for (int i = 0; i < balls.length; i++) {
                balls[i][10] = balls[i][0]; balls[i][11] = balls[i][2];  
                balls[i][14] = balls[i][12]; balls[i][15] = balls[i][13]; 
            }

            for (int i = 0; i < balls.length; i++) {
                if (balls[i][9] == 0) continue;
                if (balls[i][17] == 1) {
                    balls[i][16] -= 0.035; balls[i][1] += balls[i][16]; 
                    balls[i][7] *= 0.85; balls[i][8] *= 0.85;
                    balls[i][0] += balls[i][7]; balls[i][2] += balls[i][8];

                    if (balls[i][1] < startY + tH - 0.5) {
                        if (i == 0) {
                            balls[0][7] = 0; balls[0][8] = 0; balls[0][16] = 0;
                            balls[0][12] = 0; balls[0][13] = 0; balls[0][17] = 0; 
                            balls[0][9] = 0; 
                            client.playSound("block.fire.extinguish", 1.0f, 1.0f); 
                        } else {
                            balls[i][9] = 0; client.playSound("entity.experience_orb.pickup", 1.0f, 1.0f); 
                        }
                    }
                }
            }

            int steps = 8;
            for (int s = 0; s < steps; s++) {
                for (int i = 0; i < balls.length; i++) {
                    if (balls[i][9] == 0 || balls[i][17] == 1) continue; 
                    balls[i][0] += balls[i][7] / steps; balls[i][2] += balls[i][8] / steps;
                    balls[i][7] *= 0.995; balls[i][8] *= 0.995;
                    if (Math.abs(balls[i][7]) < 0.0001) balls[i][7] = 0;
                    if (Math.abs(balls[i][8]) < 0.0001) balls[i][8] = 0;
                
                    double minX = startX + outW + inW + bRadius, maxX = startX + outW + inW + tW - bRadius;
                    double minZ = startZ + outW + inW + bRadius, maxZ = startZ + outW + inW + tL - bRadius;
                    if (balls[i][0] < minX) { balls[i][0] = minX; balls[i][7] *= -0.8; }
                    if (balls[i][0] > maxX) { balls[i][0] = maxX; balls[i][7] *= -0.8; }
                    if (balls[i][2] < minZ) { balls[i][2] = minZ; balls[i][8] *= -0.8; }
                    if (balls[i][2] > maxZ) { balls[i][2] = maxZ; balls[i][8] *= -0.8; }
                }
            
                for (int i = 0; i < balls.length; i++) {
                    if (balls[i][9] == 0 || balls[i][17] == 1) continue;
                    for (int j = i + 1; j < balls.length; j++) {
                        if (balls[j][9] == 0 || balls[j][17] == 1) continue;
                        double dx = balls[j][0] - balls[i][0], dz = balls[j][2] - balls[i][2];
                        double distSq = dx*dx + dz*dz, minDist = bRadius * 2;
                        if (distSq < minDist*minDist && distSq > 0.0001) {
                            double dist = Math.sqrt(distSq), overlap = minDist - dist;
                            double nx = dx / dist, nz = dz / dist;
                            balls[i][0] -= nx * overlap / 2.0; balls[i][2] -= nz * overlap / 2.0;
                            balls[j][0] += nx * overlap / 2.0; balls[j][2] += nz * overlap / 2.0;
                            double v1n = balls[i][7]*nx + balls[i][8]*nz, v2n = balls[j][7]*nx + balls[j][8]*nz;
                            balls[i][7] += (v2n - v1n) * nx; balls[i][8] += (v2n - v1n) * nz;
                            balls[j][7] += (v1n - v2n) * nx; balls[j][8] += (v1n - v2n) * nz;
                        }
                    }
                }
            
                double tableX = startX + outW + inW, tableZ = startZ + outW + inW;
                double[][] pockets = {
                    {tableX, tableZ}, {tableX + tW, tableZ}, {tableX, tableZ + tL/2}, 
                    {tableX + tW, tableZ + tL/2}, {tableX, tableZ + tL}, {tableX + tW, tableZ + tL}
                };
            
                for (int i = 0; i < balls.length; i++) {
                    if (balls[i][9] == 0 || balls[i][17] == 1) continue;
                    for (int p = 0; p < 6; p++) {
                        double dx = balls[i][0] - pockets[p][0], dz = balls[i][2] - pockets[p][1];
                        if (dx*dx + dz*dz < (r * 0.85)*(r * 0.85)) { 
                            if (balls[i][17] == 0) { 
                                balls[i][17] = 1; balls[i][16] = -0.02; 
                                client.playSound("entity.item.pickup", 1.0f, 0.7f); 
                            
                                if (i == 0) pocketedCue = true;
                                else if (balls[i][6] == 8) pocketedEight = true;
                                else pocketedRegular = true;

                                if (i != 0 && confetti != null) {
                                    int toSpawn = 60 + (int)(Math.random() * 30); 
                                    for (int c = 0; c < confetti.length && toSpawn > 0; c++) {
                                        if (confetti[c][0] == 0) { 
                                            confetti[c][0] = 1; 
                                            confetti[c][1] = pockets[p][0]; 
                                            confetti[c][2] = startY + tH + 0.05; 
                                            confetti[c][3] = pockets[p][1]; 
                                        
                                            double vx = (Math.random() - 0.5) * 2.0;
                                            double vy = Math.random() + 0.1;
                                            double vz = (Math.random() - 0.5) * 2.0;
                                        
                                            double len = Math.sqrt(vx*vx + vy*vy + vz*vz);
                                            if (len == 0) len = 1.0;
                                            vx /= len; vy /= len; vz /= len;
                                        
                                            double speed = 0.30 + Math.random() * 0.15; 
                                        
                                            confetti[c][4] = vx * speed; 
                                            confetti[c][5] = vy * speed; 
                                            confetti[c][6] = vz * speed; 
                                        
                                            confetti[c][7] = balls[i][3]; confetti[c][8] = balls[i][4]; confetti[c][9] = balls[i][5]; 
                                            confetti[c][10] = 0; 
                                            confetti[c][11] = 17 + Math.random() * 13; 
                                            confetti[c][12] = confetti[c][1]; confetti[c][13] = confetti[c][2]; confetti[c][14] = confetti[c][3]; 
                                            confetti[c][15] = Math.random() * 360; 
                                        
                                            toSpawn--;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            for (int i = 0; i < balls.length; i++) {
                if (balls[i][9] == 0 || balls[i][17] == 1) continue;
                double netDx = balls[i][0] - balls[i][10], netDz = balls[i][2] - balls[i][11];
                if (Math.abs(netDx) > 0.0001 || Math.abs(netDz) > 0.0001) {
                    balls[i][12] += (netDz / bRadius) * (180.0 / Math.PI); balls[i][13] -= (netDx / bRadius) * (180.0 / Math.PI); 
                }
            }
        }
    
        if (confetti != null) {
            for (int i = 0; i < confetti.length; i++) {
                if (confetti[i][0] == 1) {
                    confetti[i][12] = confetti[i][1]; confetti[i][13] = confetti[i][2]; confetti[i][14] = confetti[i][3]; 
                    confetti[i][1] += confetti[i][4]; confetti[i][2] += confetti[i][5]; confetti[i][3] += confetti[i][6]; 
                
                    double lifeRatio = confetti[i][10] / confetti[i][11];
                    if (lifeRatio > 0.75) {
                        confetti[i][4] *= 0.4; confetti[i][6] *= 0.4; confetti[i][5] -= 0.025; 
                    } else {
                        confetti[i][4] *= 0.82; confetti[i][5] *= 0.82; confetti[i][6] *= 0.82; 
                    }
                
                    if (confetti[i][2] < startY) confetti[i][2] = startY;
                    confetti[i][10]++; 
                    if (confetti[i][10] >= confetti[i][11]) confetti[i][0] = 0; 
                }
            }
        }
    }

    void raven_onRenderWorld(float partialTicks) {
        if (!isSpawned || balls == null) return;

        gl.push(); gl.enable(3042); gl.blend(true); gl.enable(2929); 
        gl.disable(2884); gl.texture2d(false); gl.disableItemLighting();

        Vec3 cam = render.getPosition();
        gl.translate(-cam.x, -cam.y, -cam.z);

        double bX = startX, bZ = startZ;
        double bW = tW + (inW*2) + (outW*2), bL = tL + (inW*2) + (outW*2); 
        double py = startY + tH; 
        double tableX = bX + outW + inW, tableZ = bZ + outW + inW;

        drawBox3D(bX, startY, bZ, bW, 0.15, bL, 120, 70, 40, 255);
        drawBox3D(bX + 0.1, startY + 0.15, bZ + 0.1, bW - 0.2, tH - 0.3, bL - 0.2, 95, 55, 30, 255);
        drawBox3D(bX, startY + tH - 0.15, bZ, bW, 0.15, bL, 120, 70, 40, 255);
    
        drawBox3D(bX, py, bZ, bW, cH, outW, 120, 70, 40, 255); 
        drawBox3D(bX, py, bZ + bL - outW, bW, cH, outW, 120, 70, 40, 255); 
        drawBox3D(bX, py, bZ + outW, outW, cH, bL - (outW*2), 120, 70, 40, 255); 
        drawBox3D(bX + bW - outW, py, bZ + outW, outW, cH, bL - (outW*2), 120, 70, 40, 255); 

        double topBotLen = tW - (gap*2), sideLen = (tL/2) - (gap*2); 
        drawBox3D(tableX + gap, py, tableZ - inW, topBotLen, cH, inW, 25, 115, 60, 255); 
        drawBox3D(tableX + gap, py, tableZ + tL, topBotLen, cH, inW, 25, 115, 60, 255); 
        drawBox3D(tableX - inW, py, tableZ + gap, inW, cH, sideLen, 25, 115, 60, 255); 
        drawBox3D(tableX - inW, py, tableZ + (tL/2) + gap, inW, cH, sideLen, 25, 115, 60, 255); 
        drawBox3D(tableX + tW, py, tableZ + gap, inW, cH, sideLen, 25, 115, 60, 255); 
        drawBox3D(tableX + tW, py, tableZ + (tL/2) + gap, inW, cH, sideLen, 25, 115, 60, 255); 

        double capSize = 0.24, capThick = 0.015, capY = py + cH + 0.002, offset = (outW - capSize) / 2.0; 
        drawBox3D(bX + offset, capY, bZ + offset, capSize, capThick, capSize, 215, 165, 95, 255); 
        drawBox3D(bX + bW - outW + offset, capY, bZ + offset, capSize, capThick, capSize, 215, 165, 95, 255); 
        drawBox3D(bX + offset, capY, bZ + bL - outW + offset, capSize, capThick, capSize, 215, 165, 95, 255); 
        drawBox3D(bX + bW - outW + offset, capY, bZ + bL - outW + offset, capSize, capThick, capSize, 215, 165, 95, 255); 
        double midZ = bZ + (bL / 2.0) - (capSize / 2.0);
        drawBox3D(bX + offset, capY, midZ, capSize, capThick, capSize, 215, 165, 95, 255); 
        drawBox3D(bX + bW - outW + offset, capY, midZ, capSize, capThick, capSize, 215, 165, 95, 255); 

        double dS = 0.085, sW = dS * 2; double[] spread = {0.2, 0.5, 0.8}; 
        for (int i = 0; i < 3; i++) { 
            double dx = tableX + (tW * spread[i]);
            drawBox3D(dx - dS, capY, bZ + outW/2.0 - dS, sW, capThick, sW, 245, 235, 180, 255);
            drawBox3D(dx - dS, capY, bZ + bL - outW/2.0 - dS, sW, capThick, sW, 245, 235, 180, 255);
        }
        for (int i = 0; i < 3; i++) { 
            double dz1 = tableZ + ((tL/2.0) * spread[i]), dz2 = tableZ + (tL/2.0) + ((tL/2.0) * spread[i]);
            drawBox3D(bX + outW/2.0 - dS, capY, dz1 - dS, sW, capThick, sW, 245, 235, 180, 255);
            drawBox3D(bX + bW - outW/2.0 - dS, capY, dz1 - dS, sW, capThick, sW, 245, 235, 180, 255);
            drawBox3D(bX + outW/2.0 - dS, capY, dz2 - dS, sW, capThick, sW, 245, 235, 180, 255);
            drawBox3D(bX + bW - outW/2.0 - dS, capY, dz2 - dS, sW, capThick, sW, 245, 235, 180, 255);
        }

        drawBox3D(tableX, py, tableZ, tW, 0.05, tL, 20, 100, 50, 255);
        double trimThick = 0.01, trimH = 0.008, trimY = py + cH - trimH; 
        drawBox3D(tableX + gap, trimY, tableZ, topBotLen, trimH, trimThick, 170, 170, 170, 255);
        drawBox3D(tableX + gap, trimY, tableZ + tL - trimThick, topBotLen, trimH, trimThick, 170, 170, 170, 255);
        drawBox3D(tableX, trimY, tableZ + gap, trimThick, trimH, sideLen, 170, 170, 170, 255);
        drawBox3D(tableX, trimY, tableZ + (tL/2) + gap, trimThick, trimH, sideLen, 170, 170, 170, 255);
        drawBox3D(tableX + tW - trimThick, trimY, tableZ + gap, trimThick, trimH, sideLen, 170, 170, 170, 255);
        drawBox3D(tableX + tW - trimThick, trimY, tableZ + (tL/2) + gap, trimThick, trimH, sideLen, 170, 170, 170, 255);

        double holeY = py + 0.06; 
        drawPocket(tableX, holeY, tableZ, r); drawPocket(tableX + tW, holeY, tableZ, r); 
        drawPocket(tableX, holeY, tableZ + (tL/2), r); drawPocket(tableX + tW, holeY, tableZ + (tL/2), r); 
        drawPocket(tableX, holeY, tableZ + tL, r); drawPocket(tableX + tW, holeY, tableZ + tL, r); 

        if (confetti != null) {
            float viewerYaw = client.getPlayer().getYaw();
            float viewerPitch = client.getPlayer().getPitch();
            for (int i = 0; i < confetti.length; i++) {
                if (confetti[i][0] == 1) { 
                    double rX = confetti[i][12] + (confetti[i][1] - confetti[i][12]) * partialTicks;
                    double rY = confetti[i][13] + (confetti[i][2] - confetti[i][13]) * partialTicks;
                    double rZ = confetti[i][14] + (confetti[i][3] - confetti[i][14]) * partialTicks;
                    double lifeRatio = confetti[i][10] / confetti[i][11]; 
                    double size = 0.132; 
                    int alpha = 255;
                    if (lifeRatio > 0.5) {
                        alpha = (int)(255 * (1.0 - ((lifeRatio - 0.5) / 0.5)));
                        size = 0.132 * (1.0 - ((lifeRatio - 0.5) * 0.4)); 
                    }
                    if (alpha < 0) alpha = 0;
                    if (alpha > 5) { 
                        gl.push(); gl.translate(rX, rY, rZ);
                        gl.rotate(180.0f - viewerYaw, 0, 1, 0); gl.rotate(-viewerPitch, 1, 0, 0); gl.rotate((float)confetti[i][15], 0, 0, 1);
                        gl.color((int)confetti[i][7], (int)confetti[i][8], (int)confetti[i][9], alpha);
                        gl.begin(7); gl.vertex3(-size/2, -size/2, 0); gl.vertex3(-size/2, size/2, 0); gl.vertex3(size/2, size/2, 0); gl.vertex3(size/2, -size/2, 0); gl.end();
                        gl.pop();
                    }
                }
            }
        }

        if (gameState == 3 && myTurn) {
            Entity player = client.getPlayer();
            Vec3 pos = player.getPosition();
            Vec3 lastPos = player.getLastPosition();

            double px = lastPos.x + (pos.x - lastPos.x) * partialTicks;
            double pyInterp = lastPos.y + (pos.y - lastPos.y) * partialTicks + player.getEyeHeight();
            double pz = lastPos.z + (pos.z - lastPos.z) * partialTicks;

            float yaw = player.getPrevYaw() + (player.getYaw() - player.getPrevYaw()) * partialTicks;
            float pitch = player.getPrevPitch() + (player.getPitch() - player.getPrevPitch()) * partialTicks;

            double rY = Math.toRadians(yaw);
            double rP = Math.toRadians(pitch);

            double dirX = -Math.sin(rY) * Math.cos(rP);
            double dirY = -Math.sin(rP);
            double dirZ = Math.cos(rY) * Math.cos(rP);

            double planeY = startY + tH + 0.05 + bRadius;
        
            if (dirY < -0.01) {
                double tDist = (planeY - pyInterp) / dirY;
                double vHitX = px + dirX * tDist;
                double vHitZ = pz + dirZ * tDist;

                boolean vValid = true;
                double minX = tableX + bRadius, maxX = tableX + tW - bRadius;
                double minZ = tableZ + bRadius, maxZ = tableZ + tL - bRadius;

                if (vHitX < minX || vHitX > maxX || vHitZ < minZ || vHitZ > maxZ) vValid = false;

                if (vValid) {
                    for (int i = 1; i < balls.length; i++) {
                        if (balls[i][9] == 1 && balls[i][17] == 0) {
                            double bRX = balls[i][10] + (balls[i][0] - balls[i][10]) * partialTicks;
                            double bRZ = balls[i][11] + (balls[i][2] - balls[i][11]) * partialTicks;
                            double distSq = (vHitX - bRX) * (vHitX - bRX) + (vHitZ - bRZ) * (vHitZ - bRZ);
                            if (distSq <= (bRadius * 2.0) * (bRadius * 2.0)) {
                                vValid = false; break;
                            }
                        }
                    }
                }

                if (vValid) {
                    double[][] pockets = {
                        {tableX, tableZ}, {tableX + tW, tableZ}, {tableX, tableZ + tL/2}, 
                        {tableX + tW, tableZ + tL/2}, {tableX, tableZ + tL}, {tableX + tW, tableZ + tL}
                    };
                    for (int p = 0; p < 6; p++) {
                        double pdx = vHitX - pockets[p][0], pdz = vHitZ - pockets[p][1];
                        if (pdx*pdx + pdz*pdz < (r * 1.0)*(r * 1.0)) { 
                            vValid = false; break;
                        }
                    }
                }

                gl.depthMask(false); gl.push(); gl.translate(vHitX, planeY, vHitZ);
                if (vValid) drawSphereAtOrigin(bRadius, 50, 255, 50, 150, false, 0, 0);
                else drawSphereAtOrigin(bRadius, 255, 50, 50, 150, false, 0, 0);
                gl.pop(); gl.depthMask(true);
            }
        }

        for (int i = 0; i < balls.length; i++) {
            if (balls[i][9] == 0) continue; 
            double renderX = balls[i][10] + (balls[i][0] - balls[i][10]) * partialTicks;
            double renderZ = balls[i][11] + (balls[i][2] - balls[i][11]) * partialTicks;
            double renderY = balls[i][1] + (balls[i][17] == 1 ? (balls[i][16] * partialTicks) : 0); 
            double rX = balls[i][14] + (balls[i][12] - balls[i][14]) * partialTicks;
            double rZ = balls[i][15] + (balls[i][13] - balls[i][15]) * partialTicks;
            int num = (int)balls[i][6]; boolean hasWhiteCircle = (num > 0); 

            if (balls[i][17] == 0) drawShadow(renderX, py + 0.052, renderZ, bRadius * 1.15); 
            gl.push(); gl.translate(renderX, renderY, renderZ); 
            gl.rotate((float)rX, 1.0f, 0.0f, 0.0f); gl.rotate((float)rZ, 0.0f, 0.0f, 1.0f); 
            drawSphereAtOrigin(bRadius, (int)balls[i][3], (int)balls[i][4], (int)balls[i][5], 255, hasWhiteCircle, rX, rZ);
            if (num > 0) {
                draw3DNumberAtOrigin(num, 0.1, bRadius + 0.002); 
                gl.push(); gl.rotate(180.0f, 1.0f, 0.0f, 0.0f); draw3DNumberAtOrigin(num, 0.1, bRadius + 0.002); gl.pop();
            }
            gl.pop();
        }

        if (gameState == 1 && balls[0][9] == 1 && balls[0][17] == 0 && myTurn) {
            Entity player = client.getPlayer();
            float playerYaw = player.getPrevYaw() + (player.getYaw() - player.getPrevYaw()) * partialTicks;
            double dx = -Math.sin(Math.toRadians(playerYaw)), dz = Math.cos(Math.toRadians(playerYaw));
            double cx = balls[0][10] + (balls[0][0] - balls[0][10]) * partialTicks, cy = balls[0][1], cz = balls[0][11] + (balls[0][2] - balls[0][11]) * partialTicks;
        
            double rayX = cx, rayZ = cz, step = 0.05, maxDist = 25.0; 
            double minX = startX + outW + inW + bRadius, maxX = startX + outW + inW + tW - bRadius;
            double minZ = startZ + outW + inW + bRadius, maxZ = startZ + outW + inW + tL - bRadius;

            boolean hit = false;
            for (double d = 0; d < maxDist; d += step) {
                rayX += dx * step; rayZ += dz * step;
                if (rayX <= minX || rayX >= maxX || rayZ <= minZ || rayZ >= maxZ) {
                    if (rayX <= minX) rayX = minX; if (rayX >= maxX) rayX = maxX;
                    if (rayZ <= minZ) rayZ = minZ; if (rayZ >= maxZ) rayZ = maxZ;
                    hit = true; break;
                }
                for (int i = 1; i < balls.length; i++) {
                    if (balls[i][9] == 0 || balls[i][17] == 1) continue;
                    double bx = balls[i][10] + (balls[i][0] - balls[i][10]) * partialTicks, bz = balls[i][11] + (balls[i][2] - balls[i][11]) * partialTicks;
                    if ((rayX - bx) * (rayX - bx) + (rayZ - bz) * (rayZ - bz) <= (bRadius * 2.0) * (bRadius * 2.0)) { hit = true; break; }
                }
                if (hit) break;
            }
            gl.disable(2929); gl.lineWidth(3.0f); gl.color(255, 255, 255, 120); gl.begin(3); 
            gl.vertex3(cx + dx * bRadius, cy, cz + dz * bRadius); gl.vertex3(rayX, cy, rayZ); gl.end(); gl.enable(2929); 
            gl.depthMask(false); gl.push(); gl.translate(rayX, cy, rayZ); drawSphereAtOrigin(bRadius, 255, 255, 255, 60, false, 0, 0); gl.pop(); gl.depthMask(true); 
        }

        gl.enable(2884); gl.texture2d(true); gl.enableItemLighting(false); gl.pop();
    }

    void raven_onRenderTick(float partialTicks) {
        if (!client.getScreen().equals("")) return;

        int[] display = client.getDisplaySize(); 
        float sx = display[0] / 2.0f;
        float sy = display[1] / 2.0f; 

        if (client.time() < winMessageUntil && !winMessage.equals("")) {
            gl.push();
            gl.translate(sx, sy - 40.0f, 0);
            gl.scale(3.0f, 3.0f, 1.0f);
            render.text(winMessage, -(render.getFontWidth(winMessage) / 2.0f), 0, 1.0f, 0xFFFF55, true);
            gl.pop();
        }

        if (isGuestMode() && !isSpawned) {
            drawCenteredText("Waiting for host to spawn the table...", sx, sy + 15.0f, 0xFFFF55);
            drawCenteredText("Make sure you're in a party with the host and using party chat!", sx, sy + 27.0f, 0xAAAAAA);
            return;
        }

        if (isHostMode() && !isSpawned) {
            drawCenteredText("Press [" + spawnKey + "] to spawn the table.", sx, sy + 15.0f, 0xFFFF55);
            drawCenteredText("Make sure you're in a party with the guest and using party chat!", sx, sy + 27.0f, 0xAAAAAA);
            return;
        }

        if (!isSpawned || balls == null) return;

        if (gameState == 0 || gameState == 3) {
            float textY = sy + 25.0f;
        
            if (isSingleplayer()) {
                if (gameState == 0) drawCenteredText("Press middle click to start aiming", sx, textY + 12.0f, 0xFFFFFF);
                if (gameState == 3) drawCenteredText("Press middle click or sneak to place the ball", sx, textY + 12.0f, 0xFFFFFF);
            } else {
                String currentShooter = turnIsHost ? hostName : guestName;
                if (currentShooter == null || currentShooter.equals("")) currentShooter = turnIsHost ? "Player 1" : "Player 2";

                if (!myTurn) {
                    drawCenteredText("Wait for " + currentShooter + "'s turn", sx, textY, 0xFF5555);
                } else {
                    drawCenteredText("It's your turn!", sx, textY, 0x55FF55);
                    if (gameState == 0) drawCenteredText("Press middle click to start aiming", sx, textY + 12.0f, 0xFFFFFF);
                    if (gameState == 3) drawCenteredText("Press middle click or sneak to place the ball", sx, textY + 12.0f, 0xFFFFFF);
                }
            }
        }
    
        if (gameState == 1 && balls[0][9] == 1 && balls[0][17] == 0 && myTurn) {
            smoothCharge += (chargePower - smoothCharge) * 0.25;
            float w = 80, h = 5, bx = sx - w/2, by = sy + 20.0f; 

            render.roundedRect(bx - 4, by - 4, bx + w + 4, by + h + 4, (h/2) + 2.0f, 0x0C000000); 
            render.roundedRect(bx - 3, by - 3, bx + w + 3, by + h + 3, (h/2) + 1.5f, 0x15000000);
            render.roundedRect(bx - 2, by - 2, bx + w + 2, by + h + 2, (h/2) + 1.0f, 0x25000000);
            render.roundedRect(bx - 1, by - 1, bx + w + 1, by + h + 1, (h/2) + 1.0f, 0xFF000000); 
            render.roundedRect(bx, by, bx + w, by + h, h/2, 0xFF666666); 
        
            float fill = (float)(smoothCharge / 100.0) * w;
            if (fill > 1) render.roundedRect(bx, by, bx + fill, by + h, Math.min(h/2, fill / 2.0f), 0xFFECA124); 
        
            for (int i = 1; i <= 4; i++) { 
                float tickX = bx + (w * (i * 0.2f)); 
                render.rect(tickX, by + 1.0f, tickX + 1.0f, by + h - 1.0f, 0x77FFFFFF); 
            }
        
            String pText = (int)chargePower + "%";
            render.text(pText, sx - (render.getFontWidth(pText) / 2.0f), by + h + 6.0f, 1.0f, 0xFFFFFF, true); 

            float instY = by + h + 20.0f;
            drawCenteredText("Press middle click again to shoot", sx, instY, 0xFFFF55);
            drawCenteredText("Use the scroll wheel to adjust the hit strength!", sx, instY + 12.0f, 0xAAAAAA);
            drawCenteredText("Jump to cancel your hit!", sx, instY + 24.0f, 0xFF5555);
        }
    }

    void drawCenteredText(String text, float x, float y, int color) {
        render.text(text, x - (render.getFontWidth(text) / 2.0f), y, 1.0f, color, true);
    }

    void drawBox3D(double x, double y, double z, double w, double h, double d, int r, int g, int b, int a) {
        gl.color((int)(r*0.4), (int)(g*0.4), (int)(b*0.4), a); gl.begin(7); gl.vertex3(x, y, z); gl.vertex3(x+w, y, z); gl.vertex3(x+w, y, z+d); gl.vertex3(x, y, z+d); gl.end();
        gl.color(r, g, b, a); gl.begin(7); gl.vertex3(x, y+h, z); gl.vertex3(x, y+h, z+d); gl.vertex3(x+w, y+h, z+d); gl.vertex3(x+w, y+h, z); gl.end();
        gl.color((int)(r*0.75), (int)(g*0.75), (int)(b*0.75), a); gl.begin(7); gl.vertex3(x, y, z); gl.vertex3(x, y+h, z); gl.vertex3(x+w, y+h, z); gl.vertex3(x+w, y, z); gl.end();
        gl.begin(7); gl.vertex3(x, y, z+d); gl.vertex3(x+w, y, z+d); gl.vertex3(x+w, y+h, z+d); gl.vertex3(x, y+h, z+d); gl.end();
        gl.color((int)(r*0.6), (int)(g*0.6), (int)(b*0.6), a); gl.begin(7); gl.vertex3(x, y, z); gl.vertex3(x, y, z+d); gl.vertex3(x, y+h, z+d); gl.vertex3(x, y+h, z); gl.end();
        gl.begin(7); gl.vertex3(x+w, y, z); gl.vertex3(x+w, y+h, z); gl.vertex3(x+w, y+h, z+d); gl.vertex3(x+w, y, z+d); gl.end();
    }

    void drawPocket(double cx, double cy, double cz, double radius) {
        gl.color(60, 30, 10, 255); gl.begin(6); gl.vertex3(cx, cy, cz); for (int i = 0; i <= 360; i += 5) gl.vertex3(cx + Math.cos(Math.toRadians(i)) * (radius+0.10), cy, cz + Math.sin(Math.toRadians(i)) * (radius+0.10)); gl.end();
        gl.color(190, 130, 70, 255); gl.begin(6); gl.vertex3(cx, cy+0.005, cz); for (int i = 0; i <= 360; i += 5) gl.vertex3(cx + Math.cos(Math.toRadians(i)) * (radius+0.05), cy+0.005, cz + Math.sin(Math.toRadians(i)) * (radius+0.05)); gl.end();
        gl.color(5, 5, 5, 255); gl.begin(6); gl.vertex3(cx, cy+0.010, cz); for (int i = 0; i <= 360; i += 5) gl.vertex3(cx + Math.cos(Math.toRadians(i)) * radius, cy+0.010, cz + Math.sin(Math.toRadians(i)) * radius); gl.end();
    }

    void drawShadow(double cx, double cy, double cz, double radius) { gl.color(10, 30, 10, 150); gl.begin(6); gl.vertex3(cx, cy, cz); for (int i = 0; i <= 360; i += 15) gl.vertex3(cx + Math.cos(Math.toRadians(i)) * radius, cy, cz + Math.sin(Math.toRadians(i)) * radius); gl.end(); }

    void drawSphereAtOrigin(double radius, int r, int g, int b, int a, boolean hasCircle, double rX, double rZ) {
        double radX = Math.toRadians(rX), radZ = Math.toRadians(rZ), sX = Math.sin(radX), cX = Math.cos(radX), sZ = Math.sin(radZ), cZ = Math.cos(radZ);
        int stacks = 16, slices = 16; gl.begin(7); 
        for (int i = 0; i < stacks; i++) {
            double l0 = Math.PI*(-0.5+(double)i/stacks), l1 = Math.PI*(-0.5+(double)(i+1)/stacks);
            double y0 = radius*Math.sin(l0), r0 = radius*Math.cos(l0), y1 = radius*Math.sin(l1), r1 = radius*Math.cos(l1);
            boolean w0 = hasCircle && (l0 > 1.0 || l0 < -1.0), w1 = hasCircle && (l1 > 1.0 || l1 < -1.0);
            for (int j = 0; j < slices; j++) {
                double ln0 = 2*Math.PI*(double)j/slices, ln1 = 2*Math.PI*(double)(j+1)/slices;
                double x1 = r0*Math.cos(ln0), z1 = r0*Math.sin(ln0), x2 = r1*Math.cos(ln0), z2 = r1*Math.sin(ln0);
                double x3 = r1*Math.cos(ln1), z3 = r1*Math.sin(ln1), x4 = r0*Math.cos(ln1), z4 = r0*Math.sin(ln1);
                int r0c = w0?255:r, g0c = w0?255:g, b0c = w0?255:b, r1c = w1?255:r, g1c = w1?255:g, b1c = w1?255:b;
                double wy1 = (x1*sZ + y0*cZ)*cX - z1*sX; double shade1 = 0.85 + 0.15*(wy1/radius); gl.color((int)Math.max(0, Math.min(255, r0c*shade1)), (int)Math.max(0, Math.min(255, g0c*shade1)), (int)Math.max(0, Math.min(255, b0c*shade1)), a); gl.vertex3(x1, y0, z1); 
                double wy4 = (x4*sZ + y0*cZ)*cX - z4*sX; double shade4 = 0.85 + 0.15*(wy4/radius); gl.color((int)Math.max(0, Math.min(255, r0c*shade4)), (int)Math.max(0, Math.min(255, g0c*shade4)), (int)Math.max(0, Math.min(255, b0c*shade4)), a); gl.vertex3(x4, y0, z4);
                double wy3 = (x3*sZ + y1*cZ)*cX - z3*sX; double shade3 = 0.85 + 0.15*(wy3/radius); gl.color((int)Math.max(0, Math.min(255, r1c*shade3)), (int)Math.max(0, Math.min(255, g1c*shade3)), (int)Math.max(0, Math.min(255, b1c*shade3)), a); gl.vertex3(x3, y1, z3); 
                double wy2 = (x2*sZ + y1*cZ)*cX - z2*sX; double shade2 = 0.85 + 0.15*(wy2/radius); gl.color((int)Math.max(0, Math.min(255, r1c*shade2)), (int)Math.max(0, Math.min(255, g1c*shade2)), (int)Math.max(0, Math.min(255, b1c*shade2)), a); gl.vertex3(x2, y1, z2);
            }
        } gl.end();
    }

    void draw3DNumberAtOrigin(int num, double size, double cyOffset) {
        String map = getDigitMap(num); double p = size / 5.0; gl.color(10, 10, 10, 255); gl.begin(7); 
        for (int i = 0; i < 15; i++) if (map.charAt(i) == 'X') {
            double px = ((i%3)-1)*p, pz = ((i/3)-2)*p; gl.vertex3(px-p/2, cyOffset, pz-p/2); gl.vertex3(px-p/2, cyOffset, pz+p/2); gl.vertex3(px+p/2, cyOffset, pz+p/2); gl.vertex3(px+p/2, cyOffset, pz-p/2);
        } gl.end();
    }

    String getDigitMap(int num) {
        if (num==1) return ".X.XX..X..X.XXX"; if (num==2) return "XXX..XXXXX..XXX"; if (num==3) return "XXX..XXXX..XXXX";
        if (num==4) return "X.XX.XXXX..X..X"; if (num==5) return "XXXX..XXX..XXXX"; if (num==6) return "XXXX..XXXX.XXXX";
        if (num==7) return "XXX..X..X..X..X"; if (num==8) return "XXXX.XXXXX.XXXX"; if (num==9) return "XXXX.XXXX..XXXX"; return "..............."; 
    }

    enum ModeMode {
        SINGLEPLAYER("Singleplayer"), BOTS("Bots"), MULTIPLAYER_HOST("Multiplayer (Host)"), MULTIPLAYER_GUEST("Multiplayer (Guest)");

        final String label;

        ModeMode(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum ModeBotIntelligence {
        RAVEN_BS_USER("Raven BS User"), MYAU_USER("Myau User"), RAVEN_B4_USER("Raven B4 User");

        final String label;

        ModeBotIntelligence(final String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public RavenBilliards() {
        super("Billiards", "Translated from a Raven B4 script", null);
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
    private void ev_onPacketSent(final wtf.opal.event.impl.game.packet.SendPacketEvent event) {
        if (mc.player == null) return;
        if (!raven_onPacketSent(CPacket.wrap(event.getPacket()))) event.setCancelled();
    }

    @Subscribe
    private void ev_onChat(final wtf.opal.event.impl.game.chat.ChatReceivedEvent event) {
        if (!raven_onChat(event.getText().getString(), 0)) event.setCancelled();
    }

    @Subscribe
    private void ev_onKey(final wtf.opal.event.impl.press.KeyPressEvent event) {
        if (mc.player == null) return;
        final int code = event.getInteractionCode();
        final String name = org.lwjgl.glfw.GLFW.glfwGetKeyName(code, 0);
        raven_onKey(name == null ? "" : name.toUpperCase(), lwjgl(code), true, mc.gui.screen() != null);
    }

    @Subscribe
    private void ev_onMouse(final wtf.opal.event.impl.press.MousePressEvent event) {
        if (mc.player == null) return;
        if (mc.gui.screen() != null) return;
        final int[] mp = keybinds.getMousePosition();
        raven_onMouse(event.getInteractionCode(), true, mp[0], mp[1]);
    }

    @Subscribe
    private void ev_onScroll(final wtf.opal.event.impl.press.ScrollEvent event) {
        if (mc.player == null) return;
        if (mc.gui.screen() != null) return;
        final int[] mp = keybinds.getMousePosition();
        if (!raven_onMouse(-1, event.getAmount() > 0, mp[0], mp[1])) event.setCancelled();
    }

    @Subscribe
    private void ev_onPreUpdate(final wtf.opal.event.impl.game.PreGameTickEvent event) {
        if (mc.player == null) return;
        raven_onPreUpdate();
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
