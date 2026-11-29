package com.keibacraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** サーバー → クライアント: 出馬表・オッズ・所持金・自分の馬券 */
public final class S2CRaceInfo {
    public static final class EntryInfo {
        public int number;
        public int frame;
        public String name = "";
        public String jockey = "";
        public int coat;
        public int[] stats = new int[0];
        public int condition;
        public int starts, wins, seconds, thirds;
        public int[] last5 = new int[0];
        public boolean playerRidden;
        public boolean playerOwned;
        public boolean out;
    }

    public static final class BetInfo {
        public int type;
        public int[] sel = new int[0];
        public int amount;
        public float odds;
    }

    public int sessionId;
    public String courseName = "";
    public String raceName = "";
    public int distance;
    public int surface;
    public int going;
    public int phase;
    public int ticksLeft;
    public float takeout;
    public int minBet;
    public int maxBet;
    public int betMask;
    public int placeCount;
    public long balance;
    public boolean open;
    public float[] probs = new float[0];
    public final List<EntryInfo> entries = new ArrayList<>();
    public final List<BetInfo> bets = new ArrayList<>();

    public static void encode(S2CRaceInfo m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.sessionId);
        buf.writeUtf(m.courseName);
        buf.writeUtf(m.raceName);
        buf.writeVarInt(m.distance);
        buf.writeByte(m.surface);
        buf.writeByte(m.going);
        buf.writeByte(m.phase);
        buf.writeVarInt(m.ticksLeft);
        buf.writeFloat(m.takeout);
        buf.writeVarInt(m.minBet);
        buf.writeVarInt(m.maxBet);
        buf.writeVarInt(m.betMask);
        buf.writeByte(m.placeCount);
        buf.writeLong(m.balance);
        buf.writeBoolean(m.open);
        buf.writeVarInt(m.probs.length);
        for (float p : m.probs) buf.writeFloat(p);
        buf.writeVarInt(m.entries.size());
        for (EntryInfo e : m.entries) {
            buf.writeByte(e.number);
            buf.writeByte(e.frame);
            buf.writeUtf(e.name);
            buf.writeUtf(e.jockey);
            buf.writeByte(e.coat);
            buf.writeVarIntArray(e.stats);
            buf.writeByte(e.condition);
            buf.writeVarInt(e.starts);
            buf.writeVarInt(e.wins);
            buf.writeVarInt(e.seconds);
            buf.writeVarInt(e.thirds);
            buf.writeVarIntArray(e.last5);
            buf.writeBoolean(e.playerRidden);
            buf.writeBoolean(e.playerOwned);
            buf.writeBoolean(e.out);
        }
        buf.writeVarInt(m.bets.size());
        for (BetInfo b : m.bets) {
            buf.writeByte(b.type);
            buf.writeVarIntArray(b.sel);
            buf.writeVarInt(b.amount);
            buf.writeFloat(b.odds);
        }
    }

    public static S2CRaceInfo decode(FriendlyByteBuf buf) {
        S2CRaceInfo m = new S2CRaceInfo();
        m.sessionId = buf.readVarInt();
        m.courseName = buf.readUtf();
        m.raceName = buf.readUtf();
        m.distance = buf.readVarInt();
        m.surface = buf.readByte();
        m.going = buf.readByte();
        m.phase = buf.readByte();
        m.ticksLeft = buf.readVarInt();
        m.takeout = buf.readFloat();
        m.minBet = buf.readVarInt();
        m.maxBet = buf.readVarInt();
        m.betMask = buf.readVarInt();
        m.placeCount = buf.readByte();
        m.balance = buf.readLong();
        m.open = buf.readBoolean();
        int pn = Math.min(64, buf.readVarInt());
        m.probs = new float[pn];
        for (int i = 0; i < pn; i++) m.probs[i] = buf.readFloat();
        int en = Math.min(64, buf.readVarInt());
        for (int i = 0; i < en; i++) {
            EntryInfo e = new EntryInfo();
            e.number = buf.readByte();
            e.frame = buf.readByte();
            e.name = buf.readUtf();
            e.jockey = buf.readUtf();
            e.coat = buf.readByte();
            e.stats = buf.readVarIntArray(16);
            e.condition = buf.readByte();
            e.starts = buf.readVarInt();
            e.wins = buf.readVarInt();
            e.seconds = buf.readVarInt();
            e.thirds = buf.readVarInt();
            e.last5 = buf.readVarIntArray(8);
            e.playerRidden = buf.readBoolean();
            e.playerOwned = buf.readBoolean();
            e.out = buf.readBoolean();
            m.entries.add(e);
        }
        int bn = Math.min(256, buf.readVarInt());
        for (int i = 0; i < bn; i++) {
            BetInfo b = new BetInfo();
            b.type = buf.readByte();
            b.sel = buf.readVarIntArray(4);
            b.amount = buf.readVarInt();
            b.odds = buf.readFloat();
            m.bets.add(b);
        }
        return m;
    }

    public static void handle(S2CRaceInfo m, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.keibacraft.client.ClientPacketHandler.onRaceInfo(m));
    }
}
