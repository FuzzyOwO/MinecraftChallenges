package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDrop;
import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrops;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

public final class OverpoweredLuckyDrops {

    public static final String FILE = LegacyPackSource.DIRECTORY + "/drops.txt";
    private static final Pattern RANDOM_COUNT = Pattern.compile("#rand=?\\(\\s*(\\d+)\\s*[,-]\\s*(\\d+)\\s*\\)");
    private static final Pattern SIZE = Pattern.compile("\\(\\s*(\\d{1,2})\\s*,\\s*(\\d{1,2})\\s*,\\s*(\\d{1,2})\\s*\\)");
    private static final Set<String> CUSTOM_EQUIPMENT = Set.of("sword", "axe", "pickaxe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots");
    private static final Set<String> ITEM_FIELDS = Set.of("ID", "damage", "amount", "minAmount", "maxAmount", "NBTTag", "posOffset",
            "posOffsetX", "posOffsetY", "posOffsetZ", "posY", "pos", "reinitialize");
    private static final Set<String> BLOCK_FIELDS = Set.of("ID", "size", "damage", "posOffset", "posOffsetY", "posY", "amount", "reinitialize",
            "tileEntity", "NBTTag", "pos", "posOffsetX", "posOffsetZ");
    private static final Map<String, Material> LEGACY_MATERIALS = Map.of(
            "planks", Material.OAK_PLANKS, "log", Material.OAK_LOG, "wool", Material.WHITE_WOOL,
            "ender_eye", Material.ENDER_EYE, "melon_block", Material.MELON, "web", Material.COBWEB, "stonebrick", Material.STONE_BRICKS,
            "17", Material.OAK_LOG, "57", Material.DIAMOND_BLOCK
    );

    private OverpoweredLuckyDrops() {}

    public record Loaded(LuckyDrops drops, String fingerprint, String archive, int skipped, List<String> diagnostics,
                         LegacyItemEffects.Definitions effects, String previousFingerprint, LegacyBlockRecipes.Book blockRecipes,
                         int adapted, Map<UUID, Consumer<LuckyDropContext>> wishes) {}

    public static Loaded load(Path dataDirectory) throws IOException {
        return load(dataDirectory, null);
    }

    public static Loaded load(Path dataDirectory, String archive) throws IOException {
        return load(dataDirectory, archive, Material::isItem, Material::isBlock);
    }

    public static Loaded load(Path dataDirectory, String archive, Function<String, LegacyBlockResourcePacks.Models> models) throws IOException {
        return load(dataDirectory, archive, Material::isItem, Material::isBlock, models);
    }

    static Loaded load(Path dataDirectory, String archive, Predicate<Material> isItem, Predicate<Material> isBlock) throws IOException {
        return load(dataDirectory, archive, isItem, isBlock, name -> LegacyBlockResourcePacks.Models.EMPTY);
    }

    private static Loaded load(Path dataDirectory, String archive, Predicate<Material> isItem, Predicate<Material> isBlock,
                               Function<String, LegacyBlockResourcePacks.Models> models) throws IOException {
        try (var source = LegacyPackSource.read(dataDirectory, archive).openAssets()) {
            return load(source, isItem, isBlock, models);
        }
    }

