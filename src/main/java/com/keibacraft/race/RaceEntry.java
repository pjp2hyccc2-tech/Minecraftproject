package com.keibacraft.race;

import com.keibacraft.core.CoatColor;
import com.keibacraft.core.HorseStats;
import com.keibacraft.core.PaceAI;
import com.keibacraft.entity.JockeyEntity;
import com.keibacraft.entity.RacehorseEntity;

import javax.annotation.Nullable;
import java.util.UUID;

/** レースに出走する 1 頭ぶんの情報 */
public final class RaceEntry {
    /** 馬番 (枠順抽選のあとに決まる) */
    public int number;
    /** 枠番 */
    public int frame;
    public String name;
    public String jockeyName;
    /** NPC騎手の名前 (プレイヤーが降りた時に戻す) */
    public String npcJockeyName = "";
    public HorseStats stats;
    public CoatColor coat;
    public int condition;
    /** 所属馬なら、その ID */
    @Nullable
    public UUID rosterId;
    /** プレイヤーが自分で連れてきた馬か */
    public boolean playerOwned;
    /** 騎乗するプレイヤー (NPC騎手なら null) */
    @Nullable
    public UUID playerId;
    public boolean playerRidden;
    public int silks;
    public int starts, wins, seconds, thirds;
    public int[] last5 = new int[0];

    @Nullable
    public RacehorseEntity horse;
    @Nullable
    public JockeyEntity jockey;

    // ---- レース中の状態
    public double lastS;
    public double lastD;
    /** 直前の tick で進んだ距離 (コースに沿って) */
    public double lastDelta;
    public double distRun;
    public boolean finished;
    public double finishTime;
    public int position;
    /** 出走取消・競走中止・失格などの理由 (null なら有効) */
    @Nullable
    public String outReason;
    public boolean scratched;
    public int offTicks;
    public boolean wasOff;
    public int riderlessTicks;
    // ---- AI
    public int startDelay;
    public double form;
    public double paceNoise;
    public double dCmd;
    public double coolSpeed;
    public final PaceAI.Decision decision = new PaceAI.Decision();
    // ---- オッズ用
    public double trialTime;

    /** 取消・中止・失格で、もう走っていない */
    public boolean out() {
        return this.outReason != null;
    }

    public String numberedName() {
        return this.number + "番 " + this.name;
    }
}
