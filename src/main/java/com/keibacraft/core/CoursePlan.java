package com.keibacraft.core;

import java.util.ArrayList;
import java.util.List;

/**
 * 競馬場の設計図。Minecraft に依存せず、ローカル座標 (u, y, v) でブロックの配置を決める。
 * u = 直線方向, v = スタンド側が正, y = 地面ブロックを 0 とした高さ。
 */
public final class CoursePlan {
    /** 設計図で使うブロックの種類 (実際のブロックへの対応は CourseBuilder が行う) */
    public enum B {
        GRASS, DIRT, SAND, WATER, TURF_LIGHT, TURF_DARK, DIRT_TRACK, RAIL, FENCE_GATE,
        SMOOTH_STONE, STONE_BRICKS, POLISHED_ANDESITE, QUARTZ, SEAT_STAIRS, QUARTZ_STAIRS,
        WHITE_CONCRETE, BLACK_CONCRETE, GRAY_CONCRETE, LIGHT_GRAY_CONCRETE, GLASS, SEA_LANTERN, LAMP, IRON_BARS,
        LOG, LEAVES, FLOWER_RED, FLOWER_YELLOW, FLOWER_WHITE, RED_CARPET,
        FINISH_POST, GOAL_BOARD, FURLONG_POLE, TERMINAL, WALL_SIGN, STANDING_SIGN,
        /** 見えない光源 (ナイター用。コースの上に浮かべる) */
        LIGHT
    }

    public enum Zone {
        OUTSIDE, VERGE, APRON, RAIL, TURF, DIRT, INFIELD, STAND, PLAZA, PAD_PATH, PAD_RAIL, PAD_IN
    }

    public static final class Placement {
        public final int u, y, v;
        public final B block;
        /** 向き: 0=+v 1=-u 2=-v 3=+u (立て看板は16方位) */
        public final int facing;
        public final String[] text;

        public Placement(int u, int y, int v, B block, int facing, String[] text) {
            this.u = u;
            this.y = y;
            this.v = v;
            this.block = block;
            this.facing = facing;
            this.text = text;
        }

        public Placement(int u, int y, int v, B block) {
            this(u, y, v, block, 0, null);
        }

        public Placement(int u, int y, int v, B block, int facing) {
            this(u, y, v, block, facing, null);
        }
    }

    /** 着順掲示板 (看板の集まり)。すべて +v 向き。 */
    public static final class Board {
        public final int u, y, v;

        Board(int u, int y, int v) {
            this.u = u;
            this.y = y;
            this.v = v;
        }

        /** スロットの位置 {u, y, v} */
        public int[] slot(int index) {
            int[] o = SLOT_OFFSETS[index];
            return new int[]{u + o[0], y + o[1], v};
        }
    }

    public static final int SLOT_HEADER = 0;   // 0..2
    public static final int SLOT_RANK = 3;     // 3..7
    public static final int SLOT_PAY = 8;      // 8..12
    public static final int SLOT_COUNT = 13;
    private static final int[][] SLOT_OFFSETS = {
            {-2, 3}, {0, 3}, {2, 3},
            {-4, 1}, {-2, 1}, {0, 1}, {2, 1}, {4, 1},
            {-4, 0}, {-2, 0}, {0, 0}, {2, 0}, {4, 0}
    };

    public static final int VERGE = 8;
    public static final int PAD_IN = 3;
    public static final int PAD_OUT = 8;
    public static final double PAD_REF = 6.0;

    public final CourseSize size;
    public final boolean clockwise;
    /** +1 = 左回り, -1 = 右回り */
    public final int dir;
    public final int h, Ra, Rb, Rc, A1;
    /** ゴールの u 座標 */
    public final int uf;
    public final int SW, rows, deck, v0, vb, roofY;
    public final int padU, padV, padH;
    public final int plazaHalf;
    public final int minU, maxU, minV, maxV;
    public final double dirtRef, turfRef;
    public final Board infieldBoard, hallBoard;

    private final TrackGeometry turfLocal, dirtLocal;
    private final double pondU, pondA, pondB;

