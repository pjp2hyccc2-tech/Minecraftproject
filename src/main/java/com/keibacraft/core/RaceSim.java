package com.keibacraft.core;

/** 1頭だけで走った時の想定タイムを求める簡易シミュレーション (オッズ計算用) */
public final class RaceSim {
    private RaceSim() {
    }

    /** @return 走破タイム (tick)。完走できなければ大きな値 */
    public static double timeTrial(HorseStats st, Tuning t, int condition, double surfaceMul, double distance) {
        PaceAI.Decision dec = new PaceAI.Decision();
        double top = RaceDynamics.topSpeedAttr(st, t, surfaceMul, condition);
        double accel = RaceDynamics.accelPerTick(st, t);
        double cur = 0.0, dist = 0.0, stamina = 1.0;
        int whipLeft = 0;
        for (int tick = 1; tick <= 20 * 600; tick++) {
            PaceAI.decide(dec, st, t, condition, dist, distance, stamina, whipLeft > 0, 0.0);
            if (dec.whip) {
                whipLeft = t.whipDuration;
                stamina -= t.whipCost;
            }
            double f = dec.fraction;
            if (whipLeft > 0 && stamina > 0.01 && f >= t.pushFraction - 1.0e-6) f += t.whipBoost;
            if (whipLeft > 0) whipLeft--;
            double target = top * f * RaceDynamics.fatigueFactor(stamina, st, t);
            cur = RaceDynamics.approach(cur, target, accel, RaceDynamics.DECEL);
            double v = cur * RaceDynamics.ATTR_TO_BPT;
            double fraction = v / (top * RaceDynamics.ATTR_TO_BPT);
            double prev = dist;
            dist += v;
            stamina -= v * RaceDynamics.drainPerBlock(st, t, condition, fraction);
            if (stamina < 0) stamina = 0;
            if (dist >= distance) {
                return (tick - 1) + (distance - prev) / Math.max(v, 1.0e-6);
            }
        }
        return 20 * 600;
    }
}
