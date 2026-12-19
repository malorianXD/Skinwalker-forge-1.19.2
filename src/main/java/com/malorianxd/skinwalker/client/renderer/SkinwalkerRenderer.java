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
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;

/**
 * Dual-form renderer supporting the 2-phase 45-tick reveal:
 * - Disguised idle: renders Wolf, Sheep (with copied DyeColor!), Cow, Fox, or Pig
 *   with uncanny stare tracking and sharp sideways neck snaps.
 * - Phase 1 (transform elapsed ticks 1..18): rapidly vibrating, unevenly scaling,
 *   and vertically stretching animal shell right up until it sheds at tick 18.
 * - Phase 2 (ticks 19..45) & True Form: renders custom hierarchical SkinwalkerModel
 *   plus glowing pinpoint EyesLayer.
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
        float elapsed = entity.getTransformElapsed(partialTicks);
        boolean phase1Shell = !showAnimal && entity.getTransformTicks() > 0 && elapsed < SkinwalkerEntity.TRANSFORM_PHASE1_END;

        if (showAnimal || phase1Shell) {
            this.shadowRadius = 0.48F;
            LivingEntity dummy = getOrCreateDummy(entity.level, entity.getDisguiseType());
            if (dummy != null) {
                syncDummyState(entity, dummy, partialTicks, phase1Shell, elapsed);

                poseStack.pushPose();
                if (phase1Shell) {
                    float t = Mth.clamp(elapsed / (float) SkinwalkerEntity.TRANSFORM_PHASE1_END, 0.0F, 1.0F);
                    float time = entity.tickCount + partialTicks;
                    float vibX = Mth.sin(time * 9.5F) * 0.14F * (0.35F + t);
                    float vibZ = Mth.cos(time * 8.1F) * 0.12F * (0.35F + t);
                    float scaleX = 1.0F - t * 0.28F + Mth.sin(time * 6.8F) * 0.22F * t;
                    float scaleZ = 1.0F - t * 0.24F + Mth.cos(time * 7.3F) * 0.20F * t;
                    float scaleY = 1.0F + t * 1.85F + Mth.abs(Mth.sin(time * 5.2F)) * 0.28F * t;

                    poseStack.translate(vibX, 0.0D, vibZ);
                    poseStack.scale(Math.max(0.45F, scaleX), scaleY, Math.max(0.45F, scaleZ));
                }
                renderDummy(dummy, entityYaw, partialTicks, poseStack, buffer, packedLight);
                poseStack.popPose();
                return;
            }
        }

        this.shadowRadius = 0.85F;
        poseStack.pushPose();
        if (entity.getTransformTicks() > 0) {
            float p2 = Mth.clamp((elapsed - SkinwalkerEntity.TRANSFORM_PHASE1_END)
                    / (float) (SkinwalkerEntity.TRANSFORM_DURATION - SkinwalkerEntity.TRANSFORM_PHASE1_END), 0.0F, 1.0F);
            float jitter = (1.0F - p2) * 0.07F;
            poseStack.translate(
                    Mth.sin((entity.tickCount + partialTicks) * 5.8F) * jitter,
                    0.0D,
                    Mth.cos((entity.tickCount + partialTicks) * 5.2F) * jitter
            );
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
            case PIG -> EntityType.PIG.create(level);
        });
    }

    private void syncDummyState(
            SkinwalkerEntity source,
            LivingEntity dummy,
            float partialTicks,
            boolean phase1Deform,
            float elapsed
    ) {
        if (dummy instanceof Sheep sheep) {
            sheep.setColor(source.getDisguiseWoolColor());
        }

        float twitch = source.getTwitchAmount(partialTicks);
        float snapSign = ((source.getId() + (source.tickCount / 16)) & 1) == 0 ? 1.0F : -1.0F;
        float twitchYaw = twitch * 52.0F * snapSign;
        float twitchPitch = twitch * -26.0F;

        if (phase1Deform) {
            float t = Mth.clamp(elapsed / (float) SkinwalkerEntity.TRANSFORM_PHASE1_END, 0.0F, 1.0F);
            twitchYaw += Mth.sin((source.tickCount + partialTicks) * 6.5F) * 60.0F * t;
            twitchPitch += -44.0F * t;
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
