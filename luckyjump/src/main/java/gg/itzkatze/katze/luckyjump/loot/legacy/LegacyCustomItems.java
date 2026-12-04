package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class LegacyCustomItems {

    private static final String ROOT = "config/item_additions/";
    private static final Map<String, Material> SHELLS = Map.ofEntries(
            Map.entry("axes", Material.NETHERITE_AXE), Map.entry("boots", Material.NETHERITE_BOOTS),
            Map.entry("bows", Material.BOW), Map.entry("chestplates", Material.NETHERITE_CHESTPLATE),
            Map.entry("foods", Material.BREAD), Map.entry("generic_items", Material.PAPER),
            Map.entry("helmets", Material.NETHERITE_HELMET), Map.entry("hoes", Material.NETHERITE_HOE),
            Map.entry("leggings", Material.NETHERITE_LEGGINGS), Map.entry("multitools", Material.NETHERITE_PICKAXE),
            Map.entry("pickaxes", Material.NETHERITE_PICKAXE), Map.entry("shovels", Material.NETHERITE_SHOVEL),
            Map.entry("swords", Material.NETHERITE_SWORD), Map.entry("thrown", Material.SNOWBALL));

    private final Map<String, Definition> definitions;
    private final String fingerprint;
    private final String namespace;

    private LegacyCustomItems(Map<String, Definition> definitions, String fingerprint, String namespace) {
        this.definitions = Map.copyOf(definitions);
        this.fingerprint = fingerprint;
        this.namespace = namespace;
    }

    static LegacyCustomItems read(LegacyPackSource.Table source, Set<String> models) throws IOException {
        return read(source, new LegacyBlockResourcePacks.Models(models, Set.of()));
    }

    static LegacyCustomItems read(LegacyPackSource.Table source, LegacyBlockResourcePacks.Models models) throws IOException {
        Map<String, Definition> definitions = new LinkedHashMap<>();
        MessageDigest digest;
        try {digest = MessageDigest.getInstance("SHA-256");}
        catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
        byte[] materials = source.asset(ROOT + "materials.txt");
        var profiles = LegacyArmor.profiles(materials);
        boolean found = false;
        for (String type : SHELLS.keySet().stream().sorted().toList()) {
            found |= read(source, ROOT + type + ".txt", SHELLS.get(type), models, profiles, definitions, digest);
        }
        found |= read(source, "config/block_additions/generic.txt", Material.STONE, models, profiles, definitions, digest);
        found |= read(source, "config/block_additions/crafting_tables.txt", Material.CRAFTING_TABLE, models, profiles, definitions, digest);
        found |= read(source, "config/block_additions/furnaces.txt", Material.FURNACE, models, profiles, definitions, digest);
        if (materials != null && definitions.values().stream().anyMatch(definition -> definition.armor() != null && definition.armor().profile() != null)) {
            digest.update((ROOT + "materials.txt").getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(materials);
        }
        return new LegacyCustomItems(definitions, found ? HexFormat.of().formatHex(digest.digest()) : "", models.namespace());
    }

    private static boolean read(LegacyPackSource.Table source, String file, Material shell, LegacyBlockResourcePacks.Models models,
                                Map<String, LegacyArmor.Profile> profiles, Map<String, Definition> definitions, MessageDigest digest) throws IOException {
        byte[] bytes = source.asset(file);
        if (bytes == null || bytes.length == 0) return false;
        digest.update(file.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        digest.update(bytes);
        List<String> lines = LegacyLuckyBlockParser.decodeLines(bytes);
        var armorPiece = LegacyArmor.piece(file);
        for (String row : lines) {
            String[] fields = row.strip().split("_____", -1);
            if (fields.length < 2) continue;
            String id = canonical(fields[0].strip());
            if (id == null || fields[1].isBlank()) continue;
            String path = id.substring("lootplusplus:".length());
            Material material = shell;
            if (file.endsWith("/multitools.txt") && fields.length > 2) {
                material = switch (fields[2].strip().toLowerCase(Locale.ROOT)) {
                    case "sword" -> Material.NETHERITE_SWORD;
                    case "axe" -> Material.NETHERITE_AXE;
                    case "hoe" -> Material.NETHERITE_HOE;
                    case "spade", "shovel" -> Material.NETHERITE_SHOVEL;
                    default -> shell;
                };
            }
            if (shell == Material.PAPER && path.endsWith("_orb")) material = Material.AMETHYST_SHARD;
            if (shell == Material.PAPER && path.endsWith("_material")) material = Material.NETHERITE_INGOT;
            if (shell == Material.STONE && softRock(fields)) material = Material.SANDSTONE;
            NamespacedKey key = new NamespacedKey(models.namespace(), "legacy/" + path);
            NamespacedKey model = models.item().contains(path) ? key : null;
            LegacyArmor armor = armorPiece == null ? null : LegacyArmor.parse(armorPiece, fields, profiles, models.equipment().contains(path) ? key : null);
            if (armor != null) material = armor.carrier();
            Food food = material == Material.BREAD ? food(fields) : null;
            definitions.putIfAbsent(id, new Definition(id, fields[1].strip(), material, model, food, armor,
                    model != null && models.transparentBlocks().contains(path), models.namespace()));
        }
        return true;
    }

    private static boolean softRock(String[] fields) {
        if (fields.length < 8 || !fields[2].equals("rock") || !fields[7].equals("pickaxe")) return false;
        try {return Float.parseFloat(fields[5]) <= 1.0f;}
        catch (NumberFormatException exception) {return false;}
    }

    static String canonical(String id) {
        String name = normalizeNamespace(id.strip().toLowerCase(Locale.ROOT)).replaceAll("\\s+", "_");
        if (!name.contains(":")) name = "lootplusplus:" + name;
        return name.matches("lootplusplus:[a-z0-9_][a-z0-9_.-]*") ? name : null;
    }

    static String normalizeNamespace(String id) {
        int colon = id.indexOf(':');
        if (colon < 0) return id;
        String namespace = id.substring(0, colon);
        return oneEditApart(namespace, "lootplusplus") ? "lootplusplus" + id.substring(colon) : id;
    }

    Definition declared(String id) {return definitions.get(id);}

    Definition get(String id) {
        if (id == null || !id.contains(":")) return null;
        String canonical = canonical(id);
        if (canonical == null) return null;
        Definition exact = definitions.get(canonical);
        if (exact != null) return exact;
        Definition translated = definitions.get(canonical.replaceAll("(?<=[.:_])stein(?=[._]|$)", "stone"));
        if (translated != null) return translated;
        Definition match = null;
        for (var entry : definitions.entrySet()) {
            if (!oneEditApart(canonical, entry.getKey())) continue;
            if (match != null) return null;
            match = entry.getValue();
        }
        if (match != null) return match;
        int prefix = canonical.lastIndexOf('.');
        if (prefix < 0) return null;
        String suffix = canonical.substring(prefix);
        for (var entry : definitions.entrySet()) {
            if (!entry.getKey().endsWith(suffix)) continue;
            if (match != null) return null;
            match = entry.getValue();
        }
        return match;
    }

    static boolean oneEditApart(String left, String right) {
        if (left.length() > right.length()) return oneEditApart(right, left);
        if (right.length() - left.length() > 1) return false;
        int i = 0;
        while (i < left.length() && left.charAt(i) == right.charAt(i)) i++;
        if (left.length() != right.length()) return left.substring(i).equals(right.substring(i + 1));
        if (i == left.length()) return false;
        if (left.substring(i + 1).equals(right.substring(i + 1))) return true;
        return i + 1 < left.length() && left.charAt(i) == right.charAt(i + 1)
                && left.charAt(i + 1) == right.charAt(i) && left.substring(i + 2).equals(right.substring(i + 2));
    }

    String fingerprint() {return fingerprint;}
    String namespace() {return namespace;}

    Set<String> paths() {
        return definitions.keySet().stream().map(id -> id.substring("lootplusplus:".length())).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static Food food(String[] fields) {
        if (fields.length < 5) return null;
        try {
            int nutrition = Integer.parseInt(fields[3]);
            float saturation = Float.parseFloat(fields[4]);
            if (nutrition < 0 || !Float.isFinite(saturation) || saturation < 0) return null;
            return new Food(nutrition, saturation);
        } catch (NumberFormatException exception) {return null;}
    }

    static String scopedId(String namespace, String id) {return namespace.equals("katzegames") || id.isEmpty() ? id : namespace + "/" + id;}

    record Definition(String id, String name, Material material, NamespacedKey model, Food food, LegacyArmor armor, boolean transparentBlock,
                      String namespace) {
        String identity() {return scopedId(namespace, id);}
        boolean placeable() {
            return material == Material.STONE || material == Material.SANDSTONE
                    || material == Material.CRAFTING_TABLE || material == Material.FURNACE;
        }

        void decorate(ItemMeta meta) {
            if (model != null) meta.setItemModel(model);
            if (food != null) {
                var component = meta.getFood();
                component.setNutrition(food.nutrition());
                component.setSaturation(food.saturation());
                component.setCanAlwaysEat(true);
                meta.setFood(component);
            }
        }
    }

    private record Food(int nutrition, float saturation) {}
}
