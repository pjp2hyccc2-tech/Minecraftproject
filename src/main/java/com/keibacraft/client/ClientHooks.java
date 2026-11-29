package com.keibacraft.client;

import com.keibacraft.KeibaCraft;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.network.C2SRaceAction;
import com.keibacraft.network.Network;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** クライアント専用: キー操作 */
@Mod.EventBusSubscriber(modid = KeibaCraft.MODID, value = Dist.CLIENT)
public final class ClientHooks {
    public static final String CATEGORY = "key.categories.keibacraft";
    // 初期設定のキーは、バニラ (X = クリエイティブのホットバー読み込み) や
    // 影MOD の Oculus / Iris (R = シェーダーの再読み込み、K、O) と重ならないものにしてある。
    /** 抑える (スタミナ温存) */
    public static final KeyMapping KEY_HOLD = new KeyMapping("key.keibacraft.hold", GLFW.GLFW_KEY_G, CATEGORY);
    /** ムチ */
    public static final KeyMapping KEY_WHIP = new KeyMapping("key.keibacraft.whip", GLFW.GLFW_KEY_V, CATEGORY);
    /** 出馬表・馬券購入画面 */
    public static final KeyMapping KEY_PROGRAM = new KeyMapping("key.keibacraft.program", GLFW.GLFW_KEY_B, CATEGORY);

    private ClientHooks() {
    }

    public static boolean isHoldKeyDown() {
        return KEY_HOLD.isDown();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientRaceState.tick();
        if (mc.player == null) return;
        while (KEY_WHIP.consumeClick()) {
            if (mc.player.getVehicle() instanceof RacehorseEntity) {
                Network.sendToServer(new C2SRaceAction(C2SRaceAction.WHIP, 0, 0));
            }
        }
        while (KEY_PROGRAM.consumeClick()) {
            if (mc.screen == null) {
                Network.sendToServer(new C2SRaceAction(C2SRaceAction.OPEN, 0, 0));
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientRaceState.clear();
    }
}
