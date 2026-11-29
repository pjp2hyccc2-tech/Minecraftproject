package com.keibacraft;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.network.Network;
import com.keibacraft.registry.ModBlocks;
import com.keibacraft.registry.ModCreativeTabs;
import com.keibacraft.registry.ModEntities;
import com.keibacraft.registry.ModItems;
import com.keibacraft.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * KeibaCraft (競馬クラフト) - Minecraft の中で競馬が遊べる MOD。
 * Forge 1.20.1 用。
 */
@Mod(KeibaCraft.MODID)
public class KeibaCraft {
    public static final String MODID = "keibacraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public KeibaCraft() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        modBus.addListener(this::commonSetup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, KeibaConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, KeibaConfig.CLIENT_SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(Network::register);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
