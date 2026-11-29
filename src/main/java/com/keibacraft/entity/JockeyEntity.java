package com.keibacraft.entity;

import com.keibacraft.race.RaceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * NPC の騎手。AI が走らせる競走馬に乗っているだけの存在で、
 * 帽子の色 (枠色) と勝負服のデザインを持つ。
 */
public class JockeyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DATA_FRAME = SynchedEntityData.defineId(JockeyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SILKS = SynchedEntityData.defineId(JockeyEntity.class, EntityDataSerializers.INT);

    /** 勝負服の柄の数 */
    public static final int PATTERN_COUNT = 6;
    /** 勝負服に使う色 */
    public static final int[] SILK_COLORS = {
            0xE23A2E, 0x2F6FDE, 0xF2D024, 0x2FA84F, 0xF28A1E, 0xF58CB6, 0x8A4FD0, 0x2B2B2B,
            0xFFFFFF, 0x38C6D9, 0x7A4A21, 0x9ACD32
    };

    private int orphanTicks;

    public JockeyEntity(EntityType<? extends JockeyEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setInvulnerable(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_FRAME, 1);
        this.entityData.define(DATA_SILKS, 0);
    }

    @Override
    protected void registerGoals() {
        // 何もしない (馬に乗っているだけ)
    }

    public int getFrame() {
        return this.entityData.get(DATA_FRAME);
    }

    public void setFrame(int frame) {
        this.entityData.set(DATA_FRAME, Math.max(1, Math.min(8, frame)));
    }

    /** 勝負服: 柄 | 地色<<4 | 柄の色<<8 */
    public int getSilks() {
        return this.entityData.get(DATA_SILKS);
    }

    public void setSilks(int pattern, int baseColor, int patternColor) {
        this.entityData.set(DATA_SILKS, (pattern & 15) | ((baseColor & 15) << 4) | ((patternColor & 15) << 8));
    }

    public int getSilkPattern() {
        return (this.getSilks() & 15) % PATTERN_COUNT;
    }

    public int getSilkBaseColor() {
        return SILK_COLORS[((this.getSilks() >> 4) & 15) % SILK_COLORS.length];
    }

    public int getSilkPatternColor() {
        return SILK_COLORS[((this.getSilks() >> 8) & 15) % SILK_COLORS.length];
    }

    /** レース中 (前傾姿勢にする) */
    public boolean isRacingPose() {
        return this.getVehicle() instanceof RacehorseEntity horse && horse.getRaceState() == RacehorseEntity.STATE_RACING;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            if (RaceManager.isManaged(this.getUUID()) && this.isPassenger()) {
                this.orphanTicks = 0;
            } else if (++this.orphanTicks > 40) {
                this.discard();
            }
        }
    }

    @Override
    public double getMyRidingOffset() {
        return -0.35D;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double d = 256.0D * getViewScale();
        return distance < d * d;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("KeibaFrame", this.getFrame());
        tag.putInt("KeibaSilks", this.getSilks());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setFrame(tag.getInt("KeibaFrame"));
        this.entityData.set(DATA_SILKS, tag.getInt("KeibaSilks"));
    }
}
