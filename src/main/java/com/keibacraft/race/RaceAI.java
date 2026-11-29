package com.keibacraft.race;

import com.keibacraft.core.CourseSize;
import com.keibacraft.core.LaneAI;
import com.keibacraft.core.PaceAI;
import com.keibacraft.core.RaceDynamics;
import com.keibacraft.core.TrackGeometry;
import com.keibacraft.core.Tuning;
import com.keibacraft.entity.RacehorseEntity;
import net.minecraft.util.Mth;

/** AI騎手: ペース配分 (PaceAI) と進路取り (LaneAI) を馬に伝える */
public final class RaceAI {
    private static final LaneAI.Result LANE = new LaneAI.Result();

    private RaceAI() {
    }

    /**
     * @param runners 全出走馬の位置 (entries と同じ並び)
     * @param index   この馬の番号 (entries の添字)
     */
    public static void drive(RaceSession s, RaceEntry e, LaneAI.Runner[] runners, int index, Tuning t) {
        RacehorseEntity h = e.horse;
        if (h == null) return;
        if (e.finished || e.out()) {
            coolDown(s, e);
            return;
        }
        TrackGeometry g = s.geo;
        int tick = s.raceTicks();
        if (tick < e.startDelay) {
            h.setAiDrive(g.yawAt(e.lastS), 0.0D);
            return;
        }
        // ---- ペース
        if (tick % 40 == 0) {
            double sloppy = (1.25D - e.stats.wisdom / 100.0D) * (2.0D - t.aiSkill);
            e.paceNoise = h.getRandom().nextGaussian() * 0.012D * sloppy;
        }
        double stamina = h.getStaminaExact();
        PaceAI.decide(e.decision, e.stats, t, h.getCondition(), Math.max(0.0D, e.distRun), s.distance, stamina, h.isWhipActive(), e.paceNoise);
        if (e.decision.whip) {
            h.tryWhip();
        }
        double speed = h.targetSpeed(t, e.decision.fraction, stamina);

        // ---- 進路
        boolean finalStretch = s.distance - e.distRun < s.homeStraight * 0.8D;
        LaneAI.steer(LANE, g, runners, index, e.dCmd, speed * RaceDynamics.ATTR_TO_BPT,
                CourseSize.LANE_MIN + 0.1D, s.laneMax, e.distRun, finalStretch);
        e.dCmd = LANE.dCmd;
        if (LANE.speedLimit >= 0.0D) {
            speed = Math.min(speed, LANE.speedLimit / RaceDynamics.ATTR_TO_BPT);
        }

        double look = 5.0D + h.getMeasuredSpeed() * 4.0D;
        double[] tp = g.world(e.lastS + look, e.dCmd);
        float yaw = TrackGeometry.yawOf(tp[0] - h.getX(), tp[1] - h.getZ());
        e.coolSpeed = speed;
        h.setAiDrive(yaw, speed);
    }

    /** ゴール後: コースに沿って流しながら止まる */
    public static void coolDown(RaceSession s, RaceEntry e) {
        RacehorseEntity h = e.horse;
        if (h == null) return;
        TrackGeometry g = s.geo;
        e.coolSpeed = Math.max(0.0D, e.coolSpeed - 0.0035D);
        double[] sd = g.project(h.getX(), h.getZ());
        double d = Mth.clamp(sd[1], CourseSize.LANE_MIN + 0.1D, s.laneMax);
        double[] tp = g.world(sd[0] + 6.0D, d);
        float yaw = TrackGeometry.yawOf(tp[0] - h.getX(), tp[1] - h.getZ());
        h.setAiDrive(yaw, e.coolSpeed);
    }
}
