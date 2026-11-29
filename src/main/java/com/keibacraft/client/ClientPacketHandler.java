package com.keibacraft.client;

import com.keibacraft.client.screen.BettingScreen;
import com.keibacraft.network.S2CRaceHud;
import com.keibacraft.network.S2CRaceInfo;
import net.minecraft.client.Minecraft;

/** サーバーから届いた通信の処理 (クライアント専用) */
public final class ClientPacketHandler {
    private ClientPacketHandler() {
    }

    public static void onRaceInfo(S2CRaceInfo m) {
        ClientRaceState.setInfo(m);
        if (m.open) {
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof BettingScreen)) {
                mc.setScreen(new BettingScreen());
            }
        }
    }

    public static void onRaceHud(S2CRaceHud m) {
        ClientRaceState.setHud(m);
    }
}
