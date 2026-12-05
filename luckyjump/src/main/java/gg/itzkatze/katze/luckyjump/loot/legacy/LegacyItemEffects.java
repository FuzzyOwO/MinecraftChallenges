package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class LegacyItemEffects implements Listener {
    private static final NamespacedKey ITEM = new NamespacedKey("katzegames", "luckyjump_legacy_item");
    private static final int PULSE = 20;
    private static final String[] VANILLA = {"", "speed", "slowness", "haste", "mining_fatigue", "strength",
            "instant_health", "instant_damage", "jump_boost", "nausea", "regeneration", "resistance", "fire_resistance",
            "water_breathing", "invisibility", "blindness", "night_vision", "hunger", "weakness", "poison", "wither",
            "health_boost", "absorption", "saturation"};
    private static final Set<String> MOD_EFFECTS = Set.of("flight", "reach", "stepup", "solidcore", "revival", "cure", "purity",
            "antidote", "launch", "fire", "drown", "vulnerable", "disorganization", "rust", "spin", "teleport", "burst",
            "slowfall", "recoil");
    private static final Pattern FOOD = Pattern.compile("(.+?)-(\\d+)-(\\d+)-([\\d.]+)-(?:normal|ambient|hidden|hide)");
    private static final Pattern SELF_EFFECT = Pattern.compile("lppcondition lppeffect @p\\[r=0] (\\S+) (\\d+) (\\d+) (true|false)");
    private static final Pattern AREA_EFFECT = Pattern.compile("effect @e\\[r=(\\d+)] (clear|(\\S+) (\\d+) (\\d+))");
    private static final Pattern AREA_KILL = Pattern.compile("kill @e\\[r=(\\d+)]");
    private static final Pattern LIGHTNING = Pattern.compile("c-([\\d.]+)-summon LightningBolt(?: (~-?\\d*) (~-?\\d*) (~-?\\d*))?");
    private static final Pattern SUMMON = Pattern.compile("c-([\\d.]+)-summon ([A-Za-z][A-Za-z0-9_.]*)(?: (~-?\\d*) (~-?\\d*) (~-?\\d*))?(?: \\{.*)?");
    private static final Pattern PLACEMENT = Pattern.compile("c-([\\d.]+)-setblock (~-?\\d*) (~-?\\d*) (~-?\\d*) ([A-Za-z0-9_.:-]+)(?: (\\d+))?");
    private static final Pattern KILL = Pattern.compile("c-([\\d.]+)-kill @e\\[r=(\\d+)]");
    private static final Pattern FIREBALL = Pattern.compile("e-Fireball-1-\\{ExplosionPower:(\\d+),.*}");
    private static final Map<String, String> ENTITY_ALIASES = Map.of("primed_tnt", "tnt");

    public record Definitions(Map<String, List<Effect>> inventory, Map<String, List<Effect>> armor,
                              Map<String, List<Effect>> hit, Map<String, List<Effect>> food,
                              Map<String, List<Effect>> pulses, Map<String, List<Effect>> taps,
                              Map<String, List<CommandEffect>> held, Map<String, List<CommandEffect>> worn,
                              Map<String, List<CommandEffect>> clicked, Map<String, List<Impact>> projectiles,
                              List<String> diagnostics, String fingerprint) {
        public static final Definitions EMPTY = new Definitions(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), "");

        Definitions scoped(String namespace) {
            if (namespace.equals("katzegames")) return this;
            return new Definitions(scope(inventory, namespace), scope(armor, namespace), scope(hit, namespace), scope(food, namespace),
                    scope(pulses, namespace), scope(taps, namespace), scope(held, namespace), scope(worn, namespace),
                    scope(clicked, namespace), scope(projectiles, namespace), diagnostics, fingerprint);
        }

        public static Definitions combine(List<Definitions> definitions) {
            return new Definitions(merge(definitions, Definitions::inventory), merge(definitions, Definitions::armor),
                    merge(definitions, Definitions::hit), merge(definitions, Definitions::food), merge(definitions, Definitions::pulses),
                    merge(definitions, Definitions::taps), merge(definitions, Definitions::held), merge(definitions, Definitions::worn),
                    merge(definitions, Definitions::clicked), merge(definitions, Definitions::projectiles),
                    List.of(), "");
        }

        private static <T> Map<String, T> scope(Map<String, T> original, String namespace) {
            var result = new HashMap<String, T>();
            original.forEach((id, value) -> result.put(LegacyCustomItems.scopedId(namespace, id), value));
            return Map.copyOf(result);
        }

        private static <T> Map<String, T> merge(List<Definitions> definitions, java.util.function.Function<Definitions, Map<String, T>> field) {
            var result = new HashMap<String, T>();
            definitions.forEach(definition -> result.putAll(field.apply(definition)));
            return Map.copyOf(result);
        }
    }

    public record Effect(String id, int duration, int amplifier, double chance) {}

    public record CommandEffect(Effect effect, int radius, double chance, boolean kill) {}

    public record Impact(Kind kind, int x, int y, int z, int power, Material material, String entity, double chance) {}

    public enum Kind {LIGHTNING, BLOCK, FIREBALL, TELEPORT, DEATH, SUMMON}

    private enum Timed {FLIGHT, REACH, STEP, SOLID, REVIVAL, VULNERABILITY, DROWNING, RECOIL}

    private record Grant(long ends, int amplifier) {}

    private static final class Ongoing {
        final LivingEntity target;
        final Map<Timed, Grant> grants = new EnumMap<>(Timed.class);
        boolean grantedFlight;
        int drowningAir;

        Ongoing(LivingEntity target) {this.target = target;}
    }

    private final Supplier<Definitions> source;
    private final Predicate<Player> active;
    private final BiPredicate<Player, LivingEntity> canHit;
    private final BiPredicate<Player, Location> inArea;
    private final Supplier<BlockMutationTracker> mutations;
    private final Map<UUID, Ongoing> ongoing = new HashMap<>();
    private boolean applyingAreaDamage;
    private long tick;

    public LegacyItemEffects(Supplier<Definitions> source, Predicate<Player> active, BiPredicate<Player, LivingEntity> canHit) {
        this(source, active, canHit, (player, location) -> player.getWorld().equals(location.getWorld()), () -> null);
    }

    public LegacyItemEffects(Supplier<Definitions> source, Predicate<Player> active, BiPredicate<Player, LivingEntity> canHit,
                             BiPredicate<Player, Location> inArea, Supplier<BlockMutationTracker> mutations) {
        this.source = source;
        this.active = active;
        this.canHit = canHit;
        this.inArea = inArea;
        this.mutations = mutations;
    }

    static String normalizeId(String id) {
        return LegacyCustomItems.normalizeNamespace(id.strip().toLowerCase(Locale.ROOT));
    }

    static String vanillaEffectId(String raw) {
        String id = raw.strip().replaceFirst("(?<=\\d)[bBsS]$", "");
        if (id.matches("\\d+")) {
            int index = Integer.parseInt(id);
            if (index > 0 && index < VANILLA.length) return "minecraft:" + VANILLA[index];
            return null;
        }
        if (id.matches("[a-z0-9_]+")) return "minecraft:" + id;
        return id.matches("minecraft:[a-z0-9_]+") ? id : null;
    }

    public static void mark(ItemStack item, String id) {
        item.editPersistentDataContainer(tags -> tags.set(ITEM, PersistentDataType.STRING, normalizeId(id)));
    }

    static String itemId(ItemStack item) {
        if (item == null || item.isEmpty()) return "";
        String value = item.getPersistentDataContainer().get(ITEM, PersistentDataType.STRING);
        return value == null ? "" : value;
    }

    static Definitions read(LegacyPackSource.Table source) throws IOException {
        Reader reader = new Reader(source);
        var inventory = reader.effects("in_inventory");
        var armor = reader.effects("wearing_armour");
        var hit = reader.effects("hitting_entity_to_entity");
        var food = reader.food();
        var pulses = reader.effects("held");
        var taps = reader.effects("right_click");
        var held = reader.commands("command_held");
        var worn = reader.commands("command_wearing_armour");
        var clicked = reader.commands("command_right_click");
        var projectiles = reader.projectiles();
        return new Definitions(inventory, armor, hit, food, pulses, taps, held, worn, clicked, projectiles,
                List.copyOf(reader.notes), reader.files == 0 ? "" : HexFormat.of().formatHex(reader.digest.digest()));
    }

    private static final class Reader {
        private final LegacyPackSource.Table source;
        private final Set<String> notes = new LinkedHashSet<>();
        private final MessageDigest digest;
        private int files;

        Reader(LegacyPackSource.Table source) {
            this.source = source;
            try {this.digest = MessageDigest.getInstance("SHA-256");}
            catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
        }

        private List<String[]> rows(String file) throws IOException {
            byte[] bytes = source.asset(file);
            if (bytes == null) return List.of();
            files++;
            digest.update(file.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            try {digest.update(MessageDigest.getInstance("SHA-256").digest(bytes));}
            catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
            return LegacyLuckyBlockParser.decodeLines(bytes).stream().map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("/") && !line.startsWith("#"))
                    .map(line -> line.split("_____", -1)).toList();
        }

        Map<String, List<Effect>> effects(String table) throws IOException {
            Map<String, List<Effect>> result = new HashMap<>();
            for (String[] row : rows("config/item_effects/" + table + ".txt")) {
                String id = normalizeId(row[0]);
                if (row.length < 8 || !supportedFilter(row)) {
                    notes.add("Unsupported legacy item effect filter for " + id);
                    continue;
                }
                add(result, id, effect(row[3], row[4], row[5], row[6]));
            }
            return freeze(result);
        }

        Map<String, List<Effect>> food() throws IOException {
            Map<String, List<Effect>> result = new HashMap<>();
            for (String[] row : rows("config/item_additions/foods.txt")) {
                for (int i = 8; i < row.length; i++) {
                    var parts = FOOD.matcher(row[i].strip());
                    if (parts.matches()) {
                        add(result, normalizeId("lootplusplus:" + row[0]), effect(parts.group(1), parts.group(2), parts.group(3), parts.group(4)));
                    } else if (!row[i].isBlank()) notes.add("Unsupported legacy food effect for lootplusplus:" + row[0]);
                }
            }
            return freeze(result);
        }

        Map<String, List<CommandEffect>> commands(String table) throws IOException {
            Map<String, List<CommandEffect>> result = new HashMap<>();
            for (String[] row : rows("config/item_effects/" + table + ".txt")) {
                if (row.length < 5 || !supportedFilter(row)) continue;
                String id = normalizeId(row[0]);
                try {
                    double chance = chance(row[3]);
                    String text = row[4].strip();
                    var self = SELF_EFFECT.matcher(text);
                    var area = AREA_EFFECT.matcher(text);
                    var kill = AREA_KILL.matcher(text);
                    if (self.matches()) {
                        Effect effect = effect(self.group(1), seconds(self.group(2)), self.group(3), "1");
                        if (effect != null) add(result, id, new CommandEffect(effect, 0, chance, false));
                    } else if (area.matches()) {
                        Effect effect = area.group(2).equals("clear") ? new Effect("clear", 0, 0, 1)
                                : effect(area.group(3), seconds(area.group(4)), area.group(5), "1");
                        if (effect != null) add(result, id, new CommandEffect(effect, number(area.group(1), 1, 50), chance, false));
                    } else if (kill.matches()) {
                        add(result, id, new CommandEffect(null, number(kill.group(1), 1, 50), chance, true));
                    } else notes.add("Unsupported legacy item command for " + id);
                } catch (IllegalArgumentException exception) {
                    notes.add("Invalid legacy item command for " + id);
                }
            }
            return freeze(result);
        }

        Map<String, List<Impact>> projectiles() throws IOException {
            Map<String, List<Impact>> result = new HashMap<>();
            for (String[] row : rows("config/item_additions/thrown.txt")) {
                if (row.length < 9 || row[8].isBlank()) continue;
                String id = normalizeId("lootplusplus:" + row[0]);
                var impacts = new LinkedHashSet<Impact>();
                // The legacy teleport uses an invisible marker entity and then teleports to it.
                if (row[8].contains("tp @p @e[name=somewhere]") && row[8].contains("summon Endermite")) {
                    impacts.add(new Impact(Kind.TELEPORT, 0, 0, 0, 0, null, null, 1));
                } else for (String part : row[8].split("%%%%%")) {
                    try {
                        Impact impact = impact(part.strip());
                        if (impact == null) notes.add("Unsupported legacy projectile action for " + id);
                        else impacts.add(impact);
                    } catch (IllegalArgumentException exception) {notes.add("Invalid legacy projectile action for " + id);}
                }
                if (!impacts.isEmpty()) result.put(id, List.copyOf(impacts));
            }
            return Map.copyOf(result);
        }

        Effect effect(String rawId, String duration, String amplifier, String probability) {
            String id = rawId.strip();
            try {
                if (id.matches("\\d+")) {
                    int index = number(id, 1, VANILLA.length - 1);
                    id = "minecraft:" + VANILLA[index];
                }
                if (!id.startsWith("minecraft:") && !(id.startsWith("potioncore:") && MOD_EFFECTS.contains(id.substring("potioncore:".length())))) {
                    notes.add("Unsupported legacy item effect " + id);
                    return null;
                }
                if (NamespacedKey.fromString(id) == null) throw new IllegalArgumentException();
                return new Effect(id, number(duration, 1, 120_000), number(amplifier, 0, 255), chance(probability));
            } catch (IllegalArgumentException exception) {
                notes.add("Invalid legacy item effect " + id);
                return null;
            }
        }

        private static boolean supportedFilter(String[] row) {
            return row[1].equals("-1") && (row[2].equals("{}") || row[2].equals("{]") || row[2].isBlank());
        }
    }

    private static Impact impact(String value) {
        var lightning = LIGHTNING.matcher(value);
        if (lightning.matches()) return new Impact(Kind.LIGHTNING, offset(lightning.group(2)), offset(lightning.group(3)), offset(lightning.group(4)), 0, null, null, chance(lightning.group(1)));
        var summon = SUMMON.matcher(value);
        if (summon.matches()) {
            String entity = entity(summon.group(2));
            if (entity == null) return null;
            return new Impact(Kind.SUMMON, offset(summon.group(3)), offset(summon.group(4)), offset(summon.group(5)), 0, null, entity, chance(summon.group(1)));
        }
        var block = PLACEMENT.matcher(value);
        if (block.matches()) {
            Material material = material(block.group(5));
            if (material == null) return null;
            return new Impact(Kind.BLOCK, offset(block.group(2)), offset(block.group(3)), offset(block.group(4)), 0, material, null, chance(block.group(1)));
        }
        var kill = KILL.matcher(value);
        if (kill.matches()) return new Impact(Kind.DEATH, 0, 0, 0, number(kill.group(2), 1, 50), null, null, chance(kill.group(1)));
        var fireball = FIREBALL.matcher(value);
        if (fireball.matches()) return new Impact(Kind.FIREBALL, 0, 0, 0, Math.min(8, number(fireball.group(1), 0, 1000)), null, null, 1);
        return null;
    }

    private static String entity(String legacy) {
        String normalized = legacy.strip().replaceAll("(?<=[a-z0-9])(?=[A-Z])", "_").toLowerCase(Locale.ROOT);
        String name = ENTITY_ALIASES.getOrDefault(normalized, normalized);
        try {return EntityType.valueOf(name.toUpperCase(Locale.ROOT)).name();}
        catch (IllegalArgumentException exception) {
            EntityType type = EntityType.fromName(name);
            return type == null || type == EntityType.PLAYER || type.getEntityClass() == null ? null : type.name();
        }
    }

    private static Material material(String name) {
        String cleaned = name.strip().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("minecraft:")) cleaned = cleaned.substring("minecraft:".length());
        int data = cleaned.indexOf(':');
        if (data >= 0) cleaned = cleaned.substring(0, data);
        if (cleaned.equals("air") || cleaned.equals("cave_air")) return null;
        return Material.getMaterial(cleaned.toUpperCase(Locale.ROOT));
    }

    private static int offset(String offset) {return offset == null || offset.equals("~") ? 0 : number(offset.substring(1), -32, 32);}

    private static double chance(String source) {
        double result = Double.parseDouble(source.strip());
        if (!Double.isFinite(result) || result < 0) throw new IllegalArgumentException();
        return Math.min(1, result);
    }

    private static int number(String source, int min, int max) {
        int value = Integer.parseInt(source.strip());
        if (value < min || value > max) throw new IllegalArgumentException();
        return value;
    }

    private static String seconds(String value) {return Integer.toString(number(value, 1, 6000) * 20);}

    private static <V> void add(Map<String, List<V>> table, String id, V value) {
        if (value != null) table.computeIfAbsent(id, ignored -> new ArrayList<>()).add(value);
    }

    private static <V> Map<String, List<V>> freeze(Map<String, List<V>> table) {
        Map<String, List<V>> result = new LinkedHashMap<>();
        table.forEach((key, value) -> result.put(key, List.copyOf(value)));
        return Map.copyOf(result);
    }

    public void tick(Iterable<? extends Player> players) {
        tick++;
        Definitions definitions = source.get();
        if (tick % PULSE == 0 && definitions != Definitions.EMPTY) {
            for (Player player : players) {
                if (!active.test(player) || player.isDead()) continue;
                var inventory = player.getInventory();
                Set<String> stored = new HashSet<>();
                for (ItemStack item : inventory.getContents()) {
                    String id = itemId(item);
                    if (!id.isEmpty() && stored.add(id)) apply(definitions.inventory(), id, player, player, true);
                }
                Set<String> worn = new HashSet<>();
                for (ItemStack item : inventory.getArmorContents()) {
                    String id = itemId(item);
                    if (!id.isEmpty() && worn.add(id)) {
                        apply(definitions.armor(), id, player, player, true);
                        commands(definitions.worn(), id, player, true);
                    }
                }
                commands(definitions.held(), itemId(inventory.getItemInMainHand()), player, true);
                apply(definitions.pulses(), itemId(inventory.getItemInMainHand()), player, player, true);
            }
        }
        for (var states = ongoing.values().iterator(); states.hasNext();) {
            Ongoing state = states.next();
            if (!state.target.isValid() || state.target.isDead() || state.target instanceof Player player && !active.test(player)) {
                release(state);
                states.remove();
                continue;
            }
            for (Timed effect : List.copyOf(state.grants.keySet())) {
                if (state.grants.get(effect).ends() > tick) continue;
                state.grants.remove(effect);
                remove(state, effect);
            }
            if (state.grants.containsKey(Timed.DROWNING)) {
                if (state.target.isInWater()) state.drowningAir = state.target.getMaximumAir();
                else if (tick % PULSE == 0) {
                    state.drowningAir = Math.max(0, state.drowningAir - 30);
                    state.target.setRemainingAir(state.drowningAir);
                    if (state.drowningAir == 0) state.target.damage(2);
                }
            }
            if (state.grants.isEmpty()) states.remove();
        }
    }

    public void clear() {
        ongoing.values().forEach(this::release);
        ongoing.clear();
        tick = 0;
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer());
    }

    public void clearPlayer(Player player) {
        Ongoing state = ongoing.remove(player.getUniqueId());
        if (state != null) release(state);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void consume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (active.test(player)) apply(source.get().food(), itemId(event.getItem()), player, player, false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void interact(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (!active.test(player)) return;
        Definitions definitions = source.get();
        String id = itemId(event.getItem());
        apply(definitions.taps(), id, player, player, false);
        if (commands(definitions.clicked(), id, player, false)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void hit(EntityDamageByEntityEvent event) {
        if (applyingAreaDamage || !(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || !active.test(player) || !canHit.test(player, target)) return;
        apply(source.get().hit(), itemId(player.getInventory().getItemInMainHand()), player, target, false);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void projectile(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball projectile) || !(projectile.getShooter() instanceof Player player) || !active.test(player)) return;
        String id = itemId(projectile.getItem());
        Location location = event.getHitBlock() == null || event.getHitBlockFace() == null
                ? projectile.getLocation() : event.getHitBlock().getRelative(event.getHitBlockFace()).getLocation().add(.5, .2, .5);
        if (!inArea.test(player, location)) return;
        Definitions defs = source.get();
        if (event.getHitEntity() instanceof LivingEntity target && canHit.test(player, target)) apply(defs.hit(), id, player, target, false);
        for (Impact impact : defs.projectiles().getOrDefault(id, List.of())) if (roll(impact.chance())) impact(impact, player, location);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Ongoing state = ongoing.get(target.getUniqueId());
        if (state == null || target instanceof Player player && !active.test(player)) return;
        Grant vulnerable = state.grants.get(Timed.VULNERABILITY);
        if (vulnerable != null) event.setDamage(event.getDamage() * (1.2 + vulnerable.amplifier() * .2));
        Grant revival = state.grants.get(Timed.REVIVAL);
        if (revival != null && event.getFinalDamage() >= target.getHealth()) {
            state.grants.remove(Timed.REVIVAL);
            event.setCancelled(true);
            var health = target.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) target.setHealth(Math.min(health.getValue(), 4d * (revival.amplifier() + 1)));
        }
        Grant recoil = state.grants.get(Timed.RECOIL);
        if (!applyingAreaDamage && !event.isCancelled() && recoil != null && target instanceof Player player
                && event instanceof EntityDamageByEntityEvent attack) {
            var attacker = attack.getDamager();
            if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter) attacker = shooter;
            if (attacker instanceof LivingEntity victim && victim != player && canHit.test(player, victim)) {
                damage(player, victim, event.getFinalDamage() * Math.min(1, .15 * (recoil.amplifier() + 1)));
            }
        }
    }

    private boolean commands(Map<String, List<CommandEffect>> table, String id, Player player, boolean passive) {
        var rows = table.getOrDefault(id, List.of());
        for (CommandEffect row : rows) {
            if (!roll(row.chance())) continue;
            if (row.radius() == 0) {
                effect(row.effect(), player, player, passive);
                continue;
            }
            if (row.effect() != null && row.effect().id().equals("clear")) clearPotions(player);
            for (LivingEntity target : targets(player, player.getLocation(), row.radius())) {
                if (row.kill()) damage(player, target, 2048);
                else if (row.effect().id().equals("clear")) clearPotions(target);
                else effect(row.effect(), player, target, passive);
            }
        }
        return !rows.isEmpty();
    }

    private void apply(Map<String, List<Effect>> table, String id, Player source, LivingEntity target, boolean passive) {
        for (Effect effect : table.getOrDefault(id, List.of())) if (roll(effect.chance())) effect(effect, source, target, passive);
    }

    private static boolean roll(double chance) {return chance >= 1 || ThreadLocalRandom.current().nextDouble() < chance;}

    private void effect(Effect effect, Player source, LivingEntity target, boolean passive) {
        int duration = passive ? Math.max(PULSE + 5, effect.duration()) : effect.duration();
        int amplifier = effect.amplifier();
        if (effect.id().startsWith("minecraft:")) {
            var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT);
            PotionEffectType type = registry.get(NamespacedKey.fromString(effect.id()));
            if (type != null) {
                PotionEffect old = target.getPotionEffect(type);
                if (!passive || old == null || old.getAmplifier() < amplifier || old.getDuration() <= 5) {
                    target.addPotionEffect(new PotionEffect(type, duration, amplifier, false, !passive));
                }
            }
            return;
        }
        switch (effect.id()) {
            case "potioncore:flight" -> {if (target instanceof Player) grant(target, Timed.FLIGHT, duration, amplifier);}
            case "potioncore:reach" -> {if (target instanceof Player) grant(target, Timed.REACH, duration, amplifier);}
            case "potioncore:stepup" -> grant(target, Timed.STEP, duration, amplifier);
            case "potioncore:solidcore" -> grant(target, Timed.SOLID, duration, amplifier);
            case "potioncore:revival" -> grant(target, Timed.REVIVAL, duration, amplifier);
            case "potioncore:vulnerable" -> grant(target, Timed.VULNERABILITY, duration, amplifier);
            case "potioncore:drown" -> grant(target, Timed.DROWNING, duration, amplifier);
            case "potioncore:recoil" -> grant(target, Timed.RECOIL, duration, amplifier);
            case "potioncore:slowfall" -> target.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, duration, 0, false, !passive));
            case "potioncore:purity" -> target.removePotionEffect(PotionEffectType.WITHER);
            case "potioncore:antidote" -> target.removePotionEffect(PotionEffectType.POISON);
            case "potioncore:cure" -> target.getActivePotionEffects().stream()
                    .filter(potion -> potion.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL)
                    .forEach(potion -> target.removePotionEffect(potion.getType()));
            case "potioncore:fire" -> target.setFireTicks(Math.max(target.getFireTicks(), duration));
            case "potioncore:launch" -> target.setVelocity(target.getVelocity().setY(Math.min(5, 1.2 + amplifier * .2)));
            case "potioncore:rust" -> corrode(target);
            case "potioncore:disorganization" -> {
                if (target instanceof Player player) shuffle(player);
                else {
                    var confusion = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(NamespacedKey.minecraft("nausea"));
                    if (confusion != null) target.addPotionEffect(new PotionEffect(confusion, duration, 0, false, !passive));
                }
            }
            case "potioncore:spin" -> target.setRotation(target.getYaw() + 180, target.getPitch());
            case "potioncore:teleport" -> teleport(source, target, target.getLocation(), true);
            case "potioncore:burst" -> {
                var at = target.getLocation();
                for (LivingEntity victim : targets(source, at, 3)) if (victim != target) damage(source, victim, 4 + Math.min(6, amplifier) * 2);
            }
            default -> {}
        }
    }

    private void grant(LivingEntity target, Timed type, int duration, int level) {
        Ongoing state = ongoing.computeIfAbsent(target.getUniqueId(), id -> new Ongoing(target));
        Grant old = state.grants.get(type);
        int amplifier = old == null ? level : Math.max(old.amplifier(), level);
        long ends = old == null ? tick + duration : Math.max(old.ends(), tick + duration);
        state.grants.put(type, new Grant(ends, amplifier));
        if (old != null && old.amplifier() == amplifier) return;
        switch (type) {
            case FLIGHT -> {
                if (target instanceof Player player && !player.getAllowFlight()) {
                    player.setAllowFlight(true);
                    state.grantedFlight = true;
                }
            }
            case REACH -> {
                modifier(target, Attribute.BLOCK_INTERACTION_RANGE, type, Math.min(12, amplifier + 1));
                modifier(target, Attribute.ENTITY_INTERACTION_RANGE, type, Math.min(8, amplifier + 1));
            }
            case STEP -> modifier(target, Attribute.STEP_HEIGHT, type, .4);
            case SOLID -> modifier(target, Attribute.KNOCKBACK_RESISTANCE, type, Math.min(1, .2 * (amplifier + 1)));
            case DROWNING -> {if (old == null) state.drowningAir = target.getRemainingAir();}
            default -> {}
        }
    }

    private void release(Ongoing state) {for (Timed type : state.grants.keySet()) remove(state, type);}

    private void remove(Ongoing state, Timed type) {
        switch (type) {
            case FLIGHT -> {
                if (state.grantedFlight && state.target instanceof Player player) {
                    if (player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
                        player.setFlying(false);
                        player.setAllowFlight(false);
                    }
                    state.grantedFlight = false;
                }
            }
            case REACH -> {
                modifier(state.target, Attribute.BLOCK_INTERACTION_RANGE, type, 0);
                modifier(state.target, Attribute.ENTITY_INTERACTION_RANGE, type, 0);
            }
            case STEP -> modifier(state.target, Attribute.STEP_HEIGHT, type, 0);
            case SOLID -> modifier(state.target, Attribute.KNOCKBACK_RESISTANCE, type, 0);
            default -> {}
        }
    }

    private static void modifier(LivingEntity target, Attribute attribute, Timed type, double amount) {
        var state = target.getAttribute(attribute);
        if (state == null) return;
        NamespacedKey key = new NamespacedKey("katzegames", "legacy_effect/" + type.name().toLowerCase(Locale.ROOT));
        state.removeModifier(key);
        if (amount != 0) state.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void impact(Impact impact, Player player, Location origin) {
        Location at = origin.clone().add(impact.x(), impact.y(), impact.z());
        if (!inArea.test(player, at)) return;
        switch (impact.kind()) {
            case LIGHTNING -> {
                at.getWorld().strikeLightningEffect(at);
                for (LivingEntity target : targets(player, at, 2)) {
                    target.setFireTicks(Math.max(60, target.getFireTicks()));
                    damage(player, target, 5);
                }
            }
            case FIREBALL -> {
                at.getWorld().spawnParticle(org.bukkit.Particle.EXPLOSION, at, 1);
                at.getWorld().playSound(at, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1, 1);
                for (LivingEntity target : targets(player, at, Math.max(1, impact.power()))) damage(player, target, impact.power() * 3d);
            }
            case BLOCK -> {
                BlockMutationTracker tracker = mutations.get();
                if (tracker != null) tracker.place(at.getBlock(), impact.material().createBlockData());
            }
            case TELEPORT -> teleport(player, player, at, false);
            case DEATH -> {for (LivingEntity target : targets(player, at, impact.power())) damage(player, target, 2048);}
            case SUMMON -> {
                EntityType type = EntityType.valueOf(impact.entity());
                if (type != null) at.getWorld().spawnEntity(at, type);
            }
        }
    }

    private List<LivingEntity> targets(Player source, Location location, int radius) {
        return location.getWorld().getNearbyEntities(location, radius, radius, radius, entity ->
                        entity instanceof LivingEntity target && target != source && canHit.test(source, target)
                                && inArea.test(source, target.getLocation()) && target.getLocation().distanceSquared(location) <= (long) radius * radius)
                .stream().map(LivingEntity.class::cast).limit(64).toList();
    }

    private void damage(Player source, LivingEntity target, double amount) {
        applyingAreaDamage = true;
        try {target.damage(amount, source);} finally {applyingAreaDamage = false;}
    }

    private void teleport(Player source, LivingEntity target, Location origin, boolean random) {
        for (int attempt = 0; attempt < (random ? 16 : 3); attempt++) {
            var rng = ThreadLocalRandom.current();
            Location candidate = origin.clone().add(random ? rng.nextInt(-6, 7) : 0, random ? rng.nextInt(-2, 3) : attempt, random ? rng.nextInt(-6, 7) : 0);
            if (!inArea.test(source, candidate)) continue;
            Block feet = candidate.getBlock();
            if (!feet.isPassable() || !feet.getRelative(0, 1, 0).isPassable() || !feet.getRelative(0, -1, 0).getType().isSolid()) continue;
            candidate.setYaw(target.getYaw());
            candidate.setPitch(target.getPitch());
            target.teleport(candidate);
            return;
        }
    }

    private static void shuffle(Player player) {
        var inventory = player.getInventory();
        var items = java.util.Arrays.asList(inventory.getStorageContents());
        Collections.shuffle(items);
        inventory.setStorageContents(items.toArray(ItemStack[]::new));
    }

    private static void corrode(LivingEntity target) {
        var equipment = target.getEquipment();
        if (equipment == null) return;
        for (EquipmentSlot slot : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            ItemStack stack = equipment.getItem(slot);
            if (stack.isEmpty() || stack.getType().name().contains("GOLD") || !(stack.getItemMeta() instanceof Damageable damage) || damage.isUnbreakable()) continue;
            equipment.setItem(slot, stack.damage(4, target));
        }
    }

    private static void clearPotions(LivingEntity target) {
        target.getActivePotionEffects().forEach(effect -> target.removePotionEffect(effect.getType()));
    }
}
