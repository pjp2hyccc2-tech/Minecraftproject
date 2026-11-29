package com.keibacraft.gametest;

import com.keibacraft.KeibaCraft;
import com.keibacraft.build.CourseBuilder;
import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.BetType;
import com.keibacraft.core.CourseSize;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.core.Surface;
import com.keibacraft.core.Tuning;
import com.keibacraft.data.KeibaSavedData;
import com.keibacraft.entity.JockeyEntity;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.entity.StartingGateEntity;
import com.keibacraft.race.RaceEntry;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.RaceSession;
import com.keibacraft.race.Racecourse;
import com.keibacraft.registry.ModBlocks;
import com.keibacraft.registry.ModEntities;
import com.keibacraft.registry.ModItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 本物の Minecraft サーバーの中で動かす自動テスト (開発環境の {@code gradlew runGameTestServer} と CI 用)。
 * 製品版の環境では Forge が GameTest を読み込まないので、遊ぶときには何もしない。
 *
 * <p>MOD が専用サーバーで起動すること、競馬場が建つこと、AI 騎手のレースが最後まで進んで払戻まで行われることを確かめる。</p>
 */
@GameTestHolder(KeibaCraft.MODID)
@PrefixGameTestTemplate(false)
public final class KeibaGameTests {
    /** {@code data/keibacraft/structures/empty.nbt}: 3x3x3 の空の構造物 */
    private static final String EMPTY = "empty";