    private static Loaded load(LegacyPackSource.Table source, Predicate<Material> isItem, Predicate<Material> isBlock,
                               Function<String, LegacyBlockResourcePacks.Models> models) throws IOException {
        var table = LegacyLuckyBlockParser.parseBlockTable(source.content());
        var structures = new LegacyStructures(source);
        var visuals = models.apply(source.archive());
        var customItems = LegacyCustomItems.read(source, visuals);
        var effects = LegacyItemEffects.read(source).scoped(visuals.namespace());
        var blockRecipes = LegacyBlockRecipes.read(source, customItems,
                (id, metadata) -> contextualItem(customItems, id, null, metadata)).scoped(visuals.namespace());
        List<LuckyDrop> drops = new ArrayList<>();
        Map<String, String> diagnostics = new LinkedHashMap<>();
        Map<String, String> adaptations = new LinkedHashMap<>();
        Map<UUID, Consumer<LuckyDropContext>> wishes = new LinkedHashMap<>();
        int adapted = 0;
        table.issues().forEach(issue -> diagnostics.putIfAbsent("Invalid syntax", issue.file() + ":" + issue.line()));
        for (var drop : table.drops()) {
            List<Reward> rewards = new ArrayList<>();
            Set<String> notes = new java.util.LinkedHashSet<>();
            try {
                collect(drop.action(), rewards, isItem, isBlock, structures, customItems, notes::add, wishes);
                double weight = drop.chance() == null ? 1 : drop.chance().doubleValue();
                if (!rewards.isEmpty() && weight > 0 && Double.isFinite(weight)) {
                    Set<LegacyDropPlacement.Offset> footprint = new java.util.LinkedHashSet<>();
                    LegacyEventActions.addStructureFootprint(drop.action(), footprint);
                    drops.add(new ImportedDrop(drop.id(), List.copyOf(rewards), weight, List.copyOf(footprint)));
                    if (!notes.isEmpty()) adapted++;
                    notes.forEach(note -> adaptations.putIfAbsent(note, drop.id()));
                } else {
                    diagnostics.putIfAbsent("Empty outcome or invalid chance", drop.id());
                }
            } catch (IllegalArgumentException exception) {
                diagnostics.putIfAbsent(exception instanceof NumberFormatException ? "Invalid number in action" : exception.getMessage(), drop.id());
            }
        }
        List<String> examples = java.util.stream.Stream.concat(adaptations.entrySet().stream().limit(4), diagnostics.entrySet().stream().limit(12))
                .map(entry -> entry.getValue() + " " + entry.getKey()).toList();
        if (drops.isEmpty()) {
            throw new IOException("No compatible LuckyJump drops in " + (source.archive().isEmpty() ? FILE : source.archive())
                    + (examples.isEmpty() ? "" : " (" + examples.getFirst() + ")"));
        }
        return new Loaded(new LuckyDrops(drops, drop -> ((ImportedDrop) drop).weight()), fingerprint(source.content(), structures, customItems, effects),
                source.archive(), table.drops().size() + table.issues().size() - drops.size(), examples, effects,
                previousFingerprint(source.content(), structures), blockRecipes, adapted, Map.copyOf(wishes));
    }

