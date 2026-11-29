package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.TitlePart;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Chest;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Locale;
import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

final class LegacyEventActions {

    private static final Map<String, Particle> PARTICLES = Map.of(
            "cloud", Particle.CLOUD, "angryVillager", Particle.ANGRY_VILLAGER, "lava", Particle.LAVA,
            "explode", Particle.POOF, "largeexplode", Particle.EXPLOSION, "flame", Particle.FLAME,
            "smoke", Particle.SMOKE, "heart", Particle.HEART, "happyVillager", Particle.HAPPY_VILLAGER);
    private static final Map<String, String> SOUNDS = Map.of("random.break", "entity.item.break",
            "note.pling", "block.note_block.pling", "ambient.weather.thunder", "entity.lightning_bolt.thunder");
    private static final Pattern CHEST = Pattern.compile("setblock\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(?:minecraft:)?chest\\s+0\\s+replace\\s+\\{Items:\\[(.*)]}");
    private static final Pattern CHEST_ITEM = Pattern.compile("\\{id:([a-z0-9_:]+),Slot:(\\d+),Count:(\\d+)}");

    private LegacyEventActions() {}

    static Consumer<LuckyDropContext> compile(String type, Map<String, String> fields, Predicate<Material> isBlock,
                                             LegacyStructures structures, Consumer<String> compatibilityNote) {
        return compile(type, fields, isBlock, structures, compatibilityNote,
                (id, damage) -> new ItemStack(OverpoweredLuckyDrops.material(id, damage)), OverpoweredLuckyDrops::material, id -> null);
    }

