package com.keibacraft.client;

import com.keibacraft.network.S2CRaceHud;
import com.keibacraft.network.S2CRaceInfo;

import javax.annotation.Nullable;

/** クライアントが覚えている、近くのレースの情報 */
public final class ClientRaceState {
    @Nullable
    private static S2CRaceInfo info;
    @Nullable
    private static S2CRaceHud hud;
    private static int ticks;
    private static int hudTick;
    private static int infoTick;

    private ClientRaceState() {
    }

    public static void tick() {
        ticks++;
        // しばらく更新が来なければ、レースから離れたとみなして消す
        if (hud != null && ticks - hudTick > 60) {
            hud = null;
        }
    }

    public static void clear() {
        info = null;
        hud = null;
    }

    public static void setInfo(S2CRaceInfo m) {
        info = m;
        infoTick = ticks;
    }

    public static void setHud(S2CRaceHud m) {
        if (m.phase == 5) {
            // 終了
            if (hud != null && hud.sessionId == m.sessionId) hud = null;
            if (info != null && info.sessionId == m.sessionId) info = null;
            return;
        }
        hud = m;
        hudTick = ticks;
    }

    @Nullable
    public static S2CRaceInfo info() {
        return info;
    }

    @Nullable
    public static S2CRaceHud hud() {
        return hud;
    }

    /** いまの段階 (HUDの方が新しければそちら) */
    public static int phase() {
        if (hud != null && info != null && hud.sessionId == info.sessionId) return hud.phase;
        return info != null ? info.phase : -1;
    }

    /** いまの段階の残り時間 (tick) */
    public static int ticksLeft() {
        if (hud != null && (info == null || hud.sessionId == info.sessionId)) {
            return Math.max(0, hud.ticksLeft - (ticks - hudTick));
        }
        if (info != null) return Math.max(0, info.ticksLeft - (ticks - infoTick));
        return 0;
    }

    /** レース中の経過 tick */
    public static int raceTicks() {
        if (hud == null) return 0;
        return hud.phase == 3 ? hud.raceTicks + (ticks - hudTick) : hud.raceTicks;
    }

    @Nullable
    public static S2CRaceInfo.EntryInfo entry(int number) {
        if (info == null) return null;
        for (S2CRaceInfo.EntryInfo e : info.entries) {
            if (e.number == number) return e;
        }
        return null;
    }
}
