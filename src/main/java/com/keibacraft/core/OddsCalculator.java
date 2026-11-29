package com.keibacraft.core;

import java.util.Random;

/**
 * オッズ計算。想定タイムから勝率を求め、組み合わせ馬券は Harville の式で確率を出す。
 * クライアント(購入画面の表示)とサーバー(確定)で同じ計算を使う。
 */
public final class OddsCalculator {
    private OddsCalculator() {
    }

    /** 想定タイムに「当日の出来」と「出遅れ」のばらつきを与えて勝率を見積もる */
    public static double[] winProbabilities(double[] times, double formSigma, double delaySigmaTicks, Random rng, int samples) {
        int n = times.length;
        double[] wins = new double[n];
        for (int k = 0; k < samples; k++) {
            int best = 0;
            double bestT = Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                double form = rng.nextGaussian() * formSigma;
                if (form > 0.03) form = 0.03;
                if (form < -0.03) form = -0.03;
                double t = times[i] / (1.0 + form) + Math.abs(rng.nextGaussian()) * delaySigmaTicks;
                if (t < bestT) {
                    bestT = t;
                    best = i;
                }
            }
            wins[best] += 1.0;
        }
        double[] p = new double[n];
        double total = 0.0;
        for (int i = 0; i < n; i++) {
            p[i] = wins[i] + samples * 0.004;
            total += p[i];
        }
        for (int i = 0; i < n; i++) p[i] /= total;
        return p;
    }

    /** 人気の偏り (オッズが実力どおりにならないようにする) */
    public static double[] distort(double[] p, double noise, Random rng) {
        int n = p.length;
        double[] q = new double[n];
        double total = 0.0;
        for (int i = 0; i < n; i++) {
            q[i] = p[i] * Math.exp(rng.nextGaussian() * noise);
            total += q[i];
        }
        for (int i = 0; i < n; i++) q[i] /= total;
        return q;
    }

    private static double pair(int a, int b, double[] p) {
        return p[a] * p[b] / Math.max(1.0e-9, 1.0 - p[a]);
    }

    private static double triple(int a, int b, int c, double[] p) {
        return p[a] * p[b] / Math.max(1.0e-9, 1.0 - p[a]) * p[c] / Math.max(1.0e-9, 1.0 - p[a] - p[b]);
    }

    /** i が k 着以内に入る確率 */
    public static double topK(int i, double[] p, int k) {
        int n = p.length;
        double sum = p[i];
        if (k >= 2) {
            for (int a = 0; a < n; a++) {
                if (a != i) sum += pair(a, i, p);
            }
        }
        if (k >= 3) {
            for (int a = 0; a < n; a++) {
                if (a == i) continue;
                for (int b = 0; b < n; b++) {
                    if (b == i || b == a) continue;
                    sum += triple(a, b, i, p);
                }
            }
        }
        return Math.min(1.0, sum);
    }

    private static double wide(int i, int j, double[] p) {
        int n = p.length;
        if (n == 2) return 1.0;
        double sum = 0.0;
        for (int k = 0; k < n; k++) {
            if (k == i || k == j) continue;
            sum += triple(i, j, k, p) + triple(i, k, j, p) + triple(j, i, k, p)
                    + triple(j, k, i, p) + triple(k, i, j, p) + triple(k, j, i, p);
        }
        return Math.min(1.0, sum);
    }

    /**
     * 的中確率。
     *
     * @param sel 0始まりの出走番号 (馬番-1)
     */
    public static double probability(BetType type, int[] sel, double[] p, int placeCount) {
        switch (type) {
            case WIN:
                return p[sel[0]];
            case PLACE:
                return topK(sel[0], p, placeCount);
            case QUINELLA:
                return pair(sel[0], sel[1], p) + pair(sel[1], sel[0], p);
            case EXACTA:
                return pair(sel[0], sel[1], p);
            case WIDE:
                return wide(sel[0], sel[1], p);
            case TRIO: {
                int a = sel[0], b = sel[1], c = sel[2];
                return triple(a, b, c, p) + triple(a, c, b, p) + triple(b, a, c, p)
                        + triple(b, c, a, p) + triple(c, a, b, p) + triple(c, b, a, p);
            }
            default:
                return triple(sel[0], sel[1], sel[2], p);
        }
    }

    /** 確率と控除率からオッズ (0.1刻み、下限1.1倍) */
    public static double odds(double prob, double takeout) {
        if (prob <= 0.0) return 9999.9;
        double o = Math.floor((1.0 - takeout) / prob * 10.0 + 1.0e-9) / 10.0;
        if (o < 1.1) o = 1.1;
        if (o > 9999.9) o = 9999.9;
        return o;
    }

    /** 馬番(1始まり)の選択からオッズを求める便利メソッド */
    public static double oddsFor(BetType type, int[] numbers, double[] p, int placeCount, double takeout) {
        int[] idx = new int[numbers.length];
        for (int i = 0; i < numbers.length; i++) idx[i] = numbers[i] - 1;
        return odds(probability(type, idx, p, placeCount), takeout);
    }
}
