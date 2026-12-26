package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LightBlock;

public record Glow(BlockPos pos, int dead, int revived, int rebuilt) {

    static final Codec<Integer> LEVEL = Codec.intRange(0, LightBlock.MAX_LEVEL);
    public static final Codec<Glow> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Glow::pos),
            LEVEL.optionalFieldOf("dead", 0).forGetter(Glow::dead),
            LEVEL.optionalFieldOf("revived", 0).forGetter(Glow::revived),
            LEVEL.optionalFieldOf("rebuilt", 0).forGetter(Glow::rebuilt)
    ).apply(i, Glow::new));

    public int at(int stage) {
        return stage == KingdomWearPiece.DEAD ? dead : stage == KingdomWearPiece.REVIVED ? revived : rebuilt;
    }

    Glow moved(BlockPos to) {
        return new Glow(to, dead, revived, rebuilt);
    }

    Glow brightest(Glow other) {
        return new Glow(pos, Math.max(dead, other.dead), Math.max(revived, other.revived), Math.max(rebuilt, other.rebuilt));
    }
}
