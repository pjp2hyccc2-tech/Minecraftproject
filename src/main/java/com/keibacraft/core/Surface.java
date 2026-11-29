package com.keibacraft.core;

/** 馬場の種類 */
public enum Surface {
    TURF("芝"), DIRT("ダート");

    public final String label;

    Surface(String label) {
        this.label = label;
    }

    public String shortLabel() {
        return this == TURF ? "芝" : "ダ";
    }

    public static Surface byId(int id) {
        return id == 1 ? DIRT : TURF;
    }
}
