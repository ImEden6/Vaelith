package com.mervyn.vaelith.client;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.entity.BronzeSentinel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class BronzeSentinelModel extends HierarchicalModel<BronzeSentinel> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "bronze_sentinel"), "main");
    private static final float RAISE_END = 0.7f;
    private static final float FALL_START = 0.875f;
    private static final float STRIKE_END = 0.3f;
    private static final float LIFT_END = 0.65f;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart frontCloth;
    private final ModelPart backCloth;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart halberd;
    private final ModelPart pole;
    private final ModelPart axe;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private float slam;
    private float swing;
    private boolean heavySwing;

    public BronzeSentinelModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        this.frontCloth = body.getChild("front_cloth");
        this.backCloth = body.getChild("back_cloth");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
        this.rightForearm = rightArm.getChild("right_forearm");
        this.leftForearm = leftArm.getChild("left_forearm");
        this.halberd = rightForearm.getChild("halberd");
        this.pole = halberd.getChild("pole");
        this.axe = pole.getChild("axe");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        PartDefinition body = parts.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(8, 0).addBox(-9, -19, -7, 18, 12, 13)
                        .texOffs(28, 25).addBox(-7, -8.5f, -6, 14, 5, 11)
                        .texOffs(0, 77).addBox(-6.5f, -4, -4, 13, 4, 8)
                        .texOffs(64, 65).addBox(-5, -13, -8, 10, 10, 3)
                        .texOffs(84, 0).addBox(-6, -18, 6, 12, 13, 5),
                PartPose.offset(0, 8, 0));
        body.addOrReplaceChild("collar", CubeListBuilder.create()
                        .texOffs(16, 64).addBox(-7, 0, 0, 14, 3, 10),
                PartPose.offsetAndRotation(0, -20.5f, -3.5f, -0.22f, 0, 0));
        body.addOrReplaceChild("wheel", CubeListBuilder.create()
                        .texOffs(90, 65).addBox(-6, -6, 0, 12, 12, 1),
                PartPose.offset(0, -11, 10.9f));
        body.addOrReplaceChild("front_cloth", CubeListBuilder.create()
                        .texOffs(108, 89).addBox(-4, 0, -1, 8, 9, 1),
                PartPose.offset(0, -3, -6));
        body.addOrReplaceChild("back_cloth", CubeListBuilder.create()
                        .texOffs(42, 77).addBox(-5, 0, 0, 10, 11, 1),
                PartPose.offset(0, -4, 4.1f));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(64, 78).addBox(-3, -7, -4, 6, 7, 5)
                        .texOffs(67, 22).addBox(-2, -11, -4, 4, 4, 3)
                        .texOffs(67, 0).addBox(-1, -5, -5, 2, 5, 1)
                        .texOffs(113, 26).addBox(-1, -12.9f, -6.1f, 2, 2, 4)
                        .texOffs(0, 89).addBox(-3.5f, -9.1f, -1.2f, 7, 9, 2),
                PartPose.offset(0, -15, -6));
        head.addOrReplaceChild("right_hood", CubeListBuilder.create()
                        .texOffs(8, 0).addBox(-1, 0, -5, 2, 6, 4),
                PartPose.offsetAndRotation(0, -12.2f, -1, 0, 0, 0.58f));
        head.addOrReplaceChild("right_cheek", CubeListBuilder.create()
                        .texOffs(8, 25).addBox(-1, 0, -5, 1, 8, 9),
                PartPose.offsetAndRotation(-3.6f, -7.9f, -1.3f, 0, 0, -0.09f));
        head.addOrReplaceChild("left_hood", CubeListBuilder.create()
                        .texOffs(8, 0).mirror().addBox(-1, 0, -5, 2, 6, 4),
                PartPose.offsetAndRotation(0, -12.2f, -1, 0, 0, -0.58f));
        head.addOrReplaceChild("left_cheek", CubeListBuilder.create()
                        .texOffs(8, 25).mirror().addBox(0, 0, -5, 1, 8, 9),
                PartPose.offsetAndRotation(3.6f, -7.9f, -1.3f, 0, 0, 0.09f));
        head.addOrReplaceChild("nape", CubeListBuilder.create()
                        .texOffs(86, 78).addBox(-3, -1, 0, 6, 2, 9),
                PartPose.offsetAndRotation(0, -11.7f, -2.5f, -0.7f, 0, 0));
        head.addOrReplaceChild("lame", CubeListBuilder.create()
                        .texOffs(18, 89).addBox(-5, -1.5f, -1, 10, 2, 8),
                PartPose.offsetAndRotation(0, -9, 0, -0.85f, 0, 0));
        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                        .texOffs(101, 35).addBox(-3, -2, -3, 6, 10, 6),
                PartPose.offsetAndRotation(-12, -15, -1, -0.65f, 0, 0.12f));
        rightArm.addOrReplaceChild("right_pauldron", CubeListBuilder.create()
                        .texOffs(73, 18).addBox(-5, -5, -5.5f, 9, 6, 11)
                        .texOffs(78, 89).addBox(-4, -7, -4, 7, 2, 8)
                        .texOffs(78, 51).addBox(-4.5f, 0, -4.5f, 8, 5, 9),
                PartPose.offsetAndRotation(-0.5f, -1.5f, 0, 0, 0, -0.28f));
        PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
                        .texOffs(50, 49).addBox(-3.5f, 0, -3.5f, 7, 8, 7)
                        .texOffs(3, 42).addBox(-2.5f, 8, -2.5f, 5, 5, 5),
                PartPose.offsetAndRotation(0, 8, 0, -0.9f, 0, 0));
        PartDefinition leftArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                        .texOffs(101, 35).mirror().addBox(-3, -2, -3, 6, 10, 6),
                PartPose.offsetAndRotation(12, -15, -1, -0.05f, 0, -0.12f));
        leftArm.addOrReplaceChild("left_pauldron", CubeListBuilder.create()
                        .texOffs(73, 18).mirror().addBox(-4, -5, -5.5f, 9, 6, 11)
                        .texOffs(78, 89).mirror().addBox(-3, -7, -4, 7, 2, 8)
                        .texOffs(78, 51).mirror().addBox(-3.5f, 0, -4.5f, 8, 5, 9),
                PartPose.offsetAndRotation(0.5f, -1.5f, 0, 0, 0, 0.28f));
        leftArm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
                        .texOffs(50, 49).mirror().addBox(-3.5f, 0, -3.5f, 7, 8, 7)
                        .texOffs(3, 42).mirror().addBox(-2.5f, 8, -2.5f, 5, 5, 5),
                PartPose.offsetAndRotation(0, 8, 0, -0.35f, 0, 0));
        PartDefinition halberd = rightForearm.addOrReplaceChild("halberd", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 10.5f, 0, 1.55f, 0, -0.12f));
        PartDefinition pole = halberd.addOrReplaceChild("pole", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1, -24, -1, 2, 41, 2)
                        .texOffs(102, 18).addBox(-1.5f, 14, -1.5f, 3, 4, 3),
                PartPose.offset(0, 6.6f, 0));
        PartDefinition axe = pole.addOrReplaceChild("axe", CubeListBuilder.create()
                        .texOffs(114, 14).addBox(-1.5f, -4, -2, 3, 8, 4)
                        .texOffs(57, 0).addBox(-1, -4, -5, 2, 7, 3)
                        .texOffs(70, 0).addBox(-0.5f, -8, -10, 1, 16, 6, new CubeDeformation(-0.25f, 0, 0))
                        .texOffs(118, 0).addBox(-0.5f, -10, -1, 1, 6, 2),
                PartPose.offsetAndRotation(0, -24, 0, 0, 0.7f, 0));
        axe.addOrReplaceChild("beak", CubeListBuilder.create()
                        .texOffs(19, 25).addBox(-0.5f, -1.5f, 2, 1, 3, 4),
                PartPose.offsetAndRotation(0, -1.5f, 0, 0, 0.8f, 0));
        PartDefinition rightLeg = parts.addOrReplaceChild("right_leg", CubeListBuilder.create()
                        .texOffs(0, 56).addBox(-3.5f, 0, -3, 7, 8, 6)
                        .texOffs(17, 41).addBox(-4.5f, 13, -6.5f, 9, 4, 11),
                PartPose.offset(-5.5f, 7, 0));
        rightLeg.addOrReplaceChild("right_greave", CubeListBuilder.create()
                        .texOffs(71, 35).addBox(-4, 0, -4, 8, 9, 7),
                PartPose.offsetAndRotation(0, 6, -1, 0.18f, 0, 0));
        PartDefinition leftLeg = parts.addOrReplaceChild("left_leg", CubeListBuilder.create()
                        .texOffs(0, 56).mirror().addBox(-3.5f, 0, -3, 7, 8, 6)
                        .texOffs(17, 41).mirror().addBox(-4.5f, 13, -6.5f, 9, 4, 11),
                PartPose.offset(5.5f, 7, 0));
        leftLeg.addOrReplaceChild("left_greave", CubeListBuilder.create()
                        .texOffs(71, 35).mirror().addBox(-4, 0, -4, 8, 9, 7),
                PartPose.offsetAndRotation(0, 6, -1, 0.18f, 0, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void prepareMobModel(BronzeSentinel entity, float limbSwing, float limbSwingAmount, float partialTick) {
        slam = Mth.clamp((entity.windupTicks() - 1 + partialTick) / (BronzeSentinel.SLAM_WINDUP - 2), 0, 1);
        int swingTicks = entity.swingTicks();
        swing = swingTicks > 0 ? Mth.clamp((BronzeSentinel.SWING_TICKS - 1 - swingTicks + partialTick) / (BronzeSentinel.SWING_TICKS - 1), 0, 1) : 1;
        heavySwing = entity.heavySwing();
    }

    @Override
    public void setupAnim(BronzeSentinel entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float step = Mth.cos(limbSwing * 0.6662f) * limbSwingAmount;
        float stride = step * 1.05f;
        rightLeg.xRot = stride;
        leftLeg.xRot = -stride;
        float sway = stride * 0.25f;
        rightArm.xRot -= sway;
        halberd.xRot += sway;
        leftArm.xRot += stride * 0.5f;
        body.yRot = step * 0.06f;
        body.zRot = Mth.cos(ageInTicks * 0.05f) * 0.01f;
        if (swing < STRIKE_END) {
            chop(heavySwing ? 1 : Mth.sin(swing / STRIKE_END * Mth.HALF_PI));
        } else {
            chop(ease((1 - swing) / (1 - STRIKE_END)));
        }
        if (heavySwing) {
            hit(ease((LIFT_END - swing) / (LIFT_END - STRIKE_END)));
        }
        if (slam > 0) {
            raise(ease(slam / RAISE_END));
            float fall = Math.max(0, (slam - FALL_START) / (1 - FALL_START));
            hit(fall * fall);
        }
        head.xRot = headPitch * Mth.DEG_TO_RAD - body.xRot;
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD - body.yRot;
        frontCloth.xRot = Math.min(rightLeg.xRot, leftLeg.xRot) - body.xRot;
        backCloth.xRot = Math.max(rightLeg.xRot, leftLeg.xRot) - body.xRot;
    }

    private void raise(float amount) {
        turn(body, amount, -0.08f, 0.32f, 0);
        turn(rightArm, amount, -1.1f, -0.33f, -0.66f);
        turn(rightForearm, amount, -1.22f, 0, 0);
        turn(halberd, amount, 2.16f, 0, 0.4f);
        turn(leftArm, amount, -1.03f, 0.29f, 0.25f);
        turn(leftForearm, amount, -0.25f, 0, 0);
        turn(axe, amount, 0, 0.35f, 0);
        turn(rightLeg, amount, 0.15f, 0, 0);
        turn(leftLeg, amount, -0.15f, 0, 0);
        pole.y = Mth.lerp(amount, pole.y, 3.5f);
    }

    private void hit(float amount) {
        turn(body, amount, 0.44f, -0.41f, 0);
        turn(rightArm, amount, -1.16f, 0.14f, -1.4f);
        turn(rightForearm, amount, -0.13f, 0, 0);
        turn(halberd, amount, 1.95f, 0, 0.29f);
        turn(leftArm, amount, -1.31f, 0.38f, -0.38f);
        turn(leftForearm, amount, -0.51f, 0, 0.7f);
        turn(axe, amount, 0, 0.65f, 0);
        turn(rightLeg, amount, 0.35f, 0, 0);
        turn(leftLeg, amount, -0.35f, 0, 0);
        pole.y = Mth.lerp(amount, pole.y, -8);
    }

    private void chop(float amount) {
        turn(body, amount, 0.2f, -0.3f, 0);
        turn(rightArm, amount, -0.66f, 0.16f, 0.2f);
        turn(rightForearm, amount, 0, 0, 0);
        turn(halberd, amount, 2.27f, 0, 0);
        turn(leftArm, amount, 0.35f, 0, -0.15f);
        turn(leftForearm, amount, -0.5f, 0, 0);
        turn(axe, amount, 0, 0, 0);
        pole.y = Mth.lerp(amount, pole.y, -6);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void turn(ModelPart part, float amount, float x, float y, float z) {
        part.xRot = Mth.lerp(amount, part.xRot, x);
        part.yRot = Mth.lerp(amount, part.yRot, y);
        part.zRot = Mth.lerp(amount, part.zRot, z);
    }
}
