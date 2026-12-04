package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected.Half;
import org.bukkit.block.data.type.Stairs;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LegacyDropPlacementTest {

    @Test
    void connectsAllFourCornersInALegacyStairRoof() {
        BlockFace[][] facings = {
                {BlockFace.SOUTH, BlockFace.SOUTH, BlockFace.WEST},
                {BlockFace.EAST, null, BlockFace.WEST},
                {BlockFace.EAST, BlockFace.NORTH, BlockFace.NORTH}
        };
        var roof = new HashMap<LegacyDropPlacement.Offset, Stairs>();
        for (int z = 0; z < 3; z++) {
            for (int x = 0; x < 3; x++) {
                if (facings[z][x] != null) roof.put(new LegacyDropPlacement.Offset(x, 0, z), stairs(facings[z][x], Half.BOTTOM));
            }
        }
        roof.forEach((offset, stair) -> {
            boolean corner = offset.x() != 1 && offset.z() != 1;
            assertEquals(corner ? Stairs.Shape.OUTER_LEFT : Stairs.Shape.STRAIGHT, LegacyDropPlacement.stairShape(stair,
                    face -> roof.get(new LegacyDropPlacement.Offset(offset.x() + face.getModX(), 0, offset.z() + face.getModZ()))));
        });
    }

    @Test
    void usesTheInnerCornerWhenTheFrontStairIsOnADifferentHalf() {
        var north = stairs(BlockFace.NORTH, Half.TOP);
        assertEquals(Stairs.Shape.INNER_RIGHT, LegacyDropPlacement.stairShape(north, face -> switch (face) {
            case NORTH -> stairs(BlockFace.WEST, Half.BOTTOM);
            case SOUTH -> stairs(BlockFace.EAST, Half.TOP);
            default -> null;
        }));
        assertEquals(Stairs.Shape.STRAIGHT, LegacyDropPlacement.stairShape(north, face -> switch (face) {
            case SOUTH -> stairs(BlockFace.EAST, Half.TOP);
            case EAST -> north;
            default -> null;
        }));
    }

    private static Stairs stairs(BlockFace facing, Half half) {
        return (Stairs) Proxy.newProxyInstance(Stairs.class.getClassLoader(), new Class<?>[]{Stairs.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getFacing" -> facing;
            case "getHalf" -> half;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    @Test
    void shiftsTheWholeShapeAwayFromTheLaneEdge() {
        var anchor = LegacyDropPlacement.findOffset(offset -> offset.x() >= 1 && offset.x() <= 2 && offset.y() == 0 && offset.z() == 0);
        assertEquals(new LegacyDropPlacement.Offset(1, 0, 0), anchor);
    }

    @Test
    void includesTheDelayedBlocksInTheSameStructureFootprint() throws Exception {
        var drops = LegacyLuckyBlockParser.parseBlockTable(("group(type=command,ID=\"fill ~-1 ~ ~ ~1 ~ ~ stone\";"
                + "type=command,ID=\"setblock ~1 ~2 ~ stone\",delay=2)").getBytes(StandardCharsets.UTF_8));
        Set<LegacyDropPlacement.Offset> footprint = new LinkedHashSet<>();
        LegacyEventActions.addStructureFootprint(drops.drops().getFirst().action(), footprint);
        assertEquals(Set.of(new LegacyDropPlacement.Offset(-1, 0, 0), new LegacyDropPlacement.Offset(0, 0, 0),
                new LegacyDropPlacement.Offset(1, 0, 0), new LegacyDropPlacement.Offset(1, 2, 0)), footprint);
    }

    @Test
    void keepsTheOriginalAnchorAndDeclinesWhenThereIsNoFullFit() {
        assertEquals(new LegacyDropPlacement.Offset(0, 0, 0), LegacyDropPlacement.findOffset(offset -> true));
        assertNull(LegacyDropPlacement.findOffset(offset -> false));
    }
}
