import com.keibacraft.core.*;

import java.util.*;

/**
 * レース全体のシミュレーション (Minecraft なしで、MOD と同じ計算式・同じ AI を使って走らせる)。
 * 馬の動きは Minecraft の地上移動 (摩擦 0.546) を再現している。
 */
public class FullRaceSim {
    static final double FRICTION = 0.546;
    static double DRAFT_WIDTH = 1.0, DRAFT_LEN = 6.0;

    static class Horse {
        HorseStats st;
        int condition;
        int number;
        // physics
        double x, z, vx, vz;
        float yaw;
        double ctrlSpeed;
        // entity state
        double stamina = 1.0;
        double lastX, lastZ, speedEma;
        int whipEnd = -100000;
        boolean drafting;
        double paceBonus = 1.0;
        double curveFactor = 1.0;
        // ai command
        float aiYaw;
        double aiSpeed;
        // entry state
        double lastS, lastD, distRun, lastDelta, dCmd, form, paceNoise, coolSpeed;
        int startDelay;
        boolean finished;
        double finishTime;
        int offTicks;
        boolean everOff;
        double maxLateralErr;
        double pathLen, sumD; int draftTicks, blockedTicks, runTicks;
        PaceAI.Decision dec = new PaceAI.Decision();
    }

    static float approachDegrees(float cur, float target, float max) {
        float d = (target - cur) % 360f;
        if (d >= 180f) d -= 360f;
        if (d < -180f) d += 360f;
        if (d > max) d = max;
        if (d < -max) d = -max;
        return cur + d;
    }

    static class Result {
        List<Horse> order = new ArrayList<>();
        int dnf;
        boolean anyOff;
        double maxLatErr;
        int ticks;
    }

