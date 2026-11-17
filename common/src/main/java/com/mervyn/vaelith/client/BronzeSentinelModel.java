package com.mervyn.vaelith.client;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.entity.BronzeSentinel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class BronzeSentinelModel extends HierarchicalModel<BronzeSentinel> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "bronze_sentinel"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private float slam;
    private float swing;

    public BronzeSentinelModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        PartDefinition body = parts.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7, -16, -4, 14, 14, 8)
                        .texOffs(44, 16).addBox(-5, -3, -3, 10, 5, 6)
                        .texOffs(92, 0).addBox(-2, -13, -4.5f, 4, 4, 1),
                PartPose.offset(0, 6, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(44, 0).addBox(-4, -8, -4, 8, 8, 8)
                        .texOffs(76, 0).addBox(-1, -11, -3, 2, 3, 6),
                PartPose.offset(0, -16, 0));
        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                        .texOffs(0, 22).addBox(-3, -2, -3, 6, 16, 6)
                        .texOffs(44, 27).addBox(-4, -3, -4, 7, 5, 8),
                PartPose.offset(-10, -13, 0));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                        .texOffs(0, 22).mirror().addBox(-3, -2, -3, 6, 16, 6)
                        .texOffs(44, 27).mirror().addBox(-3, -3, -4, 7, 5, 8),
                PartPose.offset(10, -13, 0));
        rightArm.addOrReplaceChild("halberd", CubeListBuilder.create()
                        .texOffs(120, 0).addBox(-1, -22, -1, 2, 34, 2)
                        .texOffs(76, 9).addBox(-0.5f, -21, -7, 1, 9, 6)
                        .texOffs(108, 0).addBox(-0.5f, -19, 1, 1, 3, 3)
                        .texOffs(102, 0).addBox(-0.5f, -28, -1, 1, 6, 2),
                PartPose.offset(0, 12, -1));
        parts.addOrReplaceChild("right_leg", CubeListBuilder.create()
                        .texOffs(24, 22).addBox(-2.5f, 0, -2.5f, 5, 15, 5)
                        .texOffs(0, 44).addBox(-3, 15, -4, 6, 3, 8),
                PartPose.offset(-4, 6, 0));
        parts.addOrReplaceChild("left_leg", CubeListBuilder.create()
                        .texOffs(24, 22).mirror().addBox(-2.5f, 0, -2.5f, 5, 15, 5)
                        .texOffs(0, 44).mirror().addBox(-3, 15, -4, 6, 3, 8),
                PartPose.offset(4, 6, 0));
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void prepareMobModel(BronzeSentinel entity, float limbSwing, float limbSwingAmount, float partialTick) {
        int slamTicks = entity.slamTicks();
        slam = slamTicks > 0 ? 1.0f - Math.max(0, slamTicks - partialTick) / BronzeSentinel.SLAM_WINDUP : 0;
        int swingTicks = entity.swingTicks();
        swing = swingTicks > 0 ? Math.max(0, swingTicks - partialTick) / BronzeSentinel.SWING_TICKS : 0;
    }

    @Override
    public void setupAnim(BronzeSentinel entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;
        float stride = Mth.cos(limbSwing * 0.45f) * 0.9f * limbSwingAmount;
        rightLeg.xRot = stride;
        leftLeg.xRot = -stride;
        rightArm.xRot = -stride * 0.4f;
        leftArm.xRot = stride * 0.6f;
        body.yRot = Mth.cos(limbSwing * 0.45f) * 0.06f * limbSwingAmount;
        body.zRot = Mth.cos(ageInTicks * 0.05f) * 0.01f;
        if (slam > 0) {
            float lift = Mth.sin(slam * Mth.HALF_PI);
            rightArm.xRot = -2.7f * lift;
            leftArm.xRot = -2.7f * lift;
            rightArm.zRot = 0.25f * lift;
            leftArm.zRot = -0.25f * lift;
            body.xRot = -0.18f * lift;
            head.xRot -= 0.2f * lift;
        } else if (swing > 0) {
            float arc = Mth.sin(swing * Mth.PI);
            rightArm.xRot = -2.2f * swing + 1.2f * (1 - swing) * arc;
            leftArm.xRot = -1.4f * swing;
            body.yRot += 0.3f * arc;
        }
    }
}
