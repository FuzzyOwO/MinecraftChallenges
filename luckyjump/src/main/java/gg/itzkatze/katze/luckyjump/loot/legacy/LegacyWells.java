package gg.itzkatze.katze.luckyjump.loot.legacy;

import com.google.gson.Gson;
import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

public final class LegacyWells implements Listener {

    private static final Gson GSON = new Gson();
    private static final NamespacedKey COIN = new NamespacedKey("katzegames", "legacy_well_coin");
    private static final Pattern GIVE = Pattern.compile("/?give\\s+#pName\\s+([a-zA-Z0-9_:.-]+)(?:\\s+1(?:\\s+0(?:\\s+\\{display:\\{Name:\"([^\"]+)\"}})?)?)?\\s*");
    private static final Pattern RANGE = Pattern.compile("#rand\\((\\d+),\\s*(\\d+)\\)");
    private static final Pattern HEIGHT = Pattern.compile("#bPosY([+-]\\d+)?");
    private static final Pattern CIRCLE = Pattern.compile("#circleOffset\\((\\d+)(?:,\\s*(\\d+))?\\)");
    private static final int MAX_FIREWORKS = 16;
    private static final int MAX_TNT = 12;

    private final Supplier<UUID> activeRound;
    private final Predicate<Player> canUse;
    private final BlockMutationTracker mutations;
    private final Function<UUID, Consumer<LuckyDropContext>> plans;
    private final BiFunction<Player, Location, LuckyDropContext> contexts;

    public LegacyWells(Supplier<UUID> activeRound, Predicate<Player> canUse, BlockMutationTracker mutations,
                       Function<UUID, Consumer<LuckyDropContext>> plans, BiFunction<Player, Location, LuckyDropContext> contexts) {
        this.activeRound = activeRound;
        this.canUse = canUse;
        this.mutations = mutations;
        this.plans = plans;
        this.contexts = contexts;
    }

    @FunctionalInterface
    interface ItemFactory {ItemStack create(String id, String damage);}

    static boolean matches(LegacyLuckyBlockParser.Action action) {
        return action.type().equals("group") && action.children().stream().anyMatch(LegacyWells::structure)
                && action.children().stream().anyMatch(child -> child.type().equals("block")
                        && OverpoweredLuckyDrops.isLuckyBlockId(child.fields().get("ID"))
                        && child.fields().getOrDefault("NBTTag", "").contains("Drops="))
                && action.children().stream().anyMatch(child -> child.type().equals("command")
                        && GIVE.matcher(child.fields().getOrDefault("ID", "")).matches());
    }

    private static boolean structure(LegacyLuckyBlockParser.Action action) {
        return action.type().equals("structure") && action.fields().getOrDefault("ID", "").matches("[a-zA-Z0-9_-]*well[a-zA-Z0-9_-]*");
    }