    static Result run(CourseSize size, boolean clockwise, Surface surface, int distance, Going going, List<HorseStats> field, int[] conditions, Random rng, Tuning t, boolean verbose) {
        CoursePlan plan = new CoursePlan(size, clockwise);
        TrackGeometry g = new TrackGeometry(0.5, 0.5, 0, plan.h, plan.refRadius(surface), clockwise);
        double laneMax = size.laneMax(surface);
        double homeStraight = plan.finishS();
        double startS = g.wrap(plan.finishS() - distance);
        int n = field.size();
        Horse[] hs = new Horse[n];
        LaneAI.Runner[] runners = new LaneAI.Runner[n];
        LaneAI.Result lane = new LaneAI.Result();
        float yaw0 = g.yawAt(startS);
        for (int i = 0; i < n; i++) {
            Horse h = new Horse();
            h.st = field.get(i);
            h.condition = conditions[i];
            h.number = i + 1;
            double d = CourseSize.LANE_MIN + i * CourseSize.GATE_PITCH;
            double[] xz = g.world(startS - 1.2, d);
            h.x = xz[0];
            h.z = xz[1];
            h.lastX = h.x;
            h.lastZ = h.z;
            h.yaw = yaw0;
            h.aiYaw = yaw0;
            h.dCmd = d;
            double[] sd = g.project(h.x, h.z);
            h.lastS = sd[0];
            h.lastD = sd[1];
            h.distRun = g.delta(startS, sd[0]);
            h.form = Math.max(-0.03, Math.min(0.03, rng.nextGaussian() * t.formSigma));
            int base = 2 + rng.nextInt(5) + (int) Math.round((100 - h.st.wisdom) / 25.0);
            if (rng.nextInt(100) < 5) base += 10 + rng.nextInt(10);
            h.startDelay = base;
            h.paceBonus = 1.0 + h.form;
            hs[i] = h;
            runners[i] = new LaneAI.Runner();
        }
        Result res = new Result();
        int raceTicks = 0;
        int firstFinish = -1;
        int whipCooldown = 30;
        while (raceTicks < 20 * 420) {
            // ---- entity ticks (movement with the previous command)
            for (Horse h : hs) {
                h.yaw = approachDegrees(h.yaw, h.aiYaw, 14f);
                h.ctrlSpeed = RaceDynamics.approach(h.ctrlSpeed, h.aiSpeed, RaceDynamics.accelPerTick(h.st, t), RaceDynamics.DECEL);
                double fwd = h.ctrlSpeed > 0.002 ? 0.98 : 0.0;
                double rad = Math.toRadians(h.yaw);
                double ax = -Math.sin(rad) * fwd * h.ctrlSpeed;
                double az = Math.cos(rad) * fwd * h.ctrlSpeed;
                h.vx += ax;
                h.vz += az;
                h.x += h.vx;
                h.z += h.vz;
                h.vx *= FRICTION;
                h.vz *= FRICTION;
                // stamina accounting (RacehorseEntity.serverRaceTick)
                double moved = Math.hypot(h.x - h.lastX, h.z - h.lastZ);
                h.lastX = h.x;
                h.lastZ = h.z;
                h.speedEma += (moved - h.speedEma) * 0.25;
                if (!h.finished) { h.pathLen += moved; h.sumD += h.lastD; h.runTicks++; if (h.drafting) h.draftTicks++; }
                double surfaceMul = RaceDynamics.surfaceMul(h.st, surface, going);
                double top = RaceDynamics.topSpeedAttr(h.st, t, surfaceMul, h.condition) * h.paceBonus * RaceDynamics.ATTR_TO_BPT;
                double fraction = h.speedEma / top;
                if (fraction > 0.5) {
                    double drain = h.speedEma / h.curveFactor * RaceDynamics.drainPerBlock(h.st, t, h.condition, fraction);
                    if (h.drafting) drain *= (1.0 - t.draftSaving);
                    h.stamina -= drain;
                }
                h.stamina = Math.max(0, Math.min(1, h.stamina));
            }
            // ---- session tick
            raceTicks++;
            int running = 0;
            for (int i = 0; i < n; i++) {
                Horse h = hs[i];
                double[] sd = g.project(h.x, h.z);
                h.lastDelta = g.delta(h.lastS, sd[0]);
                h.lastS = sd[0];
                h.lastD = sd[1];
                h.curveFactor = h.finished ? 1.0 : RaceDynamics.curveBonus(g, sd[0], Math.min(sd[1], laneMax), t);
                h.paceBonus = h.finished ? 1.0 : (1.0 + h.form) * h.curveFactor;
                runners[i].active = true;
                runners[i].s = h.lastS;
                runners[i].d = h.lastD;
                runners[i].speed = h.speedEma;
            }
            for (int i = 0; i < n; i++) {
                Horse h = hs[i];
                if (!h.finished) {
                    boolean off = h.lastD < -2.9 || h.lastD > laneMax + 1.5;
                    if (off) {
                        h.offTicks++;
                        h.everOff = true;
                        res.anyOff = true;
                    } else {
                        h.offTicks = 0;
                        double prev = h.distRun;
                        h.distRun += h.lastDelta;
                        if (h.distRun >= distance) {
                            double frac = h.lastDelta > 1e-6 ? (distance - prev) / h.lastDelta : 1.0;
                            h.finishTime = (raceTicks - 1) + Math.max(0, Math.min(1, frac));
                            h.finished = true;
                            if (firstFinish < 0) firstFinish = raceTicks;
                        }
                    }
                    if (!h.finished) running++;
                    // physical rails: inner at d=-2.3, outer at laneMax+0.9 ; horse half width 0.7
                    double latErr = Math.max(-1.6 - h.lastD, h.lastD - (laneMax + 0.2));
                    if (latErr > h.maxLateralErr) h.maxLateralErr = latErr;
                }
                // ---- RaceAI.drive
                if (h.finished) {
                    h.coolSpeed = Math.max(0, h.coolSpeed - 0.0035);
                    double d = Math.max(CourseSize.LANE_MIN + 0.1, Math.min(laneMax, h.lastD));
                    double[] tp = g.world(h.lastS + 6.0, d);
                    h.aiYaw = TrackGeometry.yawOf(tp[0] - h.x, tp[1] - h.z);
                    h.aiSpeed = h.coolSpeed;
                    continue;
                }
                if (raceTicks < h.startDelay) {
                    h.aiYaw = g.yawAt(h.lastS);
                    h.aiSpeed = 0;
                    continue;
                }
                if (raceTicks % 40 == 0) {
                    double sloppy = (1.25 - h.st.wisdom / 100.0) * (2.0 - t.aiSkill);
                    h.paceNoise = rng.nextGaussian() * 0.012 * sloppy;
                }
                boolean whipActive = h.whipEnd - raceTicks > 0;
                PaceAI.decide(h.dec, h.st, t, h.condition, Math.max(0, h.distRun), distance, h.stamina, whipActive, h.paceNoise);
                if (h.dec.whip) {
                    int left = h.whipEnd - raceTicks;
                    boolean cooling = left > 0 && left > t.whipDuration - whipCooldown;
                    if (!cooling && h.stamina > t.whipCost) {
                        h.stamina -= t.whipCost;
                        h.whipEnd = raceTicks + t.whipDuration;
                        whipActive = true;
                    }
                }
                double surfaceMul = RaceDynamics.surfaceMul(h.st, surface, going);
                double f = h.dec.fraction;
                if (whipActive && h.stamina > 0.01 && h.dec.fraction >= t.pushFraction - 1e-6) f += t.whipBoost;
                double speed = RaceDynamics.topSpeedAttr(h.st, t, surfaceMul, h.condition) * h.paceBonus * f * RaceDynamics.fatigueFactor(h.stamina, h.st, t);
                boolean finalStretch = distance - h.distRun < homeStraight * 0.8;
                LaneAI.steer(lane, g, runners, i, h.dCmd, speed * RaceDynamics.ATTR_TO_BPT, CourseSize.LANE_MIN + 0.1, laneMax, h.distRun, finalStretch);
                h.dCmd = lane.dCmd;
                if (lane.speedLimit >= 0) { if (lane.speedLimit / RaceDynamics.ATTR_TO_BPT < speed) h.blockedTicks++; speed = Math.min(speed, lane.speedLimit / RaceDynamics.ATTR_TO_BPT); }
                double look = 5.0 + h.speedEma * 4.0;
                double[] tp = g.world(h.lastS + look, h.dCmd);
                h.aiYaw = TrackGeometry.yawOf(tp[0] - h.x, tp[1] - h.z);
                h.coolSpeed = speed;
                h.aiSpeed = speed;
            }
            // drafting
            for (int i = 0; i < n; i++) {
                Horse h = hs[i];
                boolean draft = false;
                if (!h.finished) {
                    for (int j = 0; j < n; j++) {
                        if (j == i || hs[j].finished) continue;
                        double gap = g.delta(h.lastS, hs[j].lastS);
                        if (gap > RaceDynamics.DRAFT_MIN && gap < RaceDynamics.DRAFT_MAX && Math.abs(hs[j].lastD - h.lastD) < RaceDynamics.DRAFT_WIDTH) {
                            draft = true;
                            break;
                        }
                    }
                }
                h.drafting = draft;
            }
            if (verbose && raceTicks % 100 == 0) {
                StringBuilder sb = new StringBuilder(String.format("t=%4d ", raceTicks));
                for (Horse h : hs) sb.append(String.format("[%d %.0fm d%.1f st%.2f v%.2f]", h.number, h.distRun, h.lastD, h.stamina, h.speedEma * 20));
                System.out.println(sb);
            }
            if (running == 0 || (firstFinish > 0 && raceTicks - firstFinish > Math.max(800, (int) (firstFinish * 0.35)))) break;
        }
        res.ticks = raceTicks;
        for (Horse h : hs) {
            if (h.finished) res.order.add(h);
            else res.dnf++;
            res.maxLatErr = Math.max(res.maxLatErr, h.maxLateralErr);
        }
        res.order.sort(Comparator.comparingDouble(h -> h.finishTime));
        return res;
    }

    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        Tuning t = new Tuning();
        t.formSigma = 0.015;
        if (args.length > 1) t.wideCompensation = Double.parseDouble(args[1]);
        if (args.length > 2) t.draftSaving = Double.parseDouble(args[2]);
        boolean statsOnly = args.length > 3;
        if (args.length > 5) DRAFT_WIDTH = Double.parseDouble(args[5]);
        if (args.length > 6) DRAFT_LEN = Double.parseDouble(args[6]);
        Random rng = new Random(42);

