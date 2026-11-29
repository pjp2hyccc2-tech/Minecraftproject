package com.keibacraft.gametest;

import com.keibacraft.KeibaCraft;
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
 *
 * <p>場面の待ち時間はサーバーの tick で数える (描画が遅い環境でも、レースの進行とずれないようにするため)。</p>
 */
@Mod.EventBusSubscriber(modid = KeibaCraft.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientDemo {
    private static final boolean ENABLED = Boolean.getBoolean("keibacraft.ciDemo");
    private static final String WORLD_NAME = "keiba_ci_demo";
    private static final String COURSE_NAME = "デモ";

    private static boolean worldRequested;
    private static int titleTicks;
    private static int stage;
    private static int waitUntil;
    private static int stageFrames;
    private static int idle;
    private static int total;
    private static int frames;
    private static long startNanos;
    private static int shots;
    private static int earlyShots;
    private static int finalShots;
    private static int lastRaceShot;
    private static boolean finishShot;
    private static boolean quitting;

    // サーバー側 (統合サーバーのスレッド) から書き、クライアント側で読む
    private static volatile String serverError;
    private static volatile boolean serverReady;
    private static volatile boolean building = true;
    private static volatile String phase = "";
    private static volatile boolean horsesNear;
    private static volatile boolean anyFinished;
    private static volatile double leaderRemaining = 99999.0D;
    private static volatile Racecourse course;
    private static volatile RaceSession session;
    private static volatile RacehorseEntity mount;

    private ClientDemo() {
    }

    private static void log(String message) {
        KeibaCraft.LOGGER.info("[KEIBA-CI] demo: " + message);
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (ENABLED && event.phase == TickEvent.Phase.END) frames++;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END || quitting) return;
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            if (++idle > 20 * 600) {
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
        if (total++ == 0) {
            startNanos = System.nanoTime();
            frames = 0;
        }
        if (System.nanoTime() - startNanos > 20L * 60L * 1_000_000_000L) {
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
        double seconds = (System.nanoTime() - startNanos) / 1.0e9D;
        if (startNanos != 0L && seconds > 1.0D) {
            log(String.format("average %.1f frames per second over %.0f seconds", frames / seconds, seconds));
        }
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

    /** 次の場面へ。サーバーの tick で ticks だけ待ち、そのあいだに画面が何回か描かれるのも待つ */
    private static void next(IntegratedServer server, int ticks) {
        stage++;
        waitUntil = server.getTickCount() + ticks;
        stageFrames = frames;
    }

    private static void step(Minecraft mc, IntegratedServer server) {
        if (server.getTickCount() < waitUntil || frames - stageFrames < 3) {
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
                next(server, 20);
                return;
            }
            case 1: {
                // 建設が終わるのを待つ
                poll(server);
                if (!building) {
                    log("course built (" + total + " client ticks after joining)");
                    next(server, 5);
                }
                return;
            }
            case 2: {
                onServer(server, () -> {
                    Racecourse c = course;
                    ServerPlayer sp = player(server);
                    // ふだん使うコマンドをひととおり
                    command(server, sp, "keiba help");
                    command(server, sp, "keiba kit");
                    command(server, sp, "keiba course list");
                    command(server, sp, "keiba wallet");
                    command(server, sp, "keiba roster");
                    // 向こう正面の上空から、競馬場全体を見下ろす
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
                next(server, 360);
                return;
            }
            case 3: {
                shot(mc, "course_overview");
                onServer(server, () -> {
                    // スタンド 2階のデッキへ
                    command(server, player(server), "keiba course tp " + COURSE_NAME);
                });
                next(server, 140);
                return;
            }
            case 4: {
                shot(mc, "stand_view");
                onServer(server, () -> {
                    Racecourse c = course;
                    ServerPlayer sp = player(server);
                    command(server, sp, "keiba race start turf 1000 8");
                    RaceSession s = RaceManager.session(c.name);
                    if (s == null) throw new IllegalStateException("no session after /keiba race start");
                    if (s.phase() == RaceSession.Phase.ENTRY) command(server, sp, "keiba race skip");
                    session = s;
                    // パドックのまん中から、周回する馬を見る
                    CoursePlan p = c.plan();
                    double[] centre = c.worldXZ(p.padU, p.padV);
                    double[] ahead = c.worldXZ(p.padU + 6, p.padV + CoursePlan.PAD_REF);
                    lookFrom(server, centre[0], c.groundTopY(), centre[1], ahead[0], ahead[1], 8.0F);
                });
                next(server, 140);
                return;
            }
            case 5: {
                shot(mc, "paddock");
                onServer(server, () -> {
                    RaceSession s = session;
                    ServerPlayer sp = player(server);
                    if (s.phase() != RaceSession.Phase.BETTING) throw new IllegalStateException("expected BETTING but the phase is " + s.phase());
                    command(server, sp, "keiba wallet set @s 50000");
                    command(server, sp, "keiba odds");
                    command(server, sp, "keiba bet win 500 3");
                    command(server, sp, "keiba bet quinella 300 1 2");
                    command(server, sp, "keiba bet trifecta 100 3 1 2");
                    long balance = KeibaSavedData.get(server).getBalance(sp.getUUID());
                    if (balance != 50000L - 900L) throw new IllegalStateException("unexpected balance after betting: " + balance);
                    // 購入画面を開く
                    command(server, sp, "keiba bet");
                });
                next(server, 60);
                return;
            }
            case 6: {
                if (mc.screen == null) throw new IllegalStateException("the betting screen did not open");
                log("screen: " + mc.screen.getClass().getSimpleName());
                shot(mc, "betting_screen");
                next(server, 10);
                return;
            }
            case 7: {
                mc.setScreen(null);
                onServer(server, () -> {
                    RaceSession s = session;
                    Racecourse c = course;
                    command(server, player(server), "keiba race skip");
                    // ゲートの少し前から、ゲートに入った馬を見る
                    double startS = s.geo.wrap(c.plan().finishS() - s.distance);
                    double[] cam = s.geo.world(startS + 9.0D, s.laneMax / 2.0D);
                    double[] gates = s.geo.world(startS - 1.0D, s.laneMax / 2.0D - 2.0D);
                    lookFrom(server, cam[0], c.groundTopY(), cam[1], gates[0], gates[1], 4.0F);
                });
                next(server, 170);
                return;
            }
            case 8: {
                shot(mc, "starting_gate");
                onServer(server, () -> {
                    RaceSession s = session;
                    Racecourse c = course;
                    if (s.phase() != RaceSession.Phase.GATE_IN) log("WARNING: expected GATE_IN at the gate screenshot but the phase is " + s.phase());
                    // ゴールを少し過ぎた外ラチ沿いから、ゴール板と最後の直線を見る
                    double finish = c.plan().finishS();
                    double[] cam = s.geo.world(finish + 5.0D, s.laneMax + 2.6D);
                    double[] target = s.geo.world(finish - 16.0D, s.laneMax * 0.4D);
                    lookFrom(server, cam[0], c.groundTopY(), cam[1], target[0], target[1], 3.0F);
                });
                next(server, 20);
                return;
            }
            case 9: {
                // レース中: 馬がゴール前に来たら撮る (1周目に 2 枚まで、最後の直線で 4 枚まで、先頭のゴール直後に 1 枚)
                poll(server);
                int now = server.getTickCount();
                if ("RUNNING".equals(phase)) {
                    boolean last = leaderRemaining < 200.0D;
                    if (anyFinished && !finishShot) {
                        finishShot = true;
                        lastRaceShot = now;
                        shot(mc, "race_goal");
                    } else if (horsesNear && now - lastRaceShot >= 10 && (last ? finalShots < 4 : earlyShots < 2)) {
                        lastRaceShot = now;
                        if (last) {
                            shot(mc, "race_final_" + (++finalShots));
                        } else {
                            shot(mc, "race_early_" + (++earlyShots));
                        }
                    }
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
                        command(server, player(server), "keiba course records");
                    });
                    next(server, 80);
                }
                return;
            }
            case 10: {
                if (earlyShots + finalShots == 0) log("WARNING: no screenshot was taken during the race");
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
                    command(server, sp, "keiba horse info");
                    command(server, sp, "keiba horse name デモゴウ");
                });
                next(server, 40);
                return;
            }
            case 11: {
                if (mc.player.getVehicle() == null) throw new IllegalStateException("the client does not show the player riding");
                mc.options.keyUp.setDown(true);
                next(server, 50);
                return;
            }
            case 12: {
                shot(mc, "riding_first_person");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                next(server, 30);
                return;
            }
            case 13: {
                shot(mc, "riding_third_person");
                RacehorseEntity horse = mount;
                if (horse != null) {
                    log("ridden horse is now at " + (int) horse.getX() + ", " + (int) horse.getZ() + " (stamina " + horse.getStamina() + ")");
                }
                mc.options.keyUp.setDown(false);
                next(server, 40);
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
                boolean finished = false;
                double best = 0.0D;
                for (RaceEntry e : s.entries) {
                    if (e.horse == null || e.out()) continue;
                    if (e.finished) {
                        finished = true;
                        continue;
                    }
                    best = Math.max(best, e.distRun);
                    double ahead = s.geo.delta(e.lastS, finish);
                    if (ahead > 0.5D && ahead < 36.0D) near = true;
                }
                horsesNear = near;
                anyFinished = finished;
                leaderRemaining = finished ? 0.0D : s.distance - best;
            } catch (RuntimeException e) {
                serverError = "status poll: " + e;
            }
        });
    }
}
