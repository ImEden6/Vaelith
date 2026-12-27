package com.mervyn.vaelith.revival;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.WorkOrder;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomRevivalDataTest {

    @Test
    void aSaveThatFailsHalfwayKeepsTheOldFile(@TempDir File folder) throws IOException {
        File file = new File(folder, "vaelith_kingdoms.dat");
        KingdomRevivalData data = new KingdomRevivalData();
        data.setDirty();
        data.save(file);
        assertFalse(data.isDirty());
        CompoundTag before = NbtIo.readCompressed(file);

        File inTheWay = new File(folder, file.getName() + ".new");
        assertTrue(inTheWay.mkdir());
        QuarterState palace = new QuarterState("landmark", "palace", BlockPos.ZERO, List.of());
        data.put(new KingdomRecord("dominion:0:0", "dominion", BlockPos.ZERO, new BoundingBox(BlockPos.ZERO), palace, Map.of()));
        data.setDirty();
        data.save(file);
        assertEquals(before, NbtIo.readCompressed(file));
        assertTrue(data.isDirty(), "a save that failed counts as done");

        assertTrue(inTheWay.delete());
        data.save(file);
        assertEquals(1, KingdomRevivalData.load(NbtIo.readCompressed(file).getCompound("data")).all().size());
        assertFalse(inTheWay.exists());
    }

    @Test
    void kingdomIdIsDeterministic() {
        assertEquals("dominion:12:-34", KingdomRevivalData.kingdomId("dominion", new ChunkPos(12, -34)));
        assertEquals("celestial:-8:20", KingdomRevivalData.kingdomId("celestial", new ChunkPos(-8, 20)));
    }

    @Test
    void nbtRoundTripPreservesStateAndReservedCommissions() {
        QuarterState palace = new QuarterState("landmark", "palace", new BlockPos(0, 64, 0),
                List.of(new BoundingBox(-5, 60, -5, 5, 75, 5)));
        palace.engines().put("palace_guardian", new EngineProgress());

        QuarterState necropolis = new QuarterState("necropolis#0", "necropolis", new BlockPos(20, 64, 20),
                List.of(new BoundingBox(15, 60, 15, 25, 75, 25)));
        UUID uuid = UUID.randomUUID();
        necropolis.engines().put("necropolis_guardian", new EngineProgress(EngineStatus.TAMED, uuid));
        necropolis.setRevivalStage(2);
        necropolis.setResolution(Resolution.TAMED);

        KingdomRecord record = new KingdomRecord(
                "dominion:0:0", "dominion", new BlockPos(0, 64, 0),
                new BoundingBox(-64, 40, -64, 64, 100, 64),
                palace, Map.of("necropolis#0", necropolis)
        );
        record.incrementRevision();
        record.chunkRevisions().put(ChunkPos.asLong(1, 1), 1);

        CompoundTag saved = record.save();
        KingdomRecord loaded = KingdomRecord.load(saved);

        assertEquals("dominion:0:0", loaded.kingdomId());
        assertEquals(1, loaded.revision());
        assertEquals(1, loaded.chunkRevisions().get(ChunkPos.asLong(1, 1)));
        assertNotNull(loaded.commissions());
        assertEquals(0, loaded.commissions().size());

        QuarterState loadedNecro = loaded.quarter("necropolis#0");
        assertNotNull(loadedNecro);
        assertEquals(2, loadedNecro.revivalStage());
        assertEquals(Resolution.TAMED, loadedNecro.resolution());
        assertEquals(uuid, loadedNecro.engines().get("necropolis_guardian").boundEntityUuid());
        assertTrue(loaded.allOuterQuartersRevived());
    }

    @Test
    void residentsSurviveASaveAndOldSavesHaveNone() {
        QuarterState palace = new QuarterState("landmark", "palace", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)));
        KingdomRecord record = new KingdomRecord("dominion:-3:12", "dominion", BlockPos.ZERO, new BoundingBox(BlockPos.ZERO), palace, Map.of());
        assertNull(KingdomRecord.load(record.save()).folk());

        Stop home = new Stop(new BlockPos(-30, 12, 401), new BlockPos(-27, 12, 407), Direction.EAST);
        Resident resident = new Resident("Hald", home, "Edda", "lampkeeper", 1);
        resident.leaveUntil(7);
        resident.setBedLaid();
        resident.use(2, 6);
        resident.use(2, 6);
        record.settle(List.of(resident));
        KingdomRecord loaded = KingdomRecord.load(record.save());
        Resident back = loaded.folk().get(0);
        assertEquals(resident.save(), back.save());
        assertEquals(home, back.home());
        assertEquals("Edda Hald", back.fullName());
        assertEquals(7, back.awayUntilDay());
        assertTrue(back.bedLaid());
        assertEquals(2, back.used(2, 6));
        assertEquals(0, back.used(1, 6));
        assertEquals(0, back.used(2, 7), "didn't restock the next day");
        back.use(0, 7);
        assertEquals(0, back.used(2, 7), "yesterday's trades still count");
        assertTrue(loaded.stalls().isEmpty());
        record.stalls().put("chandler", Optional.empty());
        record.stalls().put("stonecutter", Optional.of(new BlockPos(-31, 12, 390)));
        assertEquals(record.stalls(), KingdomRecord.load(record.save()).stalls());
        assertEquals(3, loaded.palace().revivalStage());
        assertEquals(new ChunkPos(-3, 12), loaded.startChunk());
        record.settle(List.of());
        assertTrue(KingdomRecord.load(record.save()).folk().isEmpty(), "a settled kingdom with no homes counted as not settled");
    }

    @Test
    void deadLightsSurviveASave() {
        List<BlockPos> lamps = List.of(new BlockPos(-24, 13, 27), new BlockPos(4, -31, -27));
        QuarterState palace = new QuarterState("landmark", "palace", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)), lamps);
        CompoundTag saved = palace.save();
        assertEquals(lamps, QuarterState.load(saved).deadLights());
        saved.remove("DeadLights");
        assertTrue(QuarterState.load(saved).deadLights().isEmpty());
    }

    @Test
    void aQuarterCoversEveryChunkItsLightsStandIn() {
        QuarterState garrison = new QuarterState("garrison#0", "garrison", BlockPos.ZERO, List.of(new BoundingBox(10, 0, -3, 20, 5, 4)), List.of(new BlockPos(100, 3, -40), new BlockPos(12, 3, 2)));
        Set<ChunkPos> wanted = Set.of(new ChunkPos(0, -1), new ChunkPos(1, -1), new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(6, -3));
        assertEquals(wanted, garrison.chunks());
        assertTrue(garrison.chunks().stream().allMatch(garrison::intersectsChunk));
        assertFalse(garrison.intersectsChunk(new ChunkPos(5, -3)));
    }

    @Test
    void workOrdersSurviveASave() {
        QuarterState palace = new QuarterState("landmark", "palace", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)));
        KingdomRecord record = new KingdomRecord("dominion:-3:12", "dominion", BlockPos.ZERO, new BoundingBox(BlockPos.ZERO), palace, Map.of());
        WorkOrder first = new WorkOrder("residential#0", "dominion/residential");
        WorkOrder second = new WorkOrder("scholars#1", "dominion/scholars");
        record.commissions().addAll(List.of(first, second));
        first.addLoad();
        second.addLoad();
        second.addLoad();
        second.mended().addAll(List.of(3, 0));
        record.finish(second);
        record.sites().put(4L, "residential#0/2");
        record.sites().put(5L, "residential#0/0");
        record.doneAt().put(4L, 104200L);
        KingdomRecord loaded = KingdomRecord.load(record.save());
        assertEquals(List.of("dominion/scholars", "dominion/residential"), loaded.commissions().stream().map(WorkOrder::file).toList(), "the finished one goes first");
        assertEquals(second.save(), loaded.commissions().get(0).save());
        assertEquals(1, loaded.commission("residential#0", "dominion/residential").loads());
        assertTrue(loaded.commissions().get(0).isFinished() && !loaded.commissions().get(loaded.commissions().size() - 1).isFinished());
        assertEquals(record.sites(), loaded.sites());
        assertEquals(Map.of(4L, 104200L), loaded.doneAt());
    }

    @Test
    void theHutSurvivesASave() {
        KingdomRecord record = kingdom("dominion:1:0", 16, "necropolis");
        assertNull(KingdomRecord.load(record.save()).hut(), "an old save has been looked at");
        record.setHut(Optional.empty());
        assertEquals(Optional.empty(), KingdomRecord.load(record.save()).hut());
        for (Rotation rotation : Rotation.values()) {
            record.setHut(Optional.of(new Hut(new BoundingBox(-40, -32, 7, -30, -28, 13), rotation)));
            assertEquals(record.hut(), KingdomRecord.load(record.save()).hut());
        }
    }

    @Test
    void theTakenPilesSurviveASave() {
        KingdomRecord record = kingdom("dominion:1:0", 16, "necropolis");
        record.setHut(Optional.of(new Hut(new BoundingBox(-40, -32, 7, -30, -28, 13), Rotation.NONE)));
        record.setTaken(3);
        CompoundTag saved = record.save();
        assertEquals(3, KingdomRecord.load(saved).taken());
        saved.getCompound("Hut").remove("Taken");
        assertEquals(0, KingdomRecord.load(saved).taken(), "a hut from before has all its piles");
    }

    @Test
    void engineRegistryParsesSingleAndMultiBossJson() {
        String json = """
                {
                  "district": "theatre",
                  "theme": "dominion",
                  "focus_item_tag": "vaelith:quarter_focus/theatre",
                  "engines": [
                    {
                      "id": "prima_marionette",
                      "entity_type": "beastwright:prima_marionette",
                      "display_name": "entity.beastwright.prima_marionette",
                      "site_structure_tag": "beastwright:marionette_theatre",
                      "relic_item": "beastwright:prima_mainspring"
                    },
                    {
                      "id": "harlequin_marionette",
                      "entity_type": "beastwright:harlequin_marionette",
                      "display_name": "entity.beastwright.harlequin_marionette",
                      "relic_item": "beastwright:harlequin_mask",
                      "tameable": false
                    }
                  ]
                }
                """;
        EngineRegistry.DistrictEngines parsed = EngineRegistry.parse(JsonParser.parseString(json).getAsJsonObject());
        assertEquals("theatre", parsed.district());
        assertEquals("dominion", parsed.theme());
        assertEquals(2, parsed.engines().size());
        assertNotNull(parsed.engines().get(0).siteStructureTag());
        assertNull(parsed.engines().get(1).siteStructureTag());
        assertFalse(parsed.engines().get(0).id().equals(parsed.engines().get(1).id()));
        assertTrue(parsed.engines().get(0).tameable());
        assertFalse(parsed.engines().get(1).tameable());
    }

    private static KingdomRecord kingdom(String id, int x, String outer) {
        BlockPos center = new BlockPos(x, 64, 0);
        BoundingBox box = new BoundingBox(center);
        return new KingdomRecord(id, "dominion", center, box, new QuarterState("landmark", "palace", center, List.of(box)),
                Map.of(outer + "#0", new QuarterState(outer + "#0", outer, center, List.of(box))));
    }

    @Test
    void findNearestSkipsKingdomsWithoutTheQuarter() {
        KingdomRevivalData data = new KingdomRevivalData();
        KingdomRecord close = kingdom("dominion:1:0", 16, "necropolis");
        KingdomRecord far = kingdom("dominion:100:0", 1600, "garrison");
        data.put(close);
        data.put(far);
        assertEquals(far, data.findNearest(BlockPos.ZERO, "garrison"));
        assertEquals(close, data.findNearest(BlockPos.ZERO, "palace"));
        assertNull(data.findNearest(BlockPos.ZERO, "scholars"));
    }

    @Test
    void registryKeepsThemesApart() {
        EngineRegistry.EngineEntry bell = new EngineRegistry.EngineEntry("bell", new ResourceLocation("vaelith:bronze_sentinel"), "bell", null, new ResourceLocation("vaelith:bell_clapper_relic"), true);
        TagKey<Item> focus = TagKey.create(Registries.ITEM, new ResourceLocation("vaelith:quarter_focus/necropolis"));
        EngineRegistry.DistrictEngines dominion = new EngineRegistry.DistrictEngines("necropolis", "dominion", focus, List.of(bell), false);
        EngineRegistry.DistrictEngines celestial = new EngineRegistry.DistrictEngines("necropolis", "celestial", focus, List.of(bell), false);
        EngineRegistry registry = new EngineRegistry();
        registry.put(dominion);
        registry.put(celestial);
        assertEquals(dominion, registry.get("dominion", "necropolis"));
        assertEquals(celestial, registry.get("celestial", "necropolis"));
    }

    @Test
    void anotherModsBossBeatsTheFallback() {
        String mapping = """
                {
                  "district": "necropolis",
                  "theme": "dominion",
                  "fallback": %s,
                  "focus_item_tag": "vaelith:quarter_focus/necropolis",
                  "engines": [{ "id": "%s", "entity_type": "vaelith:bronze_sentinel", "display_name": "x", "relic_item": "vaelith:bell_clapper_relic" }]
                }
                """;
        JsonElement ours = JsonParser.parseString(mapping.formatted(true, "ours"));
        JsonElement theirs = JsonParser.parseString(mapping.formatted(false, "theirs"));
        for (List<JsonElement> order : List.of(List.of(ours, theirs), List.of(theirs, ours))) {
            Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
            order.forEach(file -> files.put(new ResourceLocation("vaelith:" + files.size()), file));
            EngineRegistry registry = new EngineRegistry();
            registry.apply(files, null, null);
            assertEquals("theirs", registry.get("dominion", "necropolis").engines().get(0).id());
            assertEquals("theirs", registry.get("celestial", "necropolis").engines().get(0).id());
        }
    }

    @Test
    void glowsAndDarkLightsSurviveASave() {
        BlockPos far = new BlockPos(200, 70, 200);
        List<Glow> glows = List.of(new Glow(far, 5, 0, 14), new Glow(new BlockPos(1, 2, 3), 0, 9, 0), new Glow(new BlockPos(1, 2, 4), 14, 14, 14, true));
        QuarterState quarter = new QuarterState("residential#0", "residential", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)), List.of(), List.of(), Set.of(new BlockPos(4, 5, 6)), glows, List.of());
        CompoundTag saved = quarter.save();
        QuarterState loaded = QuarterState.load(saved);
        assertEquals(glows, loaded.glows());
        assertEquals(Set.of(new BlockPos(4, 5, 6)), loaded.staysDark());
        assertTrue(loaded.intersectsChunk(new ChunkPos(far)) && loaded.chunks().contains(new ChunkPos(far)));

        saved.remove("Glows");
        saved.remove("Moorings");
        saved.remove("StaysDark");
        QuarterState old = QuarterState.load(saved);
        assertTrue(old.glows().isEmpty() && old.staysDark().isEmpty());
        assertFalse(old.intersectsChunk(new ChunkPos(far)));
    }
}
