package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.WearSet;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;

public class TwinGameTests {

    private static final Map<Block, Block> TWINS = Map.of(
            VaelithBlocks.TUFF_BRICKS.get(), Blocks.END_STONE_BRICKS, VaelithBlocks.TUFF_BRICK_STAIRS.get(), Blocks.END_STONE_BRICK_STAIRS,
            VaelithBlocks.TUFF_BRICK_SLAB.get(), Blocks.END_STONE_BRICK_SLAB, VaelithBlocks.TUFF_BRICK_WALL.get(), Blocks.END_STONE_BRICK_WALL,
            VaelithBlocks.POLISHED_TUFF.get(), Blocks.PURPUR_BLOCK, VaelithBlocks.TUFF_SLAB.get(), Blocks.PURPUR_SLAB);
    private static final List<String> HOUSES = List.of("dominion_house_tuff", "dominion_house_brick");
    private static final String HERE = Constants.MOD_ID + ":gametest/twins";
    private static final String GONE = Constants.MOD_ID + ":gametest/twins_missing";
    private static final String BACKPORT = Constants.MOD_ID + ":twins/vanilla_backport";
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int PLOT = 32;
    private static final int PATIENCE = 2000;
    private static final int STREET = 40;
    private static final ChunkPos CITY = new ChunkPos(512, 768);

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String palette : HOUSES) {
            add(tests, palette, helper -> houses(helper, palette));
        }
        add(tests, "rubble", TwinGameTests::rubble);
        add(tests, "street", TwinGameTests::street);
        add(tests, "whole_city", TwinGameTests::wholeCity);
        add(tests, "are_picked_when_they_exist", TwinGameTests::picked);
        add(tests, "one_recipe_for_plain_tuff", TwinGameTests::oneRecipe);
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, Consumer<GameTestHelper> body) {
        tests.add(new TestFunction("vaelith_twins", "vaelith.twins_" + name, FLOOR, 400, 0, true, body));
    }

    private static boolean backported() {
        return TWINS.keySet().stream().map(BuiltInRegistries.BLOCK::getKey).allMatch(id -> BuiltInRegistries.BLOCK.containsKey(new ResourceLocation(id.getPath())));
    }

    private static BlockState twin(BlockState state) {
        Block other = TWINS.get(state.getBlock());
        return other == null ? state : other.withPropertiesOf(state);
    }

    private static CompoundTag named(CompoundTag piece, String twins) {
        if (twins == null) {
            piece.remove("Twins");
        } else if (piece.contains("Twins")) {
            piece.putString("Twins", twins);
        }
        return piece;
    }

    @SuppressWarnings("unchecked")
    private static <P extends StructurePiece> P with(GameTestHelper helper, P piece, String twins) {
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(helper.getLevel());
        CompoundTag tag = piece.createTag(context);
        helper.assertTrue(tag.contains("Twins", Tag.TAG_STRING), "no twins in " + tag.getString("id"));
        P loaded = (P) BuiltInRegistries.STRUCTURE_PIECE.get(new ResourceLocation(tag.getString("id"))).load(context, named(tag, twins));
        String saved = loaded.createTag(context).toString();
        TWINS.values().forEach(other -> helper.assertFalse(saved.contains(BuiltInRegistries.BLOCK.getKey(other).toString()), "saved " + other));
        return loaded;
    }

    private static Map<BlockPos, BlockState> states(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).map(BlockPos::immutable).collect(Collectors.toMap(pos -> pos, level::getBlockState));
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), IN_PLACE));
    }

    private static BlockPos away(GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO).atY(0).offset(4096, 0, 0);
    }

    private static long swapped(GameTestHelper helper, String what, List<Map<BlockPos, BlockState>> old, List<Map<BlockPos, BlockState>> gone, List<Map<BlockPos, BlockState>> twins) {
        helper.assertTrue(old.equals(gone), what + " changed with a list whose blocks don't exist");
        long changed = 0;
        for (int stage = 0; stage < old.size(); stage++) {
            for (var entry : old.get(stage).entrySet()) {
                BlockState ours = entry.getValue();
                BlockState now = twins.get(stage).get(entry.getKey());
                helper.assertTrue(now == twin(ours), what + " has " + now + " at step " + stage + ", wanted the twin of " + ours);
                helper.assertFalse(TWINS.containsValue(ours.getBlock()), what + " has " + ours + " without twins");
                changed += now == ours ? 0 : 1;
            }
        }
        return changed;
    }

    private static void houses(GameTestHelper helper, String palette) {
        ServerLevel level = helper.getLevel();
        Upkeep upkeep = FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow();
        List<WorksGameTests.Torn> all = WorksGameTests.allTorn(helper, "dominion", palette);
        for (int i = HOUSES.indexOf(palette); i < all.size(); i += HOUSES.size()) {
            WorksGameTests.Torn torn = all.get(i);
            Rotation rotation = Rotation.values()[i / HOUSES.size() % 4];
            for (List<ResourceLocation> wounds : List.of(torn.wounds(), List.<ResourceLocation>of())) {
                BlockPos corner = away(helper).offset(0, 0, i * PLOT);
                BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), torn.home(), rotation, corner.getX(), corner.getY(), corner.getZ());
                KingdomBuildingPiece house = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), torn.home(), pos, rotation, Constants.MOD_ID + ":palette/" + palette, "residential#0",
                        Set.of(), torn.outfits(), wounds);
                String what = torn + " " + rotation;
                long changed = swapped(helper, what, mended(helper, with(helper, house, null), upkeep), mended(helper, with(helper, house, GONE), upkeep), mended(helper, with(helper, house, HERE), upkeep));
                helper.assertTrue(changed > 0, what + " has no tuff");
            }
        }
        helper.succeed();
    }

    private static List<Map<BlockPos, BlockState>> mended(GameTestHelper helper, KingdomBuildingPiece house, Upkeep upkeep) {
        ServerLevel level = helper.getLevel();
        BoundingBox box = house.getBoundingBox();
        clear(level, box);
        GameTestKit.draw(level, house);
        Map<BlockPos, BlockState> dead = states(level, box);
        Mending mending = new Mending(house, upkeep);
        for (int i = 0; i < PATIENCE && !mending.isDone(1, 1); i++) {
            mending.clean(level, 1, 1);
        }
        helper.assertTrue(mending.isDone(1, 1), house.templateName() + " is never mended");
        Map<BlockPos, BlockState> alive = states(level, box);
        helper.assertFalse(alive.equals(dead), "nothing was mended");
        clear(level, box);
        return List.of(dead, alive);
    }

    private static boolean hasTuff(Prop prop) {
        return Stream.concat(Stream.of(prop.dead(), prop.revived(), prop.rebuilt()).flatMap(List::stream).map(part -> part.block().getBlock()), prop.paving().stream().flatMap(paving -> Stream.of(paving.worn(), paving.mended())))
                .anyMatch(TWINS::containsKey);
    }

    private static void rubble(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WearSet wear = GameTestKit.kingdom(level, "dominion").wear().orElseThrow();
        List<Prop> props = Stream.of(
                KingdomWearGameTests.roadsides(level, "dominion").stream(),
                wear.litter().stream().map(parts -> new Prop(parts, List.of(), List.of(), Optional.empty())),
                wear.trees().stream(),
                wear.rubble().stream().flatMap(List::stream),
                wear.sites().stream().flatMap(spots -> spots.props().stream())
        ).flatMap(prop -> prop).filter(TwinGameTests::hasTuff).toList();
        helper.assertTrue(props.size() > 20, "only " + props.size() + " props with tuff");
        for (int i = 0; i < props.size(); i++) {
            Prop prop = props.get(i);
            KingdomWearPiece piece = new KingdomWearPiece(away(helper).offset(0, 0, i * PLOT), Rotation.values()[i % 4], "residential#0", prop);
            helper.assertTrue(swapped(helper, "" + prop, dressed(helper, with(helper, piece, null)), dressed(helper, with(helper, piece, GONE)), dressed(helper, with(helper, piece, HERE))) > 0, "no tuff in " + prop);
        }
        helper.succeed();
    }

    private static List<Map<BlockPos, BlockState>> dressed(GameTestHelper helper, KingdomWearPiece piece) {
        ServerLevel level = helper.getLevel();
        BoundingBox box = piece.getBoundingBox();
        BoundingBox around = box.inflatedBy(2);
        clear(level, around);
        BlockPos.betweenClosedStream(around).filter(pos -> pos.getY() < piece.at().getY()).forEach(pos -> level.setBlock(pos, Blocks.MOSS_BLOCK.defaultBlockState(), IN_PLACE));
        GameTestKit.draw(level, piece);
        List<Map<BlockPos, BlockState>> steps = new ArrayList<>(List.of(states(level, box)));
        for (int stage = KingdomWearPiece.DEAD; stage < KingdomWearPiece.REBUILT; stage++) {
            helper.assertTrue(piece.dress(level, stage, stage + 1) == stage + 1, "stays at " + stage);
            steps.add(states(level, box));
        }
        piece.clear(level, KingdomWearPiece.REBUILT);
        steps.add(states(level, box));
        clear(level, around);
        return steps;
    }

    private static void street(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Rect area = new Rect(0, 0, STREET, STREET);
        KingdomGroundPiece piece = GameTestKit.ground(level, "dominion", away(helper), new KingdomGround.Draft(area.inflate(1)).paint(area, Kind.STREET, 0, 0).build(), 0, "residential#0", GameTestKit.lamps());
        long worn = swapped(helper, "the street", laid(level, with(helper, piece, null)), laid(level, with(helper, piece, GONE)), laid(level, with(helper, piece, HERE)));
        helper.assertTrue(worn > STREET, "only " + worn + " worn slabs");
        helper.succeed();
    }

    private static List<Map<BlockPos, BlockState>> laid(ServerLevel level, KingdomGroundPiece piece) {
        clear(level, piece.getBoundingBox());
        GameTestKit.draw(level, piece);
        Map<BlockPos, BlockState> laid = states(level, piece.getBoundingBox());
        clear(level, piece.getBoundingBox());
        return List.of(laid);
    }

    private static void wholeCity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructureStart start = KingdomGameTests.start(level, "dominion", CITY);
        BoundingBox box = start.getBoundingBox();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).toList();
        chunks.forEach(at -> level.setChunkForced(at.x, at.z, true));
        var old = KingdomGameTests.built(level, with(level, start, null), chunks);
        var twins = KingdomGameTests.built(level, with(level, start, HERE), chunks);
        Set<Block> changed = new HashSet<>();
        old.forEach((at, sections) -> IntStream.range(0, sections.size()).forEach(i -> BlockPos.betweenClosedStream(0, 0, 0, 15, 15, 15).forEach(pos -> {
            BlockState ours = sections.get(i).get(pos.getX(), pos.getY(), pos.getZ());
            BlockState now = twins.get(at).get(i).get(pos.getX(), pos.getY(), pos.getZ());
            helper.assertTrue(now == twin(ours), now + " in " + new ChunkPos(at) + ", wanted the twin of " + ours);
            if (now != ours) {
                changed.add(ours.getBlock());
            }
        })));
        helper.assertTrue(changed.containsAll(Set.of(VaelithBlocks.TUFF_BRICKS.get(), VaelithBlocks.TUFF_BRICK_SLAB.get(), VaelithBlocks.TUFF_BRICK_STAIRS.get())), "only changed " + changed);

        if (backported()) {
            Set<Block> wanted = blocks(old).stream().map(block -> TWINS.containsKey(block) ? BuiltInRegistries.BLOCK.get(new ResourceLocation(BuiltInRegistries.BLOCK.getKey(block).getPath())) : block).collect(Collectors.toSet());
            Set<Block> fresh = blocks(KingdomGameTests.built(level, start, chunks));
            helper.assertTrue(fresh.equals(wanted) && fresh.stream().noneMatch(TWINS::containsKey), "a new city has " + fresh + ", wanted " + wanted);
        }
        chunks.forEach(at -> level.setChunkForced(at.x, at.z, false));
        helper.succeed();
    }

    private static StructureStart with(ServerLevel level, StructureStart start, String twins) {
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = start.createTag(context, CITY);
        saved.getList("Children", Tag.TAG_COMPOUND).forEach(piece -> named((CompoundTag) piece, twins));
        return StructureStart.loadStaticStart(context, saved, 0);
    }

    private static Set<Block> blocks(Map<Long, List<PalettedContainer<BlockState>>> built) {
        Set<Block> blocks = new HashSet<>();
        built.values().stream().flatMap(List::stream).forEach(section -> section.getAll(state -> blocks.add(state.getBlock())));
        return blocks;
    }

    private static void picked(GameTestHelper helper) {
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(helper.getLevel());
        for (String city : GameTestKit.PALETTES) {
            Map<String, List<CompoundTag>> picks = KingdomGameTests.start(helper.getLevel(), city, CITY).getPieces().stream().map(piece -> piece.createTag(context)).filter(piece -> piece.contains("Twins"))
                    .collect(Collectors.groupingBy(piece -> piece.getString("Twins")));
            helper.assertTrue(picks.keySet().equals(Set.of(city.equals("dominion") && backported() ? BACKPORT : "")), city + " picked " + picks.keySet());
            Set<String> kinds = picks.values().iterator().next().stream().map(piece -> piece.getString("id")).collect(Collectors.toSet());
            helper.assertTrue(kinds.size() == 3, "only " + kinds + " know about twins");
        }
        helper.succeed();
    }

    private static void oneRecipe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Set<String> others = new HashSet<>();
        if (backported()) {
            others.add("minecraft");
        }
        if (Services.PLATFORM.isModLoaded("quark")) {
            others.add("quark");
        }
        Set<String> makers = others.isEmpty() ? Set.of(Constants.MOD_ID) : others;
        Map<String, List<Integer>> squares = Map.of("polished_tuff", List.of(0, 1, 3, 4), "tuff_slab", List.of(0, 1, 2));
        squares.forEach((name, filled) -> {
            TransientCraftingContainer table = new TransientCraftingContainer(new CraftingMenu(0, GameTestKit.survivor(helper).getInventory()), 3, 3);
            filled.forEach(slot -> table.setItem(slot, new ItemStack(Items.TUFF)));
            List<CraftingRecipe> matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, table, level);
            List<String> made = matches.stream().map(recipe -> BuiltInRegistries.ITEM.getKey(recipe.assemble(table, level.registryAccess()).getItem()).toString()).sorted().toList();
            helper.assertTrue(made.equals(makers.stream().map(mod -> mod + ":" + name).sorted().toList()),
                    name + " comes from " + matches.stream().map(CraftingRecipe::getId).toList());
        });
        helper.succeed();
    }
}
