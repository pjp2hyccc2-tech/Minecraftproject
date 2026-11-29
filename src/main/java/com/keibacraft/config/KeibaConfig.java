package com.keibacraft.config;

import com.keibacraft.core.Tuning;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 設定。
 * サーバー設定: ワールドの serverconfig/keibacraft-server.toml (マルチではサーバーの値が全員に同期される)
 * クライアント設定: config/keibacraft-client.toml
 */
public final class KeibaConfig {
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final Server SERVER;
    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    static {
        ForgeConfigSpec.Builder sb = new ForgeConfigSpec.Builder();
        SERVER = new Server(sb);
        SERVER_SPEC = sb.build();
        ForgeConfigSpec.Builder cb = new ForgeConfigSpec.Builder();
        CLIENT = new Client(cb);
        CLIENT_SPEC = cb.build();
    }

    private KeibaConfig() {
    }

    public static final class Server {
        // --- レース進行
        public final ForgeConfigSpec.IntValue entrySeconds;
        public final ForgeConfigSpec.IntValue bettingSeconds;
        public final ForgeConfigSpec.IntValue gateSeconds;
        public final ForgeConfigSpec.IntValue resultSeconds;
        public final ForgeConfigSpec.IntValue raceTimeLimitSeconds;
        public final ForgeConfigSpec.IntValue finishGraceSeconds;
        public final ForgeConfigSpec.IntValue defaultRunners;
        public final ForgeConfigSpec.IntValue minRunners;
        public final ForgeConfigSpec.IntValue defaultDistance;
        public final ForgeConfigSpec.ConfigValue<String> randomDistances;
        public final ForgeConfigSpec.IntValue dirtRaceChance;
        public final ForgeConfigSpec.IntValue gradedRaceChance;
        public final ForgeConfigSpec.BooleanValue goingByWeather;
        public final ForgeConfigSpec.BooleanValue playersCanStartRaces;
        public final ForgeConfigSpec.IntValue announceRadius;
        public final ForgeConfigSpec.BooleanValue fanfare;
        public final ForgeConfigSpec.BooleanValue fireworks;
        public final ForgeConfigSpec.BooleanValue liveCommentary;
        public final ForgeConfigSpec.IntValue offCourseSeconds;
        public final ForgeConfigSpec.IntValue rosterSize;
        // --- 自動開催
        public final ForgeConfigSpec.IntValue autoIntervalSeconds;
        public final ForgeConfigSpec.BooleanValue autoNeedsSpectators;
        public final ForgeConfigSpec.IntValue spectatorRadius;
        // --- 馬の走り
        public final ForgeConfigSpec.DoubleValue speedScale;
        public final ForgeConfigSpec.DoubleValue staminaScale;
        public final ForgeConfigSpec.DoubleValue accelScale;
        public final ForgeConfigSpec.DoubleValue holdFraction;
        public final ForgeConfigSpec.DoubleValue cruiseFraction;
        public final ForgeConfigSpec.DoubleValue exhaustedFraction;
        public final ForgeConfigSpec.DoubleValue whipBoost;
        public final ForgeConfigSpec.IntValue whipDurationTicks;
        public final ForgeConfigSpec.IntValue whipCooldownTicks;
        public final ForgeConfigSpec.DoubleValue whipStaminaCost;
        public final ForgeConfigSpec.DoubleValue formVariance;
        public final ForgeConfigSpec.DoubleValue aiSkill;
        public final ForgeConfigSpec.DoubleValue draftSaving;
        public final ForgeConfigSpec.DoubleValue wideRunCompensation;
        public final ForgeConfigSpec.DoubleValue staminaRegenPerSecond;
        // --- 馬券
        public final ForgeConfigSpec.BooleanValue bettingEnabled;
        public final ForgeConfigSpec.IntValue startingBalance;
        public final ForgeConfigSpec.IntValue bailoutBalance;
        public final ForgeConfigSpec.IntValue minBet;
        public final ForgeConfigSpec.IntValue maxBet;
        public final ForgeConfigSpec.DoubleValue takeoutRate;
        public final ForgeConfigSpec.DoubleValue oddsNoise;
        public final ForgeConfigSpec.BooleanValue allowJockeyBets;
        public final ForgeConfigSpec.ConfigValue<String> currencyItem;
        public final ForgeConfigSpec.IntValue currencyValue;
        public final ForgeConfigSpec.BooleanValue allowExchange;
        public final ForgeConfigSpec.IntValue prizeMoney;
        public final ForgeConfigSpec.ConfigValue<String> disabledBetTypes;
        public final ForgeConfigSpec.BooleanValue ticketItems;
        // --- 競馬場の建設
        public final ForgeConfigSpec.IntValue buildBlocksPerTick;
        public final ForgeConfigSpec.IntValue buildClearHeight;
        public final ForgeConfigSpec.IntValue buildFoundationDepth;
        public final ForgeConfigSpec.BooleanValue buildNeedsOp;
        public final ForgeConfigSpec.BooleanValue buildNightLighting;

