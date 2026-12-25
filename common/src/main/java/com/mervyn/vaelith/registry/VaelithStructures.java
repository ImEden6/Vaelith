package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.worldgen.SpreadPlacement;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomFixturePiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomJunctionPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWallPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.function.Supplier;

public class VaelithStructures {

    public static final Supplier<StructureType<KingdomStructure>> KINGDOM =
            Services.REGISTRY.registerStructureType("kingdom", () -> () -> KingdomStructure.CODEC);

    public static final Supplier<StructurePieceType> KINGDOM_CAVERN =
            Services.REGISTRY.registerStructurePiece("kingdom_cavern", () -> (StructurePieceType.ContextlessType) KingdomCavernPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_GROUND =
            Services.REGISTRY.registerStructurePiece("kingdom_ground", () -> (StructurePieceType.ContextlessType) KingdomGroundPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_WALL =
            Services.REGISTRY.registerStructurePiece("kingdom_wall", () -> (StructurePieceType.ContextlessType) KingdomWallPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_FIXTURE =
            Services.REGISTRY.registerStructurePiece("kingdom_fixture", () -> KingdomFixturePiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_ROAD =
            Services.REGISTRY.registerStructurePiece("kingdom_road", () -> (StructurePieceType.ContextlessType) KingdomRoadPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_JUNCTION =
            Services.REGISTRY.registerStructurePiece("kingdom_junction", () -> (StructurePieceType.ContextlessType) KingdomJunctionPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_WEAR =
            Services.REGISTRY.registerStructurePiece("kingdom_wear", () -> (StructurePieceType.ContextlessType) KingdomWearPiece::new);

    public static final Supplier<StructurePieceType> KINGDOM_BUILDING =
            Services.REGISTRY.registerStructurePiece("kingdom_building", () -> KingdomBuildingPiece::new);

    public static final Supplier<StructurePlacementType<UniquePlacement>> UNIQUE_PLACEMENT =
            Services.REGISTRY.registerStructurePlacement("unique", () -> () -> UniquePlacement.CODEC);

    public static final Supplier<StructurePlacementType<SpreadPlacement>> SPREAD_PLACEMENT =
            Services.REGISTRY.registerStructurePlacement("random_spread", () -> () -> SpreadPlacement.CODEC);

    public static void init() {
    }
}
