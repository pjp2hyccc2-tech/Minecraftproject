package com.keibacraft.registry;

import com.keibacraft.KeibaCraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, KeibaCraft.MODID);

    /** 一般レースのファンファーレ */
    public static final RegistryObject<SoundEvent> FANFARE = register("fanfare");
    /** 重賞レースのファンファーレ */
    public static final RegistryObject<SoundEvent> FANFARE_GRADED = register("fanfare_graded");
    /** ゲートが開く音 */
    public static final RegistryObject<SoundEvent> GATE_OPEN = register("gate_open");
    /** 歓声 */
    public static final RegistryObject<SoundEvent> CROWD_CHEER = register("crowd_cheer");
    /** ムチ */
    public static final RegistryObject<SoundEvent> WHIP = register("whip");

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(KeibaCraft.id(name)));
    }
}
