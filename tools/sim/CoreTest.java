import com.keibacraft.core.*;

import java.io.PrintWriter;
import java.util.*;

public class CoreTest {
    static int fails = 0;

    static void check(boolean ok, String msg) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + msg);
        }
    }

    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        geometry();
        frames();
        odds();
        bets();
        sim();
        names();
        if (args.length > 0) dumpPlans(args[0]);
        System.out.println(fails == 0 ? "ALL OK" : ("FAILS: " + fails));
    }

    static void geometry() {
        Random rng = new Random(1);
        for (int rot = 0; rot < 4; rot++) {
            for (int cw = 0; cw < 2; cw++) {
                TrackGeometry g = new TrackGeometry(100.5, -40.5, rot, 64, 42.5, cw == 1);
                double maxErr = 0;
                for (int i = 0; i < 2000; i++) {
                    double s = rng.nextDouble() * g.lap;
                    double d = rng.nextDouble() * 18 - 0.5;
                    double[] w = g.world(s, d);
                    double[] p = g.project(w[0], w[1]);
                    double es = Math.abs(g.delta(s, p[0]));
                    double ed = Math.abs(d - p[1]);
                    maxErr = Math.max(maxErr, Math.max(es, ed));
                }
                check(maxErr < 1e-6, "roundtrip rot=" + rot + " cw=" + cw + " err=" + maxErr);
                // continuity + tangent consistency
                double prevX = 0, prevZ = 0;
                boolean first = true;
                double maxJump = 0, maxTanErr = 0;
                for (double s = 0; s <= g.lap; s += 0.25) {
                    double[] w = g.world(s, 0);
                    if (!first) {
                        double dx = w[0] - prevX, dz = w[1] - prevZ;
                        double len = Math.hypot(dx, dz);
                        maxJump = Math.max(maxJump, Math.abs(len - 0.25));
                        double[] t = g.tangent(s - 0.125);
                        maxTanErr = Math.max(maxTanErr, Math.hypot(dx / len - t[0], dz / len - t[1]));
                    }
                    prevX = w[0];
                    prevZ = w[1];
                    first = false;
                }
                check(maxJump < 1e-3, "continuity " + maxJump);
                check(maxTanErr < 0.01, "tangent " + maxTanErr);
            }
        }
        // handedness: left-handed (ccw) => infield on the left of travel. In MC yaw, left = yaw - 90.
        TrackGeometry g = new TrackGeometry(0, 0, 0, 64, 42.5, false);
        double[] t = g.tangent(10);
        double[] in = {g.world(10, -1)[0] - g.world(10, 0)[0], g.world(10, -1)[1] - g.world(10, 0)[1]};
        // left of (tx,tz) in x-east z-south top view: rotate counterclockwise on screen => (tz, -tx)
        check(Math.abs(in[0] - t[1]) < 1e-9 && Math.abs(in[1] + t[0]) < 1e-9, "ccw infield on left: t=" + t[0] + "," + t[1] + " in=" + in[0] + "," + in[1]);
        TrackGeometry gc = new TrackGeometry(0, 0, 0, 64, 42.5, true);
        double[] tc = gc.tangent(10);
        double[] inc = {gc.world(10, -1)[0] - gc.world(10, 0)[0], gc.world(10, -1)[1] - gc.world(10, 0)[1]};
        check(Math.abs(inc[0] + tc[1]) < 1e-9 && Math.abs(inc[1] - tc[0]) < 1e-9, "cw infield on right");
        // yaw check: heading east (+x) must be yaw -90 (=270)
        check(Math.abs(TrackGeometry.yawOf(1, 0) + 90) < 1e-6, "yaw east");
        check(Math.abs(TrackGeometry.yawOf(0, 1)) < 1e-6, "yaw south");
        check(Math.abs(TrackGeometry.yawOf(-1, 0) - 90) < 1e-6, "yaw west");
    }

    static void frames() {
        int[][] expect18 = {{1, 2}, {3, 4}, {5, 6}, {7, 8}, {9, 10}, {11, 12}, {13, 14, 15}, {16, 17, 18}};
        for (int f = 0; f < 8; f++) for (int n : expect18[f]) check(RaceUtil.frameOf(n, 18) == f + 1, "frame18 " + n);
        check(RaceUtil.frameOf(9, 9) == 8 && RaceUtil.frameOf(8, 9) == 8 && RaceUtil.frameOf(7, 9) == 7, "frame9");
        check(RaceUtil.frameOf(16, 16) == 8 && RaceUtil.frameOf(15, 16) == 8 && RaceUtil.frameOf(1, 16) == 1 && RaceUtil.frameOf(2, 16) == 1, "frame16");
        check(RaceUtil.frameOf(5, 5) == 5, "frame5");
        check(RaceUtil.formatTime(20 * 72.34).equals("1:12.3"), "time " + RaceUtil.formatTime(20 * 72.34));
        check(RaceUtil.formatTime(20 * 59.96).equals("59.9"), "time2 " + RaceUtil.formatTime(20 * 59.96));
        check(RaceUtil.money(1234567).equals("1,234,567"), "money");
        check(RaceUtil.money(100).equals("100"), "money2");
        check(RaceUtil.marginLabel(0.1).equals("ハナ") && RaceUtil.marginLabel(2.4).equals("1") && RaceUtil.marginLabel(40).equals("大差"), "margins");
    }

    static void odds() {
        Random rng = new Random(3);
        double[] times = new double[12];
        for (int i = 0; i < times.length; i++) times[i] = 1500 + rng.nextGaussian() * 15;
        double[] p = OddsCalculator.winProbabilities(times, 0.012, 3, new Random(5), 4000);
        double sum = 0;
        for (double x : p) sum += x;
        check(Math.abs(sum - 1) < 1e-9, "p sum");
        double top3 = 0, top2 = 0;
        for (int i = 0; i < p.length; i++) {
            top3 += OddsCalculator.topK(i, p, 3);
            top2 += OddsCalculator.topK(i, p, 2);
        }
        check(Math.abs(top3 - 3) < 1e-6, "top3 sum " + top3);
        check(Math.abs(top2 - 2) < 1e-6, "top2 sum " + top2);
        double ex = 0, qu = 0, tri = 0, trio = 0, wide = 0;
        int n = p.length;
        for (int a = 0; a < n; a++)
            for (int b = 0; b < n; b++) {
                if (a == b) continue;
                ex += OddsCalculator.probability(BetType.EXACTA, new int[]{a, b}, p, 3);
                if (a < b) {
                    qu += OddsCalculator.probability(BetType.QUINELLA, new int[]{a, b}, p, 3);
                    wide += OddsCalculator.probability(BetType.WIDE, new int[]{a, b}, p, 3);
                }
                for (int c = 0; c < n; c++) {
                    if (c == a || c == b) continue;
                    tri += OddsCalculator.probability(BetType.TRIFECTA, new int[]{a, b, c}, p, 3);
                    if (a < b && b < c) trio += OddsCalculator.probability(BetType.TRIO, new int[]{a, b, c}, p, 3);
                }
            }
        check(Math.abs(ex - 1) < 1e-6, "exacta sum " + ex);
        check(Math.abs(qu - 1) < 1e-6, "quinella sum " + qu);
        check(Math.abs(tri - 1) < 1e-6, "trifecta sum " + tri);
        check(Math.abs(trio - 1) < 1e-6, "trio sum " + trio);
        check(Math.abs(wide - 3) < 1e-6, "wide sum " + wide);
        System.out.print("win probs:");
        for (double x : p) System.out.printf(" %.3f", x);
        System.out.println();
        check(OddsCalculator.odds(0.5, 0.2) == 1.6, "odds " + OddsCalculator.odds(0.5, 0.2));
        check(OddsCalculator.odds(0.99, 0.2) == 1.1, "odds floor");
    }

    static void bets() {
        int[] order = {5, 2, 9, 1};
        check(BetType.WIN.isHit(new int[]{5}, order, 3), "win");
        check(!BetType.WIN.isHit(new int[]{2}, order, 3), "win no");
        check(BetType.PLACE.isHit(new int[]{9}, order, 3), "place 3");
        check(!BetType.PLACE.isHit(new int[]{9}, order, 2), "place 2");
        check(BetType.QUINELLA.isHit(new int[]{2, 5}, order, 3), "quinella");
        check(!BetType.EXACTA.isHit(new int[]{2, 5}, order, 3), "exacta no");
        check(BetType.EXACTA.isHit(new int[]{5, 2}, order, 3), "exacta");
        check(BetType.WIDE.isHit(new int[]{9, 5}, order, 3), "wide");
        check(!BetType.WIDE.isHit(new int[]{1, 5}, order, 3), "wide no");
        check(BetType.TRIO.isHit(new int[]{9, 5, 2}, order, 3), "trio");
        check(BetType.TRIFECTA.isHit(new int[]{5, 2, 9}, order, 3), "trifecta");
        check(!BetType.TRIFECTA.isHit(new int[]{5, 9, 2}, order, 3), "trifecta no");
        check(!BetType.TRIO.isHit(new int[]{5, 2, 9}, new int[]{5, 2}, 3), "trio not enough finishers");
        check(BetType.EXACTA.validSelection(new int[]{1, 2}, 5) && !BetType.EXACTA.validSelection(new int[]{2, 2}, 5) && !BetType.EXACTA.validSelection(new int[]{2, 6}, 5), "valid sel");
        check(BetType.EXACTA.describe(new int[]{3, 7}).equals("馬単 3→7"), "describe");
    }

    static void sim() {
        Tuning t = new Tuning();
        System.out.println("--- time trial (seconds) / avg speed m/s; rows: stats, cols: distance");
        int[] dists = {600, 1000, 1200, 1600, 2000, 2400, 3000};
        int[][] profiles = {{50, 50, 50, 50, 50}, {70, 35, 70, 50, 50}, {55, 80, 50, 50, 50}, {85, 85, 85, 85, 85}, {30, 30, 30, 30, 30}, {60, 60, 60, 60, 60}, {65, 45, 60, 80, 50}};
        for (int[] pr : profiles) {
            HorseStats st = new HorseStats();
            st.speed = pr[0];
            st.stamina = pr[1];
            st.power = pr[2];
            st.guts = pr[3];
            st.wisdom = pr[4];
            StringBuilder sb = new StringBuilder(String.format("spd%2d sta%2d pw%2d gt%2d:", pr[0], pr[1], pr[2], pr[3]));
            for (RunningStyle rs : new RunningStyle[]{RunningStyle.SENKO}) {
                st.style = rs;
                for (int d : dists) {
                    double ticks = RaceSim.timeTrial(st, t, 0, 1.0, d);
                    sb.append(String.format("  %dm %.1fs(%.1f)", d, ticks / 20, d / (ticks / 20)));
                }
            }
            System.out.println(sb);
        }
        System.out.println("--- style comparison at 1600 / 2400 for 60-all horse");
        HorseStats st = new HorseStats();
        st.speed = st.stamina = st.power = st.guts = st.wisdom = 60;
        for (RunningStyle rs : RunningStyle.values()) {
            st.style = rs;
            System.out.printf("%s: 1200=%.2fs 1600=%.2fs 2400=%.2fs%n", rs.label, RaceSim.timeTrial(st, t, 0, 1.0, 1200) / 20, RaceSim.timeTrial(st, t, 0, 1.0, 1600) / 20, RaceSim.timeTrial(st, t, 0, 1.0, 2400) / 20);
        }
        // monotonic: better speed => faster
        HorseStats a = new HorseStats(), b = new HorseStats();
        b.speed = 70;
        check(RaceSim.timeTrial(b, t, 0, 1.0, 1200) < RaceSim.timeTrial(a, t, 0, 1.0, 1200), "speed helps");
        HorseStats c = new HorseStats();
        c.stamina = 80;
        check(RaceSim.timeTrial(c, t, 0, 1.0, 2400) < RaceSim.timeTrial(a, t, 0, 1.0, 2400), "stamina helps at distance");
        // a typical field: odds sanity
        Random rng = new Random(11);
        for (int field = 0; field < 3; field++) {
            int n = 12;
            double[] times = new double[n];
            HorseStats[] hs = new HorseStats[n];
            for (int i = 0; i < n; i++) {
                hs[i] = HorseStats.random(rng, 45 + rng.nextInt(30));
                times[i] = RaceSim.timeTrial(hs[i], t, 0, RaceDynamics.surfaceMul(hs[i], Surface.TURF, Going.GOOD), 1600);
            }
            double[] p = OddsCalculator.winProbabilities(times, t.formSigma, 4, new Random(field), 4000);
            StringBuilder sb = new StringBuilder("field " + field + " odds:");
            for (int i = 0; i < n; i++) sb.append(String.format(" [%d ov%d %.1fs %.1f]", i + 1, hs[i].overall(), times[i] / 20, OddsCalculator.odds(p[i], 0.2)));
            System.out.println(sb);
        }
    }

    static void names() {
        Random rng = new Random(2);
        Set<String> used = new HashSet<>();
        int maxLen = 0;
        for (int i = 0; i < 300; i++) {
            String n = HorseNames.generate(rng, used);
            used.add(n);
            maxLen = Math.max(maxLen, n.length());
        }
        check(maxLen <= 9, "name length " + maxLen);
        check(used.size() == 300, "unique names " + used.size());
        System.out.println("names: " + String.join(" ", new ArrayList<>(used).subList(0, 12)));
    }

    static void dumpPlans(String dir) throws Exception {
        for (CourseSize size : CourseSize.values()) {
            for (int cw = 0; cw < 2; cw++) {
                CoursePlan plan = new CoursePlan(size, cw == 1);
                String name = dir + "/plan_" + size.id + (cw == 1 ? "_cw" : "_ccw");
                try (PrintWriter w = new PrintWriter(name + "_ground.csv", "UTF-8")) {
                    w.println(plan.minU + "," + plan.maxU + "," + plan.minV + "," + plan.maxV);
                    for (int v = plan.minV; v <= plan.maxV; v++) {
                        StringBuilder sb = new StringBuilder();
                        for (int u = plan.minU; u <= plan.maxU; u++) {
                            CoursePlan.B b = plan.groundAt(u, v);
                            sb.append(b == null ? -1 : b.ordinal()).append(u < plan.maxU ? "," : "");
                        }
                        w.println(sb);
                    }
                }
                List<CoursePlan.Placement> f = plan.features();
                try (PrintWriter w = new PrintWriter(name + "_features.csv", "UTF-8")) {
                    for (CoursePlan.Placement p : f) {
                        w.println(p.u + "," + p.y + "," + p.v + "," + p.block.ordinal() + "," + p.facing + "," + (p.text == null ? "" : String.join("|", p.text)));
                    }
                }
                int turfMax = size.maxRunners(Surface.TURF), dirtMax = size.maxRunners(Surface.DIRT);
                TrackGeometry tg = new TrackGeometry(0, 0, 0, plan.h, plan.turfRef, cw == 1);
                TrackGeometry dg = new TrackGeometry(0, 0, 0, plan.h, plan.dirtRef, cw == 1);
                System.out.printf("%s %s: bbox u[%d,%d] v[%d,%d] columns=%d features=%d turfLap=%.1f dirtLap=%.1f maxRunners turf=%d dirt=%d finishS=%.1f uf=%d%n",
                        size, cw == 1 ? "cw" : "ccw", plan.minU, plan.maxU, plan.minV, plan.maxV, plan.columnCount(), f.size(), tg.lap, dg.lap, turfMax, dirtMax, plan.finishS(), plan.uf);
                // sanity: finish point must be on the turf at v>0 with u=uf
                double[] fin = tg.local(plan.finishS(), 3);
                check(Math.abs(fin[0] - plan.uf) < 1e-6 && fin[1] > 0, "finish at uf: " + fin[0] + " vs " + plan.uf);
                // gate stalls must be on the proper surface
                for (Surface sf : Surface.values()) {
                    TrackGeometry g = sf == Surface.TURF ? tg : dg;
                    int maxR = size.maxRunners(sf);
                    for (int dist : new int[]{400, 600, 800, 1000, 1200, 1400, 1600, 1800, 2000, 2400, 3000}) {
                        double s0 = plan.finishS() - dist;
                        for (int i = 0; i < maxR; i++) {
                            double d = CourseSize.LANE_MIN + i * CourseSize.GATE_PITCH;
                            double[] lp = g.local(s0, d);
                            CoursePlan.Zone z = plan.zoneAt((int) Math.round(lp[0]), (int) Math.round(lp[1]));
                            CoursePlan.Zone want = sf == Surface.TURF ? CoursePlan.Zone.TURF : CoursePlan.Zone.DIRT;
                            check(z == want, size + " " + sf + " dist " + dist + " stall " + i + " zone " + z + " d=" + d);
                        }
                    }
                }
                // paddock ring must be on the path
                TrackGeometry pg = new TrackGeometry(plan.padU, plan.padV, 0, plan.padH, CoursePlan.PAD_REF, false);
                for (double s = 0; s < pg.lap; s += 0.5) {
                    double[] lp = pg.world(s, 0);
                    for (double off = -0.7; off <= 0.71; off += 0.7) {
                        double[] lq = pg.world(s, off);
                        CoursePlan.Zone z = plan.zoneAt((int) Math.round(lq[0]), (int) Math.round(lq[1]));
                        check(z == CoursePlan.Zone.PAD_PATH, size + " paddock path at s=" + s + " off=" + off + " zone=" + z);
                    }
                }
            }
        }
    }
}
