package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Junction;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Pillar;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.DistrictSpec;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

public class KingdomStructure extends Structure {

    public static final int MIN_FLOOR = -40;
    public static final int SURFACE_MARGIN = 12;

    public record BuildingEntry(ResourceLocation template, int weight) {
        public static final Codec<BuildingEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(BuildingEntry::template),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(BuildingEntry::weight)
        ).apply(i, BuildingEntry::new));
    }

    public record DistrictEntry(String name, int weight, List<BuildingEntry> buildings, Optional<ResourceLocation> hero, boolean required) {
        public static final Codec<DistrictEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(DistrictEntry::name),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(DistrictEntry::weight),
                ExtraCodecs.nonEmptyList(BuildingEntry.CODEC.listOf()).fieldOf("buildings").forGetter(DistrictEntry::buildings),
                ResourceLocation.CODEC.optionalFieldOf("hero").forGetter(DistrictEntry::hero),
                Codec.BOOL.optionalFieldOf("required", false).forGetter(DistrictEntry::required)
        ).apply(i, DistrictEntry::new));
    }

    public static final MapCodec<KingdomStructure> CODEC = RecordCodecBuilder.<KingdomStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureProcessorType.LIST_CODEC.fieldOf("palette").forGetter(s -> s.palette),
            HeightProvider.CODEC.fieldOf("floor_height").forGetter(s -> s.floorHeight),
            IntProvider.codec(KingdomPlanner.MIN_RADIUS, KingdomPlanner.MAX_RADIUS).fieldOf("radius").forGetter(s -> s.radius),
            IntProvider.codec(1, 96).fieldOf("building_budget").forGetter(s -> s.buildingBudget),
            IntProvider.codec(2, 4).fieldOf("district_count").forGetter(s -> s.districtCount),
            ResourceLocation.CODEC.fieldOf("landmark").forGetter(s -> s.landmark),
            ExtraCodecs.nonEmptyList(DistrictEntry.CODEC.listOf()).fieldOf("districts").forGetter(s -> s.districts),
            RoadSet.CODEC.optionalFieldOf("roads", RoadSet.DEFAULT).forGetter(s -> s.roads),
            Biome.CODEC.optionalFieldOf("biome").forGetter(s -> s.biome),
            WearSet.CODEC.optionalFieldOf("wear").forGetter(s -> s.wear)
    ).apply(i, KingdomStructure::new)).validate(s -> s.roads.blocks()
            .filter(id -> !BuiltInRegistries.BLOCK.containsKey(id))
            .findFirst()
            .<DataResult<KingdomStructure>>map(id -> DataResult.error(() -> "unknown road block " + id))
            .orElseGet(() -> DataResult.success(s)));

    private final Holder<StructureProcessorList> palette;
    private final HeightProvider floorHeight;
    private final IntProvider radius;
    private final IntProvider buildingBudget;
    private final IntProvider districtCount;
    private final ResourceLocation landmark;
    private final List<DistrictEntry> districts;
    private final RoadSet roads;
    private final Optional<Holder<Biome>> biome;
    private final Optional<WearSet> wear;

    public KingdomStructure(
            StructureSettings settings,
            Holder<StructureProcessorList> palette,
            HeightProvider floorHeight,
            IntProvider radius,
            IntProvider buildingBudget,
            IntProvider districtCount,
            ResourceLocation landmark,
            List<DistrictEntry> districts,
            RoadSet roads,
            Optional<Holder<Biome>> biome,
            Optional<WearSet> wear
    ) {
        super(settings);
        this.palette = palette;
        this.floorHeight = floorHeight;
        this.radius = radius;
        this.buildingBudget = buildingBudget;
        this.districtCount = districtCount;
        this.landmark = landmark;
        this.districts = districts;
        this.roads = roads;
        this.biome = biome;
        this.wear = wear;
    }

    public RoadSet roads() {
        return roads;
    }

    public Optional<WearSet> wear() {
        return wear;
    }

    public KingdomWear wear(KingdomLayout layout) {
        return wear.map(set -> KingdomWear.plan(layout, set.roadsides().size(), set.litter().size())).orElseGet(() -> KingdomWear.none(layout));
    }

    public ResourceLocation landmark() {
        return landmark;
    }

    public List<DistrictEntry> districts() {
        return districts;
    }

    public record Plan(KingdomLayout layout, List<ResourceLocation> templates, BlockPos center) {

        public List<String> templateNames() {
            return templates.stream().map(ResourceLocation::toString).toList();
        }
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return plan(context)
                .filter(plan -> firstThatFits(context))
                .map(plan -> new GenerationStub(plan.center(), builder -> addPieces(builder, context, plan)));
    }

    private boolean firstThatFits(GenerationContext context) {
        for (StructureSet set : context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (!(set.placement() instanceof UniquePlacement placement)
                    || set.structures().stream().noneMatch(e -> e.structure().value() == this)) {
                continue;
            }
            List<ChunkPos> candidates = placement.chunks(context.seed());
            if (!candidates.contains(context.chunkPos())) {
                return true;
            }
            for (ChunkPos earlier : candidates) {
                if (earlier.equals(context.chunkPos())) {
                    return true;
                }
                GenerationContext there = new GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(),
                        context.randomState(), context.structureTemplateManager(), context.seed(), earlier, context.heightAccessor(), context.validBiome());
                if (plan(there).isPresent()) {
                    return false;
                }
            }
        }
        return true;
    }

    public Optional<Plan> plan(GenerationContext context) {
        long started = System.nanoTime();
        ChunkPos chunk = context.chunkPos();
        RandomSource random = context.random();
        int floorY = floorHeight.sample(random, new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor()));

        List<ResourceLocation> templates = new ArrayList<>();
        Template landmarkTemplate = template(context.structureTemplateManager(), templates, landmark, 1);
        if (landmarkTemplate == null) {
            return Optional.empty();
        }
        List<DistrictSpec> specs = new ArrayList<>();
        for (DistrictEntry d : districts) {
            List<Template> pool = new ArrayList<>();
            for (BuildingEntry b : d.buildings()) {
                Template t = template(context.structureTemplateManager(), templates, b.template(), b.weight());
                if (t != null) {
                    pool.add(t);
                }
            }
            if (!pool.isEmpty()) {
                Template hero = d.hero().map(id -> template(context.structureTemplateManager(), templates, id, 1)).orElse(null);
                specs.add(new DistrictSpec(d.name(), d.weight(), pool, hero, d.required()));
            }
        }
        if (specs.isEmpty()) {
            return Optional.empty();
        }
        KingdomLayout layout = KingdomPlanner.plan(random, new KingdomPlanner.Input(
                radius.sample(random), buildingBudget.sample(random), districtCount.sample(random), landmarkTemplate, specs, roads
        ));

        int cx = chunk.getMiddleBlockX();
        int cz = chunk.getMiddleBlockZ();
        KingdomCavern cavern = layout.cavern();
        int sx = (int) (cavern.radiusX() * 0.8);
        int sz = (int) (cavern.radiusZ() * 0.8);
        int surface = Integer.MAX_VALUE;
        for (int ix = -1; ix <= 1; ix++) {
            for (int iz = -1; iz <= 1; iz++) {
                surface = Math.min(surface, context.chunkGenerator().getFirstOccupiedHeight(
                        cx + ix * sx, cz + iz * sz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()));
            }
        }
        int top = cavern.domeHeight() + 3 + KingdomCavern.SHELL;
        if (floorY + top + SURFACE_MARGIN > surface) {
            floorY = surface - SURFACE_MARGIN - top;
        }
        if (floorY < Math.max(MIN_FLOOR, context.heightAccessor().getMinBuildHeight() + 8)) {
            return Optional.empty();
        }
        int biomeY = QuartPos.fromBlock(floorY + 8);
        for (int ix = -1; ix <= 1; ix++) {
            for (int iz = -1; iz <= 1; iz++) {
                var biome = context.biomeSource().getNoiseBiome(
                        QuartPos.fromBlock(cx + ix * sx), biomeY, QuartPos.fromBlock(cz + iz * sz), context.randomState().sampler());
                if (!context.validBiome().test(biome)) {
                    return Optional.empty();
                }
            }
        }
        Constants.LOG.debug("kingdom planned at {} in {}us, {} buildings",
                chunk, (System.nanoTime() - started) / 1000, layout.buildingCount());
        return Optional.of(new Plan(layout, List.copyOf(templates), new BlockPos(cx, floorY, cz)));
    }

    private static Template template(StructureTemplateManager manager, List<ResourceLocation> ids, ResourceLocation id, int weight) {
        Vec3i size = manager.getOrCreate(id).getSize();
        if (size.getX() <= 0 || size.getZ() <= 0) {
            Constants.LOG.warn("kingdom template {} is missing or empty", id);
            return null;
        }
        int index = ids.indexOf(id);
        if (index < 0) {
            index = ids.size();
            ids.add(id);
        }
        return new Template(index, weight, size.getX(), size.getY(), size.getZ());
    }

    private void addPieces(StructurePiecesBuilder builder, GenerationContext context, Plan plan) {
        KingdomLayout layout = plan.layout();
        BlockPos c = plan.center();
        String paletteId = palette.unwrapKey().orElseThrow(() -> new IllegalStateException("kingdom palette must be a registered processor list")).location().toString();

        int[] pillars = new int[layout.pillars().size() * 3];
        for (int i = 0; i < layout.pillars().size(); i++) {
            Pillar p = layout.pillars().get(i);
            pillars[i * 3] = p.x();
            pillars[i * 3 + 1] = p.z();
            pillars[i * 3 + 2] = p.radius();
        }
        int[] lamps = new int[layout.ceilingLamps().size() * 2];
        for (int i = 0; i < layout.ceilingLamps().size(); i++) {
            lamps[i * 2] = layout.ceilingLamps().get(i).x();
            lamps[i * 2 + 1] = layout.ceilingLamps().get(i).z();
        }
        ResourceLocation biomeId = biome.flatMap(Holder::unwrapKey).map(ResourceKey::location).orElse(null);
        builder.addPiece(new KingdomCavernPiece(c.getX(), c.getY(), c.getZ(), layout.cavern(), pillars, lamps, paletteId, biomeId));

        List<BoundingBox> roadBoxes = layout.roads().stream().map(r -> box(c, r.rect(), 1 + roads.lampPostHeight())).toList();
        KingdomWear worn = wear(layout);
        for (Road r : layout.roads()) {
            int[] innerLamps = r.kind() == RoadKind.PLAZA ? inWorld(c, roads.innerLamps(r.rect(), layout.landmark().rect())) : new int[0];
            int[] junctions = layout.junctions().stream()
                    .map(Junction::rect)
                    .filter(r.rect()::intersects)
                    .flatMapToInt(j -> IntStream.of(c.getX() + j.minX(), c.getZ() + j.minZ(), c.getX() + j.maxX(), c.getZ() + j.maxZ()))
                    .toArray();
            KingdomWear.RoadWear age = worn.roads().get(r.id());
            KingdomRoadPiece.Wear wear = new KingdomRoadPiece.Wear(r.district() < 0 ? "" : layout.districts().get(r.district()).label(),
                    inWorld(c, age.dead().stream().filter(lamp -> !age.fallen().contains(lamp)).toList()), inWorld(c, age.fallen()), KingdomWear.endsHigh(r) ? age.fray() : -age.fray());
            builder.addPiece(new KingdomRoadPiece(r.kind(), r.alongX(), roadBoxes.get(r.id()), c.getY(), inWorld(c, age.lamps()), innerLamps, paletteId, roads, junctions, wear));
        }
        StructureTemplateManager manager = context.structureTemplateManager();
        Set<ResourceLocation> wrongSize = new HashSet<>();
        for (Junction j : layout.junctions()) {
            KingdomJunctionPiece piece = new KingdomJunctionPiece(manager, j.type(), j.turns(), box(c, j.rect(), 2), c.getY(),
                    paletteId, roads, roadBoxes.get(j.through()), roadBoxes.get(j.branch()));
            ResourceLocation wanted = roads.junctions().get(j.type());
            if (piece.missedTemplate() && wrongSize.add(wanted)) {
                Constants.LOG.warn("kingdom junction template {} is not the size of a {} {}, painting by rule", wanted, j.type().getSerializedName(), j.rect());
            }
            builder.addPiece(piece);
        }

        List<KingdomBuildingPiece> buildings = new ArrayList<>();
        buildings.add(building(context, plan, layout.landmark(), "landmark", paletteId, manager));
        for (Lot lot : layout.lots()) {
            buildings.add(building(context, plan, lot, layout.districts().get(lot.district()).label(), paletteId, manager));
        }
        KingdomBuildingPiece.markQuarters(buildings);
        buildings.forEach(builder::addPiece);
        for (KingdomWear.Site site : worn.sites()) {
            builder.addPiece(new KingdomWearPiece(c.offset(site.at().x(), 0, site.at().z()), rotation(site.turns()),
                    layout.districts().get(site.district()).label(), wear.orElseThrow().prop(site)));
        }
    }

    private static int[] inWorld(BlockPos c, List<Point> points) {
        return points.stream().flatMapToInt(p -> IntStream.of(c.getX() + p.x(), c.getZ() + p.z())).toArray();
    }

    private static BoundingBox box(BlockPos c, Rect rect, int above) {
        return new BoundingBox(
                c.getX() + rect.minX(), c.getY() - 1, c.getZ() + rect.minZ(),
                c.getX() + rect.maxX(), c.getY() + above, c.getZ() + rect.maxZ()
        );
    }

    private static KingdomBuildingPiece building(
            GenerationContext context, Plan plan, Lot lot,
            String district, String paletteId, StructureTemplateManager manager
    ) {
        ResourceLocation id = plan.templates().get(lot.template());
        Rotation rotation = rotation(lot.turns());
        BlockPos c = plan.center();
        BlockPos pos = KingdomBuildingPiece.anchor(manager, id, rotation, c.getX() + lot.rect().minX(), c.getY(), c.getZ() + lot.rect().minZ());
        return new KingdomBuildingPiece(manager, context.registryAccess(), id, pos, rotation, paletteId, district);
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
