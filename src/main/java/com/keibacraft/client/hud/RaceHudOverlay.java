package com.keibacraft.client.hud;

import com.keibacraft.client.ClientRaceState;
import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.Going;
import com.keibacraft.core.RaceDynamics;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.core.Surface;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.network.S2CRaceHud;
import com.keibacraft.network.S2CRaceInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** 画面表示: 騎乗中のスタミナ・速度と、レースの進行・順位表 */
public final class RaceHudOverlay implements IGuiOverlay {
    public static final RaceHudOverlay INSTANCE = new RaceHudOverlay();
    private static final String[] PHASE_LABEL = {"出走受付中", "馬券発売中", "ゲートイン", "レース中", "確定", "終了"};

    private double speedSmooth;

    private RaceHudOverlay() {
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null) return;
        boolean enabled;
        try {
            enabled = KeibaConfig.CLIENT.hudEnabled.get();
        } catch (RuntimeException e) {
            enabled = true;
        }
        if (!enabled) return;
        Font font = mc.font;
        if (mc.player.getVehicle() instanceof RacehorseEntity horse) {
            this.renderRider(g, font, horse, width, height);
        } else {
            this.speedSmooth = 0.0D;
        }
        if (mc.screen == null) {
            this.renderRace(g, font, width);
        }
    }

    private void renderRider(GuiGraphics g, Font font, RacehorseEntity horse, int width, int height) {
        int barW = 182;
        int x = width / 2 - barW / 2;
        int y = height - 72;
        float stamina = horse.getStamina();
        // スタミナバー
        g.fill(x - 1, y - 1, x + barW + 1, y + 6, 0xA0000000);
        int color = stamina > 0.4F ? 0xFF4CD964 : (stamina > RaceDynamics.FATIGUE_START ? 0xFFFFCC00 : 0xFFFF3B30);
        g.fill(x, y, x + Math.round(barW * stamina), y + 5, color);
        // バテ始めの目印
        int mark = x + Math.round(barW * (float) RaceDynamics.FATIGUE_START);
        g.fill(mark, y, mark + 1, y + 5, 0xFFFFFFFF);
        // 速度
        double dx = horse.getX() - horse.xo;
        double dz = horse.getZ() - horse.zo;
        double bpt = Math.sqrt(dx * dx + dz * dz);
        this.speedSmooth += (bpt - this.speedSmooth) * 0.15D;
        boolean kmh;
        try {
            kmh = KeibaConfig.CLIENT.speedInKmh.get();
        } catch (RuntimeException e) {
            kmh = true;
        }
        double ms = this.speedSmooth * 20.0D;
        String speed = kmh ? Math.round(ms * 3.6D) + " km/h" : (Math.round(ms * 10.0D) / 10.0D) + " m/s";
        g.drawString(font, "スタミナ", x, y - 10, 0xFFFFFF);
        g.drawString(font, speed, x + barW - font.width(speed), y - 10, 0xFFFFFF);
        // 強さ
        String effort;
        int effortColor;
        int state = horse.getRaceState();
        if (state == RacehorseEntity.STATE_GATED) {
            effort = "ゲート内";
            effortColor = 0xFFCC00;
        } else if (horse.isWhipActive()) {
            effort = "ムチ!";
            effortColor = 0xFF5555;
        } else if (horse.getClientEffort() == RaceDynamics.EFFORT_PUSH) {
            effort = "追う";
            effortColor = 0xFFAA00;
        } else if (horse.getClientEffort() == RaceDynamics.EFFORT_HOLD) {
            effort = "抑える";
            effortColor = 0x55FFFF;
        } else {
            effort = "馬なり";
            effortColor = 0xAAFFAA;
        }
        g.drawString(font, effort, width / 2 - font.width(effort) / 2, y - 10, effortColor);
        // レース中の順位と残り距離
        S2CRaceHud hud = ClientRaceState.hud();
        if (hud != null && hud.myNumber > 0 && hud.phase == 3 && !hud.myOut) {
            String text = hud.myPosition + "位 / " + hud.order.length + "頭   残り " + Math.round(hud.myRemaining) + "m";
            int tw = font.width(text);
            g.fill(width / 2 - tw / 2 - 4, y - 26, width / 2 + tw / 2 + 4, y - 14, 0xA0000000);
            g.drawString(font, text, width / 2 - tw / 2, y - 24, hud.myPosition == 1 ? 0xFFD700 : 0xFFFFFF);
        }
    }

    private void renderRace(GuiGraphics g, Font font, int width) {
        S2CRaceHud hud = ClientRaceState.hud();
        S2CRaceInfo info = ClientRaceState.info();
        if (hud == null) return;
        boolean ranking;
        boolean right;
        int rows;
        try {
            ranking = KeibaConfig.CLIENT.hudRanking.get();
            right = KeibaConfig.CLIENT.hudOnRight.get();
            rows = KeibaConfig.CLIENT.hudRankingRows.get();
        } catch (RuntimeException e) {
            ranking = true;
            right = false;
            rows = 6;
        }
        boolean sameRace = info != null && info.sessionId == hud.sessionId;
        String title = sameRace ? info.courseName + " " + info.raceName : "競馬";
        String cond = sameRace ? Surface.byId(info.surface).label + hud.distance + "m  馬場:" + Going.byId(info.going).label : hud.distance + "m";
        String state = PHASE_LABEL[Math.max(0, Math.min(5, hud.phase))];
        if (hud.phase == 3) {
            state += "  " + RaceUtil.formatTime(ClientRaceState.raceTicks()) + "  先頭 残り" + Math.round(hud.leaderRemaining) + "m";
        } else if (hud.phase <= 2) {
            state += "  あと " + RaceUtil.formatCountdown(ClientRaceState.ticksLeft());
        }
        boolean showOrder = ranking && (hud.phase == 3 || hud.phase == 4) && hud.order.length > 0;
        int count = showOrder ? Math.min(rows, hud.order.length) : 0;
        int w = Math.max(Math.max(font.width(title), font.width(cond)), font.width(state)) + 8;
        if (showOrder) w = Math.max(w, 120);
        int h = 34 + count * 10 + (count > 0 ? 2 : 0);
        int x = right ? width - w - 4 : 4;
        int y = 4;
        g.fill(x, y, x + w, y + h, 0x90000000);
        g.drawString(font, title, x + 4, y + 3, 0xFFD700);
        g.drawString(font, cond, x + 4, y + 13, 0xFFFFFF);
        g.drawString(font, state, x + 4, y + 23, hud.phase == 3 ? 0x55FFFF : 0xFFFF55);
        for (int i = 0; i < count; i++) {
            int number = hud.order[i];
            S2CRaceInfo.EntryInfo e = sameRace ? ClientRaceState.entry(number) : null;
            int ry = y + 35 + i * 10;
            int frame = e != null ? e.frame : 1;
            boolean mine = number == hud.myNumber;
            if (mine) g.fill(x + 1, ry - 1, x + w - 1, ry + 9, 0x60FFFFFF);
            g.drawString(font, (i + 1) + "", x + 4, ry, 0xAAAAAA);
            g.fill(x + 17, ry - 1, x + 30, ry + 8, 0xFF000000 | RaceUtil.frameColor(frame));
            String num = Integer.toString(number);
            g.drawString(font, num, x + 24 - font.width(num) / 2, ry, RaceUtil.frameTextColor(frame), false);
            String name = e != null ? e.name : "";
            if (e != null && e.out) name += " ×";
            g.drawString(font, name, x + 34, ry, mine ? 0xFFFF55 : 0xFFFFFF);
        }
    }
}
