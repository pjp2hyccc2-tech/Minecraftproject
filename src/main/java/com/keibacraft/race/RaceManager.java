package com.keibacraft.race;

import com.keibacraft.build.CourseBuilder;
import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.Going;
import com.keibacraft.core.Surface;
import com.keibacraft.data.KeibaSavedData;
import com.keibacraft.entity.RacehorseEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** サーバー全体のレース・建設の管理 */
public final class RaceManager {
    /** レース中にコースのチャンクを読み込んだままにするためのチケット (更新しないと 5 秒で切れる) */
    public static final TicketType<ChunkPos> RACE_TICKET = TicketType.create("keibacraft_race", Comparator.comparingLong(ChunkPos::toLong), 100);

    private static final Map<String, RaceSession> SESSIONS = new LinkedHashMap<>();
    private static final Set<UUID> MANAGED = new HashSet<>();
    private static final Map<String, Integer> AUTO_WAIT = new HashMap<>();
    private static final Map<String, Long> LAST_RAIN = new HashMap<>();
    private static final List<CourseBuilder> BUILDS = new ArrayList<>();
    private static final Random RNG = new Random();

    private RaceManager() {
    }

    // ------------------------------------------------------------------ 管理下のエンティティ

    public static void manage(UUID id) {
        MANAGED.add(id);
    }

    public static void unmanage(UUID id) {
        MANAGED.remove(id);
    }

    /** レースのために一時的に出しているエンティティか (違えば自分で消える) */
    public static boolean isManaged(UUID id) {
        return MANAGED.contains(id);
    }

