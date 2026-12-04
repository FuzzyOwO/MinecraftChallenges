package gg.itzkatze.katze.schematic;

import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.IntBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

public final class SpongeSchematic {
    private static final int LOWERCASE_BLOCK_STATES_VERSION = 5006;
    private final int width;
    private final int height;
    private final int length;
    private final int dataVersion;
    private final String fingerprint;
    private final String[] palette;
    private final int[] blocks;
    private final Map<Integer, CompoundBinaryTag> blockEntities = new HashMap<>();

    private SpongeSchematic(CompoundBinaryTag root, byte[] file) throws IOException {
        int version = root.getInt("Version");
        if (version != 2 && version != 3) throw new IOException("Unsupported Sponge schematic version: " + version);
        width = Short.toUnsignedInt(root.getShort("Width"));
        height = Short.toUnsignedInt(root.getShort("Height"));
        length = Short.toUnsignedInt(root.getShort("Length"));
        long volume = (long) width * height * length;
        if (width < 1 || length < 1 || height < 1 || volume > 8_000_000) throw new IOException("Invalid arena dimensions");
        if (!root.getList("Entities").isEmpty()) throw new IOException("Schematic entities are unsupported");
        dataVersion = root.getInt("DataVersion");
        CompoundBinaryTag blockRoot = version == 3 ? root.getCompound("Blocks") : root;
        CompoundBinaryTag encodedPalette = blockRoot.getCompound("Palette");
        if (encodedPalette.isEmpty()) throw new IOException("Missing arena block palette");
        palette = new String[encodedPalette.size()];
        for (Map.Entry<String, ? extends BinaryTag> entry : encodedPalette) {
            int id = encodedPalette.getInt(entry.getKey(), -1);
            if (id < 0 || id >= palette.length || palette[id] != null) throw new IOException("Invalid arena palette index");
            String state = entry.getKey();
            if (state.startsWith("minecraft:command_block") || state.startsWith("minecraft:chain_command_block") || state.startsWith("minecraft:repeating_command_block")) throw new IOException("Command blocks are unsupported");
            palette[id] = state;
        }
        blocks = decode(blockRoot.getByteArray(version == 3 ? "Data" : "BlockData"), (int) volume, palette.length);
        for (BinaryTag tag : blockRoot.getList("BlockEntities", BinaryTagTypes.COMPOUND)) {
            CompoundBinaryTag entity = (CompoundBinaryTag) tag;
            int[] pos = entity.getIntArray("Pos");
            if (pos.length != 3 || !contains(pos[0], pos[1], pos[2])) throw new IOException("Invalid arena block entity position");
            String id = entity.getString("Id");
            if (id.isBlank()) throw new IOException("Missing arena block entity type");
            CompoundBinaryTag data = version == 3 ? entity.getCompound("Data") : entity.remove("Pos").remove("Id");
            if (blockEntities.put(offset(pos[0], pos[1], pos[2]), data.putString("id", id)) != null) throw new IOException("Duplicate block entity position");
        }
        try { fingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file)); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    public static SpongeSchematic read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing arena/village.schem");
        byte[] bytes = input.readNBytes(32_000_001);
        if (bytes.length > 32_000_000) throw new IOException("Schematic file exceeds size limit");
        CompoundBinaryTag root = BinaryTagIO.reader(32_000_000).read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP);
        if (root.contains("Schematic", BinaryTagTypes.COMPOUND)) root = root.getCompound("Schematic");
        return new SpongeSchematic(root, bytes);
    }

    public int width() { return width; }
    public int height() { return height; }
    public int length() { return length; }
    public String fingerprint() { return fingerprint; }
    public int blockEntityCount() { return blockEntities.size(); }

    public String block(int x, int y, int z) { return palette[blocks[offset(x, y, z)]]; }

    public List<Part> parts() throws IOException {
        List<Part> parts = new ArrayList<>();
        ListBinaryTag.Builder<CompoundBinaryTag> states = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);
        for (String state : palette) states.add(blockState(state));
        ListBinaryTag stateList = states.build();
        for (int z = 0; z < length; z += 16) for (int x = 0; x < width; x += 16) {
            int partWidth = Math.min(16, width - x);
            int partLength = Math.min(16, length - z);
            ListBinaryTag.Builder<CompoundBinaryTag> entries = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);
            for (int y = 0; y < height; y++) for (int dz = 0; dz < partLength; dz++) for (int dx = 0; dx < partWidth; dx++) {
                int offset = offset(x + dx, y, z + dz);
                CompoundBinaryTag.Builder entry = CompoundBinaryTag.builder().putInt("state", blocks[offset]).put("pos", ints(dx, y, dz));
                CompoundBinaryTag entity = blockEntities.get(offset);
                if (entity != null) entry.put("nbt", entity);
                entries.add(entry.build());
            }
            CompoundBinaryTag structure = CompoundBinaryTag.builder().putInt("DataVersion", dataVersion)
                    .put("size", ints(partWidth, height, partLength)).put("palette", stateList)
                    .put("blocks", entries.build()).put("entities", ListBinaryTag.empty()).build();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            BinaryTagIO.writer().write(structure, output, BinaryTagIO.Compression.GZIP);
            parts.add(new Part(x, z, output.toByteArray()));
        }
        return List.copyOf(parts);
    }

    public List<EntityPart> blockEntityParts() throws IOException {
        List<EntityPart> result = new ArrayList<>();
        for (Map.Entry<Integer, CompoundBinaryTag> entry : blockEntities.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            int index = entry.getKey();
            int x = index % width;
            int z = (index / width) % length;
            int y = index / (width * length);
            CompoundBinaryTag block = CompoundBinaryTag.builder().putInt("state", 0).put("pos", ints(0, 0, 0)).put("nbt", entry.getValue()).build();
            ListBinaryTag paletteList = ListBinaryTag.builder(BinaryTagTypes.COMPOUND).add(blockState(palette[blocks[index]])).build();
            ListBinaryTag blockList = ListBinaryTag.builder(BinaryTagTypes.COMPOUND).add(block).build();
            CompoundBinaryTag structure = CompoundBinaryTag.builder().putInt("DataVersion", dataVersion)
                    .put("size", ints(1, 1, 1)).put("palette", paletteList).put("blocks", blockList)
                    .put("entities", ListBinaryTag.empty()).build();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            BinaryTagIO.writer().write(structure, output, BinaryTagIO.Compression.GZIP);
            result.add(new EntityPart(x, y, z, output.toByteArray()));
        }
        return List.copyOf(result);
    }

    public record EntityPart(int x, int y, int z, byte[] nbt) {}
    private CompoundBinaryTag blockState(String state) throws IOException {
        int bracket = state.indexOf('[');
        String name = bracket < 0 ? state : state.substring(0, bracket);
        boolean lowercase = dataVersion >= LOWERCASE_BLOCK_STATES_VERSION;
        CompoundBinaryTag.Builder result = CompoundBinaryTag.builder().putString(lowercase ? "id" : "Name", name);
        if (bracket >= 0) {
            if (!state.endsWith("]")) throw new IOException("Invalid block state: " + state);
            CompoundBinaryTag.Builder properties = CompoundBinaryTag.builder();
            for (String property : state.substring(bracket + 1, state.length() - 1).split(",")) {
                String[] pair = property.split("=", 2);
                if (pair.length != 2) throw new IOException("Invalid block property: " + state);
                properties.putString(pair[0], pair[1]);
            }
            result.put(lowercase ? "properties" : "Properties", properties.build());
        }
        return result.build();
    }

    private boolean contains(int x, int y, int z) { return x >= 0 && x < width && y >= 0 && y < height && z >= 0 && z < length; }
    private int offset(int x, int y, int z) { return (y * length + z) * width + x; }
    private static ListBinaryTag ints(int... values) {
        ListBinaryTag.Builder<IntBinaryTag> list = ListBinaryTag.builder(BinaryTagTypes.INT);
        for (int value : values) list.add(IntBinaryTag.intBinaryTag(value));
        return list.build();
    }

    private static int[] decode(byte[] bytes, int count, int paletteSize) throws IOException {
        int[] result = new int[count];
        int cursor = 0;
        for (int index = 0; index < count; index++) {
            int value = 0;
            int shift = 0;
            int next;
            do {
                if (cursor >= bytes.length || shift >= 35) throw new IOException("Truncated or invalid arena block data");
                next = bytes[cursor++] & 255;
                value |= (next & 127) << shift;
                shift += 7;
            } while ((next & 128) != 0);
            if (value < 0 || value >= paletteSize) throw new IOException("Unknown arena palette entry");
            result[index] = value;
        }
        if (cursor != bytes.length) throw new IOException("Unexpected trailing arena block data");
        return result;
    }

    public record Part(int x, int z, byte[] nbt) {}
}
