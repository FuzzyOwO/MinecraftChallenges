package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.game.entry.GameEntryService;
import gg.itzkatze.katze.game.entry.SavedGamePlayerState;
import gg.itzkatze.katze.level.LevelStore;
import gg.itzkatze.katze.luckyjump.arena.SpawnSelector;
import gg.itzkatze.katze.luckyjump.loot.DeathLootPlacement;
import gg.itzkatze.katze.spectator.SpectatorManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

final class LuckyJumpCombatOperations {

    private final LuckyJumpGame game;
    private final SpawnSelector selector = new SpawnSelector();

    LuckyJumpCombatOperations(LuckyJumpGame game) {this.game = game;}

    private static void clearInventory(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.setItemOnCursor(null);
    }

    private static List<ItemStack> currentItems(Player player) {
        List<ItemStack> items = new ArrayList<>(Arrays.asList(player.getInventory().getContents()));
        items.add(player.getItemOnCursor());
        return items;
    }

    private static SpawnSelector.Point point(Location location) {return new SpawnSelector.Point(location.getX(), location.getY(), location.getZ());}

    private static boolean occupied(SpawnSelector.Point spawn, List<SpawnSelector.Point> players) {
        return players.stream().anyMatch(player -> spawn.distanceSquared(player) < 4);
    }

    private static boolean hazard(Material type) {
        return type == Material.FIRE || type == Material.SOUL_FIRE || type == Material.CACTUS || type == Material.MAGMA_BLOCK
                || type == Material.CAMPFIRE || type == Material.SOUL_CAMPFIRE || type == Material.SWEET_BERRY_BUSH
                || type == Material.POWDER_SNOW;
    }

    boolean death(Player player, UUID incident) {
        UUID id = player.getUniqueId();
        Player killer = player.getKiller();
        if (!game.match.arenaDeath(id, incident, killer == null ? null : killer.getUniqueId())) {
            LuckyJumpParticipant participant = game.match.participant(id);
            return participant != null && participant.alive();
        }
        LuckyJumpParticipant participant = game.match.participant(id);
        LuckyJumpParticipant credited = killer == null ? null : game.match.participant(killer.getUniqueId());
        if (credited != null && credited != participant && !credited.sideId().equals(participant.sideId())) LevelStore.get().grant(killer, 25);
        if (participant.alive()) {
            game.pendingRespawn.add(id);
            game.respawnOperations.putIfAbsent(id, new LuckyJumpGame.RespawnOperation(incident, null));
        } else {
            capture(incident, player.getLocation(), currentItems(player));
            clearInventory(player);
            SpectatorManager.eliminate(id);
        }
        LuckyJumpGame.saveRequested();
        return participant.alive();
    }

    void respawn(PlayerRespawnEvent event, UUID incident) {
        if (game.match == null) return;
        LuckyJumpParticipant participant = game.match.participant(event.getPlayer().getUniqueId());
        if (participant == null || (!game.combat() && (game.match.phase() != LuckyJumpMatch.Phase.RESULTS || participant.alive()))) return;
        event.setRespawnLocation(game.worlds.lootFallback());
        if (participant.alive()) game.pendingRespawn.add(participant.playerId());
        else {
            UUID round = game.match.roundId();
            UUID playerId = participant.playerId();
            Bukkit.getScheduler().runTask(
                    gg.itzkatze.katze.KatzeGames.get(), () -> {
                        Player player = Bukkit.getPlayer(playerId);
                        if (game.match != null && game.match.roundId().equals(round) && player != null && !game.match.participant(playerId).alive()) {
                            SpectatorManager.enterSpectatorMode(player);
                        }
                    }
            );
        }
    }

    void forfeit(UUID id, UUID incident) {
        if (!game.match.forfeit(id, incident)) return;
        Player player = Bukkit.getPlayer(id);
        SavedGamePlayerState saved = GameEntryService.get().snapshot().savedStates().get(id);
        List<ItemStack> items;
        if (saved != null) items = saved.takeGameplayItems();
        else if (player != null) items = currentItems(player);
        else items = List.of();
        ItemStack pendingReward = game.takePendingFinisher(id);
        if (pendingReward != null) {
            items = new ArrayList<>(items);
            items.add(pendingReward);
        }
        Location location = player != null && game.worlds.arenaWorld().equals(player.getWorld()) ? player.getLocation() : game.worlds.lootFallback();
        capture(incident, location, items);
        if (player != null && game.worlds.arenaWorld().equals(player.getWorld())) {
            clearInventory(player);
        }
        game.pendingRespawn.remove(id);
        game.respawnOperations.remove(id);
        game.protection.remove(id);
        SpectatorManager.eliminate(id);
        LuckyJumpGame.saveRequested();
    }

