package com.keibacraft.race;

import com.keibacraft.core.CoursePlan;
import com.keibacraft.core.CourseSize;
import com.keibacraft.core.Surface;
import com.keibacraft.core.TrackGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/** 建設済みの競馬場 1 つぶんの情報 (ワールドに保存される) */
public final class Racecourse {
    public final String name;
    public final ResourceKey<Level> dimension;
    /** 中心のブロック座標 (gy は地面ブロックの高さ) */
    public final int cx, gy, cz;
    /** 向き (0〜3、90度ずつ) */
    public final int rot;
    public final CourseSize size;
    /** true = 右回り */
    public final boolean clockwise;
    /** 自動開催 */
    public boolean auto;
    /** これまでのレース数 */
    public int raceCount;
    /** レコードタイム (キー: "T1200" など、値: tick) */
    public final Map<String, Double> records = new HashMap<>();
    public final Map<String, String> recordHolders = new HashMap<>();

    private final int ux, uz, vx, vz;
    private CoursePlan plan;

    public Racecourse(String name, ResourceKey<Level> dimension, int cx, int gy, int cz, int rot, CourseSize size, boolean clockwise) {
        this.name = name;
        this.dimension = dimension;
        this.cx = cx;
        this.gy = gy;
        this.cz = cz;
        this.rot = rot & 3;
        this.size = size;
        this.clockwise = clockwise;
        switch (this.rot) {
            case 0:
                ux = 1; uz = 0; vx = 0; vz = 1;
                break;
            case 1:
                ux = 0; uz = 1; vx = -1; vz = 0;
                break;
            case 2:
                ux = -1; uz = 0; vx = 0; vz = -1;
                break;
            default:
                ux = 0; uz = -1; vx = 1; vz = 0;
                break;
        }
    }

    public CoursePlan plan() {
        if (this.plan == null) {
            this.plan = new CoursePlan(this.size, this.clockwise);
        }
        return this.plan;
    }

    /** レースで使うトラックの計算 */
    public TrackGeometry geometry(Surface surface) {
        return new TrackGeometry(cx + 0.5D, cz + 0.5D, rot, plan().h, plan().refRadius(surface), clockwise);
    }

    /** パドックの周回路 */
    public TrackGeometry paddockGeometry() {
        CoursePlan p = plan();
        double[] c = worldXZ(p.padU, p.padV);
        return new TrackGeometry(c[0], c[1], rot, p.padH, CoursePlan.PAD_REF, false);
    }

    /** ローカル座標 → ブロック座標 */
    public BlockPos toWorld(int u, int y, int v) {
        return new BlockPos(cx + u * ux + v * vx, gy + y, cz + u * uz + v * vz);
    }

    /** ローカル座標 (ブロック中心) → ワールドの {x, z} */
    public double[] worldXZ(double u, double v) {
        return new double[]{cx + 0.5D + u * ux + v * vx, cz + 0.5D + u * uz + v * vz};
    }

    /** ワールド座標 → ローカル座標 {u, v} */
    public double[] localUV(double x, double z) {
        double px = x - (cx + 0.5D);
        double pz = z - (cz + 0.5D);
        return new double[]{px * ux + pz * uz, px * vx + pz * vz};
    }

    /** ローカルの向き (0=+v 1=-u 2=-v 3=+u) → ワールドの方角 */
    public Direction worldFacing(int localFacing) {
        return Direction.from2DDataValue((localFacing + rot) & 3);
    }

    /** ローカルの16方位 → ワールドの16方位 */
    public int worldRot16(int localRot16) {
        return (localRot16 + 4 * rot) & 15;
    }

    /** 馬が立つ高さ */
    public double groundTopY() {
        return gy + 1.0D;
    }

    public double distanceSqTo(double x, double z) {
        double dx = x - (cx + 0.5D);
        double dz = z - (cz + 0.5D);
        return dx * dx + dz * dz;
    }

    /** 敷地の中 (margin ぶん広げて) にいるか */
    public boolean contains(double x, double z, double margin) {
        double[] uv = localUV(x, z);
        CoursePlan p = plan();
        return uv[0] >= p.minU - margin && uv[0] <= p.maxU + margin && uv[1] >= p.minV - margin && uv[1] <= p.maxV + margin;
    }

    /** 敷地を覆うチャンクの範囲 {minX, minZ, maxX, maxZ} */
    public int[] chunkBounds() {
        CoursePlan p = plan();
        int[][] corners = {{p.minU, p.minV}, {p.minU, p.maxV}, {p.maxU, p.minV}, {p.maxU, p.maxV}};
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] c : corners) {
            BlockPos pos = toWorld(c[0], 0, c[1]);
            minX = Math.min(minX, pos.getX() >> 4);
            maxX = Math.max(maxX, pos.getX() >> 4);
            minZ = Math.min(minZ, pos.getZ() >> 4);
            maxZ = Math.max(maxZ, pos.getZ() >> 4);
        }
        return new int[]{minX, minZ, maxX, maxZ};
    }

    public static String recordKey(Surface surface, int distance) {
        return (surface == Surface.TURF ? "T" : "D") + distance;
    }

    public String directionLabel() {
        return clockwise ? "右回り" : "左回り";
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        tag.putString("Dim", dimension.location().toString());
        tag.putInt("X", cx);
        tag.putInt("Y", gy);
        tag.putInt("Z", cz);
        tag.putInt("Rot", rot);
        tag.putString("Size", size.id);
        tag.putBoolean("Clockwise", clockwise);
        tag.putBoolean("Auto", auto);
        tag.putInt("RaceCount", raceCount);
        CompoundTag rec = new CompoundTag();
        for (Map.Entry<String, Double> e : records.entrySet()) {
            rec.putDouble(e.getKey(), e.getValue());
        }
        tag.put("Records", rec);
        CompoundTag holders = new CompoundTag();
        for (Map.Entry<String, String> e : recordHolders.entrySet()) {
            holders.putString(e.getKey(), e.getValue());
        }
        tag.put("RecordHolders", holders);
        return tag;
    }

    public static Racecourse load(CompoundTag tag) {
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(tag.getString("Dim")));
        Racecourse c = new Racecourse(tag.getString("Name"), dim, tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"),
                tag.getInt("Rot"), CourseSize.byId(tag.getString("Size")), tag.getBoolean("Clockwise"));
        c.auto = tag.getBoolean("Auto");
        c.raceCount = tag.getInt("RaceCount");
        CompoundTag rec = tag.getCompound("Records");
        for (String key : rec.getAllKeys()) {
            c.records.put(key, rec.getDouble(key));
        }
        CompoundTag holders = tag.getCompound("RecordHolders");
        for (String key : holders.getAllKeys()) {
            c.recordHolders.put(key, holders.getString(key));
        }
        return c;
    }
}
