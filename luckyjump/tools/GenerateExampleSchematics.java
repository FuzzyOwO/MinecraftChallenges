import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class GenerateExampleSchematics {

    private static final int DATA_VERSION = 5006;
    private static final List<String> PALETTE = List.of(
            "minecraft:air",
            "minecraft:stone",
            "minecraft:sponge",
            "minecraft:light_weighted_pressure_plate[power=0]",
            "minecraft:heavy_weighted_pressure_plate[power=0]"
    );

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        for (String category : List.of("start", "easy", "medium", "hard", "end")) {
            Path folder = root.resolve("modules").resolve(category);
            Files.createDirectories(folder);
            int width = 3, height = 4, length = 6;
            byte[] blocks = new byte[width * height * length];
            for (int z = 0; z < length; z++) for (int x = 0; x < width; x++) blocks[index(x, 0, z, width, length)] = 1;
            blocks[index(0, 1, 3, width, length)] = 2;
            blocks[index(1, 1, 3, width, length)] = (byte) (category.equals("end") ? 4 : 3);
            write(folder.resolve("example.schem"), width, height, length, blocks);
            String json = "{\"id\":\"development_" + category + "\",\"category\":\"" + category.toUpperCase(Locale.ROOT)
                    + "\",\"schematic\":\"example.schem\",\"entry\":{\"x\":1,\"y\":1,\"z\":0},\"exit\":{\"x\":1,\"y\":1,\"z\":6},\"spawn\":{\"x\":1,\"y\":1,\"z\":0},\"fallThreshold\":-5}\n";
            Files.writeString(folder.resolve("example.json"), json, StandardCharsets.UTF_8);
        }
        Path folder = root.resolve("arenas");
        Files.createDirectories(folder);
        int width = 17, height = 4, length = 17;
        byte[] blocks = new byte[width * height * length];
        for (int z = 0; z < length; z++) for (int x = 0; x < width; x++) blocks[index(x, 0, z, width, length)] = 1;
        write(folder.resolve("development.schem"), width, height, length, blocks);
    }

    private static int index(int x, int y, int z, int width, int length) {return (y * length + z) * width + x;}

    private static void write(Path path, int width, int height, int length, byte[] blocks) throws Exception {
        CompoundBinaryTag.Builder palette = CompoundBinaryTag.builder();
        for (int i = 0; i < PALETTE.size(); i++) palette.putInt(PALETTE.get(i), i);
        CompoundBinaryTag root = CompoundBinaryTag.builder().putInt("Version", 2).putInt("DataVersion", DATA_VERSION)
                .putShort("Width", (short) width).putShort("Height", (short) height).putShort("Length", (short) length)
                .put("Palette", palette.build()).putByteArray("BlockData", blocks).build();
        try (OutputStream output = Files.newOutputStream(path)) {BinaryTagIO.writer().write(root, output, BinaryTagIO.Compression.GZIP);}
    }

}
