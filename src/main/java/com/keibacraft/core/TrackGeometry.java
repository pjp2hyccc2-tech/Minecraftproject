package com.keibacraft.core;

/**
 * トラック(長円形)の計算。2本の直線と2つの半円でできたコースの
 * 「コース上の距離 s」と「内ラチからの横位置 d」を、ワールド座標と相互変換する。
 *
 * ローカル座標: u = 直線の方向, v = 直線に垂直 (v>0 がスタンド側)。
 * 左回り(反時計回り)ではホームストレッチを +u 方向に走る。右回りはその鏡像。
 */
public final class TrackGeometry {
    public final double cx, cz;
    public final int rot;
    /** 直線の半分の長さ */
    public final double h;
    /** 基準線の半径 (s はこの線に沿って測る) */
    public final double r;
    public final boolean clockwise;
    /** 1周の長さ */
    public final double lap;
    private final double ux, uz, vx, vz;

    public TrackGeometry(double cx, double cz, int rot, double h, double r, boolean clockwise) {
        this.cx = cx;
        this.cz = cz;
        this.rot = rot & 3;
        this.h = h;
        this.r = r;
        this.clockwise = clockwise;
        this.lap = 4.0 * h + 2.0 * Math.PI * r;
        switch (this.rot) {
            case 0:
                ux = 1; uz = 0; vx = 0; vz = 1;
                break;
            case 1:
                ux = 0; uz = 1; vx = -1; vz = 0;
                break;
            case 2:
                ux = -1; uz = 0; vx = 0; vz = -1;
                break;
            default:
                ux = 0; uz = -1; vx = 1; vz = 0;
                break;
        }
    }

    public double wrap(double s) {
        s %= lap;
        return s < 0 ? s + lap : s;
    }

    /** from から to への最短の差 (-lap/2 〜 lap/2) */
    public double delta(double from, double to) {
        double d = (to - from) % lap;
        if (d > lap / 2.0) d -= lap;
        if (d < -lap / 2.0) d += lap;
        return d;
    }

    /** s がカーブ (半円の部分) にあるか */
    public boolean isCurve(double s) {
        s = wrap(s);
        double a = 2.0 * h;
        double b = a + Math.PI * r;
        double c = b + 2.0 * h;
        return (s >= a && s < b) || s >= c;
    }

    /** ローカル座標 {u, v} */
    public double[] local(double s, double d) {
        s = wrap(s);
        double rr = r + d;
        double a = 2.0 * h;
        double b = a + Math.PI * r;
        double c = b + 2.0 * h;
        double u, v;
        if (s < a) {
            u = -h + s;
            v = rr;
        } else if (s < b) {
            double phi = (s - a) / r;
            u = h + rr * Math.sin(phi);
            v = rr * Math.cos(phi);
        } else if (s < c) {
            u = h - (s - b);
            v = -rr;
        } else {
            double phi = (s - c) / r;
            u = -h - rr * Math.sin(phi);
            v = -rr * Math.cos(phi);
        }
        if (clockwise) u = -u;
        return new double[]{u, v};
    }

    /** ワールド座標 {x, z} */
    public double[] world(double s, double d) {
        double[] l = local(s, d);
        return new double[]{cx + l[0] * ux + l[1] * vx, cz + l[0] * uz + l[1] * vz};
    }

    /** ローカル座標 → ワールド座標 {x, z} */
    public double[] localToWorld(double u, double v) {
        return new double[]{cx + u * ux + v * vx, cz + u * uz + v * vz};
    }

    /** 進行方向 (ワールドの単位ベクトル {dx, dz}) */
    public double[] tangent(double s) {
        s = wrap(s);
        double a = 2.0 * h;
        double b = a + Math.PI * r;
        double c = b + 2.0 * h;
        double tu, tv;
        if (s < a) {
            tu = 1;
            tv = 0;
        } else if (s < b) {
            double phi = (s - a) / r;
            tu = Math.cos(phi);
            tv = -Math.sin(phi);
        } else if (s < c) {
            tu = -1;
            tv = 0;
        } else {
            double phi = (s - c) / r;
            tu = -Math.cos(phi);
            tv = Math.sin(phi);
        }
        if (clockwise) tu = -tu;
        return new double[]{tu * ux + tv * vx, tu * uz + tv * vz};
    }

    /** 進行方向の向き (Minecraft の yaw、度) */
    public float yawAt(double s) {
        double[] t = tangent(s);
        return yawOf(t[0], t[1]);
    }

    /** ベクトル → Minecraft の yaw (0=南, 90=西) */
    public static float yawOf(double dx, double dz) {
        return (float) (Math.atan2(-dx, dz) * 180.0 / Math.PI);
    }

    /** ワールド座標 → {s, d} */
    public double[] project(double x, double z) {
        double px = x - cx, pz = z - cz;
        double u = px * ux + pz * uz;
        double v = px * vx + pz * vz;
        return projectLocal(u, v);
    }

    /** ローカル座標 → {s, d} */
    public double[] projectLocal(double u, double v) {
        if (clockwise) u = -u;
        double s, d;
        if (u > h) {
            double du = u - h;
            double rad = Math.sqrt(du * du + v * v);
            double phi = Math.atan2(du, v);
            s = 2.0 * h + phi * r;
            d = rad - r;
        } else if (u < -h) {
            double du = -h - u;
            double rad = Math.sqrt(du * du + v * v);
            double phi = Math.atan2(du, -v);
            s = 4.0 * h + Math.PI * r + phi * r;
            d = rad - r;
        } else if (v >= 0) {
            s = u + h;
            d = v - r;
        } else {
            s = 2.0 * h + Math.PI * r + (h - u);
            d = -v - r;
        }
        return new double[]{s, d};
    }
}
