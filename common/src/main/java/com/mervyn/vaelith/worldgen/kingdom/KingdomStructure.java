package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.DistrictEntry;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class KingdomStructure extends Structure {

    private static final int ABOVE_THE_VOID = 5;
    private static final int SURFACE_MARGIN = 12;
    private static final double SURVEY = 0.8;
    private static final int BIOME_HEIGHT = 8;
    private static final int COVER_STEP = 16;

    public static final MapCodec<KingdomStructure> CODEC = RecordCodecBuilder.<KingdomStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureProcessorType.LIST_CODEC.fieldOf("palette").forGetter(s -> s.palette),
            HeightProvider.CODEC.fieldOf("floor_height").forGetter(s -> s.floorHeight),
            CitySettings.CODEC.forGetter(s -> s.city),
            ExtraCodecs.nonEmptyList(Part.CODEC.listOf()).fieldOf("lamp").forGetter(s -> s.lamp),
            Biome.CODEC.optionalFieldOf("biome").forGetter(s -> s.biome),
            WearSet.CODEC.optionalFieldOf("wear").forGetter(s -> s.wear),
            WoundSet.CODEC.optionalFieldOf("wounds", WoundSet.NONE).forGetter(s -> s.wounds)
    ).apply(i, KingdomStructure::new)).validate(s -> s.city.blocks()
            .filter(id -> !BuiltInRegistries.BLOCK.containsKey(id))
            .findFirst()
            .<DataResult<KingdomStructure>>map(id -> DataResult.error(() -> "unknown block " + id))
            .orElseGet(() -> DataResult.success(s)));

    private final Holder<StructureProcessorList> palette;
    private final HeightProvider floorHeight;
    private final CitySettings city;
    private final List<Part> lamp;
    private final Optional<Holder<Biome>> biome;
    private final Optional<WearSet> wear;
    private final WoundSet wounds;
    private final Map<RandomState, Optional<ChunkPos>> chosen = Collections.synchronizedMap(new WeakHashMap<>());

    public KingdomStructure(
            StructureSettings settings,
            Holder<StructureProcessorList> palette,
            HeightProvider floorHeight,
            CitySettings city,
            List<Part> lamp,
            Optional<Holder<Biome>> biome,
            Optional<WearSet> wear,
            WoundSet wounds
    ) {
        super(settings);
        this.palette = palette;
        this.floorHeight = floorHeight;
        this.city = city;
        this.lamp = lamp;
        this.biome = biome;
        this.wear = wear;
        this.wounds = wounds;
    }

    public CitySettings city() {
        return city;
    }

    public RoadSet roads() {
        return city.roads();
    }

    public List<Part> lamp() {
        return lamp;
    }

    public Optional<WearSet> wear() {
        return wear;
    }

    public KingdomWear wear(KingdomLayout layout) {
        return wear.map(set -> KingdomWear.plan(layout, set.choices())).orElseGet(() -> new KingdomWear(List.of()));
    }

    public WoundSet wounds() {
        return wounds;
    }

    public ResourceLocation landmark() {
        return city.landmark();
    }

    public List<DistrictEntry> districts() {
        return city.districts();
    }

    public record Plan(KingdomLayout layout, BlockPos center, int holes) {
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return isChosen(context) ? plan(context).map(plan -> new GenerationStub(plan.center(), builder -> addPieces(builder, context, plan))) : Optional.empty();
    }

    private boolean isChosen(GenerationContext context) {
        for (StructureSet set : context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (set.placement() instanceof UniquePlacement placement && set.structures().stream().anyMatch(entry -> entry.structure().value() == this)) {
                List<ChunkPos> candidates = placement.chunks(context.seed());
                return !candidates.contains(context.chunkPos())
                        || chosen.computeIfAbsent(context.randomState(), world -> choose(context, candidates).map(plan -> new ChunkPos(plan.center()))).filter(context.chunkPos()::equals).isPresent();
            }
        }
        return true;
    }

    Optional<Plan> choose(GenerationContext context, List<ChunkPos> candidates) {
        Optional<Plan> best = Optional.empty();
        for (ChunkPos candidate : candidates) {
            Optional<Plan> plan = plan(new GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(),
                    context.randomState(), context.structureTemplateManager(), context.seed(), candidate, context.heightAccessor(), context.validBiome()));
            if (plan.isPresent() && (best.isEmpty() || plan.get().holes() < best.get().holes())) {
                best = plan;
            }
            if (best.isPresent() && best.get().holes() == 0) {
                break;
            }
        }
        return best;
    }

    public Optional<Plan> plan(GenerationContext context) {
        long started = System.nanoTime();
        ChunkPos chunk = context.chunkPos();
        RandomSource random = context.random();
        int cx = chunk.getMiddleBlockX();
        int cz = chunk.getMiddleBlockZ();
        int wanted = floorHeight.sample(random, new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor()));
        int reach = (int) (city.cavern().radius().maxInclusive() * SURVEY);
        int highest = surface(context, cx, cz, reach) - SURFACE_MARGIN;
        int lowest = context.heightAccessor().getMinBuildHeight() + ABOVE_THE_VOID + KingdomCavern.FOUNDATION;
        if (lowest - city.layout().lowestStreet() + city.cavern().dome() + KingdomCavern.SHELL > highest || !biomeFits(context, cx, cz, reach, wanted)) {
            return Optional.empty();
        }
        return KingdomPlanner.plan(city, templates(context.structureTemplateManager()), random.nextLong()).flatMap(layout -> {
            int[] cover = cover(context, layout.cavern(), cx, cz);
            int deepest = lowest - layout.ground().lowest();
            int floorY = Math.min(wanted, highest - layout.cavern().top());
            if (floorY < deepest) {
                return Optional.empty();
            }
            int covered = Math.max(deepest, Math.min(floorY, Arrays.stream(cover).min().orElseThrow()));
            int holes = (int) Arrays.stream(cover).filter(y -> y < covered).count();
            Constants.LOG.debug("kingdom planned at {} in {}us, {} buildings, {} holes over it", chunk, (System.nanoTime() - started) / 1000, layout.buildingCount(), holes);
            return Optional.of(new Plan(layout, new BlockPos(cx, covered, cz), holes));
        });
    }

    private static int[] cover(GenerationContext context, KingdomCavern cavern, int cx, int cz) {
        int reach = cavern.extent() / COVER_STEP;
        return IntStream.rangeClosed(-reach, reach).map(x -> x * COVER_STEP).boxed()
                .flatMapToInt(dx -> IntStream.rangeClosed(-reach, reach).map(z -> z * COVER_STEP).filter(dz -> cavern.inside(dx, dz))
                        .map(dz -> occupied(context, cx + dx, cz + dz) - cavern.roof(dx, dz)))
                .toArray();
    }

    private static int occupied(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
    }

    private static int surface(GenerationContext context, int cx, int cz, int reach) {
        int surface = Integer.MAX_VALUE;
        for (int ix = -1; ix <= 1; ix++) {
            for (int iz = -1; iz <= 1; iz++) {
                surface = Math.min(surface, occupied(context, cx + ix * reach, cz + iz * reach));
            }
        }
        return surface;
    }

    private static boolean biomeFits(GenerationContext context, int cx, int cz, int reach, int floorY) {
        int y = QuartPos.fromBlock(floorY + BIOME_HEIGHT);
        for (int ix = -1; ix <= 1; ix++) {
            for (int iz = -1; iz <= 1; iz++) {
                var biome = context.biomeSource().getNoiseBiome(
                        QuartPos.fromBlock(cx + ix * reach), y, QuartPos.fromBlock(cz + iz * reach), context.randomState().sampler());
                if (!context.validBiome().test(biome)) {
                    return false;
                }
            }
        }
        return true;
    }

    private Map<ResourceLocation, Template> templates(StructureTemplateManager manager) {
        Set<ResourceLocation> walkedThrough = city.walkedThrough().collect(Collectors.toSet());
        Map<ResourceLocation, Template> templates = new HashMap<>();
        city.templates().forEach(id -> manager.get(id).ifPresentOrElse(
                template -> templates.put(id, walkedThrough.contains(id) ? Template.of(template.save(new CompoundTag())) : Template.of(template.getSize())),
                () -> Constants.LOG.warn("kingdom template {} is missing", id)));
        return templates;
    }

    private void addPieces(StructurePiecesBuilder builder, GenerationContext context, Plan plan) {
        KingdomLayout layout = plan.layout();
        BlockPos c = plan.center();
        StructureTemplateManager manager = context.structureTemplateManager();
        String paletteId = palette.unwrapKey().orElseThrow(() -> new IllegalStateException("kingdom palette must be a registered processor list")).location().toString();
        ResourceLocation biomeId = biome.flatMap(Holder::unwrapKey).map(ResourceKey::location).orElse(null);
        builder.addPiece(new KingdomCavernPiece(c, layout.cavern(), layout.ground(), layout.portal(), layout.crowns(), paletteId, biomeId));

        KingdomGroundPiece.Style style = new KingdomGroundPiece.Style(city.roads(), city.cavern().ground(), city.layout().bed(), lamp);
        KingdomGroundPiece.Details details = KingdomGroundPiece.Details.plan(layout, city.roads());
        for (int district = KingdomGround.LANDMARK; district < layout.districts().size(); district++) {
            builder.addPiece(KingdomGroundPiece.of(c, layout, details, district, style, paletteId));
        }
        layout.walls().forEach(wall -> builder.addPiece(new KingdomWallPiece(c, wall, paletteId)));
        Map<Lot, ResourceLocation> torn = wounds.choose(layout);
        Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).forEach(lot -> builder.addPiece(new KingdomBuildingPiece(
                manager, context.registryAccess(), lot.template(), anchor(manager, lot.template(), c, lot.rect(), lot.turns(), lot.level()), rotation(lot.turns()),
                lot.palette().map(ResourceLocation::toString).orElse(paletteId), layout.quarter(lot.district()), lot.flanks(),
                Optional.ofNullable(torn.get(lot)).map(ResourceLocation::toString).orElse(""))));
        for (Fixture fixture : layout.fixtures()) {
            builder.addPiece(new KingdomFixturePiece(manager, context.registryAccess(), fixture.template(),
                    anchor(manager, fixture.template(), c, fixture.rect(), fixture.turns(), fixture.level()), rotation(fixture.turns()),
                    paletteId, layout.quarter(fixture.district()), fixture.lit()));
        }
        for (KingdomWear.Site site : wear(layout).sites()) {
            builder.addPiece(new KingdomWearPiece(c.offset(site.at().x(), site.level(), site.at().z()), rotation(site.turns()),
                    layout.quarter(site.district()), wear.orElseThrow().prop(site)));
        }
    }

    private static BlockPos anchor(StructureTemplateManager manager, ResourceLocation template, BlockPos c, Rect rect, int turns, int level) {
        return KingdomBuildingPiece.anchor(manager, template, rotation(turns), c.getX() + rect.minX(), c.getY() + level, c.getZ() + rect.minZ());
    }

    static Rotation rotation(int turns) {
        return switch (turns & 3) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    @Override
    public StructureType<?> type() {
        return VaelithStructures.KINGDOM.get();
    }
}
