package com.keibacraft.registry;

import com.keibacraft.KeibaCraft;
import com.keibacraft.item.BettingTicketItem;
import com.keibacraft.item.RaceProgramItem;
import com.keibacraft.item.StarterFlagItem;
import com.keibacraft.item.WhipItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, KeibaCraft.MODID);

    /** ムチ */
    public static final RegistryObject<Item> WHIP = ITEMS.register("whip",
            () -> new WhipItem(new Item.Properties().stacksTo(1)));
    /** 馬券 (記念品) */
    public static final RegistryObject<Item> BETTING_TICKET = ITEMS.register("betting_ticket",
            () -> new BettingTicketItem(new Item.Properties().stacksTo(16)));
    /** 出馬表 (競馬新聞): 近くのレースの情報・馬券購入画面を開く */
    public static final RegistryObject<Item> RACE_PROGRAM = ITEMS.register("race_program",
            () -> new RaceProgramItem(new Item.Properties().stacksTo(1)));
    /** スターター旗: 近くの競馬場でレースを始める */
    public static final RegistryObject<Item> STARTER_FLAG = ITEMS.register("starter_flag",
            () -> new StarterFlagItem(new Item.Properties().stacksTo(1)));
    /** 競走馬のスポーンエッグ */
    public static final RegistryObject<Item> RACEHORSE_SPAWN_EGG = ITEMS.register("racehorse_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.RACEHORSE, 0x7A4A21, 0xF4F0E6, new Item.Properties()));

    private ModItems() {
    }
}
