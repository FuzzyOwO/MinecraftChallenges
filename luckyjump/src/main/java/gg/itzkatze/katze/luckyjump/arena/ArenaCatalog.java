package gg.itzkatze.katze.luckyjump.arena;

import gg.itzkatze.katze.luckyjump.course.ModuleDefinition.Point;
import gg.itzkatze.katze.schematic.SpongeSchematic;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class ArenaCatalog {

    private ArenaCatalog() {}

    public static ArenaDefinition development() throws IOException {
        try (InputStream input = ArenaCatalog.class.getResourceAsStream("/luckyjump/examples/arenas/development.schem")) {
            SpongeSchematic schematic = SpongeSchematic.read(input);
            List<ArenaDefinition.SpawnPoint> spawns = new ArrayList<>();
            for (int z : new int[]{2, 6, 10, 14})
                for (int x : new int[]{2, 6, 10, 14}) {
                    spawns.add(new ArenaDefinition.SpawnPoint(new Point(x, 1, z), 0, 0));
                }
            return new ArenaDefinition("development", schematic, new Point(0, 64, 0), new Point(8, 1, 8), spawns, new Point(8, 1, 8));
        }
    }

}
