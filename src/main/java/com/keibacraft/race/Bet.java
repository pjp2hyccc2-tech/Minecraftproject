package com.keibacraft.race;

import com.keibacraft.core.BetType;

/** 購入済みの馬券 1 点 */
public final class Bet {
    public final BetType type;
    /** 馬番 */
    public final int[] sel;
    public final int amount;
    /** 購入時のオッズ (確定オッズ) */
    public final double odds;

    public Bet(BetType type, int[] sel, int amount, double odds) {
        this.type = type;
        this.sel = sel;
        this.amount = amount;
        this.odds = odds;
    }

    public boolean includes(int number) {
        for (int s : sel) {
            if (s == number) return true;
        }
        return false;
    }
}