        boolean quick = args.length > 0 && args[0].equals("quick");
        // 1) one verbose race
        if (!quick) {
            List<HorseStats> field = new ArrayList<>();
            int[] cond = new int[10];
            for (int i = 0; i < 10; i++) field.add(HorseStats.random(rng, 60));
            Result r = run(CourseSize.MEDIUM, false, Surface.TURF, 1600, Going.GOOD, field, cond, rng, t, true);
            System.out.println("finish order:");
            for (Horse h : r.order) {
                double trial = RaceSim.timeTrial(h.st, t, 0, RaceDynamics.surfaceMul(h.st, Surface.TURF, Going.GOOD), 1600);
                System.out.printf("  #%d %s ov%d time %s (trial %s) form %+.3f stamina left %.2f everOff=%b maxLatErr=%.2f%n", h.number, h.st.style.label, h.st.overall(),
                        RaceUtil.formatTime(h.finishTime), RaceUtil.formatTime(trial), h.form, h.stamina, h.everOff, h.maxLateralErr);
            }
            System.out.println("dnf=" + r.dnf + " anyOff=" + r.anyOff);
        }

        // 2) robustness across sizes / surfaces / directions / distances / field sizes
        int races = 0, dnfs = 0, offs = 0;
        double worstLat = 0;
        long totalTicks = 0;
        for (CourseSize size : (statsOnly ? new CourseSize[0] : CourseSize.values())) {
            for (Surface sf : Surface.values()) {
                for (int cw = 0; cw < 2; cw++) {
                    for (int dist : new int[]{400, 800, 1000, 1200, 1400, 1600, 2000, 2400, 3200}) {
                        int n = size.maxRunners(sf);
                        List<HorseStats> field = new ArrayList<>();
                        int[] cond = new int[n];
                        for (int i = 0; i < n; i++) {
                            field.add(HorseStats.random(rng, 45 + rng.nextInt(35)));
                            cond[i] = rng.nextInt(5) - 2;
                        }
                        Result r = run(size, cw == 1, sf, dist, Going.byId(rng.nextInt(4)), field, cond, rng, t, false);
                        races++;
                        dnfs += r.dnf;
                        if (r.anyOff) offs++;
                        worstLat = Math.max(worstLat, r.maxLatErr);
                        totalTicks += r.ticks;
                        if (r.dnf > 0 || r.anyOff || r.maxLatErr > 0.3) {
                            System.out.printf("  ISSUE %s %s cw=%d dist=%d n=%d: dnf=%d off=%b maxLatErr=%.2f%n", size, sf, cw, dist, n, r.dnf, r.anyOff, r.maxLatErr);
                        }
                    }
                }
            }
        }
        if (races > 0) System.out.printf("robustness: races=%d dnf=%d racesWithOffCourse=%d worstLateralOvershoot=%.2f avgTicks=%d%n", races, dnfs, offs, worstLat, totalTicks / races);

