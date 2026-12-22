package com.malorianxd.skinwalker.client.games;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public final class ClientGameHandler {
    private ClientGameHandler() {
    }

    public static void handleTableState(BlockPos pos, CompoundTag state) {
        Minecraft mc = Minecraft.getInstance();
        if (state.getBoolean("TableFull")) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("gui.skinwalker.table_full"), true);
            }
            return;
        }
        if (mc.screen instanceof GameTableScreen screen && screen.getTablePos().equals(pos)) {
            screen.updateState(state);
        } else if (state.getBoolean("OpenScreen") || mc.screen == null) {
            mc.setScreen(new GameTableScreen(pos, state));
        }
    }
}