    static Consumer<LuckyDropContext> compile(LegacyLuckyBlockParser.Action action, LegacyStructures structures,
                                              Consumer<String> note, ItemFactory items, BiFunction<String, String, Material> materials,
                                              Function<LegacyLuckyBlockParser.Action, Consumer<LuckyDropContext>> compileAction,
                                              Map<UUID, Consumer<LuckyDropContext>> plans, String namespace) {
        if (!matches(action) || !action.fields().isEmpty()) throw new IllegalArgumentException("Invalid wishing-well group");
        String coinId = null;
        String structureId = null;
        String coinName = null;
        String prompt = "";
        Wish wish = null;
        List<Consumer<LuckyDropContext>> decorations = new ArrayList<>();
        for (var child : action.children()) {
            var fields = child.fields();
            String id = fields.getOrDefault("ID", "");
            switch (child.type()) {
                case "structure" -> {
                    if (!structure(child)) throw new IllegalArgumentException("Unexpected structure in wishing-well group");
                    structureId = id;
                }
                case "message" -> prompt = id;
                case "command" -> {
                    if (id.matches("/?gamerule (?:commandBlockOutput|sendCommandFeedback) (?:true|false)")) continue;
                    if (id.matches("/?(?:execute\\s+#pName\\s+~\\s+~\\s+~\\s+)?(?:fill|setblock)\\s+.+")) {
                        try {decorations.add(compileAction.apply(child));}
                        catch (IllegalArgumentException exception) {
                            note.accept("Omitted a wishing-well decoration: " + exception.getMessage());
                        }
                        continue;
                    }
                    var give = GIVE.matcher(id);
                    if (coinId != null || !give.matches()) throw new IllegalArgumentException("Unsupported wishing-well coin command");
                    coinId = give.group(1);
                    coinName = give.group(2);
                    materials.apply(coinId, null);
                }
                case "block" -> {
                    if (wish != null || !OverpoweredLuckyDrops.isLuckyBlockId(id)) throw new IllegalArgumentException("Unexpected wishing-well block");
                    wish = readWish(fields, items, materials, note, compileAction, plans, namespace);
                }
                default -> throw new IllegalArgumentException("Unsupported wishing-well action: " + child.type());
            }
        }
        if (coinId == null || wish == null || structureId == null) throw new IllegalArgumentException("Incomplete wishing-well coin or outcome");
        BiFunction<LuckyDropContext, BlockData, Block> appearance;
        try {appearance = structures.resolve(structureId)::withCenter;}
        catch (IllegalArgumentException exception) {
            note.accept("Using LuckyJump's basin for the missing wishing-well structure");
            appearance = LegacyWells::buildBasin;
        }
        return new Well(appearance, coinId, coinName, prompt, wish, List.copyOf(decorations))::open;
    }

    private static Wish readWish(Map<String, String> fields, ItemFactory items, BiFunction<String, String, Material> materials,
                                 Consumer<String> note, Function<LegacyLuckyBlockParser.Action, Consumer<LuckyDropContext>> compileAction,
                                 Map<UUID, Consumer<LuckyDropContext>> plans, String namespace) {
        String encoded = fields.getOrDefault("NBTTag", "");
        if (!encoded.startsWith("(") || !encoded.endsWith(")")) throw new IllegalArgumentException("Missing wishing-well drop data");
        var tags = LegacyLuckyBlockParser.fields(LegacyLuckyBlockParser.split(encoded.substring(1, encoded.length() - 1), ','));
        String drops = tags.getOrDefault("Drops", "");
        if (!drops.startsWith("[") || !drops.endsWith("]")) throw new IllegalArgumentException("Invalid wishing-well Drops list");
        var entries = LegacyLuckyBlockParser.split(drops.substring(1, drops.length() - 1), ',');
        if (entries.size() != 1) throw new IllegalArgumentException("Expected a single wishing-well outcome");
        String source = LegacyLuckyBlockParser.unquote(entries.getFirst().strip()).replace("'#'", "#");
        LegacyLuckyBlockParser.BlockTable parsed;
        try {parsed = LegacyLuckyBlockParser.parseBlockTable(source.getBytes(StandardCharsets.UTF_8));}
        catch (IOException exception) {throw new IllegalArgumentException("Unreadable wishing-well outcome", exception);}
        if (!parsed.issues().isEmpty() || parsed.drops().size() != 1) throw new IllegalArgumentException("Malformed wishing-well outcome");
        var root = parsed.drops().getFirst().action();
        if (!root.type().equals("group")) throw new IllegalArgumentException("Expected a wishing-well action group");
        int base = vertical(fields.get("posY"));
        try {
            if (root.fields().isEmpty()) return readSimpleWish(root, base, items, materials, note);
        } catch (IllegalArgumentException exception) {
            // The shared action compiler can handle wishes outside the original item and fireworks format.
        }
        var actions = root.children().stream().filter(child -> !basinMarker(child)).toList();
        if (actions.isEmpty()) throw new IllegalArgumentException("Empty legacy wishing-well outcome");
        var plan = compileAction.apply(new LegacyLuckyBlockParser.Action("group", root.fields(), actions));
        UUID planId = UUID.nameUUIDFromBytes(LegacyCustomItems.scopedId(namespace, base + "\n" + source).getBytes(StandardCharsets.UTF_8));
        plans.putIfAbsent(planId, plan);
        boolean beacon = root.children().stream().anyMatch(child -> child.type().equals("block") && "beacon".equals(child.fields().get("ID")));
        return new Wish("", beacon, List.of(), List.of(), items, planId, base);
    }

