package com.keibacraft.network;

import com.keibacraft.KeibaCraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** サーバーとクライアントの通信 (マルチプレイ用) */
public final class Network {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            KeibaCraft.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Network() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(S2CRaceInfo.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CRaceInfo::encode)
                .decoder(S2CRaceInfo::decode)
                .consumerMainThread(S2CRaceInfo::handle)
                .add();
        CHANNEL.messageBuilder(S2CRaceHud.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CRaceHud::encode)
                .decoder(S2CRaceHud::decode)
                .consumerMainThread(S2CRaceHud::handle)
                .add();
        CHANNEL.messageBuilder(C2SPlaceBet.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SPlaceBet::encode)
                .decoder(C2SPlaceBet::decode)
                .consumerMainThread(C2SPlaceBet::handle)
                .add();
        CHANNEL.messageBuilder(C2SRaceAction.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRaceAction::encode)
                .decoder(C2SRaceAction::decode)
                .consumerMainThread(C2SRaceAction::handle)
                .add();
    }

    public static void sendTo(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }
}
