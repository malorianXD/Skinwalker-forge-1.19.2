package com.malorianxd.skinwalker.client;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.client.model.SkinwalkerModel;
import com.malorianxd.skinwalker.client.renderer.SkinwalkerRenderer;
import com.malorianxd.skinwalker.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SkinwalkerMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SkinwalkerModel.LAYER_LOCATION, SkinwalkerModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SKINWALKER.get(), SkinwalkerRenderer::new);
    }

    private ClientModEvents() {
    }
}
