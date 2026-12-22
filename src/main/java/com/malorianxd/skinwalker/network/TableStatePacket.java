package com.malorianxd.skinwalker.network;

import com.malorianxd.skinwalker.client.games.ClientGameHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class TableStatePacket {
    private final BlockPos pos;
    private final CompoundTag state;

    public TableStatePacket(BlockPos pos, CompoundTag state) {
        this.pos = pos;
        this.state = state;
    }

    public static void encode(TableStatePacket pkt, FriendlyByteBuf buf) {
        buf.writeBlockPos(pkt.pos);
        buf.writeNbt(pkt.state);
    }

    public static TableStatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        CompoundTag state = buf.readNbt();
        return new TableStatePacket(pos, state != null ? state : new CompoundTag());
    }

    public static void handle(TableStatePacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientGameHandler.handleTableState(pkt.pos, pkt.state)
        ));
        ctx.setPacketHandled(true);
    }
}
