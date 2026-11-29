package com.keibacraft.core;

/**
 * 速度とスタミナの計算。クライアント(騎乗中の操作)とサーバー(AI・消費計算)で共通。
 */
public final class RaceDynamics {
    /** 移動速度属性 → ブロック/tick の換算 (前進入力 0.98) */
    public static final double ATTR_TO_BPT = 2.1586;
    /** 減速の速さ (属性/tick) */
    public static final double DECEL = 0.012;
    /** これ以下でバテ始める */
    public static final double FATIGUE_START = 0.10;

    /** 内ラチ沿いの馬がカーブで実際に通る横位置 (これより外が「外を回る」) */
    public static final double RAIL_LINE = -0.4;
    /** スリップストリームが効く範囲 (前の馬までの距離 / 横のずれ) */
    public static final double DRAFT_MIN = 1.0, DRAFT_MAX = 7.0, DRAFT_WIDTH = 2.2;

    public static final int EFFORT_HOLD = 0;
    public static final int EFFORT_CRUISE = 1;
    public static final int EFFORT_PUSH = 2;

    private RaceDynamics() {
    }

    /** 最高速度 (移動速度属性の値) */
    public static double topSpeedAttr(HorseStats st, Tuning t, double surfaceMul, int condition) {
        return (0.325 + 0.0006 * st.speed) * t.speedScale * surfaceMul * (1.0 + 0.004 * condition);
    }

    public static double effortFraction(int effort, Tuning t) {
        if (effort == EFFORT_HOLD) return t.holdFraction;
        if (effort == EFFORT_PUSH) return t.pushFraction;
        return t.cruiseFraction;
    }

    /** スタミナ残量による速度の割合 (根性があるほど落ちにくい) */
    public static double fatigueFactor(double stamina, HorseStats st, Tuning t) {
        double exhausted = Math.min(0.95, t.exhaustedFraction + 0.12 * st.guts / 100.0);
        if (stamina <= 0.0) return exhausted;
        if (stamina >= FATIGUE_START) return 1.0;
        return exhausted + (1.0 - exhausted) * (stamina / FATIGUE_START);
    }

    /** 馬なりで走り続けられる距離 */
    public static double cruiseRange(HorseStats st, Tuning t, int condition) {
        return (1500.0 + 14.0 * st.stamina) * t.staminaScale * (1.0 + 0.006 * condition);
    }

    /** 1ブロック進むごとのスタミナ消費 (全体を1とする)。速いほど急に増える。 */
    public static double drainPerBlock(HorseStats st, Tuning t, int condition, double fraction) {
        double rel = Math.max(fraction, 0.3) / t.cruiseFraction;
        double r2 = rel * rel;
        return (r2 * r2) / cruiseRange(st, t, condition);
    }

    /**
     * 外を回る馬へのカーブでの速度補正。
     * このMODのコースは実際の競馬場より小回りで、外を回る距離ロスが大きくなりすぎるため、
     * カーブで外にいる馬の速度を少し上げて、ロスの一部 (wideCompensation の割合) を補う。
     * 0.005 刻みに丸めてあるので、通信量は増えない。
     */
    public static double curveBonus(TrackGeometry g, double s, double d, Tuning t) {
        double wide = d - RAIL_LINE;
        if (t.wideCompensation <= 0.0 || wide <= 0.0 || !g.isCurve(s)) return 1.0;
        double bonus = t.wideCompensation * Math.min(wide, 40.0) / g.r;
        return 1.0 + Math.round(bonus * 200.0) / 200.0;
    }

    /**
     * 枠順 1つぶんの不利 (走破タイムに対する割合)。シミュレーションで合わせた目安の値。
     * 外を回るロスを補わない設定 (wideCompensation が小さい) ほど大きくなる。
     */
    public static double drawPenalty(Tuning t) {
        double comp = Math.max(0.0, Math.min(1.0, t.wideCompensation));
        return 0.0005 + (1.0 - comp) * 0.0045;
    }

    public static double accelPerTick(HorseStats st, Tuning t) {
        return (0.004 + 0.00008 * st.power) * t.accelScale;
    }

    public static double approach(double cur, double target, double up, double down) {
        if (cur < target) return Math.min(target, cur + up);
        return Math.max(target, cur - down);
    }

    /** 馬場・適性による速度倍率。surface が null ならコース外。 */
    public static double surfaceMul(HorseStats st, Surface surface, Going going) {
        if (surface == null) return 0.88;
        int apt = surface == Surface.TURF ? st.turfApt : st.dirtApt;
        double m = 1.0 - 0.0125 * apt;
        double pen = going.penalty(surface);
        if (pen > 0) pen *= (1.25 - st.power / 100.0);
        return m * (1.0 - pen);
    }
}
