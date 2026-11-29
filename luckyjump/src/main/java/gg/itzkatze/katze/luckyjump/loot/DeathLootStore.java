package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class DeathLootStore {

    private final Map<UUID, UUID> incidents = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> loot = new LinkedHashMap<>();
    private boolean restored;

    public DeathLootStore() {}

    public DeathLootStore(Map<UUID, UUID> savedIncidents, Map<UUID, List<ItemStack>> savedLoot) {
        Objects.requireNonNull(savedIncidents);
        Objects.requireNonNull(savedLoot);
        if (savedIncidents.containsKey(null) || savedIncidents.containsValue(null)
                || new HashSet<>(savedIncidents.values()).size() != savedIncidents.size()
                || !savedIncidents.values().containsAll(savedLoot.keySet())) {
            throw new IllegalArgumentException("Invalid death-loot ownership snapshot");
        }
        incidents.putAll(savedIncidents);
        savedLoot.forEach((id, items) -> loot.put(id, copy(Objects.requireNonNull(items))));
    }

    private static List<ItemStack> copy(List<ItemStack> source) {
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack item : source) copy.add(item == null ? null : item.clone());
        return Collections.unmodifiableList(copy);
    }

    public UUID create(UUID incidentId, List<ItemStack> items) {
        Objects.requireNonNull(incidentId, "incidentId");
        Objects.requireNonNull(items, "items");
        UUID existing = incidents.get(incidentId);
        if (existing != null) return existing;
        UUID lootId = UUID.randomUUID();
        incidents.put(incidentId, lootId);
        loot.put(lootId, copy(items));
        return lootId;
    }

    public Optional<List<ItemStack>> consume(UUID lootId) {
        List<ItemStack> contents = loot.remove(lootId);
        return contents == null ? Optional.empty() : Optional.of(copy(contents));
    }

    public Map<UUID, List<ItemStack>> snapshot() {
        Map<UUID, List<ItemStack>> copy = new LinkedHashMap<>();
        loot.forEach((id, items) -> copy.put(id, copy(items)));
        return Collections.unmodifiableMap(copy);
    }

    public Map<UUID, UUID> incidents() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(incidents));
    }

    public boolean canRestore() {return !restored && incidents.isEmpty() && loot.isEmpty();}

    public void restore(Map<UUID, UUID> savedIncidents, Map<UUID, List<ItemStack>> savedLoot) {
        if (!canRestore()) throw new IllegalStateException("Death loot can only be restored once into an empty store");
        Objects.requireNonNull(savedIncidents);
        Objects.requireNonNull(savedLoot);
        if (savedIncidents.containsKey(null) || savedIncidents.containsValue(null) || savedLoot.containsKey(null)
                || new HashSet<>(savedIncidents.values()).size() != savedIncidents.size()
                || !savedIncidents.values().containsAll(savedLoot.keySet())) throw new IllegalArgumentException("Invalid death loot ownership");
        Map<UUID, List<ItemStack>> copied = new LinkedHashMap<>();
        savedLoot.forEach((id, items) -> copied.put(id, copy(Objects.requireNonNull(items))));
        incidents.putAll(savedIncidents);
        loot.putAll(copied);
        restored = true;
    }

}
