package com.mervyn.vaelith.command;

import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGlowPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayoutRenderer;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRuinPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStairPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class VaelithCommands {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("vaelith")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("kingdom")
                        .then(Commands.literal("dump").executes(VaelithCommands::dumpKingdom))
                        .then(Commands.literal("status").executes(VaelithCommands::statusKingdom))
                        .then(Commands.literal("revive")
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .executes(VaelithCommands::reviveKingdom)))
                        .then(Commands.literal("mend")
                                .then(Commands.argument("loads", IntegerArgumentType.integer(1))
                                        .executes(VaelithCommands::mendKingdom)))));
    }

    private static int statusKingdom(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        KingdomRecord record = KingdomRevivalData.get(level).findAt(BlockPos.containing(source.getPosition()));
        if (record == null) {
            source.sendFailure(Component.literal("not inside a registered kingdom"));
            return 0;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(record.kingdomId()).append(" restored=").append(record.isRestored()).append(" rev=").append(record.revision());
        for (QuarterState q : record.allQuarters()) {
            sb.append(" | ").append(q.quarterId()).append(":stage=").append(q.revivalStage()).append("(").append(q.resolution()).append(")");
        }
        if (record.folk() != null) {
            sb.append(" | folk=").append(record.folk().stream().filter(r -> !r.isAway()).count()).append("/").append(record.folk().size());
        }
        StructureStart start = findKingdom(level, BlockPos.containing(source.getPosition()));
        if (start != null && start.getPieces().getFirst() instanceof KingdomCavernPiece cavern) {
            sb.append(" | portal=").append(cavern.portalPos().toShortString());
        }
        source.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int reviveKingdom(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        KingdomRecord record = KingdomRevivalData.get(level).findAt(BlockPos.containing(source.getPosition()));
        if (record == null) {
            source.sendFailure(Component.literal("not inside a registered kingdom"));
            return 0;
        }
        String target = StringArgumentType.getString(ctx, "target");
        if ("all".equals(target)) {
            for (QuarterState q : record.quarters().values()) {
                killBosses(level, record, q);
            }
            killBosses(level, record, record.palace());
            source.sendSuccess(() -> Component.literal("revived all quarters of " + record.kingdomId()), false);
            return 1;
        }
        QuarterState q = record.quarter(target);
        if (q == null) {
            source.sendFailure(Component.literal("unknown quarter: " + target));
            return 0;
        }
        killBosses(level, record, q);
        source.sendSuccess(() -> Component.literal("revived " + target), false);
        return 1;
    }

    private static void killBosses(ServerLevel level, KingdomRecord record, QuarterState quarter) {
        KingdomRevival.followBosses(record, quarter);
        for (String engId : new ArrayList<>(quarter.engines().keySet())) {
            KingdomRevival.resolveEngine(level, record, quarter, engId, EngineStatus.KILLED, null);
        }
    }

    private static int mendKingdom(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        KingdomRecord record = KingdomRevivalData.get(level).findAt(BlockPos.containing(source.getPosition()));
        FolkLife life = record == null || !record.isRestored() ? null : KingdomRevivalData.get(level).life(level, record);
        if (life == null || life.works() == null) {
            source.sendFailure(Component.literal("nobody here to do the work"));
            return 0;
        }
        int in = life.works().handInFree(IntegerArgumentType.getInteger(ctx, "loads"));
        KingdomRevivalData.get(level).setDirty();
        source.sendSuccess(() -> Component.literal("handed in " + in + " loads"), false);
        return in;
    }

    private static int dumpKingdom(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        StructureStart start = findKingdom(level, pos);
        if (start == null) {
            source.sendFailure(Component.literal("no kingdom references this chunk"));
            return 0;
        }
        try {
            Dump dump = dump(level, start);
            source.sendSuccess(() -> Component.literal(dump.summary()), false);
            return 1;
        } catch (IOException e) {
            source.sendFailure(Component.literal("dump failed: " + e.getMessage()));
            return 0;
        }
    }

    public static StructureStart findKingdom(ServerLevel level, BlockPos pos) {
        List<StructureStart> found = new ArrayList<>();
        level.structureManager().getAllStructuresAt(pos).forEach((structure, refs) -> {
            if (structure.type() == VaelithStructures.KINGDOM.get()) {
                level.structureManager().fillStartsForStructure(structure, refs, found::add);
            }
        });
        return found.isEmpty() ? null : found.getFirst();
    }

    public record Dump(String summary, Path text, Path image, boolean matches) {
    }

    public static Dump dump(ServerLevel level, StructureStart start) throws IOException {
        KingdomStructure structure = (KingdomStructure) start.getStructure();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Structure.GenerationContext context = new Structure.GenerationContext(
                level.registryAccess(), generator, generator.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), level.getSeed(), start.getChunkPos(), level, b -> true
        );
        Optional<KingdomStructure.Plan> replanned = structure.plan(context);
        if (replanned.isEmpty()) {
            throw new IOException("planner refused the start chunk " + start.getChunkPos());
        }
        KingdomStructure.Plan plan = replanned.get();
        List<StructurePiece> pieces = start.getPieces();
        int expected = 2 + plan.layout().districts().size() + plan.layout().walls().size() + plan.layout().fixtures().size() + plan.layout().buildingCount() + structure.furnish(plan.layout(), level.getStructureManager()).size()
                + (int) pieces.stream().filter(piece -> piece instanceof KingdomGlowPiece || piece instanceof KingdomStairPiece || piece instanceof KingdomRuinPiece).count();
        KingdomCavernPiece cavern = (KingdomCavernPiece) pieces.getFirst();
        boolean matches = expected == pieces.size() && cavern.floorY() == plan.center().getY();

        BlockPos c = plan.center();
        String stem = "kingdom_" + c.getX() + "_" + c.getZ();
        Path dir = level.getServer().getServerDirectory().resolve("vaelith_debug");
        Files.createDirectories(dir);
        Path text = dir.resolve(stem + ".txt");
        Path image = level.getServer().isDedicatedServer() ? null : dir.resolve(stem + ".png");
        String header = "start chunk " + start.getChunkPos() + " center " + c.toShortString()
                + " pieces " + pieces.size() + " replan_pieces " + expected + " deterministic " + matches + "\n"
                + "box " + start.getBoundingBox() + "\n";
        Files.writeString(text, header + plan.layout().describe());
        if (image != null) {
            KingdomLayoutRenderer.write(plan.layout(), image);
        }
        String summary = "kingdom at " + c.toShortString() + ", portal at " + cavern.portalPos().toShortString() + ": " + plan.layout().districts().size() + " districts, "
                + plan.layout().buildingCount() + " buildings, " + pieces.size() + " pieces, replan "
                + (matches ? "matches" : "DIFFERS") + " -> " + text.toAbsolutePath();
        return new Dump(summary, text, image, matches);
    }
}
