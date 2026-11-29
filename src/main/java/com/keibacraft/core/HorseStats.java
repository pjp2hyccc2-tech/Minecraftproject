package com.keibacraft.core;

import java.util.Random;

/** 競走馬の能力。Minecraft に依存しない。 */
public final class HorseStats {
    public int speed = 50;
    public int stamina = 50;
    public int power = 50;
    public int guts = 50;
    public int wisdom = 50;
    /** 適性 0=A(得意) .. 4=E(苦手) */
    public int turfApt = 1;
    public int dirtApt = 2;
    public RunningStyle style = RunningStyle.SENKO;
    public boolean female = false;
    public int age = 3;

    public static final String[] APT = {"A", "B", "C", "D", "E"};

    public HorseStats copy() {
        return fromArray(toArray());
    }

    public int[] toArray() {
        return new int[]{speed, stamina, power, guts, wisdom, turfApt, dirtApt, style.ordinal(), female ? 1 : 0, age};
    }

    public static HorseStats fromArray(int[] a) {
        HorseStats s = new HorseStats();
        if (a == null || a.length < 8) return s;
        s.speed = clampStat(a[0]);
        s.stamina = clampStat(a[1]);
        s.power = clampStat(a[2]);
        s.guts = clampStat(a[3]);
        s.wisdom = clampStat(a[4]);
        s.turfApt = Math.max(0, Math.min(4, a[5]));
        s.dirtApt = Math.max(0, Math.min(4, a[6]));
        s.style = RunningStyle.byId(a[7]);
        if (a.length > 8) s.female = a[8] != 0;
        if (a.length > 9) s.age = Math.max(2, Math.min(12, a[9]));
        return s;
    }

    private static int clampStat(int v) {
        return Math.max(1, Math.min(100, v));
    }

    public static String grade(int v) {
        if (v >= 90) return "S";
        if (v >= 80) return "A";
        if (v >= 70) return "B";
        if (v >= 60) return "C";
        if (v >= 50) return "D";
        if (v >= 40) return "E";
        if (v >= 30) return "F";
        return "G";
    }

    public int overall() {
        return (int) Math.round(speed * 0.34 + stamina * 0.22 + power * 0.18 + guts * 0.14 + wisdom * 0.12);
    }

    public String distanceLabel() {
        if (stamina < 38) return "短距離";
        if (stamina < 55) return "マイル";
        if (stamina < 72) return "中距離";
        return "長距離";
    }

    public String sexLabel() {
        return female ? "牝" : "牡";
    }

    public String aptLabel(Surface sf) {
        return APT[sf == Surface.TURF ? turfApt : dirtApt];
    }

    /** quality: 平均的な能力値 (30〜88 くらい) */
    public static HorseStats random(Random rng, int quality) {
        HorseStats s = new HorseStats();
        int type = rng.nextInt(10); // 0-2 スプリンター, 3-4 ステイヤー, それ以外バランス
        int spdAdj = 0, staAdj = 0, pwrAdj = 0;
        if (type <= 2) {
            spdAdj = 7;
            staAdj = -13;
            pwrAdj = 4;
        } else if (type <= 4) {
            spdAdj = -4;
            staAdj = 14;
            pwrAdj = -2;
        }
        s.speed = clampStat((int) Math.round(quality + spdAdj + rng.nextGaussian() * 8.0));
        s.stamina = clampStat((int) Math.round(quality + staAdj + rng.nextGaussian() * 10.0));
        s.power = clampStat((int) Math.round(quality + pwrAdj + rng.nextGaussian() * 10.0));
        s.guts = clampStat((int) Math.round(quality + rng.nextGaussian() * 12.0));
        s.wisdom = clampStat((int) Math.round(quality + rng.nextGaussian() * 12.0));
        if (s.speed < 15) s.speed = 15;
        if (s.stamina < 15) s.stamina = 15;
        // 適性: 芝馬7割 / ダート馬3割
        if (rng.nextInt(10) < 7) {
            s.turfApt = rng.nextInt(10) < 6 ? 0 : 1;
            s.dirtApt = 1 + rng.nextInt(4);
        } else {
            s.dirtApt = rng.nextInt(10) < 6 ? 0 : 1;
            s.turfApt = 1 + rng.nextInt(4);
        }
        int st = rng.nextInt(100);
        if (st < 18) s.style = RunningStyle.NIGE;
        else if (st < 52) s.style = RunningStyle.SENKO;
        else if (st < 84) s.style = RunningStyle.SASHI;
        else s.style = RunningStyle.OIKOMI;
        s.female = rng.nextInt(100) < 35;
        s.age = 2 + rng.nextInt(5);
        return s;
    }
}