    public CoursePlan(CourseSize size, boolean clockwise) {
        this.size = size;
        this.clockwise = clockwise;
        this.dir = clockwise ? -1 : 1;
        this.h = size.halfStraight;
        this.Ra = size.infieldR;
        this.Rb = Ra + 1 + size.dirtW;
        this.Rc = Rb + 1 + size.turfW;
        this.A1 = Rc + 1 + size.apronW;
        this.uf = dir * (int) Math.round(0.6 * h);
        this.SW = size.standHalf;
        this.rows = size.rows;
        this.deck = size.deck;
        this.v0 = A1;
        this.vb = v0 + rows + deck;
        this.roofY = rows + 6;
        this.padH = size.paddockH;
        this.padU = uf;
        this.padV = vb + 13;
        this.plazaHalf = Math.max(SW + 4, padH + PAD_OUT + 5);
        this.minU = -(h + A1 + VERGE);
        this.maxU = h + A1 + VERGE;
        this.minV = -(A1 + VERGE);
        this.maxV = Math.max(A1 + VERGE, padV + PAD_OUT + 5);
        this.dirtRef = Ra + CourseSize.REF_OFFSET;
        this.turfRef = Rb + CourseSize.REF_OFFSET;
        this.turfLocal = new TrackGeometry(0, 0, 0, h, turfRef, clockwise);
        this.dirtLocal = new TrackGeometry(0, 0, 0, h, dirtRef, clockwise);
        this.pondU = -dir * 0.25 * h;
        this.pondA = 0.30 * h;
        this.pondB = 0.35 * Ra;
        this.infieldBoard = new Board(uf, 2, Ra - 6);
        this.hallBoard = new Board(uf, 2, v0 + rows);
    }

    public double refRadius(Surface sf) {
        return sf == Surface.TURF ? turfRef : dirtRef;
    }

    /** ゴール地点の s (どちらの回りでも同じ値) */
    public double finishS() {
        return dir * uf + h;
    }

    public double rho(double u, double v) {
        double au = Math.abs(u) - h;
        return au <= 0 ? Math.abs(v) : Math.hypot(au, v);
    }

    public double rhoPad(double u, double v) {
        double au = Math.abs(u - padU) - padH;
        double dv = v - padV;
        return au <= 0 ? Math.abs(dv) : Math.hypot(au, dv);
    }

