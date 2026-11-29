package com.keibacraft.client.render;

import com.keibacraft.KeibaCraft;
import com.keibacraft.core.CoatColor;
import com.keibacraft.entity.RacehorseEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** 競走馬の描画: 毛色ごとのテクスチャ + 白斑 + ゼッケン */
public class RacehorseRenderer extends AbstractHorseRenderer<RacehorseEntity, HorseModel<RacehorseEntity>> {
    private static final ResourceLocation[] COATS = new ResourceLocation[CoatColor.values().length];
    private static final ResourceLocation[] MARKINGS = new ResourceLocation[RacehorseEntity.MARKING_COUNT];
    private static final ResourceLocation[] NUMBERS = new ResourceLocation[19];

    static {
        for (CoatColor c : CoatColor.values()) {
            COATS[c.ordinal()] = KeibaCraft.id("textures/entity/horse/coat_" + c.textureName + ".png");
        }
        for (int i = 1; i < MARKINGS.length; i++) {
            MARKINGS[i] = KeibaCraft.id("textures/entity/horse/marking_" + i + ".png");
        }
        for (int i = 1; i < NUMBERS.length; i++) {
            NUMBERS[i] = KeibaCraft.id("textures/entity/horse/number_" + i + ".png");
        }
    }

    public RacehorseRenderer(EntityRendererProvider.Context context) {
        super(context, new HorseModel<>(context.bakeLayer(ModelLayers.HORSE)), 1.12F);
        this.addLayer(new OverlayLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(RacehorseEntity entity) {
        return COATS[entity.getCoat().ordinal()];
    }

    /** 白斑とゼッケンを、同じモデルに別テクスチャで重ねて描く */
    private static class OverlayLayer extends RenderLayer<RacehorseEntity, HorseModel<RacehorseEntity>> {
        OverlayLayer(RenderLayerParent<RacehorseEntity, HorseModel<RacehorseEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, RacehorseEntity horse,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (horse.isInvisible()) return;
            int overlay = LivingEntityRenderer.getOverlayCoords(horse, 0.0F);
            int marking = horse.getMarking();
            if (marking > 0 && marking < MARKINGS.length) {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(MARKINGS[marking]));
                this.getParentModel().renderToBuffer(poseStack, vc, packedLight, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
            }
            int number = horse.getRaceNumber();
            if (number >= 1 && number < NUMBERS.length) {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(NUMBERS[number]));
                this.getParentModel().renderToBuffer(poseStack, vc, packedLight, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }
}
