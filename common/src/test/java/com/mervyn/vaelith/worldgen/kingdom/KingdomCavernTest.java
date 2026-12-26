package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Relief;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern.Star;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern.StarShape;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class KingdomCavernTest {

    @Test
    void domeIsSealedBesideEveryHangingSpike() {
        for (int seed = 0; seed < 40; seed++) {
            KingdomCavern cavern = cavern(seed, 92 + seed % 21, 92 + seed * 7 % 21);
            int e = cavern.extent();
            for (int x = -e; x <= e; x++) {
                for (int z = -e; z <= e; z++) {
                    if (!cavern.inside(x, z)) {
                        continue;
                    }
                    int roof = cavern.roof(x, z);
                    for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (cavern.inside(x + side[0], z + side[1])) {
                            assertTrue(cavern.ceiling(x + side[0], z + side[1]) - 1 <= roof, "seed " + seed + " open beside " + x + " " + z);
                        }
                    }
                }
            }
        }
    }

    @Test
    void theWholeFloorIsInTheKingdomBiome() {
        for (long seed = 0; seed < 24; seed++) {
            KingdomCavern cavern = cavern(seed, 80 + (int) seed * 2, 126 - (int) seed * 2);
            int shiftX = (int) seed & 3;
            int shiftZ = (int) seed >> 1 & 3;
            int shiftY = (int) seed >> 2 & 3;
            for (int dx = -cavern.extent(); dx <= cavern.extent(); dx++) {
                for (int dz = -cavern.extent(); dz <= cavern.extent(); dz++) {
                    if (!cavern.inside(dx, dz)) {
                        continue;
                    }
                    int h = cavern.rim(dx, dz, 0);
                    for (int corner = 0; corner < 8; corner++) {
                        int x = nearCell(dx, shiftX, corner & 1);
                        int y = nearCell(h, shiftY, corner >> 1 & 1);
                        int z = nearCell(dz, shiftZ, corner >> 2);
                        assertTrue(cavern.hasBiome(x, y, z, 0), "seed " + seed + " at " + dx + " " + h + " " + dz + " cell " + x + " " + y + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void noCeilingReachesOverTheTop() {
        int highest = Integer.MIN_VALUE;
        for (long seed = 0; seed < 20; seed++) {
            KingdomCavern cavern = cavern(seed, 100 + (int) seed % 5, 98);
            for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
                for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                    assertTrue(cavern.ceiling(x, z) + KingdomCavern.SHELL <= cavern.top(), "seed " + seed + " at " + x + " " + z);
                }
            }
            highest = Math.max(highest, cavern.top());
        }
        assertEquals(72, highest, "the top decides how high the ground over a city has to be");
    }

    @Test
    void theShellClosesTheCave() {
        List.of("dominion", "celestial").forEach(this::theShellClosesTheCave);
    }

    private void theShellClosesTheCave(String city) {
        for (long seed = 0; seed < 10; seed++) {
            KingdomLayout layout = CityWorld.planned(city, seed).orElseThrow();
            KingdomCavern cavern = layout.cavern();
            List<StructurePiece> pieces = CityWorld.pieces(layout, city);
            CityWorld world = new CityWorld(at -> Blocks.GLASS.defaultBlockState()).draw(pieces.subList(0, 1), CityWorld.chunks(pieces));
            for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
                for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                    if (!cavern.inside(x, z)) {
                        continue;
                    }
                    int floor = KingdomGroundPiece.floor(layout.ground(), x, z);
                    String where = city + " " + seed + " at " + x + " " + z;
                    for (int y = floor; y < cavern.ceiling(x, z); y++) {
                        if (untouched(world, x, y, z) || untouched(world, x + 1, y, z) || untouched(world, x - 1, y, z) || untouched(world, x, y, z + 1) || untouched(world, x, y, z - 1)) {
                            fail("open at y " + y + ", " + where);
                        }
                    }
                    assertTrue(world.at(x, floor - 1, z).isSolidRender(world.level, BlockPos.ZERO), "no floor, " + where);
                    for (int up = 0; up <= KingdomCavern.SHELL; up++) {
                        assertTrue(world.at(x, cavern.ceiling(x, z) + up, z).isSolidRender(world.level, BlockPos.ZERO), "thin roof, " + where);
                    }
                }
            }
        }
    }

    private static boolean untouched(CityWorld world, int x, int y, int z) {
        return world.at(x, y, z).is(Blocks.GLASS);
    }

    @Test
    void waterThatSpilledInIsSweptAndTheLakeStays() {
        KingdomLayout layout = HandMadeCity.LAYOUT;
        KingdomGround ground = layout.ground();
        List<StructurePiece> pieces = CityWorld.pieces(layout, "dominion");
        CityWorld world = new CityWorld(at -> (at.x + 3 * at.z & 7) == 0 ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
        everywhere(layout.cavern(), (x, z) -> {
            int floor = ground.level(x, z);
            for (int y = floor; y < layout.cavern().ceiling(x, z); y++) {
                boolean lake = ground.kind(x, z) == Kind.WATER && y < layout.waterLevel().orElseThrow();
                assertEquals(lake, world.at(x, y, z).is(Blocks.WATER), () -> "at " + x + " " + z);
            }
        });
    }

    @Test
    void dripstoneIsSweptButNotOutOfTheHouses() {
        KingdomLayout layout = HandMadeCity.LAYOUT;
        List<StructurePiece> pieces = CityWorld.pieces(layout, "dominion");
        CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
        Point house = layout.lots().getFirst().rect().middle();
        Point street = new Point(layout.portal().at().x(), layout.portal().at().z());
        for (Point at : List.of(house, street)) {
            BlockPos pos = CityWorld.CENTRE.offset(at.x(), layout.ground().level(at.x(), at.z()) + 1, at.z());
            world.level.setBlock(pos, Blocks.DRIPSTONE_BLOCK.defaultBlockState(), 2);
            world.draw(pieces.subList(0, 1), List.of(new ChunkPos((pos.getX() >> 4) + 1, pos.getZ() >> 4), new ChunkPos((pos.getX() >> 4) - 1, pos.getZ() >> 4)));
            assertEquals(at == house, world.block(pos).is(Blocks.DRIPSTONE_BLOCK), at + " has " + world.block(pos));
        }
    }

    @Test
    void chunksDecoratedLaterAlreadyHaveTheBiome() {
        KingdomLayout layout = CityWorld.planned("dominion", 3).orElseThrow();
        KingdomCavernPiece piece = new KingdomCavernPiece(CityWorld.CENTRE, layout.cavern(), layout.ground(), layout.portal(), layout.crowns(), "dominion", CityWorld.KINGDOM.location());
        CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState());
        ProtoChunk decorated = (ProtoChunk) world.level.getChunk(0, 1);
        decorated.setPersistedStatus(ChunkStatus.FEATURES);
        world.draw(List.of(piece), List.of(ChunkPos.ZERO));
        assertTrue(biomeInTheHall(world, 0, 0).is(CityWorld.KINGDOM));
        assertTrue(biomeInTheHall(world, 1, 0).is(CityWorld.KINGDOM), "geodes of the next chunk would reach into the hall");
        assertTrue(biomeInTheHall(world, 0, 1).is(Biomes.PLAINS), "a finished chunk was stamped by its neighbour");
    }

    private static Holder<Biome> biomeInTheHall(CityWorld world, int x, int z) {
        return world.level.getChunk(x, z).getNoiseBiome(QuartPos.fromSection(x), QuartPos.fromBlock(CityWorld.CENTRE.getY() + 10), QuartPos.fromSection(z));
    }

    @Test
    void crownsHangUnlitFromTheCeiling() {
        KingdomLayout layout = HandMadeCity.LAYOUT;
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        KingdomCavernPiece piece = (KingdomCavernPiece) CityWorld.pieces(layout, "dominion").getFirst();
        assertEquals(4 * layout.crowns().size(), piece.deadLights().size());
        piece.deadLights().forEach(at -> assertFalse(world.block(at).getValue(BlockStateProperties.LIT), "lit at " + at));
        for (Point crown : layout.crowns()) {
            assertTrue(world.at(crown.x(), layout.cavern().ceiling(crown.x(), crown.z()) - 1, crown.z()).is(Blocks.CHAIN));
        }
    }

    @Test
    void reliefMovesNoStreetLotOrLake() {
        for (String city : List.of("dominion", "celestial")) {
            CitySettings with = CityCodecTest.city(city);
            CitySettings without = settings(with, bare(with.cavern()));
            Map<ResourceLocation, Template> templates = with.templates().distinct().collect(Collectors.toMap(Function.identity(), id -> Template.of(CityWorld.template(id))));
            for (long seed = 0; seed < 60; seed++) {
                Optional<KingdomLayout> now = KingdomPlanner.plan(with, templates, seed);
                Optional<KingdomLayout> before = KingdomPlanner.plan(without, templates, seed);
                String where = city + " " + seed;
                assertEquals(before.isPresent(), now.isPresent(), where);
                if (now.isEmpty()) {
                    continue;
                }
                KingdomLayout a = before.get();
                KingdomLayout b = now.get();
                assertEquals(a.districts(), b.districts(), where);
                assertEquals(a.ground().lowest(), b.ground().lowest(), where);
                assertEquals(a.cavern().top(), b.cavern().top(), where);
                everywhere(b.cavern(), (x, z) -> {
                    Kind kind = a.ground().kind(x, z);
                    assertEquals(kind, b.ground().kind(x, z), () -> where + " at " + x + " " + z);
                    if (kind != Kind.BARE) {
                        assertEquals(a.ground().level(x, z), b.ground().level(x, z), () -> where + " " + kind + " at " + x + " " + z);
                    }
                });
            }
        }
    }

    @Test
    void veinsOnlyReplaceRockThatWasThereInAllFourTurns() {
        for (String city : List.of("dominion", "celestial")) {
            CavernSet shape = CityCodecTest.city(city).cavern();
            Relief relief = shape.relief().orElseThrow();
            Set<Block> rock = Stream.concat(bare(shape).blocks(), relief.buttress().stream().flatMap(crag -> Stream.of(crag.body(), crag.top()))).map(BuiltInRegistries.BLOCK::get).collect(Collectors.toSet());
            Set<Block> vein = Stream.concat(Stream.of(relief.core()), relief.rim().stream()).map(BuiltInRegistries.BLOCK::get).collect(Collectors.toSet());
            Block core = BuiltInRegistries.BLOCK.get(relief.core());
            KingdomLayout layout = CityWorld.planned(city, 8).orElseThrow();
            CityWorld before = cavernOnly(layout, bare(layout.cavern()), 0, city);
            CityWorld now = cavernOnly(layout, layout.cavern(), 0, city);
            int cores = 0;
            int e = layout.cavern().extent();
            int bottom = layout.ground().lowest();
            int top = layout.cavern().top();
            List<CityWorld> turned = IntStream.range(1, 4).mapToObj(by -> cavernOnly(layout, layout.cavern(), by, city)).toList();
            for (int x = -e; x <= e; x++) {
                for (int z = -e; z <= e; z++) {
                    boolean inside = layout.cavern().inside(x, z);
                    int floor = inside ? KingdomGroundPiece.floor(layout.ground(), x, z) : 0;
                    for (int y = bottom; y < top; y++) {
                        BlockState here = now.at(x, y, z);
                        for (int by = 1; by < 4; by++) {
                            Point at = new Point(x, z).turned(by);
                            BlockState there = turned.get(by - 1).at(at.x(), y, at.z());
                            if (there != here && !(there.isAir() && here.isAir())) {
                                fail(city + " looks different turned " + by + " at " + x + " " + y + " " + z);
                            }
                        }
                        BlockState was = before.at(x, y, z);
                        if (here.is(core)) {
                            cores++;
                            assertTrue(y <= relief.to(), city + " glows too high at " + x + " " + y + " " + z);
                        }
                        if (here != was) {
                            String where = city + " at " + x + " " + y + " " + z;
                            assertTrue(rock.contains(was.getBlock()) && (vein.contains(here.getBlock()) || rock.contains(here.getBlock())), was + " became " + here + ", " + where);
                            boolean crag = layout.cavern().buttressTop(x, z).map(BuiltInRegistries.BLOCK::get).filter(here::is).isPresent();
                            assertFalse(vein.contains(here.getBlock()) && inside && y == floor - 1 && !crag, "a vein in the floor, " + where);
                        }
                    }
                }
            }
            assertTrue(cores > 20, city + " has only " + cores + " glowing blocks");
        }
    }

    private static CityWorld cavernOnly(KingdomLayout layout, KingdomCavern cavern, int by, String city) {
        KingdomLayout.Portal portal = layout.portal();
        KingdomCavernPiece piece = new KingdomCavernPiece(CityWorld.CENTRE, cavern.turned(by), layout.ground().turned(by), portal, List.of(), city, null);
        return new CityWorld(at -> Blocks.GLASS.defaultBlockState()).draw(List.of(piece), CityWorld.chunks(List.of(piece)));
    }

    private static CavernSet bare(CavernSet shape) {
        return new CavernSet(shape.radius(), shape.squash(), shape.corners(), shape.dome(), shape.rimHeight(), shape.vault(), shape.rim(), Optional.empty(), shape.ground(), shape.glow(), shape.stars(), shape.crowns());
    }

    private static KingdomCavern bare(KingdomCavern cavern) {
        return new KingdomCavern(bare(cavern.shape()), cavern.radiusX(), cavern.radiusZ(), cavern.rimHeight(), cavern.seed(), cavern.turns(), cavern.lowestCeiling(), cavern.hollows());
    }

    private static CitySettings settings(CitySettings city, CavernSet cavern) {
        return new CitySettings(cavern, city.layout(), city.roads(), city.landmark(), city.districts(), city.homes(), city.cornerHomes(), city.houseStyles(), city.altarCourt(), city.hutPlot(), city.lamps(), city.glow(), city.water());
    }

    @Test
    void aFewLoneStarsAreLeftInADeadSky() {
        for (long seed = 0; seed < 40; seed++) {
            KingdomCavern cavern = KingdomCavern.draw(CityCodecTest.city("celestial").cavern(), 0, RandomSource.create(seed));
            List<Star> stars = cavern.stars();
            List<Star> lit = stars.stream().filter(Star::lit).toList();
            assertTrue(lit.size() >= 6 && lit.size() <= 8, "seed " + seed + " has " + lit.size() + " of " + stars.size() + " lit");
            assertTrue(lit.stream().allMatch(star -> star.shape() == StarShape.LONE), "seed " + seed);
            assertTrue(stars.stream().map(Star::shape).collect(Collectors.toSet()).containsAll(Set.of(StarShape.values())), "seed " + seed + " has only one kind of star");
        }
    }

    @Test
    void theFireInTheChasmIsNotSwept() {
        KingdomLayout layout = CityWorld.planned("dominion", 8).orElseThrow();
        KingdomGround ground = layout.ground();
        List<StructurePiece> cavern = CityWorld.pieces(layout, "dominion").subList(0, 1);
        List<ChunkPos> chunks = CityWorld.chunks(cavern);
        CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(cavern, chunks);
        List<BlockPos> beds = new ArrayList<>();
        everywhere(layout.cavern(), (x, z) -> {
            if (ground.kind(x, z) == Kind.CHASM) {
                beds.add(CityWorld.CENTRE.offset(x, ground.level(x, z) - 1, z));
            }
        });
        assertFalse(beds.isEmpty());
        beds.forEach(bed -> world.level.setBlock(bed, Blocks.LAVA.defaultBlockState(), 2));
        beds.forEach(bed -> world.level.setBlock(bed.above(3), Blocks.LAVA.defaultBlockState(), 2));
        ChunkPos here = new ChunkPos(beds.getFirst());
        world.draw(cavern, List.of(new ChunkPos(here.x + 1, here.z)));
        for (BlockPos bed : beds) {
            if (new ChunkPos(bed).equals(here)) {
                assertTrue(world.block(bed).is(Blocks.LAVA), "the bed was swept at " + bed);
                assertTrue(world.block(bed.above(3)).isAir(), "stray lava stayed at " + bed);
            }
        }
    }

    static void everywhere(KingdomCavern cavern, BiConsumer<Integer, Integer> look) {
        for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
            for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                if (cavern.inside(x, z)) {
                    look.accept(x, z);
                }
            }
        }
    }

    private static KingdomCavern cavern(long seed, int radiusX, int radiusZ) {
        return new KingdomCavern(CityCodecTest.city(seed % 2 == 0 ? "dominion" : "celestial").cavern(), radiusX, radiusZ, 10, seed * 7919, 0, 0, List.of());
    }

    private static int nearCell(int block, int shift, int next) {
        return (Math.floorDiv(block + shift - 2, 4) + next) * 4 + 2 - shift;
    }
}