    private KeibaGameTests() {
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static void log(String message) {
        KeibaCraft.LOGGER.info("[KEIBA-CI] " + message);
    }

    // ------------------------------------------------------------------ 起動と登録

    @GameTest(template = EMPTY)
    public static void registriesAndConfig(GameTestHelper helper) {
        require(ModBlocks.TURF_LIGHT.isPresent() && ModBlocks.RAIL.isPresent() && ModBlocks.BETTING_TERMINAL.isPresent(), "blocks are not registered");
        require(ModItems.WHIP.isPresent() && ModItems.RACE_PROGRAM.isPresent() && ModItems.RACEHORSE_SPAWN_EGG.isPresent(), "items are not registered");
        require(ModEntities.RACEHORSE.isPresent() && ModEntities.JOCKEY.isPresent() && ModEntities.STARTING_GATE.isPresent(), "entities are not registered");
        Tuning t = KeibaConfig.tuning();
        require(t.cruiseFraction > 0.5D && t.cruiseFraction < 1.0D, "config is not readable: cruiseFraction=" + t.cruiseFraction);
        require(KeibaConfig.SERVER.defaultRunners.get() >= 2, "config is not readable: defaultRunners");
        log("registries and config OK");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void consoleCommands(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();
        for (String command : new String[]{"keiba help", "keiba course list", "keiba roster"}) {
            try {
                int result = server.getCommands().getDispatcher().execute(command, source);
                require(result > 0, "command returned " + result + ": " + command);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new GameTestAssertException("command failed: " + command + " -> " + e.getMessage());
            }
        }
        log("console commands OK");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void savedDataRoundTrip(GameTestHelper helper) {
        KeibaSavedData data = KeibaSavedData.get(helper.getLevel().getServer());
        data.ensureRoster(KeibaConfig.SERVER.rosterSize.get(), new Random(7L));
        UUID someone = UUID.randomUUID();
        data.setBalance(someone, 12345L);
        CompoundTag tag = data.save(new CompoundTag());
        KeibaSavedData copy = KeibaSavedData.load(tag);
        require(copy.roster().size() == data.roster().size(), "roster size changed: " + data.roster().size() + " -> " + copy.roster().size());
        require(copy.courses().size() == data.courses().size(), "course count changed");
        require(copy.getBalance(someone) == 12345L, "balance was not saved");
        require(!data.roster().isEmpty() && copy.roster().get(0).name.equals(data.roster().get(0).name), "roster horse name changed");
        log("saved data round trip OK (" + data.roster().size() + " roster horses)");
        helper.succeed();
    }

    // ------------------------------------------------------------------ エンティティ

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void entitiesSpawnTickAndSave(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        RacehorseEntity horse = ModEntities.RACEHORSE.get().create(level);
        require(horse != null, "racehorse could not be created");
        horse.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        horse.randomizeProfile(new Random(3L));
        require(level.addFreshEntity(horse), "racehorse could not be added to the world");
        JockeyEntity jockey = ModEntities.JOCKEY.get().create(level);
        require(jockey != null, "jockey could not be created");
        jockey.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        require(level.addFreshEntity(jockey), "jockey could not be added to the world");
        StartingGateEntity gate = ModEntities.STARTING_GATE.get().create(level);
        require(gate != null, "starting gate could not be created");
        gate.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        require(level.addFreshEntity(gate), "starting gate could not be added to the world");
        // レースが管理していない発馬機は自動で片づけられるので、テストの間は管理中として登録しておく
        RaceManager.manage(gate.getUUID());

        CompoundTag tag = horse.saveWithoutId(new CompoundTag());
        RacehorseEntity copy = ModEntities.RACEHORSE.get().create(level);
        require(copy != null, "second racehorse could not be created");
        copy.load(tag);
        require(copy.getStats().speed == horse.getStats().speed && copy.getStats().style == horse.getStats().style, "stats were not saved");
        require(copy.getCoat() == horse.getCoat(), "coat was not saved");
        require(copy.getHorseName().equals(horse.getHorseName()), "name was not saved");
        copy.discard();

        helper.runAfterDelay(60L, () -> {
            require(horse.isAlive(), "racehorse disappeared after 3 seconds");
            require(gate.isAlive(), "a managed starting gate disappeared after 3 seconds");
            require(!jockey.isAlive(), "a jockey without a race should have left by itself");
            log("entities OK: " + horse.getHorseName() + " " + horse.getCoat().label + " speed " + horse.getStats().speed);
            RaceManager.unmanage(gate.getUUID());
            horse.discard();
            gate.discard();
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ 競馬場の建設 → レース → 払戻

    /** テストの進み具合 */
    private static final class RaceRun {
        int stage;
        String failure;
        RaceSession session;
        long balanceBefore;
        long stakes;
        int waited;
        int maxRunners;
        double bestDistance;
        boolean sawGates;
        boolean sawJockeys;
    }

    @GameTest(template = EMPTY, timeoutTicks = 9000)
    public static void courseIsBuiltAndRaceFinishes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        KeibaSavedData data = KeibaSavedData.get(server);
        BlockPos base = helper.absolutePos(BlockPos.ZERO);
        int cx = base.getX() + 400;
        int cz = base.getZ() + 400;
        level.getChunk(cx >> 4, cz >> 4);
        int gy = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx, cz) - 1;
        Racecourse course = new Racecourse("CIテスト", level.dimension(), cx, gy, cz, 0, CourseSize.SMALL, false);
        data.addCourse(course);
        RaceManager.startBuild(new CourseBuilder(level, course, null));
        log("building a small course at " + cx + ", " + gy + ", " + cz);

        ServerPlayer bettor = FakePlayerFactory.getMinecraft(level);
        RaceRun run = new RaceRun();

        helper.succeedWhen(() -> {
            // succeedWhen の中では「例外 = まだ」なので、本当の失敗は覚えておいて毎回投げ直す (時間切れで失敗になる)
            if (run.failure != null) throw new GameTestAssertException(run.failure);
            try {
                stepRace(run, level, server, data, course, bettor);
            } catch (GameTestAssertException e) {
                throw e;
            } catch (RuntimeException e) {
                run.failure = "exception in stage " + run.stage + ": " + e;
                KeibaCraft.LOGGER.error("[KEIBA-CI] race test failed", e);
                throw new GameTestAssertException(run.failure);
            }
        });
    }

    private static GameTestAssertException waiting(String what) {
        return new GameTestAssertException("waiting: " + what);
    }

    private static void fail(RaceRun run, String message) {
        run.failure = message;
        log("FAILED: " + message);
        throw new GameTestAssertException(message);
    }

    private static void stepRace(RaceRun run, ServerLevel level, MinecraftServer server, KeibaSavedData data, Racecourse course, ServerPlayer bettor) {
        switch (run.stage) {
            case 0: {
                if (RaceManager.isBuilding(course.name)) throw waiting("course is being built");
                // コースの上が芝、内ラチがあるか
                double[] onTurf = course.geometry(Surface.TURF).world(10.0D, 3.0D);
                BlockState turf = level.getBlockState(BlockPos.containing(onTurf[0], course.gy, onTurf[1]));
                if (!turf.is(ModBlocks.TURF_LIGHT.get()) && !turf.is(ModBlocks.TURF_DARK.get())) {
                    fail(run, "expected turf on the track but found " + turf);
                }
                double[] onDirt = course.geometry(Surface.DIRT).world(10.0D, 3.0D);
                BlockState dirt = level.getBlockState(BlockPos.containing(onDirt[0], course.gy, onDirt[1]));
                if (!dirt.is(ModBlocks.DIRT_TRACK.get())) {
                    fail(run, "expected dirt track but found " + dirt);
                }
                int rails = 0;
                int terminals = 0;
                for (com.keibacraft.core.CoursePlan.Placement p : course.plan().features()) {
                    BlockState state = level.getBlockState(course.toWorld(p.u, p.y, p.v));
                    if (p.block == com.keibacraft.core.CoursePlan.B.RAIL && state.is(ModBlocks.RAIL.get())) rails++;
                    if (p.block == com.keibacraft.core.CoursePlan.B.TERMINAL && state.is(ModBlocks.BETTING_TERMINAL.get())) terminals++;
                }
                if (rails < 200) fail(run, "only " + rails + " rail blocks were placed");
                if (terminals < 1) fail(run, "no betting terminal was placed");
                log("course built: rails=" + rails + " terminals=" + terminals);
                String error = RaceManager.startRace(server, course, Surface.TURF, 1000, 8);
                if (error != null) fail(run, "race could not start: " + error);
                run.session = RaceManager.session(course.name);
                if (run.session == null) fail(run, "no session after startRace");
                run.stage = 1;
                throw waiting("race started");
            }
            case 1: {
                RaceSession s = run.session;
                if (s.phase() == RaceSession.Phase.ENTRY) {
                    s.skipPhase();
                    throw waiting("entry skipped");
                }
                if (s.phase() != RaceSession.Phase.BETTING) fail(run, "expected BETTING but phase is " + s.phase());
                run.maxRunners = s.entries.size();
                if (run.maxRunners != 8) fail(run, "expected 8 runners but got " + run.maxRunners);
                // 全部の馬の単勝と、馬連・3連単を 1 点ずつ買う
                data.setBalance(bettor.getUUID(), 100000L);
                run.balanceBefore = data.getBalance(bettor.getUUID());
                List<String> card = new ArrayList<>();
                for (RaceEntry e : s.entries) {
                    String error = s.placeBet(bettor, BetType.WIN, new int[]{e.number}, 100);
                    if (error != null) fail(run, "win bet on " + e.number + " was refused: " + error);
                    run.stakes += 100;
                    card.add(e.number + ":" + e.name + "(" + e.stats.style.label + ")");
                }
                String error = s.placeBet(bettor, BetType.QUINELLA, new int[]{1, 2}, 200);
                if (error != null) fail(run, "quinella bet was refused: " + error);
                run.stakes += 200;
                error = s.placeBet(bettor, BetType.TRIFECTA, new int[]{3, 1, 2}, 100);
                if (error != null) fail(run, "trifecta bet was refused: " + error);
                run.stakes += 100;
                if (s.placeBet(bettor, BetType.WIN, new int[]{99}, 100) == null) fail(run, "a bet on a horse that does not exist was accepted");
                if (data.getBalance(bettor.getUUID()) != run.balanceBefore - run.stakes) fail(run, "stakes were not taken from the wallet");
                log(s.title() + " / " + s.conditionsLabel() + " / " + String.join(" ", card));
                run.stage = 2;
                throw waiting("bets placed");
            }
            case 2: {
                // パドックを 5 秒歩かせてから締め切る
                RaceSession s = run.session;
                if (++run.waited < 100) throw waiting("paddock parade");
                int paraded = 0;
                for (RaceEntry e : s.entries) {
                    if (e.horse != null && e.horse.isAlive()) paraded++;
                }
                if (paraded != run.maxRunners) fail(run, "only " + paraded + " horses are in the paddock");
                s.skipPhase();
                run.stage = 3;
                run.waited = 0;
                throw waiting("betting closed");
            }
            case 3: {
                RaceSession s = run.session;
                if (s.phase() == RaceSession.Phase.BETTING) throw waiting("gate phase");
                if (s.phase() == RaceSession.Phase.GATE_IN) {
                    for (RaceEntry e : s.entries) {
                        if (e.horse != null && e.horse.getRaceState() == RacehorseEntity.STATE_GATED) run.sawGates = true;
                        if (e.jockey != null && e.jockey.isAlive() && e.jockey.getVehicle() == e.horse) run.sawJockeys = true;
                    }
                    throw waiting("horses are in the gates");
                }
                if (s.phase() == RaceSession.Phase.RUNNING) {
                    for (RaceEntry e : s.entries) run.bestDistance = Math.max(run.bestDistance, e.distRun);
                    if (++run.waited % 200 == 0) {
                        StringBuilder sb = new StringBuilder("running t=" + s.raceTicks() + " :");
                        for (RaceEntry e : s.entries) {
                            sb.append(' ').append(e.number).append('=').append((int) e.distRun).append(e.finished ? "F" : e.out() ? "X" : "");
                        }
                        log(sb.toString());
                    }
                    throw waiting("race is running");
                }
                if (s.phase() != RaceSession.Phase.RESULT && s.phase() != RaceSession.Phase.DONE) fail(run, "unexpected phase " + s.phase());
                if (!run.sawGates) fail(run, "horses were never put into the starting gates");
                if (!run.sawJockeys) fail(run, "jockeys never rode the horses");
                List<RaceEntry> finished = new ArrayList<>();
                for (RaceEntry e : s.entries) {
                    if (e.finished && !e.out()) finished.add(e);
                }
                finished.sort((a, b) -> Integer.compare(a.position, b.position));
                StringBuilder sb = new StringBuilder("result:");
                for (RaceEntry e : finished) {
                    sb.append(' ').append(e.position).append("着[").append(e.number).append("]").append(e.name).append(' ').append(RaceUtil.formatTime(e.finishTime));
                }
                for (RaceEntry e : s.entries) {
                    if (e.out()) sb.append(" 除外[").append(e.number).append("]").append(e.outReason);
                }
                log(sb.toString());
                if (finished.size() < run.maxRunners - 1) fail(run, "only " + finished.size() + " of " + run.maxRunners + " horses finished");
                RaceEntry winner = finished.get(0);
                if (winner.position != 1) fail(run, "winner has position " + winner.position);
                double seconds = winner.finishTime / 20.0D;
                if (seconds < 45.0D || seconds > 110.0D) fail(run, "winning time for 1000m is not plausible: " + seconds + "s");
                long balance = data.getBalance(bettor.getUUID());
                long payout = balance - (run.balanceBefore - run.stakes);
                log("stakes " + run.stakes + " payout " + payout + " (winner " + winner.number + ")");
                if (payout < 110L) fail(run, "the winning ticket was not paid: payout " + payout);
                if (course.records.isEmpty()) fail(run, "course record was not stored");
                run.stage = 4;
                return;
            }
            default:
                return;
        }
    }
}