        Server(ForgeConfigSpec.Builder b) {
            b.comment("レースの進行 / Race flow").push("race");
            entrySeconds = b.comment("出走受付の秒数 (0で省略)").defineInRange("entrySeconds", 20, 0, 600);
            bettingSeconds = b.comment("馬券発売(パドック)の秒数").defineInRange("bettingSeconds", 60, 5, 1800);
            gateSeconds = b.comment("ゲートインからスタートまでの秒数").defineInRange("gateSeconds", 12, 5, 120);
            resultSeconds = b.comment("レース後、結果を表示して片付けるまでの秒数").defineInRange("resultSeconds", 20, 5, 300);
            raceTimeLimitSeconds = b.comment("レースの制限時間(秒)。超えると打ち切り").defineInRange("raceTimeLimitSeconds", 420, 30, 3600);
            finishGraceSeconds = b.comment("1着がゴールしてから、残りの馬を待つ秒数 (長距離のレースでは自動的に長くなる)").defineInRange("finishGraceSeconds", 40, 5, 600);
            defaultRunners = b.comment("標準の出走頭数 (コースの幅で上限が決まる)").defineInRange("defaultRunners", 10, 2, 18);
            minRunners = b.comment("レース成立に必要な最低頭数").defineInRange("minRunners", 2, 2, 18);
            defaultDistance = b.comment("標準の距離(m)").defineInRange("defaultDistance", 1200, 200, 6000);
            randomDistances = b.comment("自動開催や距離未指定のときに選ばれる距離の候補 (カンマ区切り)").define("randomDistances", "1000,1200,1400,1600,1800,2000,2400");
            dirtRaceChance = b.comment("ダートのレースになる確率(%)").defineInRange("dirtRaceChance", 35, 0, 100);
            gradedRaceChance = b.comment("重賞レースになる確率(%)").defineInRange("gradedRaceChance", 15, 0, 100);
            goingByWeather = b.comment("天気で馬場状態を決める (false なら常に良)").define("goingByWeather", true);
            playersCanStartRaces = b.comment("一般プレイヤーもスターター旗やコマンドでレースを始められる").define("playersCanStartRaces", true);
            announceRadius = b.comment("実況・お知らせが届く範囲(ブロック)。0 でサーバー全体").defineInRange("announceRadius", 400, 0, 100000);
            fanfare = b.comment("ファンファーレを鳴らす").define("fanfare", true);
            fireworks = b.comment("ゴール後に花火を上げる").define("fireworks", true);
            liveCommentary = b.comment("レース中の実況メッセージ").define("liveCommentary", true);
            offCourseSeconds = b.comment("コース外をこの秒数走り続けると失格").defineInRange("offCourseSeconds", 4, 1, 60);
            rosterSize = b.comment("所属馬(NPCの競走馬)の頭数").defineInRange("rosterSize", 60, 18, 400);
            b.pop();

            b.comment("自動開催 / Automatic races").push("auto");
            autoIntervalSeconds = b.comment("レースとレースの間隔(秒)").defineInRange("intervalSeconds", 45, 5, 7200);
            autoNeedsSpectators = b.comment("近くにプレイヤーがいる時だけ開催する").define("needsSpectators", true);
            spectatorRadius = b.comment("「近く」とみなす範囲(ブロック)").defineInRange("spectatorRadius", 300, 16, 5000);
            b.pop();

            b.comment("馬の走り / Horse physics").push("horse");
            speedScale = b.comment("速度の倍率 (1.0 で時速約55〜60km)").defineInRange("speedScale", 1.0, 0.3, 3.0);
            staminaScale = b.comment("スタミナの倍率 (大きいほどバテにくい)").defineInRange("staminaScale", 1.0, 0.2, 10.0);
            accelScale = b.comment("加速の倍率").defineInRange("accelScale", 1.0, 0.2, 5.0);
            holdFraction = b.comment("「抑える」ときの速度の割合").defineInRange("holdFraction", 0.72, 0.3, 0.95);
            cruiseFraction = b.comment("「馬なり」(前進キーのみ)の速度の割合").defineInRange("cruiseFraction", 0.86, 0.4, 1.0);
            exhaustedFraction = b.comment("スタミナ切れのときの速度の割合 (根性で少し上がる)").defineInRange("exhaustedFraction", 0.70, 0.3, 1.0);
            whipBoost = b.comment("ムチによる速度の上乗せ").defineInRange("whipBoost", 0.06, 0.0, 0.5);
            whipDurationTicks = b.comment("ムチの効果時間(tick)").defineInRange("whipDurationTicks", 60, 1, 600);
            whipCooldownTicks = b.comment("ムチを再び使えるまでの時間(tick)").defineInRange("whipCooldownTicks", 30, 1, 600);
            whipStaminaCost = b.comment("ムチ1回で減るスタミナ (全体を1.0とする)").defineInRange("whipStaminaCost", 0.02, 0.0, 0.5);
            formVariance = b.comment("レースごとの「出来」のばらつき。大きいほど波乱が起きやすい").defineInRange("formVariance", 0.015, 0.0, 0.1);
            aiSkill = b.comment("AI騎手のうまさ (0〜1)").defineInRange("aiSkill", 1.0, 0.0, 1.0);
            draftSaving = b.comment("他の馬のすぐ後ろ(スリップストリーム)でのスタミナ節約率。大きいほど差し・追込が有利").defineInRange("draftSaving", 0.04, 0.0, 0.5);
            wideRunCompensation = b.comment("カーブで外を回る距離ロスを補う割合 (0 = 補わない / 1 = 完全に補う)。コースが小回りなので標準は 1 (小さくするほど内枠が有利になる)").defineInRange("wideRunCompensation", 1.0, 0.0, 1.0);
            staminaRegenPerSecond = b.comment("レース外でゆっくり歩いている時のスタミナ回復量(毎秒)").defineInRange("staminaRegenPerSecond", 0.05, 0.0, 1.0);
            b.pop();

            b.comment("馬券 / Betting").push("betting");
            bettingEnabled = b.comment("馬券を発売する").define("enabled", true);
            startingBalance = b.comment("最初に配られる所持金").defineInRange("startingBalance", 10000, 0, 100000000);
            bailoutBalance = b.comment("所持金がこの額を下回っているとき、レース開始時にこの額まで補充する (0で無効)").defineInRange("bailoutBalance", 1000, 0, 100000000);
            minBet = b.comment("1点の最低購入額").defineInRange("minBet", 100, 1, 1000000);
            maxBet = b.comment("1点の最高購入額").defineInRange("maxBet", 100000, 1, 100000000);
            takeoutRate = b.comment("控除率 (0.2 = 20% が胴元の取り分)").defineInRange("takeoutRate", 0.20, 0.0, 0.9);
            oddsNoise = b.comment("人気の偏り。0 だとオッズが実力どおり、大きいほど「おいしい馬」が生まれる").defineInRange("oddsNoise", 0.25, 0.0, 1.5);
            allowJockeyBets = b.comment("レースに騎乗するプレイヤーも馬券を買える").define("allowJockeyBets", true);
            currencyItem = b.comment("所持金と両替できるアイテム").define("currencyItem", "minecraft:emerald");
            currencyValue = b.comment("そのアイテム1個あたりの金額").defineInRange("currencyValue", 1000, 1, 100000000);
            allowExchange = b.comment("アイテムとの両替 (/keiba exchange) を許可する").define("allowExchange", true);
            prizeMoney = b.comment("騎乗して1着になったプレイヤーへの賞金 (2着は40%、3着は25%)").defineInRange("prizeMoney", 5000, 0, 100000000);
            disabledBetTypes = b.comment("発売しない馬券の種類 (カンマ区切り: WIN,PLACE,QUINELLA,EXACTA,WIDE,TRIO,TRIFECTA)").define("disabledBetTypes", "");
            ticketItems = b.comment("馬券を買うと記念の馬券アイテムがもらえる").define("ticketItems", true);
            b.pop();

            b.comment("競馬場の建設 / Course builder").push("build");
            buildBlocksPerTick = b.comment("1tick に置くブロック数 (大きいほど速いが重い)").defineInRange("blocksPerTick", 2500, 100, 100000);
            buildClearHeight = b.comment("地面より上を何ブロック分さら地にするか").defineInRange("clearHeight", 24, 4, 128);
            buildFoundationDepth = b.comment("地面の下を何ブロック分埋めるか").defineInRange("foundationDepth", 2, 0, 16);
            buildNeedsOp = b.comment("競馬場の建設・削除に管理者権限(OP)を必要とする").define("needsOp", true);
            buildNightLighting = b.comment("コースの上に見えない光源を置いて、夜でもレースが見えるようにする (ナイター設備)。次に建設・再建設したときから有効").define("nightLighting", true);
            b.pop();
        }
    }

