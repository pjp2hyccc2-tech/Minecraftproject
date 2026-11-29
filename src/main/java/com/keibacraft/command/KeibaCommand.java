package com.keibacraft.command;

import net.minecraft.world.level.block.Blocks;
import com.keibacraft.build.CourseBuilder;
import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.BetType;
import com.keibacraft.core.CoursePlan;
import com.keibacraft.core.CourseSize;
import com.keibacraft.core.HorseStats;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.core.Surface;
import com.keibacraft.data.KeibaSavedData;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.RaceSession;
import com.keibacraft.race.Racecourse;
import com.keibacraft.race.RosterHorse;
import com.keibacraft.registry.ModItems;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /keiba コマンド */
public final class KeibaCommand {
    private static final class Pending {
        Racecourse course;
        long expires;
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private static final SuggestionProvider<CommandSourceStack> COURSES = (ctx, builder) -> {
        List<String> names = new ArrayList<>();
        for (Racecourse c : KeibaSavedData.get(ctx.getSource().getServer()).courses()) names.add(c.name);
        return SharedSuggestionProvider.suggest(names, builder);
    };
    private static final SuggestionProvider<CommandSourceStack> BET_TYPES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Arrays.asList("win", "place", "quinella", "exacta", "wide", "trio", "trifecta"), builder);

