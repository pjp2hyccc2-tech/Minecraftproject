package com.keibacraft.build;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.core.CoursePlan;
import com.keibacraft.race.RaceManager;
import com.keibacraft.race.Racecourse;
import com.keibacraft.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 競馬場を少しずつ建てる。設計図 (CoursePlan) のブロックを実際のブロックに置き換えて、
 * 1 tick あたり決まった数だけ設置する (一度に置くとサーバーが固まるため)。
 */
public final class CourseBuilder {
    private static final int FLAG_QUIET = 2 | 16;   // クライアントに通知 + 周囲の形状更新なし
    private static final int FLAG_NORMAL = 2;       // クライアントに通知

    private final ServerLevel level;
    private final Racecourse course;
    private final CoursePlan plan;
    @Nullable
    private final UUID requester;
    private final int clearHeight;
    private final int foundation;
    private final int totalColumns;

    private int stage;
    private int cu;
    private int cv;
    private int doneColumns;
    private List<CoursePlan.Placement> features;
    private int featureIndex;
    private int lastPercent = -1;
    private int placed;

    public CourseBuilder(ServerLevel level, Racecourse course, @Nullable ServerPlayer requester) {
        this.level = level;
        this.course = course;
        this.plan = course.plan();
        this.requester = requester != null ? requester.getUUID() : null;
        this.clearHeight = KeibaConfig.SERVER.buildClearHeight.get();
        this.foundation = KeibaConfig.SERVER.buildFoundationDepth.get();
        this.totalColumns = this.plan.columnCount();
        this.cu = this.plan.minU;
        this.cv = this.plan.minV;
    }

    public String courseName() {
        return this.course.name;
    }

    public boolean isDone() {
        return this.stage >= 2;
    }

    private void tell(String text, ChatFormatting color) {
        if (this.requester == null) return;
        ServerPlayer p = this.level.getServer().getPlayerList().getPlayer(this.requester);
        if (p != null) RaceManager.message(p, text, color);
    }

    public void tick() {
        int budget = KeibaConfig.SERVER.buildBlocksPerTick.get();
        int checks = budget * 6;
        while (budget > 0 && checks > 0 && this.stage < 2) {
            if (this.stage == 0) {
                CoursePlan.B top = this.plan.groundAt(this.cu, this.cv);
                if (top != null) {
                    budget -= this.buildColumn(this.cu, this.cv, top);
                    checks -= this.clearHeight + this.foundation + 1;
                } else {
                    checks -= 1;
                }
                this.doneColumns++;
                if (++this.cv > this.plan.maxV) {
                    this.cv = this.plan.minV;
                    if (++this.cu > this.plan.maxU) {
                        this.stage = 1;
                        this.features = this.plan.features();
                        this.featureIndex = 0;
                    }
                }
            } else {
                if (this.featureIndex >= this.features.size()) {
                    this.stage = 2;
                    this.finish();
                    break;
                }
                this.place(this.features.get(this.featureIndex++));
                budget--;
            }
        }
        this.reportProgress();
    }

    private void reportProgress() {
        if (this.stage >= 2) return;
        double p;
        if (this.stage == 0) {
            p = 0.7D * this.doneColumns / Math.max(1, this.totalColumns);
        } else {
            p = 0.7D + 0.3D * this.featureIndex / Math.max(1, this.features.size());
        }
        int percent = (int) (p * 10.0D) * 10;
        if (percent != this.lastPercent) {
            this.lastPercent = percent;
            if (percent > 0) this.tell(this.course.name + " 建設中… " + percent + "%", ChatFormatting.GRAY);
        }
    }

    private void finish() {
        this.tell(this.course.name + " が完成しました! (設置 " + this.placed + " ブロック)", ChatFormatting.GOLD);
        this.tell("スターター旗を右クリックするか /keiba race start " + this.course.name + " でレースを始められます。/keiba course tp " + this.course.name + " でスタンドへ移動できます", ChatFormatting.WHITE);
    }

