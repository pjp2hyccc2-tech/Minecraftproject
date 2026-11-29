package com.keibacraft.entity;

import com.keibacraft.race.RaceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;

/**
 * 発馬機 (スターティングゲート) の1頭ぶんの枠。
 * レースのたびにスタート地点へ置かれ、スタート後しばらくして片付けられる。
 */
public class StartingGateEntity extends Entity {
    private static final EntityDataAccessor<Boolean> DATA_OPEN = SynchedEntityData.defineId(StartingGateEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_NUMBER = SynchedEntityData.defineId(StartingGateEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FRAME = SynchedEntityData.defineId(StartingGateEntity.class, EntityDataSerializers.INT);

    /** 扉の開き具合 (クライアントのアニメーション用) */
    public float openProgress;
    public float openProgressO;
    private int orphanTicks;

    public StartingGateEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_OPEN, false);
        this.entityData.define(DATA_NUMBER, 0);
        this.entityData.define(DATA_FRAME, 1);
    }

    /** 枠番 (プレートの色) */
    public int getFrame() {
        return this.entityData.get(DATA_FRAME);
    }

    public void setFrame(int frame) {
        this.entityData.set(DATA_FRAME, Math.max(1, Math.min(8, frame)));
    }

    public boolean isOpen() {
        return this.entityData.get(DATA_OPEN);
    }

    public void setOpen(boolean open) {
        this.entityData.set(DATA_OPEN, open);
    }

    public int getNumber() {
        return this.entityData.get(DATA_NUMBER);
    }

    public void setNumber(int number) {
        this.entityData.set(DATA_NUMBER, number);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.openProgressO = this.openProgress;
            float target = this.isOpen() ? 1.0F : 0.0F;
            this.openProgress += (target - this.openProgress) * 0.4F;
            if (Math.abs(target - this.openProgress) < 0.01F) {
                this.openProgress = target;
            }
        } else {
            if (RaceManager.isManaged(this.getUUID())) {
                this.orphanTicks = 0;
            } else if (++this.orphanTicks > 40) {
                this.discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.setOpen(tag.getBoolean("Open"));
        this.setNumber(tag.getInt("Number"));
        this.setFrame(tag.getInt("Frame"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Open", this.isOpen());
        tag.putInt("Number", this.getNumber());
        tag.putInt("Frame", this.getFrame());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(2.0D);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double d = 256.0D * getViewScale();
        return distance < d * d;
    }
}