    public static boolean isRosterBusy(UUID rosterId) {
        for (RaceSession s : SESSIONS.values()) {
            if (s.usesRoster(rosterId)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 毎tick

    public static void tick(MinecraftServer server) {
        if (!BUILDS.isEmpty()) {
            Iterator<CourseBuilder> it = BUILDS.iterator();
            while (it.hasNext()) {
                CourseBuilder b = it.next();
                b.tick();
                if (b.isDone()) it.remove();
            }
        }
        if (!SESSIONS.isEmpty()) {
            for (RaceSession s : new ArrayList<>(SESSIONS.values())) {
                s.tick();
                if (s.phase() == RaceSession.Phase.DONE) {
                    SESSIONS.remove(s.course.name);
                }
            }
        }
        if (server.getTickCount() % 20 == 0) {
            for (ServerLevel level : server.getAllLevels()) {
                if (level.isRaining()) {
                    LAST_RAIN.put(level.dimension().location().toString(), level.getGameTime());
                }
            }
            autoTick(server);
        }
    }

    private static void autoTick(MinecraftServer server) {
        KeibaSavedData data = KeibaSavedData.get(server);
        int interval = KeibaConfig.SERVER.autoIntervalSeconds.get();
        for (Racecourse c : data.courses()) {
            if (!c.auto || SESSIONS.containsKey(c.name) || isBuilding(c.name)) {
                AUTO_WAIT.remove(c.name);
                continue;
            }
            if (KeibaConfig.SERVER.autoNeedsSpectators.get() && !hasSpectators(server, c)) {
                continue;
            }
            int waited = AUTO_WAIT.getOrDefault(c.name, 0) + 1;
            if (waited >= interval) {
                AUTO_WAIT.remove(c.name);
                String err = startRace(server, c, null, 0, 0);
                if (err != null) {
                    com.keibacraft.KeibaCraft.LOGGER.warn("Auto race at {} could not start: {}", c.name, err);
                }
            } else {
                AUTO_WAIT.put(c.name, waited);
            }
        }
    }

    private static boolean hasSpectators(MinecraftServer server, Racecourse c) {
        double r = KeibaConfig.SERVER.spectatorRadius.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level().dimension().equals(c.dimension) && c.distanceSqTo(p.getX(), p.getZ()) <= r * r) return true;
        }
        return false;
    }

    public static void clear() {
        SESSIONS.clear();
        MANAGED.clear();
        AUTO_WAIT.clear();
        LAST_RAIN.clear();
        BUILDS.clear();
    }

    // ------------------------------------------------------------------ レース

    public static Collection<RaceSession> sessions() {
        return SESSIONS.values();
    }

    @Nullable
    public static RaceSession session(String courseName) {
        return SESSIONS.get(courseName);
    }

    @Nullable
    public static RaceSession sessionById(int id) {
        for (RaceSession s : SESSIONS.values()) {
            if (s.id == id) return s;
        }
        return null;
    }

    private static Going goingFor(ServerLevel level, Racecourse c) {
        if (!KeibaConfig.SERVER.goingByWeather.get()) return Going.GOOD;
        BlockPos pos = new BlockPos(c.cx, c.gy + 2, c.cz);
        if (level.isRainingAt(pos)) {
            return level.isThundering() ? Going.HEAVY : Going.SOFT;
        }
        Long last = LAST_RAIN.get(level.dimension().location().toString());
        if (last != null && level.getGameTime() - last < 6000L && !level.isRaining()) {
            return Going.YIELDING;
        }
        return Going.GOOD;
    }

    private static int randomDistance(Racecourse c) {
        List<Integer> list = new ArrayList<>();
        for (String s : KeibaConfig.SERVER.randomDistances.get().split(",")) {
            try {
                int v = Integer.parseInt(s.trim());
                if (v >= 200 && v <= 6000) list.add(v);
            } catch (NumberFormatException ignored) {
                // 数字でないものは無視
            }
        }
        if (list.isEmpty()) return KeibaConfig.SERVER.defaultDistance.get();
        return list.get(RNG.nextInt(list.size()));
    }

    /**
     * レースを始める。
     *
     * @param surface  null ならランダム
     * @param distance 0 以下ならランダム
     * @param runners  0 以下なら設定の標準頭数
     * @return 成功なら null、失敗なら理由
     */
    public static String startRace(MinecraftServer server, Racecourse course, @Nullable Surface surface, int distance, int runners) {
        if (SESSIONS.containsKey(course.name)) return "この競馬場ではすでにレースが進行中です";
        if (isBuilding(course.name)) return "この競馬場はまだ建設中です";
        ServerLevel level = server.getLevel(course.dimension);
        if (level == null) return "競馬場のあるディメンションが見つかりません";
        Surface sf = surface != null ? surface : (RNG.nextInt(100) < KeibaConfig.SERVER.dirtRaceChance.get() ? Surface.DIRT : Surface.TURF);
        int dist = distance > 0 ? distance : randomDistance(course);
        int max = course.size.maxRunners(sf);
        int n = runners > 0 ? runners : KeibaConfig.SERVER.defaultRunners.get();
        n = Math.max(2, Math.min(max, n));
        int gradedChance = KeibaConfig.SERVER.gradedRaceChance.get();
        int roll = RNG.nextInt(100);
        int grade = roll < gradedChance / 4 ? 1 : (roll < gradedChance ? 2 : 0);
        RaceSession s = new RaceSession(course, level, sf, dist, goingFor(level, course), n, grade);
        SESSIONS.put(course.name, s);
        KeibaSavedData.get(server).setDirty();
        s.start();
        if (s.phase() == RaceSession.Phase.DONE) {
            SESSIONS.remove(course.name);
        }
        return null;
    }

    @Nullable
    public static Racecourse nearestCourse(ServerPlayer player, double maxDistance) {
        KeibaSavedData data = KeibaSavedData.get(player.server);
        Racecourse best = null;
        double bestD = Double.MAX_VALUE;
        for (Racecourse c : data.courses()) {
            if (!c.dimension.equals(player.level().dimension())) continue;
            if (!c.contains(player.getX(), player.getZ(), maxDistance)) continue;
            double d = c.distanceSqTo(player.getX(), player.getZ());
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    @Nullable
    public static RaceSession nearestSession(ServerPlayer player, double maxDistance) {
        // まず自分が関わっているレース
        for (RaceSession s : SESSIONS.values()) {
            if (s.entryOf(player.getUUID()) != null) return s;
        }
        Racecourse c = nearestCourse(player, maxDistance);
        return c == null ? null : SESSIONS.get(c.name);
    }

    public static void message(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal("[競馬] ").withStyle(ChatFormatting.GREEN).append(Component.literal(text).withStyle(color)));
    }

    /** 馬券発売機・出馬表アイテムから呼ばれる */
    public static void openBettingFor(ServerPlayer player) {
        RaceSession s = nearestSession(player, 400.0D);
        if (s == null) {
            Racecourse c = nearestCourse(player, 400.0D);
            if (c == null) {
                message(player, "近くに競馬場がありません。/keiba course create <名前> で建設できます", ChatFormatting.GRAY);
            } else if (isBuilding(c.name)) {
                message(player, c.name + " は建設中です", ChatFormatting.GRAY);
            } else {
                message(player, c.name + " では今レースが開催されていません。スターター旗を使うか /keiba race start " + c.name + " で始められます", ChatFormatting.GRAY);
            }
            return;
        }
        if (s.phase() == RaceSession.Phase.ENTRY) {
            message(player, s.title() + " は出走受付中です。発売開始まで " + com.keibacraft.core.RaceUtil.formatCountdown(s.ticksLeft()), ChatFormatting.YELLOW);
            return;
        }
        s.sendInfo(player, true);
    }

    /** スターター旗から呼ばれる: 受付中なら出走登録、開催していなければレース開始 */
    public static void useStarterFlag(ServerPlayer player) {
        RaceSession s = nearestSession(player, 400.0D);
        if (s != null) {
            if (s.phase() == RaceSession.Phase.ENTRY && player.getVehicle() instanceof RacehorseEntity) {
                String err = s.join(player);
                if (err != null) message(player, err, ChatFormatting.RED);
            } else {
                message(player, s.title() + " [" + s.phase().label + "] が進行中です", ChatFormatting.YELLOW);
            }
            return;
        }
        Racecourse c = nearestCourse(player, 400.0D);
        if (c == null) {
            message(player, "近くに競馬場がありません。/keiba course create <名前> で建設できます", ChatFormatting.GRAY);
            return;
        }
        if (!KeibaConfig.SERVER.playersCanStartRaces.get() && !player.hasPermissions(2)) {
            message(player, "レースを始める権限がありません", ChatFormatting.RED);
            return;
        }
        String err = startRace(player.server, c, null, 0, 0);
        if (err != null) message(player, err, ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ 建設

    public static boolean isBuilding(String courseName) {
        for (CourseBuilder b : BUILDS) {
            if (b.courseName().equals(courseName)) return true;
        }
        return false;
    }

    public static void startBuild(CourseBuilder builder) {
        BUILDS.add(builder);
    }

    public static int buildCount() {
        return BUILDS.size();
    }
}
