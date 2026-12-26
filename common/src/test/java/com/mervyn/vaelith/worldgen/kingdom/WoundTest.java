package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.WoundProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WoundTest {

    private static final List<String> CITIES = List.of("dominion", "celestial");
    private static final int SEEDS = 12;
    private static final int APART = 12;
    private static final int IN_FRONT = 3;

    private record Home(String city, ResourceLocation template, Map<BlockPos, BlockState> blocks, Set<BlockPos> clear) {
    }

    @BeforeAll
    static void start() {
        CityWorld.start();
    }

    private static WoundSet wounds(String city) {
        return WoundSet.CODEC.parse(JsonOps.INSTANCE, FolkCity.json("/data/vaelith/worldgen/structure/" + city + "_kingdom.json").get("wounds")).getOrThrow();
    }

    private static WoundProcessor wound(ResourceLocation id) {
        JsonObject list = FolkCity.json("/data/" + id.getNamespace() + "/worldgen/processor_list/" + id.getPath() + ".json");
        assertEquals(1, list.getAsJsonArray("processors").size(), id.toString());
        return WoundProcessor.CODEC.codec().parse(JsonOps.INSTANCE, list.getAsJsonArray("processors").get(0)).getOrThrow();
    }

    private static void each(BiConsumer<Home, ResourceLocation> check) {
        for (String city : CITIES) {
            wounds(city).templates().forEach((template, choice) -> {
                Home home = home(city, template);
                Stream.of(choice.roof(), choice.panes()).flatMap(List::stream).forEach(id -> check.accept(home, id));
            });
        }
    }

    @Test
    void everyHomeButTheCornersHasBoth() {
        for (String city : CITIES) {
            CitySettings settings = CityCodecTest.city(city);
            Set<ResourceLocation> corners = Set.of(settings.cornerHomes().east().template(), settings.cornerHomes().west().template());
            Set<ResourceLocation> homes = FolkCity.theme(city).sites().keySet().stream().filter(id -> id.getPath().startsWith("kingdom/home_") && !corners.contains(id)).collect(Collectors.toSet());
            assertEquals(homes, wounds(city).templates().keySet(), city);
            wounds(city).templates().forEach((home, choice) -> assertFalse(choice.roof().isEmpty() || choice.panes().isEmpty(), home.toString()));
        }
    }

    @Test
    void whatPeopleNeedStaysWhole() {
        each((home, id) -> {
            Set<BlockPos> torn = new HashSet<>(wound(id).left().keySet());
            torn.retainAll(home.clear);
            assertEquals(Set.of(), torn, id.toString());
        });
    }

    @Test
    void onlyBlocksTheHomeHasAreCut() {
        each((home, id) -> {
            WoundProcessor wound = wound(id);
            Map<BlockPos, BlockState> opened = withSides(home, Set.of(Side.LEFT, Side.RIGHT));
            wound.left().forEach((pos, left) -> {
                BlockState was = home.blocks.getOrDefault(pos, opened.get(pos));
                assertTrue(was != null, id + " reaches out of the home at " + pos);
                assertFalse(was.is(left.getBlock()), id + " leaves " + pos + " as it was");
                assertFalse(was.hasBlockEntity(), id + " tears " + was + " out");
            });
            assertTrue(wound.left().values().stream().filter(BlockState::isAir).count() > 3, id.toString());
        });
    }

    @Test
    void nothingIsLeftHanging() {
        each((home, id) -> {
            for (Set<Side> sides : List.of(Set.<Side>of(), Set.of(Side.LEFT), Set.of(Side.RIGHT), Set.of(Side.LEFT, Side.RIGHT))) {
                String ctx = id + " with a side open on " + sides;
                WoundProcessor wound = wound(id);
                Map<BlockPos, BlockState> whole = withSides(home, sides);
                Map<BlockPos, BlockState> after = new HashMap<>(whole);
                after.putAll(wound.left());
                after.values().removeIf(BlockState::isAir);
                Set<BlockPos> loose = loose(after);
                loose.removeAll(loose(whole));
                assertEquals(Map.of(), loose.stream().collect(Collectors.toMap(pos -> pos, after::get)), ctx);
                for (WearSet.Part part : wound.parts()) {
                    if (part.block().is(Blocks.GLOW_LICHEN)) {
                        Direction.stream().filter(side -> part.block().getValue(MultifaceBlock.getFaceProperty(side))).forEach(side ->
                                assertTrue(isFull(after.get(part.pos().relative(side))), ctx + " has lichen at " + part.pos() + " on " + after.get(part.pos().relative(side))));
                    } else if (!part.block().is(Blocks.COBWEB) && !(part.block().getBlock() instanceof FenceBlock)) {
                        assertTrue(after.containsKey(part.pos().below()), ctx + " has nothing under " + part);
                    }
                }
            }
        });
    }

    private static Map<BlockPos, BlockState> withSides(Home home, Set<Side> sides) {
        Map<BlockPos, BlockState> blocks = new HashMap<>(home.blocks);
        Map<Side, List<Fixture>> flanks = FolkCity.theme(home.city).works().orElseThrow().flanks().getOrDefault(home.template, Map.of());
        sides.stream().flatMap(side -> flanks.getOrDefault(side, List.of()).stream()).forEach(fixture -> blocks.put(fixture.pos(), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block())));
        blocks.values().removeIf(BlockState::isAir);
        return blocks;
    }

    private static Set<BlockPos> loose(Map<BlockPos, BlockState> blocks) {
        Set<BlockPos> loose = new HashSet<>(blocks.keySet());
        loose.removeAll(held(blocks));
        return loose;
    }

    private static boolean isFull(BlockState state) {
        return state != null && state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void lichenShowsTheHole() {
        for (String city : CITIES) {
            wounds(city).templates().values().stream().flatMap(choice -> choice.roof().stream()).forEach(id -> {
                List<WearSet.Part> lichen = wound(id).parts().stream().filter(part -> part.block().is(Blocks.GLOW_LICHEN)).toList();
                assertTrue(lichen.size() >= 3 && lichen.size() <= 5, id + " has " + lichen.size());
            });
        }
    }

    @Test
    void theRightHomesAreTorn() {
        for (String city : CITIES) {
            WoundSet wounds = wounds(city);
            int roofs = 0;
            int homes = 0;
            int panes = 0;
            for (long seed = 1; seed <= SEEDS; seed++) {
                KingdomLayout layout = CityWorld.planned(city, seed).orElseThrow();
                Map<Lot, ResourceLocation> chosen = wounds.choose(layout).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, look -> look.getValue().apply().getFirst()));
                String ctx = city + " " + seed;
                assertEquals(wounds.choose(layout), wounds.choose(CityWorld.planned(city, seed).orElseThrow()), ctx);
                List<Lot> torn = new ArrayList<>();
                chosen.forEach((lot, id) -> {
                    assertTrue(wounds.templates().containsKey(lot.template()) && id.getPath().startsWith("wound/" + lot.template().getPath() + "_"), ctx + " " + lot + " " + id);
                    if (wounds.templates().get(lot.template()).roof().contains(id)) {
                        torn.add(lot);
                    }
                });
                for (Lot lot : torn) {
                    Point door = lot.inWorld(lot.turns() % 2 == 0 ? lot.rect().sizeX() / 2 : lot.rect().sizeZ() / 2, lot.turns() % 2 == 0 ? lot.rect().sizeZ() - 1 : lot.rect().sizeX() - 1);
                    for (int far = 1; far <= IN_FRONT; far++) {
                        Kind kind = layout.ground().kind(door.step(lot.turns(), far).x(), door.step(lot.turns(), far).z());
                        assertFalse(kind == Kind.AVENUE || kind == Kind.PLAZA || kind == Kind.ARCADE, ctx + " " + lot + " looks at the " + kind);
                    }
                    torn.stream().filter(other -> other != lot).forEach(other -> assertFalse(other.rect().inflate(APART).intersects(lot.rect()), ctx + " " + lot + " and " + other));
                }
                roofs += torn.size();
                panes += chosen.size() - torn.size();
                homes += (int) layout.lots().stream().filter(lot -> wounds.templates().containsKey(lot.template())).count();
            }
            System.out.println(city + ": " + homes + " homes, " + roofs + " without a corner, " + panes + " without panes");
            assertTrue(roofs >= SEEDS && roofs <= homes * wounds.roofShare() + SEEDS, city + " has " + roofs + " of " + homes);
            assertTrue(panes >= homes / 5, city + " has " + panes + " of " + homes);
        }
    }

    private static Home home(String city, ResourceLocation id) {
        FolkTheme theme = FolkCity.theme(city);
        Site site = theme.sites().get(id);
        Upkeep works = theme.works().orElseThrow();
        Map<BlockPos, BlockState> blocks = blocks(id);
        Set<BlockPos> adds = cells(works.adds().get(id));
        Set<BlockPos> used = new HashSet<>(cells(site.furniture()));
        used.add(site.door());
        site.homes().forEach(bed -> used.addAll(List.of(bed.pos(), bed.pos().relative(bed.facing()))));
        site.belongings().stream().map(Belonging::pos).forEach(used::add);
        works.builders().get(id).stream().map(Spot::pos).forEach(used::add);
        Set<BlockPos> full = new HashSet<>();
        blocks.forEach((pos, state) -> {
            if (!state.isAir() && !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_door")) {
                full.add(pos);
            }
        });
        Stream.concat(site.furniture().stream(), works.adds().get(id).stream()).flatMap(List::stream)
                .filter(fixture -> !fixture.block().getString("Name").endsWith("_carpet")).forEach(fixture -> full.add(fixture.pos()));
        Set<BlockPos> clear = new HashSet<>(adds);
        used.forEach(pos -> clear.addAll(List.of(pos.below(), pos, pos.above(), pos.above(2))));
        reached(site.door(), full).forEach(pos -> clear.addAll(List.of(pos.below(), pos, pos.above())));
        return new Home(city, id, blocks, clear);
    }

    private static Set<BlockPos> cells(Collection<List<Fixture>> groups) {
        return groups.stream().flatMap(List::stream).map(Fixture::pos).collect(Collectors.toSet());
    }

    private static Set<BlockPos> reached(BlockPos door, Set<BlockPos> full) {
        Set<BlockPos> seen = new HashSet<>(Set.of(door));
        Deque<BlockPos> next = new ArrayDeque<>(seen);
        while (!next.isEmpty()) {
            BlockPos at = next.remove();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int climb = -1; climb <= 1; climb++) {
                    BlockPos to = at.relative(side).above(climb);
                    BlockPos upper = climb > 0 ? at : to;
                    boolean free = !full.contains(to) && !full.contains(to.above()) && full.contains(to.below());
                    if (free && (climb == 0 || !full.contains(upper.above(2))) && seen.add(to)) {
                        next.add(to);
                    }
                }
            }
        }
        return seen;
    }

    private static Set<BlockPos> held(Map<BlockPos, BlockState> blocks) {
        Set<BlockPos> seen = blocks.keySet().stream().filter(pos -> pos.getY() == 0).collect(Collectors.toSet());
        Deque<BlockPos> next = new ArrayDeque<>(seen);
        while (!next.isEmpty()) {
            BlockPos at = next.remove();
            for (Direction side : Direction.values()) {
                BlockPos to = at.relative(side);
                if (blocks.containsKey(to) && carries(blocks.get(to), side) && seen.add(to)) {
                    next.add(to);
                }
            }
        }
        return seen;
    }

    private static boolean carries(BlockState above, Direction side) {
        String name = BuiltInRegistries.BLOCK.getKey(above.getBlock()).getPath();
        if (name.endsWith("lantern")) {
            return side == (above.getValue(BlockStateProperties.HANGING) ? Direction.DOWN : Direction.UP);
        }
        if (above.is(Blocks.CHAIN)) {
            return side == Direction.DOWN;
        }
        return !name.endsWith("_pot") && !name.endsWith("campfire") && !name.endsWith("_parapet") || side == Direction.UP;
    }

    private static Map<BlockPos, BlockState> blocks(ResourceLocation id) {
        CompoundTag template = FolkCity.template(id);
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (Tag tag : template.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            ListTag at = block.getList("pos", Tag.TAG_INT);
            blocks.put(new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2)), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(block.getInt("state"))));
        }
        return blocks;
    }
}
