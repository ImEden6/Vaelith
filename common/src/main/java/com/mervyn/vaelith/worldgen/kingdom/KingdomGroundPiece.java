package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.HutPlot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Statue;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class KingdomGroundPiece extends StructurePiece implements Mendable {

    private static final int HEADROOM = 8;

    public record Style(RoadSet roads, CavernSet.Ground ground, List<ResourceLocation> bed, List<Part> lamp) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                RoadSet.CODEC.fieldOf("roads").forGetter(Style::roads),
                CavernSet.Ground.CODEC.fieldOf("ground").forGetter(Style::ground),
                ResourceLocation.CODEC.listOf().fieldOf("bed").forGetter(Style::bed),
                Part.CODEC.listOf().fieldOf("lamp").forGetter(Style::lamp)
        ).apply(i, Style::new));
    }

    public record Contents(List<Lamp> lamps, List<Statue> statues, List<Fire> brackets, Optional<Integer> waterLevel, Optional<Market> market, Optional<HutPlot> hutPlot) {
        public static final Codec<Contents> CODEC = RecordCodecBuilder.create(i -> i.group(
                Lamp.CODEC.listOf().fieldOf("lamps").forGetter(Contents::lamps),
                Statue.CODEC.listOf().fieldOf("statues").forGetter(Contents::statues),
                Fire.CODEC.listOf().fieldOf("brackets").forGetter(Contents::brackets),
                Codec.INT.optionalFieldOf("water_level").forGetter(Contents::waterLevel),
                Market.CODEC.optionalFieldOf("market").forGetter(Contents::market),
                HutPlot.CODEC.optionalFieldOf("hut_plot").forGetter(Contents::hutPlot)
        ).apply(i, Contents::new));

        public static Contents of(KingdomLayout layout, int district) {
            KingdomGround ground = layout.ground();
            boolean landmark = district == KingdomGround.LANDMARK;
            return new Contents(
                    layout.lamps().stream().filter(lamp -> ground.quarter(lamp.at().x(), lamp.at().z()) == district).toList(),
                    layout.statues().stream().filter(statue -> ground.quarter(statue.at().x(), statue.at().z()) == district).toList(),
                    landmark ? layout.brackets() : List.of(),
                    layout.waterLevel(),
                    landmark ? Optional.of(layout.market()) : Optional.empty(),
                    landmark ? Optional.of(layout.hutPlot()) : Optional.empty()
            );
        }
    }

    public record Place(BoundingBox box, Rotation rotation) {
    }

    private final BlockPos origin;
    private final int district;
    private final String quarter;
    private final KingdomGround ground;
    private final Contents contents;
    private final Style style;
    private final String palette;

    public KingdomGroundPiece(BlockPos origin, int district, String quarter, KingdomGround ground, Contents contents, Style style, String palette) {
        super(VaelithStructures.KINGDOM_GROUND.get(), 1, box(origin, ground));
        this.origin = origin;
        this.district = district;
        this.quarter = quarter;
        this.ground = ground;
        this.contents = contents;
        this.style = style;
        this.palette = palette;
    }

    public KingdomGroundPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_GROUND.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.district = tag.getInt("District");
        this.quarter = tag.getString("Quarter");
        this.ground = KingdomGround.load(tag.getCompound("Ground"));
        this.contents = Contents.CODEC.parse(NbtOps.INSTANCE, tag.get("Contents")).getOrThrow();
        this.style = Style.CODEC.parse(NbtOps.INSTANCE, tag.get("Style")).getOrThrow();
        this.palette = tag.getString("Palette");
    }

    public static KingdomGroundPiece of(BlockPos origin, KingdomLayout layout, int district, Style style, String palette) {
        Rect bounds = layout.ground().bounds(district).inflate(1);
        return new KingdomGroundPiece(origin, district, layout.quarter(district), layout.ground().crop(bounds), Contents.of(layout, district), style, palette);
    }

    private static BoundingBox box(BlockPos origin, KingdomGround ground) {
        return flat(origin, ground.area(), 0)
                .encapsulate(flat(origin, ground.area(), ground.lowest() - KingdomCavern.FOUNDATION))
                .encapsulate(flat(origin, ground.area(), ground.highest() + HEADROOM));
    }

    private static BoundingBox flat(BlockPos origin, Rect rect, int level) {
        return BoundingBox.fromCorners(origin.offset(rect.minX(), level, rect.minZ()), origin.offset(rect.maxX(), level, rect.maxZ()));
    }

    public BlockPos origin() {
        return origin;
    }

    public KingdomGround ground() {
        return ground;
    }

    public Contents contents() {
        return contents;
    }

    public String palette() {
        return palette;
    }

    public boolean owns(int x, int z) {
        return ground.kind(x, z) != Kind.ROCK && ground.quarter(x, z) == district;
    }

    public Optional<BoundingBox> square() {
        return contents.market.map(market -> flat(origin, market.square(), market.level()));
    }

    public List<Place> stalls() {
        return contents.market.stream().flatMap(market -> market.stalls().stream()
                .map(stall -> new Place(flat(origin, stall.rect(), market.level()), KingdomStructure.rotation(stall.turns())))).toList();
    }

    public Optional<Place> hutPlot() {
        return contents.hutPlot.map(plot -> new Place(flat(origin, plot.rect(), plot.level()), KingdomStructure.rotation(plot.turns())));
    }

    @Override
    public String quarter() {
        return quarter;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Map.of();
    }

    @Override
    public List<BlockPos> deadLights() {
        return List.of();
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.putInt("District", district);
        tag.putString("Quarter", quarter);
        tag.put("Ground", ground.save());
        tag.put("Contents", Contents.CODEC.encodeStart(NbtOps.INSTANCE, contents).getOrThrow());
        tag.put("Style", Style.CODEC.encodeStart(NbtOps.INSTANCE, style).getOrThrow());
        tag.putString("Palette", palette);
    }

    @Override
    public void postProcess(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox box,
            ChunkPos chunkPos,
            BlockPos pivot
    ) {
    }
}