    static Consumer<LuckyDropContext> compile(String type, Map<String, String> fields, Predicate<Material> isBlock,
                                              LegacyStructures structures, Consumer<String> compatibilityNote,
                                              BiFunction<String, String, ItemStack> itemFactory, BiFunction<String, String, Material> itemMaterial,
                                              Function<String, LegacyCustomItems.Definition> customBlock) {
        String id = fields.getOrDefault("ID", "");
        return switch (type) {
            case "nothing" -> {
                requireFields(fields);
                yield context -> {};
            }
            case "message" -> {
                requireFields(fields, "ID");
                yield context -> {
                    var player = context.player();
                    String message = id.replace("#pName", player.getName()).replaceAll("(?i)\\$([0-9a-fk-or])", "§$1");
                    if (player.isOnline() && player.getWorld().equals(context.origin().getWorld())) {
                        player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(message));
                    }
                };
            }
            case "sound" -> {
                requireFields(fields, "ID", "volume", "pitch");
                double volume = decimal(fields.getOrDefault("volume", "1"), 0, Double.MAX_VALUE);
                if (volume > 16) compatibilityNote.accept("Capped legacy sound volume at 16");
                yield sound(id, (float) Math.min(volume, 16),
                        (float) decimal(fields.getOrDefault("pitch", "1"), 0, 4));
            }
            case "particle" -> {
                requireFields(fields, "ID", "size", "particleAmount", "amount", "damage", "pos", "posY", "posOffset", "posOffsetY", "speed", "reinitialize");
                Vector spread = tuple(fields.getOrDefault("size", "(0,0,0)"));
                int count = Math.min(1000, boundedCount(fields.getOrDefault("particleAmount", fields.getOrDefault("amount", "1")), 10_000));
                var position = LegacyEntityActions.position(fields);
                double speed = decimal(fields.getOrDefault("speed", "0"), 0, 16);
                if (id.equals("2002") || id.equals("2007")) {
                    yield context -> {
                        var point = position.at(context);
                        if (context.mutations().inSamePlayArea(context.origin().getBlock(), point.getBlock())) {
                            point.getWorld().spawnParticle(Particle.ENTITY_EFFECT, point, count, spread.x, spread.y, spread.z, speed,
                                    org.bukkit.Color.fromRGB(100, 145, 255));
                        }
                    };
                }
                Particle kind = particleKind(id);
                yield context -> {
                    var point = position.at(context);
                    if (context.mutations().inSamePlayArea(context.origin().getBlock(), point.getBlock())) {
                        point.getWorld().spawnParticle(kind, point, count, spread.x, spread.y, spread.z, speed);
                    }
                };
            }
            case "explosion" -> {
                requireFields(fields, "damage", "radius", "fire", "pos", "posY", "posOffset", "posOffsetY");
                double radius = decimal(fields.getOrDefault("radius", fields.getOrDefault("damage", "4")), 0, 4096);
                boolean fire = Boolean.parseBoolean(fields.getOrDefault("fire", "false"));
                if (radius > 8) compatibilityNote.accept("Capped legacy explosion radius at 8");
                if (fire) compatibilityNote.accept("Legacy explosion fire uses particles inside the lane");
                var position = LegacyEntityActions.position(fields);
                yield context -> {
                    var point = position.at(context);
                    if (!context.mutations().inSamePlayArea(context.origin().getBlock(), point.getBlock())) return;
                    point.getWorld().createExplosion(point, (float) Math.min(radius, 8), false, false);
                    if (fire) point.getWorld().spawnParticle(Particle.FLAME, point, 20, 1, 1, 1, 0.05);
                };
            }
            case "difficulty" -> {
                requireFields(fields, "ID");
                Difficulty difficulty = Difficulty.valueOf(id.toUpperCase(Locale.ROOT));
                yield context -> context.origin().getWorld().setDifficulty(difficulty);
            }
            case "time" -> {
                requireFields(fields, "ID");
                long time = switch (id.toLowerCase(Locale.ROOT)) {
                    case "day" -> 1000L;
                    case "night" -> 13000L;
                    default -> Long.parseLong(id);
                };
                if (time < 0 || time >= 24000) throw new IllegalArgumentException("Legacy time out of range");
                yield context -> context.origin().getWorld().setTime(time);
            }
            case "effect" -> {
                requireFields(fields, "ID", "duration", "amplifier");
                String effect = LegacyItemEffects.vanillaEffectId(id);
                if (effect == null) throw new IllegalArgumentException("Unsupported legacy effect");
                int duration = (int) Math.round(decimal(fields.getOrDefault("duration", "30"), 0.05, 6000) * 20);
                int amplifier = boundedCount(fields.getOrDefault("amplifier", "0"), 255, 0);
                yield context -> {
                    var typeId = org.bukkit.Registry.MOB_EFFECT.get(NamespacedKey.fromString(effect));
                    if (typeId != null && context.player().isOnline() && context.player().getWorld().equals(context.origin().getWorld())) {
                        context.player().addPotionEffect(new org.bukkit.potion.PotionEffect(typeId, duration, amplifier));
                    }
                };
            }
            case "entity" -> LegacyEntityActions.compile(id, fields, itemFactory, itemMaterial, compatibilityNote);
            case "structure" -> {
                requireFields(fields, "ID", "amount", "pos", "posOffset", "posOffsetY", "posY", "reinitialize", "rotation");
                yield repeatAt(fields, structures.resolve(id).placement(fields.getOrDefault("rotation", "0"), itemFactory, itemMaterial, compatibilityNote), 8);
            }
            case "command" -> {
                requireFields(fields, "ID", "amount", "pos", "posOffset", "posOffsetX", "posOffsetY", "posOffsetZ", "posY", "reinitialize", "commandSender");
                yield repeatAt(fields, command(id, isBlock, compatibilityNote, itemFactory, itemMaterial, customBlock), 64);
            }
            default -> throw new IllegalArgumentException("Unsupported action: " + type);
        };
    }

    private static Consumer<LuckyDropContext> repeatAt(Map<String, String> fields, Consumer<LuckyDropContext> action, int limit) {
        if (fields.size() == 1) return action;
        var amount = LegacyEntityActions.IntRange.parse(fields.getOrDefault("amount", "1"), 1, limit);
        var position = LegacyEntityActions.position(fields);
        return context -> {
            int count = amount.roll(context.random());
            for (int index = 0; index < count; index++) {
                var where = position.at(context).getBlock();
                if (!context.mutations().inSamePlayArea(context.origin().getBlock(), where)) continue;
                action.accept(context.at(where.getLocation()));
            }
        };
    }

    private static Consumer<LuckyDropContext> command(String source, Predicate<Material> isBlock, Consumer<String> compatibilityNote,
                                                      BiFunction<String, String, ItemStack> itemFactory, BiFunction<String, String, Material> itemMaterial,
                                                      Function<String, LegacyCustomItems.Definition> customBlock) {
        var chest = CHEST.matcher(source.strip().replaceFirst("^/", ""));
        if (chest.matches()) {
            Vector offset = new Vector(relative(chest.group(1), 64), relative(chest.group(2), 256), relative(chest.group(3), 64));
            return chest(offset, chest.group(4), compatibilityNote, itemFactory, itemMaterial);
        }
        String normalized = source.strip().replaceFirst("^/", "");
        String[] args = normalized.split("\\s+");
        return switch (args[0]) {
            case "playsound" -> {
                if (args.length < 3 || args.length > 8 || args.length > 3 && args.length < 6 || !localTarget(args[2])) {
                    throw unsupportedCommand(args[0]);
                }
                Vector position = args.length >= 6 ? relative(args, 3) : Vector.ZERO;
                float volume = args.length >= 7 ? (float) Math.min(decimal(args[6], 0, Double.MAX_VALUE), 16) : 1;
                float pitch = args.length >= 8 ? (float) decimal(args[7], 0, 4) : 1;
                String sound = soundKey(args[1]);
                yield context -> {
                    var where = position.addTo(center(context));
                    if (!context.mutations().inSamePlayArea(context.origin().getBlock(), where.getBlock())) return;
                    if (args[2].equals("@a")) where.getWorld().playSound(where, sound, volume, pitch);
                    else if (localPlayer(context)) context.player().playSound(where, sound, volume, pitch);
                };
            }
            case "particle" -> {
                if (args.length != 10) throw unsupportedCommand(args[0]);
                yield particle(args[1], relative(args, 2), new Vector(decimal(args[5], 0, 16), decimal(args[6], 0, 16), decimal(args[7], 0, 16)),
                        decimal(args[8], 0, 4), boundedCount(args[9], 1000));
            }
            case "setblock", "fill" -> {
                int idIndex = args[0].equals("fill") ? 7 : 4;
                if (args.length <= idIndex) throw unsupportedCommand(args[0]);
                var ids = LegacyEntityActions.choices(args[idIndex]);
                if (ids.size() == 1) {
                    args[idIndex] = ids.getFirst();
                    yield placement(args, isBlock, customBlock, itemFactory, compatibilityNote);
                }
                var alternatives = new java.util.ArrayList<Consumer<LuckyDropContext>>();
                IllegalArgumentException failure = null;
                for (String id : ids) {
                    String[] variant = args.clone();
                    variant[idIndex] = id;
                    try {alternatives.add(placement(variant, isBlock, customBlock, itemFactory, compatibilityNote));}
                    catch (IllegalArgumentException exception) {failure = exception;}
                }
                if (alternatives.isEmpty()) throw failure;
                if (failure != null) compatibilityNote.accept("Omitted unavailable block variants from a legacy command");
                yield context -> alternatives.get(context.random().nextInt(alternatives.size())).accept(context);
            }
            case "execute" -> {
                String[] scoped = normalized.split("\\s+", 6);
                if (scoped.length != 6 || !Set.of("#pName", "@p[name=#pName]").contains(scoped[1])
                        || !scoped[2].equals("~") || !scoped[3].equals("~") || !scoped[4].equals("~")
                        || !scoped[5].matches("(?:setblock|fill)\\s+.+")) throw unsupportedCommand("execute");
                var placed = command(scoped[5], isBlock, compatibilityNote, itemFactory, itemMaterial, customBlock);
                yield context -> {
                    if (localPlayer(context)) placed.accept(context.at(context.player().getLocation()));
                };
            }
            case "give" -> give(normalized, itemFactory, itemMaterial);
            case "title" -> title(normalized);
            case "tell", "msg", "w", "tellraw" -> {
                String[] tokens = normalized.split("\\s+", 3);
                if (tokens.length != 3 || !localTarget(tokens[1])) throw unsupportedCommand(args[0]);
                Component message = args[0].equals("tellraw") ? titleText(tokens[2])
                        : LegacyComponentSerializer.legacySection().deserialize(tokens[2].replace('$', '§'));
                yield context -> {
                    if (tokens[1].equals("@a")) {
                        for (var target : context.origin().getWorld().getPlayers()) {
                            if (context.mutations().inSamePlayArea(context.origin().getBlock(), target.getLocation().getBlock())) target.sendMessage(message);
                        }
                    } else if (localPlayer(context)) targetMessage(context, message);
                };
            }
            case "tp", "teleport" -> {
                if (args.length != 5 || !localTarget(args[1]) || args[1].equals("@a")) throw unsupportedCommand(args[0]);
                Vector offset = relative(args, 2);
                yield context -> {
                    if (!localPlayer(context)) return;
                    var point = offset.addTo(center(context));
                    if (context.mutations().inSamePlayArea(context.origin().getBlock(), point.getBlock())) context.player().teleport(point);
                };
            }
            case "kill" -> {
                if (args.length != 2 || !localTarget(args[1]) || args[1].equals("@a")) throw unsupportedCommand("kill");
                yield context -> {if (localPlayer(context)) context.player().setHealth(0);};
            }
            case "effect" -> {
                if (args.length < 3 || args.length > 6 || !localTarget(args[1]) || args[1].equals("@a")) throw unsupportedCommand("effect");
                var options = new LinkedHashMap<String, String>();
                options.put("ID", args[2]);
                if (args.length >= 4) options.put("duration", args[3]);
                if (args.length >= 5) options.put("amplifier", args[4]);
                yield compile("effect", options, isBlock, null, compatibilityNote);
            }
            case "time" -> {
                if (args.length != 3 || !args[1].equals("set")) throw unsupportedCommand("time");
                yield compile("time", Map.of("ID", args[2]), isBlock, null, compatibilityNote);
            }
            case "difficulty" -> {
                if (args.length != 2) throw unsupportedCommand("difficulty");
                yield compile("difficulty", Map.of("ID", args[1]), isBlock, null, compatibilityNote);
            }
            case "gamerule" -> {
                if (args.length != 3 || !Set.of("commandBlockOutput", "sendCommandFeedback").contains(args[1])
                        || !Set.of("true", "false").contains(args[2])) throw unsupportedCommand(args[0]);
                compatibilityNote.accept("Legacy command feedback is handled by the importer");
                yield context -> {};
            }
            case "summon" -> {
                if (args.length < 5) throw unsupportedCommand(args[0]);
                Vector offset = relative(args, 2);
                if (!args[1].equals("LightningBolt") || args.length > 5) {
                    String[] command = normalized.split("\\s+", 6);
                    yield LegacyEntityActions.compile(args[1], Map.of("posOffset",
                            "(" + offset.x + "," + offset.y + "," + offset.z + ")", "NBTTag", command.length == 6 ? command[5] : "()"),
                            itemFactory, itemMaterial, compatibilityNote);
                }
                yield context -> {
                    Location location = offset.addTo(center(context));
                    if (context.mutations().inSamePlayArea(context.origin().getBlock(), location.getBlock())) location.getWorld().strikeLightningEffect(location);
                };
            }
            default -> throw unsupportedCommand(args[0]);
        };
    }

    private static void targetMessage(LuckyDropContext context, Component message) {
        var name = context.player().getName();
        context.player().sendMessage(message.replaceText(builder -> builder.matchLiteral("#pName").replacement(name)));
    }

    private static Consumer<LuckyDropContext> give(String command, BiFunction<String, String, ItemStack> factory,
                                                    BiFunction<String, String, Material> materials) {
        String[] args = command.split("\\s+", 6);
        if (args.length < 3 || !localTarget(args[1]) || args[1].equals("@a")) throw unsupportedCommand("give");
        String item = args[2];
        String damage = args.length >= 5 ? args[4] : null;
        materials.apply(item, damage);
        var count = LegacyEntityActions.IntRange.parse(args.length >= 4 ? args[3] : "1", 1, 256);
        var metadata = LegacyItemMetadata.parse(args.length == 6 ? args[5] : null);
        return context -> {
            if (!localPlayer(context)) return;
            var stack = factory.apply(item, damage);
            var meta = stack.getItemMeta();
            metadata.apply(meta, stack.getType(), null, org.bukkit.inventory.EquipmentSlotGroup.ANY, context.random());
            stack.setItemMeta(meta);
            LegacyText.personalize(stack, context.player().getName());
            int remaining = count.roll(context.random());
            while (remaining > 0) {
                int amount = Math.min(remaining, stack.getMaxStackSize());
                var batch = stack.clone();
                batch.setAmount(amount);
                context.player().getInventory().addItem(batch).values()
                        .forEach(left -> context.origin().getWorld().dropItemNaturally(center(context), left));
                remaining -= amount;
            }
        };
    }

    private static Consumer<LuckyDropContext> title(String command) {
        String[] args = command.split("\\s+", 4);
        if (args.length < 3 || !localTarget(args[1])) throw unsupportedCommand("title");
        Consumer<org.bukkit.entity.Player> display = switch (args[2]) {
            case "title", "subtitle" -> {
                if (args.length != 4) throw unsupportedCommand("title");
                var message = titleText(args[3]);
                var part = args[2].equals("title") ? TitlePart.TITLE : TitlePart.SUBTITLE;
                yield player -> player.sendTitlePart(part, message);
            }
            case "times" -> {
                if (args.length != 4) throw unsupportedCommand("title");
                String[] timing = args[3].split("\\s+");
                if (timing.length != 3) throw unsupportedCommand("title");
                var times = Title.Times.times(titleTime(timing[0]), titleTime(timing[1]), titleTime(timing[2]));
                yield player -> player.sendTitlePart(TitlePart.TIMES, times);
            }
            case "clear" -> org.bukkit.entity.Player::clearTitle;
            case "reset" -> org.bukkit.entity.Player::resetTitle;
            default -> throw unsupportedCommand("title");
        };
        return context -> {
            if (args[1].equals("@a")) {
                for (var player : context.origin().getWorld().getPlayers()) {
                    if (context.mutations().inSamePlayArea(context.origin().getBlock(), player.getLocation().getBlock())) display.accept(player);
                }
            } else if (localPlayer(context)) display.accept(context.player());
        };
    }

    private static Component titleText(String raw) {
        try {
            return plainMessage(com.google.gson.JsonParser.parseString(raw), 0);
        } catch (IllegalArgumentException | IllegalStateException | com.google.gson.JsonParseException exception) {
            throw unsupportedCommand("title");
        }
    }

    private static Component plainMessage(com.google.gson.JsonElement node, int depth) {
        if (depth > 8) throw unsupportedCommand("message");
        if (node.isJsonPrimitive()) return Component.text(node.getAsString());
        if (node.isJsonArray()) {
            var text = Component.empty();
            for (var entry : node.getAsJsonArray()) text = text.append(plainMessage(entry, depth + 1));
            return text;
        }
        if (node.isJsonObject() && node.getAsJsonObject().has("text")) {
            var content = node.getAsJsonObject();
            var text = plainMessage(content.get("text"), depth + 1);
            return content.has("extra") ? text.append(plainMessage(content.get("extra"), depth + 1)) : text;
        }
        throw unsupportedCommand("message");
    }

    private static Duration titleTime(String value) {return Duration.ofMillis(boundedCount(value, 1200, 0) * 50L);}

    private static boolean localTarget(String target) {return Set.of("@a", "@p", "#pName", "@p[name=#pName]").contains(target);}

    private static boolean localPlayer(LuckyDropContext context) {
        var player = context.player();
        return player.isOnline() && player.getWorld().equals(context.origin().getWorld())
                && context.mutations().inSamePlayArea(context.origin().getBlock(), player.getLocation().getBlock());
    }

    private static Consumer<LuckyDropContext> chest(Vector offset, String contents, Consumer<String> compatibilityNote,
                                                    BiFunction<String, String, ItemStack> itemFactory, BiFunction<String, String, Material> itemMaterial) {
        Map<Integer, ChestItem> items = new LinkedHashMap<>();
        if (!contents.isBlank()) {
            for (String value : LegacyLuckyBlockParser.split(contents, ',')) {
                var item = CHEST_ITEM.matcher(value.strip());
                if (!item.matches()) throw new IllegalArgumentException("Unsupported legacy chest item format");
                int slot = Integer.parseInt(item.group(2));
                int count = boundedCount(item.group(3), 64);
                if (slot > 26 || items.containsKey(slot)) throw new IllegalArgumentException("Invalid legacy chest slot");
                String id = item.group(1);
                try {
                    if (itemMaterial.apply(id, null) == null) throw new IllegalArgumentException("Unknown legacy chest item");
                    items.put(slot, new ChestItem(id, count));
                } catch (IllegalArgumentException exception) {
                    compatibilityNote.accept("Omitted unsupported chest item " + id);
                }
            }
        }
        return context -> {
            var origin = context.origin();
            var target = offset.addTo(origin.clone()).getBlock();
            if (!context.mutations().inSamePlayArea(origin.getBlock(), target)) return;
            context.mutations().place(target, Material.CHEST.createBlockData(), state -> {
                if (!(state instanceof Chest chest)) throw new IllegalStateException("Expected an imported chest");
                items.forEach((slot, item) -> {
                    ItemStack stack = itemFactory.apply(item.id(), null);
                    stack.setAmount(Math.min(item.count(), stack.getMaxStackSize()));
                    chest.getSnapshotInventory().setItem(slot, stack);
                });
            });
        };
    }

    private static Consumer<LuckyDropContext> placement(String[] args, Predicate<Material> isBlock,
                                                        Function<String, LegacyCustomItems.Definition> customBlock,
                                                        BiFunction<String, String, ItemStack> itemFactory, Consumer<String> compatibilityNote) {
        int idIndex = args[0].equals("fill") ? 7 : 4;
        if (args.length < idIndex + 1 || args.length > idIndex + 5) throw unsupportedCommand(args[0]);
        Vector a = relative(args, 1);
        Vector b = idIndex == 7 ? relative(args, 4) : a;
        String id = args[idIndex].replaceFirst("^minecraft:", "");
        var custom = customBlock.apply(id);
        boolean lucky = OverpoweredLuckyDrops.isLuckyBlockId(id);
        String damage = args.length >= idIndex + 2 ? args[idIndex + 1] : "0";
        String mode = args.length >= idIndex + 3 ? args[idIndex + 2] : "replace";
        if (!Set.of("replace", "keep", "hollow", "outline", "destroy").contains(mode)
                || args.length > idIndex + 3 && (!mode.equals("replace") || idIndex != 7)) throw unsupportedCommand(args[0]);
        if (mode.equals("destroy")) compatibilityNote.accept("Legacy destroy replaces blocks without dropping their loot");
        var filter = args.length >= idIndex + 4 ? OverpoweredLuckyDrops.legacyBlock(args[idIndex + 3],
                args.length == idIndex + 5 && !args[idIndex + 4].equals("-1") ? args[idIndex + 4] : null) : null;
        boolean filterState = filter != null && args.length == idIndex + 5 && !args[idIndex + 4].equals("-1");
        if (custom != null && !custom.placeable()) throw new IllegalArgumentException("Expected a custom block");
        var blocks = LegacyVanillaMaterials.variants(damage, value -> custom == null ? OverpoweredLuckyDrops.legacyBlock(id, value)
                : new LegacyVanillaMaterials.Block(custom.material(), null));
        if (!blocks.values().stream().allMatch(block -> isBlock.test(block.material()))) {
            throw new IllegalArgumentException("Expected legacy command block material");
        }
        int minX = floor(Math.min(a.x, b.x)), maxX = floor(Math.max(a.x, b.x));
        int minY = floor(Math.min(a.y, b.y)), maxY = floor(Math.max(a.y, b.y));
        int minZ = floor(Math.min(a.z, b.z)), maxZ = floor(Math.max(a.z, b.z));
        checkFillVolume(minX, minY, minZ, maxX, maxY, maxZ);
        return context -> {
            var data = custom != null && custom.transparentBlock()
                    ? BlockMutationTracker.TRANSPARENT_CARRIER.createBlockData()
                    : blocks.roll(context.random()).data();
            var drop = custom == null ? null : itemFactory.apply(id, null);
            var inner = mode.equals("hollow") ? Material.AIR.createBlockData() : data;
            var match = filterState ? filter.data() : null;
            for (int x = minX; x <= maxX; x++)
                for (int y = minY; y <= maxY; y++)
                    for (int z = minZ; z <= maxZ; z++) {
                        boolean edge = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                        if (!edge && mode.equals("outline")) continue;
                        var target = context.origin().clone().add(x, y, z).getBlock();
                        if (filter != null && (target.getType() != filter.material() || match != null && !target.getBlockData().matches(match))) continue;
                        if (!context.mutations().inSamePlayArea(context.origin().getBlock(), target) || mode.equals("keep") && !target.isEmpty()) continue;
                        boolean shell = edge || !mode.equals("hollow");
                        boolean placed = drop != null && shell ? context.mutations().placeCustom(target, data, drop)
                                : context.mutations().place(target, edge ? data : inner);
                        if (placed && lucky && shell) context.spawnedLuckyBlock().accept(target);
                    }
        };
    }

    static void addStructureFootprint(LegacyLuckyBlockParser.Action action, Set<LegacyDropPlacement.Offset> footprint) {
        if (action.type().equals("group") && action.fields().isEmpty()) {
            for (var child : action.children()) addStructureFootprint(child, footprint);
            return;
        }
        if (!action.type().equals("command")) return;
        if (action.fields().containsKey("pos") || action.fields().containsKey("posOffset") || action.fields().containsKey("posOffsetY") || action.fields().containsKey("posY")) return;
        String command = action.fields().getOrDefault("ID", "").strip().replaceFirst("^/", "");
        var chest = CHEST.matcher(command);
        if (chest.matches()) {
            footprint.add(new LegacyDropPlacement.Offset(floor(relative(chest.group(1), 64)), floor(relative(chest.group(2), 256)), floor(relative(chest.group(3), 64))));
            return;
        }
        String[] args = command.split("\\s+");
        boolean fill = args[0].equals("fill");
        if (!fill && !args[0].equals("setblock")) return;
        if (args.length < (fill ? 8 : 5)) return;
        Vector a = relative(args, 1), b = fill ? relative(args, 4) : a;
        int minY = floor(Math.min(a.y, b.y)), maxY = floor(Math.max(a.y, b.y));
        checkFillVolume(floor(Math.min(a.x, b.x)), minY, floor(Math.min(a.z, b.z)),
                floor(Math.max(a.x, b.x)), maxY, floor(Math.max(a.z, b.z)));
        // A tall air column clears space for a trap; only its base needs to fit when choosing an anchor.
        if (fill && Set.of("air", "minecraft:air", "0").contains(args[7]) && maxY - minY > 64) maxY = minY;
        for (int x = floor(Math.min(a.x, b.x)); x <= floor(Math.max(a.x, b.x)); x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = floor(Math.min(a.z, b.z)); z <= floor(Math.max(a.z, b.z)); z++) {
                    footprint.add(new LegacyDropPlacement.Offset(x, y, z));
                }
    }

    private static void checkFillVolume(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if ((maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1) > 4096) {
            throw new IllegalArgumentException("Legacy fill exceeds 4096 blocks");
        }
    }

    private static int floor(double value) {return (int) Math.floor(value);}

    private static Consumer<LuckyDropContext> sound(String id, float volume, float pitch) {
        String sound = soundKey(id);
        return context -> context.origin().getWorld().playSound(center(context), sound, volume, pitch);
    }

    private static String soundKey(String id) {
        String sound = SOUNDS.getOrDefault(id, id);
        if (!sound.matches("(?:minecraft:)?[a-z0-9_.]+")) throw new IllegalArgumentException("Unsupported sound ID");
        return sound;
    }

    private static Consumer<LuckyDropContext> particle(String id, Vector offset, Vector spread, double speed, int count) {
        Particle particle = particleKind(id);
        return context -> context.origin().getWorld().spawnParticle(particle, offset.addTo(center(context)), count, spread.x, spread.y, spread.z, speed);
    }

    private static Particle particleKind(String id) {
        Particle type = PARTICLES.get(id);
        if (type == null) {
            String modern = switch (id) {
                case "witchMagic" -> "WITCH";
                case "magicCrit" -> "ENCHANTED_HIT";
                case "smoke", "largesmoke" -> "LARGE_SMOKE";
                case "portal" -> "PORTAL";
                case "spell", "instantSpell" -> "EFFECT";
                case "enchantmenttable" -> "ENCHANT";
                case "fireworksSpark" -> "FIREWORK";
                default -> id.replaceFirst("^minecraft:", "").toUpperCase(Locale.ROOT);
            };
            try {type = Particle.valueOf(modern);}
            catch (IllegalArgumentException exception) {throw new IllegalArgumentException("Unsupported particle ID: " + id);}
        }
        if (type.getDataType() != Void.class) throw new IllegalArgumentException("Unsupported data for particle " + id);
        return type;
    }

    private static Location center(LuckyDropContext context) {return context.origin().clone().add(0.5, 0.5, 0.5);}

    private static Vector relative(String[] tokens, int offset) {
        return new Vector(relative(tokens[offset], 64), relative(tokens[offset + 1], 256), relative(tokens[offset + 2], 64));
    }

    private static double relative(String token, int limit) {
        if (!token.startsWith("~")) throw new IllegalArgumentException("Commands require coordinates relative to the lucky block");
        return token.length() == 1 ? 0 : decimal(token.substring(1), -limit, limit);
    }

    private static Vector tuple(String token) {
        if (!token.startsWith("(") || !token.endsWith(")")) throw new IllegalArgumentException("Expected a legacy vector");
        String[] values = token.substring(1, token.length() - 1).split(",", -1);
        if (values.length != 3) throw new IllegalArgumentException("Expected a three-component vector");
        return new Vector(decimal(values[0], 0, 16), decimal(values[1], 0, 16), decimal(values[2], 0, 16));
    }

    static double decimal(String source, double min, double max) {
        double value = Double.parseDouble(source);
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Legacy event value out of range");
        return value;
    }

    private static int boundedCount(String source, int max) {
        return boundedCount(source, max, 1);
    }

    private static int boundedCount(String source, int max, int min) {
        int count = Integer.parseInt(source);
        if (count < min || count > max) throw new IllegalArgumentException("Legacy event count out of range");
        return count;
    }

    private static IllegalArgumentException unsupportedCommand(String name) {
        return new IllegalArgumentException("Unsupported legacy command " + name);
    }

    private static void requireFields(Map<String, String> fields, String... allowed) {
        if (!Set.of(allowed).containsAll(fields.keySet())) throw new IllegalArgumentException("Unsupported legacy event fields");
    }

    private record Vector(double x, double y, double z) {
        private static final Vector ZERO = new Vector(0, 0, 0);

        Location addTo(Location origin) {return origin.add(x, y, z);}
    }

    private record ChestItem(String id, int count) {}
}