    private KeibaCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("keiba")
                .executes(ctx -> help(ctx.getSource()))
                .then(Commands.literal("help").executes(ctx -> help(ctx.getSource())))
                .then(Commands.literal("kit").executes(ctx -> kit(ctx.getSource())))
                // ---- 競馬場
                .then(Commands.literal("course")
                        .then(Commands.literal("create")
                                .then(sizeArgs("s", CourseSize.SMALL))
                                .then(sizeArgs("m", CourseSize.MEDIUM))
                                .then(sizeArgs("l", CourseSize.LARGE)))
                        .then(Commands.literal("confirm").executes(ctx -> courseConfirm(ctx.getSource())))
                        .then(Commands.literal("list").executes(ctx -> courseList(ctx.getSource())))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(COURSES)
                                        .executes(ctx -> courseRemove(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                        .then(Commands.literal("rebuild")
                                .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(COURSES)
                                        .executes(ctx -> courseRebuild(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                        .then(Commands.literal("tp")
                                .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(COURSES)
                                        .executes(ctx -> courseTp(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                        .then(Commands.literal("auto")
                                .then(Commands.literal("on").executes(ctx -> courseAuto(ctx.getSource(), true)))
                                .then(Commands.literal("off").executes(ctx -> courseAuto(ctx.getSource(), false))))
                        .then(Commands.literal("records").executes(ctx -> courseRecords(ctx.getSource()))))
                // ---- レース
                .then(Commands.literal("race")
                        .then(Commands.literal("start")
                                .executes(ctx -> raceStart(ctx.getSource(), null, 0, 0))
                                .then(Commands.literal("turf").then(distanceArgs(Surface.TURF)).executes(ctx -> raceStart(ctx.getSource(), Surface.TURF, 0, 0)))
                                .then(Commands.literal("dirt").then(distanceArgs(Surface.DIRT)).executes(ctx -> raceStart(ctx.getSource(), Surface.DIRT, 0, 0))))
                        .then(Commands.literal("cancel").executes(ctx -> raceCancel(ctx.getSource())))
                        .then(Commands.literal("skip").executes(ctx -> raceSkip(ctx.getSource()))))
                .then(Commands.literal("join").executes(ctx -> join(ctx.getSource())))
                .then(Commands.literal("leave").executes(ctx -> leave(ctx.getSource())))
                .then(Commands.literal("ride")
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, 18))
                                .executes(ctx -> ride(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "number")))))
                .then(Commands.literal("odds").executes(ctx -> odds(ctx.getSource())))
                // ---- 馬券
                .then(Commands.literal("bet")
                        .executes(ctx -> openBetting(ctx.getSource()))
                        .then(Commands.argument("type", StringArgumentType.word()).suggests(BET_TYPES)
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("n1", IntegerArgumentType.integer(1, 18))
                                                .executes(ctx -> bet(ctx, 1))
                                                .then(Commands.argument("n2", IntegerArgumentType.integer(1, 18))
                                                        .executes(ctx -> bet(ctx, 2))
                                                        .then(Commands.argument("n3", IntegerArgumentType.integer(1, 18))
                                                                .executes(ctx -> bet(ctx, 3))))))))
                .then(Commands.literal("wallet")
                        .executes(ctx -> wallet(ctx.getSource()))
                        .then(Commands.literal("give").requires(src -> src.hasPermission(2))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer())
                                                .executes(ctx -> walletGive(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), IntegerArgumentType.getInteger(ctx, "amount"), false)))))
                        .then(Commands.literal("set").requires(src -> src.hasPermission(2))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                                .executes(ctx -> walletGive(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), IntegerArgumentType.getInteger(ctx, "amount"), true))))))
                .then(Commands.literal("exchange")
                        .then(Commands.literal("buy")
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 6400))
                                        .executes(ctx -> exchange(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count"), true))))
                        .then(Commands.literal("sell")
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 6400))
                                        .executes(ctx -> exchange(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count"), false)))))
                // ---- 馬
                .then(Commands.literal("horse")
                        .then(Commands.literal("info").executes(ctx -> horseInfo(ctx.getSource())))
                        .then(Commands.literal("name")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> horseName(ctx.getSource(), StringArgumentType.getString(ctx, "name"))))))
                .then(Commands.literal("roster")
                        .executes(ctx -> roster(ctx.getSource(), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1, 100))
                                .executes(ctx -> roster(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "page"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> sizeArgs(String literal, CourseSize size) {
        return Commands.literal(literal)
                .then(Commands.literal("left").then(nameArg(size, false)))
                .then(Commands.literal("right").then(nameArg(size, true)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> nameArg(CourseSize size, boolean clockwise) {
        return Commands.argument("name", StringArgumentType.greedyString())
                .executes(ctx -> courseCreate(ctx.getSource(), size, clockwise, StringArgumentType.getString(ctx, "name")));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> distanceArgs(Surface surface) {
        return Commands.argument("distance", IntegerArgumentType.integer(200, 6000))
                .executes(ctx -> raceStart(ctx.getSource(), surface, IntegerArgumentType.getInteger(ctx, "distance"), 0))
                .then(Commands.argument("runners", IntegerArgumentType.integer(2, 18))
                        .executes(ctx -> raceStart(ctx.getSource(), surface, IntegerArgumentType.getInteger(ctx, "distance"), IntegerArgumentType.getInteger(ctx, "runners"))));
    }

    // ------------------------------------------------------------------ 共通

    private static void ok(CommandSourceStack src, String text) {
        src.sendSuccess(() -> Component.literal("[競馬] ").withStyle(ChatFormatting.GREEN).append(Component.literal(text).withStyle(ChatFormatting.WHITE)), false);
    }

    private static int fail(CommandSourceStack src, String text) {
        src.sendFailure(Component.literal("[競馬] " + text));
        return 0;
    }

    private static void line(CommandSourceStack src, String text, ChatFormatting color) {
        src.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }

    private static int help(CommandSourceStack src) {
        line(src, "━━━ KeibaCraft (競馬) コマンド ━━━", ChatFormatting.GOLD);
        line(src, "/keiba kit … ムチ・出馬表・スターター旗をもらう", ChatFormatting.WHITE);
        line(src, "/keiba course create <s|m|l> <left|right> <名前> … 競馬場を建設 (向いている方向にコースができる)", ChatFormatting.WHITE);
        line(src, "/keiba course list / tp <名前> / auto <on|off> / records / remove <名前> / rebuild <名前>", ChatFormatting.WHITE);
        line(src, "/keiba race start [turf|dirt] [距離] [頭数] … 近くの競馬場でレース開始  (cancel / skip)", ChatFormatting.WHITE);
        line(src, "/keiba join … 乗っている馬で出走登録  /keiba ride <馬番> … 所属馬に騎乗  /keiba leave", ChatFormatting.WHITE);
        line(src, "/keiba odds … 出馬表  /keiba bet … 購入画面  /keiba bet <種類> <金額> <馬番…>", ChatFormatting.WHITE);
        line(src, "  種類: win単勝 place複勝 quinella馬連 exacta馬単 wide trio3連複 trifecta3連単", ChatFormatting.GRAY);
        line(src, "/keiba wallet … 所持金  /keiba exchange buy|sell <個数> … アイテムと両替", ChatFormatting.WHITE);
        line(src, "/keiba horse info / name <名前>  /keiba roster … 所属馬の一覧", ChatFormatting.WHITE);
        line(src, "騎乗中: 前進=馬なり / ダッシュ=追う / 抑える=G / ムチ=V / 出馬表=B (操作設定で変更可)", ChatFormatting.AQUA);
        return 1;
    }

    private static int kit(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(ModItems.WHIP.get()));
        items.add(new ItemStack(ModItems.RACE_PROGRAM.get()));
        items.add(new ItemStack(ModItems.STARTER_FLAG.get()));
        if (src.hasPermission(2) || player.isCreative()) {
            items.add(new ItemStack(ModItems.RACEHORSE_SPAWN_EGG.get(), 2));
        }
        for (ItemStack stack : items) {
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        ok(src, "競馬セットを渡しました (ムチ・出馬表・スターター旗)");
        return 1;
    }

    private static Racecourse nearCourse(CommandSourceStack src) throws CommandSyntaxException {
        return RaceManager.nearestCourse(src.getPlayerOrException(), 400.0D);
    }

    private static RaceSession nearSession(CommandSourceStack src) throws CommandSyntaxException {
        return RaceManager.nearestSession(src.getPlayerOrException(), 400.0D);
    }

    // ------------------------------------------------------------------ 競馬場

    private static int courseCreate(CommandSourceStack src, CourseSize size, boolean clockwise, String rawName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (KeibaConfig.SERVER.buildNeedsOp.get() && !src.hasPermission(2)) {
            return fail(src, "競馬場の建設には管理者権限(OP)が必要です");
        }
        String name = rawName.trim();
        if (name.isEmpty() || name.length() > 16) return fail(src, "名前は 1〜16 文字にしてください");
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        if (data.course(name) != null) return fail(src, "同じ名前の競馬場がすでにあります: " + name);
        ServerLevel level = src.getLevel();
        CoursePlan plan = new CoursePlan(size, clockwise);
        // プレイヤーの背中側がスタンド (+v)、向いている方向にコースができる
        Direction stand = player.getDirection().getOpposite();
        int rot = stand.get2DDataValue() & 3;
        BlockPos feet = player.blockPosition();
        int gy = feet.getY() - 1;
        // プレイヤーの立ち位置 = スタンド最前列の中央 (uf, A1)
        Racecourse origin = new Racecourse(name, level.dimension(), 0, gy, 0, rot, size, clockwise);
        BlockPos offset = origin.toWorld(plan.uf, 0, plan.A1);
        Racecourse course = new Racecourse(name, level.dimension(), feet.getX() - offset.getX(), gy, feet.getZ() - offset.getZ(), rot, size, clockwise);
        // スーパーフラットは地面のすぐ下が世界の底なので、地面の下は 1 ブロックあれば建てられるようにする
        if (gy + plan.roofY + 2 >= level.getMaxBuildHeight() || gy - 1 < level.getMinBuildHeight()) {
            return fail(src, "この高さには建てられません");
        }
        for (Racecourse other : data.courses()) {
            if (other.dimension.equals(level.dimension()) && other.distanceSqTo(course.cx, course.cz) < 500.0D * 500.0D) {
                double d = Math.sqrt(other.distanceSqTo(course.cx, course.cz));
                if (d < (plan.maxU + other.plan().maxU + 20)) {
                    return fail(src, "近くに別の競馬場 (" + other.name + ") があります。もっと離れた場所に建ててください");
                }
            }
        }
        Pending p = new Pending();
        p.course = course;
        p.expires = level.getGameTime() + 20L * 60L;
        PENDING.put(player.getUUID(), p);
        int w = plan.maxU - plan.minU + 1;
        int d = plan.maxV - plan.minV + 1;
        ok(src, "「" + name + "」(" + size.label + "・" + course.directionLabel() + ") を建設します");
        line(src, " 敷地: 約 " + w + " × " + d + " ブロック。いま立っている場所がスタンド最前列、正面にコースができます", ChatFormatting.WHITE);
        line(src, " ※ 敷地内の地形・建物は上書きされます。平らな場所 (スーパーフラットなど) がおすすめです", ChatFormatting.RED);
        line(src, " よければ 60秒以内に /keiba course confirm を実行してください", ChatFormatting.YELLOW);
        return 1;
    }

    private static int courseConfirm(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        Pending p = PENDING.remove(player.getUUID());
        ServerLevel level = src.getLevel();
        if (p == null || level.getGameTime() > p.expires || !p.course.dimension.equals(level.dimension())) {
            return fail(src, "確認待ちの建設がありません。/keiba course create からやり直してください");
        }
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        if (data.course(p.course.name) != null) return fail(src, "同じ名前の競馬場がすでにあります");
        data.addCourse(p.course);
        RaceManager.startBuild(new CourseBuilder(level, p.course, player));
        ok(src, p.course.name + " の建設を開始しました。完成までしばらくお待ちください");
        return 1;
    }

    private static int courseList(CommandSourceStack src) {
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        if (data.courses().isEmpty()) {
            ok(src, "競馬場はまだありません。/keiba course create <s|m|l> <left|right> <名前> で建設できます");
            return 1;
        }
        line(src, "━━ 競馬場の一覧 ━━", ChatFormatting.GOLD);
        for (Racecourse c : data.courses()) {
            RaceSession s = RaceManager.session(c.name);
            String state = RaceManager.isBuilding(c.name) ? "建設中" : s != null ? s.raceName + " " + s.phase().label : "開催なし";
            line(src, " " + c.name + " [" + c.size.label + "・" + c.directionLabel() + "] (" + c.cx + ", " + c.gy + ", " + c.cz + ") " + (c.auto ? "自動開催 " : "") + state, ChatFormatting.WHITE);
        }
        return 1;
    }

    private static int courseRemove(CommandSourceStack src, String name) {
        if (KeibaConfig.SERVER.buildNeedsOp.get() && !src.hasPermission(2)) return fail(src, "管理者権限(OP)が必要です");
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        name = name.trim();
        Racecourse course = data.course(name);
        if (course == null) return fail(src, "その名前の競馬場はありません: " + name);
        RaceSession s = RaceManager.session(name);
        if (s != null) s.cancel("競馬場が削除されたため中止します");
        data.removeCourse(name);
        // ナイター用の見えない光源は、残っていると気づきにくいので取り除く
        int lights = 0;
        ServerLevel level = src.getServer().getLevel(course.dimension);
        if (level != null) {
            for (CoursePlan.Placement p : course.plan().features()) {
                if (p.block != CoursePlan.B.LIGHT) continue;
                BlockPos pos = course.toWorld(p.u, p.y, p.v);
                if (level.getBlockState(pos).is(Blocks.LIGHT)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    lights++;
                }
            }
        }
        ok(src, name + " の登録を削除しました (建物はそのまま残ります" + (lights > 0 ? "。見えない光源 " + lights + " 個は取り除きました)" : ")"));
        return 1;
    }

    private static int courseRebuild(CommandSourceStack src, String name) throws CommandSyntaxException {
        if (KeibaConfig.SERVER.buildNeedsOp.get() && !src.hasPermission(2)) return fail(src, "管理者権限(OP)が必要です");
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        Racecourse c = data.course(name.trim());
        if (c == null) return fail(src, "その名前の競馬場はありません: " + name);
        if (RaceManager.isBuilding(c.name)) return fail(src, "すでに建設中です");
        if (RaceManager.session(c.name) != null) return fail(src, "レース中は建て直せません");
        ServerLevel level = src.getServer().getLevel(c.dimension);
        if (level == null) return fail(src, "ディメンションが見つかりません");
        RaceManager.startBuild(new CourseBuilder(level, c, src.getPlayer()));
        ok(src, c.name + " を建て直します");
        return 1;
    }

    private static int courseTp(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        Racecourse c = data.course(name.trim());
        if (c == null) return fail(src, "その名前の競馬場はありません: " + name);
        ServerLevel level = src.getServer().getLevel(c.dimension);
        if (level == null) return fail(src, "ディメンションが見つかりません");
        int[] spot = c.plan().deckSpot();
        BlockPos pos = c.toWorld(spot[0], spot[1], spot[2]);
        float yaw = c.worldFacing(2).toYRot();
        player.teleportTo(level, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, yaw, 10.0F);
        ok(src, c.name + " のスタンドへ移動しました");
        return 1;
    }

    private static int courseAuto(CommandSourceStack src, boolean on) throws CommandSyntaxException {
        if (!src.hasPermission(2) && !KeibaConfig.SERVER.playersCanStartRaces.get()) return fail(src, "権限がありません");
        Racecourse c = nearCourse(src);
        if (c == null) return fail(src, "近くに競馬場がありません");
        c.auto = on;
        KeibaSavedData.get(src.getServer()).setDirty();
        ok(src, c.name + " の自動開催を " + (on ? "オン" : "オフ") + " にしました" + (on ? " (レースが終わると " + KeibaConfig.SERVER.autoIntervalSeconds.get() + "秒後に次のレース)" : ""));
        return 1;
    }

    private static int courseRecords(CommandSourceStack src) throws CommandSyntaxException {
        Racecourse c = nearCourse(src);
        if (c == null) return fail(src, "近くに競馬場がありません");
        line(src, "━━ " + c.name + " のレコードタイム ━━", ChatFormatting.GOLD);
        if (c.records.isEmpty()) {
            line(src, " まだ記録がありません", ChatFormatting.GRAY);
            return 1;
        }
        List<String> keys = new ArrayList<>(c.records.keySet());
        keys.sort(Comparator.comparing((String k) -> k.substring(0, 1)).thenComparingInt(k -> Integer.parseInt(k.substring(1))));
        for (String k : keys) {
            String sf = k.startsWith("T") ? "芝" : "ダート";
            line(src, " " + sf + k.substring(1) + "m  " + RaceUtil.formatTime(c.records.get(k)) + "  " + c.recordHolders.getOrDefault(k, ""), ChatFormatting.WHITE);
        }
        return 1;
    }

    // ------------------------------------------------------------------ レース

    private static int raceStart(CommandSourceStack src, Surface surface, int distance, int runners) throws CommandSyntaxException {
        if (!src.hasPermission(2) && !KeibaConfig.SERVER.playersCanStartRaces.get()) return fail(src, "レースを始める権限がありません");
        Racecourse c = nearCourse(src);
        if (c == null) return fail(src, "近くに競馬場がありません。/keiba course create で建設するか、/keiba course tp で移動してください");
        String err = RaceManager.startRace(src.getServer(), c, surface, distance, runners);
        if (err != null) return fail(src, err);
        return 1;
    }

    private static int raceCancel(CommandSourceStack src) throws CommandSyntaxException {
        if (!src.hasPermission(2)) return fail(src, "管理者権限(OP)が必要です");
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで進行中のレースがありません");
        s.cancel("主催者によりレースが中止されました");
        return 1;
    }

    private static int raceSkip(CommandSourceStack src) throws CommandSyntaxException {
        if (!src.hasPermission(2) && !KeibaConfig.SERVER.playersCanStartRaces.get()) return fail(src, "権限がありません");
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで進行中のレースがありません");
        s.skipPhase();
        ok(src, "待ち時間を短縮しました");
        return 1;
    }

    private static int join(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで受付中のレースがありません");
        String err = s.join(player);
        if (err != null) return fail(src, err);
        return 1;
    }

    private static int leave(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで進行中のレースがありません");
        String err = s.leave(player);
        if (err != null) return fail(src, err);
        ok(src, "取り消しました");
        return 1;
    }

    private static int ride(CommandSourceStack src, int number) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで進行中のレースがありません");
        String err = s.rideRequest(player, number);
        if (err != null) return fail(src, err);
        return 1;
    }

    private static int odds(CommandSourceStack src) throws CommandSyntaxException {
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで進行中のレースがありません");
        for (Component c : s.describe()) {
            src.sendSuccess(() -> c, false);
        }
        return 1;
    }

    // ------------------------------------------------------------------ 馬券・所持金

    private static int openBetting(CommandSourceStack src) throws CommandSyntaxException {
        RaceManager.openBettingFor(src.getPlayerOrException());
        return 1;
    }

    private static BetType parseType(String s) {
        switch (s.toLowerCase(java.util.Locale.ROOT)) {
            case "win":
            case "tan":
            case "tansho":
                return BetType.WIN;
            case "place":
            case "fuku":
            case "fukusho":
                return BetType.PLACE;
            case "quinella":
            case "umaren":
                return BetType.QUINELLA;
            case "exacta":
            case "umatan":
                return BetType.EXACTA;
            case "wide":
                return BetType.WIDE;
            case "trio":
            case "sanrenpuku":
                return BetType.TRIO;
            case "trifecta":
            case "sanrentan":
                return BetType.TRIFECTA;
            default:
                return null;
        }
    }

    private static int bet(CommandContext<CommandSourceStack> ctx, int count) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        BetType type = parseType(StringArgumentType.getString(ctx, "type"));
        if (type == null) return fail(src, "馬券の種類: win place quinella exacta wide trio trifecta");
        if (type.picks != count) return fail(src, type.label + " は馬番を " + type.picks + " つ指定してください");
        int[] sel = new int[count];
        for (int i = 0; i < count; i++) sel[i] = IntegerArgumentType.getInteger(ctx, "n" + (i + 1));
        RaceSession s = nearSession(src);
        if (s == null) return fail(src, "近くで発売中のレースがありません");
        String err = s.placeBet(player, type, sel, IntegerArgumentType.getInteger(ctx, "amount"));
        if (err != null) return fail(src, err);
        return 1;
    }

    private static int wallet(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        long balance = KeibaSavedData.get(src.getServer()).getBalance(player.getUUID());
        ok(src, "所持金: " + RaceUtil.money(balance) + "円");
        return 1;
    }

    private static int walletGive(CommandSourceStack src, Collection<ServerPlayer> targets, int amount, boolean set) {
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        for (ServerPlayer p : targets) {
            if (set) data.setBalance(p.getUUID(), amount);
            else data.addBalance(p.getUUID(), amount);
            ok(src, p.getScoreboardName() + " の所持金: " + RaceUtil.money(data.getBalance(p.getUUID())) + "円");
        }
        return targets.size();
    }

    private static int exchange(CommandSourceStack src, int count, boolean buy) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (!KeibaConfig.SERVER.allowExchange.get()) return fail(src, "このサーバーでは両替できません");
        ResourceLocation id = ResourceLocation.tryParse(KeibaConfig.SERVER.currencyItem.get());
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == Items.AIR) return fail(src, "両替用のアイテムの設定が正しくありません");
        long value = KeibaConfig.SERVER.currencyValue.get();
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        String itemName = new ItemStack(item).getHoverName().getString();
        if (buy) {
            int have = player.getInventory().countItem(item);
            if (have < count) return fail(src, itemName + " が足りません (所持 " + have + "個)");
            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), count, player.inventoryMenu.getCraftSlots());
            data.addBalance(player.getUUID(), value * count);
            ok(src, itemName + " " + count + "個 → " + RaceUtil.money(value * count) + "円。所持金 " + RaceUtil.money(data.getBalance(player.getUUID())) + "円");
        } else {
            long cost = value * count;
            if (data.getBalance(player.getUUID()) < cost) return fail(src, "所持金が足りません (必要 " + RaceUtil.money(cost) + "円)");
            data.addBalance(player.getUUID(), -cost);
            int left = count;
            while (left > 0) {
                int n = Math.min(left, item.getMaxStackSize());
                ItemStack stack = new ItemStack(item, n);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
                left -= n;
            }
            ok(src, RaceUtil.money(cost) + "円 → " + itemName + " " + count + "個。所持金 " + RaceUtil.money(data.getBalance(player.getUUID())) + "円");
        }
        return 1;
    }

    // ------------------------------------------------------------------ 馬

    private static int horseInfo(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (!(player.getVehicle() instanceof RacehorseEntity horse)) return fail(src, "競走馬に乗ってから実行してください (しゃがんで右クリックでも見られます)");
        horse.sendInfo(player);
        return 1;
    }

    private static int horseName(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (!(player.getVehicle() instanceof RacehorseEntity horse)) return fail(src, "名前を付けたい競走馬に乗ってから実行してください");
        if (horse.isTemporary()) return fail(src, "所属馬の名前は変えられません");
        if (horse.getRaceState() != RacehorseEntity.STATE_FREE) return fail(src, "レース中は変えられません");
        name = name.trim();
        if (name.length() < 2 || name.length() > 9) return fail(src, "馬名は 2〜9 文字にしてください");
        horse.setCustomName(Component.literal(name));
        ok(src, "馬名を「" + name + "」にしました");
        return 1;
    }

    private static int roster(CommandSourceStack src, int page) {
        KeibaSavedData data = KeibaSavedData.get(src.getServer());
        data.ensureRoster(KeibaConfig.SERVER.rosterSize.get(), new java.util.Random());
        List<RosterHorse> list = new ArrayList<>(data.roster());
        list.sort(Comparator.comparingLong((RosterHorse h) -> -h.earnings).thenComparingInt(h -> -h.stats.overall()));
        int per = 10;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        int pg = Math.min(page, pages);
        line(src, "━━ 所属馬 (賞金順) " + pg + "/" + pages + " ━━", ChatFormatting.GOLD);
        for (int i = (pg - 1) * per; i < Math.min(list.size(), pg * per); i++) {
            RosterHorse h = list.get(i);
            HorseStats s = h.stats;
            line(src, " " + (i + 1) + ". " + h.name + " (" + s.sexLabel() + s.age + " " + h.coat.label + ") 総合" + s.overall() + " " + s.style.label
                    + " 芝" + HorseStats.APT[s.turfApt] + "ダ" + HorseStats.APT[s.dirtApt] + " " + h.starts + "戦" + h.wins + "勝 賞金" + RaceUtil.money(h.earnings), ChatFormatting.WHITE);
        }
        return 1;
    }
}
