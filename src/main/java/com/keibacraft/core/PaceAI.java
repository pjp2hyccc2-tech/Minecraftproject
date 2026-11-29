package com.keibacraft.core;

/** AI騎手のペース判断 (純粋な計算) */
public final class PaceAI {
    public static final class Decision {
        public double fraction;
        public boolean whip;
    }

    /** ゴール時に残したいスタミナ */
    private static final double RESERVE = 0.04;

    private PaceAI() {
    }

    public static void decide(Decision out, HorseStats st, Tuning t, int condition, double distRun, double distance,
                              double stamina, boolean whipActive, double noise) {
        double remaining = Math.max(distance - distRun, 1.0);
        double p = distRun / distance;
        double range = RaceDynamics.cruiseRange(st, t, condition);
        double usable = Math.max(stamina - RESERVE, 1.0e-4);
        // 残りを一定ペースで走り切れる強度 (消費は強度の4乗に比例)
        double fEven = t.cruiseFraction * Math.pow(usable * range / remaining, 0.25);
        double bias = 1.0 + (st.style.paceBias(p) - 1.0) * t.aiSkill;
        double f = fEven * bias * (1.0 + noise);
        if (distRun < st.style.breakDistance) {
            f = Math.max(f, st.style.breakFraction * t.pushFraction);
        }
        double max = t.pushFraction;
        double min = t.holdFraction * 0.97;
        if (f > max) f = max;
        if (f < min) f = min;
        out.fraction = f;
        out.whip = false;
        double window = Math.min(320.0, distance * 0.28);
        if (!whipActive && remaining < window && stamina > RESERVE + t.whipCost) {
            double fw = (t.pushFraction + t.whipBoost) / t.cruiseFraction;
            double need = remaining * fw * fw * fw * fw / range + t.whipCost;
            if (usable >= need * 0.92) out.whip = true;
            else if (remaining < 70.0 && stamina > RaceDynamics.FATIGUE_START + t.whipCost) out.whip = true;
        }
    }
}
