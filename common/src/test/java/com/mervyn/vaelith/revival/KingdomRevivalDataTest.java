package com.mervyn.vaelith.revival;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomRevivalDataTest {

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
    void engineRegistryParsesSingleAndMultiBossJson() {
        String json = """
                {
                  "district": "theatre",
                  "theme": "dominion",
                  "focus_item_tag": "vaelith:quarter_focus/theatre",
                  "engines": [
                    {
                      "id": "prima_marionette",
                      "entity_type": "victorian_dragon:prima_marionette",
                      "display_name": "entity.victorian_dragon.prima_marionette",
                      "site_structure_tag": "victorian_dragon:marionette_theatre",
                      "relic_item": "victorian_dragon:prima_mainspring"
                    },
                    {
                      "id": "harlequin_marionette",
                      "entity_type": "victorian_dragon:harlequin_marionette",
                      "display_name": "entity.victorian_dragon.harlequin_marionette",
                      "relic_item": "victorian_dragon:harlequin_mask",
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
}
