package com.malorianxd.skinwalker.registry;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public final class ModCreativeTabs {
    public static final CreativeModeTab SKINWALKER_TAB = new CreativeModeTab("skinwalker") {
        @Override
        public @NotNull ItemStack makeIcon() {
            return new ItemStack(ModItems.SKINWALKER_SPAWN_EGG.get());
        }
    };

    private ModCreativeTabs() {
    }
}
