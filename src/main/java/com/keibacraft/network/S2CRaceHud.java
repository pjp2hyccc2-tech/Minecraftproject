package com.keibacraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** サーバー → クライアント: レースの進み具合 (順位・残り距離など)。数tickごとに送られる。 */
public final class S2CRaceHud {
    public int sessionId;
    public int phase;
    public int ticksLeft;
    public int raceTicks;
    public int distance;
    /** いまの順位どおりに並べた馬番 */
    public int[] order = new int[0];
    public float leaderRemaining;
    /** 自分が騎乗している馬番 (していなければ 0) */
    public int myNumber;
    public float myRemaining;
    public int myPosition;
    public boolean myOut;

    public static void encode(S2CRaceHud m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.sessionId);
        buf.writeByte(m.phase);
        buf.writeVarInt(m.ticksLeft);
        buf.writeVarInt(m.raceTicks);
        buf.writeVarInt(m.distance);
        buf.writeVarIntArray(m.order);
        buf.writeFloat(m.leaderRemaining);
        buf.writeByte(m.myNumber);
        buf.writeFloat(m.myRemaining);
        buf.writeByte(m.myPosition);
        buf.writeBoolean(m.myOut);
    }

    public static S2CRaceHud decode(FriendlyByteBuf buf) {
        S2CRaceHud m = new S2CRaceHud();
        m.sessionId = buf.readVarInt();
        m.phase = buf.readByte();
        m.ticksLeft = buf.readVarInt();
        m.raceTicks = buf.readVarInt();
        m.distance = buf.readVarInt();
        m.order = buf.readVarIntArray(64);
        m.leaderRemaining = buf.readFloat();
        m.myNumber = buf.readByte();
        m.myRemaining = buf.readFloat();
        m.myPosition = buf.readByte();
        m.myOut = buf.readBoolean();
        return m;
    }

    public static void handle(S2CRaceHud m, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.keibacraft.client.ClientPacketHandler.onRaceHud(m));
    }
}
