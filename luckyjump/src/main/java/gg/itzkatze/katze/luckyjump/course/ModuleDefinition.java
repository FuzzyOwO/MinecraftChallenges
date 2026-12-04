package gg.itzkatze.katze.luckyjump.course;

import gg.itzkatze.katze.schematic.SpongeSchematic;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

public record ModuleDefinition(String id, Category category, Path schematicPath, SpongeSchematic schematic,
                               Point entry, Point exit, Point spawn, int fallThreshold) {

    public ModuleDefinition {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Module ID is required");
        Objects.requireNonNull(category);
        Objects.requireNonNull(schematicPath);
        Objects.requireNonNull(schematic);
        Objects.requireNonNull(entry);
        Objects.requireNonNull(exit);
        Objects.requireNonNull(spawn);
        if (entry.z() != 0 || exit.z() != schematic.length() || entry.x() < 0 || entry.x() >= schematic.width()
                || exit.x() < 0 || exit.x() >= schematic.width()) throw new IllegalArgumentException(
                        "Invalid connector boundaries for " + id + ": schematic width=" + schematic.width() + ", length=" + schematic.length()
                                + "; entry=" + entry + ", exit=" + exit + ". Entry Z must be 0, exit Z must equal the schematic length,"
                                + " and both X coordinates must be between 0 and " + (schematic.width() - 1));
        requireSafe(schematic, id, "entry", entry);
        requireSafe(schematic, id, "exit (inside edge)", new Point(exit.x(), exit.y(), schematic.length() - 1));
        requireSafe(schematic, id, "spawn", spawn);
    }

    private static void requireSafe(SpongeSchematic s, String id, String label, Point point) {
        int x = point.x(), y = point.y(), z = point.z();
        String prefix = "Unsafe " + label + " in " + id + " at " + point + ": ";
        if (x < 0 || x >= s.width() || z < 0 || z >= s.length() || y < 1 || y + 1 >= s.height())
            throw new IllegalArgumentException(prefix + "floor, feet and head must fit within schematic dimensions "
                    + s.width() + "x" + s.height() + "x" + s.length());
        String floor = s.block(x, y - 1, z);
        String feet = s.block(x, y, z), head = s.block(x, y + 1, z);
        if (!solidSupport(floor) || !feetClear(feet) || !air(head))
            throw new IllegalArgumentException(prefix + "floor=" + floor + ", feet=" + feet + ", head=" + head
                    + "; requires solid floor and clear feet and head");
    }

    private static boolean solidSupport(String state) {
        String name = state.split("\\[", 2)[0];
        return !air(name) && !name.equals("minecraft:water") && !name.equals("minecraft:lava") && !name.equals("minecraft:magma_block")
                && !name.equals("minecraft:cactus") && !name.contains("campfire") && !name.contains("pressure_plate")
                && !name.contains("torch") && !name.contains("sign") && !name.contains("rail") && !name.contains("carpet")
                && !name.contains("flower") && !name.contains("sapling") && !name.equals("minecraft:short_grass") && !name.equals("minecraft:tall_grass")
                && !name.equals("minecraft:snow") && !name.equals("minecraft:powder_snow") && !name.equals("minecraft:cobweb")
                && !name.contains("ladder") && !name.contains("vine") && !name.contains("fence") && !name.endsWith("_wall")
                && !name.endsWith("_slab") && !name.endsWith("_stairs") && !name.endsWith("_door") && !name.endsWith("_trapdoor")
                && !name.endsWith("_button") && !name.equals("minecraft:redstone_wire") && !state.contains("waterlogged=true");
    }

    private static boolean feetClear(String state) {
        return air(state) || state.startsWith("minecraft:light_weighted_pressure_plate") || state.startsWith("minecraft:heavy_weighted_pressure_plate");
    }

    private static boolean air(String state) {return state.equals("minecraft:air") || state.equals("minecraft:cave_air") || state.equals("minecraft:void_air");}

    public String fingerprint() {
        String canonical = id + "\n" + category + "\n" + schematic.fingerprint() + "\n" + entry + "\n" + exit + "\n" + spawn + "\n" + fallThreshold;
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));} catch (
                NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
    }

    public enum Category {
        START,
        EASY,
        MEDIUM,
        HARD,
        END
    }

    public record Point(int x, int y, int z) {

        public Point add(Point other) {
            return new Point(Math.addExact(x, other.x), Math.addExact(y, other.y), Math.addExact(z, other.z));
        }

        public Point subtract(Point other) {
            return new Point(Math.subtractExact(x, other.x), Math.subtractExact(y, other.y), Math.subtractExact(z, other.z));
        }

    }

}
