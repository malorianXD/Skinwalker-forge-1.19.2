package com.malorianxd.skinwalker.network;

import com.malorianxd.skinwalker.games.TableGameManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class TableActionPacket {
    private final BlockPos pos;
    private final String action;
    private final int arg;

    public TableActionPacket(BlockPos pos, String action, int arg) {
        this.pos = pos;
        this.action = action;
        this.arg = arg;
    }

    public static void encode(TableActionPacket pkt, FriendlyByteBuf buf) {
        buf.writeBlockPos(pkt.pos);
        buf.writeUtf(pkt.action, 32);
        buf.writeVarInt(pkt.arg);
    }

    public static TableActionPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String action = buf.readUtf(32);
        int arg = buf.readVarInt();
        return new TableActionPacket(pos, action, arg);
    }

    public static void handle(TableActionPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            ctx.enqueueWork(() -> TableGameManager.handleAction(sender, pkt.pos, pkt.action, pkt.arg));
        }
        ctx.setPacketHandled(true);
    }
}