    private static boolean basinMarker(LegacyLuckyBlockParser.Action child) {
        return child.type().equals("block") && Set.of("air", "beacon").contains(child.fields().getOrDefault("ID", ""));
    }

    private static Wish readSimpleWish(LegacyLuckyBlockParser.Action root, int base, ItemFactory items,
                                       BiFunction<String, String, Material> materials, Consumer<String> note) {
        List<Prize> prizes = new ArrayList<>();
        List<Burst> bursts = new ArrayList<>();
        String message = "";
        boolean beacon = false;
        for (var child : root.children()) {
            var options = child.fields();
            String id = options.getOrDefault("ID", "");
            if (child.type().equals("message")) {
                message = id;
                continue;
            }
            if (basinMarker(child)) {
                beacon |= id.equals("beacon");
                continue;
            }
            int y = vertical(options.get("posY")) + base;
            int radius = radius(options.get("posOffset"));
            Amount count = amount(options.getOrDefault("amount", "1"));
            switch (child.type()) {
                case "item" -> {
                    String damage = options.getOrDefault("damage", options.get("Damage"));
                    String normalizedId = switch (id) {
                        case "golden apple" -> "golden_apple";
                        case "deadbush" -> "dead_bush";
                        case "red_flower" -> "1".equals(damage) ? "blue_orchid" : "poppy";
                        default -> id;
                    };
                    if (id.equals("red_flower")) damage = null;
                    if (normalizedId.equals("golden_apple") && "1".equals(damage)) {
                        normalizedId = "enchanted_golden_apple";
                        damage = null;
                    }
                    materials.apply(normalizedId, damage);
                    prizes.add(new Prize(normalizedId, damage, count, y, radius));
                }
                case "entity" -> {
                    boolean tnt = id.equals("PrimedTnt");
                    if (!tnt && !Set.of("FireworksRocketEntity", "fireworks", "firework_rocket").contains(id)) {
                        throw new IllegalArgumentException("Unsupported wishing-well entity " + id);
                    }
                    int cap = tnt ? MAX_TNT : MAX_FIREWORKS;
                    if (count.max() > cap) note.accept(tnt ? "Capped wishing-well TNT at " + cap : "Capped wishing-well fireworks at " + cap);
                    bursts.add(new Burst(tnt, Math.min(count.max(), cap), y, radius));
                }
                case "sound" -> note.accept("Omitted a legacy wishing-well sound");
                default -> throw new IllegalArgumentException("Unsupported wishing-well outcome action: " + child.type());
            }
        }
        return new Wish(message, beacon, List.copyOf(prizes), List.copyOf(bursts), items, null, 0);
    }

    private static int vertical(String source) {
        if (source == null) return 0;
        var position = HEIGHT.matcher(source);
        if (!position.matches()) throw new IllegalArgumentException("Unsupported wishing-well vertical offset");
        int offset = position.group(1) == null ? 0 : Integer.parseInt(position.group(1));
        if (Math.abs((long) offset) > 16) throw new IllegalArgumentException("Wishing-well vertical offset exceeds 16 blocks");
        return offset;
    }

    private static int radius(String source) {
        if (source == null) return 0;
        var circle = CIRCLE.matcher(source);
        if (!circle.matches()) throw new IllegalArgumentException("Unsupported wishing-well spread");
        int max = Integer.parseInt(circle.group(2) == null ? circle.group(1) : circle.group(2));
        if (max > 8) throw new IllegalArgumentException("Wishing-well spread exceeds 8 blocks");
        return max;
    }

    private static Amount amount(String source) {
        var range = RANGE.matcher(source);
        boolean ranged = range.matches();
        int min = Integer.parseInt(ranged ? range.group(1) : source);
        int max = ranged ? Integer.parseInt(range.group(2)) : min;
        if (min < 1 || max < min || max > 4096) throw new IllegalArgumentException("Invalid wishing-well amount");
        return new Amount(min, max);
    }

