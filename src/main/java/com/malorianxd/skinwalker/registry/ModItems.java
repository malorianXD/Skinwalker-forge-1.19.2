package com.malorianxd.skinwalker.registry;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.item.SkinwalkerSpawnEggItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SkinwalkerMod.MOD_ID);

    public static final RegistryObject<Item> SKINWALKER_SPAWN_EGG = ITEMS.register(
            "skinwalker_spawn_egg",
            () -> new SkinwalkerSpawnEggItem(
                    ModEntities.SKINWALKER,
                    0x2C2521, // Dark ash & matted wolf hide
                    0xC7B69B, // Bleached bone skull spots
                    new Item.Properties().tab(ModCreativeTabs.SKINWALKER_TAB)
            )
    );

    public static final RegistryObject<Item> GAME_TABLE = ITEMS.register(
            "game_table",
            () -> new BlockItem(
                    ModBlocks.GAME_TABLE.get(),
                    new Item.Properties().tab(ModCreativeTabs.SKINWALKER_TAB)
            )
    );

    private ModItems() {
    }
}
