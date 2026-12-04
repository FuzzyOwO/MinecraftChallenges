package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class LegacyBlockRecipes implements Listener {
    private final Predicate<Player> playing;
    private final Set<NamespacedKey> keys = new HashSet<>();
    private Book active = Book.EMPTY;

    public LegacyBlockRecipes(Predicate<Player> playing) {this.playing = playing;}

    public record Book(List<Conversion> conversions, List<Crafting> shaped, ItemFactory items) {
        public static final Book EMPTY = new Book(List.of(), List.of(), (id, metadata) -> null);

        ItemStack item(String id) {return items.create(id, LegacyItemMetadata.parse(null));}

        Book scoped(String namespace) {
            if (namespace.equals("katzegames")) return this;
            var scopedConversions = conversions.stream().map(entry -> new Conversion(LegacyCustomItems.scopedId(namespace, entry.block()),
                    LegacyCustomItems.scopedId(namespace, entry.component()), entry.units(), entry.compress())).toList();
            var scopedRecipes = shaped.stream().map(entry -> {
                var ingredients = new LinkedHashMap<Character, Ingredient>();
                entry.ingredients().forEach((symbol, ingredient) -> ingredients.put(symbol, new Ingredient(ingredient.material(),
                        LegacyCustomItems.scopedId(namespace, ingredient.customId()))));
                return new Crafting(LegacyCustomItems.scopedId(namespace, entry.result()), entry.amount(), entry.metadata(), entry.rows(), Map.copyOf(ingredients));
            }).toList();
            return new Book(scopedConversions, scopedRecipes, (id, metadata) -> items.create(id.substring(namespace.length() + 1), metadata));
        }

        public static Book combine(Map<String, Book> books) {
            var conversions = books.values().stream().flatMap(book -> book.conversions().stream()).toList();
            var shaped = books.values().stream().flatMap(book -> book.shaped().stream()).toList();
            return new Book(conversions, shaped, (id, metadata) -> books.get(id.substring(0, id.indexOf('/'))).items().create(id, metadata));
        }
    }

    public record Conversion(String block, String component, int units, boolean compress) {}

    @FunctionalInterface
    interface ItemFactory {
        ItemStack create(String id, LegacyItemMetadata metadata);
    }

    record Crafting(String result, int amount, LegacyItemMetadata metadata, List<String> rows, Map<Character, Ingredient> ingredients) {}

    record Ingredient(Material material, String customId) {
        boolean matches(ItemStack stack) {
            return stack.getType() == material && customId.equals(LegacyItemEffects.itemId(stack));
        }
    }

    static Book read(LegacyPackSource.Table source, LegacyCustomItems items, ItemFactory factory) throws IOException {
        byte[] unpack = source.asset("config/recipes/add_shapeless.txt");
        Map<String, Conversion> conversions = new LinkedHashMap<>();
        List<String> unpackRows = unpack == null ? List.of() : LegacyLuckyBlockParser.decodeLines(unpack);
        for (String row : unpackRows) {
            String[] fields = row.strip().split("_____", -1);
            if (fields.length != 7 || !simpleItem(fields, 2) || !simpleItem(fields, 5)) continue;
            LegacyCustomItems.Definition component = recipeItem(items, fields[0].strip());
            LegacyCustomItems.Definition block = recipeItem(items, fields[4].strip());
            if (component == null || component.placeable() || block == null || !block.placeable()) continue;
            try {
                int units = Integer.parseInt(fields[1]);
                if (units > 1 && units <= 64) conversions.putIfAbsent(block.id(), new Conversion(block.id(), component.id(), units, false));
            } catch (NumberFormatException ignored) {
                // This row is outside the supported block-conversion subset.
            }
        }
        Set<Crafting> shaped = new LinkedHashSet<>();
        byte[] recipes = source.asset("config/recipes/add_shaped.txt");
        if (recipes != null) {
            for (String row : LegacyLuckyBlockParser.decodeLines(recipes)) {
                try {
                    Crafting recipe = parseShaped(row, items);
                    if (recipe == null) continue;
                    Conversion entry = conversions.get(recipe.result());
                    if (isCompression(recipe, entry)) {
                        conversions.put(entry.block(), new Conversion(entry.block(), entry.component(), entry.units(), true));
                    } else {
                        shaped.add(recipe);
                    }
                } catch (IllegalArgumentException ignored) {
                    // Skip unsupported rows without discarding the archive's other recipes.
                }
            }
        }
        return new Book(List.copyOf(conversions.values()), List.copyOf(shaped), factory);
    }

    private static boolean isCompression(Crafting recipe, Conversion entry) {
        if (entry == null || entry.units() != 9 || recipe.amount() != 1 || recipe.ingredients().size() != 1
                || !recipe.metadata().equals(LegacyItemMetadata.parse(null))) return false;
        var ingredient = recipe.ingredients().entrySet().iterator().next();
        String row = ingredient.getKey().toString().repeat(3);
        return entry.component().equals(ingredient.getValue().customId()) && recipe.rows().equals(List.of(row, row, row));
    }

    private static Crafting parseShaped(String row, LegacyCustomItems items) {
        String[] fields = row.split("_____", -1);
        if (fields.length < 9 || (fields.length - 5) % 4 != 0 || !fields[2].strip().equals("0")) return null;
        var result = recipeItem(items, fields[0].strip());
        if (result == null) return null;
        int amount = Integer.parseInt(fields[1].strip());
        if (amount < 1 || amount > 64) return null;
        List<String> rows = trimShape(fields[4]);
        if (rows.isEmpty()) return null;
        Map<Character, Ingredient> ingredients = new LinkedHashMap<>();
        for (int i = 5; i < fields.length; i += 4) {
            String symbol = fields[i].strip();
            if (symbol.length() != 1 || !fields[i + 3].strip().equals("{}")) return null;
            String id = fields[i + 1].strip();
            String damage = fields[i + 2].strip();
            var custom = recipeItem(items, id);
            if (custom == null && id.contains(":") && !id.startsWith("minecraft:")) return null;
            if (custom != null && !damage.equals("0") && !damage.equals("-1")) return null;
            Material material = custom == null ? recipeMaterial(id, damage.equals("0") || damage.equals("-1") ? null : damage)
                    : custom.material();
            if (ingredients.putIfAbsent(symbol.charAt(0), new Ingredient(material, custom == null ? "" : custom.id())) != null) return null;
        }
        Set<Character> used = new HashSet<>();
        for (String line : rows) for (char symbol : line.toCharArray()) if (symbol != ' ') used.add(symbol);
        if (!used.equals(ingredients.keySet())) return null;
        return new Crafting(result.id(), amount, LegacyItemMetadata.parse(fields[3].strip()), rows, Map.copyOf(ingredients));
    }

    private static LegacyCustomItems.Definition recipeItem(LegacyCustomItems items, String id) {
        if (id.contains(":")) return items.get(id);
        String canonical = LegacyCustomItems.canonical(id);
        return canonical == null ? null : items.declared(canonical);
    }

    private static Material recipeMaterial(String id, String damage) {
        try {
            return OverpoweredLuckyDrops.material(id, damage);
        } catch (IllegalArgumentException invalidId) {
            if (damage != null) throw invalidId;
            String name = id.replaceFirst("^minecraft:", "");
            Material match = null;
            for (int i = 0; i + 1 < name.length(); i++) {
                String swapped = name.substring(0, i) + name.charAt(i + 1) + name.charAt(i) + name.substring(i + 2);
                Material candidate = Material.matchMaterial(swapped);
                if (candidate == null || candidate.isLegacy() || candidate == Material.AIR
                        || candidate == Material.CAVE_AIR || candidate == Material.VOID_AIR) continue;
                if (match != null && candidate != match) throw invalidId;
                match = candidate;
            }
            if (match == null) throw invalidId;
            return match;
        }
    }

    private static List<String> trimShape(String shape) {
        String[] rows = shape.split(",", -1);
        int count = rows.length;
        if (rows[count - 1].isEmpty()) count--;
        if (count == 0 || count > 3) return List.of();
        int left = 3, right = 0;
        int top = count, bottom = 0;
        for (int y = 0; y < count; y++) {
            String row = rows[y];
            if (row.length() > 3) return List.of();
            rows[y] = row + " ".repeat(3 - row.length());
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) == ' ') continue;
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                top = Math.min(top, y);
                bottom = y + 1;
            }
        }
        if (top >= bottom) return List.of();
        var trimmed = new ArrayList<String>(bottom - top);
        for (int y = top; y < bottom; y++) trimmed.add(rows[y].substring(left, right));
        return List.copyOf(trimmed);
    }

    private static boolean simpleItem(String[] fields, int index) {
        return fields[index].equals("0") && fields[index + 1].equals("{}");
    }

    public void install(Book book) {
        if (active == book) return;
        List<Recipe> recipes = new ArrayList<>();
        for (int index = 0; index < book.conversions().size(); index++) {
            Conversion entry = book.conversions().get(index);
            ItemStack component = book.item(entry.component());
            ItemStack block = book.item(entry.block());
            ItemStack unpacked = component.clone();
            unpacked.setAmount(entry.units());
            var unpackKey = new NamespacedKey("katzegames", "luckyjump/legacy_unpack/" + index);
            recipes.add(new ShapelessRecipe(unpackKey, unpacked).addIngredient(choice(entry.block(), block)));
            if (entry.compress()) {
                var compressKey = new NamespacedKey("katzegames", "luckyjump/legacy_compress/" + index);
                recipes.add(new ShapedRecipe(compressKey, block).shape("mmm", "mmm", "mmm")
                        .setIngredient('m', choice(entry.component(), component)));
            }
        }
        for (int index = 0; index < book.shaped().size(); index++) {
            Crafting entry = book.shaped().get(index);
            ItemStack result = book.items().create(entry.result(), entry.metadata());
            if (entry.amount() > result.getMaxStackSize()) continue;
            result.setAmount(entry.amount());
            var key = new NamespacedKey("katzegames", "luckyjump/legacy_shaped/" + index);
            var recipe = new ShapedRecipe(key, result).shape(entry.rows().toArray(String[]::new));
            entry.ingredients().forEach((symbol, ingredient) -> {
                ItemStack example = ingredient.customId().isEmpty() ? new ItemStack(ingredient.material()) : book.item(ingredient.customId());
                recipe.setIngredient(symbol, RecipeChoice.predicateChoice(ingredient::matches, example));
            });
            recipes.add(recipe);
        }
        if (!keys.isEmpty()) {
            Bukkit.getServer().removeRecipes(keys);
            keys.clear();
        }
        if (!recipes.isEmpty() && Bukkit.getServer().addRecipes(recipes)) {
            for (Recipe recipe : recipes) keys.add(((Keyed) recipe).getKey());
        }
        active = book;
    }

    private static RecipeChoice choice(String id, ItemStack sample) {
        return RecipeChoice.predicateChoice(new Ingredient(sample.getType(), id)::matches, sample);
    }

    public void clear() {install(Book.EMPTY);}

    private boolean own(Recipe recipe) {return recipe instanceof Keyed keyed && keys.contains(keyed.getKey());}

    private boolean allowed(org.bukkit.entity.HumanEntity user) {return user instanceof Player player && playing.test(player);}

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void craftAutomatically(CrafterCraftEvent event) {
        if (own(event.getRecipe())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void prepare(PrepareItemCraftEvent event) {
        if (own(event.getRecipe())) {
            if (!allowed(event.getView().getPlayer())) event.getInventory().setResult(null);
            return;
        }
        ItemStack[] matrix = event.getInventory().getMatrix();
        if (!containsLegacyItem(matrix)) return;
        ItemStack replacement = allowed(event.getView().getPlayer()) && event.getRecipe() != null ? unpackCarrier(matrix) : null;
        event.getInventory().setResult(replacement);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (own(event.getRecipe())) {
            if (!allowed(event.getWhoClicked())) event.setCancelled(true);
            return;
        }
        ItemStack[] matrix = event.getInventory().getMatrix();
        if (!containsLegacyItem(matrix)) return;
        ItemStack replacement = allowed(event.getWhoClicked()) ? unpackCarrier(matrix) : null;
        if (replacement == null) event.setCancelled(true);
        else event.setCurrentItem(replacement);
    }

    private static boolean containsLegacyItem(ItemStack[] matrix) {
        for (ItemStack item : matrix) if (!LegacyItemEffects.itemId(item).isEmpty()) return true;
        return false;
    }

    private ItemStack unpackCarrier(ItemStack[] matrix) {
        ItemStack block = null;
        for (ItemStack item : matrix) {
            if (item == null || item.isEmpty()) continue;
            if (block != null || !BlockMutationTracker.isCustomItem(item)) return null;
            block = item;
        }
        if (block == null) return null;
        String id = LegacyItemEffects.itemId(block);
        for (Conversion entry : active.conversions()) {
            if (!entry.block().equals(id)) continue;
            ItemStack result = active.item(entry.component());
            result.setAmount(entry.units());
            return result;
        }
        return null;
    }
}
