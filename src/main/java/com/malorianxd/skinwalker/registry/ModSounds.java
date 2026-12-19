package com.malorianxd.skinwalker.registry;

import com.malorianxd.skinwalker.SkinwalkerMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SkinwalkerMod.MOD_ID);

    public static final RegistryObject<SoundEvent> SKINWALKER_AMBIENT = register("entity.skinwalker.ambient");
    public static final RegistryObject<SoundEvent> SKINWALKER_GROWL = register("entity.skinwalker.growl");
    public static final RegistryObject<SoundEvent> SKINWALKER_REVEAL = register("entity.skinwalker.reveal");
    public static final RegistryObject<SoundEvent> SKINWALKER_HURT = register("entity.skinwalker.hurt");
    public static final RegistryObject<SoundEvent> SKINWALKER_DEATH = register("entity.skinwalker.death");
    public static final RegistryObject<SoundEvent> SKINWALKER_ATTACK = register("entity.skinwalker.attack");
    public static final RegistryObject<SoundEvent> SKINWALKER_POUNCE = register("entity.skinwalker.pounce");
    public static final RegistryObject<SoundEvent> SKINWALKER_STEP = register("entity.skinwalker.step");
    public static final RegistryObject<SoundEvent> SKINWALKER_DISGUISE_TWITCH = register("entity.skinwalker.disguise_twitch");

    private static RegistryObject<SoundEvent> register(String name) {
        ResourceLocation id = new ResourceLocation(SkinwalkerMod.MOD_ID, name);
        return SOUND_EVENTS.register(name, () -> new SoundEvent(id));
    }

    private ModSounds() {
    }
}