        // 3) calibration: predicted win probability vs. simulated frequency (same field, many runs)
        for (int trialField = 0; trialField < (quick ? 0 : 3); trialField++) {
            int n = 12;
            int dist = new int[]{1200, 1600, 2400}[trialField];
            List<HorseStats> field = new ArrayList<>();
            int[] cond = new int[n];
            double centre = 55 + rng.nextInt(15);
            for (int i = 0; i < n; i++) {
                field.add(HorseStats.random(rng, (int) Math.round(centre + rng.nextGaussian() * 3)));
                cond[i] = rng.nextInt(5) - 2;
            }
            double[] times = new double[n];
            for (int i = 0; i < n; i++) {
                times[i] = RaceSim.timeTrial(field.get(i), t, cond[i], RaceDynamics.surfaceMul(field.get(i), Surface.TURF, Going.GOOD), dist);
            }
            double[] p = OddsCalculator.winProbabilities(times, t.formSigma, 4.0, new Random(7), 4000);
            int[] wins = new int[n];
            int[] top3 = new int[n];
            int runs = 400;
            double[] avgTime = new double[n];
            for (int k = 0; k < runs; k++) {
                // shuffle stalls so that draw bias averages out
                Integer[] perm = new Integer[n];
                for (int i = 0; i < n; i++) perm[i] = i;
                Collections.shuffle(Arrays.asList(perm), rng);
                List<HorseStats> f2 = new ArrayList<>();
                int[] c2 = new int[n];
                for (int i = 0; i < n; i++) {
                    f2.add(field.get(perm[i]));
                    c2[i] = cond[perm[i]];
                }
                Result r = run(CourseSize.MEDIUM, false, Surface.TURF, dist, Going.GOOD, f2, c2, rng, t, false);
                for (int pos = 0; pos < r.order.size(); pos++) {
                    int idx = perm[r.order.get(pos).number - 1];
                    if (pos == 0) wins[idx]++;
                    if (pos < 3) top3[idx]++;
                    avgTime[idx] += r.order.get(pos).finishTime / runs;
                }
            }
            System.out.println("--- calibration field " + trialField + " dist " + dist);
            double brier = 0;
            for (int i = 0; i < n; i++) {
                HorseStats s = field.get(i);
                double freq = wins[i] / (double) runs;
                brier += (p[i] - freq) * (p[i] - freq);
                System.out.printf("  %2d ov%d %s cond%+d trial %.1fs actual %.1fs  predicted %.3f  actual win %.3f  top3 pred %.3f actual %.3f  odds %.1f%n",
                        i + 1, s.overall(), s.style.label, cond[i], times[i] / 20, avgTime[i] / 20, p[i], freq, OddsCalculator.topK(i, p, 3), top3[i] / (double) runs, OddsCalculator.odds(p[i], 0.2));
            }
            System.out.printf("  sum squared error = %.4f%n", brier);
        }

