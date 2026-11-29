package com.keibacraft.core;

/**
 * 走りの調整値。サーバー設定 (keibacraft-server.toml) から作られる。
 * Minecraft に依存しない純粋な Java クラス。
 */
public final class Tuning {
    /** 全体の速度倍率 */
    public double speedScale = 1.0;
    /** スタミナ量の倍率 (大きいほどバテにくい) */
    public double staminaScale = 1.0;
    /** 加速の倍率 */
    public double accelScale = 1.0;
    /** 抑える時の速度割合 */
    public double holdFraction = 0.72;
    /** 馬なりの速度割合 */
    public double cruiseFraction = 0.86;
    /** 追う時の速度割合 */
    public double pushFraction = 1.0;
    /** ムチによる上乗せ */
    public double whipBoost = 0.06;
    /** ムチの効果時間 (tick) */
    public int whipDuration = 60;
    /** ムチ1回のスタミナ消費 (0..1) */
    public double whipCost = 0.02;
    /** バテた時の速度割合 (根性で上乗せ) */
    public double exhaustedFraction = 0.70;
    /** レースごとの出来のばらつき (標準偏差) */
    public double formSigma = 0.012;
    /** AI騎手の腕 (0..1) */
    public double aiSkill = 1.0;
    /** スリップストリームでのスタミナ節約率 */
    public double draftSaving = 0.04;
    /** カーブで外を回る距離ロスを補う割合 (0 = 補わない, 1 = 完全に補う) */
    public double wideCompensation = 1.0;
}
