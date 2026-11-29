package com.keibacraft.core;

/** 馬場状態 */
public enum Going {
    GOOD("良", 0.0, 0.0),
    YIELDING("稍重", 0.012, -0.004),
    SOFT("重", 0.025, 0.0),
    HEAVY("不良", 0.040, 0.012);

    public final String label;
    private final double turfPenalty;
    private final double dirtPenalty;

    Going(String label, double turfPenalty, double dirtPenalty) {
        this.label = label;
        this.turfPenalty = turfPenalty;
        this.dirtPenalty = dirtPenalty;
    }

    /** 速度の低下率 (ダートは少し湿ると速くなる) */
    public double penalty(Surface surface) {
        return surface == Surface.DIRT ? dirtPenalty : turfPenalty;
    }

    public static Going byId(int id) {
        Going[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, id))];
    }
}
