package com.keibacraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 細い柱のブロック (ゴール板の柱・ハロン棒) */
public class PoleBlock extends Block {
    private final VoxelShape shape;

    /**
     * @param size 柱の太さ (1/16ブロック単位)
     */
    public PoleBlock(BlockBehaviour.Properties properties, double size) {
        super(properties);
        double a = 8.0D - size / 2.0D;
        double b = 8.0D + size / 2.0D;
        this.shape = Block.box(a, 0.0D, a, b, 16.0D, b);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shape;
    }
}
