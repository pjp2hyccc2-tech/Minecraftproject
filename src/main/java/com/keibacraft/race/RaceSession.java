package com.keibacraft.race;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.BetType;
import com.keibacraft.core.CoursePlan;
import com.keibacraft.core.CourseSize;
import com.keibacraft.core.Going;
import com.keibacraft.core.HorseNames;
import com.keibacraft.core.LaneAI;
import com.keibacraft.core.OddsCalculator;
import com.keibacraft.core.RaceDynamics;
import com.keibacraft.core.RaceSim;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.core.Surface;
import com.keibacraft.core.TrackGeometry;
import com.keibacraft.core.Tuning;
import com.keibacraft.data.KeibaSavedData;
import com.keibacraft.entity.JockeyEntity;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.entity.StartingGateEntity;
import com.keibacraft.item.BettingTicketItem;
import com.keibacraft.network.Network;
import com.keibacraft.network.S2CRaceHud;
import com.keibacraft.network.S2CRaceInfo;
import com.keibacraft.registry.ModEntities;
import com.keibacraft.registry.ModItems;
import com.keibacraft.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 1 レースぶんの進行。
 * 出走受付 → 馬券発売(パドック) → ゲートイン → レース → 確定・払戻 → 片付け。
 * すべてサーバー側で動き、クライアントには結果だけを送る (マルチプレイ対応)。
 */
public final class RaceSession {
    public enum Phase {
        ENTRY("出走受付中"), BETTING("馬券発売中"), GATE_IN("ゲートイン"), RUNNING("レース中"), RESULT("確定"), DONE("終了");

        public final String label;

        Phase(String label) {
            this.label = label;
        }
    }

    private static int nextId = 1;

    public final int id;
    public final Racecourse course;
    public final ServerLevel level;
    public final Surface surface;
    public final int distance;
    public final Going going;
    public final int targetRunners;
    /** 0 = 一般, 1 = G1, 2 = G2・G3 */
    public final int grade;
    public final String raceName;
    public final TrackGeometry geo;
    public final double laneMax;
    /** 最後の直線の長さ */
    public final double homeStraight;
    public final List<RaceEntry> entries = new ArrayList<>();

    private final MinecraftServer server;
    private final TrackGeometry paddock;
    private final CoursePlan plan;
    private final Random rng = new Random();
    private final Map<UUID, List<Bet>> bets = new LinkedHashMap<>();
    private final List<StartingGateEntity> gates = new ArrayList<>();
    private final Set<UUID> managed = new HashSet<>();
    private List<RaceEntry> finalOrder = new ArrayList<>();

    private Phase phase = Phase.ENTRY;
    private int phaseTicks;
    private int phaseDuration;
    private int age;
    private int raceTicks;
    private int firstFinishTick = -1;
    private double startS;
    private int runnersAtSale;
    private double[] oddsProb = new double[0];
    private int[] liveOrder = new int[0];
    private LaneAI.Runner[] runners = new LaneAI.Runner[0];
    private int nextCall;
    private boolean winnerPlaced;

    public RaceSession(Racecourse course, ServerLevel level, Surface surface, int distance, Going going, int runners, int grade) {
        this.id = nextId++;
        this.course = course;
        this.level = level;
        this.server = level.getServer();
        this.surface = surface;
        this.distance = distance;
        this.going = going;
        this.targetRunners = runners;
        this.grade = grade;
        this.plan = course.plan();
        this.geo = course.geometry(surface);
        this.paddock = course.paddockGeometry();
        this.laneMax = course.size.laneMax(surface);
        this.homeStraight = this.plan.finishS();
        course.raceCount++;
        int no = ((course.raceCount - 1) % 12) + 1;
        String label;
        if (grade == 1) label = HorseNames.gradedRaceName(rng, course.name, 1) + "(G1)";
        else if (grade == 2) label = HorseNames.gradedRaceName(rng, course.name, 2) + "(G" + (2 + rng.nextInt(2)) + ")";
        else label = "一般競走";
        this.raceName = "第" + no + "R " + label;
    }

    // ------------------------------------------------------------------ 基本

    public Phase phase() {
        return this.phase;
    }

    public int ticksLeft() {
        return Math.max(0, this.phaseDuration - this.phaseTicks);
    }

    public int raceTicks() {
        return this.raceTicks;
    }

    public String conditionsLabel() {
        return this.surface.label + this.distance + "m (" + this.going.label + ")";
    }

    public String title() {
        return this.course.name + " " + this.raceName + " " + this.conditionsLabel();
    }

    private void setPhase(Phase p, int duration) {
        this.phase = p;
        this.phaseTicks = 0;
        this.phaseDuration = duration;
    }

    private void manage(Entity entity) {
        this.managed.add(entity.getUUID());
        RaceManager.manage(entity.getUUID());
    }

    private void unmanage(Entity entity) {
        this.managed.remove(entity.getUUID());
        RaceManager.unmanage(entity.getUUID());
    }

    @Nullable
    public RaceEntry entryOf(UUID player) {
        for (RaceEntry e : this.entries) {
            if (player.equals(e.playerId)) return e;
        }
        return null;
    }

    @Nullable
    public RaceEntry entryByNumber(int number) {
        for (RaceEntry e : this.entries) {
            if (e.number == number) return e;
        }
        return null;
    }

    public boolean usesRoster(UUID rosterId) {
        for (RaceEntry e : this.entries) {
            if (rosterId.equals(e.rosterId)) return true;
        }
        return false;
    }

    private static MutableComponent prefixed(String text, ChatFormatting color) {
        return Component.literal("[競馬] ").withStyle(ChatFormatting.GREEN).append(Component.literal(text).withStyle(color));
    }

    /** 競馬場の近くにいる人・関係者にメッセージを送る */
    public void broadcast(Component message) {
        int radius = KeibaConfig.SERVER.announceRadius.get();
        double r2 = (double) radius * (double) radius;
        for (ServerPlayer p : this.server.getPlayerList().getPlayers()) {
            boolean near = radius <= 0 || (p.level() == this.level && this.course.distanceSqTo(p.getX(), p.getZ()) <= r2);
            if (near || this.entryOf(p.getUUID()) != null || this.bets.containsKey(p.getUUID())) {
                p.sendSystemMessage(message);
            }
        }
    }

    public void broadcast(String text) {
        this.broadcast(prefixed(text, ChatFormatting.WHITE));
    }

    private List<ServerPlayer> viewers() {
        List<ServerPlayer> list = new ArrayList<>();
        for (ServerPlayer p : this.server.getPlayerList().getPlayers()) {
            if ((p.level() == this.level && this.course.contains(p.getX(), p.getZ(), 96.0D))
                    || this.entryOf(p.getUUID()) != null || this.bets.containsKey(p.getUUID())) {
                list.add(p);
            }
        }
        return list;
    }

    private void playAt(double[] xz, SoundEvent sound, SoundSource source, float volume, float pitch) {
        this.level.playSound(null, xz[0], this.course.groundTopY() + 2.0D, xz[1], sound, source, volume, pitch);
    }