        // 4) style and draw statistics
        int[] styleWins = new int[4], styleRuns = new int[4];
        int[] stallWins = new int[12];
        double[] dTime = new double[12], dPath = new double[12], dDraft = new double[12], dBlock = new double[12], dMeanD = new double[12]; int[] dCount = new int[12];
        int total = 600;
        for (int k = 0; k < total; k++) {
            int n = 12;
            List<HorseStats> field = new ArrayList<>();
            int[] cond = new int[n];
            for (int i = 0; i < n; i++) {
                HorseStats s = HorseStats.random(rng, 60);
                s.speed = 60; s.stamina = 60; s.power = 60; s.guts = 60; s.wisdom = 60; s.turfApt = 0;
                s.style = RunningStyle.values()[rng.nextInt(4)];
                field.add(s);
                styleRuns[s.style.ordinal()]++;
            }
            Result r = run(CourseSize.MEDIUM, false, Surface.TURF, new int[]{1200, 1600, 2000}[k % 3], Going.GOOD, field, cond, rng, t, false);
            Horse w = r.order.get(0);
            styleWins[w.st.style.ordinal()]++;
            stallWins[w.number - 1]++;
            for (Horse h : r.order) {
                int si = h.number - 1;
                dTime[si] += h.finishTime - w.finishTime; dPath[si] += h.pathLen - (k % 3 == 0 ? 1200 : k % 3 == 1 ? 1600 : 2000); dDraft[si] += h.draftTicks / (double) h.runTicks; dBlock[si] += h.blockedTicks; dMeanD[si] += h.sumD / h.runTicks; dCount[si]++;
            }
        }
        System.out.println("--- equal horses, per stall: behind winner (ticks) / extra path / draft share / blocked ticks / mean d");
        for (int i = 0; i < 12; i++) System.out.printf("   stall %2d: %6.1f  %6.1f  %.2f  %6.1f  %5.2f%n", i + 1, dTime[i] / dCount[i], dPath[i] / dCount[i], dDraft[i] / dCount[i], dBlock[i] / dCount[i], dMeanD[i] / dCount[i]);
        System.out.println("--- equal horses: win rate by running style (fair share = 1.0)");
        for (RunningStyle rs : RunningStyle.values()) {
            double share = styleWins[rs.ordinal()] / (double) total;
            double expected = styleRuns[rs.ordinal()] / (double) (total * 12);
            System.out.printf("  %s: %.2f%n", rs.label, share / expected);
        }
        System.out.print("--- equal horses: wins by stall 1..12:");
        for (int v : stallWins) System.out.print(" " + v);
        System.out.println();

