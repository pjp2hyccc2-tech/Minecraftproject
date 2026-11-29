package com.keibacraft.client.render;

import com.keibacraft.KeibaCraft;
import com.keibacraft.core.RaceUtil;
import com.keibacraft.entity.JockeyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** NPC騎手の描画: 体 + 勝負服 (地色・柄) + 枠色の帽子 */
public class JockeyRenderer extends HumanoidMobRenderer<JockeyEntity, JockeyRenderer.JockeyModel> {
    private static final ResourceLocation BASE = KeibaCraft.id("textures/entity/jockey/jockey.png");
    private static final ResourceLocation SILK_BASE = KeibaCraft.id("textures/entity/jockey/silk_base.png");
    private static final ResourceLocation CAP = KeibaCraft.id("textures/entity/jockey/cap.png");
    private static final ResourceLocation[] PATTERNS = new ResourceLocation[JockeyEntity.PATTERN_COUNT];

    static {
        for (int i = 0; i < PATTERNS.length; i++) {
            PATTERNS[i] = KeibaCraft.id("textures/entity/jockey/silk_pattern_" + i + ".png");
        }
    }

    public JockeyRenderer(EntityRendererProvider.Context context) {
        super(context, new JockeyModel(context.bakeLayer(ModelLayers.PLAYER)), 0.35F);
        this.addLayer(new SilksLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(JockeyEntity entity) {
        return BASE;
    }

    @Override
    protected void scale(JockeyEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.9F, 0.9F, 0.9F);
    }

    /** レース中は前傾姿勢 (しゃがみポーズ) にする */
    public static class JockeyModel extends HumanoidModel<JockeyEntity> {
        public JockeyModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(JockeyEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
            this.crouching = entity.isRacingPose();
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        }
    }

    private static class SilksLayer extends RenderLayer<JockeyEntity, JockeyModel> {
        SilksLayer(RenderLayerParent<JockeyEntity, JockeyModel> parent) {
            super(parent);
        }

        private void pass(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, ResourceLocation texture, int rgb) {
            float r = ((rgb >> 16) & 255) / 255.0F;
            float g = ((rgb >> 8) & 255) / 255.0F;
            float b = (rgb & 255) / 255.0F;
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
            this.getParentModel().renderToBuffer(poseStack, vc, light, overlay, r, g, b, 1.0F);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, JockeyEntity jockey,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (jockey.isInvisible()) return;
            int overlay = LivingEntityRenderer.getOverlayCoords(jockey, 0.0F);
            this.pass(poseStack, buffer, packedLight, overlay, SILK_BASE, jockey.getSilkBaseColor());
            this.pass(poseStack, buffer, packedLight, overlay, PATTERNS[jockey.getSilkPattern()], jockey.getSilkPatternColor());
            this.pass(poseStack, buffer, packedLight, overlay, CAP, RaceUtil.frameColor(jockey.getFrame()));
        }
    }
}
