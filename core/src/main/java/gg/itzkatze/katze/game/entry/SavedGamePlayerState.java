package gg.itzkatze.katze.game.entry;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.attribute.Attribute;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class SavedGamePlayerState {

    private static final int LEGACY_INVENTORY_SIZE = 41;
    int version = 1;
    String gameMode;
    int inventorySize = LEGACY_INVENTORY_SIZE;
    List<String> inventory;
    List<String> cursor;
    List<Effect> effects;
    double health;
    boolean wasDead;
    double absorption;
    int food;
    float saturation;
    float exhaustion;
    int level;
    float experience;
    int totalExperience;
    int fireTicks;
    int air;
    int freezeTicks;
    int timeSinceRest;
    int selectedSlot;
    String world;
    double x;
    double y;
    double z;
    float yaw;
    float pitch;

    public static SavedGamePlayerState capture(Player player) {
        return capture(player, player.getLocation());
    }

    static SavedGamePlayerState capture(Player player, Location location) {
        SavedGamePlayerState data = new SavedGamePlayerState();
        data.gameMode = player.getGameMode().name();
        data.inventorySize = player.getInventory().getSize();
        data.inventory = encode(player.getInventory().getContents());
        data.cursor = encode(new ItemStack[]{player.getItemOnCursor()});
        data.effects = player.getActivePotionEffects().stream().map(effect -> new Effect(
                effect.getType().getKey().toString(), effect.getDuration(), effect.getAmplifier(),
                effect.isAmbient(), effect.hasParticles(), effect.hasIcon()
        )).toList();
        data.health = player.getHealth();
        data.wasDead = data.health == 0;
        data.absorption = player.getAbsorptionAmount();
        data.food = player.getFoodLevel();
        data.saturation = player.getSaturation();
        data.exhaustion = player.getExhaustion();
        data.level = player.getLevel();
        data.experience = player.getExp();
        data.totalExperience = player.getTotalExperience();
        data.fireTicks = player.getFireTicks();
        data.air = player.getRemainingAir();
        data.freezeTicks = player.getFreezeTicks();
        data.timeSinceRest = player.getStatistic(Statistic.TIME_SINCE_REST);
        data.selectedSlot = player.getInventory().getHeldItemSlot();
        data.world = location.getWorld().getKey().toString();
        data.x = location.getX();
        data.y = location.getY();
        data.z = location.getZ();
        data.yaw = location.getYaw();
        data.pitch = location.getPitch();
        return data;
    }

    static List<String> encode(ItemStack[] contents) {
        List<String> result = new ArrayList<>(contents.length);
        for (ItemStack item : contents)
            result.add(item == null || item.isEmpty() ? null
                    : Base64.getEncoder().encodeToString(item.serializeAsBytes()));
        return result;
    }

    static ItemStack[] decode(List<String> contents) {
        return contents.stream().map(item -> item == null ? null
                : ItemStack.deserializeBytes(Base64.getDecoder().decode(item))).toArray(ItemStack[]::new);
    }

    void validate() {
        if (version != 1) throw new IllegalStateException("Unsupported saved player state version: " + version);
        if (inventorySize < LEGACY_INVENTORY_SIZE || inventory == null || inventory.size() != inventorySize) {
            throw new IllegalStateException("Invalid saved player inventory: expected " + inventorySize
                    + " slots, got " + (inventory == null ? "none" : inventory.size()));
        }
        if (gameMode == null || cursor == null || cursor.size() != 1 || effects == null
                || world == null || world.isBlank() || !Double.isFinite(health) || health < 0 || (health == 0 && !wasDead) || (health > 0 && wasDead) || !Double.isFinite(absorption)
                || absorption < 0 || food < 0 || food > 20 || !Float.isFinite(saturation) || !Float.isFinite(exhaustion)
                || level < 0 || !Float.isFinite(experience) || experience < 0 || experience > 1
                || selectedSlot < 0 || selectedSlot > 8 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalStateException("Incomplete saved player state");
        }
        for (Effect effect : effects) if (effect == null || effect.type == null) throw new IllegalStateException("Invalid saved potion effect");
    }

    public boolean wasDead() { return wasDead; }

    double healthForRestore(double maximum) {
        if (!Double.isFinite(maximum) || maximum <= 0) throw new IllegalStateException("Invalid maximum health");
        return wasDead ? maximum : Math.min(health, maximum);
    }

    public Location savedLocation() {
        validate();
        World destination = Bukkit.getWorld(NamespacedKey.fromString(world));
        if (destination == null) throw new IllegalStateException("Missing loadout world: " + world);
        return new Location(destination, x, y, z, yaw, pitch);
    }

    public List<ItemStack> takeGameplayItems() {
        validate();
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : decode(inventory)) if (item != null) items.add(item);
        for (ItemStack item : decode(cursor)) if (item != null) items.add(item);
        inventory = new ArrayList<>(java.util.Collections.nCopies(inventorySize, null));
        cursor = new ArrayList<>(java.util.Collections.nCopies(1, null));
        return items;
    }

    public void restore(Player player) {
        restore(player, null, () -> true);
    }

    void restore(Player player, Location target, BooleanSupplier valid) {
        validate();
        World destination = target == null ? Bukkit.getWorld(NamespacedKey.fromString(world)) : target.getWorld();
        if (destination == null) throw new IllegalStateException("Missing loadout world: " + world);
        Location location = target == null ? new Location(destination, x, y, z, yaw, pitch) : target;
        ItemStack[] contents = decode(inventory);
        ItemStack cursorItem = decode(cursor)[0];
        GameMode mode = GameMode.valueOf(gameMode);
        List<PotionEffect> restoredEffects = new ArrayList<>();
        for (Effect effect : effects) {
            PotionEffectType type = Registry.POTION_EFFECT_TYPE.get(NamespacedKey.fromString(effect.type));
            if (type == null) throw new IllegalStateException("Unknown saved potion effect: " + effect.type);
            restoredEffects.add(new PotionEffect(type, effect.duration, effect.amplifier, effect.ambient, effect.particles, effect.icon));
        }
        if (!player.teleport(location)) {
            throw new IllegalStateException("Saved player location rejected");
        }
        if (!valid.getAsBoolean()) throw new IllegalStateException("Saved player admission invalidated");
        player.closeInventory();
        player.setGameMode(mode);
        player.setItemOnCursor(null);
        player.getInventory().setContents(contents);
        player.setItemOnCursor(cursorItem);
        player.getInventory().setHeldItemSlot(selectedSlot);
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        restoredEffects.stream().filter(effect -> !wasDead || effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL).forEach(player::addPotionEffect);
        if (wasDead) {
            player.setHealth(healthForRestore(player.getAttribute(Attribute.MAX_HEALTH).getValue()));
            player.setFallDistance(0);
        } else player.setHealth(health);
        player.setAbsorptionAmount(absorption);
        player.setFoodLevel(wasDead ? 20 : food);
        player.setSaturation(wasDead ? 20 : saturation);
        player.setExhaustion(wasDead ? 0 : exhaustion);
        player.setLevel(level);
        player.setExp(experience);
        player.setTotalExperience(totalExperience);
        player.setFireTicks(wasDead ? 0 : fireTicks);
        player.setRemainingAir(air);
        player.setFreezeTicks(wasDead ? 0 : freezeTicks);
        player.setStatistic(Statistic.TIME_SINCE_REST, timeSinceRest);
    }

    private record Effect(String type, int duration, int amplifier, boolean ambient, boolean particles, boolean icon) {}

}
