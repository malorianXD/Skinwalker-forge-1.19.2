package com.malorianxd.skinwalker.client.renderer;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.client.model.SkinwalkerModel;
import com.malorianxd.skinwalker.entity.DisguiseType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;

/**
 * Dual-form renderer:
 * - While disguised (and during first 30% of reveal transform), renders a vanilla forest animal
 *   (Wolf, Sheep, Cow, or Fox) synced with the Skinwalker's stare, unnatural head twitches,
 *   and violent bone-stretching distortion as the reveal starts.
 * - In true form, renders the custom hierarchical 3D SkinwalkerModel (~2.9 blocks tall)
 *   plus the glowing pinpoint EyesLayer.
 */
public class SkinwalkerRenderer extends MobRenderer<SkinwalkerEntity, SkinwalkerModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(SkinwalkerMod.MOD_ID, "textures/entity/skinwalker.png");

    private final Map<DisguiseType, LivingEntity> disguiseCache = new EnumMap<>(DisguiseType.class);
    private Level cachedLevel;

    public SkinwalkerRenderer(EntityRendererProvider.Context context) {
        super(context, new SkinwalkerModel(context.bakeLayer(SkinwalkerModel.LAYER_LOCATION)), 0.85F);
        this.addLayer(new SkinwalkerEyesLayer(this));
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull SkinwalkerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(
            @NotNull SkinwalkerEntity entity,
            float entityYaw,
            float partialTicks,
            @NotNull PoseStack poseStack,
            @NotNull MultiBufferSource buffer,
            int packedLight
    ) {
        boolean showAnimal = entity.isDisguised();
        float transformProgress = entity.getTransformProgress(partialTicks);
        boolean transformingAnimalStage = !showAnimal && entity.getTransformTicks() > 0 && transformProgress < 0.42F;

        if (showAnimal || transformingAnimalStage) {
            this.shadowRadius = 0.48F;
            LivingEntity dummy = getOrCreateDummy(entity.level, entity.getDisguiseType());
            if (dummy != null) {
                syncDummyState(entity, dummy, partialTicks, transformingAnimalStage, transformProgress);

                poseStack.pushPose();
                if (transformingAnimalStage) {
                    float t = Mth.clamp(transformProgress / 0.42F, 0.0F, 1.0F);
                    float shake = Mth.sin((entity.tickCount + partialTicks) * 6.0F) * 0.16F * (0.45F + t);
                    float verticalPulse = Mth.abs(Mth.cos((entity.tickCount + partialTicks) * 4.2F)) * 0.18F * t;
                    poseStack.translate(shake, 0.0D, -shake * 0.6D);
                    poseStack.scale(1.0F - t * 0.30F, 1.0F + t * 1.65F + verticalPulse, 1.0F - t * 0.30F);
                }
                renderDummy(dummy, entityYaw, partialTicks, poseStack, buffer, packedLight);
                poseStack.popPose();
                return;
            }
        }

        this.shadowRadius = 0.85F;
        poseStack.pushPose();
        if (entity.getTransformTicks() > 0) {
            float jitter = (1.0F - transformProgress) * 0.11F;
            float stretchY = Mth.lerp(Mth.clamp((transformProgress - 0.42F) / 0.58F, 0.0F, 1.0F), 0.72F, 1.0F);
            poseStack.translate(
                    Mth.sin((entity.tickCount + partialTicks) * 6.4F) * jitter,
                    0.0D,
                    Mth.cos((entity.tickCount + partialTicks) * 5.8F) * jitter
            );
            poseStack.scale(1.0F, stretchY, 1.0F);
        }
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    @SuppressWarnings("unchecked")
    private void renderDummy(
            LivingEntity dummy,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        EntityRenderer<? super LivingEntity> renderer =
                (EntityRenderer<? super LivingEntity>) this.entityRenderDispatcher.getRenderer(dummy);
        renderer.render(dummy, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    private LivingEntity getOrCreateDummy(Level level, DisguiseType type) {
        if (this.cachedLevel != level) {
            this.disguiseCache.clear();
            this.cachedLevel = level;
        }
        return this.disguiseCache.computeIfAbsent(type, t -> switch (t) {
            case WOLF -> EntityType.WOLF.create(level);
            case SHEEP -> EntityType.SHEEP.create(level);
            case COW -> EntityType.COW.create(level);
            case FOX -> EntityType.FOX.create(level);
        });
    }

    private void syncDummyState(
            SkinwalkerEntity source,
            LivingEntity dummy,
            float partialTicks,
            boolean transforming,
            float transformProgress
    ) {
        float twitch = source.getTwitchAmount(partialTicks);
        float snapSign = ((source.getId() + (source.tickCount / 16)) & 1) == 0 ? 1.0F : -1.0F;
        float twitchYaw = twitch * 52.0F * snapSign;
        float twitchPitch = twitch * -26.0F;

        if (transforming) {
            float t = Mth.clamp(transformProgress / 0.42F, 0.0F, 1.0F);
            twitchYaw += Mth.sin((source.tickCount + partialTicks) * 5.4F) * 56.0F * t;
            twitchPitch += -40.0F * t;
        }

        dummy.setPos(source.getX(), source.getY(), source.getZ());
        dummy.setYRot(source.getYRot());
        dummy.yRotO = source.yRotO;
        dummy.yBodyRot = source.yBodyRot;
        dummy.yBodyRotO = source.yBodyRotO;
        dummy.yHeadRot = source.yHeadRot + twitchYaw;
        dummy.yHeadRotO = source.yHeadRotO + twitchYaw;
        dummy.setXRot(source.getXRot() + twitchPitch);
        dummy.xRotO = source.xRotO + twitchPitch;
        dummy.animationPosition = source.animationPosition;
        dummy.animationSpeed = source.animationSpeed;
        dummy.animationSpeedOld = source.animationSpeedOld;
        dummy.hurtTime = source.hurtTime;
        dummy.deathTime = source.deathTime;
        dummy.tickCount = source.tickCount;
    }
}
