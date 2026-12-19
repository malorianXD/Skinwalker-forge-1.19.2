package com.malorianxd.skinwalker.gametest;

import com.malorianxd.skinwalker.SkinwalkerMod;
import com.malorianxd.skinwalker.entity.DisguiseType;
import com.malorianxd.skinwalker.entity.SkinwalkerEntity;
import com.malorianxd.skinwalker.registry.ModEffects;
import com.malorianxd.skinwalker.registry.ModEntities;
import com.malorianxd.skinwalker.registry.ModItems;
import com.malorianxd.skinwalker.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SkinwalkerMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkinwalkerGameTests {
    private static final String EMPTY_TEMPLATE = "skinwalker:empty";
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void attributesAndTrueDimensions(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        check(helper, Math.abs(entity.getMaxHealth() - 180.0F) < 0.01F,
                "Expected 180.0 HP, got " + entity.getMaxHealth());
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 0.34D) < 0.001D,
                "Expected speed 0.34, got " + entity.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.FOLLOW_RANGE) - 48.0D) < 0.01D,
                "Expected follow range 48.0, got " + entity.getAttributeBaseValue(Attributes.FOLLOW_RANGE));
        check(helper, Math.abs(entity.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) - 14.0D) < 0.01D,
                "Expected attack damage 14.0, got " + entity.getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
        float height = entity.getBbHeight();
        check(helper, height >= 2.7F && height <= 3.0F,
                "Expected true form height in [2.7, 3.0], got " + height);
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker", timeoutTicks = 40)
    public static void disguiseAndRevealTransform(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguiseType(DisguiseType.WOLF);
        entity.setDisguised(true);

        check(helper, entity.isDisguised(), "Skinwalker should be disguised");
        check(helper, entity.getDisguiseType() == DisguiseType.WOLF, "Disguise type should be WOLF");
        check(helper, entity.getBbHeight() < 1.2F,
                "Disguised hitbox height should be animal-sized, got " + entity.getBbHeight());

        entity.reveal(null);

        check(helper, !entity.isDisguised(), "Skinwalker must leave disguise on reveal()");
        check(helper, entity.getTransformTicks() == SkinwalkerEntity.TRANSFORM_DURATION,
                "Expected transformTicks=" + SkinwalkerEntity.TRANSFORM_DURATION + ", got " + entity.getTransformTicks());
        check(helper, Math.abs(entity.getBbHeight() - SkinwalkerEntity.TRUE_HEIGHT) < 0.01F,
                "True form hitbox should restore immediately on reveal()");

        helper.runAfterDelay(25, () -> {
            check(helper, entity.getTransformTicks() == 0,
                    "Expected transformTicks to reach 0 after 25 ticks, got " + entity.getTransformTicks());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void revealWhenAttacked(GameTestHelper helper) {
        SkinwalkerEntity entity = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        entity.setNoAi(true);
        entity.setDisguiseType(DisguiseType.SHEEP);
        entity.setDisguised(true);

        entity.hurt(DamageSource.GENERIC, 2.0F);
        check(helper, !entity.isDisguised(), "Damaging disguised Skinwalker must reveal it");
        check(helper, entity.getTransformTicks() > 0, "Expected transformTicks > 0 after reveal by damage");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void nbtPersistenceRoundtrip(GameTestHelper helper) {
        SkinwalkerEntity original = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        original.setNoAi(true);
        original.setDisguiseType(DisguiseType.FOX);
        original.setDisguised(true);

        CompoundTag tag = new CompoundTag();
        original.addAdditionalSaveData(tag);

        SkinwalkerEntity restored = ModEntities.SKINWALKER.get().create(helper.getLevel());
        check(helper, restored != null, "Could not create Skinwalker entity");
        restored.readAdditionalSaveData(tag);

        check(helper, restored.isDisguised(), "Restored entity should remain disguised");
        check(helper, restored.getDisguiseType() == DisguiseType.FOX, "Restored disguise type should be FOX");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void clawSwipeDealsDamageAndAppliesEffects(GameTestHelper helper) {
        SkinwalkerEntity skinwalker = helper.spawnWithNoFreeWill(ModEntities.SKINWALKER.get(), CENTER);
        skinwalker.setNoAi(true);
        Zombie victim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER.east());
        victim.setNoAi(true);
        float initialHp = victim.getHealth();

        boolean hit = skinwalker.performClawSwipe(victim);
        check(helper, hit, "Expected claw swipe to hit target");
        check(helper, victim.getHealth() < initialHp, "Expected target HP to drop after claw swipe");
        check(helper, victim.hasEffect(ModEffects.BLEEDING.get()), "Expected Bleeding effect on target");
        check(helper, victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Expected Slowness effect on target");
        helper.succeed();
    }

    @GameTest(template = EMPTY_TEMPLATE, batch = "skinwalker")
    public static void registriesPresent(GameTestHelper helper) {
        check(helper, ModEntities.SKINWALKER.isPresent(), "SKINWALKER entity missing");
        check(helper, ModItems.SKINWALKER_SPAWN_EGG.isPresent(), "SKINWALKER_SPAWN_EGG item missing");
        check(helper, ModEffects.BLEEDING.isPresent(), "BLEEDING effect missing");
        check(helper, ModSounds.SKINWALKER_REVEAL.isPresent(), "SKINWALKER_REVEAL sound missing");
        check(helper, ModSounds.SKINWALKER_AMBIENT.isPresent(), "SKINWALKER_AMBIENT sound missing");
        check(helper, ModSounds.SKINWALKER_GROWL.isPresent(), "SKINWALKER_GROWL sound missing");
        check(helper, ModSounds.SKINWALKER_ATTACK.isPresent(), "SKINWALKER_ATTACK sound missing");
        check(helper, ModSounds.SKINWALKER_POUNCE.isPresent(), "SKINWALKER_POUNCE sound missing");
        helper.succeed();
    }
}
