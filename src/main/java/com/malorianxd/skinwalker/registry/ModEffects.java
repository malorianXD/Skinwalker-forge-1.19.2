package com.malorianxd.skinwalker.registry;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.effect.BleedingEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, SkinwalkerMod.MOD_ID);

    public static final RegistryObject<MobEffect> BLEEDING =
            MOB_EFFECTS.register("bleeding", BleedingEffect::new);

    private ModEffects() {
    }
}
