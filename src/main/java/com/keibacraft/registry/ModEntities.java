package com.keibacraft.registry;

import com.keibacraft.KeibaCraft;
import com.keibacraft.entity.JockeyEntity;
import com.keibacraft.entity.RacehorseEntity;
import com.keibacraft.entity.StartingGateEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = KeibaCraft.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, KeibaCraft.MODID);

    public static final RegistryObject<EntityType<RacehorseEntity>> RACEHORSE = ENTITIES.register("racehorse",
            () -> EntityType.Builder.<RacehorseEntity>of(RacehorseEntity::new, MobCategory.CREATURE)
                    .sized(1.3964844F, 1.6F)
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("racehorse"));

    public static final RegistryObject<EntityType<JockeyEntity>> JOCKEY = ENTITIES.register("jockey",
            () -> EntityType.Builder.<JockeyEntity>of(JockeyEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.7F)
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("jockey"));

    public static final RegistryObject<EntityType<StartingGateEntity>> STARTING_GATE = ENTITIES.register("starting_gate",
            () -> EntityType.Builder.<StartingGateEntity>of(StartingGateEntity::new, MobCategory.MISC)
                    .sized(1.5F, 2.6F)
                    .clientTrackingRange(16)
                    .updateInterval(20)
                    .build("starting_gate"));

    private ModEntities() {
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(RACEHORSE.get(), RacehorseEntity.createAttributes().build());
        event.put(JOCKEY.get(), JockeyEntity.createAttributes().build());
    }
}