    Optional<Location> recoveryDestination(UUID id, Location saved) {
        if (game.worlds.arenaWorld().equals(saved.getWorld()) && safe(saved)) return Optional.of(saved);
        List<SpawnSelector.Point> spawns = new ArrayList<>();
        List<SpawnSelector.Point> living = new ArrayList<>();
        Set<Integer> unavailable = new HashSet<>(game.reserved);
        for (LuckyJumpParticipant other : game.match.participants()) {
            Player online = Bukkit.getPlayer(other.playerId());
            if (!other.playerId().equals(id) && other.alive() && online != null && !online.isDead()
                    && game.worlds.arenaWorld().equals(online.getWorld()) && game.participant(online)) living.add(point(online.getLocation()));
        }
        for (int i = 0; i < game.arena.spawns().size(); i++) {
            Location location = game.worlds.arenaSpawn(i);
            SpawnSelector.Point candidate = point(location);
            spawns.add(candidate);
            if (!safe(location) || occupied(candidate, living)) unavailable.add(i);
        }
        OptionalInt choice = selector.choose(spawns, living, unavailable);
        return choice.isPresent() ? Optional.of(game.worlds.arenaSpawn(choice.getAsInt())) : Optional.empty();
    }

    void processRespawns() {
        game.reserved.clear();
        if (!game.running() || !game.combat()) return;
        List<SpawnSelector.Point> spawns = new ArrayList<>();
        for (int i = 0; i < game.arena.spawns().size(); i++) spawns.add(point(game.worlds.arenaSpawn(i)));
        for (LuckyJumpParticipant participant : game.match.participants()) {
            UUID id = participant.playerId();
            if (!game.pendingRespawn.contains(id) || !participant.alive()) continue;
            Player player = Bukkit.getPlayer(id);
            if (player == null || player.isDead()) continue;
            List<SpawnSelector.Point> living = new ArrayList<>();
            for (LuckyJumpParticipant other : game.match.participants()) {
                if (other.playerId().equals(id) || !other.alive() || game.pendingRespawn.contains(other.playerId())) continue;
                Player online = Bukkit.getPlayer(other.playerId());
                if (online != null && !online.isDead() && game.worlds.arenaWorld().equals(online.getWorld()) && game.participant(online))
                    living.add(point(online.getLocation()));
            }
            Set<Integer> unavailable = new HashSet<>(game.reserved);
            for (int index = 0; index < spawns.size(); index++) {
                Location location = game.worlds.arenaSpawn(index);
                if (!safe(location) || occupied(spawns.get(index), living)) unavailable.add(index);
            }
            LuckyJumpGame.RespawnOperation operation = game.respawnOperations.get(id);
            if (operation == null) continue;
            Integer selected = operation.spawnIndex();
            if (selected != null && unavailable.contains(selected)) selected = null;
            if (selected == null) {
                OptionalInt choice = selector.choose(spawns, living, unavailable);
                if (choice.isEmpty()) {
                    game.protection.put(id, 2);
                    continue;
                }
                selected = choice.getAsInt();
                operation = new LuckyJumpGame.RespawnOperation(operation.incidentId(), selected);
                game.respawnOperations.put(id, operation);
                try {game.challenge.recovery.save();} catch (RuntimeException failure) {
                    game.protection.put(id, 2);
                    continue;
                }
            }
            int index = selected;
            game.reserved.add(index);
            if (!player.teleport(game.worlds.arenaSpawn(index))) {
                game.protection.put(id, 2);
                continue;
            }
            player.setFireTicks(0);
            player.setFallDistance(0);
            player.setVelocity(new Vector());
            player.setHealth(Math.min(20, player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
            player.setFoodLevel(20);
            player.setSaturation(20);
            game.pendingRespawn.remove(id);
            game.respawnOperations.remove(id);
            game.protection.put(id, 60);
            LuckyJumpGame.saveRequested();
        }
    }

    void placePendingLoot() {
        game.lootReservations.removeIf(pos -> !game.blocks.isProtected(game.worlds.arenaWorld().getBlockAt(pos.x(), pos.y(), pos.z())));
        for (UUID incident : List.copyOf(game.pendingLoot.keySet())) {
            LuckyJumpGame.PendingLoot pending = game.pendingLoot.get(incident);
            Optional<DeathLootPlacement.BlockPosition> position = DeathLootPlacement.find(pending.location(), game.arena, game.lootReservations);
            if (position.isEmpty()) continue;
            DeathLootPlacement.BlockPosition cell = position.get();
            game.lootReservations.add(cell);
            Block block = game.worlds.arenaWorld().getBlockAt(cell.x(), cell.y(), cell.z());
            if (!game.blocks.registerDeathBlock(block, pending.lootId())) continue;
            block.setType(Material.SPONGE, false);
            game.pendingLoot.remove(incident);
            LuckyJumpGame.saveRequested();
        }
    }

    private void capture(UUID incident, Location location, List<ItemStack> items) {
        UUID lootId = game.deathLoot.create(incident, items);
        game.pendingLoot.putIfAbsent(incident, new LuckyJumpGame.PendingLoot(lootId, location.clone()));
    }

    private boolean safe(Location location) {
        Block feet = location.getBlock(), head = feet.getRelative(0, 1, 0), floor = feet.getRelative(0, -1, 0);
        Material type = floor.getType();
        return game.worlds.withinBounds(feet) && game.worlds.withinBounds(head) && feet.isPassable() && head.isPassable()
                && !feet.isLiquid() && !head.isLiquid() && !hazard(feet.getType()) && !hazard(head.getType()) && !floor.isPassable() && !floor.isLiquid()
                && type != Material.MAGMA_BLOCK && type != Material.CACTUS && type != Material.CAMPFIRE && type != Material.SOUL_CAMPFIRE;
    }

}
