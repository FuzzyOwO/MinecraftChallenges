package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

public final class LuckyMobListener implements Listener {

    private final Map<UUID, Policy> policies = new HashMap<>();
    private boolean restored;

    private static List<ItemStack> copy(List<ItemStack> source) {
        List<ItemStack> result = new ArrayList<>(source.size());
        for (ItemStack item : source) result.add(item.clone());
        return List.copyOf(result);
    }

    public void register(LivingEntity entity, String policyId, List<ItemStack> drops) {
        Objects.requireNonNull(entity);
        Objects.requireNonNull(policyId);
        Objects.requireNonNull(drops);
        if (policyId.isBlank() || drops.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("Invalid custom mob drop policy");
        policies.put(entity.getUniqueId(), new Policy(policyId, copy(drops)));
    }

    public Map<UUID, String> policies() {
        Map<UUID, String> result = new HashMap<>();
        policies.forEach((id, policy) -> result.put(id, policy.id()));
        return Map.copyOf(result);
    }

    public Map<UUID, SavedPolicy> snapshot(Function<UUID, Entity> resolver) {
        Map<UUID, SavedPolicy> result = new HashMap<>();
        policies.forEach((id, policy) -> {
            Entity entity = resolver.apply(id);
            if (!(entity instanceof LivingEntity)) return;
            Location location = entity.getLocation();
            result.put(
                    id, new SavedPolicy(
                            entity.getWorld().getUID(), Math.floorDiv(location.getBlockX(), 16),
                            Math.floorDiv(location.getBlockZ(), 16), policy.id(), policy.drops()
                    )
            );
        });
        return Map.copyOf(result);
    }

    public void restore(Map<UUID, SavedPolicy> saved, Function<UUID, Entity> resolver) {
        if (restored || !policies.isEmpty()) throw new IllegalStateException("Custom mobs can only be restored once into empty state");
        Map<UUID, Policy> recovered = new HashMap<>();
        saved.forEach((id, policy) -> {
            Objects.requireNonNull(id);
            Objects.requireNonNull(policy);
            Entity entity = resolver.apply(id);
            if (entity == null) return;
            if (!(entity instanceof LivingEntity) || !id.equals(entity.getUniqueId()) || !policy.worldId().equals(entity.getWorld().getUID())) {
                throw new IllegalArgumentException("Saved custom mob identity mismatch: " + id);
            }
            recovered.put(id, new Policy(policy.id(), policy.drops()));
        });
        policies.putAll(recovered);
        restored = true;
    }

    public void forget(Entity entity) {policies.remove(entity.getUniqueId());}

    public void clear() {
        policies.clear();
        restored = false;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        Policy policy = policies.remove(event.getEntity().getUniqueId());
        if (policy == null) return;
        event.getDrops().clear();
        for (ItemStack drop : policy.drops()) event.getDrops().add(drop.clone());
        event.setDroppedExp(0);
    }

    public record SavedPolicy(UUID worldId, int chunkX, int chunkZ, String id, List<ItemStack> drops) {

        public SavedPolicy {
            Objects.requireNonNull(worldId);
            Objects.requireNonNull(drops);
            if (id == null || id.isBlank() || drops.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("Invalid custom mob drop policy");
            drops = copy(drops);
        }

        @Override
        public List<ItemStack> drops() {return copy(drops);}

    }

    private record Policy(String id, List<ItemStack> drops) {}

}
