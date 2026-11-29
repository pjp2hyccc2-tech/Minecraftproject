package com.keibacraft.core;

/** 競馬場の大きさ */
public enum CourseSize {
    //      id   表示  直線半分 内馬場 ダ幅 芝幅 外周 スタンド半幅 段数 デッキ パドック
    SMALL("s", "小", 36, 16, 10, 14, 4, 20, 8, 6, 6),
    MEDIUM("m", "中", 64, 26, 14, 20, 5, 32, 10, 8, 8),
    LARGE("l", "大", 100, 34, 20, 30, 6, 48, 12, 8, 12);

    public final String id;
    public final String label;
    public final int halfStraight;
    public final int infieldR;
    public final int dirtW;
    public final int turfW;
    public final int apronW;
    public final int standHalf;
    public final int rows;
    public final int deck;
    public final int paddockH;

    CourseSize(String id, String label, int halfStraight, int infieldR, int dirtW, int turfW, int apronW,
               int standHalf, int rows, int deck, int paddockH) {
        this.id = id;
        this.label = label;
        this.halfStraight = halfStraight;
        this.infieldR = infieldR;
        this.dirtW = dirtW;
        this.turfW = turfW;
        this.apronW = apronW;
        this.standHalf = standHalf;
        this.rows = rows;
        this.deck = deck;
        this.paddockH = paddockH;
    }

    public static CourseSize byId(String id) {
        for (CourseSize s : values()) {
            if (s.id.equalsIgnoreCase(id) || s.name().equalsIgnoreCase(id) || s.label.equals(id)) return s;
        }
        return MEDIUM;
    }

    public int width(Surface sf) {
        return sf == Surface.TURF ? turfW : dirtW;
    }

    /** ゲートの間隔 */
    public static final double GATE_PITCH = 1.55;
    /** 一番内の馬の横位置 (基準線から) */
    public static final double LANE_MIN = 0.0;
    /** 内ラチから基準線までの距離 (カーブでは柵が斜めに並ぶぶん余裕を取る) */
    public static final double REF_OFFSET = 2.3;

    public double laneMax(Surface sf) {
        return width(sf) - 2.2;
    }

    /** そのコース幅で並べる最大頭数 */
    public int maxRunners(Surface sf) {
        int n = 1 + (int) Math.floor((laneMax(sf) - LANE_MIN) / GATE_PITCH);
        return Math.max(2, Math.min(18, n));
    }
}