    private static void title(ServerPlayer p, String title, String subtitle, int stay) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(4, stay, 10));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
    }

    /** レース中はコース全体のチャンクを読み込んだままにする (馬が止まらないように) */
    private void keepLoaded() {
        int[] b = this.course.chunkBounds();
        for (int x = b[0]; x <= b[2]; x++) {
            for (int z = b[1]; z <= b[3]; z++) {
                ChunkPos pos = new ChunkPos(x, z);
                this.level.getChunkSource().addRegionTicket(RaceManager.RACE_TICKET, pos, 2, pos);
            }
        }
    }

    // ------------------------------------------------------------------ 進行

    public void start() {
        this.keepLoaded();
        int entrySeconds = KeibaConfig.SERVER.entrySeconds.get();
        if (entrySeconds > 0) {
            this.setPhase(Phase.ENTRY, entrySeconds * 20);
            this.broadcast(prefixed(this.title() + " の出走受付を開始しました", ChatFormatting.YELLOW));
            this.broadcast("自分の競走馬に乗って /keiba join (またはスターター旗を右クリック) で出走登録できます");
        } else {
            this.startBetting();
        }
    }

    public void tick() {
        if (this.phase == Phase.DONE) return;
        this.age++;
        this.phaseTicks++;
        if (this.age % 40 == 0) this.keepLoaded();
        switch (this.phase) {
            case ENTRY:
                if (this.phaseTicks >= this.phaseDuration) this.startBetting();
                break;
            case BETTING:
                this.tickBetting();
                break;
            case GATE_IN:
                this.tickGateIn();
                break;
            case RUNNING:
                this.tickRunning();
                break;
            case RESULT:
                this.tickResult();
                break;
            default:
                break;
        }
        if (this.phase != Phase.DONE && this.age % 4 == 0) this.sendHud();
    }

    /** 待ち時間を短縮する (/keiba race skip) */
    public void skipPhase() {
        if (this.phase == Phase.ENTRY || this.phase == Phase.BETTING || this.phase == Phase.RESULT) {
            this.phaseTicks = Math.max(this.phaseTicks, this.phaseDuration - 1);
        } else if (this.phase == Phase.GATE_IN) {
            this.phaseTicks = Math.max(this.phaseTicks, this.phaseDuration - 61);
        }
    }

    // ------------------------------------------------------------------ 出走登録

    public String join(ServerPlayer player) {
        if (this.phase != Phase.ENTRY) return "いまは出走登録の受付時間ではありません";
        if (!(player.getVehicle() instanceof RacehorseEntity horse)) return "競走馬に乗った状態で登録してください";
        if (horse.isTemporary() || horse.getRaceState() != RacehorseEntity.STATE_FREE) return "この馬は登録できません";
        if (this.entryOf(player.getUUID()) != null) return "すでに登録済みです";
        if (this.entries.size() >= this.targetRunners) return "このレースは満員です";
        RaceEntry e = new RaceEntry();
        e.horse = horse;
        e.playerOwned = true;
        e.playerId = player.getUUID();
        e.playerRidden = true;
        e.name = horse.getHorseName();
        e.jockeyName = player.getScoreboardName();
        e.npcJockeyName = HorseNames.jockey(this.rng);
        e.stats = horse.getStats().copy();
        e.coat = horse.getCoat();
        e.condition = horse.getCondition();
        e.starts = horse.getStarts();
        e.wins = horse.getWins();
        e.seconds = horse.getSeconds();
        e.thirds = horse.getThirds();
        int silkBase = this.rng.nextInt(JockeyEntity.SILK_COLORS.length);
        int silkPattern = (silkBase + 1 + this.rng.nextInt(JockeyEntity.SILK_COLORS.length - 1)) % JockeyEntity.SILK_COLORS.length;
        e.silks = this.rng.nextInt(JockeyEntity.PATTERN_COUNT) | (silkBase << 4) | (silkPattern << 8);
        this.entries.add(e);
        horse.setRaceState(RacehorseEntity.STATE_ENTERED);
        this.broadcast(player.getScoreboardName() + " さんの " + e.name + " が出走登録しました (" + this.entries.size() + "/" + this.targetRunners + ")");
        return null;
    }

    public String leave(ServerPlayer player) {
        RaceEntry e = this.entryOf(player.getUUID());
        if (e == null) return "このレースには登録していません";
        if (this.phase == Phase.ENTRY) {
            this.entries.remove(e);
            if (e.horse != null) e.horse.setRaceState(RacehorseEntity.STATE_FREE);
            this.broadcast(e.name + " が出走を取り消しました");
            return null;
        }
        if (this.phase == Phase.BETTING && !e.playerOwned) {
            e.playerId = null;
            e.playerRidden = false;
            e.jockeyName = e.npcJockeyName;
            player.stopRiding();
            this.spawnJockey(e);
            this.sendInfoToViewers();
            return null;
        }
        return "発売開始後は取り消せません (馬から降りるとNPC騎手に乗り替わります)";
    }

    /** 所属馬への騎乗を申し込む (馬券発売中のみ) */
    public String rideRequest(ServerPlayer player, int number) {
        if (this.phase != Phase.BETTING) return "騎乗の申し込みは馬券発売中だけです";
        if (this.entryOf(player.getUUID()) != null) return "すでにこのレースに騎乗予定です";
        RaceEntry e = this.entryByNumber(number);
        if (e == null || e.out()) return "その馬番の馬はいません";
        if (e.playerOwned) return "その馬は他のプレイヤーの持ち馬です";
        if (e.playerId != null) return "その馬にはすでに騎乗者がいます";
        RacehorseEntity h = e.horse;
        if (h == null || !h.isAlive()) return "その馬には乗れません";
        if (player.level() != this.level) return "競馬場のあるディメンションに来てください";
        if (e.jockey != null) {
            e.jockey.stopRiding();
            e.jockey.discard();
            this.unmanage(e.jockey);
            e.jockey = null;
        }
        h.clearAiDrive();
        player.stopRiding();
        player.teleportTo(h.getX(), h.getY(), h.getZ());
        player.startRiding(h, true);
        e.playerId = player.getUUID();
        e.playerRidden = true;
        e.riderlessTicks = 0;
        e.jockeyName = player.getScoreboardName();
        this.broadcast(e.numberedName() + " に " + player.getScoreboardName() + " さんが騎乗します");
        this.sendInfoToViewers();
        return null;
    }

    // ------------------------------------------------------------------ 馬券発売 (パドック)

    private int rollCondition() {
        int r = this.rng.nextInt(100);
        if (r < 8) return 2;
        if (r < 30) return 1;
        if (r < 72) return 0;
        if (r < 93) return -1;
        return -2;
    }

    private void startBetting() {
        KeibaSavedData data = KeibaSavedData.get(this.server);
        data.ensureRoster(KeibaConfig.SERVER.rosterSize.get(), this.rng);
        int need = this.targetRunners - this.entries.size();
        if (need > 0) {
            List<RosterHorse> picks = this.pickRoster(data, need);
            int total = this.entries.size() + picks.size();
            int i = 0;
            for (RosterHorse rh : picks) {
                double s = this.paddock.lap * i / Math.max(1, picks.size());
                double[] xz = this.paddock.world(s, 0.0D);
                RaceEntry e = this.spawnRosterEntry(rh, xz[0], xz[1], this.paddock.yawAt(s));
                if (e != null) this.entries.add(e);
                i++;
            }
            if (total != this.entries.size()) {
                // 生成に失敗した馬がいた
                com.keibacraft.KeibaCraft.LOGGER.warn("Some roster horses could not be spawned");
            }
        }
        if (this.entries.size() < Math.max(2, KeibaConfig.SERVER.minRunners.get())) {
            this.cancel("出走頭数が足りないため中止します");
            return;
        }
        // 枠順抽選
        Collections.shuffle(this.entries, this.rng);
        int n = this.entries.size();
        for (int i = 0; i < n; i++) {
            RaceEntry e = this.entries.get(i);
            e.number = i + 1;
            e.frame = RaceUtil.frameOf(e.number, n);
            if (e.horse != null) {
                e.horse.setRaceNumber(e.number);
                e.horse.setGoing(this.going);
            }
            if (e.jockey != null) e.jockey.setFrame(e.frame);
        }
        this.runnersAtSale = n;
        this.computeOdds();
        int bailout = KeibaConfig.SERVER.bailoutBalance.get();
        if (bailout > 0) {
            for (ServerPlayer p : this.viewers()) {
                if (data.getBalance(p.getUUID()) < bailout) {
                    data.setBalance(p.getUUID(), bailout);
                    p.sendSystemMessage(prefixed("所持金が少ないので " + RaceUtil.money(bailout) + "円 まで補充しました", ChatFormatting.GRAY));
                }
            }
        }
        this.setPhase(Phase.BETTING, KeibaConfig.SERVER.bettingSeconds.get() * 20);
        this.broadcast(prefixed(this.title() + " " + n + "頭立て 馬券発売中! 締切まで " + RaceUtil.formatCountdown(this.phaseDuration), ChatFormatting.YELLOW));
        this.broadcast("馬券発売機か出馬表(アイテム)を右クリックすると、出馬表と購入画面が開きます (/keiba odds でも見られます)");
        this.sendInfoToViewers();
        this.updateBoards();
    }

    /**
     * このレースの条件 (距離・馬場) での想定タイムが近い所属馬を選ぶ。
     * 実力が拮抗するので、レースごとの出来や展開で着順が入れ替わる。
     */
    private List<RosterHorse> pickRoster(KeibaSavedData data, int need) {
        Tuning t = KeibaConfig.tuning();
        List<RosterHorse> pool = new ArrayList<>();
        final Map<UUID, Double> time = new java.util.HashMap<>();
        for (RosterHorse rh : data.roster()) {
            if (RaceManager.isRosterBusy(rh.id)) continue;
            pool.add(rh);
            time.put(rh.id, RaceSim.timeTrial(rh.stats, t, 0, RaceDynamics.surfaceMul(rh.stats, this.surface, this.going), this.distance));
        }
        if (pool.isEmpty()) return pool;
        double target;
        if (!this.entries.isEmpty()) {
            // プレイヤーの馬がいるなら、その馬たちの実力に合わせる
            double sum = 0.0D;
            for (RaceEntry e : this.entries) {
                sum += RaceSim.timeTrial(e.stats, t, e.condition, RaceDynamics.surfaceMul(e.stats, this.surface, this.going), this.distance);
            }
            target = sum / this.entries.size();
        } else {
            List<RosterHorse> sorted = new ArrayList<>(pool);
            sorted.sort(Comparator.comparingDouble((RosterHorse h) -> time.get(h.id)));
            int half = Math.min(need, sorted.size()) / 2;
            int lo = half;
            int hi = Math.max(lo, sorted.size() - 1 - half);
            int idx;
            if (this.grade == 1) idx = lo;                                        // G1: 一番速い馬たち
            else if (this.grade == 2) idx = lo + this.rng.nextInt(Math.max(1, (hi - lo) / 3 + 1));
            else idx = lo + this.rng.nextInt(hi - lo + 1);
            target = time.get(sorted.get(Math.max(0, Math.min(sorted.size() - 1, idx))).id);
        }
        final double center = target;
        final Map<UUID, Double> key = new java.util.HashMap<>();
        for (RosterHorse rh : pool) {
            key.put(rh.id, Math.abs(time.get(rh.id) - center) + this.rng.nextDouble() * center * 0.003D);
        }
        pool.sort(Comparator.comparingDouble((RosterHorse h) -> key.get(h.id)));
        return new ArrayList<>(pool.subList(0, Math.min(need, pool.size())));
    }

    @Nullable
    private RaceEntry spawnRosterEntry(RosterHorse rh, double x, double z, float yaw) {
        RacehorseEntity horse = ModEntities.RACEHORSE.get().create(this.level);
        if (horse == null) return null;
        RaceEntry e = new RaceEntry();
        e.rosterId = rh.id;
        e.name = rh.name;
        e.jockeyName = rh.jockey;
        e.npcJockeyName = rh.jockey;
        e.stats = rh.stats.copy();
        e.coat = rh.coat;
        e.condition = this.rollCondition();
        e.silks = rh.silks;
        e.starts = rh.starts;
        e.wins = rh.wins;
        e.seconds = rh.seconds;
        e.thirds = rh.thirds;
        e.last5 = rh.last5.clone();
        horse.applyProfile(rh.name, e.stats, rh.coat, rh.marking);
        horse.setTemporary(true);
        horse.setCondition(e.condition);
        horse.setPersistenceRequired();
        horse.moveTo(x, this.course.groundTopY(), z, yaw, 0.0F);
        horse.setYHeadRot(yaw);
        horse.setYBodyRot(yaw);
        horse.setRaceState(RacehorseEntity.STATE_ENTERED);
        this.manage(horse);
        this.level.addFreshEntity(horse);
        e.horse = horse;
        this.spawnJockey(e);
        return e;
    }

    /** NPC騎手を乗せる */
    private void spawnJockey(RaceEntry e) {
        RacehorseEntity horse = e.horse;
        if (horse == null || !horse.isAlive()) return;
        if (e.jockey != null && e.jockey.isAlive() && e.jockey.getVehicle() == horse) return;
        if (e.jockey != null) {
            e.jockey.discard();
            this.unmanage(e.jockey);
            e.jockey = null;
        }
        JockeyEntity jockey = ModEntities.JOCKEY.get().create(this.level);
        if (jockey == null) return;
        jockey.moveTo(horse.getX(), horse.getY(), horse.getZ(), horse.getYRot(), 0.0F);
        jockey.setSilks(e.silks & 15, (e.silks >> 4) & 15, (e.silks >> 8) & 15);
        jockey.setFrame(Math.max(1, e.frame));
        jockey.setCustomName(Component.literal(e.npcJockeyName + " 騎手"));
        this.manage(jockey);
        this.level.addFreshEntity(jockey);
        jockey.startRiding(horse, true);
        e.jockey = jockey;
    }

    private void computeOdds() {
        Tuning t = KeibaConfig.tuning();
        int n = this.entries.size();
        double[] times = new double[n];
        for (int i = 0; i < n; i++) {
            RaceEntry e = this.entries.get(i);
            double surfaceMul = RaceDynamics.surfaceMul(e.stats, this.surface, this.going);
            e.trialTime = RaceSim.timeTrial(e.stats, t, e.condition, surfaceMul, this.distance);
            // 枠順の有利不利 (外枠ほど少し不利) もオッズに織り込む
            times[i] = e.trialTime * (1.0D + RaceDynamics.drawPenalty(t) * (e.number - 1));
        }
        double[] p = OddsCalculator.winProbabilities(times, Math.max(0.004D, t.formSigma), 4.0D, this.rng, 4000);
        this.oddsProb = OddsCalculator.distort(p, KeibaConfig.SERVER.oddsNoise.get(), this.rng);
    }

    private void tickBetting() {
        for (RaceEntry e : this.entries) {
            if (e.out() || e.playerOwned) continue;
            RacehorseEntity h = e.horse;
            if (h == null || !h.isAlive()) continue;
            if (e.playerId != null) {
                Entity first = h.getFirstPassenger();
                if (first instanceof ServerPlayer sp && sp.getUUID().equals(e.playerId)) {
                    e.riderlessTicks = 0;
                } else if (++e.riderlessTicks > 40) {
                    // 降りてしまったので NPC 騎手に戻す
                    e.playerId = null;
                    e.playerRidden = false;
                    e.riderlessTicks = 0;
                    e.jockeyName = e.npcJockeyName;
                    this.spawnJockey(e);
                    this.sendInfoToViewers();
                }
                continue;
            }
            // パドックを周回
            double[] sd = this.paddock.project(h.getX(), h.getZ());
            double[] target = this.paddock.world(sd[0] + 2.5D, 0.0D);
            float yaw = TrackGeometry.yawOf(target[0] - h.getX(), target[1] - h.getZ());
            h.setAiDrive(yaw, 0.055D);
        }
        int left = this.ticksLeft();
        if (left == 600 || left == 200) {
            this.broadcast("馬券の発売締切まで あと" + (left / 20) + "秒");
        }
        if (this.phaseTicks >= this.phaseDuration) this.startGateIn();
    }

    // ------------------------------------------------------------------ ゲートイン

    private void scratch(RaceEntry e, String reason) {
        e.outReason = reason;
        e.scratched = true;
        this.broadcast(prefixed(e.numberedName() + " は" + reason + "となりました (この馬を含む馬券は返還)", ChatFormatting.RED));
    }

    private double stallOffset(RaceEntry e) {
        return CourseSize.LANE_MIN + (e.number - 1) * CourseSize.GATE_PITCH;
    }

    private void startGateIn() {
        for (RaceEntry e : this.entries) {
            RacehorseEntity h = e.horse;
            if (h == null || !h.isAlive() || h.isRemoved() || h.level() != this.level) {
                this.scratch(e, "出走取消");
            }
        }
        this.refundScratched();
        int active = 0;
        for (RaceEntry e : this.entries) {
            if (!e.out()) active++;
        }
        if (active < Math.max(2, KeibaConfig.SERVER.minRunners.get())) {
            this.cancel("出走頭数が足りないため中止します");
            return;
        }
        this.startS = this.geo.wrap(this.plan.finishS() - this.distance);
        double y = this.course.groundTopY();
        float yaw = this.geo.yawAt(this.startS);
        for (RaceEntry e : this.entries) {
            if (e.out()) continue;
            RacehorseEntity h = e.horse;
            this.ensureRider(e);
            double d = this.stallOffset(e);
            double[] xz = this.geo.world(this.startS - 1.2D, d);
            h.clearAiDrive();
            if (!e.playerRidden) h.setAiDrive(yaw, 0.0D);
            h.setGateYaw(yaw);
            h.setGoing(this.going);
            h.setRaceNumber(e.number);
            h.setStaminaNow(1.0D);
            h.setRaceState(RacehorseEntity.STATE_GATED);
            placeHorse(h, xz[0], y, xz[1], yaw);
            e.dCmd = d;
            // ゲート
            StartingGateEntity gate = ModEntities.STARTING_GATE.get().create(this.level);
            if (gate != null) {
                gate.moveTo(xz[0], y, xz[1], yaw, 0.0F);
                gate.setNumber(e.number);
                gate.setFrame(e.frame);
                this.manage(gate);
                this.level.addFreshEntity(gate);
                this.gates.add(gate);
            }
        }
        this.setPhase(Phase.GATE_IN, KeibaConfig.SERVER.gateSeconds.get() * 20);
        this.broadcast(prefixed(this.title() + " 馬券の発売を締め切りました。まもなく発走です", ChatFormatting.YELLOW));
        if (KeibaConfig.SERVER.fanfare.get()) {
            int[] deck = this.plan.deckSpot();
            double[] xz = this.course.worldXZ(deck[0], this.plan.A1 - 2);
            this.playAt(xz, (this.grade > 0 ? ModSounds.FANFARE_GRADED : ModSounds.FANFARE).get(), SoundSource.RECORDS, 24.0F, 1.0F);
        }
        for (RaceEntry e : this.entries) {
            ServerPlayer rider = this.riderOf(e);
            if (rider != null) title(rider, "ゲートイン", e.numberedName(), 40);
        }
        this.sendInfoToViewers();
        this.updateBoards();
    }

    @Nullable
    private ServerPlayer riderOf(RaceEntry e) {
        if (e.out() || e.playerId == null) return null;
        return this.server.getPlayerList().getPlayer(e.playerId);
    }

    /** 騎乗者を確定する: プレイヤーがいれば乗せ、いなければ NPC 騎手 */
    private void ensureRider(RaceEntry e) {
        RacehorseEntity h = e.horse;
        if (h == null) return;
        ServerPlayer rider = e.playerId != null ? this.server.getPlayerList().getPlayer(e.playerId) : null;
        if (rider != null && rider.isAlive() && rider.level() == this.level) {
            if (e.jockey != null) {
                e.jockey.stopRiding();
                e.jockey.discard();
                this.unmanage(e.jockey);
                e.jockey = null;
            }
            if (rider.getVehicle() != h) {
                rider.stopRiding();
                rider.teleportTo(h.getX(), h.getY(), h.getZ());
                rider.startRiding(h, true);
            }
            e.playerRidden = true;
            e.jockeyName = rider.getScoreboardName();
        } else {
            if (e.playerId != null) {
                this.broadcast(e.numberedName() + " は騎手が不在のため " + e.npcJockeyName + " 騎手に乗り替わります");
            }
            e.playerId = null;
            e.playerRidden = false;
            e.jockeyName = e.npcJockeyName;
            h.ejectPassengers();
            this.spawnJockey(e);
            if (e.jockey != null) e.jockey.setFrame(e.frame);
        }
    }

    /** サーバー側から馬を動かす (プレイヤーが乗っている場合はそのクライアントにも知らせる) */
    public static void placeHorse(RacehorseEntity h, double x, double y, double z, float yaw) {
        h.absMoveTo(x, y, z, yaw, 0.0F);
        h.setYHeadRot(yaw);
        h.setYBodyRot(yaw);
        h.setDeltaMovement(Vec3.ZERO);
        if (h.getControllingPassenger() instanceof ServerPlayer sp) {
            sp.connection.send(new ClientboundMoveVehiclePacket(h));
        }
    }

    private void tickGateIn() {
        double y = this.course.groundTopY();
        float yaw = this.geo.yawAt(this.startS);
        for (RaceEntry e : this.entries) {
            if (e.out()) continue;
            RacehorseEntity h = e.horse;
            if (h == null || !h.isAlive()) continue;
            double[] xz = this.geo.world(this.startS - 1.2D, this.stallOffset(e));
            double dx = h.getX() - xz[0];
            double dz = h.getZ() - xz[1];
            if (dx * dx + dz * dz > 0.04D || Math.abs(Mth.wrapDegrees(h.getYRot() - yaw)) > 2.0F) {
                placeHorse(h, xz[0], y, xz[1], yaw);
            }
            if (!e.playerRidden) h.setAiDrive(yaw, 0.0D);
        }
        int left = this.ticksLeft();
        if (left == 60 || left == 40 || left == 20) {
            int sec = left / 20;
            for (ServerPlayer p : this.viewers()) {
                p.displayClientMessage(Component.literal("発走まで " + sec).withStyle(ChatFormatting.YELLOW), true);
                p.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 0.8F, 1.0F);
            }
        }
        if (this.phaseTicks >= this.phaseDuration) this.startRunning();
    }

    // ------------------------------------------------------------------ レース

    private void startRunning() {
        Tuning t = KeibaConfig.tuning();
        for (StartingGateEntity g : this.gates) g.setOpen(true);
        double[] gateXZ = this.geo.world(this.startS, this.laneMax / 2.0D);
        this.playAt(gateXZ, ModSounds.GATE_OPEN.get(), SoundSource.BLOCKS, 16.0F, 1.0F);
        for (RaceEntry e : this.entries) {
            if (e.out()) continue;
            RacehorseEntity h = e.horse;
            if (h == null) continue;
            h.setRaceState(RacehorseEntity.STATE_RACING);
            double[] sd = this.geo.project(h.getX(), h.getZ());
            e.lastS = sd[0];
            e.lastD = sd[1];
            e.distRun = this.geo.delta(this.startS, sd[0]);
            // その日の出来 (見えない運の要素)。最高速度にそのまま掛かる
            e.form = Mth.clamp(this.rng.nextGaussian() * t.formSigma, -0.03D, 0.03D);
            h.setPace(1.0D + e.form, 1.0D);
            // スタートの反応: 賢いほど速い。まれに出遅れ
            int base = 2 + this.rng.nextInt(5) + (int) Math.round((100 - e.stats.wisdom) / 25.0D);
            if (this.rng.nextInt(100) < 5) base += 10 + this.rng.nextInt(10);
            e.startDelay = e.playerRidden ? 0 : base;
            e.coolSpeed = 0.0D;
            ServerPlayer rider = this.riderOf(e);
            if (rider != null) title(rider, "スタート!", this.conditionsLabel(), 20);
        }
        this.raceTicks = 0;
        this.nextCall = 0;
        this.setPhase(Phase.RUNNING, KeibaConfig.SERVER.raceTimeLimitSeconds.get() * 20);
        this.broadcast(prefixed(this.raceName + " スタートしました!", ChatFormatting.AQUA));
    }

    private void removeGates() {
        for (StartingGateEntity g : this.gates) {
            g.discard();
            this.unmanage(g);
        }
        this.gates.clear();
    }

    private void outOfRace(RaceEntry e, String reason) {
        if (e.out() || e.finished) return;
        e.outReason = reason;
        RacehorseEntity h = e.horse;
        if (h != null && h.isAlive()) {
            h.setRaceState(RacehorseEntity.STATE_FINISHED);
            h.setPace(1.0D, 1.0D);
        }
        this.broadcast(prefixed(e.numberedName() + " は" + reason, ChatFormatting.RED));
    }

    private void tickRunning() {
        this.raceTicks++;
        if (this.raceTicks == 70) this.removeGates();
        Tuning t = KeibaConfig.tuning();
        int offLimit = KeibaConfig.SERVER.offCourseSeconds.get() * 20;
        int running = 0;
        // ---- 1) 全馬の位置を測る
        for (RaceEntry e : this.entries) {
            if (e.out()) continue;
            RacehorseEntity h = e.horse;
            if (h == null || h.isRemoved() || !h.isAlive()) {
                this.outOfRace(e, "競走中止");
                continue;
            }
            double[] sd = this.geo.project(h.getX(), h.getZ());
            e.lastDelta = this.geo.delta(e.lastS, sd[0]);
            e.lastS = sd[0];
            e.lastD = sd[1];
            if (e.finished) h.setPace(1.0D, 1.0D);
            else h.setPace(1.0D + e.form, RaceDynamics.curveBonus(this.geo, sd[0], Math.min(sd[1], this.laneMax), t));
        }
        this.updateRunners();
        // ---- 2) 進み具合の判定と AI
        for (int index = 0; index < this.entries.size(); index++) {
            RaceEntry e = this.entries.get(index);
            if (e.out()) continue;
            RacehorseEntity h = e.horse;
            if (h == null) continue;
            double[] sd = {e.lastS, e.lastD};
            double ds = e.lastDelta;
            if (!e.finished) {
                boolean off = sd[1] < -2.9D || sd[1] > this.laneMax + 1.5D;
                if (off) {
                    // コース外にいる間は距離を数えない (ショートカット防止)
                    e.offTicks++;
                    if (e.offTicks > offLimit) {
                        this.outOfRace(e, "失格 (コース外を走行)");
                        continue;
                    }
                } else {
                    e.offTicks = 0;
                    double prev = e.distRun;
                    e.distRun += ds;
                    if (e.distRun >= this.distance) {
                        double frac = ds > 1.0e-6D ? (this.distance - prev) / ds : 1.0D;
                        e.finishTime = (this.raceTicks - 1) + Mth.clamp(frac, 0.0D, 1.0D);
                        e.finished = true;
                        h.setRaceState(RacehorseEntity.STATE_FINISHED);
                        if (this.firstFinishTick < 0) {
                            this.firstFinishTick = this.raceTicks;
                            this.onFirstFinish(e);
                        }
                    }
                }
                if (e.playerRidden && !e.finished) {
                    Entity ctrl = h.getControllingPassenger();
                    if (ctrl instanceof ServerPlayer sp && sp.getUUID().equals(e.playerId)) {
                        e.riderlessTicks = 0;
                    } else if (++e.riderlessTicks > 40) {
                        this.outOfRace(e, "落馬・競走中止");
                        continue;
                    }
                }
                if (!e.finished) running++;
            }
            if (!e.playerRidden) RaceAI.drive(this, e, this.runners, index, t);
        }
        this.updateDrafting();
        this.updateLiveOrder();
        if (KeibaConfig.SERVER.liveCommentary.get()) this.commentary();
        // 1着がゴールしてから待つ時間 (長距離では長めに)
        int grace = Math.max(KeibaConfig.SERVER.finishGraceSeconds.get() * 20, (int) (this.firstFinishTick * 0.35D));
        boolean timeUp = this.phaseTicks >= this.phaseDuration || (this.firstFinishTick > 0 && this.raceTicks - this.firstFinishTick > grace);
        if (running == 0 || timeUp) {
            for (RaceEntry e : this.entries) {
                if (!e.out() && !e.finished) this.outOfRace(e, "タイムオーバー");
            }
            this.startResult();
        }
    }

    private void onFirstFinish(RaceEntry e) {
        this.broadcast(prefixed(e.numberedName() + " が先頭でゴールイン!", ChatFormatting.GOLD));
        int[] deck = this.plan.deckSpot();
        this.playAt(this.course.worldXZ(deck[0], this.plan.A1 - 2), ModSounds.CROWD_CHEER.get(), SoundSource.AMBIENT, 20.0F, 1.0F);
    }

    /** 進路取りの計算に使う、全馬の位置の一覧を更新する */
    private void updateRunners() {
        int n = this.entries.size();
        if (this.runners.length != n) {
            this.runners = new LaneAI.Runner[n];
            for (int i = 0; i < n; i++) this.runners[i] = new LaneAI.Runner();
        }
        for (int i = 0; i < n; i++) {
            RaceEntry e = this.entries.get(i);
            LaneAI.Runner r = this.runners[i];
            r.active = !e.out() && e.horse != null;
            r.s = e.lastS;
            r.d = e.lastD;
            r.speed = e.horse != null ? e.horse.getMeasuredSpeed() : 0.0D;
        }
    }

    /** すぐ前に馬がいれば風よけになってスタミナを節約できる */
    private void updateDrafting() {
        for (RaceEntry e : this.entries) {
            if (e.out() || e.horse == null) continue;
            boolean draft = false;
            if (!e.finished) {
                for (RaceEntry o : this.entries) {
                    if (o == e || o.out() || o.finished) continue;
                    double gap = this.geo.delta(e.lastS, o.lastS);
                    if (gap > RaceDynamics.DRAFT_MIN && gap < RaceDynamics.DRAFT_MAX && Math.abs(o.lastD - e.lastD) < RaceDynamics.DRAFT_WIDTH) {
                        draft = true;
                        break;
                    }
                }
            }
            e.horse.setDrafting(draft);
        }
    }

    private void updateLiveOrder() {
        List<RaceEntry> list = new ArrayList<>(this.entries);
        list.sort((a, b) -> {
            int ra = a.scratched ? 3 : a.out() ? 2 : a.finished ? 0 : 1;
            int rb = b.scratched ? 3 : b.out() ? 2 : b.finished ? 0 : 1;
            if (ra != rb) return Integer.compare(ra, rb);
            if (ra == 0) return Double.compare(a.finishTime, b.finishTime);
            if (ra == 1) return Double.compare(b.distRun, a.distRun);
            return Integer.compare(a.number, b.number);
        });
        int[] order = new int[list.size()];
        for (int i = 0; i < order.length; i++) order[i] = list.get(i).number;
        this.liveOrder = order;
    }

    @Nullable
    private RaceEntry leader() {
        RaceEntry best = null;
        for (RaceEntry e : this.entries) {
            if (e.out() || e.finished) continue;
            if (best == null || e.distRun > best.distRun) best = e;
        }
        return best;
    }

    private void commentary() {
        RaceEntry lead = this.leader();
        if (lead == null) return;
        double remaining = this.distance - lead.distRun;
        int[] marks = {800, 400, 200};
        if (this.nextCall == 0 && this.raceTicks == 100) {
            this.broadcast("先頭は " + lead.numberedName() + "!");
            this.nextCall = 1;
        }
        for (int i = 0; i < marks.length; i++) {
            int stage = i + 2;
            if (this.nextCall < stage && remaining <= marks[i] && this.distance > marks[i] + 150) {
                this.nextCall = stage;
                RaceEntry second = null;
                for (RaceEntry e : this.entries) {
                    if (e == lead || e.out() || e.finished) continue;
                    if (second == null || e.distRun > second.distRun) second = e;
                }
                String text = "残り" + marks[i] + "m! 先頭 " + lead.numberedName();
                if (second != null) {
                    double gap = lead.distRun - second.distRun;
                    text += "、2番手 " + second.numberedName() + " (" + RaceUtil.marginLabel(gap) + (gap >= 0.03D && gap / 2.4D >= 1.0D ? "馬身" : "") + "差)";
                }
                this.broadcast(text);
                break;
            }
        }
    }

    // ------------------------------------------------------------------ 確定・払戻

    private void startResult() {
        this.removeGates();
        List<RaceEntry> order = new ArrayList<>();
        for (RaceEntry e : this.entries) {
            if (e.finished && !e.out()) order.add(e);
        }
        order.sort((a, b) -> {
            int c = Double.compare(a.finishTime, b.finishTime);
            return c != 0 ? c : Integer.compare(a.number, b.number);
        });
        for (int i = 0; i < order.size(); i++) order.get(i).position = i + 1;
        this.finalOrder = order;
        this.updateLiveOrder();
        int[] nums = new int[order.size()];
        for (int i = 0; i < nums.length; i++) nums[i] = order.get(i).number;

        KeibaSavedData data = KeibaSavedData.get(this.server);
        // 結果の発表
        this.broadcast(Component.literal("━━━ " + this.title() + " 確定 ━━━").withStyle(ChatFormatting.GOLD));
        if (order.isEmpty()) {
            this.broadcast(Component.literal(" 完走した馬がいないため、レース不成立です").withStyle(ChatFormatting.RED));
        }
        for (int i = 0; i < Math.min(5, order.size()); i++) {
            RaceEntry e = order.get(i);
            String tail;
            if (i == 0) {
                tail = RaceUtil.formatTime(e.finishTime);
            } else {
                RaceEntry prev = order.get(i - 1);
                double speed = this.distance / Math.max(1.0D, e.finishTime);
                tail = RaceUtil.marginLabel((e.finishTime - prev.finishTime) * speed);
            }
            this.broadcast(Component.literal(" " + (i + 1) + "着 ").withStyle(i == 0 ? ChatFormatting.YELLOW : ChatFormatting.WHITE)
                    .append(Component.literal("[" + e.number + "] ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(e.name + "  " + tail + "  (" + e.jockeyName + ")").withStyle(ChatFormatting.WHITE)));
        }
        // レコード
        if (!order.isEmpty()) {
            RaceEntry w = order.get(0);
            String key = Racecourse.recordKey(this.surface, this.distance);
            Double best = this.course.records.get(key);
            if (best == null || w.finishTime < best) {
                this.course.records.put(key, w.finishTime);
                this.course.recordHolders.put(key, w.name);
                if (best != null) {
                    this.broadcast(prefixed("コースレコード更新! " + RaceUtil.formatTime(w.finishTime) + " (" + w.name + ")", ChatFormatting.LIGHT_PURPLE));
                }
            }
        }
        // 払戻
        this.announcePayouts(nums);
        this.settleBets(nums, data);
        // 成績と賞金
        long prize = KeibaConfig.SERVER.prizeMoney.get();
        for (RaceEntry e : this.entries) {
            if (e.scratched) continue;
            int pos = e.finished && !e.out() ? e.position : 99;
            long money = pos == 1 ? prize : pos == 2 ? prize * 40 / 100 : pos == 3 ? prize * 25 / 100 : 0;
            if (this.grade == 1) money *= 3;
            else if (this.grade == 2) money *= 2;
            if (e.rosterId != null) {
                RosterHorse rh = data.rosterHorse(e.rosterId);
                if (rh != null) rh.record(pos, money);
            } else if (e.horse != null) {
                e.horse.recordResult(pos);
            }
            ServerPlayer rider = e.playerId != null ? this.server.getPlayerList().getPlayer(e.playerId) : null;
            if (rider != null) {
                if (pos <= 18) {
                    title(rider, pos + "着", e.name + "  " + RaceUtil.formatTime(e.finishTime), 60);
                }
                if (money > 0) {
                    data.addBalance(rider.getUUID(), money);
                    rider.sendSystemMessage(prefixed(pos + "着の賞金 " + RaceUtil.money(money) + "円 を獲得!", ChatFormatting.GOLD));
                }
            }
        }
        data.setDirty();
        this.setPhase(Phase.RESULT, KeibaConfig.SERVER.resultSeconds.get() * 20);
        this.updateBoards();
        this.sendInfoToViewers();
    }

    private static String joinNumbers(int[] sel, boolean ordered) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sel.length; i++) {
            if (i > 0) sb.append(ordered ? "→" : "-");
            sb.append(sel[i]);
        }
        return sb.toString();
    }

    private static int[] sorted(int... v) {
        int[] c = v.clone();
        java.util.Arrays.sort(c);
        return c;
    }

    /** その組み合わせの 100円あたりの払戻額 */
    private long payoutPer100(BetType type, int[] sel) {
        if (this.oddsProb.length == 0) return 0;
        double odds = OddsCalculator.oddsFor(type, sel, this.oddsProb, BetType.placeCount(this.runnersAtSale), KeibaConfig.SERVER.takeoutRate.get());
        return Math.round(odds * 100.0D);
    }

    private boolean typeOnSale(BetType type) {
        if (!type.available(this.runnersAtSale)) return false;
        String disabled = KeibaConfig.SERVER.disabledBetTypes.get().toUpperCase(java.util.Locale.ROOT);
        for (String s : disabled.split(",")) {
            if (s.trim().equals(type.name())) return false;
        }
        return true;
    }

    private int betMask() {
        int mask = 0;
        if (!KeibaConfig.SERVER.bettingEnabled.get()) return 0;
        for (BetType t : BetType.values()) {
            if (this.typeOnSale(t)) mask |= 1 << t.ordinal();
        }
        return mask;
    }

    private void announcePayouts(int[] nums) {
        if (!KeibaConfig.SERVER.bettingEnabled.get() || nums.length == 0) return;
        int placeCount = BetType.placeCount(this.runnersAtSale);
        StringBuilder sb = new StringBuilder(" 払戻(100円あたり): ");
        if (this.typeOnSale(BetType.WIN)) sb.append("単勝 ").append(nums[0]).append("番 ").append(RaceUtil.money(this.payoutPer100(BetType.WIN, new int[]{nums[0]}))).append("円");
        if (this.typeOnSale(BetType.PLACE)) {
            sb.append(" / 複勝");
            for (int i = 0; i < Math.min(placeCount, nums.length); i++) {
                sb.append(' ').append(nums[i]).append("番 ").append(RaceUtil.money(this.payoutPer100(BetType.PLACE, new int[]{nums[i]}))).append("円");
            }
        }
        this.broadcast(Component.literal(sb.toString()).withStyle(ChatFormatting.GRAY));
        if (nums.length >= 2) {
            StringBuilder s2 = new StringBuilder(" ");
            if (this.typeOnSale(BetType.QUINELLA)) s2.append("馬連 ").append(joinNumbers(sorted(nums[0], nums[1]), false)).append(' ').append(RaceUtil.money(this.payoutPer100(BetType.QUINELLA, new int[]{nums[0], nums[1]}))).append("円");
            if (this.typeOnSale(BetType.EXACTA)) s2.append(" / 馬単 ").append(nums[0]).append("→").append(nums[1]).append(' ').append(RaceUtil.money(this.payoutPer100(BetType.EXACTA, new int[]{nums[0], nums[1]}))).append("円");
            if (nums.length >= 3) {
                if (this.typeOnSale(BetType.TRIO)) s2.append(" / 3連複 ").append(joinNumbers(sorted(nums[0], nums[1], nums[2]), false)).append(' ').append(RaceUtil.money(this.payoutPer100(BetType.TRIO, new int[]{nums[0], nums[1], nums[2]}))).append("円");
                if (this.typeOnSale(BetType.TRIFECTA)) s2.append(" / 3連単 ").append(joinNumbers(new int[]{nums[0], nums[1], nums[2]}, true)).append(' ').append(RaceUtil.money(this.payoutPer100(BetType.TRIFECTA, new int[]{nums[0], nums[1], nums[2]}))).append("円");
            }
            this.broadcast(Component.literal(s2.toString()).withStyle(ChatFormatting.GRAY));
        }
    }

    private void settleBets(int[] nums, KeibaSavedData data) {
        int placeCount = BetType.placeCount(this.runnersAtSale);
        for (Map.Entry<UUID, List<Bet>> en : this.bets.entrySet()) {
            long payout = 0L;
            long refund = 0L;
            long spent = 0L;
            int hits = 0;
            for (Bet b : en.getValue()) {
                spent += b.amount;
                if (nums.length < b.type.neededFinishers()) {
                    refund += b.amount;
                } else if (b.type.isHit(b.sel, nums, placeCount)) {
                    payout += Math.round(b.amount * b.odds);
                    hits++;
                }
            }
            if (payout + refund > 0) data.addBalance(en.getKey(), payout + refund);
            ServerPlayer p = this.server.getPlayerList().getPlayer(en.getKey());
            if (p != null) {
                if (hits > 0) {
                    p.sendSystemMessage(prefixed("的中! 払戻 " + RaceUtil.money(payout) + "円 (購入 " + RaceUtil.money(spent) + "円) → 所持金 " + RaceUtil.money(data.getBalance(en.getKey())) + "円", ChatFormatting.GOLD));
                    p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 0.8F, 1.2F);
                } else if (refund > 0) {
                    p.sendSystemMessage(prefixed("馬券が不成立のため " + RaceUtil.money(refund) + "円 を返還しました", ChatFormatting.GRAY));
                } else {
                    p.sendSystemMessage(prefixed("残念、馬券ははずれ… (購入 " + RaceUtil.money(spent) + "円) 所持金 " + RaceUtil.money(data.getBalance(en.getKey())) + "円", ChatFormatting.GRAY));
                }
            }
        }
        this.bets.clear();
    }

    /** 出走取消になった馬を含む馬券を返還する */
    private void refundScratched() {
        KeibaSavedData data = KeibaSavedData.get(this.server);
        for (Map.Entry<UUID, List<Bet>> en : this.bets.entrySet()) {
            long refund = 0L;
            List<Bet> keep = new ArrayList<>();
            for (Bet b : en.getValue()) {
                boolean hit = false;
                for (RaceEntry e : this.entries) {
                    if (e.scratched && b.includes(e.number)) {
                        hit = true;
                        break;
                    }
                }
                if (hit) refund += b.amount;
                else keep.add(b);
            }
            if (refund > 0) {
                data.addBalance(en.getKey(), refund);
                en.setValue(keep);
                ServerPlayer p = this.server.getPlayerList().getPlayer(en.getKey());
                if (p != null) p.sendSystemMessage(prefixed("出走取消のため " + RaceUtil.money(refund) + "円 を返還しました", ChatFormatting.GRAY));
            }
        }
    }

    private void tickResult() {
        // 勝ち馬をウィナーズサークルへ
        if (!this.winnerPlaced && this.phaseTicks >= 60 && !this.finalOrder.isEmpty()) {
            this.winnerPlaced = true;
            RaceEntry w = this.finalOrder.get(0);
            if (!w.playerRidden && w.horse != null && w.horse.isAlive()) {
                double[] spot = this.plan.winnerSpot();
                double[] xz = this.course.worldXZ(spot[0], spot[1]);
                float yaw = this.course.worldFacing(0).toYRot();
                w.horse.setAiDrive(yaw, 0.0D);
                placeHorse(w.horse, xz[0], this.course.groundTopY(), xz[1], yaw);
            }
        }
        if (KeibaConfig.SERVER.fireworks.get() && !this.finalOrder.isEmpty() && this.phaseTicks >= 20 && this.phaseTicks <= 140 && this.phaseTicks % 20 == 0) {
            for (int i = 0; i < 2; i++) {
                double u = this.plan.uf + (this.rng.nextDouble() - 0.5D) * 30.0D;
                double v = this.plan.Ra - 12.0D - this.rng.nextDouble() * 6.0D;
                double[] xz = this.course.worldXZ(u, v);
                this.launchFirework(xz[0], this.course.groundTopY() + 1.0D, xz[1]);
            }
        }
        // AI の馬はその場で止まる
        for (RaceEntry e : this.entries) {
            if (e.out() || e.playerRidden || e.horse == null || !e.horse.isAlive()) continue;
            if (this.winnerPlaced && !this.finalOrder.isEmpty() && e == this.finalOrder.get(0)) continue;
            RaceAI.coolDown(this, e);
        }
        if (this.phaseTicks >= this.phaseDuration) {
            this.cleanup();
        }
    }

    private void launchFirework(double x, double y, double z) {
        int[] palette = {0xE23A2E, 0x2F6FDE, 0xF2D024, 0x2FA84F, 0xF28A1E, 0xF58CB6, 0xFFFFFF};
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag explosion = new CompoundTag();
        explosion.putByte("Type", (byte) (this.rng.nextInt(2) == 0 ? 1 : 4));
        explosion.putIntArray("Colors", new int[]{palette[this.rng.nextInt(palette.length)], palette[this.rng.nextInt(palette.length)]});
        explosion.putIntArray("FadeColors", new int[]{0xFFFFFF});
        explosion.putBoolean("Trail", true);
        ListTag explosions = new ListTag();
        explosions.add(explosion);
        CompoundTag fireworks = new CompoundTag();
        fireworks.put("Explosions", explosions);
        fireworks.putByte("Flight", (byte) 2);
        stack.getOrCreateTag().put("Fireworks", fireworks);
        this.level.addFreshEntity(new FireworkRocketEntity(this.level, x, y, z, stack));
    }

    // ------------------------------------------------------------------ 掲示板 (看板)

    private void setSign(int[] local, String l0, String l1, String l2, String l3, DyeColor color) {
        BlockPos pos = this.course.toWorld(local[0], local[1], local[2]);
        if (this.level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = sign.getFrontText()
                    .setMessage(0, Component.literal(l0))
                    .setMessage(1, Component.literal(l1))
                    .setMessage(2, Component.literal(l2))
                    .setMessage(3, Component.literal(l3))
                    .setColor(color)
                    .setHasGlowingText(true);
            sign.setText(text, true);
        }
    }

    private void updateBoards() {
        boolean result = this.phase == Phase.RESULT;
        for (CoursePlan.Board board : new CoursePlan.Board[]{this.plan.infieldBoard, this.plan.hallBoard}) {
            this.setSign(board.slot(CoursePlan.SLOT_HEADER), this.course.name, this.raceName, "", "", DyeColor.WHITE);
            this.setSign(board.slot(CoursePlan.SLOT_HEADER + 1), this.surface.label, this.distance + "m", "馬場 " + this.going.label, "", DyeColor.WHITE);
            String state = this.phase.label;
            String time = result && !this.finalOrder.isEmpty() ? RaceUtil.formatTime(this.finalOrder.get(0).finishTime) : "";
            this.setSign(board.slot(CoursePlan.SLOT_HEADER + 2), state, time, "", "", result ? DyeColor.RED : DyeColor.YELLOW);
            for (int i = 0; i < 5; i++) {
                String rank = (i + 1) + "着";
                if (result && i < this.finalOrder.size()) {
                    RaceEntry e = this.finalOrder.get(i);
                    String tail;
                    if (i == 0) {
                        tail = RaceUtil.formatTime(e.finishTime);
                    } else {
                        double speed = this.distance / Math.max(1.0D, e.finishTime);
                        tail = RaceUtil.marginLabel((e.finishTime - this.finalOrder.get(i - 1).finishTime) * speed);
                    }
                    this.setSign(board.slot(CoursePlan.SLOT_RANK + i), rank, e.number + "番", e.name, tail, DyeColor.YELLOW);
                } else {
                    this.setSign(board.slot(CoursePlan.SLOT_RANK + i), rank, "", "", "", DyeColor.GRAY);
                }
            }
            BetType[] types = {BetType.WIN, BetType.PLACE, BetType.QUINELLA, BetType.EXACTA, BetType.TRIFECTA};
            for (int i = 0; i < 5; i++) {
                BetType type = types[i];
                String l1 = "", l2 = "";
                if (result && this.finalOrder.size() >= type.neededFinishers() && this.typeOnSale(type) && KeibaConfig.SERVER.bettingEnabled.get()) {
                    int[] sel = new int[type.picks];
                    for (int k = 0; k < sel.length; k++) sel[k] = this.finalOrder.get(k).number;
                    l1 = joinNumbers(type.ordered ? sel : sorted(sel), type.ordered);
                    l2 = RaceUtil.money(this.payoutPer100(type, sel)) + "円";
                }
                this.setSign(board.slot(CoursePlan.SLOT_PAY + i), type.label, l1, l2, "", DyeColor.LIGHT_BLUE);
            }
        }
    }

    // ------------------------------------------------------------------ 馬券

    /** @return 成功なら null、失敗なら理由 */
    public String placeBet(ServerPlayer player, BetType type, int[] sel, int amount) {
        if (!KeibaConfig.SERVER.bettingEnabled.get()) return "このサーバーでは馬券を発売していません";
        if (this.phase != Phase.BETTING) return "いまは馬券を買えません (発売時間外)";
        if (!this.typeOnSale(type)) return type.label + " は発売していません";
        if (!type.validSelection(sel, this.runnersAtSale)) return "馬番の選び方が正しくありません";
        for (int s : sel) {
            RaceEntry e = this.entryByNumber(s);
            if (e == null || e.out()) return s + "番は出走しません";
        }
        int min = KeibaConfig.SERVER.minBet.get();
        int max = KeibaConfig.SERVER.maxBet.get();
        if (amount < min) return "購入額は " + RaceUtil.money(min) + "円 以上にしてください";
        if (amount > max) return "購入額は 1点 " + RaceUtil.money(max) + "円 までです";
        if (!KeibaConfig.SERVER.allowJockeyBets.get() && this.entryOf(player.getUUID()) != null) return "騎乗するレースの馬券は買えません";
        KeibaSavedData data = KeibaSavedData.get(this.server);
        long balance = data.getBalance(player.getUUID());
        if (balance < amount) return "所持金が足りません (所持金 " + RaceUtil.money(balance) + "円)";
        List<Bet> list = this.bets.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        if (list.size() >= 40) return "1レースで買えるのは40点までです";
        int[] numbers = type.ordered ? sel.clone() : sorted(sel);
        double odds = OddsCalculator.oddsFor(type, numbers, this.oddsProb, BetType.placeCount(this.runnersAtSale), KeibaConfig.SERVER.takeoutRate.get());
        data.addBalance(player.getUUID(), -amount);
        list.add(new Bet(type, numbers, amount, odds));
        String desc = type.describe(numbers);
        player.sendSystemMessage(prefixed("購入: " + desc + "  " + RaceUtil.money(amount) + "円  (" + RaceUtil.oddsText(odds) + "倍)", ChatFormatting.WHITE));
        if (KeibaConfig.SERVER.ticketItems.get()) {
            ItemStack ticket = new ItemStack(ModItems.BETTING_TICKET.get());
            BettingTicketItem.write(ticket, this.title(), desc, amount, RaceUtil.oddsText(odds));
            if (!player.getInventory().add(ticket)) {
                player.drop(ticket, false);
            }
        }
        this.sendInfo(player, false);
        return null;
    }

    private void refundAll() {
        KeibaSavedData data = KeibaSavedData.get(this.server);
        for (Map.Entry<UUID, List<Bet>> en : this.bets.entrySet()) {
            long refund = 0L;
            for (Bet b : en.getValue()) refund += b.amount;
            if (refund > 0) {
                data.addBalance(en.getKey(), refund);
                ServerPlayer p = this.server.getPlayerList().getPlayer(en.getKey());
                if (p != null) p.sendSystemMessage(prefixed("レース中止のため " + RaceUtil.money(refund) + "円 を返還しました", ChatFormatting.GRAY));
            }
        }
        this.bets.clear();
    }

    // ------------------------------------------------------------------ 片付け

    /** レースを中止する (馬券は全額返還) */
    public void cancel(String reason) {
        if (this.phase == Phase.DONE) return;
        this.broadcast(prefixed(this.title() + " " + reason, ChatFormatting.RED));
        this.refundAll();
        this.cleanup();
    }

    private void cleanup() {
        this.removeGates();
        for (RaceEntry e : this.entries) {
            if (e.jockey != null) {
                e.jockey.stopRiding();
                e.jockey.discard();
                this.unmanage(e.jockey);
                e.jockey = null;
            }
            RacehorseEntity h = e.horse;
            if (h == null) continue;
            h.clearAiDrive();
            h.setDrafting(false);
            h.setPace(1.0D, 1.0D);
            if (h.isTemporary()) {
                h.ejectPassengers();
                h.discard();
                this.unmanage(h);
            } else if (h.isAlive()) {
                h.setRaceState(RacehorseEntity.STATE_FREE);
                h.setRaceNumber(0);
                h.setGoing(Going.GOOD);
            }
        }
        for (UUID id : new ArrayList<>(this.managed)) {
            RaceManager.unmanage(id);
        }
        this.managed.clear();
        this.phase = Phase.DONE;
        this.sendHud();
    }

    // ------------------------------------------------------------------ クライアントへの送信

    public void sendInfoToViewers() {
        for (ServerPlayer p : this.viewers()) {
            this.sendInfo(p, false);
        }
    }

    /** 出馬表・オッズ・所持金・自分の馬券を送る。open=true なら購入画面を開かせる。 */
    public void sendInfo(ServerPlayer player, boolean open) {
        KeibaSavedData data = KeibaSavedData.get(this.server);
        S2CRaceInfo msg = new S2CRaceInfo();
        msg.sessionId = this.id;
        msg.courseName = this.course.name;
        msg.raceName = this.raceName;
        msg.distance = this.distance;
        msg.surface = this.surface.ordinal();
        msg.going = this.going.ordinal();
        msg.phase = this.phase.ordinal();
        msg.ticksLeft = this.ticksLeft();
        msg.takeout = (float) (double) KeibaConfig.SERVER.takeoutRate.get();
        msg.minBet = KeibaConfig.SERVER.minBet.get();
        msg.maxBet = KeibaConfig.SERVER.maxBet.get();
        msg.betMask = this.betMask();
        msg.placeCount = BetType.placeCount(Math.max(this.runnersAtSale, this.entries.size()));
        msg.balance = data.getBalance(player.getUUID());
        msg.open = open;
        msg.probs = new float[this.oddsProb.length];
        for (int i = 0; i < this.oddsProb.length; i++) msg.probs[i] = (float) this.oddsProb[i];
        List<RaceEntry> sortedEntries = new ArrayList<>(this.entries);
        sortedEntries.sort(Comparator.comparingInt((RaceEntry e) -> e.number));
        for (RaceEntry e : sortedEntries) {
            S2CRaceInfo.EntryInfo info = new S2CRaceInfo.EntryInfo();
            info.number = e.number;
            info.frame = e.frame;
            info.name = e.name;
            info.jockey = e.jockeyName;
            info.coat = e.coat.ordinal();
            info.stats = e.stats.toArray();
            info.condition = e.condition;
            info.starts = e.starts;
            info.wins = e.wins;
            info.seconds = e.seconds;
            info.thirds = e.thirds;
            info.last5 = e.last5;
            info.playerRidden = e.playerId != null;
            info.playerOwned = e.playerOwned;
            info.out = e.out();
            msg.entries.add(info);
        }
        List<Bet> mine = this.bets.get(player.getUUID());
        if (mine != null) {
            for (Bet b : mine) {
                S2CRaceInfo.BetInfo bi = new S2CRaceInfo.BetInfo();
                bi.type = b.type.ordinal();
                bi.sel = b.sel;
                bi.amount = b.amount;
                bi.odds = (float) b.odds;
                msg.bets.add(bi);
            }
        }
        Network.sendTo(player, msg);
    }

    private void sendHud() {
        List<ServerPlayer> viewers = this.viewers();
        if (viewers.isEmpty()) return;
        RaceEntry lead = this.leader();
        for (ServerPlayer p : viewers) {
            S2CRaceHud msg = new S2CRaceHud();
            msg.sessionId = this.id;
            msg.phase = this.phase.ordinal();
            msg.ticksLeft = this.ticksLeft();
            msg.raceTicks = this.raceTicks;
            msg.distance = this.distance;
            msg.order = this.liveOrder;
            msg.leaderRemaining = lead != null ? (float) Math.max(0.0D, this.distance - lead.distRun) : 0.0F;
            RaceEntry mine = this.entryOf(p.getUUID());
            if (mine != null && !mine.scratched) {
                msg.myNumber = mine.number;
                msg.myRemaining = (float) Math.max(0.0D, this.distance - mine.distRun);
                int pos = 0;
                for (int i = 0; i < this.liveOrder.length; i++) {
                    if (this.liveOrder[i] == mine.number) {
                        pos = i + 1;
                        break;
                    }
                }
                msg.myPosition = pos;
                msg.myOut = mine.out();
            }
            Network.sendTo(p, msg);
        }
    }

    /** チャット用の出馬表 */
    public List<Component> describe() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("━━ " + this.title() + " [" + this.phase.label + "] ━━").withStyle(ChatFormatting.GOLD));
        if (this.phase == Phase.ENTRY) {
            lines.add(Component.literal(" 出走登録 " + this.entries.size() + "/" + this.targetRunners + "頭  締切まで " + RaceUtil.formatCountdown(this.ticksLeft())));
            return lines;
        }
        double takeout = KeibaConfig.SERVER.takeoutRate.get();
        int placeCount = BetType.placeCount(this.runnersAtSale);
        List<RaceEntry> sortedEntries = new ArrayList<>(this.entries);
        sortedEntries.sort(Comparator.comparingInt((RaceEntry e) -> e.number));
        for (RaceEntry e : sortedEntries) {
            String odds = "";
            if (!e.out() && this.oddsProb.length >= e.number && e.number >= 1) {
                odds = " 単勝" + RaceUtil.oddsText(OddsCalculator.oddsFor(BetType.WIN, new int[]{e.number}, this.oddsProb, placeCount, takeout));
            }
            lines.add(Component.literal(" " + e.frame + "枠 ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal("[" + e.number + "] ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(e.name + " (" + e.jockeyName + ") " + e.stats.style.label + " " + RacehorseEntity.conditionLabel(e.condition) + odds
                            + (e.out() ? " ×" + e.outReason : "")).withStyle(e.out() ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE)));
        }
        return lines;
    }

    /** レースに関わっている馬か */
    public boolean involves(RacehorseEntity horse) {
        for (RaceEntry e : this.entries) {
            if (e.horse == horse) return true;
        }
        return false;
    }
}
