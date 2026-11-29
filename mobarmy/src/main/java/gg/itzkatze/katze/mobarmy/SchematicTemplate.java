package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.schematic.SpongeSchematic;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

final class SchematicTemplate {
    private final SpongeSchematic schematic;

    private SchematicTemplate(SpongeSchematic schematic) throws IOException {
        if (schematic.width() < 3 || schematic.height() < 3 || schematic.length() < 3) {
            throw new IOException("Invalid arena dimensions");
        }
        this.schematic = schematic;
    }

    static SchematicTemplate read(InputStream input) throws IOException { return new SchematicTemplate(SpongeSchematic.read(input)); }
    int width() { return schematic.width(); }
    int height() { return schematic.height(); }
    int length() { return schematic.length(); }
    String fingerprint() { return schematic.fingerprint(); }
    int blockEntityCount() { return schematic.blockEntityCount(); }
    String block(int x, int y, int z) { return schematic.block(x, y, z); }
    List<Part> parts() throws IOException { return schematic.parts().stream().map(part -> new Part(part.x(), part.z(), part.nbt())).toList(); }

    int roofLayer() {
        for (int y = height() - 1; y >= 2; y--) {
            boolean roof = true;
            for (int z = 0; z < length() && roof; z++) for (int x = 0; x < width(); x++) {
                if (!block(x, y, z).startsWith("minecraft:barrier")) { roof = false; break; }
            }
            if (roof) return y;
        }
        throw new IllegalStateException("The MobArmy schematic must include its barrier roof");
    }
    record Part(int x, int z, byte[] nbt) {}
}
