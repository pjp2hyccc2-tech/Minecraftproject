package com.keibacraft.client;

import com.keibacraft.KeibaCraft;
import com.keibacraft.client.hud.RaceHudOverlay;
import com.keibacraft.client.render.JockeyRenderer;
import com.keibacraft.client.render.RacehorseRenderer;
import com.keibacraft.client.render.StartingGateModel;
import com.keibacraft.client.render.StartingGateRenderer;
import com.keibacraft.entity.RiderInput;
import com.keibacraft.registry.ModEntities;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** クライアントの初期化: 描画・キー・HUD の登録 */
@Mod.EventBusSubscriber(modid = KeibaCraft.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final ModelLayerLocation GATE_LAYER = new ModelLayerLocation(KeibaCraft.id("starting_gate"), "main");

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        RiderInput.holdKey = ClientHooks::isHoldKeyDown;
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.RACEHORSE.get(), RacehorseRenderer::new);
        event.registerEntityRenderer(ModEntities.JOCKEY.get(), JockeyRenderer::new);
        event.registerEntityRenderer(ModEntities.STARTING_GATE.get(), StartingGateRenderer::new);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GATE_LAYER, StartingGateModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(ClientHooks.KEY_HOLD);
        event.register(ClientHooks.KEY_WHIP);
        event.register(ClientHooks.KEY_PROGRAM);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("race_hud", RaceHudOverlay.INSTANCE);
    }
}