    /** 半径 R の境界のすぐ外側にあるセルか (柵がつながるよう斜めも含める) */
    private boolean ring(int u, int v, int R, boolean pad) {
        double p = pad ? rhoPad(u, v) : rho(u, v);
        if (p < R) return false;
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                if (du == 0 && dv == 0) continue;
                double q = pad ? rhoPad(u + du, v + dv) : rho(u + du, v + dv);
                if (q < R) return true;
            }
        }
        return false;
    }

    public Zone zoneAt(int u, int v) {
        if (u < minU || u > maxU || v < minV || v > maxV) return Zone.OUTSIDE;
        double p = rho(u, v);
        if (p < A1) {
            if (p < Rc + 2 && (ring(u, v, Ra, false) || ring(u, v, Rb, false) || ring(u, v, Rc, false))) {
                return Zone.RAIL;
            }
            if (p < Ra) return Zone.INFIELD;
            if (p < Rb) return Zone.DIRT;
            if (p < Rc) return Zone.TURF;
            return Zone.APRON;
        }
        if (v >= v0 && v <= vb && Math.abs(u - uf) <= SW) return Zone.STAND;
        if (v >= v0 && v <= padV + PAD_OUT + 4 && Math.abs(u - uf) <= plazaHalf) {
            double pp = rhoPad(u, v);
            if (pp < PAD_OUT + 2) {
                if (ring(u, v, PAD_IN, true) || ring(u, v, PAD_OUT, true)) return Zone.PAD_RAIL;
                if (pp < PAD_IN) return Zone.PAD_IN;
                if (pp < PAD_OUT) return Zone.PAD_PATH;
            }
            return Zone.PLAZA;
        }
        if (p < A1 + VERGE) return Zone.VERGE;
        return Zone.OUTSIDE;
    }

    private static double sq(double x) {
        return x * x;
    }

    private boolean pond(int u, int v, double scale) {
        return sq((u - pondU) / pondA) + sq(v / pondB) < scale;
    }

    /** 地面のブロック。範囲外なら null。 */
    public B groundAt(int u, int v) {
        switch (zoneAt(u, v)) {
            case OUTSIDE:
                return null;
            case INFIELD:
                if (pond(u, v, 1.0)) return B.WATER;
                if (pond(u, v, 1.35)) return B.SAND;
                return B.GRASS;
            case DIRT:
            case PAD_PATH:
                return B.DIRT_TRACK;
            case TURF: {
                double s = turfLocal.projectLocal(u, v)[0];
                return (((int) Math.floor(s / 8.0)) & 1) == 0 ? B.TURF_LIGHT : B.TURF_DARK;
            }
            case APRON:
                return B.SMOOTH_STONE;
            case STAND:
                return B.POLISHED_ANDESITE;
            case PLAZA:
                return ((u + v) & 3) == 0 ? B.POLISHED_ANDESITE : B.STONE_BRICKS;
            case PAD_RAIL:
                return B.STONE_BRICKS;
            default:
                return B.GRASS;
        }
    }

    // ------------------------------------------------------------------ 地上の構造物

    public List<Placement> features() {
        List<Placement> out = new ArrayList<>();
        addRails(out);
        addInfield(out);
        addStand(out);
        addBoards(out);
        addPaddock(out);
        addTrackFurniture(out);
        addLights(out);
        addTrackLighting(out);
        return out;
    }

    private void addRails(List<Placement> out) {
        for (int u = minU; u <= maxU; u++) {
            for (int v = minV; v <= maxV; v++) {
                Zone z = zoneAt(u, v);
                if (z == Zone.RAIL || z == Zone.PAD_RAIL) out.add(new Placement(u, 1, v, B.RAIL));
            }
        }
    }

    private void addInfield(List<Placement> out) {
        // ホームストレッチ内側の花壇
        B[] flowers = {B.FLOWER_RED, B.FLOWER_YELLOW, B.FLOWER_WHITE};
        for (int u = -h + 1; u <= h - 1; u++) {
            if (zoneAt(u, Ra - 1) == Zone.INFIELD && groundAt(u, Ra - 1) == B.GRASS) {
                out.add(new Placement(u, 1, Ra - 1, flowers[Math.floorMod(u, 9) / 3]));
            }
        }
        // 木
        int tu = (int) Math.round(0.55 * h);
        int tv = (int) Math.round(0.45 * Ra);
        int[][] trees = {{tu, tv}, {tu, -tv}, {-tu, tv}, {-tu, -tv}, {0, (int) Math.round(0.6 * Ra)}, {0, -(int) Math.round(0.6 * Ra)}};
        for (int[] t : trees) {
            if (Math.abs(t[0] - uf) <= 11 && t[1] > Ra - 14) continue;
            addTree(out, t[0], t[1]);
        }
    }

    private void addTree(List<Placement> out, int u, int v) {
        for (int du = -2; du <= 2; du++) {
            for (int dv = -2; dv <= 2; dv++) {
                if (zoneAt(u + du, v + dv) != Zone.INFIELD && zoneAt(u + du, v + dv) != Zone.PAD_IN) return;
                if (groundAt(u + du, v + dv) != B.GRASS) return;
            }
        }
        for (int y = 3; y <= 6; y++) {
            int rad = y <= 4 ? 2 : 1;
            for (int du = -rad; du <= rad; du++) {
                for (int dv = -rad; dv <= rad; dv++) {
                    if (Math.abs(du) == rad && Math.abs(dv) == rad && rad == 2) continue;
                    if (du == 0 && dv == 0 && y <= 4) continue;
                    out.add(new Placement(u + du, y, v + dv, B.LEAVES));
                }
            }
        }
        for (int y = 1; y <= 4; y++) out.add(new Placement(u, y, v, B.LOG));
    }

    private void addStand(List<Placement> out) {
        int su0 = uf - SW, su1 = uf + SW;
        int hv0 = v0 + rows;        // ホール/デッキの最初の列
        // 観客席 (階段状)
        for (int u = su0; u <= su1; u++) {
            boolean edge = u == su0 || u == su1;
            boolean aisle = Math.floorMod(u - su0, 9) == 4;
            for (int i = 0; i < rows; i++) {
                int v = v0 + i;
                for (int y = 1; y <= i; y++) out.add(new Placement(u, y, v, B.QUARTZ));
                if (edge) out.add(new Placement(u, i + 1, v, B.QUARTZ));
                else out.add(new Placement(u, i + 1, v, aisle ? B.QUARTZ_STAIRS : B.SEAT_STAIRS, 0));
            }
        }
        // 最前列の前の柵 (ところどころ開いている)
        for (int u = su0; u <= su1; u++) {
            int m = Math.floorMod(u - su0, 12);
            if (m >= 5 && m <= 7) continue;
            if (zoneAt(u, v0 - 1) == Zone.APRON) out.add(new Placement(u, 1, v0 - 1, B.RAIL));
        }
        // デッキ床 (ホールの天井) と屋根
        for (int u = su0; u <= su1; u++) {
            for (int v = hv0; v < vb; v++) {
                boolean lantern = Math.floorMod(u - su0, 4) == 2 && Math.floorMod(v - hv0, 4) == 1;
                out.add(new Placement(u, rows, v, lantern ? B.SEA_LANTERN : B.SMOOTH_STONE));
            }
            for (int v = v0 + 1; v <= vb; v++) {
                boolean lantern = Math.floorMod(u - su0, 5) == 2 && Math.floorMod(v - v0, 5) == 3;
                out.add(new Placement(u, roofY, v, lantern ? B.SEA_LANTERN : B.WHITE_CONCRETE));
            }
        }
        // 奥の壁: 1階は出入口つき、2階はガラス
        for (int u = su0; u <= su1; u++) {
            int m = Math.floorMod(u - su0, 8);
            for (int y = 1; y <= rows; y++) {
                boolean door = m >= 3 && m <= 5 && y <= 3 && u > su0 && u < su1;
                if (!door) out.add(new Placement(u, y, vb, B.QUARTZ));
            }
            for (int y = rows + 1; y < roofY; y++) {
                boolean pillar = m == 0 || u == su1 || y == rows + 1;
                out.add(new Placement(u, y, vb, pillar ? B.QUARTZ : B.GLASS));
            }
        }
        // 側面の壁 (1階に出入口)
        for (int v = hv0; v <= vb; v++) {
            for (int y = 1; y < roofY; y++) {
                boolean door = y <= 3 && v >= hv0 + 2 && v <= hv0 + 4;
                if (door) continue;
                out.add(new Placement(su0, y, v, B.QUARTZ));
                out.add(new Placement(su1, y, v, B.QUARTZ));
            }
        }
        // 屋根を支える柱
        for (int u = su0; u <= su1; u += 16) {
            for (int y = rows + 1; y < roofY; y++) out.add(new Placement(u, y, hv0, B.QUARTZ));
        }
        for (int y = rows + 1; y < roofY; y++) out.add(new Placement(su1, y, hv0, B.QUARTZ));
        // 馬券発売機: 1階ホール (掲示板の左右) と 2階デッキ
        for (int u = su0 + 3; u <= su1 - 3; u += 4) {
            if (Math.abs(u - uf) <= 7) continue;
            out.add(new Placement(u, 1, hv0, B.TERMINAL, 0));
        }
        for (int u = su0 + 4; u <= su1 - 4; u += 6) {
            out.add(new Placement(u, rows + 1, vb - 1, B.TERMINAL, 2));
        }
        // ウィナーズサークル (赤じゅうたん)
        for (int i = 5; i <= 11; i++) {
            int u = uf + dir * i;
            for (int v = Rc + 2; v <= A1 - 2; v++) {
                if (zoneAt(u, v) == Zone.APRON) out.add(new Placement(u, 1, v, B.RED_CARPET));
            }
        }
    }

    private static final String[] RANK_LABEL = {"1着", "2着", "3着", "4着", "5着"};
    private static final String[] PAY_LABEL = {"単勝", "複勝", "馬連", "馬単", "3連単"};

    private void addBoards(List<Placement> out) {
        // 内馬場の着順掲示板
        for (int u = uf - 7; u <= uf + 7; u++) {
            for (int y = 1; y <= 7; y++) {
                boolean frame = Math.abs(u - uf) == 7 || y == 7;
                out.add(new Placement(u, y, Ra - 7, frame ? B.GRAY_CONCRETE : B.BLACK_CONCRETE));
                out.add(new Placement(u, y, Ra - 8, B.GRAY_CONCRETE));
            }
        }
        // ホールの掲示板の背景
        for (int u = uf - 6; u <= uf + 6; u++) {
            for (int y = 1; y <= 6; y++) out.add(new Placement(u, y, v0 + rows - 1, B.BLACK_CONCRETE));
        }
        for (Board b : new Board[]{infieldBoard, hallBoard}) {
            for (int i = 0; i < SLOT_COUNT; i++) {
                int[] p = b.slot(i);
                String[] text = {"", "", "", ""};
                if (i >= SLOT_RANK && i < SLOT_PAY) text[0] = RANK_LABEL[i - SLOT_RANK];
                else if (i >= SLOT_PAY) text[0] = PAY_LABEL[i - SLOT_PAY];
                out.add(new Placement(p[0], p[1], p[2], B.WALL_SIGN, 0, text));
            }
        }
    }

    private void addPaddock(List<Placement> out) {
        // 出入口 (スタンド裏側)
        out.add(new Placement(padU, 1, padV - PAD_OUT, B.FENCE_GATE, 0));
        out.add(new Placement(padU + 1, 1, padV - PAD_OUT, B.FENCE_GATE, 0));
        out.add(new Placement(padU - 3, 1, padV - PAD_OUT - 2, B.STANDING_SIGN, 8, new String[]{"", "パドック", "PADDOCK", ""}));
        // 中央の木と花
        addTree(out, padU, padV);
        B[] flowers = {B.FLOWER_RED, B.FLOWER_YELLOW, B.FLOWER_WHITE};
        for (int du = -padH; du <= padH; du += 2) {
            if (Math.abs(du) <= 2) continue;
            if (zoneAt(padU + du, padV) == Zone.PAD_IN) {
                out.add(new Placement(padU + du, 1, padV, flowers[Math.floorMod(du / 2, 3)]));
            }
        }
        // 四隅の照明
        for (int su = -1; su <= 1; su += 2) {
            for (int sv = -1; sv <= 1; sv += 2) {
                addLampPost(out, padU + su * (padH + PAD_OUT + 3), padV + sv * (PAD_OUT + 2), 3);
            }
        }
    }

    /** 見えない光源の高さ (地面から) と間隔 */
    public static final int LIGHT_Y = 3;
    public static final int LIGHT_PITCH = 4;

    /**
     * 夜のレース用: コースの上に見えない光源を格子状に置く。
     * 当たり判定のないブロックなので、馬や人はそのまま通り抜けられる。
     */
    private void addTrackLighting(List<Placement> out) {
        for (int u = minU; u <= maxU; u++) {
            if (Math.floorMod(u, LIGHT_PITCH) != 0) continue;
            for (int v = minV; v <= maxV; v++) {
                if (Math.floorMod(v, LIGHT_PITCH) != 0) continue;
                Zone z = zoneAt(u, v);
                if (z == Zone.TURF || z == Zone.DIRT) out.add(new Placement(u, LIGHT_Y, v, B.LIGHT));
            }
        }
    }

    private void addLampPost(List<Placement> out, int u, int v, int height) {
        for (int y = 1; y <= height; y++) out.add(new Placement(u, y, v, B.IRON_BARS));
        out.add(new Placement(u, height + 1, v, B.LAMP));
    }

    private void addTrackFurniture(List<Placement> out) {
        // コースへの出入口 (柵のゲート2枚分)
        int ug = uf - dir * (SW - 3);
        for (int R : new int[]{Rc, Rb}) {
            out.add(new Placement(ug, 1, R, B.FENCE_GATE, 0));
            out.add(new Placement(ug + 1, 1, R, B.FENCE_GATE, 0));
        }
        // ゴール板
        for (int R : new int[]{Rb, Ra}) {
            out.add(new Placement(uf, 1, R, B.FINISH_POST));
            out.add(new Placement(uf, 2, R, B.FINISH_POST));
            out.add(new Placement(uf, 3, R, B.GOAL_BOARD, 0));
        }
        for (int y = 1; y <= 3; y++) out.add(new Placement(uf, y, Rc, B.FINISH_POST));
        // ハロン棒
        addFurlongs(out, turfLocal);
        addFurlongs(out, dirtLocal);
    }

    private void addFurlongs(List<Placement> out, TrackGeometry g) {
        double sf = finishS();
        for (int k = 1; k * 200 < g.lap - 60; k++) {
            double s = sf - 200.0 * k;
            double[] p = g.local(s, -CourseSize.REF_OFFSET);
            int u = (int) Math.round(p[0]);
            int v = (int) Math.round(p[1]);
            int bu = u, bv = v;
            boolean found = zoneAt(u, v) == Zone.RAIL;
            for (int du = -1; du <= 1 && !found; du++) {
                for (int dv = -1; dv <= 1 && !found; dv++) {
                    if (zoneAt(u + du, v + dv) == Zone.RAIL) {
                        bu = u + du;
                        bv = v + dv;
                        found = true;
                    }
                }
            }
            if (!found) continue;
            double[] n0 = g.local(s, 0.0);
            double[] n1 = g.local(s, 1.0);
            float yaw = TrackGeometry.yawOf(n1[0] - n0[0], n1[1] - n0[1]);
            int rot16 = ((int) Math.floor(yaw / 22.5 + 0.5)) & 15;
            out.add(new Placement(bu, 1, bv, B.FURLONG_POLE));
            out.add(new Placement(bu, 2, bv, B.STANDING_SIGN, rot16, new String[]{"", "残り", (200 * k) + "m", ""}));
        }
    }

    private void addLights(List<Placement> out) {
        // 外周の照明
        TrackGeometry outer = new TrackGeometry(0, 0, 0, h, A1 - 1, false);
        for (double s = 0; s < outer.lap - 8; s += 16) {
            double[] p = outer.local(s, 0);
            int u = (int) Math.round(p[0]);
            int v = (int) Math.round(p[1]);
            if (zoneAt(u, v) != Zone.APRON) continue;
            if (v > 0 && Math.abs(u - uf) <= SW + 2) continue;
            addLampPost(out, u, v, 4);
        }
        // 内馬場の照明
        TrackGeometry inner = new TrackGeometry(0, 0, 0, h, Ra - 2, false);
        for (double s = 0; s < inner.lap - 12; s += 24) {
            double[] p = inner.local(s, 0);
            int u = (int) Math.round(p[0]);
            int v = (int) Math.round(p[1]);
            if (zoneAt(u, v) != Zone.INFIELD || groundAt(u, v) != B.GRASS) continue;
            if (Math.abs(u - uf) <= 9 && v > Ra - 10) continue;
            addLampPost(out, u, v, 4);
        }
        // ナイター用の照明塔 (四隅)
        int t = (int) Math.round(0.72 * (A1 + 4));
        for (int su = -1; su <= 1; su += 2) {
            for (int sv = -1; sv <= 1; sv += 2) {
                int u = su * (h + t);
                int v = sv * t;
                if (zoneAt(u, v) != Zone.VERGE) continue;
                for (int y = 1; y <= 14; y++) out.add(new Placement(u, y, v, B.LIGHT_GRAY_CONCRETE));
                for (int du = -1; du <= 1; du++) {
                    for (int dv = -1; dv <= 1; dv++) {
                        out.add(new Placement(u + du, 15, v + dv, B.LAMP));
                    }
                }
                out.add(new Placement(u, 16, v, B.LAMP));
            }
        }
    }

    // ------------------------------------------------------------------ レースで使う位置

    /** ウィナーズサークルの中心 {u, v} */
    public double[] winnerSpot() {
        return new double[]{uf + dir * 8.0, (Rc + 2 + A1 - 2) / 2.0};
    }

    /**
     * スタンド2階デッキ上の位置 {u, y, v} (y は地面ブロックからの相対)。
     * 屋根の柱 (スタンドの端から 16 ブロックごと) が正面に来ないよう、ゴール板にいちばん近い「柱と柱の中間」にする。
     */
    public int[] deckSpot() {
        int su0 = uf - SW;
        int u = Math.min(su0 + 16 * (SW / 16) + 8, uf + SW - 2);
        return new int[]{u, rows + 1, v0 + rows + 2};
    }

    /** 設計図全体の列の数 */
    public int columnCount() {
        return (maxU - minU + 1) * (maxV - minV + 1);
    }
}
