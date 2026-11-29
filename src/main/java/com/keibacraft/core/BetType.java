package com.keibacraft.core;

/** 馬券の種類 */
public enum BetType {
    WIN("単勝", 1, false, 2),
    PLACE("複勝", 1, false, 5),
    QUINELLA("馬連", 2, false, 3),
    EXACTA("馬単", 2, true, 3),
    WIDE("ワイド", 2, false, 4),
    TRIO("3連複", 3, false, 4),
    TRIFECTA("3連単", 3, true, 4);

    public final String label;
    /** 選ぶ頭数 */
    public final int picks;
    /** 着順どおりに当てる必要があるか */
    public final boolean ordered;
    /** 発売に必要な出走頭数 */
    public final int minRunners;

    BetType(String label, int picks, boolean ordered, int minRunners) {
        this.label = label;
        this.picks = picks;
        this.ordered = ordered;
        this.minRunners = minRunners;
    }

    public boolean available(int runners) {
        return runners >= minRunners;
    }

    /** 成立に必要な完走頭数 (足りなければ返還) */
    public int neededFinishers() {
        switch (this) {
            case WIN:
            case PLACE:
                return 1;
            case QUINELLA:
            case EXACTA:
            case WIDE:
                return 2;
            default:
                return 3;
        }
    }

    /** 複勝の対象になる着順の数 (8頭以上で3着まで、7頭以下で2着まで) */
    public static int placeCount(int runners) {
        return runners >= 8 ? 3 : 2;
    }

    public static BetType byId(int id) {
        BetType[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, id))];
    }

    /**
     * 的中判定。
     *
     * @param sel   買った馬番
     * @param order 確定した着順 (馬番、1着から)
     */
    public boolean isHit(int[] sel, int[] order, int placeCount) {
        if (sel == null || sel.length != picks || order.length < neededFinishers()) return false;
        switch (this) {
            case WIN:
                return order[0] == sel[0];
            case PLACE:
                return indexOf(order, sel[0]) >= 0 && indexOf(order, sel[0]) < placeCount;
            case QUINELLA:
                return (order[0] == sel[0] && order[1] == sel[1]) || (order[0] == sel[1] && order[1] == sel[0]);
            case EXACTA:
                return order[0] == sel[0] && order[1] == sel[1];
            case WIDE: {
                int a = indexOf(order, sel[0]);
                int b = indexOf(order, sel[1]);
                return a >= 0 && a < 3 && b >= 0 && b < 3;
            }
            case TRIO: {
                for (int s : sel) {
                    int i = indexOf(order, s);
                    if (i < 0 || i >= 3) return false;
                }
                return true;
            }
            default:
                return order[0] == sel[0] && order[1] == sel[1] && order[2] == sel[2];
        }
    }

    /** 選択が有効か (頭数・重複・範囲) */
    public boolean validSelection(int[] sel, int runners) {
        if (sel == null || sel.length != picks) return false;
        for (int i = 0; i < sel.length; i++) {
            if (sel[i] < 1 || sel[i] > runners) return false;
            for (int j = 0; j < i; j++) {
                if (sel[i] == sel[j]) return false;
            }
        }
        return true;
    }

    private static int indexOf(int[] arr, int value) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == value) return i;
        }
        return -1;
    }

    /** 表示用: "馬単 3→7" / "馬連 3-7" */
    public String describe(int[] sel) {
        StringBuilder sb = new StringBuilder(label).append(' ');
        for (int i = 0; i < sel.length; i++) {
            if (i > 0) sb.append(ordered ? "→" : "-");
            sb.append(sel[i]);
        }
        return sb.toString();
    }
}
