package com.keibacraft.gametest;

import com.keibacraft.KeibaCraft;
import com.keibacraft.core.BetType;
import com.keibacraft.core.CoursePlan;
import com.keibacraft.core.Surface;
import com.keibacraft.core.TrackGeometry;
import com.keibacraft.data.KeibaSavedData;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.race.RaceEntry;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.RaceSession;
import com.keibacraft.race.Racecourse;
import com.keibacraft.registry.ModEntities;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * 画面つきの自動確認 (CI 用)。JVM に {@code -Dkeibacraft.ciDemo=true} を付けて起動したときだけ動く。
 *
 * <p>タイトル画面まで来たらスーパーフラットのワールドを作り、実際のコマンドで競馬場を建てて、
 * 全景 → スタンド → パドック → 馬券の画面 → ゲート → レース → 結果 → 騎乗、と自動で場面を進めながら
 * スクリーンショットを撮り、最後にゲームを終了する。ふつうに遊ぶときは何もしない。</p>
 */
@Mod.EventBusSubscriber(modid = KeibaCraft.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientDemo {
    private static final boolean ENABLED = Boolean.getBoolean("keibacraft.ciDemo");
    private static final String WORLD_NAME = "keiba_ci_demo";
    private static final String COURSE_NAME = "デモ";

    private static boolean worldRequested;
    private static int titleTicks;
    private static int stage;
    private static int wait;
    private static int idle;
    private static int total;
    private static int shots;
    private static int raceShots;
    private static int sinceRaceShot;
    private static boolean quitting;

    // サーバー側 (統合サーバーのスレッド) から書き、クライアント側で読む
    private static volatile String serverError;
    private static volatile boolean serverReady;
    private static volatile boolean building = true;
    private static volatile String phase = "";
    private static volatile boolean horsesNear;
    private static volatile Racecourse course;
    private static volatile RaceSession session;
    private static volatile RacehorseEntity mount;

    private ClientDemo() {
    }

    private static void log(String message) {
        KeibaCraft.LOGGER.info("[KEIBA-CI] demo: " + message);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END || quitting) return;
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            if (++idle > 20 * 300) {
                quit(mc, "FAILED: never entered a world");
                return;
            }
            // 起動時の読み込みが終わってタイトル画面などが出たら、ワールドを新しく作って入る
            if (!worldRequested && mc.level == null && mc.getOverlay() == null && mc.screen != null && ++titleTicks > 40) {
                worldRequested = true;
                try {
                    createWorld(mc);
                } catch (RuntimeException e) {
                    KeibaCraft.LOGGER.error("[KEIBA-CI] demo could not create a world", e);
                    quit(mc, "FAILED: world creation: " + e);
                }
            }
            return;
        }
        total++;
        if (total > 20 * 900) {
            quit(mc, "FAILED: the demo took too long (stage " + stage + ")");
            return;
        }
        String error = serverError;
        if (error != null) {
            quit(mc, "FAILED: " + error);
            return;
        }
        try {
            step(mc, server);
        } catch (RuntimeException e) {
            KeibaCraft.LOGGER.error("[KEIBA-CI] demo crashed in stage " + stage, e);
            quit(mc, "FAILED: exception in stage " + stage + ": " + e);
        }
    }

    /** 構造物なし・クリエイティブ・ピースフルのスーパーフラットを作って入る */
    private static void createWorld(Minecraft mc) {
        log("creating a superflat world (screen: " + mc.screen.getClass().getSimpleName() + ")");
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD_NAME, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        WorldOptions options = new WorldOptions(20261129L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(WORLD_NAME, settings, options,
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
    }

    private static void quit(Minecraft mc, String message) {
        log(message);
        quitting = true;
        mc.options.keyUp.setDown(false);
        mc.stop();
    }

    private static void shot(Minecraft mc, String name) {
        shots++;
        String file = String.format("keiba_%02d_%s.png", shots, name);
        Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), message -> {
        });
        log("screenshot " + file);
    }

    /** サーバーのスレッドで実行する。失敗したら内容を覚えておき、クライアント側で終了する。 */
    private static void onServer(IntegratedServer server, Runnable action) {
        serverReady = false;
        final int at = stage;
        server.execute(() -> {
            try {
                action.run();
                serverReady = true;
            } catch (RuntimeException e) {
                KeibaCraft.LOGGER.error("[KEIBA-CI] demo server step failed", e);
                serverError = "server step in stage " + at + ": " + e;
            }
        });
    }

    private static ServerPlayer player(IntegratedServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) throw new IllegalStateException("no player on the server");
        return server.getPlayerList().getPlayers().get(0);
    }

    /** プレイヤーとして、実際に遊ぶときと同じコマンドを実行する */
    private static void command(IntegratedServer server, ServerPlayer sp, String command) {
        try {
            int result = server.getCommands().getDispatcher().execute(command, sp.createCommandSourceStack());
            if (result <= 0) throw new IllegalStateException("command returned " + result + ": /" + command);
            log("command OK: /" + command);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("command failed: /" + command + " -> " + e.getMessage());
        }
    }

    /** (x, y, z) に立って (tx, tz) の方を見る */
    private static void lookFrom(IntegratedServer server, double x, double y, double z, double tx, double tz, float pitch) {
        ServerPlayer sp = player(server);
        ServerLevel level = server.getLevel(course.dimension);
        float yaw = TrackGeometry.yawOf(tx - x, tz - z);
        sp.teleportTo(level, x, y, z, yaw, pitch);
    }

    private static void next(int ticks) {
        stage++;
        wait = ticks;
    }

    private static void step(Minecraft mc, IntegratedServer server) {
        if (wait > 0) {
            wait--;
            return;
        }
        if (!serverReady && stage > 0) {
            return; // サーバー側の処理待ち
        }
        switch (stage) {
            case 0: {
                // 実際に遊ぶときと同じ手順: 平らな場所に立って /keiba course create → confirm
                onServer(server, () -> {
                    ServerPlayer sp = player(server);
                    ServerLevel level = sp.serverLevel();
                    level.setDayTime(4500L);
                    level.setWeatherParameters(100000, 0, false, false);
                    // 向いている方向にコースができるので、まっすぐ南を向いてから実行する
                    sp.teleportTo(level, sp.getX(), sp.getY(), sp.getZ(), 0.0F, 0.0F);
                    log("player at " + sp.blockPosition() + " in " + level.dimension().location());
                    command(server, sp, "keiba course create m left " + COURSE_NAME);
                    command(server, sp, "keiba course confirm");
                    Racecourse c = KeibaSavedData.get(server).course(COURSE_NAME);
                    if (c == null) throw new IllegalStateException("the course commands did not register a course");
                    course = c;
                    log("course " + c.name + " at " + c.cx + ", " + c.gy + ", " + c.cz);
                });
                next(20);
                return;
            }
            case 1: {
                // 建設が終わるのを待つ
                poll(server);
                if (!building) {
                    log("course built (" + total + " client ticks after joining)");
                    serverReady = true;
                    next(5);
                }
                return;
            }
            case 2: {
                onServer(server, () -> {
                    // 向こう正面の上空から、競馬場全体を見下ろす
                    Racecourse c = course;
                    ServerPlayer sp = player(server);
                    sp.getAbilities().flying = true;
                    sp.onUpdateAbilities();
                    CoursePlan p = c.plan();
                    double height = 80.0D;
                    double back = 42.0D;
                    double[] cam = c.worldXZ(0.0D, p.minV - back);
                    double[] centre = c.worldXZ(0.0D, 0.0D);
                    float pitch = (float) Math.toDegrees(Math.atan2(height, back - p.minV));
                    lookFrom(server, cam[0], c.groundTopY() + height, cam[1], centre[0], centre[1], pitch);
                });
                next(300);
                return;
            }
            case 3: {
                shot(mc, "course_overview");
                onServer(server, () -> {
                    // スタンド 2階のデッキから (/keiba course tp と同じ場所)
                    Racecourse c = course;
                    ServerLevel level = server.getLevel(c.dimension);
                    int[] deck = c.plan().deckSpot();
                    BlockPos pos = c.toWorld(deck[0], deck[1], deck[2]);
                    player(server).teleportTo(level, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, c.worldFacing(2).toYRot(), 12.0F);
                });
                next(120);
                return;
            }
            case 4: {
                shot(mc, "stand_view");
                onServer(server, () -> {
                    Racecourse c = course;
                    String error = RaceManager.startRace(server, c, Surface.TURF, 1000, 8);
                    if (error != null) throw new IllegalStateException("race could not start: " + error);
                    RaceSession s = RaceManager.session(c.name);
                    if (s == null) throw new IllegalStateException("no session");
                    if (s.phase() == RaceSession.Phase.ENTRY) s.skipPhase();
                    session = s;
                    // パドックのまん中から、周回する馬を見る
                    CoursePlan p = c.plan();
                    double[] centre = c.worldXZ(p.padU, p.padV);
                    double[] ahead = c.worldXZ(p.padU + 6, p.padV + CoursePlan.PAD_REF);
                    lookFrom(server, centre[0], c.groundTopY(), centre[1], ahead[0], ahead[1], 8.0F);
                });
                next(140);
                return;
            }
            case 5: {
                shot(mc, "paddock");
                onServer(server, () -> {
                    RaceSession s = session;
                    ServerPlayer sp = player(server);
                    if (s.phase() != RaceSession.Phase.BETTING) throw new IllegalStateException("expected BETTING but the phase is " + s.phase());
                    KeibaSavedData.get(server).setBalance(sp.getUUID(), 50000L);
                    String error = s.placeBet(sp, BetType.WIN, new int[]{3}, 500);
                    if (error != null) throw new IllegalStateException("bet refused: " + error);
                    s.sendInfo(sp, true);
                });
                next(50);
                return;
            }
            case 6: {
                if (mc.screen == null) throw new IllegalStateException("the betting screen did not open");
                log("screen: " + mc.screen.getClass().getSimpleName());
                shot(mc, "betting_screen");
                next(10);
                return;
            }
            case 7: {
                mc.setScreen(null);
                onServer(server, () -> {
                    RaceSession s = session;
                    Racecourse c = course;
                    s.skipPhase();
                    // ゲートの少し前から、ゲートに入った馬を見る
                    double startS = s.geo.wrap(c.plan().finishS() - s.distance);
                    double[] cam = s.geo.world(startS + 9.0D, s.laneMax / 2.0D);
                    double[] gates = s.geo.world(startS - 1.0D, s.laneMax / 2.0D - 2.0D);
                    lookFrom(server, cam[0], c.groundTopY(), cam[1], gates[0], gates[1], 4.0F);
                });
                next(170);
                return;
            }
            case 8: {
                shot(mc, "starting_gate");
                onServer(server, () -> {
                    RaceSession s = session;
                    Racecourse c = course;
                    if (s.phase() != RaceSession.Phase.GATE_IN) log("WARNING: expected GATE_IN at the gate screenshot but the phase is " + s.phase());
                    // ゴール前の外ラチ沿いから、直線を向いて見る
                    double finish = c.plan().finishS();
                    double[] cam = s.geo.world(finish - 4.0D, s.laneMax + 2.6D);
                    double[] target = s.geo.world(finish - 26.0D, s.laneMax / 2.0D);
                    lookFrom(server, cam[0], c.groundTopY(), cam[1], target[0], target[1], 2.0F);
                });
                next(20);
                return;
            }
            case 9: {
                // レース中: 馬がカメラの前に来たら撮る (最大 5 枚)。結果が出たら次へ
                poll(server);
                sinceRaceShot++;
                if ("RUNNING".equals(phase) && horsesNear && sinceRaceShot > 14 && raceShots < 5) {
                    raceShots++;
                    sinceRaceShot = 0;
                    shot(mc, "race_" + raceShots);
                }
                if ("RESULT".equals(phase) || "DONE".equals(phase)) {
                    onServer(server, () -> {
                        Racecourse c = course;
                        double[] spot = c.plan().winnerSpot();
                        double[] horse = c.worldXZ(spot[0], spot[1]);
                        double[] cam = c.worldXZ(spot[0] + 5.0D, spot[1] + 4.0D);
                        lookFrom(server, cam[0], c.groundTopY(), cam[1], horse[0], horse[1], 6.0F);
                        StringBuilder sb = new StringBuilder("result:");
                        for (RaceEntry e : session.entries) {
                            sb.append(' ').append(e.position).append("着[").append(e.number).append(']');
                        }
                        sb.append(" balance ").append(KeibaSavedData.get(server).getBalance(player(server).getUUID()));
                        log(sb.toString());
                    });
                    next(80);
                }
                return;
            }
            case 10: {
                if (raceShots == 0) log("WARNING: no screenshot was taken during the race");
                shot(mc, "result");
                onServer(server, () -> {
                    // 競走馬を 1 頭出して乗る (騎乗中の画面表示の確認)
                    Racecourse c = course;
                    ServerLevel level = server.getLevel(c.dimension);
                    ServerPlayer sp = player(server);
                    sp.getAbilities().flying = false;
                    sp.onUpdateAbilities();
                    TrackGeometry geo = c.geometry(Surface.TURF);
                    double s0 = c.plan().finishS() - 80.0D;
                    double[] xz = geo.world(s0, 4.0D);
                    RacehorseEntity horse = ModEntities.RACEHORSE.get().create(level);
                    if (horse == null) throw new IllegalStateException("racehorse could not be created");
                    float yaw = geo.yawAt(s0);
                    horse.moveTo(xz[0], c.groundTopY(), xz[1], yaw, 0.0F);
                    horse.randomizeProfile(new Random(11L));
                    if (!level.addFreshEntity(horse)) throw new IllegalStateException("racehorse could not be added to the world");
                    sp.teleportTo(level, xz[0], c.groundTopY(), xz[1], yaw, 0.0F);
                    if (!sp.startRiding(horse, true)) throw new IllegalStateException("could not mount the racehorse");
                    mount = horse;
                });
                next(40);
                return;
            }
            case 11: {
                if (mc.player.getVehicle() == null) throw new IllegalStateException("the client does not show the player riding");
                mc.options.keyUp.setDown(true);
                next(50);
                return;
            }
            case 12: {
                shot(mc, "riding_first_person");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                next(30);
                return;
            }
            case 13: {
                shot(mc, "riding_third_person");
                RacehorseEntity horse = mount;
                if (horse != null) {
                    log("ridden horse is now at " + (int) horse.getX() + ", " + (int) horse.getZ() + " (stamina " + horse.getStamina() + ")");
                }
                mc.options.keyUp.setDown(false);
                next(40);
                return;
            }
            default:
                quit(mc, "finished OK with " + shots + " screenshots");
        }
    }

    /** 建設やレースの状況をサーバーから読むだけ (待ち合わせはしない) */
    private static void poll(IntegratedServer server) {
        server.execute(() -> {
            try {
                Racecourse c = course;
                if (c == null) return;
                building = RaceManager.isBuilding(c.name);
                RaceSession s = session;
                if (s == null) return;
                phase = s.phase().name();
                double finish = c.plan().finishS();
                boolean near = false;
                for (RaceEntry e : s.entries) {
                    if (e.horse == null || e.finished || e.out()) continue;
                    double ahead = s.geo.delta(e.lastS, finish - 4.0D);
                    if (ahead > 2.0D && ahead < 40.0D) near = true;
                }
                horsesNear = near;
            } catch (RuntimeException e) {
                serverError = "status poll: " + e;
            }
        });
    }
}
