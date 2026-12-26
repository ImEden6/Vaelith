package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.OutfitProcessor;
import com.mervyn.vaelith.worldgen.WoundProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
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
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    private static final Set<String> UPSTAIRS_MAY_FALL = Set.of("dominion");
    private static final List<Set<Side>> OPEN = List.of(Set.of(), Set.of(Side.LEFT), Set.of(Side.RIGHT), Set.of(Side.LEFT, Side.RIGHT));
    private static final double MOST_WITHOUT_LIGHT = 0.3;
    private static final int NEXT_DOOR = 8;
    private static final int FRONT = 11;
    private static final int ROOF = 15;
    private static final int BIG_HOLE = 16;
    private static final double MOST_TORN = 0.8;
    private static final double MOST_BURNT = 0.1;
    private static final int GROUND_FLOOR = 4;

    private record Home(String city, ResourceLocation template, Map<BlockPos, BlockState> blocks, Set<BlockPos> clear, List<List<OutfitProcessor>> outfits) {
    }

    @BeforeAll
    static void start() {
        CityWorld.start();
    }

    private static WoundSet celestial() {
        return (WoundSet) dressing("celestial", "wounds");
    }

    private static Dressing dressing(String city, String key) {
        JsonObject structure = FolkCity.json("/data/vaelith/worldgen/structure/" + city + "_kingdom.json");
        return structure.has(key) ? Dressing.CODEC.parse(JsonOps.INSTANCE, structure.get(key)).getOrThrow() : Dressing.NONE;
    }

    private static <T> T processor(ResourceLocation id, MapCodec<T> codec) {
        JsonObject list = FolkCity.json("/data/" + id.getNamespace() + "/worldgen/processor_list/" + id.getPath() + ".json");
        assertEquals(1, list.getAsJsonArray("processors").size(), id.toString());
        return codec.codec().parse(JsonOps.INSTANCE, list.getAsJsonArray("processors").get(0)).getOrThrow();
    }

    private static WoundProcessor wound(ResourceLocation id) {
        return processor(id, WoundProcessor.CODEC);
    }

    private static void each(BiConsumer<Home, ResourceLocation> check) {
        for (String city : CITIES) {
            dressing(city, "wounds").looks().forEach((template, looks) -> {
                Home home = home(city, template);
                looks.stream().flatMap(look -> look.apply().stream()).forEach(id -> check.accept(home, id));
            });
        }
    }

    private static void eachDressed(BiConsumer<Home, OutfitProcessor> check) {
        Set<ResourceLocation> homes = FolkCity.theme("dominion").sites().keySet();
        dressing("dominion", "outfits").looks().keySet().stream().filter(homes::contains).map(id -> home("dominion", id))
                .forEach(home -> home.outfits.stream().flatMap(List::stream).forEach(outfit -> check.accept(home, outfit)));
    }

    private static List<List<OutfitProcessor>> mixes(Home home) {
        List<List<OutfitProcessor>> mixes = List.of(List.of());
        for (List<OutfitProcessor> layer : home.outfits) {
            mixes = mixes.stream().flatMap(mix -> layer.stream().map(outfit -> Stream.concat(mix.stream(), Stream.of(outfit)).toList())).toList();
        }
        return mixes;
    }

    private static Set<BlockPos> taken(Home home) {
        Site site = FolkCity.theme(home.city).sites().get(home.template);
        Set<BlockPos> taken = cells(FolkCity.theme(home.city).works().orElseThrow().adds().get(home.template));
        taken.addAll(cells(site.furniture()));
        site.belongings().stream().map(Belonging::pos).forEach(taken::add);
        return taken;
    }

    @Test
    void everyListIsThere() {
        for (String city : CITIES) {
            for (String key : List.of("outfits", "wounds")) {
                dressing(city, key).looks().forEach((template, looks) -> looks.forEach(look -> look.apply().forEach(id -> {
                    JsonObject list = FolkCity.json("/data/" + id.getNamespace() + "/worldgen/processor_list/" + id.getPath() + ".json").getAsJsonArray("processors").get(0).getAsJsonObject();
                    assertTrue(Stream.of("parts", "dark", "lit", "cut", "glows").anyMatch(part -> list.has(part) && !list.getAsJsonArray(part).isEmpty()), id + " does nothing to " + template);
                })));
            }
        }
    }

    @Test
    void everyDominionHomeIsHurt() {
        Dressing wounds = dressing("dominion", "wounds");
        Set<ResourceLocation> homes = FolkCity.theme("dominion").sites().keySet().stream().filter(id -> id.getPath().startsWith("kingdom/home_")).collect(Collectors.toSet());
        assertEquals(homes, wounds.looks().keySet());
        wounds.looks().forEach((home, looks) -> {
            long lit = looks.stream().filter(look -> look.apply().stream().anyMatch(id -> wound(id).parts().stream().anyMatch(part -> isLit(part.block())))).count();
            assertTrue(lit > 0 && lit * 3 <= looks.size() + 2, home + " has light in " + lit + " of " + looks.size());
        });
        for (KingdomLayout layout : KingdomPlannerTest.plans("dominion").subList(0, SEEDS)) {
            Map<Lot, Dressing.Look> chosen = wounds.choose(layout);
            layout.lots().stream().filter(lot -> homes.contains(lot.template())).forEach(lot -> assertTrue(chosen.containsKey(lot), lot + " is whole"));
            chosen.forEach((lot, look) -> look.rubble().forEach(heap -> {
                Point at = lot.inWorld(heap.at().x(), heap.at().z());
                assertFalse(lot.rect().contains(at.x(), at.z()), lot + " has its rubble indoors at " + at);
            }));
        }
    }

    @Test
    void mostHomesAreTornOpenToTheStreet() {
        Set<ResourceLocation> open = new HashSet<>();
        each((home, id) -> {
            long wall = wound(id).left().entrySet().stream().filter(cell -> cell.getValue().isAir() && cell.getKey().getZ() >= FRONT && cell.getKey().getY() < ROOF && isFull(home.blocks.get(cell.getKey()))).count();
            if (wall >= BIG_HOLE) {
                open.add(id);
            }
        });
        Dressing wounds = dressing("dominion", "wounds");
        List<Dressing.Look> looks = KingdomPlannerTest.plans("dominion").subList(0, SEEDS).stream().flatMap(layout -> wounds.choose(layout).values().stream()).toList();
        long torn = looks.stream().filter(look -> look.apply().stream().anyMatch(open::contains)).count();
        System.out.println("dominion: " + torn + " of " + looks.size() + " homes torn open to the street");
        assertTrue(torn >= looks.size() * MOST_TORN, torn + " of " + looks.size() + " are torn open");
    }

    @Test
    void burntHomesAreRareAndApart() {
        Dressing wounds = dressing("dominion", "wounds");
        Set<ResourceLocation> burnt = new HashSet<>();
        wounds.looks().values().stream().flatMap(List::stream).flatMap(look -> look.apply().stream()).forEach(id -> {
            long embers = wound(id).parts().stream().filter(part -> part.block().is(Blocks.MAGMA_BLOCK)).count();
            assertTrue(embers == 0 || embers >= 2 && embers <= 4, id + " has " + embers + " embers");
            if (embers > 0) {
                burnt.add(id);
            }
        });
        int homes = 0;
        int all = 0;
        for (KingdomLayout layout : KingdomPlannerTest.plans("dominion").subList(0, SEEDS)) {
            Map<Lot, Dressing.Look> chosen = wounds.choose(layout);
            List<Lot> black = chosen.keySet().stream().filter(lot -> chosen.get(lot).apply().stream().anyMatch(burnt::contains)).toList();
            homes += chosen.size();
            all += black.size();
            black.forEach(lot -> black.stream().filter(other -> other != lot).forEach(other ->
                    assertFalse(other.rect().inflate(APART).intersects(lot.rect()), lot + " and " + other + " are both burnt")));
        }
        System.out.println("dominion: " + all + " of " + homes + " homes burnt");
        assertTrue(all > 0 && all <= homes * MOST_BURNT, all + " of " + homes + " are burnt");
    }

    private static boolean isLit(BlockState state) {
        return state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
    }

    @Test
    void outfitsLeaveRoomForPeople() {
        eachDressed((home, outfit) -> {
            Set<BlockPos> taken = taken(home);
            assertTrue(Collections.disjoint(taken, outfit.worn().keySet()), home.template + " wears something where people put things");
            assertTrue(outfit.glows().stream().noneMatch(glow -> taken.contains(glow.pos())), home.template + " glows where people put things");
            Set<BlockPos> walked = new HashSet<>(home.clear);
            walked.removeAll(taken);
            walked.retainAll(outfit.worn().keySet());
            walked.removeIf(pos -> !outfit.worn().get(pos).isSolid());
            assertEquals(Set.of(), walked, home.template + " is in people's way");
            assertTrue(outfit.worn().values().stream().noneMatch(WoundTest::isLit), home.template + " burns in the dead city");
        });
    }

    @Test
    void mostWindowsGlow() {
        eachDressed((home, outfit) -> {
            for (Set<Side> sides : OPEN) {
                Map<BlockPos, BlockState> whole = withSides(home, sides);
                List<BlockPos> lamps = whole.keySet().stream().filter(pos -> name(whole.get(pos)).equals("placeholder_light")
                        && Direction.Plane.HORIZONTAL.stream().anyMatch(side -> whole.get(pos.relative(side)) != null && name(whole.get(pos.relative(side))).endsWith("_pane"))).toList();
                List<BlockPos> dark = lamps.stream().filter(outfit.dark()::contains).toList();
                assertTrue(dark.size() <= lamps.size() * MOST_WITHOUT_LIGHT, home.template + " open on " + sides + " has " + dark.size() + " of " + lamps.size() + " dark");
                assertTrue(dark.stream().noneMatch(pos -> pos.getY() <= GROUND_FLOOR), home.template + " is dark downstairs");
            }
        });
    }

    @Test
    void holesAreLit() {
        each((home, id) -> {
            if (home.outfits.isEmpty()) {
                return;
            }
            WoundProcessor wound = wound(id);
            Set<BlockPos> taken = taken(home);
            assertTrue(!wound.glows().isEmpty() || wound.left().size() < 100, id + " has a black hole");
            wound.glows().forEach(glow -> assertTrue(!taken.contains(glow.pos()) && wound.left().getOrDefault(glow.pos(), Blocks.AIR.defaultBlockState()).isAir(), id + " can't glow at " + glow.pos()));
        });
    }

    @Test
    void nothingBloomsInADeadHome() {
        each((home, id) -> {
            WoundProcessor wound = wound(id);
            for (List<OutfitProcessor> outfits : mixes(home)) {
                Map<BlockPos, BlockState> after = new HashMap<>();
                outfits.forEach(outfit -> after.putAll(outfit.worn()));
                after.putAll(wound.left());
                after.forEach((pos, state) -> assertFalse(state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR && pot.getPotted() != Blocks.DEAD_BUSH, id + " has " + state + " at " + pos));
            }
        });
    }

    @Test
    void neighboursAreHurtInDifferentWays() {
        Dressing wounds = dressing("dominion", "wounds");
        for (KingdomLayout layout : KingdomPlannerTest.plans("dominion").subList(0, SEEDS)) {
            Map<Lot, Dressing.Look> chosen = wounds.choose(layout);
            chosen.forEach((lot, look) -> chosen.forEach((other, same) -> assertFalse(other != lot && same.equals(look) && other.rect().inflate(NEXT_DOOR).intersects(lot.rect()), lot + " and " + other + " are both " + look)));
        }
    }

    @Test
    void everyHomeButTheCornersHasBoth() {
        CitySettings settings = CityCodecTest.city("celestial");
        Set<ResourceLocation> corners = Set.of(settings.cornerHomes().east().template(), settings.cornerHomes().west().template());
        Set<ResourceLocation> homes = FolkCity.theme("celestial").sites().keySet().stream().filter(id -> id.getPath().startsWith("kingdom/home_") && !corners.contains(id)).collect(Collectors.toSet());
        assertEquals(homes, celestial().templates().keySet());
        celestial().templates().forEach((home, choice) -> assertFalse(choice.roof().isEmpty() || choice.panes().isEmpty(), home.toString()));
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
            wound.parts().forEach(part -> assertTrue(home.blocks.containsKey(part.pos()), id + " leaves something out of the home at " + part.pos()));
            wound.left().forEach((pos, left) -> {
                BlockState bare = home.blocks.get(pos);
                List<BlockState> was = Stream.concat(Stream.of(home.blocks, opened).map(blocks -> blocks.get(pos)), home.outfits.stream().flatMap(List::stream).map(outfit -> outfit.worn().get(pos))).filter(Objects::nonNull).toList();
                assertFalse(was.isEmpty(), id + " reaches out of the home at " + pos);
                assertFalse(was.stream().allMatch(state -> state.is(left.getBlock())), id + " leaves " + pos + " as it was");
                assertFalse(bare != null && bare.hasBlockEntity(), id + " tears " + bare + " out");
            });
            assertTrue(wound.left().values().stream().filter(BlockState::isAir).count() > 3, id.toString());
        });
    }

    @Test
    void nothingIsLeftHanging() {
        each((home, id) -> {
            WoundProcessor wound = wound(id);
            for (Set<Side> sides : OPEN) {
                Map<BlockPos, BlockState> bare = withSides(home, sides);
                for (List<OutfitProcessor> outfits : mixes(home)) {
                    Map<BlockPos, BlockState> whole = new HashMap<>(bare);
                    outfits.forEach(outfit -> whole.putAll(outfit.worn()));
                    assertStands(home, wound, whole, id + " with a side open on " + sides + " in " + outfits.stream().map(outfit -> outfit.worn().size()).toList());
                }
            }
        });
    }

    private static void assertStands(Home home, WoundProcessor wound, Map<BlockPos, BlockState> whole, String ctx) {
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
            } else if (home.outfits.isEmpty() && !part.block().is(Blocks.COBWEB) && !(part.block().getBlock() instanceof FenceBlock)) {
                assertTrue(after.containsKey(part.pos().below()), ctx + " has nothing under " + part);
            }
        }
    }

    @Test
    void floorsAndShelvesReachAWall() {
        each((home, id) -> {
            if (home.outfits.isEmpty()) {
                return;
            }
            Map<BlockPos, BlockState> after = new HashMap<>(home.blocks);
            after.putAll(wound(id).left());
            after.values().removeIf(BlockState::isAir);
            Set<BlockPos> put = wound(id).parts().stream().map(WearSet.Part::pos).filter(after::containsKey).collect(Collectors.toSet());
            Deque<BlockPos> next = new ArrayDeque<>(after.keySet());
            next.removeAll(put);
            while (!next.isEmpty()) {
                BlockPos pos = next.poll();
                Direction.stream().filter(side -> put.contains(pos.relative(side)) && touch(after.get(pos), after.get(pos.relative(side)), side)).map(pos::relative).forEach(to -> {
                    put.remove(to);
                    next.add(to);
                });
            }
            assertEquals(Map.of(), put.stream().collect(Collectors.toMap(pos -> pos, after::get)), id + " leaves something in the air");
        });
    }

    private static boolean touch(BlockState one, BlockState other, Direction side) {
        return one.getBlock() instanceof SlabBlock && other.getBlock() instanceof SlabBlock
                || Shapes.joinIsNotEmpty(one.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).getFaceShape(side), other.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).getFaceShape(side.getOpposite()), BooleanOp.AND);
    }

    @Test
    void outfitsHoldTogether() {
        Set<ResourceLocation> done = new HashSet<>();
        eachDressed((home, any) -> {
            if (!done.add(home.template)) {
                return;
            }
            for (Set<Side> sides : OPEN) {
                Map<BlockPos, BlockState> bare = withSides(home, sides);
                for (List<OutfitProcessor> outfits : mixes(home)) {
                    Map<BlockPos, BlockState> whole = new HashMap<>(bare);
                    outfits.forEach(outfit -> whole.putAll(outfit.worn()));
                    Set<BlockPos> loose = loose(whole);
                    loose.removeAll(loose(bare));
                    assertEquals(Set.of(), loose, home.template + " open on " + sides);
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
        celestial().templates().values().stream().flatMap(choice -> choice.roof().stream()).forEach(id -> {
            List<WearSet.Part> lichen = wound(id).parts().stream().filter(part -> part.block().is(Blocks.GLOW_LICHEN)).toList();
            assertTrue(lichen.size() >= 3 && lichen.size() <= 5, id + " has " + lichen.size());
        });
    }

    @Test
    void theRightHomesAreTorn() {
        for (String city : List.of("celestial")) {
            WoundSet wounds = celestial();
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
        reached(site.door(), full).stream().filter(pos -> !UPSTAIRS_MAY_FALL.contains(city) || pos.getY() <= site.door().getY()).forEach(pos -> clear.addAll(List.of(pos.below(), pos, pos.above())));
        JsonObject structure = FolkCity.json("/data/vaelith/worldgen/structure/" + city + "_kingdom.json");
        List<List<OutfitProcessor>> outfits = !structure.has("outfits") || !structure.getAsJsonObject("outfits").has(id.toString()) ? List.of() : structure.getAsJsonObject("outfits").getAsJsonArray(id.toString()).asList().stream()
                .map(layer -> Dressing.Layer.CODEC.parse(JsonOps.INSTANCE, layer).getOrThrow())
                .map(layer -> Stream.concat(layer.options().stream(), Stream.of(layer.first())).flatMap(List::stream).map(option -> option.apply().isEmpty() ? new OutfitProcessor(List.of(), List.of(), List.of(), List.of()) : processor(option.apply().getFirst(), OutfitProcessor.CODEC)).toList()).toList();
        return new Home(city, id, blocks, clear, outfits);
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
                if (blocks.containsKey(to) && carries(blocks.get(at), blocks.get(to), side) && seen.add(to)) {
                    next.add(to);
                }
            }
        }
        return seen;
    }

    private static boolean carries(BlockState support, BlockState above, Direction side) {
        String name = name(above);
        if (name.endsWith("lantern")) {
            return side == (above.getValue(BlockStateProperties.HANGING) ? Direction.DOWN : Direction.UP)
                    && (support.is(Blocks.CHAIN) || support.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side, SupportType.CENTER));
        }
        if (above.is(Blocks.CHAIN)) {
            return side == Direction.DOWN;
        }
        return !name.endsWith("_pot") && !name.startsWith("potted_") && !name.endsWith("_carpet") && !name.endsWith("campfire") && !name.endsWith("_parapet") || side == Direction.UP;
    }

    private static String name(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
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
