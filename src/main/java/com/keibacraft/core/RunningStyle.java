package com.keibacraft.core;

/** 脚質 */
public enum RunningStyle {
    NIGE("逃げ", 130.0, 1.00),
    SENKO("先行", 90.0, 0.97),
    SASHI("差し", 45.0, 0.93),
    OIKOMI("追込", 25.0, 0.92);

    public final String label;
    /** スタート直後に出していく距離 */
    public final double breakDistance;
    /** その間の強度 */
    public final double breakFraction;

    RunningStyle(String label, double breakDistance, double breakFraction) {
        this.label = label;
        this.breakDistance = breakDistance;
        this.breakFraction = breakFraction;
    }

    /** レースの進み具合 p (0..1) に応じたペース配分の偏り */
    public double paceBias(double p) {
        switch (this) {
            case NIGE:
                return p < 0.25 ? 1.035 : (p < 0.60 ? 1.010 : 1.0);
            case SENKO:
                return p < 0.20 ? 1.020 : (p < 0.60 ? 1.005 : 1.0);
            case SASHI:
                return p < 0.55 ? 0.985 : 1.0;
            default:
                return p < 0.60 ? 0.972 : 1.0;
        }
    }

    public static RunningStyle byId(int id) {
        RunningStyle[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, id))];
    }
}
