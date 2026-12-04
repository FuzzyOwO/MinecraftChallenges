package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

final class LegacyStructures {

    private static final String BASE_MOD = "legacy-base/lucky-block-forge-1.8.9-2.0.jar";
    private static final String BASE_CONFIG = "mod/lucky/default_config.zip";
    private static final String BASE_WELL = "structures/other/wishing_well.schematic";
    private static final String BASE_FINGERPRINT = BASE_MOD + "!/" + BASE_CONFIG + "!/";
    private static final int MAX_BASE_ASSET_BYTES = 2 * 1024 * 1024;
    private static final String STRUCTURE_FILE = "[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*\\.(?:schematic|luckystruct)";

    private final LegacyPackSource.Table source;
    private final Map<String, byte[]> assets = new TreeMap<>();
    private final Map<String, Structure> structures = new HashMap<>();
    private final Map<String, IllegalArgumentException> failures = new HashMap<>();
    private Map<String, Definition> aliases;
    private Map<String, byte[]> baseAssets;
    private Map<String, Definition> baseAliases;
    private List<String> files;

    LegacyStructures(LegacyPackSource.Table source) {this.source = source;}

    Structure resolve(String id) {
        if (!id.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Unsupported structure ID");
        if (failures.containsKey(id)) throw failures.get(id);
        try {return structures.computeIfAbsent(id, this::compile);} catch (IllegalArgumentException failure) {
            failures.put(id, failure);
            throw failure;
        }
    }

    private Structure compile(String id) {
        try {
            if (aliases == null) aliases = readAliases();
            Definition definition = aliases.getOrDefault(id, new Definition(id + ".schematic", null, 0, null));
            String name = definition.file();
            if (!name.matches(STRUCTURE_FILE)) {
                throw new IllegalArgumentException("Unsupported structure format");
            }
            byte[] bytes = read("structures/" + name);
            if (bytes == null && !name.contains("/")) {
                if (files == null) files = source.names("structures/").stream()
                        .filter(path -> path.startsWith("structures/") && path.substring("structures/".length()).matches(STRUCTURE_FILE)).toList();
                String filename = name;
                var candidates = files.stream().filter(path -> filename.equalsIgnoreCase(path.substring(path.lastIndexOf('/') + 1))).toList();
                if (candidates.isEmpty()) {
                    candidates = files.stream().filter(path -> LegacyCustomItems.oneEditApart(filename.toLowerCase(java.util.Locale.ROOT),
                            path.substring(path.lastIndexOf('/') + 1).toLowerCase(java.util.Locale.ROOT))).toList();
                }
                if (candidates.size() == 1) bytes = read(candidates.getFirst());
            }
            if (bytes == null) {
                Path directory = source.archive().isEmpty() ? source.location() : source.location().getParent();
                if (baseAssets == null) {
                    baseAssets = readBaseAssets(directory);
                    baseAliases = readAliases(baseAssets.get("structures.txt"));
                }
                var supplied = baseAliases.get(id);
                if (supplied == null && id.equals("wishing_well")) supplied = new Definition("other/wishing_well.schematic", null, 2, null);
                if (supplied != null && supplied.file().matches(STRUCTURE_FILE)) {
                    String resource = "structures/" + supplied.file();
                    bytes = baseAssets.get(resource);
                    if (bytes != null) {
                        definition = supplied;
                        remember(BASE_FINGERPRINT + resource, bytes);
                    }
                }
            }
            if (bytes == null) throw new IllegalArgumentException("Missing structure " + id);
            if (definition.file().endsWith(".luckystruct")) return readTextStructure(bytes, definition);
            var structure = readSchematic(bytes);
            int centerX = definition.centerX() == null ? structure.width() / 2 : definition.centerX();
            int centerY = definition.centerY();
            int centerZ = definition.centerZ() == null ? structure.length() / 2 : definition.centerZ();
            Map<Integer, BlockData> palette = new HashMap<>();
            for (int state : structure.states()) {
                if ((state >>> 4) != 0 && !palette.containsKey(state)) palette.put(state, blockData(state));
            }
            List<LegacyDropPlacement.Part> parts = new ArrayList<>();
            for (int index = 0; index < structure.states().length; index++) {
                BlockData block = palette.get(structure.states()[index]);
                if (block == null) continue;
                int x = index % structure.width() - centerX;
                int y = index / (structure.width() * structure.length()) - centerY;
                int z = index / structure.width() % structure.length() - centerZ;
                parts.add(new LegacyDropPlacement.Part(x, y, z, block));
            }
            if (parts.size() > 4096) throw new IllegalArgumentException("Legacy structure exceeds 4096 placed blocks");
            Map<LegacyDropPlacement.Offset, CompoundBinaryTag> tiles = new HashMap<>();
            for (var tile : structure.tiles()) {
                int x = tile.getInt("x", -1), y = tile.getInt("y", -1), z = tile.getInt("z", -1);
                int height = structure.states().length / (structure.width() * structure.length());
                if (x < 0 || x >= structure.width() || y < 0 || y >= height || z < 0 || z >= structure.length()) continue;
                tiles.put(new LegacyDropPlacement.Offset(x - centerX, y - centerY, z - centerZ), tile);
            }
            return new Structure(List.copyOf(parts), Map.copyOf(tiles), Set.of(), structure.hasEntities());
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unreadable structure " + id, exception);
        }
    }

    private static Structure readTextStructure(byte[] bytes, Definition definition) throws IOException {
        Map<String, String> dimensions = new HashMap<>();
        var rows = new ArrayList<List<String>>();
        String section = "";
        for (String line : LegacyLuckyBlockParser.decodeLines(bytes)) {
            String value = line.strip();
            if (value.isEmpty() || value.startsWith("/")) continue;
            if (value.startsWith(">")) {
                section = value.substring(1).strip();
            } else if (section.equals("properties")) {
                dimensions.putAll(LegacyLuckyBlockParser.fields(List.of(value)));
            } else if (section.equals("blocks")) {
                if (rows.size() == 4096) throw new IllegalArgumentException("Legacy structure exceeds 4096 placed blocks");
                var row = LegacyLuckyBlockParser.split(value, ',');
                if (row.size() < 4 || row.size() > 6) throw new IllegalArgumentException("Unsupported legacy text structure row");
                rows.add(row);
            } else throw new IllegalArgumentException("Unsupported legacy text structure section");
        }
        int length = dimension(dimensions, "length"), width = dimension(dimensions, "width"), height = dimension(dimensions, "height");
        int centerX = definition.centerX() == null ? length / 2 : definition.centerX();
        int centerZ = definition.centerZ() == null ? width / 2 : definition.centerZ();
        var parts = new ArrayList<LegacyDropPlacement.Part>();
        var tiles = new HashMap<LegacyDropPlacement.Offset, CompoundBinaryTag>();
        var lucky = new HashSet<LegacyDropPlacement.Offset>();
        for (var row : rows) {
            int x = coordinate(row.get(0), length), y = coordinate(row.get(1), height), z = coordinate(row.get(2), width);
            String id = row.get(3).strip();
            String damage = row.size() >= 5 ? row.get(4).strip() : null;
            var block = OverpoweredLuckyDrops.legacyBlock(id, damage);
            var position = new LegacyDropPlacement.Offset(x - centerX, y - definition.centerY(), z - centerZ);
            parts.add(new LegacyDropPlacement.Part(position, block.data()));
            if (OverpoweredLuckyDrops.isLuckyBlockId(id)) {
                lucky.add(position);
            } else if (row.size() == 6) {
                if (!block.material().name().endsWith("_SIGN")) throw new IllegalArgumentException("Unsupported legacy text structure block data");
                var sign = CompoundBinaryTag.builder().putString("id", "sign");
                LegacyItemMetadata.compound(row.get(5).strip()).forEach(sign::putString);
                tiles.put(position, sign.build());
            }
        }
        if (parts.isEmpty()) throw new IllegalArgumentException("Legacy text structure has no blocks");
        return new Structure(List.copyOf(parts), Map.copyOf(tiles), Set.copyOf(lucky), false);
    }

    private static int dimension(Map<String, String> fields, String axis) {
        int size = Integer.parseInt(fields.getOrDefault(axis, "0"));
        if (size < 1 || size > 64) throw new IllegalArgumentException("Invalid legacy text structure dimensions");
        return size;
    }

    private static int coordinate(String raw, int length) {
        int position = Integer.parseInt(raw.strip());
        if (position < 0 || position >= length) throw new IllegalArgumentException("Legacy text structure block is outside its dimensions");
        return position;
    }

    record Structure(List<LegacyDropPlacement.Part> parts, Map<LegacyDropPlacement.Offset, CompoundBinaryTag> tiles,
                     Set<LegacyDropPlacement.Offset> lucky, boolean hasEntities) {
        Consumer<LuckyDropContext> placement(String rotation, BiFunction<String, String, ItemStack> factory,
                                            BiFunction<String, String, Material> materials, Consumer<String> note) {
            Map<LegacyDropPlacement.Offset, Consumer<BlockState>> initializers = new HashMap<>();
            if (hasEntities) note.accept("Omitted embedded schematic entities");
            if (!lucky.isEmpty()) note.accept("Lucky blocks in a legacy structure roll the active archive");
            tiles.forEach((position, tag) -> {
                String id = tag.getString("id").replaceFirst("^minecraft:", "").toLowerCase(java.util.Locale.ROOT);
                switch (id) {
                    case "sign" -> initializers.put(position, sign(tag));
                    case "chest", "trapchest", "furnace", "dropper", "trap", "hopper", "cauldron", "dispenser" ->
                            initializers.put(position, container(tag, factory, materials, note));
                    default -> note.accept("Omitted schematic block entity data for " + id);
                }
            });
            ToIntFunction<LuckyDropContext> turns;
            if (rotation.equals("#pDirect") || rotation.equals("#pDirection")) {
                turns = context -> Math.floorMod(Math.round(context.player().getLocation().getYaw() / 90f), 4);
            } else {
                var amount = LegacyEntityActions.IntRange.parse(rotation, 0, 3);
                turns = context -> amount.roll(context.random());
            }
            return context -> {
                int turn = turns.applyAsInt(context);
                List<LegacyDropPlacement.Part> actual = parts;
                Map<LegacyDropPlacement.Offset, Consumer<BlockState>> data = initializers;
                if (turn != 0) {
                    actual = parts.stream().map(part -> {
                        var block = part.data().clone();
                        block.rotate(StructureRotation.values()[turn]);
                        return new LegacyDropPlacement.Part(rotate(part.offset(), turn), block);
                    }).toList();
                    data = new HashMap<>();
                    for (var entry : initializers.entrySet()) data.put(rotate(entry.getKey(), turn), entry.getValue());
                }
                Block anchor = LegacyDropPlacement.place(context, actual, null, data);
                if (anchor == null) {
                    throw new IllegalStateException("Legacy structure has no complete placement in its lane");
                }
                for (var position : lucky) context.spawnedLuckyBlock().accept(rotate(position, turn).from(anchor));
            };
        }

        Block withCenter(LuckyDropContext context, BlockData center) {
            var zero = new LegacyDropPlacement.Offset(0, 0, 0);
            List<LegacyDropPlacement.Part> shape = new ArrayList<>();
            for (var part : parts) if (!part.offset().equals(zero)) shape.add(part);
            shape.add(new LegacyDropPlacement.Part(zero, center));
            return LegacyDropPlacement.place(context, shape, null);
        }
    }

    private static LegacyDropPlacement.Offset rotate(LegacyDropPlacement.Offset offset, int turn) {
        return switch (turn) {
            case 1 -> new LegacyDropPlacement.Offset(-offset.z(), offset.y(), offset.x());
            case 2 -> new LegacyDropPlacement.Offset(-offset.x(), offset.y(), -offset.z());
            case 3 -> new LegacyDropPlacement.Offset(offset.z(), offset.y(), -offset.x());
            default -> offset;
        };
    }

    private static Consumer<BlockState> sign(CompoundBinaryTag tag) {
        var lines = new ArrayList<Component>(4);
        for (int line = 1; line <= 4; line++) {
            String raw = tag.getString("Text" + line);
            String value = raw;
            try {
                var json = com.google.gson.JsonParser.parseString(raw);
                if (json.isJsonPrimitive()) value = json.getAsString();
                else if (json.isJsonObject() && json.getAsJsonObject().has("text")) value = json.getAsJsonObject().get("text").getAsString();
            } catch (RuntimeException ignored) {
                // Older signs can also contain plain text.
            }
            lines.add(Component.text(value));
        }
        return state -> {
            if (state instanceof Sign sign) for (int line = 0; line < lines.size(); line++) {
                sign.getSide(org.bukkit.block.sign.Side.FRONT).line(line, lines.get(line));
            }
        };
    }

    private static Consumer<BlockState> container(CompoundBinaryTag tag, BiFunction<String, String, ItemStack> factory,
                                                   BiFunction<String, String, Material> materials, Consumer<String> note) {
        var items = new ArrayList<ContainerItem>();
        for (var entry : tag.getList("Items", BinaryTagTypes.COMPOUND)) {
            var item = (CompoundBinaryTag) entry;
            int slot = item.getByte("Slot", (byte) -1), count = item.getByte("Count");
            String id = item.getString("id", Integer.toString(item.getShort("id")));
            String damage = Short.toString(item.getShort("Damage"));
            if (slot < 0 || count < 1) continue;
            try {
                materials.apply(id, damage);
                var metadata = item.get("tag") instanceof CompoundBinaryTag nested
                        ? LegacyItemMetadata.parse(TagStringIO.tagStringIO().asString(nested)) : LegacyItemMetadata.parse(null);
                items.add(new ContainerItem(slot, id, damage, count, metadata));
            } catch (IOException | IllegalArgumentException exception) {
                note.accept("Omitted unsupported schematic container item " + id);
            }
        }
        return state -> {
            if (!(state instanceof Container container)) return;
            var inventory = container.getSnapshotInventory();
            for (var item : items) {
                if (item.slot() >= inventory.getSize()) continue;
                var stack = factory.apply(item.id(), item.damage());
                var meta = stack.getItemMeta();
                item.metadata().apply(meta, stack.getType(), null, org.bukkit.inventory.EquipmentSlotGroup.ANY);
                stack.setItemMeta(meta);
                stack.setAmount(Math.min(item.count(), stack.getMaxStackSize()));
                inventory.setItem(item.slot(), stack);
            }
        };
    }

    private record ContainerItem(int slot, String id, String damage, int count, LegacyItemMetadata metadata) {}

    private Map<String, Definition> readAliases() throws IOException {
        return readAliases(read("structures.txt"));
    }

    private static Map<String, Definition> readAliases(byte[] manifest) throws IOException {
        Map<String, Definition> result = new HashMap<>();
        if (manifest == null) return result;
        for (String line : LegacyLuckyBlockParser.decodeLines(manifest)) {
            String value = line.strip();
            if (value.isEmpty() || value.startsWith("/")) continue;
            var fields = LegacyLuckyBlockParser.fields(LegacyLuckyBlockParser.split(value, ','));
            if (fields.containsKey("ID") && fields.containsKey("file")) {
                Integer centerX = center(fields.get("centerX")), centerY = center(fields.get("centerY")), centerZ = center(fields.get("centerZ"));
                result.put(fields.get("ID"), new Definition(fields.get("file"), centerX, centerY == null ? 0 : centerY, centerZ));
            }
        }
        return result;
    }

    private static Integer center(String value) throws IOException {
        if (value == null) return null;
        int parsed = Integer.parseInt(value);
        if (parsed < -64 || parsed > 64) throw new IOException("Structure center is outside supported bounds");
        return parsed;
    }

    private byte[] read(String resource) throws IOException {
        byte[] bytes = source.asset(resource);
        if (bytes != null) remember(resource, bytes);
        return bytes;
    }

    private void remember(String resource, byte[] bytes) {
        try {assets.put(resource, MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
    }

    static byte[] readBaseWell(Path directory) throws IOException {
        return readBaseAssets(directory).get(BASE_WELL);
    }

    private static Map<String, byte[]> readBaseAssets(Path directory) throws IOException {
        Path base = directory.resolve(BASE_MOD);
        if (Files.notExists(base)) return Map.of();
        try (ZipFile jar = new ZipFile(base.toFile())) {
            ZipEntry config = jar.getEntry(BASE_CONFIG);
            if (config == null || config.isDirectory()) throw new IOException("The base Lucky Block JAR is missing its default config");
            byte[] compressed;
            try (var input = jar.getInputStream(config)) {compressed = input.readNBytes(MAX_BASE_ASSET_BYTES + 1);}
            if (compressed.length > MAX_BASE_ASSET_BYTES) throw new IOException("Base Lucky Block config exceeds 2 MiB");
            Map<String, byte[]> assets = new HashMap<>();
            try (var zip = new ZipInputStream(new ByteArrayInputStream(compressed))) {
                long remaining = MAX_BASE_ASSET_BYTES;
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                    byte[] data = zip.readNBytes((int) remaining + 1);
                    remaining -= data.length;
                    if (remaining < 0) throw new IOException("Unpacked base Lucky Block config exceeds 2 MiB");
                    if (!entry.isDirectory() && (entry.getName().equals("structures.txt")
                            || entry.getName().startsWith("structures/") && entry.getName().substring("structures/".length()).matches(STRUCTURE_FILE))) {
                        assets.putIfAbsent(entry.getName(), data);
                    }
                }
            }
            return assets;
        }
    }

    void fingerprint(MessageDigest digest) {
        fingerprint(digest, true);
    }

    void fingerprintBeforeDependencySupport(MessageDigest digest) {
        fingerprint(digest, false);
    }

    private void fingerprint(MessageDigest digest, boolean includeBase) {
        assets.forEach((path, hash) -> {
            if (!includeBase && path.startsWith(BASE_FINGERPRINT)) return;
            digest.update((byte) 0);
            digest.update(path.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(hash);
        });
    }

    static Schematic readSchematic(byte[] bytes) throws IOException {
        var root = BinaryTagIO.reader(8_000_000).read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP);
        int width = root.getShort("Width"), height = root.getShort("Height"), length = root.getShort("Length");
        long volume = (long) width * height * length;
        if (width < 1 || height < 1 || length < 1 || Math.max(width, Math.max(height, length)) > 64 || volume > 32768) {
            throw new IOException("Invalid legacy structure dimensions");
        }
        if (!root.getString("Materials").equals("Alpha")) throw new IOException("Legacy structure requires Alpha blocks");
        byte[] ids = root.getByteArray("Blocks"), data = root.getByteArray("Data"), high = root.getByteArray("AddBlocks");
        if (ids.length != volume || data.length != volume || (high.length != 0 && high.length != (volume + 1) / 2)) {
            throw new IOException("Invalid legacy structure block arrays");
        }
        int[] states = new int[ids.length];
        for (int i = 0; i < ids.length; i++) {
            int extra = high.length == 0 ? 0 : (high[i / 2] >>> ((i % 2) * 4)) & 15;
            states[i] = ((extra * 256 + Byte.toUnsignedInt(ids[i])) << 4) | (data[i] & 15);
        }
        List<CompoundBinaryTag> tiles = root.getList("TileEntities", BinaryTagTypes.COMPOUND).stream().map(CompoundBinaryTag.class::cast).toList();
        return new Schematic(width, length, states, tiles, !root.getList("Entities").isEmpty());
    }

    private static BlockData blockData(int state) {
        int id = state >>> 4;
        if (id == 137 || id == 210 || id == 211 || id == 255) throw new IllegalArgumentException("Unsupported unsafe structure block");
        String modern = baseWellBlockData(state);
        if (modern != null) return Bukkit.createBlockData(modern);
        return LegacyVanillaMaterials.block(Integer.toString(id), Integer.toString(state & 15)).data();
    }

    static String baseWellBlockData(int state) {
        return switch (state) {
            case 4 << 4 -> "minecraft:cobblestone";
            case 9 << 4 -> "minecraft:water[level=0]";
            case 20 << 4 -> "minecraft:glass";
            case 42 << 4 -> "minecraft:iron_block";
            case 67 << 4 -> "minecraft:cobblestone_stairs[facing=east]";
            case (67 << 4) | 1 -> "minecraft:cobblestone_stairs[facing=west]";
            case (67 << 4) | 2 -> "minecraft:cobblestone_stairs[facing=south]";
            case (67 << 4) | 3 -> "minecraft:cobblestone_stairs[facing=north]";
            case 72 << 4 -> "minecraft:oak_pressure_plate";
            case 85 << 4 -> "minecraft:oak_fence";
            default -> null;
        };
    }

    record Schematic(int width, int length, int[] states, List<CompoundBinaryTag> tiles, boolean hasEntities) {}

    private record Definition(String file, Integer centerX, int centerY, Integer centerZ) {}

}