    private static String previousFingerprint(byte[] source, LegacyStructures structures) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(source);
            structures.fingerprintBeforeDependencySupport(digest);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
    }

    private static String fingerprint(byte[] source, LegacyStructures structures, LegacyCustomItems customItems, LegacyItemEffects.Definitions effects) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(source);
            structures.fingerprint(digest);
            if (!customItems.fingerprint().isEmpty()) {
                digest.update((byte) 0);
                digest.update(HexFormat.of().parseHex(customItems.fingerprint()));
            }
            if (!effects.fingerprint().isEmpty()) {
                digest.update((byte) 0);
                digest.update(HexFormat.of().parseHex(effects.fingerprint()));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void collect(LegacyLuckyBlockParser.Action action, List<Reward> rewards,
                                Predicate<Material> isItem, Predicate<Material> isBlock, LegacyStructures structures,
                                LegacyCustomItems customItems,
                                Consumer<String> compatibilityNote, Map<UUID, Consumer<LuckyDropContext>> wishes) {
        var fields = new LinkedHashMap<>(action.fields());
        String delay = fields.remove("delay");
        long ticks = delay == null ? 0 : Math.round(LegacyEventActions.decimal(delay, 0, 60) * 20);
        List<Reward> outcomes = new ArrayList<>();
        switch (action.type()) {
            case "group" -> {
                if (LegacyWells.matches(action)) {
                    outcomes.add(new EventReward(LegacyWells.compile(action, structures, compatibilityNote,
                            (id, damage) -> contextualItem(customItems, id, damage),
                            (id, damage) -> contextualMaterial(customItems, id, damage),
                            child -> {
                                List<Reward> actions = new ArrayList<>();
                                collect(child, actions, isItem, isBlock, structures, customItems, compatibilityNote, wishes);
                                return context -> actions.forEach(reward -> reward.apply(context));
                            }, wishes, customItems.namespace())));
                } else if (fields.isEmpty()) {
                    IllegalArgumentException pending = null;
                    boolean substantive = false;
                    for (var child : action.children()) {
                        List<Reward> part = new ArrayList<>();
                        try {
                            collect(child, part, isItem, isBlock, structures, customItems, compatibilityNote, wishes);
                            outcomes.addAll(part);
                            substantive |= !part.isEmpty() && !cosmetic(child.type());
                        } catch (IllegalArgumentException exception) {
                            if (!cosmetic(child.type()) && !child.type().equals("item")
                                    && !(child.type().equals("structure") && exception.getMessage() != null
                                    && exception.getMessage().startsWith("Missing structure "))) throw exception;
                            pending = exception;
                            compatibilityNote.accept("Omitted unsupported " + child.type() + " from a legacy group");
                        }
                    }
                    if (pending != null && !substantive) throw pending;
                } else {
                    var count = LegacyEntityActions.IntRange.parse(fields.get("modifier"), 1, action.children().size());
                    List<Reward> choices = new ArrayList<>();
                    IllegalArgumentException rejected = null;
                    for (var child : action.children()) {
                        List<Reward> choice = new ArrayList<>();
                        try {
                            collect(child, choice, isItem, isBlock, structures, customItems, compatibilityNote, wishes);
                            if (!choice.isEmpty()) choices.add(new EventReward(context -> choice.forEach(reward -> reward.apply(context))));
                        } catch (IllegalArgumentException exception) {
                            rejected = exception;
                            compatibilityNote.accept("Omitted unsupported alternative from a random legacy group");
                        }
                    }
                    if (choices.isEmpty() && rejected != null) throw rejected;
                    outcomes.add(new EventReward(context -> {
                        List<Reward> remaining = new ArrayList<>(choices);
                        int picks = Math.min(remaining.size(), count.roll(context.random()));
                        for (int i = 0; i < picks; i++) remaining.remove(context.random().nextInt(remaining.size())).apply(context);
                    }));
                }
            }
            case "item" -> {
                if (!ITEM_FIELDS.containsAll(fields.keySet())) throw new IllegalArgumentException("Unsupported item action fields");
                String id = fields.get("ID");
                var custom = customItems.get(id);
                if (isLuckyBlockId(id)) compatibilityNote.accept("Portable lucky block rolls the active archive");
                else if (luckyEquipment(id) != null) compatibilityNote.accept("Lucky equipment uses a vanilla carrier with imported metadata");
                if ("lootplusplus:loot_chest".equalsIgnoreCase(id)) compatibilityNote.accept("Loot++ chest opens with its modern vanilla loot table");
                if ("potioncore:custom_potion".equalsIgnoreCase(id)) compatibilityNote.accept("PotionCore potion effects use their available vanilla equivalents");
                var items = LegacyVanillaMaterials.variants(fields.get("damage"),
                        damage -> custom == null ? legacyItem(id, damage) : new LegacyVanillaMaterials.Item(custom.material(), null));
                if (!items.values().stream().allMatch(item -> isItem.test(item.material()))) throw new IllegalArgumentException("Expected an item");
                String count = fields.getOrDefault("amount", "1");
                var random = RANDOM_COUNT.matcher(count);
                boolean ranged = random.matches();
                int min = ranged ? Integer.parseInt(random.group(1)) : Integer.parseInt(fields.getOrDefault("minAmount", count));
                int max = ranged ? Integer.parseInt(random.group(2)) : Integer.parseInt(fields.getOrDefault("maxAmount", Integer.toString(min)));
                if (min < 1 || min > max || max > 4096) throw new IllegalArgumentException("Unsupported amount");
                outcomes.add(new ItemReward(items, min, max, LegacyItemMetadata.parse(fields.get("NBTTag")), fallbackName(id, custom), custom,
                        LegacyEntityActions.position(fields), Boolean.parseBoolean(fields.getOrDefault("reinitialize", "false"))));
            }
            case "block", "fill" -> {
                if (!BLOCK_FIELDS.containsAll(fields.keySet())) throw new IllegalArgumentException("Unsupported block action fields");
                var custom = customItems.get(fields.get("ID"));
                boolean lucky = isLuckyBlockId(fields.get("ID"));
                if (lucky) compatibilityNote.accept("Spawned lucky block rolls the active archive");
                var blocks = LegacyVanillaMaterials.variants(fields.get("damage"),
                        damage -> custom == null ? legacyBlock(fields.get("ID"), damage)
                                : new LegacyVanillaMaterials.Block(custom.material(), null));
                if (!blocks.values().stream().allMatch(block -> isBlock.test(block.material()))) throw new IllegalArgumentException("Expected a block");
                var size = SIZE.matcher(fields.getOrDefault("size", "(1,1,1)"));
                if (!size.matches()) throw new IllegalArgumentException("Unsupported fill size");
                int width = Integer.parseInt(size.group(1)), height = Integer.parseInt(size.group(2)), depth = Integer.parseInt(size.group(3));
                if (Math.min(width, Math.min(height, depth)) < 1 || Math.max(width, Math.max(height, depth)) > 64
                        || width * height * depth > 4096) throw new IllegalArgumentException("Unsupported fill size");
                int limit = Math.min(64, 4096 / (width * height * depth));
                var repetitions = LegacyEntityActions.IntRange.parse(fields.getOrDefault("amount", "1"), 1, limit);
                BiConsumer<BlockState, LuckyDropContext> tile = null;
                String payload = fields.getOrDefault("tileEntity", fields.get("NBTTag"));
                if (payload != null && lucky && LegacyItemMetadata.compound(payload).keySet().equals(Set.of("Luck"))) {
                    compatibilityNote.accept("Nested lucky block uses the active archive's drop weights");
                    payload = null;
                }
                if (payload != null) {
                    if (custom != null || width * height * depth != 1) {
                        throw new IllegalArgumentException("Unsupported legacy block entity payload");
                    }
                    tile = LegacyBlockEntityPayload.compile(payload, blocks.values().stream().map(LegacyVanillaMaterials.Block::material).toList(),
                            (id, damage) -> contextualItem(customItems, id, damage),
                            (id, damage) -> contextualMaterial(customItems, id, damage), compatibilityNote);
                }
                outcomes.add(new BlockReward(blocks, width, height, depth, custom, LegacyEntityActions.position(fields), repetitions, tile, lucky));
            }
            default -> outcomes.add(new EventReward(LegacyEventActions.compile(action.type(), fields, isBlock, structures, compatibilityNote,
                    (id, damage) -> contextualItem(customItems, id, damage), (id, damage) -> contextualMaterial(customItems, id, damage), customItems::get)));
        }
        if (ticks == 0) rewards.addAll(outcomes);
        else {
            List<Reward> actions = List.copyOf(outcomes);
            rewards.add(new EventReward(context -> context.timeline().schedule(ticks, () -> actions.forEach(reward -> reward.apply(context)))));
        }
    }

    private static boolean cosmetic(String type) {return Set.of("nothing", "message", "particle", "sound").contains(type);}

    private static String fallbackName(String id, LegacyCustomItems.Definition custom) {
        if (custom != null) return custom.name();
        if (isLuckyBlockId(id)) return "Lucky Block • Right-click to open";
        if ("lootplusplus:loot_chest".equalsIgnoreCase(id)) return "Loot Chest • Right-click to open";
        return id.startsWith("lootplusplus:") ? id.substring("lootplusplus:".length()).replace('_', ' ') : null;
    }

    private static ItemStack contextualItem(LegacyCustomItems customItems, String id, String damage) {
        return contextualItem(customItems, id, damage, LegacyItemMetadata.parse(null));
    }

    private static ItemStack contextualItem(LegacyCustomItems customItems, String id, String damage, LegacyItemMetadata metadata) {
        var custom = customItems.get(id);
        var item = custom == null ? legacyItem(id, damage) : new LegacyVanillaMaterials.Item(custom.material(), null);
        return itemTemplate(item.stack(), metadata, fallbackName(id, custom), custom);
    }

    private static Material contextualMaterial(LegacyCustomItems customItems, String id, String damage) {
        var custom = customItems.get(id);
        return custom == null ? material(id, damage) : custom.material();
    }

    static Material material(String id, String damage) {
        return legacyItem(id, damage).material();
    }

    private static LegacyVanillaMaterials.Item legacyItem(String id, String damage) {
        if (id == null) throw new IllegalArgumentException("Missing item ID");
        id = id.strip().toLowerCase(Locale.ROOT);
        if (isLuckyBlockId(id)) return new LegacyVanillaMaterials.Item(Material.SPONGE, null, LegacyVanillaMaterials.ItemUse.LUCKY_BLOCK);
        if (id.equals("lootplusplus:loot_chest")) return new LegacyVanillaMaterials.Item(Material.CHEST, null, LegacyVanillaMaterials.ItemUse.LOOT_CHEST);
        Material luckyGear = luckyEquipment(id);
        if (luckyGear != null) return new LegacyVanillaMaterials.Item(luckyGear, null);
        if (id.equals("potioncore:custom_potion")) {
            return new LegacyVanillaMaterials.Item("1".equals(damage) ? Material.SPLASH_POTION : Material.POTION, null);
        }
        if (LegacyVanillaMaterials.isVanilla(id) && Bukkit.getServer() != null) return LegacyVanillaMaterials.item(id, damage);
        String name = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        if (damage != null && !damage.equals("0")) return LegacyVanillaMaterials.item(id, damage);
        if (LEGACY_MATERIALS.containsKey(name)) return new LegacyVanillaMaterials.Item(LEGACY_MATERIALS.get(name), null);
        if (name.startsWith("lootplusplus:")) {
            String suffix = name.substring(name.lastIndexOf('_') + 1);
            name = CUSTOM_EQUIPMENT.contains(suffix) && name.contains("_") ? "netherite_" + suffix : switch (suffix) {
                case "apple" -> "enchanted_golden_apple";
                case "block" -> "netherite_block";
                case "bow" -> "bow";
                default -> throw new IllegalArgumentException("Unsupported mod item: " + id);
            };
        }
        Material result = LEGACY_MATERIALS.get(name);
        if (result == null) result = Material.matchMaterial(name);
        if (result == null || result.isLegacy() || result == Material.AIR || result == Material.CAVE_AIR || result == Material.VOID_AIR) {
            throw new IllegalArgumentException("Unknown material: " + id);
        }
        return new LegacyVanillaMaterials.Item(result, null);
    }

    static LegacyVanillaMaterials.Block legacyBlock(String id, String damage) {
        if (isLuckyBlockId(id)) return new LegacyVanillaMaterials.Block(Material.SPONGE, null);
        if (Bukkit.getServer() == null && LEGACY_MATERIALS.containsKey(id) && (damage == null || damage.equals("0"))) {
            return new LegacyVanillaMaterials.Block(LEGACY_MATERIALS.get(id), null);
        }
        return LegacyVanillaMaterials.block(id, damage);
    }

    static boolean isLuckyBlockId(String raw) {
        if (raw == null) return false;
        String id = raw.strip().toLowerCase(Locale.ROOT);
        return id.matches("lucky:(?:[a-z0-9_]+_)?lucky_block(?:_[a-z0-9_]+)?") && luckyEquipment(id) == null;
    }

    private static Material luckyEquipment(String raw) {
        if (raw == null) return null;
        String id = raw.strip().toLowerCase(Locale.ROOT);
        if (!id.matches("lucky:[a-z0-9_]*lucky[a-z0-9_]*")) return null;
        if (id.endsWith("_sword")) return Material.DIAMOND_SWORD;
        if (id.endsWith("_bow")) return Material.BOW;
        if (id.endsWith("_potion")) return Material.SPLASH_POTION;
        return null;
    }

    private sealed interface Reward permits ItemReward, BlockReward, EventReward {
        void apply(LuckyDropContext context);
    }

    private record EventReward(Consumer<LuckyDropContext> event) implements Reward {
        @Override public void apply(LuckyDropContext context) {event.accept(context);}
    }

    private static ItemStack itemTemplate(ItemStack template, LegacyItemMetadata metadata, String name, LegacyCustomItems.Definition custom) {
        return itemTemplate(template, metadata, name, custom, RandomGenerator.getDefault());
    }

    private static ItemStack itemTemplate(ItemStack template, LegacyItemMetadata metadata, String name, LegacyCustomItems.Definition custom,
                                          RandomGenerator random) {
            Material material = template.getType();
            var meta = template.getItemMeta();
            EquipmentSlotGroup slots = switch (material.name().toLowerCase(Locale.ROOT).replaceFirst("^[^_]+_", "")) {
                case "helmet" -> EquipmentSlotGroup.HEAD;
                case "chestplate" -> EquipmentSlotGroup.CHEST;
                case "leggings" -> EquipmentSlotGroup.LEGS;
                case "boots" -> EquipmentSlotGroup.FEET;
                default -> EquipmentSlotGroup.MAINHAND;
            };
            LegacyArmor armor = custom == null ? null : custom.armor();
            if (armor != null) armor.applyStats(meta);
            metadata.apply(meta, material, name, slots, random);
            if (custom != null) custom.decorate(meta);
            template.setItemMeta(meta);
            if (armor != null) armor.applyComponents(template);
            if (custom != null) {
                LegacyItemEffects.mark(template, custom.identity());
                if (custom.placeable()) BlockMutationTracker.markCustomItem(template, custom.transparentBlock());
            }
            return template;
    }

    private record ItemReward(LegacyVanillaMaterials.Variants<LegacyVanillaMaterials.Item> item, int min, int max, LegacyItemMetadata metadata, String name,
                              LegacyCustomItems.Definition custom, LegacyEntityActions.Position position, boolean reroll) implements Reward {

        List<ItemStack> items(RandomGenerator random) {
            List<ItemStack> items = new ArrayList<>();
            int remaining = min == max ? min : random.nextInt(min, max + 1);
            if (reroll && (item.values().size() > 1 || !metadata.randomEnchants().isEmpty() || !metadata.enchantPools().isEmpty())) {
                var counts = new LinkedHashMap<ItemStack, Integer>();
                for (int index = 0; index < remaining; index++) counts.merge(roll(random), 1, Integer::sum);
                counts.forEach((stack, count) -> append(items, stack, count));
            } else {
                append(items, roll(random), remaining);
            }
            return items;
        }

        private ItemStack roll(RandomGenerator random) {
            return itemTemplate(item.roll(random).stack(), metadata, name, custom, random);
        }

        private static void append(List<ItemStack> items, ItemStack template, int remaining) {
            while (remaining > 0) {
                ItemStack stack = template.clone();
                int count = Math.min(remaining, stack.getMaxStackSize());
                stack.setAmount(count);
                items.add(stack);
                remaining -= count;
            }
        }

        @Override public void apply(LuckyDropContext context) {
            var location = position.at(context);
            if (!context.mutations().inSamePlayArea(context.origin().getBlock(), location.getBlock())) return;
            for (ItemStack item : items(context.random())) {
                LegacyText.personalize(item, context.player().getName());
                location.getWorld().dropItemNaturally(location, item);
            }
        }
    }

    private record BlockReward(LegacyVanillaMaterials.Variants<LegacyVanillaMaterials.Block> blocks, int width, int height, int depth,
                               LegacyCustomItems.Definition custom, LegacyEntityActions.Position position,
                               LegacyEntityActions.IntRange repetitions, BiConsumer<BlockState, LuckyDropContext> tile, boolean lucky) implements Reward {
        Material material() {return blocks.first().material();}

        @Override public void apply(LuckyDropContext context) {
            int count = repetitions.roll(context.random());
            for (int index = 0; index < count; index++) place(context, blocks.roll(context.random()));
        }

        private void place(LuckyDropContext context, LegacyVanillaMaterials.Block block) {
            Material material = block.material();
            var data = custom != null && custom.transparentBlock() ? BlockMutationTracker.TRANSPARENT_CARRIER.createBlockData() : block.data();
            var drop = custom == null ? null : itemTemplate(new ItemStack(material), LegacyItemMetadata.parse(null), custom.name(), custom);
            List<LegacyDropPlacement.Part> shape = new ArrayList<>(width * height * depth);
            for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) {
                shape.add(new LegacyDropPlacement.Part(x - width / 2, y, z - depth / 2, data));
            }
            var location = position.at(context);
            if (!context.mutations().inSamePlayArea(context.origin().getBlock(), location.getBlock())) return;
            var target = context.at(location);
            if (tile != null) {
                Map<LegacyDropPlacement.Offset, Consumer<BlockState>> init = Map.of(shape.getFirst().offset(), state -> tile.accept(state, context));
                if (LegacyDropPlacement.place(target, shape, drop, init) == null) {
                    throw new IllegalStateException("Legacy block entity had no safe location in its lane");
                }
                return;
            }
            var anchor = LegacyDropPlacement.place(target, shape, drop);
            if (anchor != null) {
                if (lucky) for (var part : shape) context.spawnedLuckyBlock().accept(part.offset().from(anchor));
                return;
            }
            if (!material.isItem()) throw new IllegalStateException("Legacy block drop has no complete placement in its lane");
            ItemStack reward = drop == null ? new ItemStack(material) : drop;
            if (lucky) LuckyBlockService.markPortable(reward);
            int remaining = shape.size();
            while (remaining > 0) {
                var stack = reward.clone();
                int count = Math.min(remaining, stack.getMaxStackSize());
                stack.setAmount(count);
                location.getWorld().dropItemNaturally(location, stack);
                remaining -= count;
            }
        }
    }

    private record ImportedDrop(String id, List<Reward> rewards, double weight, List<LegacyDropPlacement.Offset> footprint) implements LuckyDrop {
        @Override public void apply(LuckyDropContext context) {
            LuckyDropContext target = context;
            if (!footprint.isEmpty()) {
                var anchor = LegacyDropPlacement.findAnchor(context, footprint);
                if (anchor == null) throw new IllegalStateException("Legacy scripted structure has no complete placement in its lane");
                target = context.at(anchor.getLocation());
            }
            for (Reward reward : rewards) reward.apply(target);
        }

        @Override public List<ItemStack> testItems(RandomGenerator random) {
            if (!rewards.stream().allMatch(ItemReward.class::isInstance)) return List.of();
            return rewards.stream().map(ItemReward.class::cast).flatMap(reward -> reward.items(random).stream()).toList();
        }

        @Override public ItemStack testIcon(RandomGenerator random) {
            if (rewards.getFirst() instanceof BlockReward block && block.material().isItem()) {
                if (block.custom() == null) return new ItemStack(block.material());
                return itemTemplate(new ItemStack(block.material()), LegacyItemMetadata.parse(null), block.custom().name(), block.custom());
            }
            return new ItemStack(Material.SPONGE);
        }
    }
}
