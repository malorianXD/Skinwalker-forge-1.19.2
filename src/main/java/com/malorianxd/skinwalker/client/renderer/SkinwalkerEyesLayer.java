package com.malorianxd.skinwalker.client.renderer;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.client.model.SkinwalkerModel;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * Emissive layer painting dim predatory yellow-white pinpoint eyes deep inside
 * the hollowed sockets of the Skinwalker skull when in true form.
 */
public class SkinwalkerEyesLayer extends EyesLayer<SkinwalkerEntity, SkinwalkerModel> {
    private static final RenderType SKINWALKER_EYES =
            RenderType.eyes(new ResourceLocation(SkinwalkerMod.MOD_ID, "textures/entity/skinwalker_eyes.png"));

    public SkinwalkerEyesLayer(RenderLayerParent<SkinwalkerEntity, SkinwalkerModel> parent) {
        super(parent);
    }

    @Override
    public @NotNull RenderType renderType() {
        return SKINWALKER_EYES;
    }

    @Override
    public void render(
            @NotNull PoseStack poseStack,
            @NotNull MultiBufferSource buffer,
            int packedLight,
            @NotNull SkinwalkerEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float partialTicks,
            float ageInTicks,
            float netHeadYaw,
            float headPitch
    ) {
        if (entity.isDisguised()) {
            return;
        }
        if (entity.getTransformTicks() > 0 && entity.getTransformElapsed(partialTicks) < SkinwalkerEntity.TRANSFORM_PHASE1_END) {
            return;
        }
        super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch);
    }
}
