package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.function.Supplier;

public class VaelithStructures {

    public static final Supplier<StructureType<KingdomStructure>> KINGDOM =
            Services.REGISTRY.registerStructureType("kingdom", () -> () -> KingdomStructure.CODEC);

    public static final Supplier<StructurePieceType> KINGDOM_CAVERN =
            Services.REGISTRY.registerStructurePiece("kingdom_cavern", () -> (StructurePieceType.ContextlessType) KingdomCavernPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_ROAD =
            Services.REGISTRY.registerStructurePiece("kingdom_road", () -> (StructurePieceType.ContextlessType) KingdomRoadPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_BUILDING =
            Services.REGISTRY.registerStructurePiece("kingdom_building", () -> KingdomBuildingPiece::new);

    public static void init() {
    }
}
