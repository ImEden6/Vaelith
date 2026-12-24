package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.EngineRegistry.DistrictEngines;
import com.mervyn.vaelith.revival.EngineRegistry.EngineEntry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;

public class BeastwrightGameTests {

    private static final String BEASTWRIGHT = "beastwright";
    private static final List<String> BOSSES = List.of("victorian_dragon", "belfry_colossus", "orrery_leviathan", "colossus_marionette",
            "prima_marionette", "harlequin_marionette", "cathedral_colossus", "kintsugi_serpent", "chandelier_medusa", "cupola_orbweaver");

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        if (!Services.PLATFORM.isModLoaded(BEASTWRIGHT)) {
            return tests;
        }
        tests.add(alone("beastwright_bosses_run_every_quarter", 20, BeastwrightGameTests::bossesRunEveryQuarter));
        for (String theme : PALETTES) {
            tests.add(alone("beastwright_relics_revive_" + theme, 20, helper -> relicsRevive(helper, theme)));
        }
        for (String boss : BOSSES) {
            tests.add(alone("beastwright_one_relic_" + boss, 700, helper -> dropsOneRelic(helper, boss)));
            tests.add(alone("beastwright_key_" + boss, 400, helper -> keyRespectsTameable(helper, boss)));
        }
        return tests;
    }

    private static TestFunction alone(String name, int ticks, Consumer<GameTestHelper> body) {
        return new TestFunction(name, "vaelith." + name, FLOOR, ticks, 0, true, body);
    }

    private static List<DistrictEngines> quarters(GameTestHelper helper, String theme) {
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        KingdomStructure kingdom = (KingdomStructure) structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE,
                ResourceLocation.fromNamespaceAndPath("vaelith", theme + "_kingdom")));
        List<DistrictEngines> quarters = new ArrayList<>();
        kingdom.districts().forEach(district -> quarters.add(EngineRegistry.INSTANCE.get(theme, district.name())));
        quarters.add(EngineRegistry.INSTANCE.get(theme, "palace"));
        return quarters;
    }

    private static void bossesRunEveryQuarter(GameTestHelper helper) {
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<String> wrong = new ArrayList<>();
        for (String theme : PALETTES) {
            for (DistrictEngines quarter : quarters(helper, theme)) {
                for (EngineEntry entry : quarter.engines()) {
                    String where = theme + " " + quarter.district() + " " + entry.entityType();
                    if (!quarter.theme().equals(theme) || !entry.entityType().getNamespace().equals(BEASTWRIGHT)) {
                        wrong.add(where + " isn't its boss");
                    } else if (!BuiltInRegistries.ENTITY_TYPE.containsKey(entry.entityType())
                            || !BuiltInRegistries.ENTITY_TYPE.get(entry.entityType()).is(EngineRegistry.KINGDOM_ENGINES)) {
                        wrong.add(where + " is missing or not tagged");
                    }
                    if (!BuiltInRegistries.ITEM.containsKey(entry.relicItem())) {
                        wrong.add(where + " has no relic " + entry.relicItem());
                    }
                    if (entry.siteStructureTag() != null && structures.getTag(entry.siteStructureTag()).filter(tag -> tag.size() > 0).isEmpty()) {
                        wrong.add(where + " has no lair " + entry.siteStructureTag().location());
                    }
                }
            }
        }
        helper.assertTrue(wrong.isEmpty(), String.join(", ", wrong));
        helper.succeed();
    }

    private static KingdomRecord kingdom(GameTestHelper helper, String theme, DistrictEngines mapping) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos altar = helper.absolutePos(new BlockPos(3, 2, 3));
        BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(7, 6, 7));
        QuarterState quarter = new QuarterState(mapping.district() + "#0", mapping.district(), altar, List.of(box));
        mapping.engines().forEach(entry -> quarter.engines().put(entry.id(), new EngineProgress()));
        QuarterState palace = new QuarterState("landmark", "palace", altar.offset(4, 0, 4), List.of(box));
        palace.engines().put("palace", new EngineProgress());
        KingdomRecord record = new KingdomRecord(theme + ":beastwright_" + helper.getTick() + "_" + altar.toShortString(), theme, altar, box,
                palace, Map.of(quarter.quarterId(), quarter));
        KingdomRevivalData.get(level).put(record);
        KingdomRevival.ensureAltar(level, record, quarter);
        return record;
    }

    private static void relicsRevive(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (DistrictEngines mapping : quarters(helper, theme)) {
            QuarterState quarter = kingdom(helper, theme, mapping).quarter(mapping.district() + "#0");
            BlockPos altar = quarter.anchorPos();
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(altar), Direction.UP, altar, false);
            level.getBlockState(altar).useWithoutItem(level, player, hit);
            helper.assertTrue(quarter.engines().values().stream().allMatch(progress -> progress.boundEntityUuid() == null),
                    theme + " " + mapping.district() + " altar summoned a guardian although the boss has a lair");
            for (EngineEntry entry : mapping.engines()) {
                helper.assertFalse(quarter.isRevived(), theme + " " + mapping.district() + " revived before its last relic");
                ItemStack relic = new ItemStack(BuiltInRegistries.ITEM.get(entry.relicItem()));
                level.getBlockState(altar).useItemOn(relic, level, player, InteractionHand.MAIN_HAND, hit);
            }
            helper.assertTrue(quarter.isRevived(), theme + " " + mapping.district() + " didn't revive");
        }
        helper.succeed();
    }

    private static Mob boss(GameTestHelper helper, String boss) {
        ServerLevel level = helper.getLevel();
        Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(BEASTWRIGHT, boss)).create(level);
        mob.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 5))));
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        return mob;
    }

    private static void dropsOneRelic(GameTestHelper helper, String boss) {
        ServerLevel level = helper.getLevel();
        AABB around = new AABB(helper.absolutePos(new BlockPos(5, 2, 5))).inflate(48);
        boss(helper, boss);
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 == 10) {
                level.getEntitiesOfClass(LivingEntity.class, around, entity -> entity.isAlive()
                        && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals(BEASTWRIGHT)).forEach(LivingEntity::kill);
            }
        });
        helper.runAtTickTime(600, () -> {
            List<ItemStack> relics = level.getEntitiesOfClass(ItemEntity.class, around).stream().map(ItemEntity::getItem)
                    .filter(stack -> EngineRegistry.INSTANCE.findByRelic(stack) != null).toList();
            level.getEntitiesOfClass(Entity.class, around, entity -> !(entity instanceof Player)).forEach(Entity::discard);
            EngineEntry entry = entry(helper, boss);
            helper.assertTrue(relics.size() == 1 && relics.getFirst().getCount() == 1
                    && BuiltInRegistries.ITEM.getKey(relics.getFirst().getItem()).equals(entry.relicItem()), boss + " dropped " + relics);
            helper.succeed();
        });
    }

    private static EngineEntry entry(GameTestHelper helper, String boss) {
        return PALETTES.stream().flatMap(theme -> quarters(helper, theme).stream()).flatMap(quarter -> quarter.engines().stream())
                .filter(entry -> entry.entityType().getPath().equals(boss)).findFirst()
                .orElseThrow(() -> new GameTestAssertException(boss + " runs no quarter"));
    }

    private static void keyRespectsTameable(GameTestHelper helper, String boss) {
        EngineEntry entry = entry(helper, boss);
        for (String theme : PALETTES) {
            for (DistrictEngines mapping : quarters(helper, theme)) {
                if (!mapping.engines().contains(entry)) {
                    continue;
                }
                KingdomRecord record = kingdom(helper, theme, mapping);
                QuarterState quarter = record.quarter(mapping.district() + "#0");
                ItemStack key = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
                OathSealKeyItem.attune(key, record.kingdomId(), quarter.quarterId(), quarter.districtType(), quarter.anchorPos());
                Mob mob = boss(helper, boss);
                mob.setHealth(mob.getMaxHealth() * 0.2f);
                ServerPlayer player = GameTestKit.listener(helper);
                player.moveTo(Vec3.atBottomCenterOf(quarter.anchorPos().offset(4, 0, 0)));
                player.setItemInHand(InteractionHand.MAIN_HAND, key);
                player.interactOn(mob, InteractionHand.MAIN_HAND);
                boolean tamed = mob.getTags().contains(KingdomRevival.TAG_TAMED);
                if (!tamed) {
                    mob.discard();
                    player.discard();
                }
                helper.assertTrue(tamed == entry.tameable(), boss + (tamed ? " took the key although it can't be tamed" : " didn't take the key"));
                helper.assertTrue(quarter.isRevived() == entry.tameable(), boss + " quarter revived: " + quarter.isRevived());
                if (tamed) {
                    staysTame(helper, mob, player, quarter.anchorPos());
                    return;
                }
            }
        }
        helper.succeed();
    }

    private static void staysTame(GameTestHelper helper, Mob mob, ServerPlayer player, BlockPos altar) {
        float health = player.getHealth();
        helper.onEachTick(() -> helper.assertFalse(mob.getTarget() == player, mob.getType() + " went for a player after it was tamed"));
        helper.runAtTickTime(300, () -> {
            double away = Math.sqrt(mob.distanceToSqr(Vec3.atBottomCenterOf(altar)));
            boolean alive = mob.isAlive();
            mob.discard();
            player.discard();
            helper.assertTrue(alive && mob.tickCount > 100, mob.getType() + " alive " + alive + ", ticked " + mob.tickCount);
            helper.assertTrue(away <= 34, mob.getType() + " is " + away + " blocks from its altar");
            helper.assertTrue(player.getHealth() >= health, mob.getType() + " hurt a player after it was tamed");
            helper.succeed();
        });
    }
}
