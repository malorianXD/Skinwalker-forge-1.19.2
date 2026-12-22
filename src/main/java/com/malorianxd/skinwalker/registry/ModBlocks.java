package com.malorianxd.skinwalker.registry;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.block.GameTableBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Material;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SkinwalkerMod.MOD_ID);

    public static final RegistryObject<Block> GAME_TABLE = BLOCKS.register(
            "game_table",
            () -> new GameTableBlock(BlockBehaviour.Properties.of(Material.WOOD)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD))
    );

    private ModBlocks() {
    }
}
