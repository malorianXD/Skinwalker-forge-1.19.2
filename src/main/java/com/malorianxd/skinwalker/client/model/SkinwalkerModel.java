package com.malorianxd.skinwalker.client.model;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.entity.SkinwalkerAttackType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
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
import org.jetbrains.annotations.NotNull;

/**
 * Custom multi-part hierarchical 3D model for the Skinwalker (~2.85 blocks to skull crown, ~3.1 with crooked antlers).
 * Zero inheritance from HumanoidModel / ZombieModel.
 *
 * Hierarchy:
 * root -> hips -> (waist_pelt, right_thigh -> right_shin -> right_paw, left_thigh -> left_shin -> left_paw,
 *                  torso -> ribs -> (pelt, neck -> head -> (right_horn, left_horn, jaw),
 *                                    right_upper_arm -> right_forearm -> right_hand,
 *                                    left_upper_arm -> left_forearm -> left_hand))
 */
public class SkinwalkerModel extends HierarchicalModel<SkinwalkerEntity> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(SkinwalkerMod.MOD_ID, "skinwalker"), "main");

    private final ModelPart root;
    private final ModelPart hips;
    private final ModelPart waistPelt;
    private final ModelPart torso;
    private final ModelPart ribs;
    private final ModelPart pelt;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart rightUpperArm;
    private final ModelPart rightForearm;
    private final ModelPart rightHand;
    private final ModelPart leftUpperArm;
    private final ModelPart leftForearm;
    private final ModelPart leftHand;
    private final ModelPart rightThigh;
    private final ModelPart rightShin;
    private final ModelPart rightPaw;
    private final ModelPart leftThigh;
    private final ModelPart leftShin;
    private final ModelPart leftPaw;

    private float partialTick = 0.0F;

    public SkinwalkerModel(ModelPart root) {
        this.root = root.getChild("root");
        this.hips = this.root.getChild("hips");
        this.waistPelt = this.hips.getChild("waist_pelt");
        this.torso = this.hips.getChild("torso");
        this.ribs = this.torso.getChild("ribs");
        this.pelt = this.ribs.getChild("pelt");
        this.neck = this.ribs.getChild("neck");
        this.head = this.neck.getChild("head");
        this.jaw = this.head.getChild("jaw");
        this.rightUpperArm = this.ribs.getChild("right_upper_arm");
        this.rightForearm = this.rightUpperArm.getChild("right_forearm");
        this.rightHand = this.rightForearm.getChild("right_hand");
        this.leftUpperArm = this.ribs.getChild("left_upper_arm");
        this.leftForearm = this.leftUpperArm.getChild("left_forearm");
        this.leftHand = this.leftForearm.getChild("left_hand");
        this.rightThigh = this.hips.getChild("right_thigh");
        this.rightShin = this.rightThigh.getChild("right_shin");
        this.rightPaw = this.rightShin.getChild("right_paw");
        this.leftThigh = this.hips.getChild("left_thigh");
        this.leftShin = this.leftThigh.getChild("left_shin");
        this.leftPaw = this.leftShin.getChild("left_paw");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition meshRoot = meshdefinition.getRoot();
        PartDefinition pd_root = meshRoot.addOrReplaceChild("root",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition pd_hips = pd_root.addOrReplaceChild("hips",
                CubeListBuilder.create()
                        .texOffs(28, 38).addBox(-4.0F, -1.5F, -2.0F, 8F, 4F, 4F)
                        .texOffs(92, 46).addBox(-4.5F, -1.0F, -2.5F, 9F, 2F, 5F, new CubeDeformation(-0.1F))
                        .texOffs(50, 73).addBox(-1.0F, 1.0F, 1.8F, 2F, 3F, 2F, new CubeDeformation(-0.15F)),
                PartPose.offset(0.0F, -20.5F, 0.5F));

        pd_hips.addOrReplaceChild("waist_pelt",
                CubeListBuilder.create()
                        .texOffs(0, 38).addBox(-4.6F, -1.5F, -2.6F, 9F, 3F, 5F, new CubeDeformation(0.15F))
                        .texOffs(52, 46).addBox(-3.0F, 1.0F, -2.8F, 6F, 7F, 1F, new CubeDeformation(0.05F))
                        .texOffs(82, 27).addBox(-3.5F, 1.0F, 2.0F, 7F, 8F, 1F, new CubeDeformation(0.05F))
                        .texOffs(112, 15).addBox(-5.0F, 1.0F, -1.5F, 1F, 7F, 4F, new CubeDeformation(0.05F))
                        .texOffs(0, 27).addBox(4.0F, 1.0F, -1.5F, 1F, 7F, 4F, new CubeDeformation(0.05F)),
                PartPose.offset(0.0F, 0.5F, 0.0F));

        PartDefinition pd_torso = pd_hips.addOrReplaceChild("torso",
                CubeListBuilder.create()
                        .texOffs(52, 27).addBox(-3.0F, -7.5F, -1.6F, 6F, 7F, 3F)
                        .texOffs(108, 73).addBox(-1.0F, -2.5F, 1.3F, 2F, 2F, 2F, new CubeDeformation(-0.15F))
                        .texOffs(116, 73).addBox(-1.0F, -5.0F, 1.4F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(0, 78).addBox(-1.0F, -7.5F, 1.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, 0.0F, 0.34F, 0.0F, 0.0F));

        PartDefinition pd_ribs = pd_torso.addOrReplaceChild("ribs",
                CubeListBuilder.create()
                        .texOffs(60, 0).addBox(-4.5F, -8.5F, -2.0F, 9F, 9F, 5F)
                        .texOffs(98, 27).addBox(-1.0F, -8.5F, -3.1F, 2F, 8F, 1F, new CubeDeformation(0.05F))
                        .texOffs(98, 54).addBox(-5.2F, -7.8F, -3.2F, 5F, 1F, 5F, new CubeDeformation(0.1F))
                        .texOffs(0, 61).addBox(0.2F, -7.8F, -3.2F, 5F, 1F, 5F, new CubeDeformation(0.1F))
                        .texOffs(20, 61).addBox(-5.1F, -5.8F, -3.1F, 5F, 1F, 5F, new CubeDeformation(0.05F))
                        .texOffs(40, 61).addBox(0.1F, -5.8F, -3.1F, 5F, 1F, 5F, new CubeDeformation(0.05F))
                        .texOffs(60, 61).addBox(-4.7F, -3.8F, -2.9F, 4F, 1F, 5F, new CubeDeformation(0.05F))
                        .texOffs(78, 61).addBox(0.7F, -3.8F, -2.9F, 4F, 1F, 5F, new CubeDeformation(0.05F))
                        .texOffs(64, 67).addBox(-4.1F, -1.8F, -2.6F, 4F, 1F, 4F)
                        .texOffs(80, 67).addBox(0.1F, -1.8F, -2.6F, 4F, 1F, 4F)
                        .texOffs(66, 54).addBox(-6.0F, -9.2F, -2.2F, 12F, 2F, 4F)
                        .texOffs(18, 54).addBox(-5.0F, -8.8F, 2.3F, 3F, 5F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(28, 54).addBox(2.0F, -8.8F, 2.3F, 3F, 5F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(110, 67).addBox(-1.0F, -9.2F, 2.6F, 2F, 2F, 3F, new CubeDeformation(-0.1F))
                        .texOffs(0, 73).addBox(-1.0F, -7.2F, 3.0F, 2F, 2F, 3F, new CubeDeformation(-0.05F))
                        .texOffs(10, 73).addBox(-1.0F, -5.2F, 3.2F, 2F, 2F, 3F)
                        .texOffs(20, 73).addBox(-1.0F, -3.2F, 2.9F, 2F, 2F, 3F, new CubeDeformation(-0.05F))
                        .texOffs(8, 78).addBox(-1.0F, -1.2F, 2.4F, 2F, 2F, 2F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.14F, 0.0F, 0.0F));

        pd_ribs.addOrReplaceChild("pelt",
                CubeListBuilder.create()
                        .texOffs(10, 27).addBox(-7.0F, -1.2F, -3.0F, 14F, 3F, 7F, new CubeDeformation(0.2F))
                        .texOffs(70, 27).addBox(-5.5F, 1.5F, 2.6F, 5F, 9F, 1F, new CubeDeformation(0.15F))
                        .texOffs(76, 15).addBox(0.5F, 1.5F, 2.6F, 5F, 11F, 1F, new CubeDeformation(0.15F))
                        .texOffs(66, 46).addBox(-2.5F, 1.5F, 3.3F, 5F, 7F, 1F, new CubeDeformation(0.1F))
                        .texOffs(28, 15).addBox(-8.0F, -0.5F, -2.5F, 2F, 6F, 6F, new CubeDeformation(0.15F))
                        .texOffs(44, 15).addBox(6.0F, -0.5F, -2.5F, 2F, 6F, 6F, new CubeDeformation(0.15F))
                        .texOffs(78, 46).addBox(-4.0F, 0.5F, -3.3F, 2F, 7F, 1F, new CubeDeformation(0.05F))
                        .texOffs(58, 73).addBox(2.0F, 0.5F, -3.3F, 3F, 4F, 1F, new CubeDeformation(0.05F)),
                PartPose.offset(0.0F, -8.8F, 0.2F));

        PartDefinition pd_neck = pd_ribs.addOrReplaceChild("neck",
                CubeListBuilder.create()
                        .texOffs(60, 15).addBox(-2.0F, -7.8F, -1.8F, 4F, 8F, 4F)
                        .texOffs(84, 46).addBox(-2.3F, -7.0F, -2.0F, 1F, 7F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(88, 46).addBox(1.3F, -7.0F, -2.0F, 1F, 7F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(16, 78).addBox(-1.0F, -2.2F, 1.6F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(24, 78).addBox(-1.0F, -4.6F, 1.7F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(32, 78).addBox(-1.0F, -7.0F, 1.6F, 2F, 2F, 2F, new CubeDeformation(-0.15F)),
                PartPose.offsetAndRotation(0.0F, -8.5F, -0.2F, 0.46F, 0.0F, 0.0F));

        PartDefinition pd_head = pd_neck.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 15).addBox(-3.5F, -5.8F, -3.5F, 7F, 5F, 7F)
                        .texOffs(74, 73).addBox(-4.0F, -4.8F, -4.4F, 8F, 2F, 2F, new CubeDeformation(0.05F))
                        .texOffs(40, 78).addBox(-3.2F, -3.5F, -3.8F, 2F, 2F, 2F, new CubeDeformation(-0.05F))
                        .texOffs(48, 78).addBox(1.2F, -3.5F, -3.8F, 2F, 2F, 2F, new CubeDeformation(-0.05F))
                        .texOffs(110, 61).addBox(-4.0F, -2.2F, -3.6F, 2F, 2F, 4F, new CubeDeformation(-0.1F))
                        .texOffs(0, 67).addBox(2.0F, -2.2F, -3.6F, 2F, 2F, 4F, new CubeDeformation(-0.1F))
                        .texOffs(0, 54).addBox(-2.0F, -2.8F, -8.5F, 4F, 2F, 5F)
                        .texOffs(0, 82).addBox(-1.5F, -2.6F, -9.2F, 3F, 2F, 1F)
                        .texOffs(48, 82).addBox(-1.8F, -1.0F, -8.3F, 4F, 1F, 1F, new CubeDeformation(-0.15F))
                        .texOffs(32, 82).addBox(-1.9F, -1.2F, -7.2F, 1F, 2F, 1F, new CubeDeformation(-0.22F))
                        .texOffs(36, 82).addBox(0.9F, -1.2F, -7.2F, 1F, 2F, 1F, new CubeDeformation(-0.22F))
                        .texOffs(56, 78).addBox(-1.9F, -1.0F, -6.2F, 1F, 1F, 3F, new CubeDeformation(-0.18F))
                        .texOffs(64, 78).addBox(0.9F, -1.0F, -6.2F, 1F, 1F, 3F, new CubeDeformation(-0.18F))
                        .texOffs(52, 38).addBox(-3.8F, -5.9F, 1.2F, 8F, 5F, 3F, new CubeDeformation(0.15F))
                        .texOffs(96, 61).addBox(-3.0F, -1.2F, 2.8F, 6F, 5F, 1F, new CubeDeformation(0.1F)),
                PartPose.offsetAndRotation(0.0F, -7.5F, -0.4F, -0.9F, 0.0F, 0.0F));

        pd_head.addOrReplaceChild("right_horn",
                CubeListBuilder.create()
                        .texOffs(32, 67).addBox(-1.0F, -4.4F, -1.0F, 2F, 4F, 2F, new CubeDeformation(-0.15F))
                        .texOffs(120, 78).addBox(-1.3F, -7.2F, -0.4F, 1F, 3F, 1F, new CubeDeformation(0.1F))
                        .texOffs(66, 82).addBox(-2.5F, -5.0F, -1.0F, 2F, 1F, 1F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(-2.8F, -5.2F, 0.2F, -0.52F, -0.22F, -0.42F));

        pd_head.addOrReplaceChild("left_horn",
                CubeListBuilder.create()
                        .texOffs(40, 67).addBox(-1.0F, -4.4F, -1.0F, 2F, 4F, 2F, new CubeDeformation(-0.15F))
                        .texOffs(124, 78).addBox(0.3F, -7.2F, -0.4F, 1F, 3F, 1F, new CubeDeformation(0.1F))
                        .texOffs(72, 82).addBox(0.5F, -5.0F, -1.0F, 2F, 1F, 1F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(2.8F, -5.2F, 0.2F, -0.52F, 0.22F, 0.42F));

        pd_head.addOrReplaceChild("jaw",
                CubeListBuilder.create()
                        .texOffs(94, 73).addBox(-2.6F, -0.4F, -1.2F, 5F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(74, 38).addBox(-1.8F, 0.2F, -6.6F, 4F, 2F, 6F, new CubeDeformation(-0.12F))
                        .texOffs(96, 67).addBox(-1.5F, -0.4F, -4.5F, 3F, 1F, 4F)
                        .texOffs(58, 82).addBox(-1.6F, -0.8F, -6.4F, 3F, 1F, 1F, new CubeDeformation(-0.15F))
                        .texOffs(40, 82).addBox(-1.7F, -1.0F, -5.2F, 1F, 2F, 1F, new CubeDeformation(-0.24F))
                        .texOffs(44, 82).addBox(0.7F, -1.0F, -5.2F, 1F, 2F, 1F, new CubeDeformation(-0.24F)),
                PartPose.offsetAndRotation(0.0F, -0.6F, -1.6F, 0.18F, 0.0F, 0.0F));

        PartDefinition pd_right_upper_arm = pd_ribs.addOrReplaceChild("right_upper_arm",
                CubeListBuilder.create()
                        .texOffs(20, 46).addBox(-2.0F, -1.5F, -2.0F, 4F, 4F, 4F)
                        .texOffs(88, 15).addBox(-1.5F, 2.0F, -1.5F, 3F, 9F, 3F),
                PartPose.offsetAndRotation(-6.5F, -7.8F, 0.0F, -0.15F, 0.0F, 0.14F));

        PartDefinition pd_right_forearm = pd_right_upper_arm.addOrReplaceChild("right_forearm",
                CubeListBuilder.create()
                        .texOffs(72, 78).addBox(-1.0F, -1.0F, 0.8F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(88, 0).addBox(-1.4F, 0.0F, -1.4F, 3F, 11F, 3F),
                PartPose.offsetAndRotation(0.0F, 10.6F, 0.0F, -0.52F, 0.0F, 0.0F));

        pd_right_forearm.addOrReplaceChild("right_hand",
                CubeListBuilder.create()
                        .texOffs(12, 67).addBox(-1.6F, 0.0F, -1.2F, 3F, 4F, 2F)
                        .texOffs(48, 67).addBox(-1.6F, 3.6F, -1.2F, 1F, 5F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(58, 54).addBox(-0.5F, 3.6F, -1.4F, 1F, 6F, 1F, new CubeDeformation(-0.08F))
                        .texOffs(52, 67).addBox(0.6F, 3.6F, -1.2F, 1F, 5F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(66, 73).addBox(1.2F, 1.5F, -1.4F, 1F, 4F, 1F, new CubeDeformation(-0.12F)),
                PartPose.offsetAndRotation(0.0F, 10.6F, -0.2F, 0.15F, 0.0F, 0.0F));

        PartDefinition pd_left_upper_arm = pd_ribs.addOrReplaceChild("left_upper_arm",
                CubeListBuilder.create()
                        .texOffs(36, 46).addBox(-2.0F, -1.5F, -2.0F, 4F, 4F, 4F)
                        .texOffs(100, 15).addBox(-1.5F, 2.0F, -1.5F, 3F, 9F, 3F),
                PartPose.offsetAndRotation(6.5F, -7.8F, 0.0F, -0.15F, 0.0F, -0.14F));

        PartDefinition pd_left_forearm = pd_left_upper_arm.addOrReplaceChild("left_forearm",
                CubeListBuilder.create()
                        .texOffs(80, 78).addBox(-1.0F, -1.0F, 0.8F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                        .texOffs(100, 0).addBox(-1.4F, 0.0F, -1.4F, 3F, 11F, 3F),
                PartPose.offsetAndRotation(0.0F, 10.6F, 0.0F, -0.52F, 0.0F, 0.0F));

        pd_left_forearm.addOrReplaceChild("left_hand",
                CubeListBuilder.create()
                        .texOffs(22, 67).addBox(-1.4F, 0.0F, -1.2F, 3F, 4F, 2F)
                        .texOffs(56, 67).addBox(-1.6F, 3.6F, -1.2F, 1F, 5F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(62, 54).addBox(-0.5F, 3.6F, -1.4F, 1F, 6F, 1F, new CubeDeformation(-0.08F))
                        .texOffs(60, 67).addBox(0.6F, 3.6F, -1.2F, 1F, 5F, 1F, new CubeDeformation(-0.1F))
                        .texOffs(70, 73).addBox(-2.2F, 1.5F, -1.4F, 1F, 4F, 1F, new CubeDeformation(-0.12F)),
                PartPose.offsetAndRotation(0.0F, 10.6F, -0.2F, 0.15F, 0.0F, 0.0F));

        PartDefinition pd_right_thigh = pd_hips.addOrReplaceChild("right_thigh",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.0F, -1.0F, -2.5F, 4F, 10F, 5F)
                        .texOffs(38, 54).addBox(-2.5F, -0.5F, -2.0F, 1F, 3F, 4F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(-3.6F, 0.5F, 0.0F, -0.38F, 0.0F, 0.0F));

        PartDefinition pd_right_shin = pd_right_thigh.addOrReplaceChild("right_shin",
                CubeListBuilder.create()
                        .texOffs(30, 73).addBox(-1.4F, -1.2F, -2.4F, 3F, 3F, 2F, new CubeDeformation(-0.12F))
                        .texOffs(36, 0).addBox(-1.5F, 0.0F, -1.5F, 3F, 12F, 3F)
                        .texOffs(88, 78).addBox(-1.0F, 10.5F, 1.0F, 2F, 2F, 2F, new CubeDeformation(-0.15F)),
                PartPose.offsetAndRotation(0.0F, 8.6F, 0.4F, 0.92F, 0.0F, 0.0F));

        pd_right_shin.addOrReplaceChild("right_paw",
                CubeListBuilder.create()
                        .texOffs(94, 38).addBox(-1.8F, -0.3F, -4.5F, 4F, 2F, 6F)
                        .texOffs(8, 82).addBox(-1.8F, 0.2F, -6.5F, 1F, 1F, 2F, new CubeDeformation(0.05F))
                        .texOffs(96, 78).addBox(-0.5F, 0.2F, -7.2F, 1F, 1F, 3F, new CubeDeformation(0.05F))
                        .texOffs(14, 82).addBox(0.9F, 0.2F, -6.5F, 1F, 1F, 2F, new CubeDeformation(0.05F)),
                PartPose.offsetAndRotation(0.0F, 11.4F, -0.4F, -0.54F, 0.0F, 0.0F));

        PartDefinition pd_left_thigh = pd_hips.addOrReplaceChild("left_thigh",
                CubeListBuilder.create()
                        .texOffs(18, 0).addBox(-2.0F, -1.0F, -2.5F, 4F, 10F, 5F)
                        .texOffs(48, 54).addBox(1.5F, -0.5F, -2.0F, 1F, 3F, 4F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(3.6F, 0.5F, 0.0F, -0.38F, 0.0F, 0.0F));

        PartDefinition pd_left_shin = pd_left_thigh.addOrReplaceChild("left_shin",
                CubeListBuilder.create()
                        .texOffs(40, 73).addBox(-1.6F, -1.2F, -2.4F, 3F, 3F, 2F, new CubeDeformation(-0.12F))
                        .texOffs(48, 0).addBox(-1.5F, 0.0F, -1.5F, 3F, 12F, 3F)
                        .texOffs(104, 78).addBox(-1.0F, 10.5F, 1.0F, 2F, 2F, 2F, new CubeDeformation(-0.15F)),
                PartPose.offsetAndRotation(0.0F, 8.6F, 0.4F, 0.92F, 0.0F, 0.0F));

        pd_left_shin.addOrReplaceChild("left_paw",
                CubeListBuilder.create()
                        .texOffs(0, 46).addBox(-2.2F, -0.3F, -4.5F, 4F, 2F, 6F)
                        .texOffs(20, 82).addBox(-1.9F, 0.2F, -6.5F, 1F, 1F, 2F, new CubeDeformation(0.05F))
                        .texOffs(112, 78).addBox(-0.5F, 0.2F, -7.2F, 1F, 1F, 3F, new CubeDeformation(0.05F))
                        .texOffs(26, 82).addBox(0.8F, 0.2F, -6.5F, 1F, 1F, 2F, new CubeDeformation(0.05F)),
                PartPose.offsetAndRotation(0.0F, 11.4F, -0.4F, -0.54F, 0.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public @NotNull ModelPart root() {
        return this.root;
    }

    @Override
    public void prepareMobModel(@NotNull SkinwalkerEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
        this.partialTick = partialTick;
    }

    @Override
    public void setupAnim(
            @NotNull SkinwalkerEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch
    ) {
        this.root.getAllParts().forEach(ModelPart::resetPose);

        float move = Math.min(1.0F, limbSwingAmount);
        float quad = entity.getQuadrupedBlend(this.partialTick);
        float biped = 1.0F - quad;
        float breath = Mth.sin(ageInTicks * 0.11F);
        float tremor = Mth.sin(ageInTicks * 1.9F) * 0.015F;

        float headYawRad = netHeadYaw * Mth.DEG_TO_RAD;
        float headPitchRad = headPitch * Mth.DEG_TO_RAD;

        // Subtle head tilt twitch while idle/stalking
        float headSnap = (Mth.sin(ageInTicks * 0.17F) > 0.94F) ? Mth.sin(ageInTicks * 1.4F) * 0.22F : 0.0F;

        // --- 1. BASE BIPEDAL HUNCHED STALK ---
        float stride = limbSwing * 0.72F;
        float walkBob = Mth.abs(Mth.sin(stride)) * 1.8F * move;

        float bipedHipsY = -20.5F + walkBob + breath * 0.35F;
        float bipedHipsZ = 0.5F;
        float bipedHipsXRot = 0.06F * move;
        float bipedTorsoXRot = 0.34F + 0.06F * breath + 0.09F * move;
        float bipedTorsoZRot = Mth.sin(stride) * 0.09F * move;
        float bipedTorsoYRot = Mth.cos(stride) * 0.11F * move;
        float bipedRibsXRot = 0.14F + 0.04F * breath;
        float bipedNeckXRot = 0.46F + 0.04F * breath;
        float bipedHeadXRot = -0.90F + headPitchRad * 0.65F;

        // Bipedal legs
        float bLegSwing = Mth.sin(stride) * 0.55F * move;
        float bRightThighX = -0.38F + bLegSwing;
        float bLeftThighX = -0.38F - bLegSwing;
        float bRightShinX = 0.92F - Math.max(0.0F, bLegSwing) * 0.45F;
        float bLeftShinX = 0.92F - Math.max(0.0F, -bLegSwing) * 0.45F;
        float bRightPawX = -0.54F - bLegSwing * 0.25F;
        float bLeftPawX = -0.54F + bLegSwing * 0.25F;

        // Long dangling arms swaying heavily out of phase
        float bRightArmX = -0.15F - Mth.sin(stride) * 0.48F * move + 0.04F * breath;
        float bLeftArmX = -0.15F + Mth.sin(stride) * 0.48F * move - 0.04F * breath;
        float bRightForeX = -0.52F - Math.max(0.0F, Mth.sin(stride)) * 0.22F * move;
        float bLeftForeX = -0.52F - Math.max(0.0F, -Mth.sin(stride)) * 0.22F * move;
        float bHandX = 0.15F;

        // --- 2. QUADRUPED GALLOP (torso horizontal, bounding limbs) ---
        float gallop = limbSwing * 1.15F;
        float gallopSin = Mth.sin(gallop);
        float gallopCos = Mth.cos(gallop);

        float quadHipsY = -16.8F - gallopSin * 2.2F * move;
        float quadHipsZ = 5.5F;
        float quadHipsXRot = 0.18F + gallopCos * 0.22F * move;
        float quadTorsoXRot = 1.02F - gallopCos * 0.16F * move;
        float quadRibsXRot = 0.20F + gallopSin * 0.08F * move;
        float quadNeckXRot = -0.92F - gallopCos * 0.12F * move;
        float quadHeadXRot = -0.44F + headPitchRad * 0.55F;

        float qRightArmX = -1.58F + Mth.sin(gallop + 0.2F) * 0.72F * move;
        float qLeftArmX = -1.58F + Mth.sin(gallop - 0.25F) * 0.72F * move;
        float qRightForeX = -0.25F - Math.max(0.0F, Mth.cos(gallop + 0.2F)) * 0.55F * move;
        float qLeftForeX = -0.25F - Math.max(0.0F, Mth.cos(gallop - 0.25F)) * 0.55F * move;
        float qHandX = 0.85F; // flatten paws slightly toward ground during gallop

        float qRightThighX = -0.42F - Mth.sin(gallop + 0.15F) * 0.88F * move;
        float qLeftThighX = -0.42F - Mth.sin(gallop - 0.2F) * 0.88F * move;
        float qRightShinX = 1.08F + Math.max(0.0F, Mth.sin(gallop + 0.15F)) * 0.45F * move;
        float qLeftShinX = 1.08F + Math.max(0.0F, Mth.sin(gallop - 0.2F)) * 0.45F * move;
        float qRightPawX = -0.60F;
        float qLeftPawX = -0.60F;

        // Blend biped <-> quadruped
        this.hips.y = Mth.lerp(quad, bipedHipsY, quadHipsY);
        this.hips.z = Mth.lerp(quad, bipedHipsZ, quadHipsZ);
        this.hips.xRot = Mth.lerp(quad, bipedHipsXRot, quadHipsXRot);

        this.torso.xRot = Mth.lerp(quad, bipedTorsoXRot, quadTorsoXRot);
        this.torso.yRot = bipedTorsoYRot * biped;
        this.torso.zRot = bipedTorsoZRot * biped;

        this.ribs.xRot = Mth.lerp(quad, bipedRibsXRot, quadRibsXRot);
        this.neck.xRot = Mth.lerp(quad, bipedNeckXRot, quadNeckXRot);
        this.neck.yRot = headYawRad * 0.45F;

        this.head.xRot = Mth.lerp(quad, bipedHeadXRot, quadHeadXRot);
        this.head.yRot = headYawRad * 0.55F;
        this.head.zRot = headSnap + tremor;

        this.rightUpperArm.xRot = Mth.lerp(quad, bRightArmX, qRightArmX);
        this.rightUpperArm.zRot = Mth.lerp(quad, 0.14F, 0.08F);
        this.rightForearm.xRot = Mth.lerp(quad, bRightForeX, qRightForeX);
        this.rightHand.xRot = Mth.lerp(quad, bHandX, qHandX);

        this.leftUpperArm.xRot = Mth.lerp(quad, bLeftArmX, qLeftArmX);
        this.leftUpperArm.zRot = Mth.lerp(quad, -0.14F, -0.08F);
        this.leftForearm.xRot = Mth.lerp(quad, bLeftForeX, qLeftForeX);
        this.leftHand.xRot = Mth.lerp(quad, bHandX, qHandX);

        this.rightThigh.xRot = Mth.lerp(quad, bRightThighX, qRightThighX);
        this.rightShin.xRot = Mth.lerp(quad, bRightShinX, qRightShinX);
        this.rightPaw.xRot = Mth.lerp(quad, bRightPawX, qRightPawX);

        this.leftThigh.xRot = Mth.lerp(quad, bLeftThighX, qLeftThighX);
        this.leftShin.xRot = Mth.lerp(quad, bLeftShinX, qLeftShinX);
        this.leftPaw.xRot = Mth.lerp(quad, bLeftPawX, qLeftPawX);

        // Trailing pelt sway
        this.waistPelt.xRot = 0.08F + move * (0.28F + 0.45F * quad) + Mth.sin(ageInTicks * 0.15F) * 0.04F;
        this.pelt.xRot = move * 0.16F * quad + 0.03F * breath;

        // Animated lower jaw
        float jawOpen = entity.getJawOpenAmount(this.partialTick);
        this.jaw.xRot = 0.08F + jawOpen * 0.85F + Math.max(0.0F, breath) * 0.05F;

        // --- 3. ATTACK ANIMATIONS ---
        SkinwalkerAttackType attack = entity.getAttackType();
        if (attack == SkinwalkerAttackType.CLAW_SWIPE && entity.getAttackTicks() > 0) {
            float p = entity.getAttackProgress(this.partialTick);
            applyClawSwipeAnim(p);
        } else if (attack == SkinwalkerAttackType.POUNCE && entity.getAttackTicks() > 0) {
            float p = entity.getAttackProgress(this.partialTick);
            applyPounceAnim(p);
        }

        // --- 4. PHASE 2 STEPPED JOINT CALIBRATION (elapsed ticks 19 -> 45) ---
        if (entity.getTransformTicks() > 0) {
            float elapsed = entity.getTransformElapsed(this.partialTick);
            if (elapsed >= SkinwalkerEntity.TRANSFORM_PHASE1_END) {
                // Quantized steps snapping sharply every ~5 ticks (ticks 19..45 -> 6 discrete alignment steps)
                int stepIdx = Mth.clamp((int) ((elapsed - 19.0F) / 5.0F), 0, 5);
                float align = stepIdx / 5.0F;
                float remaining = 1.0F - align;
                float microSnap = remaining * Mth.sin(ageInTicks * 4.0F) * 0.06F;

                this.hips.y = Mth.lerp(align, -12.0F, this.hips.y);

                // Strongly contorted initial joint offsets snapping toward combat pose
                this.torso.xRot = Mth.lerp(align, 1.18F, this.torso.xRot) + microSnap;
                this.torso.zRot = Mth.lerp(align, -0.32F, this.torso.zRot);
                this.torso.yRot = Mth.lerp(align, 0.28F, this.torso.yRot);

                this.neck.xRot = Mth.lerp(align, 0.82F, this.neck.xRot);
                this.neck.zRot = Mth.lerp(align, 0.85F, 0.0F) + microSnap;

                this.head.xRot = Mth.lerp(align, 0.70F, this.head.xRot);
                this.head.zRot = Mth.lerp(align, -0.45F, this.head.zRot);

                this.rightUpperArm.xRot = Mth.lerp(align, -0.95F, this.rightUpperArm.xRot);
                this.rightUpperArm.zRot = Mth.lerp(align, 0.65F, this.rightUpperArm.zRot);
                this.leftUpperArm.xRot = Mth.lerp(align, -0.45F, this.leftUpperArm.xRot);
                this.leftUpperArm.zRot = Mth.lerp(align, -0.35F, this.leftUpperArm.zRot);

                this.rightForearm.xRot = Mth.lerp(align, 1.10F, this.rightForearm.xRot);
                this.leftForearm.xRot = Mth.lerp(align, 1.10F, this.leftForearm.xRot);

                this.rightShin.xRot = Mth.lerp(align, 1.52F, this.rightShin.xRot);
                this.leftShin.xRot = Mth.lerp(align, 0.35F, this.leftShin.xRot);

                if (elapsed >= SkinwalkerEntity.TRANSFORM_ROAR_TICK) {
                    // Tick 40+: jaw realigns and rips wide open in a roar!
                    this.jaw.xRot = 0.94F + Mth.sin(ageInTicks * 2.8F) * 0.06F;
                    this.jaw.yRot = 0.0F;
                    this.jaw.zRot = 0.0F;
                } else {
                    // Skewed, dislocated lower jaw snapping straight over ticks 19-39
                    this.jaw.xRot = Mth.lerp(align, 0.55F, 0.14F);
                    this.jaw.yRot = Mth.lerp(align, 0.34F, 0.0F);
                    this.jaw.zRot = Mth.lerp(align, -0.22F, 0.0F);
                }
            }
        }
    }

    private void applyClawSwipeAnim(float p) {
        if (p < 0.32F) {
            // Pull both arms high & back in a telegraph windup
            float t = p / 0.32F;
            this.torso.yRot -= t * 0.35F;
            this.torso.xRot -= t * 0.14F;
            this.rightUpperArm.xRot = Mth.lerp(t, this.rightUpperArm.xRot, -1.95F);
            this.rightUpperArm.zRot = Mth.lerp(t, this.rightUpperArm.zRot, 0.65F);
            this.leftUpperArm.xRot = Mth.lerp(t, this.leftUpperArm.xRot, -1.75F);
            this.leftUpperArm.zRot = Mth.lerp(t, this.leftUpperArm.zRot, -0.58F);
        } else if (p < 0.68F) {
            // Violent double-claw slash across front!
            float t = (p - 0.32F) / 0.36F;
            this.torso.yRot += Mth.lerp(t, -0.35F, 0.42F);
            this.torso.xRot += t * 0.24F;
            this.rightUpperArm.xRot = Mth.lerp(t, -1.95F, -0.68F);
            this.rightUpperArm.yRot = Mth.lerp(t, -0.35F, 0.55F);
            this.rightUpperArm.zRot = Mth.lerp(t, 0.65F, -0.32F);
            this.rightForearm.xRot = -0.35F;

            this.leftUpperArm.xRot = Mth.lerp(t, -1.75F, -0.78F);
            this.leftUpperArm.yRot = Mth.lerp(t, 0.35F, -0.52F);
            this.leftUpperArm.zRot = Mth.lerp(t, -0.58F, 0.28F);
            this.leftForearm.xRot = -0.35F;
        } else {
            // Follow-through ease back to stance
            float t = (p - 0.68F) / 0.32F;
            this.torso.yRot = Mth.lerp(t, 0.42F, 0.0F);
            this.rightUpperArm.xRot = Mth.lerp(t, -0.68F, -0.15F);
            this.leftUpperArm.xRot = Mth.lerp(t, -0.78F, -0.15F);
        }
    }

    private void applyPounceAnim(float p) {
        if (p < 0.34F) {
            // Coiled crouch before leap
            float t = p / 0.34F;
            this.hips.y = Mth.lerp(t, this.hips.y, -11.5F);
            this.torso.xRot = Mth.lerp(t, this.torso.xRot, 1.18F);
            this.neck.xRot = Mth.lerp(t, this.neck.xRot, -0.98F);
            this.rightThigh.xRot = Mth.lerp(t, this.rightThigh.xRot, -1.15F);
            this.leftThigh.xRot = Mth.lerp(t, this.leftThigh.xRot, -1.15F);
            this.rightShin.xRot = Mth.lerp(t, this.rightShin.xRot, 1.65F);
            this.leftShin.xRot = Mth.lerp(t, this.leftShin.xRot, 1.65F);
            this.rightUpperArm.xRot = Mth.lerp(t, this.rightUpperArm.xRot, -1.35F);
            this.leftUpperArm.xRot = Mth.lerp(t, this.leftUpperArm.xRot, -1.35F);
            this.jaw.xRot = Mth.lerp(t, this.jaw.xRot, 0.85F);
        } else {
            // Airborne outstretched predator lunge!
            this.hips.y = -18.0F;
            this.torso.xRot = 1.25F;
            this.neck.xRot = -1.12F;
            this.head.xRot = -0.25F;
            this.rightUpperArm.xRot = -2.35F;
            this.rightUpperArm.zRot = 0.32F;
            this.leftUpperArm.xRot = -2.35F;
            this.leftUpperArm.zRot = -0.32F;
            this.rightForearm.xRot = -0.18F;
            this.leftForearm.xRot = -0.18F;
            this.rightThigh.xRot = 0.65F;
            this.leftThigh.xRot = 0.65F;
            this.rightShin.xRot = 0.38F;
            this.leftShin.xRot = 0.38F;
            this.jaw.xRot = 0.94F;
        }
    }
}
