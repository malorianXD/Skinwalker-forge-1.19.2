package com.malorianxd.skinwalker.registry;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, SkinwalkerMod.MOD_ID);

    public static final RegistryObject<EntityType<SkinwalkerEntity>> SKINWALKER = ENTITY_TYPES.register(
            "skinwalker",
            () -> EntityType.Builder.of(SkinwalkerEntity::new, MobCategory.MONSTER)
                    .sized(SkinwalkerEntity.TRUE_WIDTH, SkinwalkerEntity.TRUE_HEIGHT)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build(new ResourceLocation(SkinwalkerMod.MOD_ID, "skinwalker").toString())
    );

    private ModEntities() {
    }
}
