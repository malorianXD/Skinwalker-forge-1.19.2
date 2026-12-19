package com.malorianxd.skinwalker.item;

import com.malorianxd.skinwalker.entity.DisguiseType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.ForgeSpawnEggItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Custom spawn egg:
 * - Default right-click: spawns the Skinwalker in TRUE form (so players can immediately inspect the 3D model and animations).
 * - Shift + right-click: spawns the Skinwalker in DISGUISED animal form.
 */
public class SkinwalkerSpawnEggItem extends ForgeSpawnEggItem {
    public SkinwalkerSpawnEggItem(
            Supplier<? extends EntityType<? extends Mob>> type,
            int backgroundColor,
            int highlightColor,
            Properties properties
    ) {
        super(type, backgroundColor, highlightColor, properties);
    }

    @Override
    public void appendHoverText(
            @NotNull ItemStack stack,
            @Nullable Level level,
            @NotNull List<Component> tooltip,
            @NotNull TooltipFlag flag
    ) {
        tooltip.add(Component.translatable("item.skinwalker.skinwalker_spawn_egg.tooltip").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        BlockEntity blockEntity = level.getBlockEntity(clickedPos);
        if (blockEntity instanceof SpawnerBlockEntity) {
            return super.useOn(context);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = context.getItemInHand();
        Direction direction = context.getClickedFace();
        BlockState state = level.getBlockState(clickedPos);
        BlockPos spawnPos = state.getCollisionShape(level, clickedPos).isEmpty()
                ? clickedPos
                : clickedPos.relative(direction);

        Player player = context.getPlayer();
        boolean disguised = player != null && player.isShiftKeyDown();

        if (spawnSkinwalker(serverLevel, stack, player, spawnPos, !Objects.equals(clickedPos, spawnPos) && direction == Direction.UP, disguised)) {
            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.gameEvent(player, GameEvent.ENTITY_PLACE, clickedPos);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hitResult = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hitResult.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }

        BlockPos pos = hitResult.getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof LiquidBlock)) {
            return InteractionResultHolder.pass(stack);
        }
        if (level.mayInteract(player, pos) && player.mayUseItemAt(pos, hitResult.getDirection(), stack)) {
            boolean disguised = player.isShiftKeyDown();
            if (spawnSkinwalker(serverLevel, stack, player, pos, false, disguised)) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                player.awardStat(Stats.ITEM_USED.get(this));
                level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.pass(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    private boolean spawnSkinwalker(
            ServerLevel serverLevel,
            ItemStack stack,
            @Nullable Player player,
            BlockPos pos,
            boolean shouldOffsetYMore,
            boolean disguised
    ) {
        EntityType<?> entityType = this.getType(stack.getTag());
        CompoundTag spawnTag = stack.getTag() != null ? stack.getTag().copy() : new CompoundTag();
        CompoundTag entityTag = spawnTag.contains("EntityTag", 10) ? spawnTag.getCompound("EntityTag").copy() : new CompoundTag();
        if (!entityTag.contains("Disguised")) {
            entityTag.putBoolean("Disguised", disguised);
        }
        spawnTag.put("EntityTag", entityTag);

        ItemStack taggedCopy = stack.copy();
        taggedCopy.setTag(spawnTag);

        var spawned = entityType.spawn(
                serverLevel,
                taggedCopy,
                player,
                pos,
                MobSpawnType.SPAWN_EGG,
                true,
                shouldOffsetYMore
        );
        if (spawned instanceof SkinwalkerEntity skinwalker) {
            if (disguised) {
                skinwalker.setDisguiseType(DisguiseType.random(serverLevel.random));
                skinwalker.setDisguised(true);
            } else if (!entityTag.getBoolean("Disguised")) {
                skinwalker.setDisguised(false);
            }
            return true;
        }
        return spawned != null;
    }
}
