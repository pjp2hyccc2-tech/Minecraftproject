package com.keibacraft.data;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.race.Racecourse;
import com.keibacraft.race.RosterHorse;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** ワールドに保存するデータ: 競馬場・所持金・所属馬 */
public class KeibaSavedData extends SavedData {
    private static final String NAME = "keibacraft";

    private final Map<String, Racecourse> courses = new LinkedHashMap<>();
    private final Map<UUID, Long> wallets = new HashMap<>();
    private final List<RosterHorse> roster = new ArrayList<>();

    public static KeibaSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(KeibaSavedData::load, KeibaSavedData::new, NAME);
    }

    public static KeibaSavedData load(CompoundTag tag) {
        KeibaSavedData data = new KeibaSavedData();
        ListTag courseList = tag.getList("Courses", Tag.TAG_COMPOUND);
        for (int i = 0; i < courseList.size(); i++) {
            Racecourse c = Racecourse.load(courseList.getCompound(i));
            data.courses.put(c.name, c);
        }
        ListTag walletList = tag.getList("Wallets", Tag.TAG_COMPOUND);
        for (int i = 0; i < walletList.size(); i++) {
            CompoundTag w = walletList.getCompound(i);
            if (w.hasUUID("Id")) {
                data.wallets.put(w.getUUID("Id"), w.getLong("Balance"));
            }
        }
        ListTag rosterList = tag.getList("Roster", Tag.TAG_COMPOUND);
        for (int i = 0; i < rosterList.size(); i++) {
            data.roster.add(RosterHorse.load(rosterList.getCompound(i)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag courseList = new ListTag();
        for (Racecourse c : courses.values()) {
            courseList.add(c.save());
        }
        tag.put("Courses", courseList);
        ListTag walletList = new ListTag();
        for (Map.Entry<UUID, Long> e : wallets.entrySet()) {
            CompoundTag w = new CompoundTag();
            w.putUUID("Id", e.getKey());
            w.putLong("Balance", e.getValue());
            walletList.add(w);
        }
        tag.put("Wallets", walletList);
        ListTag rosterList = new ListTag();
        for (RosterHorse h : roster) {
            rosterList.add(h.save());
        }
        tag.put("Roster", rosterList);
        return tag;
    }

    // ------------------------------------------------------------------ 競馬場

    public Collection<Racecourse> courses() {
        return courses.values();
    }

    public Racecourse course(String name) {
        return courses.get(name);
    }

    public void addCourse(Racecourse course) {
        courses.put(course.name, course);
        setDirty();
    }

    public boolean removeCourse(String name) {
        boolean removed = courses.remove(name) != null;
        if (removed) setDirty();
        return removed;
    }

    // ------------------------------------------------------------------ 所持金

    public long getBalance(UUID player) {
        Long v = wallets.get(player);
        if (v == null) {
            v = (long) KeibaConfig.SERVER.startingBalance.get();
            wallets.put(player, v);
            setDirty();
        }
        return v;
    }

    public void setBalance(UUID player, long value) {
        wallets.put(player, Math.max(0L, value));
        setDirty();
    }

    public void addBalance(UUID player, long delta) {
        setBalance(player, getBalance(player) + delta);
    }

    // ------------------------------------------------------------------ 所属馬

    public List<RosterHorse> roster() {
        return roster;
    }

    public RosterHorse rosterHorse(UUID id) {
        for (RosterHorse h : roster) {
            if (h.id.equals(id)) return h;
        }
        return null;
    }

    /** 所属馬が足りなければ作る (能力は下級〜一流まで満遍なく) */
    public void ensureRoster(int size, Random rng) {
        if (roster.size() >= size) return;
        Set<String> used = new HashSet<>();
        for (RosterHorse h : roster) used.add(h.name);
        while (roster.size() < size) {
            int quality = 38 + rng.nextInt(45);
            roster.add(RosterHorse.random(rng, quality, used));
        }
        setDirty();
    }
}
