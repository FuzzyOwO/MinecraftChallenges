package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

final class LegacyDropPlacement {
    private static final List<Offset> SEARCH_OFFSETS = searchOffsets();

    private LegacyDropPlacement() {}

    record Offset(int x, int y, int z) {
        Block from(Block block) {return block.getRelative(x, y, z);}
        int distance() {return Math.abs(x) + Math.abs(y) + Math.abs(z);}
    }

    record Part(Offset offset, BlockData data) {
        Part(int x, int y, int z, BlockData data) {this(new Offset(x, y, z), data);}
    }

    private record Previous(Block block, BlockState state, boolean mutable) {}

    static Offset findOffset(Predicate<Offset> fits) {
        for (Offset offset : SEARCH_OFFSETS) if (fits.test(offset)) return offset;
        return null;
    }

    static Block place(LuckyDropContext context, List<Part> shape, ItemStack customItem) {
        return place(context, shape, customItem, Map.of());
    }

    static Block place(LuckyDropContext context, List<Part> shape, ItemStack customItem,
                       Map<Offset, Consumer<BlockState>> initializers) {
        BlockMutationTracker tracker = context.mutations();
        Block anchor = findAnchor(context, shape.stream().map(Part::offset).toList());
        if (anchor == null) return null;
        List<Previous> applied = new ArrayList<>(shape.size());
        try {
            for (Part part : shape) {
                Block target = part.offset().from(anchor);
                applied.add(new Previous(target, target.getState(), tracker.isMutable(target)));
                var initializer = initializers.get(part.offset());
                boolean placed = initializer != null ? tracker.place(target, part.data(), initializer)
                        : customItem == null ? tracker.place(target, part.data()) : tracker.placeCustom(target, part.data(), customItem);
                if (!placed) throw new IllegalStateException("LuckyJump could not place the complete legacy shape");
            }
            if (customItem == null) connectStairs(anchor, shape);
            return anchor;
        } catch (RuntimeException failure) {
            for (Previous previous : applied.reversed()) {
                tracker.forget(previous.block());
                previous.state().update(true, false);
                if (previous.mutable()) tracker.markPlaced(previous.block());
            }
            throw failure;
        }
    }

    private static void connectStairs(Block anchor, List<Part> parts) {
        // Legacy stairs store their facing and half. Corner shapes depend on their placed neighbors.
        for (Part part : parts) {
            if (!(part.data() instanceof Stairs stairs)) continue;
            Block block = part.offset().from(anchor);
            var shape = stairShape(stairs, face -> block.getRelative(face).getBlockData());
            if (shape == stairs.getShape()) continue;
            var connected = (Stairs) stairs.clone();
            connected.setShape(shape);
            block.setBlockData(connected, false);
        }
    }

    static Stairs.Shape stairShape(Stairs stair, Function<BlockFace, BlockData> neighbor) {
        BlockFace facing = stair.getFacing();
        BlockFace left = switch (facing) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            default -> throw new IllegalArgumentException("Invalid stair facing " + facing);
        };
        BlockFace front = perpendicularStair(stair, neighbor.apply(facing));
        if (front != null && canTakeCorner(stair, neighbor.apply(front.getOppositeFace()))) {
            return front == left ? Stairs.Shape.OUTER_LEFT : Stairs.Shape.OUTER_RIGHT;
        }
        BlockFace back = perpendicularStair(stair, neighbor.apply(facing.getOppositeFace()));
        if (back != null && canTakeCorner(stair, neighbor.apply(back))) {
            return back == left ? Stairs.Shape.INNER_LEFT : Stairs.Shape.INNER_RIGHT;
        }
        return Stairs.Shape.STRAIGHT;
    }

    private static BlockFace perpendicularStair(Stairs stair, BlockData neighbor) {
        if (!(neighbor instanceof Stairs other) || other.getHalf() != stair.getHalf()) return null;
        BlockFace facing = other.getFacing();
        return facing != stair.getFacing() && facing != stair.getFacing().getOppositeFace() ? facing : null;
    }

    private static boolean canTakeCorner(Stairs stair, BlockData side) {
        return !(side instanceof Stairs other) || other.getFacing() != stair.getFacing() || other.getHalf() != stair.getHalf();
    }

    static Block findAnchor(LuckyDropContext context, Iterable<Offset> footprint) {
        Block source = context.origin().getBlock();
        BlockMutationTracker tracker = context.mutations();
        Offset offset = findOffset(candidate -> {
            Block anchor = candidate.from(source);
            if (!tracker.inSamePlayArea(source, anchor)) return false;
            for (Offset part : footprint) {
                Block target = part.from(anchor);
                if (!tracker.inSamePlayArea(source, target) || !tracker.mayMutate(target, BlockMutationTracker.MutationCause.PLACE)
                        || tracker.isCustom(target)) return false;
            }
            return true;
        });
        return offset == null ? null : offset.from(source);
    }

    private static List<Offset> searchOffsets() {
        List<Offset> result = new ArrayList<>();
        for (int x = -5; x <= 5; x++) for (int y = -3; y <= 5; y++) for (int z = -5; z <= 5; z++) {
            Offset offset = new Offset(x, y, z);
            if (offset.distance() <= 6) result.add(offset);
        }
        result.sort(Comparator.comparingInt(Offset::distance).thenComparingInt(offset -> Math.abs(offset.y())).thenComparingInt(offset -> -offset.y()));
        return List.copyOf(result);
    }
}
