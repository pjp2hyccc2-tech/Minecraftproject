package com.keibacraft.client.screen;

import com.keibacraft.client.ClientRaceState;
import com.keibacraft.core.BetType;
import com.keibacraft.core.CoatColor;
import com.keibacraft.core.Going;
import com.keibacraft.core.HorseStats;
import com.keibacraft.core.OddsCalculator;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.core.Surface;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.network.C2SPlaceBet;
import com.keibacraft.network.C2SRaceAction;
import com.keibacraft.network.Network;
import com.keibacraft.network.S2CRaceInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 出馬表と馬券購入の画面 */
public class BettingScreen extends Screen {
    private static final int W = 400;
    private static final int H = 226;
    private static final int ROW_H = 9;
    private static final int TABLE_Y = 31;
    /** 出馬表の左端から、単勝・複勝の欄の右端までの幅 */
    private static final int ODDS_WIN_RIGHT = 222;
    private static final int ODDS_PLACE_RIGHT = 250;
    private static final String[] PHASE_LABEL = {"出走受付中", "馬券発売中", "ゲートイン (発売締切)", "レース中", "確定", "終了"};

    private int left;
    private int top;
    private BetType type = BetType.WIN;
    private final List<Integer> selection = new ArrayList<>();
    private final List<Button> typeButtons = new ArrayList<>();
    private EditBox amountBox;
    private Button buyButton;
    private Button rideButton;
    private int amount = 100;

