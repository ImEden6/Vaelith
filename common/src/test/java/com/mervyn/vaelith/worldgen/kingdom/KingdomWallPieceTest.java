package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Buttress;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomWallPieceTest {

    private static final Wall WALL = new Wall(new Rect(-14, 30, 13, 33), -3, 10, 0,
            List.of(new Buttress(new Point(0, 34), 0)), List.of(new Fire(new Point(6, 34), 2, 0, true), new Fire(new Point(-6, 29), 2, 2, false)));

    @Test
    void theWallLooksOutwardInEveryTurn() {
        for (int turns = 0; turns < 4; turns++) {
            Wall wall = WALL.turned(turns);
            CityWorld world = new CityWorld(at -> Blocks.AIR.defaultBlockState());
            KingdomWallPiece piece = new KingdomWallPiece(CityWorld.CENTRE, wall, "vaelith:palette/dominion");
            world.draw(List.of(piece), CityWorld.chunks(List.of(piece)));
            int walk = wall.level() + wall.height();
            for (int along = WALL.rect().minX(); along <= WALL.rect().maxX(); along++) {
                assertFalse(at(world, along, walk, WALL.rect().maxZ(), turns).isAir(), "no parapet at " + along);
                for (int across = WALL.rect().minZ(); across < WALL.rect().maxZ(); across++) {
                    assertTrue(at(world, along, walk, across, turns).isAir() && at(world, along, walk + 1, across, turns).isAir(), "walkway blocked at " + along);
                    for (int y = wall.level(); y < walk; y++) {
                        assertTrue(at(world, along, y, across, turns).isSolidRender(world.level, BlockPos.ZERO), "hole at " + along + " " + y + " " + across);
                    }
                }
            }
            Direction back = Direction.from2DDataValue(wall.buttresses().get(0).side()).getOpposite();
            assertEquals(back, at(world, 0, walk - 3, 34, turns).getValue(StairBlock.FACING));
            for (Fire fire : wall.fires()) {
                assertEquals(fire.lit(), world.at(fire.at().x(), fire.y() + 1, fire.at().z()).getValue(BlockStateProperties.LIT));
                assertFalse(world.at(fire.at().x(), fire.y(), fire.at().z()).isAir());
            }
            Fire out = wall.fires().get(wall.fires().size() - 1);
            assertEquals(List.of(CityWorld.CENTRE.offset(out.at().x(), out.y() + 1, out.at().z())), piece.deadLights());
        }
    }

    private static BlockState at(CityWorld world, int x, int y, int z, int turns) {
        Point at = new Point(x, z).turned(turns);
        return world.at(at.x(), y, at.z());
    }
}
