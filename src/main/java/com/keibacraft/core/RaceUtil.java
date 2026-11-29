package com.keibacraft.core;

/** 枠番・着差・タイム表示などの小さな計算 */
public final class RaceUtil {
    /** 枠の色 (1枠白, 2枠黒, 3枠赤, 4枠青, 5枠黄, 6枠緑, 7枠橙, 8枠桃) */
    public static final int[] FRAME_COLORS = {
            0xFFFFFF, 0x2B2B2B, 0xE23A2E, 0x2F6FDE, 0xF2D024, 0x2FA84F, 0xF28A1E, 0xF58CB6
    };
    /** 枠色の上に書く文字の色 */
    public static final int[] FRAME_TEXT_COLORS = {
            0x000000, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0x000000, 0xFFFFFF, 0x000000, 0x000000
    };

    private RaceUtil() {
    }

    /** JRA方式の枠番 (9頭以上は外枠から2頭ずつ、17頭以上は外枠から3頭ずつ) */
    public static int frameOf(int number, int runners) {
        if (runners <= 8) return Math.max(1, Math.min(8, number));
        int base = runners / 8;
        int extra = runners % 8;
        int n = 0;
        for (int f = 1; f <= 8; f++) {
            n += base + (f > 8 - extra ? 1 : 0);
            if (number <= n) return f;
        }
        return 8;
    }

    public static int frameColor(int frame) {
        return FRAME_COLORS[Math.max(1, Math.min(8, frame)) - 1];
    }

    public static int frameTextColor(int frame) {
        return FRAME_TEXT_COLORS[Math.max(1, Math.min(8, frame)) - 1];
    }

    /** 着差の表記 (差の距離はブロック=メートル) */
    public static String marginLabel(double gapBlocks) {
        if (gapBlocks < 0.03) return "同着";
        double len = gapBlocks / 2.4;
        if (len < 0.08) return "ハナ";
        if (len < 0.16) return "アタマ";
        if (len < 0.33) return "クビ";
        if (len < 0.62) return "1/2";
        if (len < 0.87) return "3/4";
        if (len < 1.12) return "1";
        if (len < 1.37) return "1 1/4";
        if (len < 1.62) return "1 1/2";
        if (len < 1.87) return "1 3/4";
        if (len < 2.25) return "2";
        if (len < 2.75) return "2 1/2";
        if (len < 3.25) return "3";
        if (len < 3.75) return "3 1/2";
        if (len < 4.5) return "4";
        if (len < 5.5) return "5";
        if (len < 6.5) return "6";
        if (len < 7.5) return "7";
        if (len < 8.5) return "8";
        if (len < 9.5) return "9";
        if (len < 10.5) return "10";
        return "大差";
    }

    /** tick数 → "1:12.3" */
    public static String formatTime(double ticks) {
        int tenths = (int) Math.floor(ticks / 2.0 + 1.0e-6);
        int min = tenths / 600;
        int sec = (tenths / 10) % 60;
        int t = tenths % 10;
        if (min > 0) return min + ":" + (sec < 10 ? "0" : "") + sec + "." + t;
        return sec + "." + t;
    }

    /** 残り時間 tick → "1:05" */
    public static String formatCountdown(int ticks) {
        int s = Math.max(0, (ticks + 19) / 20);
        return (s / 60) + ":" + ((s % 60) < 10 ? "0" : "") + (s % 60);
    }

    /** 金額の表示 "12,300" */
    public static String money(long v) {
        String s = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        int c = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            sb.append(s.charAt(i));
            if (++c % 3 == 0 && i > 0) sb.append(',');
        }
        if (v < 0) sb.append('-');
        return sb.reverse().toString();
    }

    public static String oddsText(double odds) {
        long x = Math.round(odds * 10.0);
        return (x / 10) + "." + (x % 10);
    }

    /** 表に並べるための短い表示。100 倍以上は小数を省く (例: 12.3 / 200) */
    public static String oddsShort(double odds) {
        return odds >= 99.95D ? Long.toString(Math.round(odds)) : oddsText(odds);
    }
}
