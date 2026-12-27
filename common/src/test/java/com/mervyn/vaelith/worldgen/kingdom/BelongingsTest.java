package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BelongingsTest {

    private static final Map<String, FolkTheme> THEMES = Map.of("dominion", FolkCity.theme("dominion"), "celestial", FolkCity.theme("celestial"));
    private static final Map<String, Set<String>> TAGS = Map.ofEntries(
            Map.entry("seats_dominion", Set.of("create:brown_seat", "create:black_seat", "quark:brown_stool", "quark:black_stool",
                    "mcwfurnitures:spruce_chair", "mcwfurnitures:spruce_striped_chair", "mcwfurnitures:spruce_stool_chair")),
            Map.entry("seats_celestial", Set.of("create:light_blue_seat", "create:white_seat", "quark:light_blue_stool", "quark:white_stool",
                    "mcwfurnitures:spruce_chair", "mcwfurnitures:spruce_striped_chair", "mcwfurnitures:spruce_stool_chair")),
            Map.entry("tables", Set.of("mcwfurnitures:spruce_table", "mcwfurnitures:spruce_end_table")),
            Map.entry("pots_dominion", Set.of("quark:potted_wheat", "quark:potted_large_fern", "supplementaries:potted_flax")),
            Map.entry("pots_celestial", Set.of("quark:potted_lilac", "quark:potted_peony", "supplementaries:potted_flax")),
            Map.entry("candles_dominion", Set.of("supplementaries:candle_holder", "mcwlights:golden_candle_holder", "mcwlights:golden_low_candle_holder")),
            Map.entry("candles_celestial", Set.of("supplementaries:candle_holder_white", "mcwlights:iron_candle_holder", "mcwlights:iron_low_candle_holder")),
            Map.entry("keepsakes_dominion", Set.of("supplementaries:globe_sepia")),
            Map.entry("keepsakes_celestial", Set.of("supplementaries:globe")),
            Map.entry("stowage", Set.of("create:bound_cardboard_block", "create:andesite_casing", "supplementaries:flax_block")),
            Map.entry("notes", Set.of("create:clipboard")));
    private static final int UPSTAIRS = 6;
    private static final double OFF_THE_PATH = 2;

    @Test
    void onlyModBlocksAreInTheTags() {
        TAGS.forEach((tag, ids) -> {
            Set<String> found = new HashSet<>();
            for (JsonElement value : FolkCity.json("/data/vaelith/tags/blocks/belongings/" + tag + ".json").getAsJsonArray("values")) {
                JsonObject entry = value.getAsJsonObject();
                assertFalse(entry.get("required").getAsBoolean(), entry.toString());
                assertTrue(found.add(entry.get("id").getAsString()), entry + " is in " + tag + " twice");
            }
            assertEquals(ids, found, tag);
        });
    }

    @Test
    void everyTagIsUsed() {
        Set<String> used = new TreeSet<>();
        THEMES.forEach((city, theme) -> Stream.concat(theme.sites().values().stream().flatMap(site -> site.belongings().stream()), hut(theme).belongings().stream()).forEach(spot -> {
            String tag = spot.from().location().toString();
            assertTrue(tag.startsWith("vaelith:belongings/"), tag);
            assertFalse(tag.contains("_") && !tag.endsWith("_" + city), city + " takes things from " + tag);
            used.add(tag.substring("vaelith:belongings/".length()));
        }));
        assertEquals(new TreeSet<>(TAGS.keySet()), used);
    }

    @Test
    void everyHomeHasItsSpots() {
        THEMES.forEach((city, theme) -> {
            Map<ResourceLocation, Site> homes = homes(theme);
            assertEquals(theme.sites().keySet().stream().filter(site -> site.getPath().startsWith("kingdom/home_")).collect(Collectors.toSet()), homes.keySet(), city);
            homes.forEach((home, site) -> assertEquals(6, site.belongings().size(), home.toString()));
            assertEquals(2, hut(theme).belongings().size(), city);
            assertEquals(3, theme.belongingsPerHome(), city);
        });
    }

    @Test
    void everySpotIsFreeOrHoldsWhatItReplaces() {
        THEMES.values().forEach(theme -> homes(theme).forEach((home, site) -> {
            Map<BlockPos, String> blocks = blocks(home);
            Map<BlockPos, String> first = names(site.furniture().get(0));
            Set<BlockPos> later = new HashSet<>(names(site.furniture().stream().skip(1).flatMap(List::stream).toList()).keySet());
            later.addAll(names(theme.works().orElseThrow().adds().get(home).stream().flatMap(List::stream).toList()).keySet());
            later.addAll(names(theme.works().orElseThrow().flanks().get(home).values().stream().flatMap(List::stream).toList()).keySet());
            later.addAll(beds(site));
            assertEquals(6, site.belongings().stream().map(Belonging::pos).distinct().count(), home + " uses a spot twice");
            for (Belonging spot : site.belongings()) {
                String ctx = home + " " + spot;
                assertFalse(later.contains(spot.pos()), ctx + " is taken later");
                assertEquals(spot.replaces().map(ResourceLocation::toString).orElse(null), first.getOrDefault(spot.pos(), blocks.get(spot.pos())), ctx);
            }
            BlockPos table = spot(site, "tables").pos();
            assertEquals(table.above(), spot(site, "pots").pos(), home + " has its pot somewhere else");
            assertEquals(table, spot(site, "seats").pos().relative(spot(site, "seats").facing().orElseThrow()), home + " has its seat turned away from the table");
            assertTrue(blocks.containsKey(spot(site, "seats").pos().below()), home + " has no floor under the seat");
            assertEquals("minecraft:barrel", blocks.get(spot(site, "keepsakes").pos().below()), home.toString());
            assertEquals("minecraft:barrel", first.get(spot(site, "candles").pos().below()), home.toString());
            assertEquals("minecraft:spruce_slab", blocks.get(spot(site, "stowage").pos().above()), home.toString());
            assertTrue(blocks.containsKey(spot(site, "stowage").pos().below()), home.toString());
        }));
    }

    @Test
    void theSeatCutsNothingOff() {
        THEMES.values().forEach(theme -> homes(theme).forEach((home, site) -> {
            Set<BlockPos> full = new HashSet<>(blocks(home).keySet());
            Stream.of(site.furniture().stream(), theme.works().orElseThrow().adds().get(home).stream(), theme.works().orElseThrow().flanks().get(home).values().stream()).flatMap(groups -> groups)
                    .forEach(group -> names(group).forEach((pos, name) -> {
                        if (!name.endsWith("_carpet")) {
                            full.add(pos);
                        }
                    }));
            BlockPos seat = spot(site, "seats").pos();
            Set<BlockPos> before = reached(site.door(), full);
            assertTrue(before.contains(seat), home + " has its seat out of reach");
            assertTrue(before.containsAll(beds(site)), home + " has a bed out of reach");
            assertTrue(before.stream().anyMatch(pos -> pos.getY() == UPSTAIRS), home + " has no way up");
            full.addAll(List.of(seat, seat.above(), spot(site, "stowage").pos()));
            before.remove(seat);
            Set<BlockPos> after = reached(site.door(), full);
            before.removeAll(after);
            assertEquals(Set.of(), before, home + " has a corner nobody gets to");
            for (Spot bed : site.homes()) {
                double off = fromTheWay(seat, site.door(), bed.pos());
                assertTrue(off >= OFF_THE_PATH, home + " has its seat " + off + " from the way to " + bed.pos());
            }
        }));
    }

    @Test
    void theHutKeepsItsSpotsClear() {
        THEMES.forEach((city, theme) -> {
            Lodge lodge = hut(theme);
            Map<BlockPos, String> blocks = blocks(lodge.template());
            Belonging notes = lodge.belongings().get(0);
            Belonging candle = lodge.belongings().get(lodge.belongings().size() - 1);
            Set<BlockPos> kept = new HashSet<>(names(lodge.stacks().stream().flatMap(List::stream).toList()).keySet());
            Stream.concat(Stream.of(lodge.door()), lodge.spots().stream().map(Spot::pos)).forEach(pos -> kept.addAll(List.of(pos, pos.above())));
            for (Belonging spot : lodge.belongings()) {
                assertFalse(blocks.containsKey(spot.pos()) || kept.contains(spot.pos()), city + " " + spot);
                assertTrue(spot.replaces().isEmpty(), city + " " + spot);
            }
            assertTrue(blocks.containsKey(notes.pos().relative(notes.facing().orElseThrow().getOpposite())), city + " has nothing behind the notes");
            assertTrue(blocks.containsKey(candle.pos().below()), city + " has nothing under the candle");
        });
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

    private static double fromTheWay(BlockPos seat, BlockPos door, BlockPos bed) {
        Vec3 way = Vec3.atLowerCornerOf(bed.subtract(door)).multiply(1, 0, 1);
        Vec3 off = Vec3.atLowerCornerOf(seat.subtract(door)).multiply(1, 0, 1);
        double along = Mth.clamp(off.dot(way) / way.lengthSqr(), 0, 1);
        return off.distanceTo(way.scale(along));
    }

    private static Belonging spot(Site site, String kind) {
        return site.belongings().stream().filter(spot -> spot.from().location().getPath().startsWith("belongings/" + kind)).findFirst().orElseThrow();
    }

    private static List<BlockPos> beds(Site site) {
        return site.homes().stream().flatMap(bed -> Stream.of(bed.pos(), bed.pos().relative(bed.facing()))).toList();
    }

    private static Lodge hut(FolkTheme theme) {
        return theme.works().orElseThrow().hut().orElseThrow();
    }

    private static Map<ResourceLocation, Site> homes(FolkTheme theme) {
        return theme.sites().entrySet().stream().filter(site -> !site.getValue().belongings().isEmpty()).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static Map<BlockPos, String> names(Collection<Fixture> fixtures) {
        return fixtures.stream().collect(Collectors.toMap(Fixture::pos, fixture -> fixture.block().getString("Name"), (a, b) -> a));
    }

    private static Map<BlockPos, String> blocks(ResourceLocation id) {
        CompoundTag template = FolkCity.template(id);
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        Map<BlockPos, String> blocks = new HashMap<>();
        for (Tag tag : template.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            ListTag at = block.getList("pos", Tag.TAG_INT);
            String name = palette.getCompound(block.getInt("state")).getString("Name");
            if (!name.equals("minecraft:air") && !name.endsWith("_door")) {
                blocks.put(new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2)), name);
            }
        }
        return blocks;
    }
}