        // 5) typical fields chosen like the mod does (roster horses with similar time trials)
        double extraSigma = args.length > 4 ? Double.parseDouble(args[4]) : 0.0;
        int[] stallWins2 = new int[12];
        int[] rankWins = new int[12];
        int[] styleW = new int[4], styleR = new int[4];
        int total2 = 900;
        int bins = 8;
        double[] binPred = new double[bins];
        int[] binN = new int[bins], binWin = new int[bins];
        Set<String> used = new HashSet<>();
        List<HorseStats> roster = new ArrayList<>();
        for (int i = 0; i < 60; i++) roster.add(HorseStats.random(rng, 38 + rng.nextInt(45)));
        for (int k = 0; k < total2; k++) {
            int n = 12;
            int dist = new int[]{1200, 1600, 2000}[k % 3];
            Surface sf = k % 5 == 0 ? Surface.DIRT : Surface.TURF;
            final double[] rt = new double[roster.size()];
            for (int i = 0; i < roster.size(); i++) rt[i] = RaceSim.timeTrial(roster.get(i), t, 0, RaceDynamics.surfaceMul(roster.get(i), sf, Going.GOOD), dist);
            Integer[] idx = new Integer[roster.size()];
            for (int i = 0; i < idx.length; i++) idx[i] = i;
            Arrays.sort(idx, Comparator.comparingDouble(i -> rt[i]));
            int lo = n / 2, hi = idx.length - 1 - n / 2;
            double target = rt[idx[lo + rng.nextInt(hi - lo + 1)]];
            final double[] key = new double[roster.size()];
            for (int i = 0; i < key.length; i++) key[i] = Math.abs(rt[i] - target) + rng.nextDouble() * target * 0.003;
            Arrays.sort(idx, Comparator.comparingDouble(i -> key[i]));
            List<Integer> pick = new ArrayList<>(Arrays.asList(idx).subList(0, n));
            Collections.shuffle(pick, rng);
            List<HorseStats> field = new ArrayList<>();
            int[] cond = new int[n];
            for (int i = 0; i < n; i++) {
                field.add(roster.get(pick.get(i)));
                int r0 = rng.nextInt(100);
                cond[i] = r0 < 8 ? 2 : r0 < 30 ? 1 : r0 < 72 ? 0 : r0 < 93 ? -1 : -2;
                styleR[field.get(i).style.ordinal()]++;
            }
            double[] times = new double[n];
            for (int i = 0; i < n; i++) times[i] = RaceSim.timeTrial(field.get(i), t, cond[i], RaceDynamics.surfaceMul(field.get(i), sf, Going.GOOD), dist) * (1.0 + RaceDynamics.drawPenalty(t) * i);
            double[] p = OddsCalculator.winProbabilities(times, Math.sqrt(t.formSigma * t.formSigma + extraSigma * extraSigma), 4.0, rng, 4000);
            Result r = run(CourseSize.MEDIUM, k % 2 == 0, sf == Surface.DIRT ? Surface.DIRT : Surface.TURF, dist, Going.GOOD, field.subList(0, sf == Surface.DIRT ? 8 : 12), cond, rng, t, false);
            Horse w = r.order.get(0);
            if (sf == Surface.DIRT) continue;
            stallWins2[w.number - 1]++;
            styleW[w.st.style.ordinal()]++;
            int rank = 0;
            for (int i = 0; i < n; i++) if (times[i] < times[w.number - 1]) rank++;
            rankWins[rank]++;
            for (int i = 0; i < n; i++) {
                int bi = Math.min(bins - 1, (int) (p[i] * 2 * bins));
                binPred[bi] += p[i];
                binN[bi]++;
                if (i == w.number - 1) binWin[bi]++;
            }
        }
        System.out.print("--- typical fields: wins by stall 1..12:");
        for (int v : stallWins2) System.out.print(" " + v);
        System.out.println();
        System.out.print("--- typical fields: wins by predicted rank (1st favourite first):");
        for (int v : rankWins) System.out.print(" " + v);
        System.out.println();
        System.out.print("--- typical fields: win share by style (fair = 1.0):");
        for (RunningStyle rs : RunningStyle.values()) System.out.printf(" %s %.2f", rs.label, (styleW[rs.ordinal()] / (double) (total2 * 0.8)) / (styleR[rs.ordinal()] / (double) (total2 * 12)));
        System.out.println();
        System.out.println("--- odds calibration (predicted win probability vs actual):");
        for (int i = 0; i < bins; i++) {
            if (binN[i] > 0) System.out.printf("   predicted %.3f  actual %.3f  (n=%d)%n", binPred[i] / binN[i], binWin[i] / (double) binN[i], binN[i]);
        }
    }
}
