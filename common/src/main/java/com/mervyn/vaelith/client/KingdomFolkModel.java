package com.mervyn.vaelith.client;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mervyn.vaelith.entity.HammerSwing;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.entity.Whetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

import java.util.ArrayList;
import java.util.List;

public class KingdomFolkModel extends HierarchicalModel<KingdomFolk> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(Constants.MOD_ID, "kingdom_folk"), "main");
    private static final float FLOOR = 24.016f;
    private static final int UPPER_CAPE = 8;
    private static final int LOWER_CAPE = 9;
    private static final float LAID_OUT = 0.75f;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart beardLong;
    private final ModelPart hairLong2;
    private final ModelPart hairTied2;
    private final ModelPart bodyCoat;
    private final ModelPart bodyCoat2;
    private final ModelPart bodyShawl;
    private final ModelPart bodyShawl2;
    private final ModelPart bodyRobe;
    private final ModelPart bodyRobe2;
    private final ModelPart bodyMantle;
    private final ModelPart bodyMantle2;
    private final ModelPart bodyMantle4;
    private final ModelPart bodyMantle7;
    private final ModelPart bodyMantle8;
    private final ModelPart headVeil2;
    private final ModelPart extraApronCloth;
    private final ModelPart extraApronWaxed;
    private final ModelPart extraApronLeather;
    private final ModelPart extraPouch;
    private final ModelPart extraFlask;
    private final ModelPart extraInk;
    private final ModelPart extraLantern;
    private final ModelPart extraHammer;
    private final ModelPart extraGlassCase;
    private final ModelPart extraStarChart;
    private final ModelPart bodyCoat3;
    private final ModelPart bodyShawl6;
    private final ModelPart bodyRobe3;
    private final ModelPart bodyJacket;
    private final List<ModelPart> laps;
    private final List<ModelPart> tails;
    private final List<ModelPart> cores;
    private final List<Option> options = new ArrayList<>();
    public Look look;

    static final Seat[] SEATS = {
            new Seat(0.14f, -0.04f, 0.17f, 0, -0.04f, new Arm(-1.14f, -0.16f, -0.05f), new Arm(-1.14f, -0.16f, -0.05f)),
            new Seat(0.34f, -0.26f, 0.2f, -0.02f, -0.02f, new Arm(-1.26f, -0.2f, -0.1f), new Arm(-1.26f, -0.2f, -0.1f)),
            new Seat(-0.12f, 0.08f, 0.1f, 0.05f, -0.02f, new Arm(1.02f, 0, 0.08f), new Arm(-1, -0.1f, -0.08f))
    };

    private record Option(ModelPart part, String name) {
    }

    record Arm(float x, float y, float z) {
    }

    record Seat(float lean, float nod, float toes, float nearLeg, float farLeg, Arm near, Arm far) {
    }

    public KingdomFolkModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.beardLong = head.getChild("beard_long");
        this.hairLong2 = head.getChild("hair_long_2");
        this.hairTied2 = head.getChild("hair_tied_2");
        this.bodyCoat = body.getChild("body_coat");
        this.bodyCoat2 = body.getChild("body_coat_2");
        this.bodyShawl = body.getChild("body_shawl");
        this.bodyShawl2 = body.getChild("body_shawl_2");
        this.bodyRobe = body.getChild("body_robe");
        this.bodyRobe2 = body.getChild("body_robe_2");
        this.bodyMantle = body.getChild("body_mantle");
        this.bodyMantle2 = body.getChild("body_mantle_2");
        this.bodyMantle4 = body.getChild("body_mantle_4");
        this.bodyMantle7 = body.getChild("body_mantle_7");
        this.bodyMantle8 = bodyMantle4.getChild("body_mantle_8");
        this.headVeil2 = head.getChild("head_veil_2");
        this.extraApronCloth = body.getChild("extra_apron_cloth");
        this.extraApronWaxed = body.getChild("extra_apron_waxed");
        this.extraApronLeather = body.getChild("extra_apron_leather");
        this.extraPouch = body.getChild("extra_pouch");
        this.extraFlask = body.getChild("extra_flask");
        this.extraInk = body.getChild("extra_ink");
        this.extraLantern = rightArm.getChild("extra_lantern");
        this.extraHammer = rightArm.getChild("extra_hammer");
        this.extraGlassCase = body.getChild("extra_glass_case");
        this.extraStarChart = body.getChild("extra_star_chart");
        this.bodyCoat3 = body.getChild("body_coat_3");
        this.bodyShawl6 = body.getChild("body_shawl_6");
        this.bodyRobe3 = body.getChild("body_robe_3");
        this.bodyJacket = body.getChild("body_jacket");
        this.laps = List.of(bodyCoat, bodyShawl, bodyRobe, extraApronCloth, extraApronWaxed, extraApronLeather, extraPouch, extraFlask, extraInk);
        this.tails = List.of(bodyCoat2, bodyShawl2, bodyRobe2);
        this.cores = List.of(bodyCoat3, bodyShawl6, bodyRobe3);
        options(head, "hair_bald", "hair_cropped", "hair_tied", "hair_tied_2", "hair_long", "hair_long_2", "hair_curly", "beard_short", "beard_long", "head_hood",
                "head_cap", "head_scarf", "head_veil", "head_veil_2", "head_circlet");
        options(body, "head_hood_down", "body_coat", "body_coat_2", "body_coat_3", "body_shawl", "body_shawl_2", "body_shawl_3", "body_shawl_6", "body_robe", "body_robe_2",
                "body_robe_3", "body_jacket", "extra_pouch", "extra_flask", "extra_ink", "extra_apron_cloth", "extra_apron_waxed", "extra_apron_waxed_2",
                "extra_apron_leather", "extra_apron_leather_2", "body_mantle", "body_mantle_2", "body_mantle_3", "body_mantle_4", "body_mantle_7",
                "extra_glass_case", "extra_star_chart");
        options(rightArm, "body_shawl_4", "sleeves_full", "sleeves_gloves", "sleeves_rolled", "extra_lantern", "extra_hammer", "body_mantle_5");
        options(leftArm, "body_shawl_5", "sleeves_full_2", "sleeves_gloves_2", "sleeves_rolled_2", "body_mantle_6");
        options(rightLeg, "legs_boots");
        options(leftLeg, "legs_boots_2");
    }

    private void options(ModelPart parent, String... names) {
        for (String name : names) {
            options.add(new Option(parent.getChild(name), name.replaceFirst("_\\d$", "")));
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        PartDefinition body = parts.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(84, 8).addBox(-2, -11.5f, -2, 4, 3, 4)
                        .texOffs(24, 0).addBox(-4, -9, -2.5f, 8, 9, 5)
                        .texOffs(50, 0).addBox(-5, -10, -3.5f, 10, 3, 7)
                        .texOffs(84, 0).addBox(-4.5f, -2, -3, 9, 2, 6),
                PartPose.offset(0, 13.5f, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3, -7, -3, 6, 7, 6),
                PartPose.offset(0, -10, 0));
        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                        .texOffs(0, 14).addBox(-1.5f, -1, -2, 3, 9, 4)
                        .texOffs(30, 14).addBox(-2, -2, -2.5f, 4, 3, 5, new CubeDeformation(0.1f))
                        .texOffs(48, 14).addBox(-1.5f, 7.75f, -2, 3, 2, 4, new CubeDeformation(-0.25f)),
                PartPose.offset(-5.25f, -7.3f, 0));
        PartDefinition leftArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                        .texOffs(0, 14).mirror().addBox(-1.5f, -1, -2, 3, 9, 4)
                        .texOffs(30, 14).addBox(-2, -2, -2.5f, 4, 3, 5, new CubeDeformation(0.1f))
                        .texOffs(48, 14).addBox(-1.5f, 7.75f, -2, 3, 2, 4, new CubeDeformation(-0.25f)),
                PartPose.offset(5.25f, -7.3f, 0));
        PartDefinition rightLeg = parts.addOrReplaceChild("right_leg", CubeListBuilder.create()
                        .texOffs(14, 14).addBox(-2, 0, -2, 4, 7, 4)
                        .texOffs(100, 8).addBox(-2, 7, -2, 4, 4, 4)
                        .texOffs(62, 14).addBox(-2, 9, -3, 4, 2, 1),
                PartPose.offset(-2, 13, 0));
        PartDefinition leftLeg = parts.addOrReplaceChild("left_leg", CubeListBuilder.create()
                        .texOffs(14, 14).mirror().addBox(-2, 0, -2, 4, 7, 4)
                        .texOffs(100, 8).addBox(-2, 7, -2, 4, 4, 4)
                        .texOffs(62, 14).addBox(-2, 9, -3, 4, 2, 1),
                PartPose.offset(2, 13, 0));
        head.addOrReplaceChild("hair_bald", CubeListBuilder.create()
                        .texOffs(56, 36).addBox(-4, -8, -3, 8, 3, 7, new CubeDeformation(0.05f))
                        .texOffs(56, 47).addBox(-4, -5, -2, 8, 5, 6),
                PartPose.ZERO);
        head.addOrReplaceChild("hair_cropped", CubeListBuilder.create()
                        .texOffs(56, 36).addBox(-4, -8, -3, 8, 2, 7, new CubeDeformation(0.25f))
                        .texOffs(56, 47).addBox(-4, -6, -2, 8, 6, 6),
                PartPose.ZERO);
        head.addOrReplaceChild("hair_tied", CubeListBuilder.create()
                        .texOffs(56, 36).addBox(-4, -8, -3, 8, 2, 7, new CubeDeformation(0.25f))
                        .texOffs(56, 47).addBox(-4, -6, -2, 8, 6, 6),
                PartPose.ZERO);
        head.addOrReplaceChild("hair_tied_2", CubeListBuilder.create()
                        .texOffs(90, 36).addBox(-1.5f, -1, -0.5f, 3, 2, 2)
                        .texOffs(90, 40).addBox(-1, 1, 0, 2, 5, 1),
                PartPose.offset(0, -2, 4));
        head.addOrReplaceChild("hair_long", CubeListBuilder.create()
                        .texOffs(56, 36).addBox(-4, -8, -3, 8, 2, 7, new CubeDeformation(0.25f))
                        .texOffs(56, 47).addBox(-4.5f, -6, -1.5f, 9, 6, 6),
                PartPose.ZERO);
        head.addOrReplaceChild("hair_long_2", CubeListBuilder.create()
                        .texOffs(90, 36).addBox(-4, 0, 0, 8, 6, 1),
                PartPose.offset(0, -1, 3.6f));
        head.addOrReplaceChild("hair_curly", CubeListBuilder.create()
                        .texOffs(56, 36).addBox(-4.5f, -9, -3.5f, 9, 3, 8)
                        .texOffs(56, 47).addBox(-5, -6, -2, 10, 5, 7),
                PartPose.ZERO);
        head.addOrReplaceChild("beard_short", CubeListBuilder.create()
                        .texOffs(114, 0).addBox(-2, -1, -4.1f, 4, 2, 1, new CubeDeformation(0.15f)),
                PartPose.ZERO);
        head.addOrReplaceChild("beard_long", CubeListBuilder.create()
                        .texOffs(114, 0).addBox(-3, 0, -1, 6, 3, 1, new CubeDeformation(0.15f))
                        .texOffs(114, 4).addBox(-2, 3.3f, -1, 4, 3, 1, new CubeDeformation(0.15f)),
                PartPose.offset(0, -1, -3.1f));
        head.addOrReplaceChild("head_hood", CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-4, -8, -4, 8, 1, 8)
                        .texOffs(32, 36).addBox(-3, -9, -3, 6, 1, 6)
                        .texOffs(18, 45).addBox(-3, -7, 3, 6, 7, 1)
                        .texOffs(0, 45).addBox(-4, -7, -4, 1, 7, 8)
                        .texOffs(0, 45).mirror().addBox(3, -7, -4, 1, 7, 8),
                PartPose.ZERO);
        body.addOrReplaceChild("head_hood_down", CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-4, -1, 1.2f, 8, 3, 3, new CubeDeformation(0.05f))
                        .texOffs(24, 36).addBox(-5, -1, -2.5f, 2, 2, 5, new CubeDeformation(0.1f))
                        .texOffs(24, 36).mirror().addBox(3, -1, -2.5f, 2, 2, 5, new CubeDeformation(0.1f)),
                PartPose.offset(0, -10, 0));
        head.addOrReplaceChild("head_cap", CubeListBuilder.create()
                        .texOffs(0, 47).addBox(-4.5f, -10, -3.5f, 9, 2, 8, new CubeDeformation(0.1f))
                        .texOffs(0, 36).addBox(-5, -8, -4, 10, 2, 9, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        head.addOrReplaceChild("head_scarf", CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-4.5f, -9, -3.5f, 9, 3, 8, new CubeDeformation(0.1f))
                        .texOffs(0, 47).addBox(-5, -6, 0, 10, 3, 5, new CubeDeformation(0.1f))
                        .texOffs(34, 36).addBox(5, -4, 1, 1, 4, 2, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        body.addOrReplaceChild("body_coat", CubeListBuilder.create()
                        .texOffs(0, 60).addBox(-5, 0, -0.5f, 10, 7, 4),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("body_coat_2", CubeListBuilder.create()
                        .texOffs(28, 60).addBox(-5, 0, -3.5f, 10, 7, 4, new CubeDeformation(-0.05f)),
                PartPose.offset(0, 0, 3));
        body.addOrReplaceChild("body_coat_3", CubeListBuilder.create()
                        .texOffs(0, 71).addBox(-4.5f, 0, -2.5f, 9, 5, 5),
                PartPose.ZERO);
        body.addOrReplaceChild("body_shawl", CubeListBuilder.create()
                        .texOffs(0, 60).addBox(-5, 0, -0.5f, 10, 5, 4),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("body_shawl_2", CubeListBuilder.create()
                        .texOffs(28, 60).addBox(-5, 0, -3.5f, 10, 5, 4, new CubeDeformation(-0.05f)),
                PartPose.offset(0, 0, 3));
        body.addOrReplaceChild("body_shawl_3", CubeListBuilder.create()
                        .texOffs(28, 71).addBox(-5, -10, -4, 10, 4, 8, new CubeDeformation(0.1f))
                        .texOffs(44, 84).addBox(-3, -5.8f, -4, 6, 3, 1, new CubeDeformation(0.1f))
                        .texOffs(44, 88).addBox(-3, -5.8f, 3, 6, 3, 1, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        body.addOrReplaceChild("body_shawl_6", CubeListBuilder.create()
                        .texOffs(0, 71).addBox(-4.5f, 0, -2.5f, 9, 4, 5),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("body_shawl_4", CubeListBuilder.create()
                        .texOffs(0, 94).addBox(-2.5f, -2.3f, -3, 5, 5, 6, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("body_shawl_5", CubeListBuilder.create()
                        .texOffs(0, 94).mirror().addBox(-2.5f, -2.3f, -3, 5, 5, 6, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        body.addOrReplaceChild("body_robe", CubeListBuilder.create()
                        .texOffs(0, 60).addBox(-5, 0, -0.5f, 10, 7, 4)
                        .texOffs(28, 71).addBox(-5.5f, 7, -1, 11, 2, 4),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("body_robe_2", CubeListBuilder.create()
                        .texOffs(28, 60).addBox(-5, 0, -3.5f, 10, 7, 4, new CubeDeformation(-0.05f))
                        .texOffs(28, 77).addBox(-5.5f, 7, -3, 11, 2, 4),
                PartPose.offset(0, 0, 3));
        body.addOrReplaceChild("body_robe_3", CubeListBuilder.create()
                        .texOffs(0, 71).addBox(-4.5f, 0, -2.5f, 9, 8, 5),
                PartPose.ZERO);
        body.addOrReplaceChild("body_jacket", CubeListBuilder.create()
                        .texOffs(0, 84).addBox(-5, 0, -3.5f, 10, 3, 7),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("sleeves_full", CubeListBuilder.create()
                        .texOffs(64, 17).addBox(-2, 5, -2.5f, 4, 3, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("sleeves_gloves", CubeListBuilder.create()
                        .texOffs(64, 17).addBox(-2, 5, -2.5f, 4, 3, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("sleeves_rolled", CubeListBuilder.create()
                        .texOffs(64, 17).addBox(-2, 2, -2.5f, 4, 2, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("legs_boots", CubeListBuilder.create()
                        .texOffs(48, 20).addBox(-2.2f, 5, -2, 4, 2, 4, new CubeDeformation(0.2f)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("sleeves_full_2", CubeListBuilder.create()
                        .texOffs(64, 17).mirror().addBox(-2, 5, -2.5f, 4, 3, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("sleeves_gloves_2", CubeListBuilder.create()
                        .texOffs(64, 17).mirror().addBox(-2, 5, -2.5f, 4, 3, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("sleeves_rolled_2", CubeListBuilder.create()
                        .texOffs(64, 17).mirror().addBox(-2, 2, -2.5f, 4, 2, 5, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("legs_boots_2", CubeListBuilder.create()
                        .texOffs(48, 20).mirror().addBox(-1.8f, 5, -2, 4, 2, 4, new CubeDeformation(0.2f)),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("extra_lantern", CubeListBuilder.create()
                        .texOffs(112, 16).addBox(-0.5f, 0, -0.5f, 1, 2, 1)
                        .texOffs(116, 8).addBox(-1.5f, 2, -1.5f, 3, 1, 3)
                        .texOffs(112, 19).addBox(-2, 3, -2, 4, 4, 4)
                        .texOffs(92, 22).addBox(-2.5f, 7, -2.5f, 5, 1, 5),
                PartPose.offset(0, 9, 0));
        rightArm.addOrReplaceChild("extra_hammer", CubeListBuilder.create()
                        .texOffs(28, 106).addBox(-0.5f, -0.5f, -8, 1, 1, 10)
                        .texOffs(52, 106).addBox(-1.5f, -0.5f, -8.5f, 3, 4, 3)
                        .texOffs(52, 113).addBox(-1.5f, -2.5f, -7.5f, 3, 2, 1),
                PartPose.offset(0, 8.75f, 0));
        body.addOrReplaceChild("extra_pouch", CubeListBuilder.create()
                        .texOffs(84, 16).addBox(-1.5f, 0, -2, 3, 4, 2),
                PartPose.offset(2.5f, 0, -3.5f));
        body.addOrReplaceChild("extra_flask", CubeListBuilder.create()
                        .texOffs(94, 16).addBox(-1.5f, 0, -2, 3, 4, 2),
                PartPose.offset(2.5f, 0, -3.5f));
        body.addOrReplaceChild("extra_ink", CubeListBuilder.create()
                        .texOffs(104, 16).addBox(-1, 0, -1.8f, 2, 3, 2),
                PartPose.offset(-3, 0, -3.5f));
        body.addOrReplaceChild("extra_apron_cloth", CubeListBuilder.create()
                        .texOffs(0, 27).addBox(-4, 0, -1.1f, 8, 6, 1),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("extra_apron_waxed", CubeListBuilder.create()
                        .texOffs(0, 27).addBox(-4, 0, -1.1f, 8, 7, 1),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("extra_apron_waxed_2", CubeListBuilder.create()
                        .texOffs(30, 22).addBox(-3, -8, -3.3f, 6, 8, 1),
                PartPose.ZERO);
        body.addOrReplaceChild("extra_apron_leather", CubeListBuilder.create()
                        .texOffs(0, 27).addBox(-4, 0, -1.1f, 8, 5, 1),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("extra_apron_leather_2", CubeListBuilder.create()
                        .texOffs(30, 22).addBox(-3, -8, -3.3f, 6, 8, 1),
                PartPose.ZERO);
        body.addOrReplaceChild("body_mantle", CubeListBuilder.create()
                        .texOffs(64, 60).addBox(-5, 0, -0.5f, 10, 9, 4),
                PartPose.offset(0, 0, -3));
        body.addOrReplaceChild("body_mantle_2", CubeListBuilder.create()
                        .texOffs(92, 60).addBox(-5, 0, -3.5f, 10, 9, 4, new CubeDeformation(-0.05f)),
                PartPose.offset(0, 0, 3));
        body.addOrReplaceChild("body_mantle_3", CubeListBuilder.create()
                        .texOffs(64, 97).addBox(-6, -10, -4, 12, 3, 8, new CubeDeformation(0.1f))
                        .texOffs(104, 97).addBox(-2, -7, -3.2f, 4, 7, 1),
                PartPose.ZERO);
        PartDefinition cape = body.addOrReplaceChild("body_mantle_4", CubeListBuilder.create()
                        .texOffs(64, 86).addBox(-6, 0, 0, 12, UPPER_CAPE, 1),
                PartPose.offset(0, -7.5f, 3));
        body.addOrReplaceChild("body_mantle_7", CubeListBuilder.create()
                        .texOffs(64, 73).addBox(-4.5f, 0, -2.5f, 9, 8, 5),
                PartPose.ZERO);
        cape.addOrReplaceChild("body_mantle_8", CubeListBuilder.create()
                        .texOffs(90, 86).addBox(-8, 0, 0, 16, LOWER_CAPE, 2),
                PartPose.offset(0, UPPER_CAPE, 0));
        rightArm.addOrReplaceChild("body_mantle_5", CubeListBuilder.create()
                        .texOffs(92, 73).addBox(-2.5f, -2.3f, -3, 5, 6, 6, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("body_mantle_6", CubeListBuilder.create()
                        .texOffs(92, 73).mirror().addBox(-2.5f, -2.3f, -3, 5, 6, 6, new CubeDeformation(0.1f)),
                PartPose.ZERO);
        head.addOrReplaceChild("head_veil", CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-4, -8, -3.5f, 8, 1, 8, new CubeDeformation(0.05f))
                        .texOffs(32, 36).addBox(-3, -9, -2.5f, 6, 1, 6)
                        .texOffs(0, 45).addBox(-4, -7, -1.6f, 1, 3, 6)
                        .texOffs(0, 45).mirror().addBox(3, -7, -1.6f, 1, 3, 6)
                        .texOffs(14, 45).mirror(false).addBox(-5, -4, -1.6f, 2, 4, 6)
                        .texOffs(14, 45).mirror().addBox(3, -4, -1.6f, 2, 4, 6)
                        .texOffs(30, 45).mirror(false).addBox(-4, -7, 3.3f, 8, 7, 1),
                PartPose.ZERO);
        head.addOrReplaceChild("head_veil_2", CubeListBuilder.create()
                        .texOffs(0, 106).addBox(-6, 0, 0, 12, 9, 1),
                PartPose.offset(0, -1, 4.45f));
        head.addOrReplaceChild("head_circlet", CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-4.5f, -7.5f, -3.5f, 9, 1, 8, new CubeDeformation(0.15f))
                        .texOffs(34, 36).addBox(-1, -10, -4.6f, 2, 4, 1),
                PartPose.ZERO);
        body.addOrReplaceChild("extra_glass_case", CubeListBuilder.create()
                        .texOffs(64, 116).addBox(-3, 0, -3, 6, 5, 3),
                PartPose.offset(0, 0, -3.5f));
        body.addOrReplaceChild("extra_star_chart", CubeListBuilder.create()
                        .texOffs(64, 108).addBox(-3, -1, -2.5f, 6, 2, 2)
                        .texOffs(84, 108).addBox(-3, 1, -1.6f, 6, 6, 1),
                PartPose.offset(0, 0, -3));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha) {
        super.renderToBuffer(poses, new UnitNormals(buffer), light, overlay, red, green, blue, alpha);
    }

    @Override
    public void setupAnim(KingdomFolk entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean lying = entity.isLyingDown();
        boolean robe = "robe".equals(look.worn().get("body"));
        boolean mantle = "mantle".equals(look.worn().get("body"));
        boolean lantern = look.extras().contains("lantern");
        for (Option option : options) {
            option.part().visible = look.wears(option.name()) && !(lying && option.name().equals("extra_lantern"))
                    && (!option.name().equals("extra_hammer") || entity.hasHammer() && !lying);
        }
        rightArm.zRot = 0.08f;
        leftArm.zRot = -0.08f;

        if (lying) {
            root.z = -6;
            rightArm.zRot = 0.05f;
            leftArm.xRot = -0.35f;
            leftArm.yRot = 0.55f;
            leftArm.zRot = -0.05f;
            hairLong2.z -= 0.5f;
            hairTied2.z -= 1.4f;
            headVeil2.z -= 1.2f;
            bodyMantle4.visible = false;
            return;
        }

        float gait = Math.min(limbSwingAmount * 0.9f, robe || mantle ? 0.28f : 0.5f);
        float stride = Mth.cos(limbSwing) * gait;
        float flare = Math.abs(stride) * 1.15f;
        float breath = Mth.sin(ageInTicks * 0.07f);
        rightLeg.xRot = stride;
        leftLeg.xRot = -stride;

        bodyCoat.xRot = -flare;
        bodyShawl.xRot = -flare;
        bodyRobe.xRot = -flare;
        bodyMantle.xRot = -flare;
        bodyCoat2.xRot = flare;
        bodyShawl2.xRot = flare;
        bodyRobe2.xRot = flare;
        bodyMantle2.xRot = flare;
        bodyMantle4.xRot = 0.05f + flare * 0.4f;
        extraApronCloth.xRot = -flare;
        extraApronWaxed.xRot = -flare;
        extraApronLeather.xRot = -flare;
        extraPouch.xRot = -flare;
        extraFlask.xRot = -flare;
        extraInk.xRot = -flare;
        extraGlassCase.xRot = -flare;
        extraStarChart.xRot = -flare;

        body.xRot = 0.1f * gait;
        body.yRot = Mth.cos(limbSwing) * 0.1f * gait;
        head.yRot = Mth.clamp(Mth.wrapDegrees(netHeadYaw) * Mth.DEG_TO_RAD, -0.87f, 0.87f) - body.yRot;
        head.xRot = headPitch * Mth.DEG_TO_RAD - body.xRot;
        rightArm.xRot = -stride * 0.7f + breath * 0.02f;
        leftArm.xRot = stride * 0.7f - breath * 0.02f;
        extraHammer.xRot = 0.5f;

        float partial = ageInTicks - entity.tickCount;
        float work = eased(entity.work(partial));
        if (work > 0) {
            swing(HammerSwing.at(entity.beatAt(partial), entity.strokes()), work);
        }

        float grind = entity.grind(partial);
        Whetting whetting = Whetting.at(entity.whetAt(partial), entity.strokes());
        if (grind > 0) {
            sharpen(whetting, grind);
        }

        float seat = entity.seat(partial);
        if (seat > 0) {
            sit(SEATS[entity.posture()], seat, ageInTicks + entity.idle(), breath, entity.sitsMirrored());
        }

        if (lantern) {
            rightArm.xRot = -1.3f + breath * 0.02f - Mth.sin(attackTime * Mth.PI) * 0.6f;
            rightArm.yRot = -0.25f;
            rightArm.zRot = 0;
            extraLantern.xRot = -rightArm.xRot - body.xRot + Mth.sin(limbSwing * 2) * 0.16f * gait;
        }

        float talk = entity.talk(partial);
        if (talk > 0) {
            talk(talk, Math.max(work, grind), seat, ageInTicks, entity.sitsMirrored());
        }

        dangle(flare, seat, grind * (1 - whetting.look()));
    }

    void dangle(float flare, float seat, float lift) {
        float turn = Math.abs(head.yRot);
        beardLong.xRot = -Math.max(head.xRot + seat * body.xRot, 0) - turn * 0.35f - 0.75f * lift;
        float hang = -head.xRot + Math.abs(head.xRot) * 0.6f + turn * 0.5f;
        hairLong2.xRot = hang + flare * 0.2f;
        hairTied2.xRot = hang + flare * 0.4f;
        float lag = 0.7f * head.yRot;
        float out = headVeil2.z + 0.6f * turn;
        headVeil2.x = -out * Mth.sin(lag);
        headVeil2.z = out * Mth.cos(lag);
        headVeil2.xRot = hang - turn * 0.5f + flare * 0.2f;
        headVeil2.yRot = -lag;
        headVeil2.zRot = head.xRot * Mth.sin(lag) + 0.15f * head.yRot;
    }

    static float eased(float work) {
        return work * work * (2 - work);
    }

    void swing(HammerSwing swing, float work) {
        float resting = swing.resting();
        float lean = mix(swing, 0.1f, -0.02f, 0.13f, 0.12f);
        float twist = mix(swing, 0, 0.22f, -0.05f, 0);
        float feel = Mth.sin(swing.rest() * 9) * resting;
        float glance = Mth.sin(swing.rest() * Mth.TWO_PI) * resting;
        body.xRot = Mth.lerp(work, body.xRot, lean);
        body.yRot = Mth.lerp(work, body.yRot, twist);
        rightArm.xRot = Mth.lerp(work, rightArm.xRot, mix(swing, -1.15f, -2.55f + swing.aim(), -0.88f + swing.aim(), -0.1f));
        rightArm.yRot = Mth.lerp(work, rightArm.yRot, mix(swing, 0.35f, 0, 0.36f, 0));
        rightArm.zRot = Mth.lerp(work, rightArm.zRot, mix(swing, 0, -0.45f, 0, 0.08f) - swing.raised() * (1 - swing.raised()));
        extraHammer.xRot = Mth.lerp(work, extraHammer.xRot, mix(swing, -0.75f, 0.25f, -0.72f, 0.5f));
        float hanging = 1 - work * (1 - resting);
        float pull = 4 * hanging * (1 - hanging);
        float aside = pull - Mth.square(Mth.square(work)) * 4 * resting * (1 - resting);
        rightArm.xRot += 0.5f * pull - 0.3f * aside;
        rightArm.yRot += 0.8f * aside;
        rightArm.zRot += 0.8f * aside * (1 - swing.raised());
        extraHammer.xRot += 0.65f * aside - pull;
        extraHammer.x -= 0.15f * pull + 0.25f * aside;
        if (look.wears("body_mantle")) {
            extraHammer.xRot += 0.6f * work * 4 * resting * (1 - resting);
        }
        leftArm.xRot = Mth.lerp(work, leftArm.xRot, -1.42f - lean + 0.25f * feel);
        leftArm.yRot = Mth.lerp(work, leftArm.yRot, 0.02f - twist);
        leftArm.zRot = Mth.lerp(work, leftArm.zRot, -0.04f);
        head.xRot = Mth.lerp(work, head.xRot, Mth.lerp(resting, 0.34f, -0.12f) - lean);
        head.yRot = Mth.lerp(work, head.yRot, Mth.lerp(resting, 0.3f, 0) - twist - 0.55f * glance);
        leftLeg.xRot = Mth.lerp(work, leftLeg.xRot, -0.2f);
        rightLeg.xRot = Mth.lerp(work, rightLeg.xRot, 0.16f);
        bodyCoat.xRot = Mth.lerp(work, bodyCoat.xRot, -0.23f);
        bodyShawl.xRot = Mth.lerp(work, bodyShawl.xRot, -0.23f);
        extraPouch.xRot = Mth.lerp(work, extraPouch.xRot, -0.23f);
        bodyCoat2.xRot = Mth.lerp(work, bodyCoat2.xRot, 0.23f);
        bodyShawl2.xRot = Mth.lerp(work, bodyShawl2.xRot, 0.23f);
        stride(work);
    }

    void sharpen(Whetting whetting, float grind) {
        float look = whetting.look();
        float lean = Mth.lerp(look, 0.12f, 0.03f);
        float twist = Mth.lerp(look, 0.38f + 0.12f * whetting.slide(), 0.12f);
        float reach = 0.068f * (16 - 16 / this.look.height());
        float lift = 4 * grind * (1 - grind);
        body.xRot = Mth.lerp(grind, body.xRot, lean);
        body.yRot = Mth.lerp(grind, body.yRot, twist);
        rightArm.xRot = Mth.lerp(grind, rightArm.xRot, Mth.lerp(look, -1.275f, -1.5f) + reach) - 0.45f * lift;
        rightArm.yRot = Mth.lerp(grind, rightArm.yRot, Mth.lerp(look, -0.725f, 0));
        rightArm.zRot = Mth.lerp(grind, rightArm.zRot, 0);
        extraHammer.xRot = Mth.lerp(grind, extraHammer.xRot, Mth.lerp(look, -0.61f, 0.45f + 0.12f * whetting.turn())) + 0.5f * lift;
        extraHammer.yRot = grind * look * -0.2f;
        extraHammer.zRot = grind * Mth.PI * (1 - (float) Mth.smoothstep(Mth.clamp(look * 1.5f - 0.5f, 0, 1)));
        leftArm.xRot = Mth.lerp(grind, leftArm.xRot, Mth.lerp(look, -1.541f, -1.7f) + reach) - 0.8f * lift;
        leftArm.yRot = Mth.lerp(grind, leftArm.yRot, Mth.lerp(look, 0.416f, 0.13f));
        leftArm.zRot = Mth.lerp(grind, leftArm.zRot, 0);
        head.xRot = Mth.lerp(grind, head.xRot, Mth.lerp(look, 0.45f, 0.18f) - lean);
        head.yRot = Mth.lerp(grind, head.yRot, Mth.lerp(look, 0.03f, 0.35f) - twist);
        head.zRot = grind * look * 0.1f;
        leftLeg.xRot = Mth.lerp(grind, leftLeg.xRot, -0.2f);
        rightLeg.xRot = Mth.lerp(grind, rightLeg.xRot, 0.16f);
        laps.forEach(part -> part.xRot = Mth.lerp(grind, part.xRot, -0.23f));
        tails.forEach(part -> part.xRot = Mth.lerp(grind, part.xRot, 0.23f));
        stride(grind);
    }

    private void stride(float work) {
        bodyMantle.xRot = Mth.lerp(work, bodyMantle.xRot, -0.32f);
        bodyMantle2.xRot = Mth.lerp(work, bodyMantle2.xRot, 0.16f);
        bodyMantle4.xRot = Mth.lerp(work, bodyMantle4.xRot, 0.114f);
    }

    void sit(Seat sitting, float seat, float time, float breath, boolean mirrored) {
        float bench = 8 / look.height();
        float shift = swell(time * 0.0105f);
        float side = mirrored ? -1 : 1;
        float fold = 0.18f + (float) Math.acos((0.5f + bench) / 11.18f);
        float nearFold = fold + sitting.nearLeg() + 0.02f * shift;
        float farFold = fold + sitting.farLeg() - 0.02f * shift;
        stretch(mirrored ? leftLeg : rightLeg, seat, nearFold, bench, side * sitting.toes());
        stretch(mirrored ? rightLeg : leftLeg, seat, farFold, bench, -side * sitting.toes());
        ModelPart upper = nearFold >= farFold ^ mirrored ? rightLeg : leftLeg;
        float knees = seat * Math.max(nearFold, farFold);

        float lean = seat * (sitting.lean() + 0.015f * breath + 0.02f * shift);
        body.xRot = Mth.lerp(seat, body.xRot, 0) + lean;
        body.zRot = -side * 0.02f * shift * seat;
        body.y = Mth.lerp(seat, 13.5f, FLOOR - bench - 0.05f - Math.max(lean, -3 * lean));
        body.z = seat * (bench + 1.5f);
        head.xRot += seat * (sitting.nod() + 0.03f * swell(time * 0.023f));
        head.yRot += seat * 0.12f * swell(time * 0.017f);
        head.zRot = side * 0.02f * shift * seat;

        for (ModelPart part : laps) {
            float out = part.z < -3 ? 2.8f : 2.3f;
            place(part, seat, upper.y - out * Mth.sin(knees) - 0.4f * Mth.cos(knees), upper.z - out * Mth.cos(knees) + 0.4f * Mth.sin(knees));
            part.xRot = Mth.lerp(seat, part.xRot, -knees - body.xRot);
        }
        extraPouch.x -= 2.5f * seat;
        extraFlask.x -= 2.5f * seat;
        float sweep = Math.min(seat * 7, 1);
        for (ModelPart part : tails) {
            place(part, seat, body.y - 0.45f, body.z + 3);
            part.xRot = Mth.lerp(sweep, part.xRot, Mth.HALF_PI - body.xRot);
            part.xScale = 1 - 0.1f * sweep;
            part.zScale = 1 - 0.85f * sweep;
        }
        for (ModelPart part : cores) {
            part.y -= 0.35f * sweep;
            part.yScale = 1 - 0.95f * sweep;
        }
        bodyJacket.y -= 2.95f * seat;

        float gather = Math.min(Mth.sqrt(2 * seat), 1);
        place(bodyMantle, gather, upper.y - 2.3f * Mth.sin(knees) - 0.4f * Mth.cos(knees), upper.z - 2.3f * Mth.cos(knees) + 0.4f * Mth.sin(knees));
        bodyMantle.xRot = Mth.lerp(seat, bodyMantle.xRot, -Math.max(nearFold, farFold)) - lean;
        bodyMantle.xScale = 1 + 0.16f * seat;
        bodyMantle2.xRot *= 1 - gather;
        for (ModelPart part : List.of(bodyMantle2, bodyMantle7)) {
            part.y -= 0.35f * gather;
            part.yScale = 1 - 0.95f * gather;
        }
        drape(seat, gather, FLOOR - bench - 0.1f);

        float sway = 0.015f * breath + 0.02f * shift;
        rest(mirrored ? leftArm : rightArm, seat, look.wears("body_mantle") ? sitting.far() : sitting.near(), side, sway);
        rest(mirrored ? rightArm : leftArm, seat, sitting.far(), -side, sway);
    }

    private void drape(float seat, float gather, float bench) {
        float drop = bench - body.y - bodyMantle4.y * Mth.cos(body.xRot) + bodyMantle4.z * Mth.sin(body.xRot);
        float slant = bodyMantle4.xRot + body.xRot;
        float fall = UPPER_CAPE * Mth.cos(slant);
        bodyMantle4.yScale = Math.min(1, drop / fall);
        float left = Math.max(drop - fall, 0);
        float flat = (float) Math.acos(Math.min(left / (LOWER_CAPE * LAID_OUT), 1)) - slant;
        float out = Mth.clamp((seat - 0.45f) / 0.55f, 0, 1);
        bodyMantle8.xRot = gather * gather * gather * flat;
        bodyMantle8.xScale = 1 - 0.1f * seat;
        bodyMantle8.yScale = Mth.lerp(out, 1 - 0.85f * gather, LAID_OUT) / bodyMantle4.yScale;
        bodyMantle8.zScale = 1 - 0.5f * gather;
    }

    void talk(float talk, float busy, float seat, float time, boolean mirrored) {
        boolean right = seat > 0 && mirrored;
        ModelPart hand = right ? rightArm : leftArm;
        float side = right ? -1 : 1;
        float free = talk * (1 - busy);
        hand.xRot = Mth.lerp(free, hand.xRot, -0.95f - 0.55f * seat + Mth.sin(time * 0.22f) * 0.18f);
        hand.yRot = Mth.lerp(free, hand.yRot, side * (0.1f + Mth.sin(time * 0.11f) * 0.15f));
        hand.zRot = Mth.lerp(free, hand.zRot, side * -0.12f);
        head.xRot += Mth.sin(time * 0.3f) * 0.06f * talk;
    }

    private static void stretch(ModelPart leg, float seat, float fold, float bench, float toes) {
        float angle = seat * fold;
        leg.xRot = Mth.lerp(seat, leg.xRot, -fold);
        leg.yRot = seat * toes;
        leg.y += 11 - 11 * Mth.cos(angle) - 2 * Mth.sin(angle);
        leg.z = seat * (bench - 0.3f - 2 * Mth.cos(fold));
    }

    private void place(ModelPart part, float seat, float y, float z) {
        float cos = Mth.cos(body.xRot);
        float sin = Mth.sin(body.xRot);
        part.y = Mth.lerp(seat, part.y, (y - body.y) * cos + (z - body.z) * sin);
        part.z = Mth.lerp(seat, part.z, (z - body.z) * cos - (y - body.y) * sin);
    }

    private static void rest(ModelPart arm, float seat, Arm to, float side, float sway) {
        arm.xRot = Mth.lerp(seat, arm.xRot, to.x() - sway);
        arm.yRot = Mth.lerp(seat, arm.yRot, side * to.y());
        arm.zRot = Mth.lerp(seat, arm.zRot, side * to.z());
    }

    private static float swell(float x) {
        float sin = Mth.sin(x);
        return sin * (1.5f - 0.5f * sin * sin);
    }

    private static float mix(HammerSwing swing, float ready, float up, float hit, float rest) {
        return Mth.lerp(swing.resting(), ready + (up - ready) * swing.raised() + (hit - ready) * swing.struck(), rest);
    }
}
