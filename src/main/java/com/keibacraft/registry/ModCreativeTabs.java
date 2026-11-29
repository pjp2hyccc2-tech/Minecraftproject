package com.keibacraft.registry;

import com.keibacraft.KeibaCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, KeibaCraft.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.keibacraft"))
            .icon(() -> new ItemStack(ModItems.WHIP.get()))
            .displayItems((params, output) -> {
                output.accept(ModItems.RACEHORSE_SPAWN_EGG.get());
                output.accept(ModItems.WHIP.get());
                output.accept(ModItems.RACE_PROGRAM.get());
                output.accept(ModItems.STARTER_FLAG.get());
                output.accept(ModBlocks.BETTING_TERMINAL.get());
                output.accept(ModBlocks.TURF_LIGHT.get());
                output.accept(ModBlocks.TURF_DARK.get());
                output.accept(ModBlocks.DIRT_TRACK.get());
                output.accept(ModBlocks.RAIL.get());
                output.accept(ModBlocks.FINISH_POST.get());
                output.accept(ModBlocks.GOAL_BOARD.get());
                output.accept(ModBlocks.FURLONG_POLE.get());
                output.accept(ModBlocks.TRACK_LAMP.get());
            })
            .build());

    private ModCreativeTabs() {
    }
}
