package com.keibacraft.client.render;

import com.keibacraft.KeibaCraft;
import com.keibacraft.client.ClientSetup;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.entity.StartingGateEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 発馬機の描画 */
public class StartingGateRenderer extends EntityRenderer<StartingGateEntity> {
    private static final ResourceLocation TEXTURE = KeibaCraft.id("textures/entity/starting_gate.png");
    private final StartingGateModel model;

    public StartingGateRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new StartingGateModel(context.bakeLayer(ClientSetup.GATE_LAYER));
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(StartingGateEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        this.model.setOpen(Mth.lerp(partialTick, entity.openProgressO, entity.openProgress));
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.model.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);
        int rgb = RaceUtil.frameColor(entity.getFrame());
        this.model.renderPlate(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY,
                ((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(StartingGateEntity entity) {
        return TEXTURE;
    }
}
