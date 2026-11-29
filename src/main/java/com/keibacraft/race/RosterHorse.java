package com.keibacraft.race;

import com.keibacraft.core.CoatColor;
import com.keibacraft.core.HorseNames;
import com.keibacraft.core.HorseStats;
import com.keibacraft.entity.JockeyEntity;
import com.keibacraft.entity.RacehorseEntity;
import net.minecraft.nbt.CompoundTag;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** 所属馬 (NPCの競走馬)。成績が残り、レースのたびに出走してくる。 */
public final class RosterHorse {
    public UUID id;
    public String name;
    public HorseStats stats;
    public CoatColor coat;
    public int marking;
    public String jockey;
    /** 勝負服 (柄・色をまとめた値) */
    public int silks;
    public int starts, wins, seconds, thirds;
    public long earnings;
    /** 近5走の着順 (新しい順、0 は記録なし) */
    public final int[] last5 = new int[5];

    public static RosterHorse random(Random rng, int quality, Set<String> usedNames) {
        RosterHorse h = new RosterHorse();
        h.id = UUID.randomUUID();
        h.name = HorseNames.generate(rng, usedNames);
        usedNames.add(h.name);
        h.stats = HorseStats.random(rng, quality);
        h.coat = CoatColor.random(rng);
        h.marking = rng.nextInt(RacehorseEntity.MARKING_COUNT);
        h.jockey = HorseNames.jockey(rng);
        int base = rng.nextInt(JockeyEntity.SILK_COLORS.length);
        int pat = rng.nextInt(JockeyEntity.SILK_COLORS.length);
        if (pat == base) pat = (pat + 1 + rng.nextInt(JockeyEntity.SILK_COLORS.length - 1)) % JockeyEntity.SILK_COLORS.length;
        h.silks = rng.nextInt(JockeyEntity.PATTERN_COUNT) | (base << 4) | (pat << 8);
        return h;
    }

    public void record(int position, long prize) {
        starts++;
        if (position == 1) wins++;
        else if (position == 2) seconds++;
        else if (position == 3) thirds++;
        earnings += prize;
        System.arraycopy(last5, 0, last5, 1, 4);
        last5[0] = Math.max(0, Math.min(99, position));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putIntArray("Stats", stats.toArray());
        tag.putInt("Coat", coat.ordinal());
        tag.putInt("Marking", marking);
        tag.putString("Jockey", jockey);
        tag.putInt("Silks", silks);
        tag.putInt("Starts", starts);
        tag.putInt("Wins", wins);
        tag.putInt("Seconds", seconds);
        tag.putInt("Thirds", thirds);
        tag.putLong("Earnings", earnings);
        tag.putIntArray("Last5", last5);
        return tag;
    }

    public static RosterHorse load(CompoundTag tag) {
        RosterHorse h = new RosterHorse();
        h.id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
        h.name = tag.getString("Name");
        h.stats = HorseStats.fromArray(tag.getIntArray("Stats"));
        h.coat = CoatColor.byId(tag.getInt("Coat"));
        h.marking = tag.getInt("Marking");
        h.jockey = tag.getString("Jockey");
        h.silks = tag.getInt("Silks");
        h.starts = tag.getInt("Starts");
        h.wins = tag.getInt("Wins");
        h.seconds = tag.getInt("Seconds");
        h.thirds = tag.getInt("Thirds");
        h.earnings = tag.getLong("Earnings");
        int[] l = tag.getIntArray("Last5");
        for (int i = 0; i < 5 && i < l.length; i++) h.last5[i] = l[i];
        return h;
    }
}