    public static final class Client {
        public final ForgeConfigSpec.BooleanValue hudEnabled;
        public final ForgeConfigSpec.BooleanValue hudRanking;
        public final ForgeConfigSpec.BooleanValue hudOnRight;
        public final ForgeConfigSpec.IntValue hudRankingRows;
        public final ForgeConfigSpec.BooleanValue speedInKmh;

        Client(ForgeConfigSpec.Builder b) {
            b.comment("画面表示 / HUD").push("hud");
            hudEnabled = b.comment("レース情報のHUDを表示する").define("enabled", true);
            hudRanking = b.comment("レース中の順位表を表示する").define("ranking", true);
            hudOnRight = b.comment("レース情報を画面の右側に出す (false で左側)").define("onRight", false);
            hudRankingRows = b.comment("順位表に表示する頭数").defineInRange("rankingRows", 6, 1, 18);
            speedInKmh = b.comment("速度を km/h で表示する (false で m/s)").define("speedInKmh", true);
            b.pop();
        }
    }

    /** 走りの調整値を設定から作る */
    public static Tuning tuning() {
        Tuning t = new Tuning();
        try {
            Server s = SERVER;
            t.speedScale = s.speedScale.get();
            t.staminaScale = s.staminaScale.get();
            t.accelScale = s.accelScale.get();
            t.holdFraction = s.holdFraction.get();
            t.cruiseFraction = s.cruiseFraction.get();
            t.exhaustedFraction = s.exhaustedFraction.get();
            t.whipBoost = s.whipBoost.get();
            t.whipDuration = s.whipDurationTicks.get();
            t.whipCost = s.whipStaminaCost.get();
            t.formSigma = s.formVariance.get();
            t.aiSkill = s.aiSkill.get();
            t.draftSaving = s.draftSaving.get();
            t.wideCompensation = s.wideRunCompensation.get();
        } catch (RuntimeException e) {
            // 設定がまだ読み込まれていない (ワールドに入る前など) → 既定値のまま
        }
        return t;
    }
}