    public BettingScreen() {
        super(Component.literal("出馬表・馬券"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        this.typeButtons.clear();
        int px = this.left + 262;
        BetType[] types = BetType.values();
        for (int i = 0; i < types.length; i++) {
            final BetType t = types[i];
            Button b = Button.builder(Component.literal(t.label), btn -> {
                this.type = t;
                this.selection.clear();
            }).bounds(px + (i % 4) * 33, this.top + 28 + (i / 4) * 16, 32, 15).build();
            this.typeButtons.add(b);
            this.addRenderableWidget(b);
        }
        this.addRenderableWidget(Button.builder(Component.literal("選び直す"), btn -> this.selection.clear())
                .bounds(px + 82, this.top + 82, 50, 14).build());
        this.amountBox = new EditBox(this.font, px + 30, this.top + 101, 70, 14, Component.literal("金額"));
        this.amountBox.setMaxLength(8);
        this.amountBox.setFilter(s -> s.matches("\\d*"));
        this.amountBox.setValue(Integer.toString(this.amount));
        this.amountBox.setResponder(s -> {
            try {
                this.amount = s.isEmpty() ? 0 : Integer.parseInt(s);
            } catch (NumberFormatException e) {
                this.amount = 0;
            }
        });
        this.addRenderableWidget(this.amountBox);
        this.addRenderableWidget(Button.builder(Component.literal("+100"), btn -> this.addAmount(100)).bounds(px, this.top + 118, 32, 15).build());
        this.addRenderableWidget(Button.builder(Component.literal("+1000"), btn -> this.addAmount(1000)).bounds(px + 33, this.top + 118, 32, 15).build());
        this.addRenderableWidget(Button.builder(Component.literal("+1万"), btn -> this.addAmount(10000)).bounds(px + 66, this.top + 118, 32, 15).build());
        this.addRenderableWidget(Button.builder(Component.literal("0"), btn -> this.setAmount(0)).bounds(px + 99, this.top + 118, 32, 15).build());
        this.buyButton = Button.builder(Component.literal("購入する"), btn -> this.buy()).bounds(px, this.top + 136, 132, 18).build();
        this.addRenderableWidget(this.buyButton);
        this.rideButton = Button.builder(Component.literal("選んだ馬に騎乗する"), btn -> this.ride()).bounds(this.left + 6, this.top + H - 20, 110, 16).build();
        this.addRenderableWidget(this.rideButton);
        this.addRenderableWidget(Button.builder(Component.literal("閉じる"), btn -> this.onClose()).bounds(this.left + W - 56, this.top + H - 20, 50, 16).build());
    }

    private void setAmount(int value) {
        this.amount = Math.max(0, Math.min(99999999, value));
        this.amountBox.setValue(Integer.toString(this.amount));
    }

    private void addAmount(int delta) {
        long v = (long) this.amount + delta;
        this.setAmount((int) Math.min(99999999L, v));
    }

    private int[] selectedNumbers() {
        int[] sel = new int[this.selection.size()];
        for (int i = 0; i < sel.length; i++) sel[i] = this.selection.get(i);
        if (!this.type.ordered) Arrays.sort(sel);
        return sel;
    }

    private boolean typeOnSale(S2CRaceInfo info, BetType t) {
        return (info.betMask & (1 << t.ordinal())) != 0;
    }

    private double currentOdds(S2CRaceInfo info) {
        if (this.selection.size() != this.type.picks || info.probs.length == 0) return 0.0D;
        int[] sel = this.selectedNumbers();
        double[] p = new double[info.probs.length];
        for (int i = 0; i < p.length; i++) p[i] = info.probs[i];
        for (int s : sel) {
            if (s < 1 || s > p.length) return 0.0D;
        }
        return OddsCalculator.oddsFor(this.type, sel, p, info.placeCount, info.takeout);
    }

    private void buy() {
        S2CRaceInfo info = ClientRaceState.info();
        if (info == null || this.selection.size() != this.type.picks || this.amount <= 0) return;
        Network.sendToServer(new C2SPlaceBet(info.sessionId, this.type.ordinal(), this.selectedNumbers(), this.amount));
    }

    private void ride() {
        S2CRaceInfo info = ClientRaceState.info();
        if (info == null || this.selection.isEmpty()) return;
        Network.sendToServer(new C2SRaceAction(C2SRaceAction.RIDE, info.sessionId, this.selection.get(0)));
        this.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        this.amountBox.tick();
        S2CRaceInfo info = ClientRaceState.info();
        int phase = ClientRaceState.phase();
        boolean selling = info != null && phase == 1;
        for (int i = 0; i < this.typeButtons.size(); i++) {
            BetType t = BetType.values()[i];
            this.typeButtons.get(i).active = info != null && this.typeOnSale(info, t) && t != this.type;
        }
        this.buyButton.active = selling && this.typeOnSale(info, this.type) && this.selection.size() == this.type.picks
                && this.amount >= info.minBet && this.amount <= info.maxBet && this.amount <= info.balance;
        boolean canRide = false;
        if (selling && !this.selection.isEmpty()) {
            S2CRaceInfo.EntryInfo e = ClientRaceState.entry(this.selection.get(0));
            canRide = e != null && !e.out && !e.playerRidden && !e.playerOwned;
        }
        this.rideButton.active = canRide;
    }

    private int rowAt(double mouseX, double mouseY, S2CRaceInfo info) {
        int x0 = this.left + 4;
        int y0 = this.top + TABLE_Y;
        if (mouseX < x0 || mouseX >= this.left + 258 || mouseY < y0) return -1;
        int row = (int) ((mouseY - y0) / ROW_H);
        return row >= 0 && row < info.entries.size() ? row : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        S2CRaceInfo info = ClientRaceState.info();
        if (info != null && button == 0) {
            int row = this.rowAt(mouseX, mouseY, info);
            if (row >= 0) {
                S2CRaceInfo.EntryInfo e = info.entries.get(row);
                if (!e.out) {
                    Integer n = e.number;
                    if (this.selection.contains(n)) {
                        this.selection.remove(n);
                    } else {
                        if (this.selection.size() >= this.type.picks) this.selection.clear();
                        this.selection.add(n);
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static String conditionMark(int c) {
        return RacehorseEntity.conditionLabel(c).substring(0, 1);
    }

    private static int conditionColor(int c) {
        if (c >= 2) return 0xFF5555;
        if (c == 1) return 0xFFAA55;
        if (c == 0) return 0xFFFFFF;
        if (c == -1) return 0x99BBFF;
        return 0x5599FF;
    }

    private static String recent(int[] last5) {
        StringBuilder sb = new StringBuilder();
        for (int v : last5) {
            if (v <= 0) continue;
            if (sb.length() > 0) sb.append('-');
            sb.append(v >= 99 ? "中" : Integer.toString(v));
        }
        return sb.length() == 0 ? "初出走" : sb.toString();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        int x = this.left;
        int y = this.top;
        g.fill(x - 2, y - 2, x + W + 2, y + H + 2, 0xFF1B3A1F);
        g.fill(x, y, x + W, y + H, 0xF0101812);
        g.fill(x, y + 14, x + W, y + 15, 0xFF3C7A44);
        S2CRaceInfo info = ClientRaceState.info();
        if (info == null) {
            g.drawCenteredString(this.font, "開催中のレースの情報がありません", x + W / 2, y + 100, 0xFFFFFF);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        int phase = Math.max(0, Math.min(5, ClientRaceState.phase()));
        String title = info.courseName + " " + info.raceName + "  " + Surface.byId(info.surface).label + info.distance + "m  馬場:" + Going.byId(info.going).label;
        g.drawString(this.font, title, x + 6, y + 4, 0xFFD700);
        String state = PHASE_LABEL[phase] + (phase <= 2 ? "  あと " + RaceUtil.formatCountdown(ClientRaceState.ticksLeft()) : "");
        g.drawString(this.font, state, x + W - 6 - this.font.width(state), y + 4, phase == 1 ? 0x55FF55 : 0xFFFF55);

        // ---- 出馬表
        int tx = x + 6;
        int hy = y + 20;
        g.drawString(this.font, "枠 番 馬名", tx, hy, 0x99CC99);
        g.drawString(this.font, "騎手", tx + 104, hy, 0x99CC99);
        g.drawString(this.font, "脚質", tx + 158, hy, 0x99CC99);
        g.drawString(this.font, "調", tx + 184, hy, 0x99CC99);
        // 単勝・複勝の欄は右ぞろえ (けた数の多いオッズが隣の欄にくっつかないように)
        g.drawString(this.font, "単勝", tx + ODDS_WIN_RIGHT - this.font.width("単勝"), hy, 0x99CC99);
        g.drawString(this.font, "複勝", tx + ODDS_PLACE_RIGHT - this.font.width("複勝"), hy, 0x99CC99);
        double[] p = new double[info.probs.length];
        for (int i = 0; i < p.length; i++) p[i] = info.probs[i];
        int hover = this.rowAt(mouseX, mouseY, info);
        for (int i = 0; i < info.entries.size(); i++) {
            S2CRaceInfo.EntryInfo e = info.entries.get(i);
            int ry = y + TABLE_Y + i * ROW_H;
            int pick = this.selection.indexOf(e.number);
            if (pick >= 0) g.fill(x + 4, ry - 1, x + 258, ry + ROW_H - 1, 0x8055AA55);
            else if (i == hover) g.fill(x + 4, ry - 1, x + 258, ry + ROW_H - 1, 0x40FFFFFF);
            int frame = Math.max(1, Math.min(8, e.frame));
            g.fill(tx, ry - 1, tx + 9, ry + 8, 0xFF000000 | RaceUtil.frameColor(frame));
            g.drawString(this.font, Integer.toString(frame), tx + 2, ry, RaceUtil.frameTextColor(frame), false);
            int textColor = e.out ? 0x777777 : (e.playerRidden ? 0x55FFFF : 0xFFFFFF);
            String num = Integer.toString(e.number);
            g.drawString(this.font, num, tx + 20 - this.font.width(num), ry, textColor);
            g.drawString(this.font, this.font.plainSubstrByWidth(e.name, 80), tx + 24, ry, textColor);
            g.drawString(this.font, this.font.plainSubstrByWidth(e.jockey, 52), tx + 104, ry, e.playerRidden ? 0x55FFFF : 0xBBBBBB);
            HorseStats st = HorseStats.fromArray(e.stats);
            g.drawString(this.font, st.style.label, tx + 158, ry, 0xDDDDDD);
            g.drawString(this.font, conditionMark(e.condition), tx + 185, ry, conditionColor(e.condition));
            // 2 頭以上を選ぶ馬券で選んだ馬は、複勝の欄に「○」や着順を出す
            boolean marked = pick >= 0 && this.type.picks > 1;
            if (e.out) {
                g.drawString(this.font, "取消", tx + ODDS_WIN_RIGHT - this.font.width("取消"), ry, 0xFF5555);
            } else if (p.length >= e.number && e.number >= 1) {
                double win = OddsCalculator.oddsFor(BetType.WIN, new int[]{e.number}, p, info.placeCount, info.takeout);
                String winText = RaceUtil.oddsShort(win);
                g.drawString(this.font, winText, tx + ODDS_WIN_RIGHT - this.font.width(winText), ry, win < 5.0D ? 0xFF7777 : (win < 10.0D ? 0xFFDD77 : 0xFFFFFF));
                if (!marked && this.typeOnSale(info, BetType.PLACE)) {
                    double place = OddsCalculator.oddsFor(BetType.PLACE, new int[]{e.number}, p, info.placeCount, info.takeout);
                    String placeText = RaceUtil.oddsShort(place);
                    g.drawString(this.font, placeText, tx + ODDS_PLACE_RIGHT - this.font.width(placeText), ry, 0xCCCCCC);
                }
            }
            if (marked) {
                String mark = this.type.ordered ? (pick + 1) + "着" : "○";
                g.drawString(this.font, mark, tx + ODDS_PLACE_RIGHT - this.font.width(mark), ry, 0xFFFF55);
            }
        }
        if (info.entries.isEmpty()) {
            g.drawString(this.font, "出走馬はまだ決まっていません", tx, y + TABLE_Y + 4, 0xAAAAAA);
        }

        // ---- 馬券パネル
        int px = x + 262;
        g.fill(px - 3, y + 16, px - 2, y + H - 24, 0xFF3C7A44);
        g.drawString(this.font, "所持金 " + RaceUtil.money(info.balance) + "円", px, y + 18, 0xFFFFFF);
        String pickText;
        if (this.selection.isEmpty()) {
            pickText = this.type.label + ": 馬をクリック (" + this.type.picks + "頭)";
        } else {
            pickText = this.type.describe(this.selection.size() == this.type.picks ? this.selectedNumbers() : this.toArray(this.selection));
            if (this.selection.size() < this.type.picks) pickText += " …あと" + (this.type.picks - this.selection.size()) + "頭";
        }
        g.drawString(this.font, pickText, px, y + 62, 0xFFFF55);
        double odds = this.currentOdds(info);
        if (odds > 0.0D) {
            g.drawString(this.font, "オッズ " + RaceUtil.oddsText(odds) + "倍", px, y + 72, 0xFFFFFF);
            g.drawString(this.font, "的中で " + RaceUtil.money(Math.round(this.amount * odds)) + "円", px, y + 85, 0x55FF55);
        } else if (!this.typeOnSale(info, this.type)) {
            g.drawString(this.font, "この馬券は発売していません", px, y + 72, 0xFF7777);
        }
        g.drawString(this.font, "金額", px, y + 104, 0xFFFFFF);
        g.drawString(this.font, "円", px + 104, y + 104, 0xFFFFFF);
        if (phase != 1) {
            g.drawString(this.font, phase == 0 ? "発売開始をお待ちください" : "発売は締め切りました", px, y + 158, 0xFF7777);
        } else if (this.amount > info.balance) {
            g.drawString(this.font, "所持金が足りません", px, y + 158, 0xFF7777);
        } else if (this.amount > 0 && this.amount < info.minBet) {
            g.drawString(this.font, "最低 " + RaceUtil.money(info.minBet) + "円 から", px, y + 158, 0xFF7777);
        }
        long total = 0L;
        for (S2CRaceInfo.BetInfo b : info.bets) total += b.amount;
        g.drawString(this.font, "購入済み " + info.bets.size() + "点 計" + RaceUtil.money(total) + "円", px, y + 168, 0x99CC99);
        int shown = Math.min(3, info.bets.size());
        for (int i = 0; i < shown; i++) {
            S2CRaceInfo.BetInfo b = info.bets.get(info.bets.size() - 1 - i);
            String line = BetType.byId(b.type).describe(b.sel) + " " + RaceUtil.money(b.amount) + "円 " + RaceUtil.oddsText(b.odds) + "倍";
            g.drawString(this.font, this.font.plainSubstrByWidth(line, 132), px, y + 178 + i * 9, 0xDDDDDD);
        }

        super.render(g, mouseX, mouseY, partialTick);

        // ---- 馬の詳細 (マウスを乗せた行)
        if (hover >= 0) {
            S2CRaceInfo.EntryInfo e = info.entries.get(hover);
            HorseStats st = HorseStats.fromArray(e.stats);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(e.number + "番 " + e.name).withStyle(ChatFormatting.GOLD));
            tip.add(Component.literal(st.sexLabel() + st.age + "歳  " + CoatColor.byId(e.coat).label + "  騎手: " + e.jockey));
            tip.add(Component.literal("スピード " + HorseStats.grade(st.speed) + "  スタミナ " + HorseStats.grade(st.stamina) + "  パワー " + HorseStats.grade(st.power)).withStyle(ChatFormatting.AQUA));
            tip.add(Component.literal("根性 " + HorseStats.grade(st.guts) + "  賢さ " + HorseStats.grade(st.wisdom) + "  距離 " + st.distanceLabel()).withStyle(ChatFormatting.AQUA));
            tip.add(Component.literal("芝 " + HorseStats.APT[st.turfApt] + " / ダート " + HorseStats.APT[st.dirtApt] + "  脚質 " + st.style.label));
            tip.add(Component.literal("調子 " + RacehorseEntity.conditionLabel(e.condition)));
            int others = Math.max(0, e.starts - e.wins - e.seconds - e.thirds);
            tip.add(Component.literal("戦績 " + e.starts + "戦" + e.wins + "勝 [" + e.wins + "-" + e.seconds + "-" + e.thirds + "-" + others + "]  近走 " + recent(e.last5)).withStyle(ChatFormatting.GRAY));
            if (e.playerRidden) tip.add(Component.literal("プレイヤーが騎乗").withStyle(ChatFormatting.AQUA));
            g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
        }
    }

    private int[] toArray(List<Integer> list) {
        int[] a = new int[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        return a;
    }
}
