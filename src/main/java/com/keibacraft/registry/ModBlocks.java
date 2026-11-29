package com.keibacraft.registry;

import com.keibacraft.KeibaCraft;
import com.keibacraft.block.BettingTerminalBlock;
import com.keibacraft.block.GoalBoardBlock;
import com.keibacraft.block.PoleBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, KeibaCraft.MODID);

    /** 芝コース (明るい帯) */
    public static final RegistryObject<Block> TURF_LIGHT = register("turf_light",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.GRASS).strength(0.6F).sound(SoundType.GRASS)));
    /** 芝コース (濃い帯) */
    public static final RegistryObject<Block> TURF_DARK = register("turf_dark",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.GRASS).strength(0.6F).sound(SoundType.GRASS)));
    /** ダートコース */
    public static final RegistryObject<Block> DIRT_TRACK = register("dirt_track",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.5F).sound(SoundType.SAND)));
    /** ラチ (白い柵) */
    public static final RegistryObject<Block> RAIL = register("rail",
            () -> new FenceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.5F, 3.0F).sound(SoundType.METAL).forceSolidOn()));
    /** ゴール板の柱 */
    public static final RegistryObject<Block> FINISH_POST = register("finish_post",
            () -> new PoleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.5F, 3.0F).sound(SoundType.METAL).noOcclusion(), 5.0D));
    /** ゴール板 */
    public static final RegistryObject<Block> GOAL_BOARD = register("goal_board",
            () -> new GoalBoardBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(1.5F, 3.0F).sound(SoundType.METAL).noOcclusion()));
    /** ハロン棒 */
    public static final RegistryObject<Block> FURLONG_POLE = register("furlong_pole",
            () -> new PoleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(1.5F, 3.0F).sound(SoundType.METAL).noOcclusion(), 6.0D));
    /** コース照明 */
    public static final RegistryObject<Block> TRACK_LAMP = register("track_lamp",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5F).sound(SoundType.GLASS).lightLevel(state -> 15)));
    /** 馬券発売機 */
    public static final RegistryObject<Block> BETTING_TERMINAL = register("betting_terminal",
            () -> new BettingTerminalBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 7)));

    private ModBlocks() {
    }

    private static <T extends Block> RegistryObject<T> register(String name, Supplier<T> block) {
        RegistryObject<T> ro = BLOCKS.register(name, block);
        ModItems.ITEMS.register(name, () -> new BlockItem(ro.get(), new Item.Properties()));
        return ro;
    }
}
