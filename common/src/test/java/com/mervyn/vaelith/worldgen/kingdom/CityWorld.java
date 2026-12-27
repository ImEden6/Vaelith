package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.ModStart;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.ticks.ProtoChunkTicks;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

final class CityWorld {

    static final BlockPos CENTRE = new BlockPos(8, -20, 8);
    static final ResourceKey<Biome> KINGDOM = ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("vaelith", "dominion_kingdom"));
    private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);
    private static final RegistryAccess REGISTRIES = started();

    private final Map<Long, ProtoChunk> chunks = new HashMap<>();
    private final Function<ChunkPos, BlockState> filling;
    final WorldGenLevel level;

    CityWorld(Function<ChunkPos, BlockState> filling) {
        this.filling = filling;
        this.level = (WorldGenLevel) Proxy.newProxyInstance(CityWorld.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, this::answer);
    }

    private Object answer(Object self, Method method, Object[] args) throws Throwable {
        return switch (method.getName()) {
            case "getBlockState" -> block((BlockPos) args[0]);
            case "getFluidState" -> block((BlockPos) args[0]).getFluidState();
            case "setBlock" -> {
                BlockPos pos = (BlockPos) args[0];
                chunk(pos.getX() >> 4, pos.getZ() >> 4).setBlockState(pos, (BlockState) args[1], false);
                yield true;
            }
            case "getChunk" -> args.length == 1 ? chunk(((BlockPos) args[0]).getX() >> 4, ((BlockPos) args[0]).getZ() >> 4) : chunk((int) args[0], (int) args[1]);
            case "registryAccess" -> REGISTRIES;
            case "getMinBuildHeight" -> HEIGHT.getMinBuildHeight();
            case "getHeight" -> HEIGHT.getHeight();
            default -> InvocationHandler.invokeDefault(self, method, args);
        };
    }

    static void start() {
        assert REGISTRIES != null;
    }

    BlockState block(BlockPos pos) {
        return chunk(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos);
    }

    BlockState at(int x, int y, int z) {
        return block(CENTRE.offset(x, y, z));
    }

    private ProtoChunk chunk(int x, int z) {
        return chunks.computeIfAbsent(ChunkPos.asLong(x, z), key -> {
            ChunkPos at = new ChunkPos(x, z);
            Registry<Biome> biomes = REGISTRIES.registryOrThrow(Registries.BIOME);
            LevelChunkSection[] sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
            Arrays.setAll(sections, i -> new LevelChunkSection(
                    new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, filling.apply(at), PalettedContainer.Strategy.SECTION_STATES),
                    new PalettedContainer<>(biomes.asHolderIdMap(), biomes.getHolderOrThrow(Biomes.PLAINS), PalettedContainer.Strategy.SECTION_BIOMES)));
            ProtoChunk chunk = new ProtoChunk(at, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), HEIGHT, biomes, null);
            chunk.setPersistedStatus(ChunkStatus.CARVERS);
            return chunk;
        });
    }

    CityWorld draw(List<? extends StructurePiece> pieces, List<ChunkPos> order) {
        for (ChunkPos at : order) {
            BoundingBox box = new BoundingBox(at.getMinBlockX(), HEIGHT.getMinBuildHeight(), at.getMinBlockZ(), at.getMaxBlockX(), HEIGHT.getMaxBuildHeight() - 1, at.getMaxBlockZ());
            pieces.stream().filter(piece -> piece.getBoundingBox().intersects(box)).forEach(piece -> piece.postProcess(level, null, null, RandomSource.create(at.toLong()), box, at, CENTRE));
        }
        return this;
    }

    static CityWorld drawn(KingdomLayout layout, String city, Block filling) {
        List<StructurePiece> pieces = pieces(layout, city);
        return new CityWorld(at -> filling.defaultBlockState()).draw(pieces, chunks(pieces));
    }

    static List<ChunkPos> chunks(List<? extends StructurePiece> pieces) {
        BoundingBox all = BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox).toList()).orElseThrow();
        return ChunkPos.rangeClosed(new ChunkPos(all.minX() >> 4, all.minZ() >> 4), new ChunkPos(all.maxX() >> 4, all.maxZ() >> 4)).toList();
    }

    static List<StructurePiece> pieces(KingdomLayout layout, String city) {
        return pieces(layout, city, CityCodecTest.city(city));
    }

    static List<StructurePiece> pieces(KingdomLayout layout, String city, CitySettings settings) {
        JsonObject structure = json("worldgen/structure/" + city + "_kingdom.json").getAsJsonObject();
        List<Part> lamp = Part.CODEC.listOf().parse(JsonOps.INSTANCE, structure.get("lamp")).getOrThrow();
        String palette = structure.get("palette").getAsString();
        List<StructurePiece> pieces = new ArrayList<>();
        pieces.add(new KingdomCavernPiece(CENTRE, layout.cavern(), layout.ground(), layout.portal(), layout.crowns(), palette, null));
        KingdomGroundPiece.Style style = new KingdomGroundPiece.Style(settings.roads(), settings.cavern().ground(), settings.layout().bed(), lamp);
        KingdomGroundPiece.Details details = KingdomGroundPiece.Details.plan(layout, settings.roads(), settings.water().flatMap(water -> WaterLights.plan(layout, water).stars()));
        for (int district = KingdomGround.LANDMARK; district < layout.districts().size(); district++) {
            pieces.add(KingdomGroundPiece.of(CENTRE, layout, details, district, style, palette));
        }
        layout.walls().forEach(wall -> pieces.add(new KingdomWallPiece(CENTRE, wall, palette)));
        return pieces;
    }

    static Optional<KingdomLayout> planned(String city, long seed) {
        CitySettings settings = CityCodecTest.city(city);
        Map<ResourceLocation, Template> templates = settings.templates().distinct().collect(Collectors.toMap(Function.identity(), id -> Template.of(template(id))));
        return KingdomPlanner.plan(settings, templates, seed);
    }

    static CompoundTag template(ResourceLocation id) {
        try (InputStream in = CityWorld.class.getResourceAsStream("/data/" + id.getNamespace() + "/structures/" + id.getPath() + ".nbt")) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonElement json(String path) {
        try (InputStream in = CityWorld.class.getResourceAsStream("/data/vaelith/" + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static RegistryAccess started() {
        ClassLoader before = Thread.currentThread().getContextClassLoader();
        try {
            ModStart.startMod(Files.createTempDirectory("vaelith"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        } finally {
            Thread.currentThread().setContextClassLoader(before);
        }
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, KINGDOM)) {
            biomes.register(biome, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0).downfall(0)
                    .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                    .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build(), RegistrationInfo.BUILT_IN);
        }
        MappedRegistry<StructureProcessorList> palettes = new MappedRegistry<>(Registries.PROCESSOR_LIST, Lifecycle.stable());
        for (String city : List.of("dominion", "celestial")) {
            palettes.register(ResourceKey.create(Registries.PROCESSOR_LIST, ResourceLocation.fromNamespaceAndPath("vaelith", "palette/" + city)),
                    StructureProcessorType.DIRECT_CODEC.parse(JsonOps.INSTANCE, json("worldgen/processor_list/palette/" + city + ".json")).getOrThrow(), RegistrationInfo.BUILT_IN);
        }
        return new RegistryAccess.ImmutableRegistryAccess(List.of(biomes.freeze(), palettes.freeze())).freeze();
    }
}
