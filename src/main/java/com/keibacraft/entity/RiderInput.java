package com.keibacraft.entity;

import java.util.function.BooleanSupplier;

/**
 * 騎乗中のキー入力の受け渡し口。
 * クライアントの初期化時に実際のキー判定が差し込まれる (サーバーでは常に false)。
 */
public final class RiderInput {
    /** 「抑える」キーが押されているか */
    public static BooleanSupplier holdKey = () -> false;

    private RiderInput() {
    }
}
