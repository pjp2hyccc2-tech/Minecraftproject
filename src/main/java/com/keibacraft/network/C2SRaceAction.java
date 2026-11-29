package com.keibacraft.network;

import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.RaceSession;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー: ムチ・騎乗依頼などの操作 */
public final class C2SRaceAction {
    public static final int WHIP = 0;
    public static final int RIDE = 1;
    public static final int LEAVE = 2;
    public static final int REFRESH = 3;
    public static final int OPEN = 4;

    public int action;
    public int sessionId;
    public int arg;

    public C2SRaceAction() {
    }

    public C2SRaceAction(int action, int sessionId, int arg) {
        this.action = action;
        this.sessionId = sessionId;
        this.arg = arg;
    }

    public static void encode(C2SRaceAction m, FriendlyByteBuf buf) {
        buf.writeByte(m.action);
        buf.writeVarInt(m.sessionId);
        buf.writeVarInt(m.arg);
    }

    public static C2SRaceAction decode(FriendlyByteBuf buf) {
        C2SRaceAction m = new C2SRaceAction();
        m.action = buf.readByte();
        m.sessionId = buf.readVarInt();
        m.arg = buf.readVarInt();
        return m;
    }

    public static void handle(C2SRaceAction m, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;
        if (m.action == WHIP) {
            if (player.getVehicle() instanceof RacehorseEntity horse && horse.getControllingPassenger() == player) {
                horse.tryWhip();
            }
            return;
        }
        if (m.action == OPEN) {
            RaceManager.openBettingFor(player);
            return;
        }
        RaceSession s = RaceManager.sessionById(m.sessionId);
        if (s == null) {
            RaceManager.message(player, "そのレースはもう終了しています", ChatFormatting.RED);
            return;
        }
        String err = null;
        if (m.action == RIDE) {
            err = s.rideRequest(player, m.arg);
        } else if (m.action == LEAVE) {
            err = s.leave(player);
        } else if (m.action == REFRESH) {
            s.sendInfo(player, false);
        }
        if (err != null) {
            RaceManager.message(player, err, ChatFormatting.RED);
        }
    }
}
