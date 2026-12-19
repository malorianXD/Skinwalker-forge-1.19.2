package com.malorianxd.skinwalker.effect;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public class BleedingEffect extends MobEffect {
    public static final DamageSource BLEED_DAMAGE = new DamageSource("skinwalker.bleed").bypassArmor();

    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, 0x8A1111);
    }

    @Override
    public void applyEffectTick(@NotNull LivingEntity entity, int amplifier) {
        if (!entity.level.isClientSide && entity.getHealth() > 1.0F) {
            float damage = 1.0F + amplifier * 0.5F;
            entity.hurt(BLEED_DAMAGE, damage);
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        int interval = Math.max(10, 20 >> Math.min(amplifier, 1));
        return duration % interval == 0;
    }
}
