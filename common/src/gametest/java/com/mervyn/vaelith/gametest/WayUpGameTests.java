package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Sweep;
import com.mervyn.vaelith.item.VisitedSites;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRuinPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStairPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Stairs;
import com.mervyn.vaelith.worldgen.kingdom.WayUp;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Corner;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class WayUpGameTests {

    private static final int FAR = 1024;
    private static final int APART = 32;
    private static final int SPILLED = 16;
    private static final int SHAFT = 4;
    private static final int TUNNEL = 10;
    private static final int LAMP_NEAR = 9;
    private static final double STEP = 0.6;
    private static final double TALL = 1.8;
    private static final int PORTAL_STONE = 12;
    private static final int TICKS = 400;
    private static final int FLIGHTS = 8;
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private record Site(ServerLevel level, StructureStart start, KingdomCavernPiece cavern, KingdomStairPiece stair, KingdomRuinPiece ruin, List<ChunkPos> chunks) {

        private StructureStart without() {
            return start(piece -> !(piece instanceof KingdomStairPiece || piece instanceof KingdomRuinPiece));
        }

        private StructureStart start(Predicate<StructurePiece> kept) {
            return new StructureStart(start.getStructure(), start.getChunkPos(), 0, new PiecesContainer(start.getPieces().stream().filter(kept).toList()));
        }

        private void free() {
            chunks.forEach(at -> level.setChunkForced(at.x, at.z, false));
        }
    }

    private record Climb(int side, int shift, int past, boolean clockwise) {

        private Stairs stairs(BlockPos gate, WayUp way, int flights) {
            Direction out = Direction.from2DDataValue(side);
            Direction along = Direction.from2DDataValue(side + 1 & 3);
            int inside = way.spiral().inside();
            BlockPos lane = gate.relative(out, 1 + way.passage().width() / 2);
            int hand = Integer.signum(shift);
            List<BlockPos> path = shift == 0 ? List.of(gate) : List.of(gate, lane, lane.relative(along, shift - hand * (inside / 2 + 1)));
            Corner left = Corner.after(side + 1);
            Corner right = Corner.after(side + 2);
            Corner landing = clockwise ? (shift < 0 ? left : right).turned(past) : (shift > 0 ? right : left).turned(-past);
            BlockPos foot = gate.relative(out, 1 + inside / 2).relative(along, shift);
            return new Stairs(foot, foot.getY() + flights * way.spiral().rise(), landing, clockwise, side, path);
        }
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        Map<String, BiConsumer<GameTestHelper, Site>> bodies = Map.of(
                "leads_to_the_portal", WayUpGameTests::leadsToThePortal,
                "is_sealed", WayUpGameTests::isSealed,
                "opens_only_the_door", WayUpGameTests::opensOnlyTheDoor,
                "is_never_dark", WayUpGameTests::isNeverDark,
                "is_redrawn_by_late_neighbours", WayUpGameTests::isRedrawnByLateNeighbours,
                "lights_up_with_the_landmark", WayUpGameTests::lightsUpWithTheLandmark,
                "holds_no_mending_up", WayUpGameTests::holdsNoMendingUp,
                "is_no_visit", WayUpGameTests::isNoVisit);
        List<TestFunction> tests = new ArrayList<>();
        int plot = 0;
        for (String city : GameTestKit.PALETTES) {
            for (String name : bodies.keySet().stream().sorted().toList()) {
                ChunkPos chunk = new ChunkPos(FAR + APART * plot++, FAR);
                tests.add(test(city + "_way_up_" + name, FLOOR, TICKS, helper -> bodies.get(name).accept(helper, site(helper, city, chunk))));
            }
            ChunkPos turns = new ChunkPos(FAR + APART * plot++, FAR);
            tests.add(test(city + "_stairs_turn_every_way", FLOOR, TICKS, helper -> turnsEveryWay(helper, city, turns)));
            ChunkPos passage = new ChunkPos(FAR + APART * plot++, FAR);
            tests.add(test(city + "_passage_is_never_dark", FLOOR, TICKS, helper -> passageIsNeverDark(helper, city, passage)));
        }
        return tests;
    }

    private static Site site(GameTestHelper helper, String city, ChunkPos chunk) {
        ServerLevel level = helper.getLevel();
        StructureStart start = KingdomGameTests.start(level, city, chunk);
        KingdomStairPiece stair = piece(start, KingdomStairPiece.class);
        return new Site(level, start, piece(start, KingdomCavernPiece.class), stair, piece(start, KingdomRuinPiece.class), forced(level, stair.getBoundingBox()));
    }

    private static <T extends StructurePiece> T piece(StructureStart start, Class<T> type) {
        return start.getPieces().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static List<ChunkPos> forced(ServerLevel level, BoundingBox box) {
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).collect(Collectors.toList());
        chunks.forEach(at -> level.setChunkForced(at.x, at.z, true));
        return chunks;
    }

    private static BoundingBox stone(KingdomStairPiece stair) {
        BoundingBox box = stair.getBoundingBox();
        return new BoundingBox(box.minX() + SPILLED, box.minY(), box.minZ() + SPILLED, box.maxX() - SPILLED, stair.stairs().top() - 2, box.maxZ() - SPILLED);
    }

    private static Set<BlockPos> door(Stairs stairs) {
        Direction across = Direction.from2DDataValue(stairs.side() + 1 & 3);
        return BlockPos.betweenClosedStream(stairs.gate().relative(across, -1), stairs.gate().relative(across, 1).above(4)).map(BlockPos::immutable).collect(Collectors.toSet());
    }

    private static void isWideOpen(GameTestHelper helper, Climb climb, KingdomStairPiece stair, int flights, Map<BlockPos, Double> up) {
        ServerLevel level = helper.getLevel();
        Stairs stairs = stair.stairs();
        int wall = SHAFT - 1;
        int rise = stairs.drop() / flights;
        BlockPos foot = stairs.foot();
        List<BlockPos> steps = BlockPos.betweenClosedStream(foot.offset(-wall, 0, -wall), foot.offset(wall, stairs.drop() - 1, wall)).map(BlockPos::immutable)
                .filter(pos -> level.getBlockState(pos).getBlock() instanceof StairBlock && level.getBlockState(pos).getValue(StairBlock.HALF) == Half.BOTTOM).toList();
        List<BlockPos> landings = IntStream.range(0, flights).boxed().flatMap(flight -> {
            Direction one = Direction.from2DDataValue(stairs.landingAfter(flight).ordinal());
            BlockPos outer = foot.above(flight * rise).relative(one, wall).relative(one.getClockWise(), wall);
            return Stream.of(outer, outer.relative(one, -1), outer.relative(one.getClockWise(), -1), outer.relative(one, -1).relative(one.getClockWise(), -1));
        }).toList();
        List<BlockPos> passage = up.keySet().stream().filter(pos -> pos.getY() == foot.getY() && Math.max(Math.abs(pos.getX() - foot.getX()), Math.abs(pos.getZ() - foot.getZ())) > wall && stone(stair).isInside(pos)).toList();
        helper.assertTrue(steps.size() == flights * rise * 2, climb + " has " + steps.size() + " steps in " + flights + " flights");
        List<BlockPos> lamps = BlockPos.betweenClosedStream(stone(stair)).filter(pos -> level.getBlockState(pos).hasProperty(LampBlock.LIT)).map(BlockPos::immutable).toList();
        Stream.of(steps, landings, passage).flatMap(List::stream).forEach(pos -> {
            helper.assertTrue(up.containsKey(pos), climb + ": nobody gets to " + pos.toShortString() + ", foot at " + foot.toShortString());
            AABB body = new AABB(pos.getX(), up.get(pos) + STEP, pos.getZ(), pos.getX() + 1, up.get(pos) + TALL, pos.getZ() + 1);
            helper.assertTrue(level.noCollision(body), climb + ": something is in the way at " + pos.toShortString() + ", foot at " + foot.toShortString());
            helper.assertTrue(pos.getY() > stairs.top() - 3 * rise || lamps.stream().anyMatch(lamp -> lamp.distManhattan(pos) <= LAMP_NEAR), climb + ": no lamp near " + pos.toShortString() + ", foot at " + foot.toShortString());
        });
    }

    private static Set<BlockPos> open(GameTestHelper helper, KingdomStairPiece stair) {
        ServerLevel level = helper.getLevel();
        Set<BlockPos> door = door(stair.stairs());
        BoundingBox stone = stone(stair);
        Set<BlockPos> open = new HashSet<>(Set.of(stair.stairs().foot()));
        Deque<BlockPos> left = new ArrayDeque<>(open);
        while (!left.isEmpty()) {
            BlockPos here = left.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = here.relative(side);
                boolean leavesByTheDoor = door.contains(here) && side == Direction.from2DDataValue(stair.stairs().side()).getOpposite();
                if (leavesByTheDoor || next.getY() > stone.maxY() || level.getBlockState(next).isSolidRender(level, next)) {
                    continue;
                }
                helper.assertTrue(level.getFluidState(next).isEmpty(), level.getBlockState(next) + " got in at " + next.toShortString());
                helper.assertTrue(stone.isInside(next), "the wall is open at " + here.toShortString() + " to the " + side);
                if (open.add(next)) {
                    left.add(next);
                }
            }
        }
        helper.assertTrue(open.containsAll(door), "the door is shut");
        return open;
    }

    private static Set<BlockPos> seenFrom(Site site, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>(Set.of(from));
        Deque<BlockPos> left = new ArrayDeque<>(seen);
        while (!left.isEmpty()) {
            BlockPos here = left.poll();
            if (site.level.getBlockState(here).getCollisionShape(site.level, here).isEmpty()) {
                Direction.stream().map(here::relative).filter(next -> site.chunks.contains(new ChunkPos(next)) && seen.add(next)).forEach(left::add);
            }
        }
        return seen;
    }

    private static void flow(ServerLevel level, KingdomStairPiece stair) {
        Direction hall = Direction.from2DDataValue(stair.stairs().side()).getOpposite();
        Set<BlockPos> tunnel = door(stair.stairs()).stream().map(pos -> pos.relative(hall)).collect(Collectors.toSet());
        BlockPos.betweenClosedStream(stone(stair).inflatedBy(1)).map(BlockPos::immutable)
                .filter(pos -> !tunnel.contains(pos) && pos.getY() < stair.stairs().top() - 1 && !level.getFluidState(pos).isEmpty() && Direction.stream().map(pos::relative).anyMatch(beside -> level.getFluidState(beside).isEmpty()))
                .forEach(pos -> level.getFluidState(pos).tick(level, pos));
    }

    private static List<BlockPos> changed(Map<Long, List<PalettedContainer<BlockState>>> before, Map<Long, List<PalettedContainer<BlockState>>> after, ServerLevel level) {
        List<BlockPos> changed = new ArrayList<>();
        before.forEach((at, sections) -> IntStream.range(0, sections.size()).forEach(i -> BlockPos.betweenClosedStream(0, 0, 0, 15, 15, 15)
                .filter(pos -> sections.get(i).get(pos.getX(), pos.getY(), pos.getZ()) != after.get(at).get(i).get(pos.getX(), pos.getY(), pos.getZ()))
                .forEach(pos -> changed.add(new ChunkPos(at).getBlockAt(pos.getX(), level.getMinBuildHeight() + i * 16 + pos.getY(), pos.getZ())))));
        return changed;
    }

    private static void leadsToThePortal(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        KingdomGameTests.built(level, site.start, site.chunks);
        site.ruin.template().placeInWorld(level, site.ruin.templatePosition(), site.ruin.templatePosition(), site.ruin.placeSettings(), RandomSource.create(0), IN_PLACE);
        BlockPos portal = site.cavern.portalPos();
        BlockPos entrance = site.ruin.entrance();
        BoundingBox box = site.start.getBoundingBox();
        Map<BlockPos, Double> down = KingdomGameTests.walk(level, entrance, box);
        helper.assertTrue(KingdomGameTests.isNear(down, portal), "walked " + down.size() + " blocks down from " + entrance.toShortString() + " to y " + down.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0) + " and never got to the portal at " + portal.toShortString());
        Map<BlockPos, Double> up = KingdomGameTests.walk(level, portal, box);
        helper.assertTrue(KingdomGameTests.isNear(up, entrance), "walked " + up.size() + " blocks up from " + portal.toShortString() + " to y " + up.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0) + " and never got to " + entrance.toShortString());
        site.free();
        helper.succeed();
    }

    private static void isSealed(GameTestHelper helper, Site site) {
        for (Block liquid : List.of(Blocks.WATER, Blocks.LAVA)) {
            KingdomGameTests.built(site.level, site.start, site.chunks, liquid.defaultBlockState());
            flow(site.level, site.stair);
            Set<BlockPos> open = open(helper, site.stair);
            helper.assertTrue(open.size() > site.stair.stairs().drop() * 9, "only " + open.size() + " open cells");
        }
        site.free();
        helper.succeed();
    }

    private static void opensOnlyTheDoor(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        Map<Long, List<PalettedContainer<BlockState>>> before = KingdomGameTests.built(level, site.without(), site.chunks);
        Set<BlockPos> shown = seenFrom(site, site.cavern.portalPos());
        Map<Long, List<PalettedContainer<BlockState>>> after = KingdomGameTests.built(level, site.start, site.chunks);
        Set<BlockPos> changed = changed(before, after, level).stream().filter(shown::contains).filter(pos -> !isBehindTheSlot(site.stair.stairs(), pos)).collect(Collectors.toSet());
        Set<BlockPos> door = door(site.stair.stairs());
        helper.assertTrue(changed.equals(door), changed.size() + " blocks the city shows are different, the gate is at " + site.stair.stairs().gate().toShortString() + ": " + changed.stream().filter(pos -> !door.contains(pos)).limit(6)
                .map(pos -> pos.toShortString() + " " + level.getBlockState(pos)).toList());
        site.free();
        helper.succeed();
    }

    private static boolean isBehindTheSlot(Stairs stairs, BlockPos pos) {
        Direction.Axis into = Direction.from2DDataValue(stairs.side()).getAxis();
        return pos.get(into) == stairs.gate().get(into) && pos.getY() >= stairs.gate().getY() + PORTAL_STONE;
    }

    private static void isNeverDark(GameTestHelper helper, Site site) {
        KingdomGameTests.built(site.level, site.start, site.chunks);
        lit(helper, site.stair, site.chunks);
    }

    private static void passageIsNeverDark(GameTestHelper helper, String city, ChunkPos chunk) {
        ServerLevel level = helper.getLevel();
        WayUp way = GameTestKit.withWayUp(level, city).wayUp().orElseThrow();
        BlockPos gate = chunk.getMiddleBlockPosition(level.getMinBuildHeight() + KingdomGameTests.LAND + 1 - FLIGHTS * way.spiral().rise());
        KingdomStairPiece stair = new KingdomStairPiece(new Climb(0, way.shift().farthest(), 0, true).stairs(gate, way, FLIGHTS), way, palette(city));
        List<ChunkPos> chunks = forced(level, stair.getBoundingBox());
        KingdomGameTests.built(level, start(level, city, chunk, stair), chunks);
        lit(helper, stair, chunks);
    }

    private static void lit(GameTestHelper helper, KingdomStairPiece stair, List<ChunkPos> chunks) {
        ServerLevel level = helper.getLevel();
        Set<BlockPos> open = open(helper, stair);
        List<BlockPos> standable = open.stream().filter(pos -> SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level, pos, EntityType.ZOMBIE)).sorted().toList();
        helper.assertTrue(standable.size() > stair.stairs().drop() / 3, "only " + standable.size() + " places to stand");
        open.forEach(pos -> level.getLightEngine().checkBlock(pos));
        helper.startSequence().thenWaitUntil(() -> {
            chunks.forEach(at -> GameTestKit.lightUp(level, at));
            List<String> dark = standable.stream().filter(pos -> level.getBrightness(LightLayer.BLOCK, pos) == 0).map(BlockPos::toShortString).toList();
            helper.assertTrue(dark.isEmpty(), "monsters can spawn in " + dark.size() + " of " + standable.size() + " places, foot at " + stair.stairs().foot().toShortString() + ": " + dark.stream().limit(8).toList());
        }).thenExecute(() -> chunks.forEach(at -> level.setChunkForced(at.x, at.z, false))).thenSucceed();
    }

    private static void isRedrawnByLateNeighbours(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        KingdomGameTests.built(level, site.start, site.chunks);
        Stairs stairs = site.stair.stairs();
        BoundingBox above = BoundingBox.fromCorners(stairs.foot().offset(-SHAFT, TUNNEL, -SHAFT), stairs.foot().offset(SHAFT, stairs.drop() - 2, SHAFT));
        Map<BlockPos, BlockState> whole = BlockPos.betweenClosedStream(above).collect(Collectors.toMap(BlockPos::immutable, level::getBlockState));
        List<ChunkPos> late = site.chunks.stream().filter(at -> !above.intersects(at.getMinBlockX(), at.getMinBlockZ(), at.getMaxBlockX(), at.getMaxBlockZ())).toList();
        helper.assertTrue(late.size() > 4, "only " + late.size() + " chunks beside the shaft");
        for (ChunkPos at : late) {
            List<BlockPos> hit = whole.keySet().stream().filter(pos -> new ChunkPos(pos).getChessboardDistance(at) == 1).toList();
            hit.forEach(pos -> level.setBlock(pos, (pos.getY() % 2 == 0 ? Blocks.LAVA : Blocks.CAVE_AIR).defaultBlockState(), IN_PLACE));
            KingdomGameTests.decorate(level, site.start, at);
            List<String> left = hit.stream().filter(pos -> level.getBlockState(pos) != whole.get(pos)).map(pos -> pos.toShortString() + " " + level.getBlockState(pos)).toList();
            helper.assertTrue(left.isEmpty(), "chunk " + at + " came late and " + left.size() + " of " + hit.size() + " blocks it spoilt stay: " + left.stream().limit(6).toList());
        }
        site.free();
        helper.succeed();
    }

    private static void lightsUpWithTheLandmark(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        KingdomGameTests.built(level, site.start, site.chunks);
        String theme = FolkTheme.Loader.INSTANCE.themeOf(site.cavern.biome());
        KingdomRevivalData data = KingdomRevivalData.get(level);
        data.all().removeIf(old -> old.kingdomId().equals(KingdomRevivalData.kingdomId(theme, site.start.getChunkPos())));
        KingdomRecord city = KingdomRevival.registerFromStructureStart(level, site.start);
        List<BlockPos> lamps = site.stair.deadLights();
        helper.assertTrue(city.palace().deadLights().containsAll(lamps) && lamps.size() > site.stair.stairs().drop() / 12, lamps.size() + " lamps are out");
        helper.assertTrue(lamps.stream().noneMatch(pos -> level.getBlockState(pos).getValue(LampBlock.LIT)), "lamps burn over a dead city");
        data.all().remove(city);

        QuarterState palace = city.palace();
        KingdomRecord farHall = new KingdomRecord(theme + ":way_up", theme, city.center(), new BoundingBox(city.center()), palace, Map.of());
        data.put(farHall);
        palace.setRevivalStage(2);
        farHall.incrementRevision();
        Set<ChunkPos> above = lamps.stream().map(ChunkPos::new).collect(Collectors.toSet());
        above.forEach(at -> KingdomRevival.onChunkLoad(level, level.getChunk(at.x, at.z)));
        List<BlockPos> late = lamps.stream().filter(pos -> !level.getBlockState(pos).getValue(LampBlock.LIT)).toList();
        helper.assertTrue(late.isEmpty(), late.size() + " lamps stay out in a chunk that loads later");

        lamps.forEach(pos -> level.setBlock(pos, level.getBlockState(pos).setValue(LampBlock.LIT, false), IN_PLACE));
        farHall.incrementRevision();
        KingdomRevival.refreshLoaded(level, farHall);
        data.all().remove(farHall);
        List<BlockPos> out = lamps.stream().filter(pos -> !level.getBlockState(pos).getValue(LampBlock.LIT)).toList();
        helper.assertTrue(out.isEmpty(), out.size() + " lamps stay out in a loaded chunk");
        site.free();
        helper.succeed();
    }

    private static void holdsNoMendingUp(GameTestHelper helper, Site site) {
        FolkTheme theme = FolkTheme.Loader.INSTANCE.get(FolkTheme.Loader.INSTANCE.themeOf(site.cavern.biome()));
        for (Mendable part : List.<Mendable>of(site.stair, site.ruin)) {
            helper.assertTrue(new Sweep(part, theme.works().orElseThrow()).isDone(), part.getClass().getSimpleName() + " has to be mended before the landmark is done");
        }
        site.free();
        helper.succeed();
    }

    private static void isNoVisit(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        LongSet city = LongSet.of(site.start.getChunkPos().toLong());
        LevelChunk home = level.getChunk(site.start.getChunkPos().x, site.start.getChunkPos().z);
        home.setStartForStructure(site.start.getStructure(), site.start);
        Map<BlockPos, LongSet> visits = Map.of(site.ruin.entrance(), LongSet.of(), site.stair.stairs().foot(), LongSet.of(), site.cavern.portalPos(), city);
        visits.forEach((at, wanted) -> {
            LevelChunk chunk = level.getChunkAt(at);
            chunk.addReferenceForStructure(site.start.getStructure(), site.start.getChunkPos().toLong());
            helper.assertTrue(level.structureManager().structureHasPieceAt(at, site.start), "nothing at " + at.toShortString());
            ServerPlayer visitor = GameTestKit.survivor(helper);
            visitor.setPos(Vec3.atBottomCenterOf(at));
            VisitedSites sites = new VisitedSites();
            sites.visit(level, visitor);
            chunk.setAllReferences(Map.of());
            helper.assertTrue(sites.of(visitor).equals(wanted), "standing at " + at.toShortString() + " counts as " + sites.of(visitor).size() + " visits");
        });
        home.setAllStarts(Map.of());
        site.free();
        helper.succeed();
    }

    private static void turnsEveryWay(GameTestHelper helper, String city, ChunkPos chunk) {
        ServerLevel level = helper.getLevel();
        WayUp way = GameTestKit.withWayUp(level, city).wayUp().orElseThrow();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        List<Climb> climbs = Stream.of(true, false).flatMap(clockwise -> Stream.of(0, way.shift().from(), -way.shift().from() - 1).flatMap(shift -> IntStream.range(0, shift == 0 ? 2 : 3)
                .mapToObj(past -> new Climb(past + (clockwise ? 0 : 2) + Integer.signum(shift) & 3, shift, past, clockwise)))).toList();
        for (Climb climb : climbs) {
            int flights = FLIGHTS + climbs.indexOf(climb) % 5;
            int gateY = level.getMinBuildHeight() + KingdomGameTests.LAND + 1 - flights * way.spiral().rise();
            Stairs stairs = climb.stairs(new BlockPos(chunk.getMiddleBlockX(), gateY, chunk.getMiddleBlockZ()), way, flights);
            KingdomStairPiece stair = new KingdomStairPiece(stairs, way, palette(city));
            CompoundTag saved = stair.createTag(context);
            KingdomStairPiece loaded = (KingdomStairPiece) stair.getType().load(context, saved);
            helper.assertTrue(loaded.createTag(context).equals(saved), climb + " changed in a save");

            BlockState around = (climb.clockwise ? Blocks.WATER : Blocks.LAVA).defaultBlockState();
            List<ChunkPos> chunks = forced(level, stair.getBoundingBox());
            Map<Long, List<PalettedContainer<BlockState>>> first = KingdomGameTests.built(level, start(level, city, chunk, stair), chunks, around);
            Collections.shuffle(chunks, new Random(flights));
            Map<Long, List<PalettedContainer<BlockState>>> second = KingdomGameTests.built(level, start(level, city, chunk, loaded), chunks, around);
            List<BlockPos> changed = changed(first, second, level);
            helper.assertTrue(changed.isEmpty(), climb + ": " + changed.size() + " blocks depend on the order of the chunks, " + changed.stream().limit(4).toList());

            flow(level, stair);
            open(helper, stair);
            Map<BlockPos, Double> up = KingdomGameTests.walk(level, stairs.gate(), stone(stair).inflatedBy(2));
            Corner last = stairs.landingAfter(flights);
            Direction one = Direction.from2DDataValue(last.ordinal());
            Direction other = Direction.from2DDataValue(last.ordinal() + 1 & 3);
            int lane = way.spiral().inside() / 2;
            BlockPos top = stairs.foot().atY(stairs.top()).relative(one, lane).relative(other, lane);
            helper.assertTrue(up.containsKey(top), climb + ": got to y " + up.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0) + " of " + stairs.top() + ", not to " + top.toShortString());
            isWideOpen(helper, climb, stair, flights, up);
            chunks.forEach(at -> level.setChunkForced(at.x, at.z, false));
        }
        helper.succeed();
    }

    private static String palette(String city) {
        return Constants.MOD_ID + ":palette/" + city;
    }

    private static StructureStart start(ServerLevel level, String city, ChunkPos chunk, StructurePiece piece) {
        return new StructureStart(GameTestKit.kingdom(level, city), chunk, 0, new PiecesContainer(List.of(piece)));
    }
}