    /** 1 列ぶん: 上をさら地にして、地面を置き、下を埋める */
    private int buildColumn(int u, int v, CoursePlan.B top) {
        BlockPos base = this.course.toWorld(u, 0, v);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int changed = 0;
        int maxY = this.level.getMaxBuildHeight();
        int minY = this.level.getMinBuildHeight();
        for (int dy = this.clearHeight; dy >= 1; dy--) {
            int y = base.getY() + dy;
            if (y >= maxY) continue;
            pos.set(base.getX(), y, base.getZ());
            if (!this.level.getBlockState(pos).isAir()) {
                this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAG_QUIET);
                changed++;
            }
        }
        BlockState ground = groundState(top);
        pos.set(base.getX(), base.getY(), base.getZ());
        if (this.level.getBlockState(pos) != ground) {
            this.level.setBlock(pos, ground, FLAG_QUIET);
            changed++;
        }
        BlockState fill = top == CoursePlan.B.WATER || top == CoursePlan.B.SAND ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        int depth = Math.max(this.foundation, top == CoursePlan.B.WATER ? 1 : 0);
        for (int dy = 1; dy <= depth; dy++) {
            int y = base.getY() - dy;
            if (y < minY) break;
            pos.set(base.getX(), y, base.getZ());
            BlockState st = this.level.getBlockState(pos);
            if (st.isAir() || st.canBeReplaced() || !st.getFluidState().isEmpty()) {
                this.level.setBlock(pos, fill, FLAG_QUIET);
                changed++;
            }
        }
        this.placed += changed;
        return Math.max(1, changed);
    }

    private static BlockState groundState(CoursePlan.B b) {
        switch (b) {
            case WATER:
                return Blocks.WATER.defaultBlockState();
            case SAND:
                return Blocks.SAND.defaultBlockState();
            case TURF_LIGHT:
                return ModBlocks.TURF_LIGHT.get().defaultBlockState();
            case TURF_DARK:
                return ModBlocks.TURF_DARK.get().defaultBlockState();
            case DIRT_TRACK:
                return ModBlocks.DIRT_TRACK.get().defaultBlockState();
            case SMOOTH_STONE:
                return Blocks.SMOOTH_STONE.defaultBlockState();
            case STONE_BRICKS:
                return Blocks.STONE_BRICKS.defaultBlockState();
            case POLISHED_ANDESITE:
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            case DIRT:
                return Blocks.DIRT.defaultBlockState();
            default:
                return Blocks.GRASS_BLOCK.defaultBlockState();
        }
    }

    private void place(CoursePlan.Placement p) {
        BlockPos pos = this.course.toWorld(p.u, p.y, p.v);
        if (pos.getY() >= this.level.getMaxBuildHeight()) return;
        BlockState state = this.stateFor(p);
        if (state == null) return;
        boolean connecting = p.block == CoursePlan.B.RAIL || p.block == CoursePlan.B.IRON_BARS || p.block == CoursePlan.B.FENCE_GATE;
        if (connecting) {
            state = Block.updateFromNeighbourShapes(state, this.level, pos);
        }
        this.level.setBlock(pos, state, FLAG_NORMAL);
        this.placed++;
        if (p.text != null && this.level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = sign.getFrontText();
            for (int i = 0; i < 4 && i < p.text.length; i++) {
                text = text.setMessage(i, Component.literal(p.text[i]));
            }
            sign.setText(text, true);
            sign.setWaxed(true);
        }
    }

    @Nullable
    private BlockState stateFor(CoursePlan.Placement p) {
        Direction dir = this.course.worldFacing(p.block == CoursePlan.B.STANDING_SIGN ? 0 : p.facing);
        switch (p.block) {
            case GRASS:
                return Blocks.GRASS_BLOCK.defaultBlockState();
            case DIRT:
                return Blocks.DIRT.defaultBlockState();
            case SAND:
                return Blocks.SAND.defaultBlockState();
            case WATER:
                return Blocks.WATER.defaultBlockState();
            case TURF_LIGHT:
                return ModBlocks.TURF_LIGHT.get().defaultBlockState();
            case TURF_DARK:
                return ModBlocks.TURF_DARK.get().defaultBlockState();
            case DIRT_TRACK:
                return ModBlocks.DIRT_TRACK.get().defaultBlockState();
            case RAIL:
                return ModBlocks.RAIL.get().defaultBlockState();
            case FENCE_GATE:
                return Blocks.BIRCH_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, dir);
            case SMOOTH_STONE:
                return Blocks.SMOOTH_STONE.defaultBlockState();
            case STONE_BRICKS:
                return Blocks.STONE_BRICKS.defaultBlockState();
            case POLISHED_ANDESITE:
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            case QUARTZ:
                return Blocks.SMOOTH_QUARTZ.defaultBlockState();
            case SEAT_STAIRS:
                return Blocks.DARK_PRISMARINE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir);
            case QUARTZ_STAIRS:
                return Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir);
            case WHITE_CONCRETE:
                return Blocks.WHITE_CONCRETE.defaultBlockState();
            case BLACK_CONCRETE:
                return Blocks.BLACK_CONCRETE.defaultBlockState();
            case GRAY_CONCRETE:
                return Blocks.GRAY_CONCRETE.defaultBlockState();
            case LIGHT_GRAY_CONCRETE:
                return Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
            case GLASS:
                return Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
            case SEA_LANTERN:
                return Blocks.SEA_LANTERN.defaultBlockState();
            case LAMP:
                return ModBlocks.TRACK_LAMP.get().defaultBlockState();
            case LIGHT:
                return KeibaConfig.SERVER.buildNightLighting.get() ? Blocks.LIGHT.defaultBlockState() : null;
            case IRON_BARS:
                return Blocks.IRON_BARS.defaultBlockState();
            case LOG:
                return Blocks.OAK_LOG.defaultBlockState();
            case LEAVES:
                return Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case FLOWER_RED:
                return Blocks.POPPY.defaultBlockState();
            case FLOWER_YELLOW:
                return Blocks.DANDELION.defaultBlockState();
            case FLOWER_WHITE:
                return Blocks.OXEYE_DAISY.defaultBlockState();
            case RED_CARPET:
                return Blocks.RED_CARPET.defaultBlockState();
            case FINISH_POST:
                return ModBlocks.FINISH_POST.get().defaultBlockState();
            case GOAL_BOARD:
                return ModBlocks.GOAL_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir);
            case FURLONG_POLE:
                return ModBlocks.FURLONG_POLE.get().defaultBlockState();
            case TERMINAL:
                return ModBlocks.BETTING_TERMINAL.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir);
            case WALL_SIGN:
                return Blocks.BIRCH_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, dir);
            case STANDING_SIGN:
                return Blocks.BIRCH_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, this.course.worldRot16(p.facing));
            default:
                return null;
        }
    }
}
