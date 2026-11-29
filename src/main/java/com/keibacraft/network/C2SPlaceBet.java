package com.keibacraft.network;

import com.keibacraft.core.BetType;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.RaceSession;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー: 馬券を買う */
public final class C2SPlaceBet {
    public int sessionId;
    public int type;
    public int[] sel = new int[0];
    public int amount;

    public C2SPlaceBet() {
    }

    public C2SPlaceBet(int sessionId, int type, int[] sel, int amount) {
        this.sessionId = sessionId;
        this.type = type;
        this.sel = sel;
        this.amount = amount;
    }

    public static void encode(C2SPlaceBet m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.sessionId);
        buf.writeByte(m.type);
        buf.writeVarIntArray(m.sel);
        buf.writeVarInt(m.amount);
    }

    public static C2SPlaceBet decode(FriendlyByteBuf buf) {
        C2SPlaceBet m = new C2SPlaceBet();
        m.sessionId = buf.readVarInt();
        m.type = buf.readByte();
        m.sel = buf.readVarIntArray(4);
        m.amount = buf.readVarInt();
        return m;
    }

    public static void handle(C2SPlaceBet m, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        RaceSession s = RaceManager.sessionById(m.sessionId);
        if (s == null) {
            RaceManager.message(player, "そのレースはもう終了しています", ChatFormatting.RED);
            return;
        }
        if (m.type < 0 || m.type >= BetType.values().length) return;
        String err = s.placeBet(player, BetType.byId(m.type), m.sel, m.amount);
        if (err != null) {
            RaceManager.message(player, err, ChatFormatting.RED);
            s.sendInfo(player, false);
        }
    }
}