    private static Block buildBasin(LuckyDropContext context, BlockData center) {
        List<LegacyDropPlacement.Part> shape = new ArrayList<>();
        shape.add(new LegacyDropPlacement.Part(0, 0, 0, center));
        shape.add(new LegacyDropPlacement.Part(0, -1, 0, Material.CHISELED_TUFF.createBlockData()));
        BlockData edge = Material.WAXED_OXIDIZED_COPPER_GRATE.createBlockData();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (Math.abs(x) + Math.abs(z) != 1) continue;
            shape.add(new LegacyDropPlacement.Part(x, 0, z, edge));
        }
        Block anchor = LegacyDropPlacement.place(context, shape, null);
        return anchor == null ? LegacyDropPlacement.place(context, List.of(shape.getFirst()), null) : anchor;
    }

    private static void tell(Player player, String message) {
        if (!message.isEmpty()) player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(message.replaceAll("(?i)\\$([0-9a-fk-or])", "§$1")));
    }

    private record Well(BiFunction<LuckyDropContext, BlockData, Block> shape, String coinId, String coinName, String prompt, Wish wish,
                        List<Consumer<LuckyDropContext>> decorations) {
        void open(LuckyDropContext context) {
            List<Loot> rewards = new ArrayList<>();
            for (Prize prize : wish.prizes()) {
                ItemStack stack = wish.items().create(prize.id(), prize.damage());
                if (stack == null) throw new IllegalStateException("Unresolved wishing-well item " + prize.id());
                String encoded = Base64.getEncoder().encodeToString(stack.serializeAsBytes());
                rewards.add(new Loot(encoded, prize.count().roll(context.random()), prize.y(), prize.radius()));
            }
            Levelled cauldron = (Levelled) Material.WATER_CAULDRON.createBlockData();
            cauldron.setLevel(cauldron.getMaximumLevel());
            Block placed = shape.apply(context, cauldron);
            Block origin = placed == null ? buildBasin(context, cauldron) : placed;
            if (origin == null) throw new IllegalStateException("Wishing-well basin has no complete placement in its lane");
            if (placed != null) for (var decoration : decorations) decoration.accept(context.at(origin.getLocation()));
            var state = new CoinState(context.roundId().toString(), origin.getWorld().getUID().toString(), origin.getX(), origin.getY(), origin.getZ(),
                    wish.message(), wish.beacon(), rewards, wish.bursts(), wish.planId(), wish.base());
            ItemStack coin = wish.items().create(coinId, null);
            if (coin == null) throw new IllegalStateException("Unresolved wishing-well coin " + coinId);
            coin.editMeta(meta -> {
                if (coinName != null) meta.customName(LegacyComponentSerializer.legacySection().deserialize(coinName.replace('$', '§')));
                meta.setMaxStackSize(1);
                meta.getPersistentDataContainer().set(COIN, PersistentDataType.STRING, GSON.toJson(state));
            });
            context.player().getInventory().addItem(coin).values().forEach(item -> origin.getWorld().dropItemNaturally(origin.getLocation().add(0.5, 1, 0.5), item));
            tell(context.player(), prompt);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCoinThrown(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        UUID round = activeRound.get();
        Item item = event.getItemDrop();
        ItemStack stack = item.getItemStack();
        if (round == null || stack.getAmount() != 1 || !stack.hasItemMeta() || !canUse.test(player)) return;
        String encoded = stack.getItemMeta().getPersistentDataContainer().get(COIN, PersistentDataType.STRING);
        if (encoded == null || encoded.length() > 64 * 1024) return;
        CoinState state;
        try {state = GSON.fromJson(encoded, CoinState.class);} catch (RuntimeException invalid) {return;}
        if (state == null || !round.toString().equals(state.round()) || !player.getWorld().getUID().toString().equals(state.world())) return;
        Location basin = new Location(player.getWorld(), state.x() + 0.5, state.y() + 0.5, state.z() + 0.5);
        if (player.getLocation().distanceSquared(basin) > 64) return;
        var plan = state.planId() == null ? null : plans.apply(state.planId());
        if (state.planId() != null && plan == null) return;
        new BukkitRunnable() {
            private int steps;

            @Override public void run() {
                if (++steps > 60 || !round.equals(activeRound.get()) || !item.isValid() || !player.isOnline()
                        || !canUse.test(player) || item.getWorld() != basin.getWorld() || player.getWorld() != basin.getWorld()) {
                    cancel();
                    return;
                }
                Location position = item.getLocation();
                if (Math.abs(position.getX() - basin.getX()) > 0.65 || Math.abs(position.getZ() - basin.getZ()) > 0.65
                        || position.getY() < state.y() || position.getY() > state.y() + 1.2) return;
                cancel();
                Block target = basin.getBlock();
                if (!mutations.isMutable(target) || (target.getType() != Material.WATER_CAULDRON && target.getType() != Material.CAULDRON)) return;
                if (!mutations.place(target, (state.beacon() ? Material.BEACON : Material.COPPER_BLOCK).createBlockData())) return;
                item.remove();
                if (plan == null) redeem(player, basin, state);
                else {
                    var base = target.getLocation().add(0, state.base(), 0);
                    try {plan.accept(contexts.apply(player, base));}
                    catch (RuntimeException exception) {
                        KatzeGames.get().getLogger().warning("LuckyJump wishing-well outcome " + state.planId() + ": " + exception);
                    }
                }
            }
        }.runTaskTimer(KatzeGames.get(), 1, 1);
    }

    private void redeem(Player player, Location basin, CoinState state) {
        tell(player, state.message());
        for (Loot loot : state.loot()) {
            ItemStack template = ItemStack.deserializeBytes(Base64.getDecoder().decode(loot.item()));
            int left = loot.amount();
            while (left > 0) {
                ItemStack stack = template.clone();
                int amount = Math.min(left, stack.getMaxStackSize());
                stack.setAmount(amount);
                Location target = effectLocation(basin, loot.y(), loot.radius());
                target.getWorld().dropItemNaturally(target, stack);
                left -= amount;
            }
        }
        for (Burst burst : state.bursts()) {
            for (int i = 0; i < burst.count(); i++) {
                Location target = effectLocation(basin, burst.y(), burst.radius());
                if (burst.tnt()) {
                    target.getWorld().spawn(target, TNTPrimed.class, entity -> {
                        entity.setFuseTicks(50);
                        entity.setIsIncendiary(false);
                        entity.setSource(player);
                        LegacyEntityActions.markHazard(entity, basin.getBlock());
                        var random = ThreadLocalRandom.current();
                        entity.setVelocity(new Vector(random.nextDouble(-0.35, 0.35), 0.25, random.nextDouble(-0.35, 0.35)));
                    });
                } else {
                    target.getWorld().spawn(target, Firework.class, entity -> {
                        var meta = entity.getFireworkMeta();
                        meta.setPower(1);
                        int rgb = ThreadLocalRandom.current().nextInt(0x1000000);
                        meta.addEffect(FireworkEffect.builder().withColor(Color.fromRGB(rgb)).flicker(true).build());
                        entity.setFireworkMeta(meta);
                        LegacyEntityActions.markHazard(entity, basin.getBlock());
                    });
                }
            }
        }
    }

    private Location effectLocation(Location basin, int y, int radius) {
        Block origin = basin.getBlock();
        var random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.TAU);
        double distance = radius * Math.sqrt(random.nextDouble());
        Location spread = basin.clone().add(Math.cos(angle) * distance, y, Math.sin(angle) * distance);
        if (mutations.inSamePlayArea(origin, spread.getBlock()) && spread.getBlock().isPassable()) return spread;
        for (int offset = Math.max(y, 1); offset >= 1; offset--) {
            Location above = basin.clone().add(0, offset, 0);
            if (mutations.inSamePlayArea(origin, above.getBlock()) && above.getBlock().isPassable()) return above;
        }
        return basin.clone().add(0, 1, 0);
    }

    private record Amount(int min, int max) {
        int roll(RandomGenerator random) {return min == max ? min : random.nextInt(min, max + 1);}
    }

    private record Prize(String id, String damage, Amount count, int y, int radius) {}
    private record Wish(String message, boolean beacon, List<Prize> prizes, List<Burst> bursts, ItemFactory items, UUID planId, int base) {}
    private record Burst(boolean tnt, int count, int y, int radius) {}
    private record Loot(String item, int amount, int y, int radius) {}
    private record CoinState(String round, String world, int x, int y, int z, String message, boolean beacon, List<Loot> loot, List<Burst> bursts,
                             UUID planId, int base) {}
}
