package gg.itzkatze.katze.luckyjump.world;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class LuckyJumpProtectionListener implements Listener {

    private final BlockMutationTracker mutations;
    private final Predicate<World> owned;
    private final Predicate<Player> participant;
    private final BooleanSupplier running;
    private final BooleanSupplier racePhase;
    private final Predicate<Block> special;
    private final BiPredicate<Player, Block> open;
    private final TravelPermission travel;
    private final Set<UUID> correctingVehicles = new HashSet<>();

    public LuckyJumpProtectionListener(
            BlockMutationTracker mutations, Predicate<World> owned, Predicate<Player> participant,
            BooleanSupplier running, BooleanSupplier racePhase, Predicate<Block> special,
            BiPredicate<Player, Block> open, TravelPermission travel
    ) {
        this.mutations = Objects.requireNonNull(mutations);
        this.owned = Objects.requireNonNull(owned);
        this.participant = Objects.requireNonNull(participant);
        this.running = Objects.requireNonNull(running);
        this.racePhase = Objects.requireNonNull(racePhase);
        this.special = Objects.requireNonNull(special);
        this.open = Objects.requireNonNull(open);
        this.travel = Objects.requireNonNull(travel);
    }

    static boolean blocksRaceInventoryAction(boolean topSlot, String action) {
        if (action.startsWith("DROP_")) return false;
        if (!topSlot) return action.equals("MOVE_TO_OTHER_INVENTORY");
        return switch (action) {
            case "NOTHING", "PICKUP_ALL", "PICKUP_HALF", "PICKUP_ONE", "PICKUP_SOME", "MOVE_TO_OTHER_INVENTORY", "COLLECT_TO_CURSOR" -> false;
            default -> true;
        };
    }

    private boolean owns(Block block) {return owned.test(block.getWorld());}

    private boolean mayAct(Player player) {return running.getAsBoolean() && participant.test(player);}

    private boolean mayMutate(Block block, BlockMutationTracker.MutationCause cause) {
        return !owns(block) || running.getAsBoolean() && mutations.mayMutate(block, cause);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!owns(block)) return;
        if (!mayAct(event.getPlayer())) {
            event.setCancelled(true);
            return;
        }
        if (special.test(block)) {
            event.setCancelled(true);
            open.test(event.getPlayer(), block);
        } else if (!mutations.mayBreak(block)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!owns(block)) return;
        var drop = mutations.customDrop(block);
        if (drop != null) {
            var player = event.getPlayer();
            if (event.isDropItems() && player.getGameMode() != GameMode.CREATIVE) {
                var tool = player.getInventory().getItemInMainHand();
                boolean harvest = block.getType() == BlockMutationTracker.TRANSPARENT_CARRIER
                        ? drop.getType().createBlockData().isPreferredTool(tool) : !block.getDrops(tool, player).isEmpty();
                if (harvest) block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), drop);
            }
            event.setDropItems(false);
        }
        mutations.forget(block);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void placeBlock(BlockPlaceEvent event) {
        if (owns(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void chunkLoad(ChunkLoadEvent event) {
        if (owned.test(event.getWorld())) mutations.attachDisplays(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void chunkUnload(ChunkUnloadEvent event) {
        if (owned.test(event.getWorld())) mutations.detachDisplays(event.getChunk());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(EntityExplodeEvent event) {
        Block origin = event.getLocation().getBlock();
        event.blockList().removeIf(block -> !allowsBlast(origin, block));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(BlockExplodeEvent event) {
        if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.EXPLOSION)) {
            event.setCancelled(true);
            return;
        }
        event.blockList().removeIf(block -> !allowsBlast(event.getBlock(), block));
    }

    private boolean allowsBlast(Block origin, Block target) {
        return mayMutate(target, BlockMutationTracker.MutationCause.EXPLOSION)
                && (!racePhase.getAsBoolean() || !owns(origin) || mutations.inSamePlayArea(origin, target));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterExplosion(EntityExplodeEvent event) {event.blockList().stream().filter(this::owns).forEach(mutations::forget);}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterExplosion(BlockExplodeEvent event) {event.blockList().stream().filter(this::owns).forEach(mutations::forget);}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void burn(BlockBurnEvent event) {if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.FIRE)) event.setCancelled(true);}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ignite(BlockIgniteEvent event) {
        if (event.getIgnitingEntity() instanceof Player && owns(event.getBlock()) || !mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.FIRE))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void fertilize(BlockFertilizeEvent event) {
        if (event.getPlayer() != null && owns(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void fade(BlockFadeEvent event) {if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.PHYSICS)) event.setCancelled(true);}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void form(BlockFormEvent event) {if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.PHYSICS)) event.setCancelled(true);}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void spread(BlockSpreadEvent event) {if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.FIRE)) event.setCancelled(true);}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void flow(BlockFromToEvent event) {if (!mayMutate(event.getToBlock(), BlockMutationTracker.MutationCause.FLUID)) event.setCancelled(true);}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterFlow(BlockFromToEvent event) {if (owns(event.getToBlock())) mutations.markPlaced(event.getToBlock());}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterForm(BlockFormEvent event) {if (owns(event.getBlock())) mutations.markPlaced(event.getBlock());}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterSpread(BlockSpreadEvent event) {if (owns(event.getBlock())) mutations.markPlaced(event.getBlock());}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterBurn(BlockBurnEvent event) {if (owns(event.getBlock())) mutations.forget(event.getBlock());}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void entityChange(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Player && owns(event.getBlock()) || !mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.ENTITY))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        if (owns(event.getBlockClicked()) || owns(target)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bucketFill(PlayerBucketFillEvent event) {
        Block target = event.getBlockClicked();
        if (owns(target) && (!mayAct(event.getPlayer()) || !mayMutate(target, BlockMutationTracker.MutationCause.FLUID))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterBucketFill(PlayerBucketFillEvent event) {if (owns(event.getBlockClicked())) mutations.forget(event.getBlockClicked());}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void extend(BlockPistonExtendEvent event) {
        if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.PISTON) || !pistonAllowed(event.getBlocks(), event.getDirection())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent event) {
        if (!mayMutate(event.getBlock(), BlockMutationTracker.MutationCause.PISTON) || !pistonAllowed(event.getBlocks(), event.getDirection().getOppositeFace()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterExtend(BlockPistonExtendEvent event) {moveMutable(event.getBlocks(), event.getDirection());}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterRetract(BlockPistonRetractEvent event) {moveMutable(event.getBlocks(), event.getDirection().getOppositeFace());}

    private void moveMutable(List<Block> blocks, BlockFace direction) {
        List<Block> moved = blocks.stream().filter(this::owns).filter(mutations::isMutable).toList();
        moved.forEach(mutations::forget);
        moved.forEach(block -> mutations.markPlaced(block.getRelative(direction)));
    }

    private boolean pistonAllowed(List<Block> blocks, BlockFace direction) {
        for (Block block : blocks) {
            Block destination = block.getRelative(direction);
            if (!mayMutate(block, BlockMutationTracker.MutationCause.PISTON) || !mayMutate(destination, BlockMutationTracker.MutationCause.PISTON)) return false;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        if (owned.test(event.getPlayer().getWorld()) && !mayAct(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interactEntity(PlayerInteractEntityEvent event) {
        if (owned.test(event.getPlayer().getWorld()) && !mayAct(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drop(PlayerDropItemEvent event) {
        if (owned.test(event.getPlayer().getWorld()) && !mayAct(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && owned.test(player.getWorld()) && !mayAct(player)) event.setCancelled(true);
    }

    static boolean restrictedRaceInventory(String type) {
        return switch (type) {
            case "CRAFTING", "CREATIVE", "WORKBENCH", "ANVIL", "ENCHANTING", "MERCHANT" -> false;
            default -> true;
        };
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void inventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !owned.test(player.getWorld())) return;
        if (!mayAct(player)) {
            event.setCancelled(true);
            return;
        }
        if (!racePhase.getAsBoolean()) return;
        boolean external = restrictedRaceInventory(event.getView().getTopInventory().getType().name());
        boolean topSlot = event.getRawSlot() >= 0 && event.getRawSlot() < event.getView().getTopInventory().getSize();
        if ((external && blocksRaceInventoryAction(topSlot, event.getAction().name()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void inventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !owned.test(player.getWorld())) return;
        if (!mayAct(player)) {
            event.setCancelled(true);
            return;
        }
        if (racePhase.getAsBoolean() && restrictedRaceInventory(event.getView().getTopInventory().getType().name())
                && event.getRawSlots().stream().anyMatch(slot -> slot < event.getView().getTopInventory().getSize())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void vehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player player && owned.test(event.getVehicle().getWorld()) && !mayAct(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void vehicleMove(VehicleMoveEvent event) {
        if (!owned.test(event.getFrom().getWorld()) && !owned.test(event.getTo().getWorld())) return;
        UUID id = event.getVehicle().getUniqueId();
        if (correctingVehicles.contains(id)) return;
        boolean denied = event.getVehicle().getPassengers().stream().filter(Player.class::isInstance).map(Player.class::cast)
                .anyMatch(player -> !mayAct(player) || !travel.allows(player, event.getFrom(), event.getTo()));
        if (!denied) return;
        correctingVehicles.add(id);
        try {
            event.getVehicle().teleport(event.getFrom());
            event.getVehicle().setVelocity(new Vector());
        } finally {correctingVehicles.remove(id);}
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to != null && (owned.test(event.getFrom().getWorld()) || owned.test(to.getWorld())) && !travel.allows(event.getPlayer(), event.getFrom(), to))
            event.setCancelled(true);
    }

    @FunctionalInterface
    public interface TravelPermission {

        boolean allows(Player player, Location from, Location to);

    }

}


