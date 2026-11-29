package com.keibacraft.core;

import java.util.Random;
import java.util.Set;

/** 競走馬と騎手の名前を作る (すべて架空の名前) */
public final class HorseNames {
    private static final String[] HEAD = {
            "ミカヅキ", "アオゾラ", "コハク", "ヒスイ", "ルリ", "アカネ", "シノノメ", "ユウナギ", "ホムラ", "イカヅチ",
            "ハヤテ", "ツムジ", "カグラ", "ミヤビ", "アズマ", "キサラギ", "ヤヨイ", "ハヅキ", "トキワ", "ワカバ",
            "モエギ", "コガネ", "シロガネ", "クロガネ", "タマユラ", "ウタカタ", "カゲロウ", "シラヌイ", "キリサメ", "ムラサメ",
            "ユキシロ", "ツユクサ", "ホタカ", "ツルギ", "アマギ", "ヨアケ", "ヒナタ", "コダマ", "ナギサ", "ミナモ",
            "ソラ", "カゼ", "ホシ", "ユメ", "ハナ", "ツキ", "ヒカリ", "イブキ", "アラシ", "ミサキ"
    };
    private static final String[] TAIL = {
            "オー", "ブレイブ", "フラッシュ", "ウイング", "ダッシュ", "ボルト", "ランナー", "スター", "ハート", "ロード",
            "キング", "クイーン", "プリンス", "ナイト", "エース", "ドリーム", "ストーム", "ブリッツ", "ソニック", "レイ",
            "マル", "ゴー", "ヒメ", "ノホシ", "ノカゼ", "ノハナ", "ノユメ", "ノツバサ", "ビート", "ジェット",
            "ブレード", "アロー", "バード", "ライト", "ムーン", "コメット", "ワルツ", "マーチ", "ロマン", "スピカ"
    };
    private static final String[] JOCKEY = {
            "風早", "星宮", "駒沢", "鷹取", "早瀬", "蒼井", "朝霧", "雪村", "氷室", "桐生",
            "九条", "天城", "神楽", "東雲", "不知火", "一ノ瀬", "二階堂", "四条", "御影", "鳴海",
            "白鷺", "黒崎", "紅林", "緑川", "紫藤", "金城", "銀次", "葉山", "霧島", "綾瀬"
    };

    private HorseNames() {
    }

    /** 2〜9文字のカタカナ馬名。used に入っている名前は避ける。 */
    public static String generate(Random rng, Set<String> used) {
        for (int tries = 0; tries < 200; tries++) {
            String name = HEAD[rng.nextInt(HEAD.length)] + TAIL[rng.nextInt(TAIL.length)];
            if (name.length() > 9) continue;
            if (used != null && used.contains(name)) continue;
            return name;
        }
        return HEAD[rng.nextInt(HEAD.length)] + rng.nextInt(100);
    }

    public static String jockey(Random rng) {
        return JOCKEY[rng.nextInt(JOCKEY.length)];
    }

    private static final String[] RACE_TAIL_G1 = {"記念", "大賞典", "ダービー", "優駿杯", "グランプリ"};
    private static final String[] RACE_TAIL_G2 = {"ステークス", "カップ", "杯"};
    private static final String[] RACE_HEAD = {"春風", "若葉", "皐月", "青葉", "水無月", "天の川", "葉月", "長月", "紅葉", "霜月", "初雪", "暁", "黄昏", "銀嶺", "金鯱", "白梅", "桜花", "菖蒲"};

    /** 重賞レースの名前 */
    public static String gradedRaceName(Random rng, String courseName, int grade) {
        if (grade == 1) {
            return courseName + RACE_TAIL_G1[rng.nextInt(RACE_TAIL_G1.length)];
        }
        return RACE_HEAD[rng.nextInt(RACE_HEAD.length)] + RACE_TAIL_G2[rng.nextInt(RACE_TAIL_G2.length)];
    }
}
