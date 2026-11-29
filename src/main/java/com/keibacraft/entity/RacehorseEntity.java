package com.keibacraft.entity;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.CoatColor;
import com.keibacraft.core.Going;
import com.keibacraft.core.HorseNames;
import com.keibacraft.core.HorseStats;
import com.keibacraft.core.RaceDynamics;
import com.keibacraft.core.Surface;
import com.keibacraft.core.Tuning;
import com.keibacraft.race.RaceManager;
import com.keibacraft.registry.ModBlocks;
import com.keibacraft.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * 競走馬。
 * <ul>
 *   <li>プレイヤーが乗ると、前進=馬なり / ダッシュ=追う / 抑えるキー=抑える、で走る。</li>
 *   <li>スタミナはサーバーが管理し、クライアントに同期される。</li>
 *   <li>レース中のAI馬は、レース進行(RaceSession)から向きと速度の指示を受けて走る。</li>
 * </ul>
 */
public class RacehorseEntity extends AbstractHorse {
    public static final int STATE_FREE = 0;
    public static final int STATE_ENTERED = 1;
    public static final int STATE_GATED = 2;
    public static final int STATE_RACING = 3;
    public static final int STATE_FINISHED = 4;

    /** 顔や脚の白い模様の種類 (0 = なし) */
    public static final int MARKING_COUNT = 5;

    private static final EntityDataAccessor<Integer> DATA_COAT = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MARKING = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_NUMBER = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_RACE_STATE = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_STAMINA = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_WHIP_END = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_GATE_YAW = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_GOING = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CONDITION = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_PACE_BONUS = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> DATA_STATS = SynchedEntityData.defineId(RacehorseEntity.class, EntityDataSerializers.COMPOUND_TAG);

    // ---- サーバー側の状態
    private double stamina = 1.0D;
    private double lastX;
    private double lastZ;
    private boolean hasLast;
    private double speedEma;
    private boolean temporary;
    private int orphanTicks;
    private boolean profileSet;
    private boolean drafting;
    /** カーブで外を回っているときの補正 (スタミナ消費の計算用) */
    private double curveFactor = 1.0D;
    private long treatReadyTime;
    private int starts;
    private int wins;
    private int seconds;
    private int thirds;
    // ---- AI の指示
    private boolean aiActive;
    private float aiTargetYaw;
    private double aiTargetSpeed;
    // ---- 操作している側 (騎乗プレイヤーのクライアント / AIならサーバー)
    private double ctrlSpeed;
    private int clientEffort = RaceDynamics.EFFORT_CRUISE;
    private HorseStats statsCache;

