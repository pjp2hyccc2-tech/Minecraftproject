package com.keibacraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * 発馬機 (1頭ぶんの枠) のモデル。
 * 単位は 1/16 ブロック。前 (馬の頭の方向) が -Z、地面が Y=24。
 */
public class StartingGateModel {
    private final ModelPart frame;
    private final ModelPart leftDoor;
    private final ModelPart rightDoor;
    private final ModelPart plate;

    public StartingGateModel(ModelPart root) {
        this.frame = root.getChild("frame");
        this.leftDoor = root.getChild("left_door");
        this.rightDoor = root.getChild("right_door");
        this.plate = root.getChild("plate");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("frame", CubeListBuilder.create()
                // 四隅の柱 (2 x 42 x 2)
                .texOffs(0, 0).addBox(-12.0F, -18.0F, -24.0F, 2.0F, 42.0F, 2.0F)
                .texOffs(0, 0).addBox(10.0F, -18.0F, -24.0F, 2.0F, 42.0F, 2.0F)
                .texOffs(0, 0).addBox(-12.0F, -18.0F, 22.0F, 2.0F, 42.0F, 2.0F)
                .texOffs(0, 0).addBox(10.0F, -18.0F, 22.0F, 2.0F, 42.0F, 2.0F)
                // 左右の仕切り (1 x 16 x 44)
                .texOffs(10, 0).addBox(-12.0F, 2.0F, -22.0F, 1.0F, 16.0F, 44.0F)
                .texOffs(10, 0).addBox(11.0F, 2.0F, -22.0F, 1.0F, 16.0F, 44.0F)
                // 上の横梁: 前後 (24 x 3 x 2)
                .texOffs(0, 64).addBox(-12.0F, -21.0F, -24.0F, 24.0F, 3.0F, 2.0F)
                .texOffs(0, 64).addBox(-12.0F, -21.0F, 22.0F, 24.0F, 3.0F, 2.0F)
                // 上の横梁: 左右 (2 x 3 x 44)
                .texOffs(0, 70).addBox(-12.0F, -21.0F, -22.0F, 2.0F, 3.0F, 44.0F)
                .texOffs(0, 70).addBox(10.0F, -21.0F, -22.0F, 2.0F, 3.0F, 44.0F)
                // 後ろの扉の横棒 (22 x 2 x 1)
                .texOffs(56, 64).addBox(-11.0F, 6.0F, 22.5F, 22.0F, 2.0F, 1.0F)
                .texOffs(56, 64).addBox(-11.0F, 14.0F, 22.5F, 22.0F, 2.0F, 1.0F),
                PartPose.ZERO);
        // 前扉 (10 x 18 x 1)。蝶番は前の柱にある。
        root.addOrReplaceChild("left_door", CubeListBuilder.create()
                        .texOffs(104, 8).addBox(0.0F, 0.0F, -0.5F, 10.0F, 18.0F, 1.0F),
                PartPose.offset(-10.5F, 2.0F, -23.0F));
        root.addOrReplaceChild("right_door", CubeListBuilder.create()
                        .texOffs(104, 8).mirror().addBox(-10.0F, 0.0F, -0.5F, 10.0F, 18.0F, 1.0F),
                PartPose.offset(10.5F, 2.0F, -23.0F));
        // 枠色のプレート (10 x 6 x 1)
        root.addOrReplaceChild("plate", CubeListBuilder.create()
                        .texOffs(104, 0).addBox(-5.0F, -28.0F, -24.0F, 10.0F, 6.0F, 1.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** 扉の開き具合 (0 = 閉, 1 = 全開) */
    public void setOpen(float open) {
        float angle = open * 1.45F;
        this.leftDoor.yRot = angle;
        this.rightDoor.yRot = -angle;
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        this.frame.render(poseStack, consumer, light, overlay);
        this.leftDoor.render(poseStack, consumer, light, overlay);
        this.rightDoor.render(poseStack, consumer, light, overlay);
    }

    public void renderPlate(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, float r, float g, float b) {
        this.plate.render(poseStack, consumer, light, overlay, r, g, b, 1.0F);
    }
}
