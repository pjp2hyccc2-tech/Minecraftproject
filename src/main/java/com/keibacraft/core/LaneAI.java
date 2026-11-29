package com.keibacraft.core;

/**
 * AI騎手の進路取り (純粋な計算)。
 * 前が詰まったら外か内へ持ち出し、空いていれば内ラチ沿いへ寄せる。
 */
public final class LaneAI {
    /** 1頭ぶんの位置情報 */
    public static final class Runner {
        /** コース上の位置 */
        public double s;
        /** 横位置 */
        public double d;
        /** 実際の速さ (ブロック/tick) */
        public double speed;
        /** レースに参加しているか (取消・中止の馬は false) */
        public boolean active;
    }

    public static final class Result {
        /** 次の目標の横位置 */
        public double dCmd;
        /** 前が壁のときの速度の上限 (ブロック/tick)。制限なしは負の値。 */
        public double speedLimit;
    }

    /** 横に動ける速さ (ブロック/tick) */
    public static final double LATERAL_RATE = 0.09;
    /** 馬どうしの横の間隔 */
    public static final double LANE_GAP = 1.65;

    private LaneAI() {
    }

    /** 指定した横位置の前後に他の馬がいないか */
    public static boolean corridorFree(TrackGeometry g, Runner[] all, int self, double d) {
        Runner me = all[self];
        for (int i = 0; i < all.length; i++) {
            if (i == self) continue;
            Runner o = all[i];
            if (o == null || !o.active) continue;
            if (Math.abs(o.d - d) >= 1.4) continue;
            double gap = g.delta(me.s, o.s);
            if (gap > -3.0 && gap < 4.5) return false;
        }
        return true;
    }

    /**
     * @param dCmd         いまの目標の横位置
     * @param wantSpeed    出したい速さ (ブロック/tick)
     * @param distRun      スタートからの走行距離
     * @param finalStretch 最後の直線に入っているか (入ったら内へは寄せない)
     */
    public static void steer(Result out, TrackGeometry g, Runner[] all, int self, double dCmd, double wantSpeed,
                             double laneMin, double laneMax, double distRun, boolean finalStretch) {
        Runner me = all[self];
        Runner blocker = null;
        double blockerGap = 99.0;
        for (int i = 0; i < all.length; i++) {
            if (i == self) continue;
            Runner o = all[i];
            if (o == null || !o.active) continue;
            double gap = g.delta(me.s, o.s);
            if (gap > 0.3 && gap < 5.5 && Math.abs(o.d - dCmd) < 1.45 && gap < blockerGap) {
                blockerGap = gap;
                blocker = o;
            }
        }
        double target = dCmd;
        out.speedLimit = -1.0;
        if (blocker != null) {
            if (wantSpeed > blocker.speed * 1.01) {
                double outside = blocker.d + LANE_GAP;
                double inside = blocker.d - LANE_GAP;
                if (outside <= laneMax && corridorFree(g, all, self, outside)) {
                    target = outside;
                } else if (inside >= laneMin && corridorFree(g, all, self, inside)) {
                    target = inside;
                } else if (blockerGap < 3.2) {
                    // 前が壁。前の馬に合わせる
                    out.speedLimit = blocker.speed * 0.995;
                }
            }
        } else if (distRun > 35.0 && !finalStretch && dCmd > laneMin + 0.05) {
            // 前が空いていれば内へ寄せて距離ロスを減らす
            double inside = Math.max(laneMin, dCmd - 1.0);
            if (corridorFree(g, all, self, inside)) {
                target = Math.max(laneMin, dCmd - 0.6);
            }
        }
        double step = target - dCmd;
        if (step > LATERAL_RATE) step = LATERAL_RATE;
        if (step < -LATERAL_RATE) step = -LATERAL_RATE;
        double next = dCmd + step;
        if (next < laneMin) next = laneMin;
        if (next > laneMax) next = laneMax;
        out.dCmd = next;
    }
}
