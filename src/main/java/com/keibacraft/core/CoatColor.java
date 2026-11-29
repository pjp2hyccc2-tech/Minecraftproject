package com.keibacraft.core;

/** 毛色 (JRAの8毛色) */
public enum CoatColor {
    KAGE("鹿毛", "kage", 30),
    KUROKAGE("黒鹿毛", "kurokage", 18),
    AOKAGE("青鹿毛", "aokage", 9),
    AOGE("青毛", "aoge", 4),
    KURIGE("栗毛", "kurige", 22),
    TOCHIKURIGE("栃栗毛", "tochikurige", 6),
    ASHIGE("芦毛", "ashige", 9),
    SHIROGE("白毛", "shiroge", 2);

    public final String label;
    public final String textureName;
    public final int weight;

    CoatColor(String label, String textureName, int weight) {
        this.label = label;
        this.textureName = textureName;
        this.weight = weight;
    }

    public static CoatColor byId(int id) {
        CoatColor[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, id))];
    }

    public static CoatColor random(java.util.Random rng) {
        int total = 0;
        for (CoatColor c : values()) total += c.weight;
        int r = rng.nextInt(total);
        for (CoatColor c : values()) {
            r -= c.weight;
            if (r < 0) return c;
        }
        return KAGE;
    }
}
