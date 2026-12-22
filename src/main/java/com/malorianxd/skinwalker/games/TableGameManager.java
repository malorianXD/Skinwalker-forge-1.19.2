package com.malorianxd.skinwalker.games;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.network.ModNetwork;
import com.malorianxd.skinwalker.network.TableStatePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks active Game Table sessions per dimension & BlockPos (strictly human ServerPlayers, max 3).
 */
@Mod.EventBusSubscriber(modid = SkinwalkerMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TableGameManager {
    private record TableKey(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Map<TableKey, TableSession> SESSIONS = new HashMap<>();
    private static final Map<UUID, TableKey> PLAYER_TABLES = new HashMap<>();

    private TableGameManager() {
    }

    public static void joinOrOpenTable(ServerPlayer player, BlockPos pos) {
        TableKey key = new TableKey(player.level.dimension(), pos.immutable());
        TableKey prev = PLAYER_TABLES.get(player.getUUID());
        if (prev != null && !prev.equals(key)) {
            leaveTable(player);
        }

        TableSession session = SESSIONS.computeIfAbsent(key, k -> new TableSession());
        boolean joined = session.joinPlayer(player.getUUID(), player.getGameProfile().getName());
        if (!joined) {
            CompoundTag full = new CompoundTag();
            full.putBoolean("TableFull", true);
            ModNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new TableStatePacket(pos, full)
            );
            return;
        }
        PLAYER_TABLES.put(player.getUUID(), key);
        broadcast(player.getLevel(), key, session, true);
    }

    public static void handleAction(ServerPlayer player, BlockPos pos, String action, int arg) {
        TableKey key = new TableKey(player.level.dimension(), pos.immutable());
        if ("leave".equals(action)) {
            leaveTable(player);
            return;
        }
        TableSession session = SESSIONS.get(key);
        if (session == null || !session.hasPlayer(player.getUUID())) {
            return;
        }
        session.handleAction(player.getUUID(), action, arg);
        broadcast(player.getLevel(), key, session, false);
    }

    public static void leaveTable(ServerPlayer player) {
        TableKey key = PLAYER_TABLES.remove(player.getUUID());
        if (key == null) {
            return;
        }
        TableSession session = SESSIONS.get(key);
        if (session == null) {
            return;
        }
        session.leavePlayer(player.getUUID());
        if (session.getPlayerCount() == 0) {
            SESSIONS.remove(key);
        } else {
            broadcast(player.getLevel(), key, session, false);
        }
    }

    public static void removeTable(ResourceKey<Level> dimension, BlockPos pos) {
        TableKey key = new TableKey(dimension, pos.immutable());
        TableSession removed = SESSIONS.remove(key);
        if (removed != null) {
            for (UUID uuid : removed.getPlayerUuids()) {
                PLAYER_TABLES.remove(uuid);
            }
        }
    }

    private static void broadcast(ServerLevel level, TableKey key, TableSession session, boolean openScreen) {
        List<UUID> uuids = new ArrayList<>(session.getPlayerUuids());
        for (UUID uuid : uuids) {
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(uuid);
            if (sp == null) {
                continue;
            }
            CompoundTag snap = session.buildSnapshotFor(uuid);
            snap.putBoolean("OpenScreen", openScreen);
            ModNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> sp),
                    new TableStatePacket(key.pos(), snap)
            );
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            leaveTable(sp);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            ResourceKey<Level> dim = sl.dimension();
            SESSIONS.entrySet().removeIf(e -> {
                if (e.getKey().dimension().equals(dim)) {
                    for (UUID uuid : e.getValue().getPlayerUuids()) {
                        PLAYER_TABLES.remove(uuid);
                    }
                    return true;
                }
                return false;
            });
        }
    }
}