    public RacehorseEntity(EntityType<? extends RacehorseEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return AbstractHorse.createBaseHorseAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.JUMP_STRENGTH, 0.65D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_COAT, 0);
        this.entityData.define(DATA_MARKING, 0);
        this.entityData.define(DATA_NUMBER, 0);
        this.entityData.define(DATA_RACE_STATE, STATE_FREE);
        this.entityData.define(DATA_STAMINA, 1.0F);
        this.entityData.define(DATA_WHIP_END, 0);
        this.entityData.define(DATA_GATE_YAW, 0.0F);
        this.entityData.define(DATA_GOING, 0);
        this.entityData.define(DATA_CONDITION, 0);
        this.entityData.define(DATA_PACE_BONUS, 1.0F);
        this.entityData.define(DATA_STATS, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATS.equals(key)) {
            this.statsCache = null;
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // 放牧中だけ気ままに歩く (レースやパドックの間は AI の指示に従う)
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6D) {
            @Override
            public boolean canUse() {
                return RacehorseEntity.this.mayWander() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return RacehorseEntity.this.mayWander() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    protected void randomizeAttributes(RandomSource random) {
        // 能力は HorseStats で管理するので、バニラのランダム化は使わない
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
        if (!this.profileSet) {
            this.randomizeProfile(new Random(level.getRandom().nextLong()));
        }
        this.setTamed(true);
        return data;
    }

    // ------------------------------------------------------------------ プロフィール

    public void applyProfile(@Nullable String name, HorseStats stats, CoatColor coat, int marking) {
        this.setStats(stats);
        this.entityData.set(DATA_COAT, coat.ordinal());
        this.entityData.set(DATA_MARKING, Mth.clamp(marking, 0, MARKING_COUNT - 1));
        if (name != null && !name.isEmpty()) {
            this.setCustomName(Component.literal(name));
        }
        this.profileSet = true;
        this.setTamed(true);
    }

    public void randomizeProfile(Random rng) {
        int quality = 45 + rng.nextInt(31);
        this.applyProfile(HorseNames.generate(rng, null), HorseStats.random(rng, quality), CoatColor.random(rng), rng.nextInt(MARKING_COUNT));
    }

    public HorseStats getStats() {
        HorseStats s = this.statsCache;
        if (s == null) {
            CompoundTag tag = this.entityData.get(DATA_STATS);
            s = tag.contains("s") ? HorseStats.fromArray(tag.getIntArray("s")) : new HorseStats();
            this.statsCache = s;
        }
        return s;
    }

    public void setStats(HorseStats stats) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("s", stats.toArray());
        this.entityData.set(DATA_STATS, tag);
        this.statsCache = null;
    }

    public String getHorseName() {
        Component name = this.getCustomName();
        return name != null ? name.getString() : "名無しの馬";
    }

    public CoatColor getCoat() {
        return CoatColor.byId(this.entityData.get(DATA_COAT));
    }

    public int getMarking() {
        return this.entityData.get(DATA_MARKING);
    }

    public int getRaceNumber() {
        return this.entityData.get(DATA_NUMBER);
    }

    public void setRaceNumber(int number) {
        this.entityData.set(DATA_NUMBER, number);
    }

    public int getRaceState() {
        return this.entityData.get(DATA_RACE_STATE);
    }

    public void setRaceState(int state) {
        this.entityData.set(DATA_RACE_STATE, state);
    }

    /** クライアントに同期されているスタミナ (0〜1) */
    public float getStamina() {
        return this.entityData.get(DATA_STAMINA);
    }

    /** サーバー側の正確なスタミナ */
    public double getStaminaExact() {
        return this.stamina;
    }

    public void setStaminaNow(double value) {
        this.stamina = Mth.clamp(value, 0.0D, 1.0D);
        this.entityData.set(DATA_STAMINA, (float) this.stamina);
    }

    public Going getGoing() {
        return Going.byId(this.entityData.get(DATA_GOING));
    }

    public void setGoing(Going going) {
        this.entityData.set(DATA_GOING, going.ordinal());
    }

    /** 調子 (-2 絶不調 〜 +2 絶好調) */
    public int getCondition() {
        return this.entityData.get(DATA_CONDITION);
    }

    public void setCondition(int condition) {
        this.entityData.set(DATA_CONDITION, Mth.clamp(condition, -2, 2));
    }

    public float getGateYaw() {
        return this.entityData.get(DATA_GATE_YAW);
    }

    public void setGateYaw(float yaw) {
        this.entityData.set(DATA_GATE_YAW, yaw);
    }

    /** レース中の速度補正 (その日の出来 × カーブで外を回るときの補正)。レース進行が設定する。 */
    public float getPaceBonus() {
        return this.entityData.get(DATA_PACE_BONUS);
    }

    /**
     * @param formMul  その日の出来 (1.0 が普通)
     * @param curveMul カーブで外を回っているときの補正 (1.0 以上)
     */
    public void setPace(double formMul, double curveMul) {
        this.curveFactor = Math.max(1.0D, curveMul);
        float value = (float) (formMul * this.curveFactor);
        if (Math.abs(this.entityData.get(DATA_PACE_BONUS) - value) > 1.0e-4F) {
            this.entityData.set(DATA_PACE_BONUS, value);
        }
    }

    public boolean isTemporary() {
        return this.temporary;
    }

    public void setTemporary(boolean temporary) {
        this.temporary = temporary;
    }

    public void setDrafting(boolean drafting) {
        this.drafting = drafting;
    }

    public int getStarts() {
        return this.starts;
    }

    public int getWins() {
        return this.wins;
    }

    public int getSeconds() {
        return this.seconds;
    }

    public int getThirds() {
        return this.thirds;
    }

    public void recordResult(int position) {
        this.starts++;
        if (position == 1) this.wins++;
        else if (position == 2) this.seconds++;
        else if (position == 3) this.thirds++;
    }

    /** いま出している強さ (HUD用。騎乗中のクライアントだけ意味がある) */
    public int getClientEffort() {
        return this.clientEffort;
    }

    // ------------------------------------------------------------------ 速度の計算 (共通)

    @Nullable
    public Surface surfaceBelow() {
        BlockState state = this.level().getBlockState(BlockPos.containing(this.getX(), this.getY() - 0.2D, this.getZ()));
        if (state.is(ModBlocks.TURF_LIGHT.get()) || state.is(ModBlocks.TURF_DARK.get())) return Surface.TURF;
        if (state.is(ModBlocks.DIRT_TRACK.get())) return Surface.DIRT;
        return null;
    }

    /** いまの足元・調子での最高速度 (移動速度属性の値) */
    public double topSpeed(Tuning t) {
        HorseStats st = this.getStats();
        double surfaceMul = RaceDynamics.surfaceMul(st, this.surfaceBelow(), this.getGoing());
        return RaceDynamics.topSpeedAttr(st, t, surfaceMul, this.getCondition()) * this.getPaceBonus();
    }

    /** 強さの割合とスタミナから、目標の速度を求める */
    public double targetSpeed(Tuning t, double fraction, double staminaNow) {
        HorseStats st = this.getStats();
        double f = fraction;
        if (this.isWhipActive() && staminaNow > 0.01D && fraction >= t.pushFraction - 1.0e-6D) {
            f += t.whipBoost;
        }
        return this.topSpeed(t) * f * RaceDynamics.fatigueFactor(staminaNow, st, t);
    }

    public boolean isWhipActive() {
        int d = this.entityData.get(DATA_WHIP_END) - (int) this.level().getGameTime();
        return d > 0 && d < 12000;
    }

    /** ムチを入れる (サーバー側)。成功したら true。 */
    public boolean tryWhip() {
        if (this.level().isClientSide || this.getRaceState() == STATE_GATED) return false;
        Tuning t = KeibaConfig.tuning();
        int now = (int) this.level().getGameTime();
        int left = this.entityData.get(DATA_WHIP_END) - now;
        int cooldown = KeibaConfig.SERVER.whipCooldownTicks.get();
        if (left > 0 && left < 12000 && left > t.whipDuration - cooldown) return false;
        if (this.stamina <= t.whipCost) return false;
        this.stamina -= t.whipCost;
        this.entityData.set(DATA_WHIP_END, now + t.whipDuration);
        this.playSound(ModSounds.WHIP.get(), 0.9F, 0.95F + this.random.nextFloat() * 0.1F);
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.2D, this.getZ(), 6, 0.3D, 0.2D, 0.3D, 0.1D);
        }
        return true;
    }

    // ------------------------------------------------------------------ 騎乗

    @Override
    public boolean isSaddled() {
        return true;
    }

    @Override
    public boolean isTamed() {
        return true;
    }

    @Override
    public boolean canSprint() {
        return true;
    }

    @Override
    protected boolean canPerformRearing() {
        return false;
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        if (this.getRaceState() == STATE_GATED) {
            return Vec3.ZERO;
        }
        float strafe = player.xxa * 0.35F;
        float forward = player.zza;
        if (forward <= 0.0F) {
            forward *= 0.25F;
        }
        return new Vec3(strafe, 0.0D, forward);
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        if (this.getRaceState() == STATE_GATED) {
            float yaw = this.getGateYaw();
            this.setRot(yaw, 0.0F);
            this.yRotO = yaw;
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        if (this.getRaceState() == STATE_GATED) {
            this.ctrlSpeed = 0.0D;
            return 0.0F;
        }
        Tuning t = KeibaConfig.tuning();
        int effort = RaceDynamics.EFFORT_CRUISE;
        if (player.isSprinting()) {
            effort = RaceDynamics.EFFORT_PUSH;
        } else if (this.level().isClientSide && RiderInput.holdKey.getAsBoolean()) {
            effort = RaceDynamics.EFFORT_HOLD;
        }
        this.clientEffort = effort;
        boolean forward = player.zza > 0.01F;
        double target = forward ? this.targetSpeed(t, RaceDynamics.effortFraction(effort, t), this.getStamina()) : 0.10D;
        double accel = RaceDynamics.accelPerTick(this.getStats(), t);
        this.ctrlSpeed = RaceDynamics.approach(this.ctrlSpeed, target, accel, forward ? RaceDynamics.DECEL : RaceDynamics.DECEL * 2.0D);
        return (float) Math.max(this.ctrlSpeed, 0.10D);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.isBaby()) {
            return InteractionResult.PASS;
        }
        boolean client = this.level().isClientSide;
        if (player.isSecondaryUseActive()) {
            if (!client && player instanceof ServerPlayer serverPlayer) {
                this.sendInfo(serverPlayer);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (this.isVehicle()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (isTreat(stack) && !this.temporary) {
            if (!client) {
                this.feedTreat(player, stack);
            }
            return InteractionResult.sidedSuccess(client);
        }
        this.doPlayerRide(player);
        return InteractionResult.sidedSuccess(client);
    }

    private static boolean isTreat(ItemStack stack) {
        return stack.is(Items.CARROT) || stack.is(Items.GOLDEN_CARROT) || stack.is(Items.APPLE) || stack.is(Items.SUGAR) || stack.is(Items.WHEAT);
    }

    private void feedTreat(Player player, ItemStack stack) {
        long now = this.level().getGameTime();
        this.heal(2.0F);
        this.playSound(SoundEvents.HORSE_EAT, 1.0F, 1.0F);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (now >= this.treatReadyTime) {
            this.treatReadyTime = now + 20L * 60L;
            if (this.getCondition() < 2 && (stack.is(Items.GOLDEN_CARROT) || this.random.nextInt(2) == 0)) {
                this.setCondition(this.getCondition() + 1);
                this.level().broadcastEntityEvent(this, (byte) 7);
                player.displayClientMessage(Component.literal(this.getHorseName() + " の調子が上がった! (" + conditionLabel(this.getCondition()) + ")").withStyle(ChatFormatting.GREEN), true);
                return;
            }
        }
        player.displayClientMessage(Component.literal(this.getHorseName() + " はおいしそうに食べている").withStyle(ChatFormatting.GRAY), true);
    }

    @Override
    public void openCustomInventoryScreen(Player player) {
        if (!this.level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            this.sendInfo(serverPlayer);
        }
    }

    public static String conditionLabel(int condition) {
        switch (condition) {
            case 2:
                return "↑絶好調";
            case 1:
                return "↗好調";
            case -1:
                return "↘不調";
            case -2:
                return "↓絶不調";
            default:
                return "→普通";
        }
    }

    /** 馬の情報をチャットに表示する */
    public void sendInfo(ServerPlayer player) {
        HorseStats s = this.getStats();
        player.sendSystemMessage(Component.literal("━━ " + this.getHorseName() + " (" + s.sexLabel() + s.age + "歳・" + this.getCoat().label + ") ━━").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal(
                " スピード " + HorseStats.grade(s.speed) + "(" + s.speed + ")  スタミナ " + HorseStats.grade(s.stamina) + "(" + s.stamina + ")  パワー " + HorseStats.grade(s.power) + "(" + s.power + ")"));
        player.sendSystemMessage(Component.literal(
                " 根性 " + HorseStats.grade(s.guts) + "(" + s.guts + ")  賢さ " + HorseStats.grade(s.wisdom) + "(" + s.wisdom + ")  総合 " + s.overall()));
        player.sendSystemMessage(Component.literal(
                " 芝 " + HorseStats.APT[s.turfApt] + " / ダート " + HorseStats.APT[s.dirtApt] + " / 距離 " + s.distanceLabel() + " / 脚質 " + s.style.label).withStyle(ChatFormatting.AQUA));
        int others = Math.max(0, this.starts - this.wins - this.seconds - this.thirds);
        player.sendSystemMessage(Component.literal(
                " 調子 " + conditionLabel(this.getCondition()) + "  戦績 " + this.starts + "戦" + this.wins + "勝 [" + this.wins + "-" + this.seconds + "-" + this.thirds + "-" + others + "]").withStyle(ChatFormatting.GRAY));
    }

    // ------------------------------------------------------------------ AI の指示

    private boolean mayWander() {
        return !this.aiActive && this.getRaceState() == STATE_FREE;
    }

    /** レース進行から呼ばれる: 向きと速度(移動速度属性の値)を指示する */
    public void setAiDrive(float targetYaw, double targetSpeedAttr) {
        this.aiActive = true;
        this.aiTargetYaw = targetYaw;
        this.aiTargetSpeed = targetSpeedAttr;
    }

    public void clearAiDrive() {
        this.aiActive = false;
        this.aiTargetSpeed = 0.0D;
    }

    public boolean isAiDriven() {
        return this.aiActive;
    }

    /** 実際に出ている速さ (ブロック/tick、サーバー側でならした値) */
    public double getMeasuredSpeed() {
        return this.speedEma;
    }

    @Override
    public void aiStep() {
        if (!this.level().isClientSide && this.aiActive && !(this.getControllingPassenger() instanceof Player)) {
            float yaw = Mth.approachDegrees(this.getYRot(), this.aiTargetYaw, 14.0F);
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
        super.aiStep();
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (!this.level().isClientSide && this.aiActive && !(this.getControllingPassenger() instanceof Player)) {
            Tuning t = KeibaConfig.tuning();
            this.ctrlSpeed = RaceDynamics.approach(this.ctrlSpeed, this.aiTargetSpeed, RaceDynamics.accelPerTick(this.getStats(), t), RaceDynamics.DECEL);
            this.setSpeed((float) this.ctrlSpeed);
            super.travel(new Vec3(0.0D, travelVector.y, this.ctrlSpeed > 0.002D ? 0.98D : 0.0D));
            return;
        }
        super.travel(travelVector);
    }

    // ------------------------------------------------------------------ 毎tick

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            this.serverRaceTick();
        }
    }

    private void serverRaceTick() {
        if (this.temporary) {
            if (RaceManager.isManaged(this.getUUID())) {
                this.orphanTicks = 0;
            } else if (++this.orphanTicks > 60) {
                // レースが中断されて取り残された仮の馬は片付ける
                this.ejectPassengers();
                this.discard();
                return;
            }
        }
        double x = this.getX();
        double z = this.getZ();
        double moved = 0.0D;
        if (this.hasLast) {
            double dx = x - this.lastX;
            double dz = z - this.lastZ;
            moved = Math.sqrt(dx * dx + dz * dz);
            if (moved > 3.0D) moved = 0.0D;
        }
        this.lastX = x;
        this.lastZ = z;
        this.hasLast = true;
        this.speedEma += (moved - this.speedEma) * 0.25D;

        int state = this.getRaceState();
        if (state != STATE_GATED) {
            Tuning t = KeibaConfig.tuning();
            double top = this.topSpeed(t) * RaceDynamics.ATTR_TO_BPT;
            double fraction = top > 1.0e-6D ? this.speedEma / top : 0.0D;
            if (this.isVehicle() && fraction > 0.5D) {
                // 外を回って余分に走った距離ぶんは消費に数えない
                double drain = this.speedEma / this.curveFactor * RaceDynamics.drainPerBlock(this.getStats(), t, this.getCondition(), fraction);
                if (this.drafting) drain *= (1.0D - t.draftSaving);
                this.stamina -= drain;
            } else if (state != STATE_RACING) {
                this.stamina += KeibaConfig.SERVER.staminaRegenPerSecond.get() / 20.0D;
            }
        }
        this.stamina = Mth.clamp(this.stamina, 0.0D, 1.0D);
        float synced = this.getStamina();
        if (Math.abs(synced - this.stamina) >= 0.005D || (this.stamina <= 0.0D && synced > 0.0F) || (this.stamina >= 1.0D && synced < 1.0F)) {
            this.entityData.set(DATA_STAMINA, (float) this.stamina);
        }
    }

    // ------------------------------------------------------------------ その他

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && (this.temporary || this.getRaceState() != STATE_FREE)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canMate(Animal other) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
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

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HORSE_DEATH;
    }

    @Nullable
    @Override
    protected SoundEvent getEatingSound() {
        return SoundEvents.HORSE_EAT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.HORSE_HURT;
    }

    @Override
    protected SoundEvent getAngrySound() {
        return SoundEvents.HORSE_ANGRY;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putIntArray("KeibaStats", this.getStats().toArray());
        tag.putInt("KeibaCoat", this.entityData.get(DATA_COAT));
        tag.putInt("KeibaMarking", this.entityData.get(DATA_MARKING));
        tag.putInt("KeibaCondition", this.getCondition());
        tag.putBoolean("KeibaProfile", this.profileSet);
        tag.putBoolean("KeibaTemp", this.temporary);
        tag.putInt("KeibaStarts", this.starts);
        tag.putInt("KeibaWins", this.wins);
        tag.putInt("KeibaSeconds", this.seconds);
        tag.putInt("KeibaThirds", this.thirds);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("KeibaStats")) {
            this.setStats(HorseStats.fromArray(tag.getIntArray("KeibaStats")));
        }
        this.entityData.set(DATA_COAT, tag.getInt("KeibaCoat"));
        this.entityData.set(DATA_MARKING, Mth.clamp(tag.getInt("KeibaMarking"), 0, MARKING_COUNT - 1));
        this.setCondition(tag.getInt("KeibaCondition"));
        this.profileSet = tag.getBoolean("KeibaProfile");
        this.temporary = tag.getBoolean("KeibaTemp");
        this.starts = tag.getInt("KeibaStarts");
        this.wins = tag.getInt("KeibaWins");
        this.seconds = tag.getInt("KeibaSeconds");
        this.thirds = tag.getInt("KeibaThirds");
    }
}
