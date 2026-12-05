package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeType;
import gg.itzkatze.katze.challenges.TimerSpec;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.configuration.ChallengeSettingsManager;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.entry.EntryReason;
import gg.itzkatze.katze.game.entry.GameEntryPolicy;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpProtectionListener;
import gg.itzkatze.katze.luckyjump.loot.impl.TntBow;
import gg.itzkatze.katze.luckyjump.loot.impl.ThrowingStars;
import gg.itzkatze.katze.luckyjump.loot.impl.ThrowableMilk;
import gg.itzkatze.katze.luckyjump.loot.impl.ParalysisPotion;
import gg.itzkatze.katze.luckyjump.loot.PortableWorkstations;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyPackSource;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyEntityActions;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyItemEffects;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyBlockRecipes;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyWells;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyLootChest;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.scoreboard.ScoreboardContent;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

public final class LuckyJump implements Challenge, Listener {

    final ChallengeSettingsManager settings = new ChallengeSettingsManager(this, LuckyJumpSettings.class);
    final LuckyJumpGame game = new LuckyJumpGame(this);
    final LuckyJumpResourcePack pack = new LuckyJumpResourcePack(game.mutations::setLuckyModelVisibility);
    final LegacyBlockRecipes legacyBlockRecipes = new LegacyBlockRecipes(this::canUseLegacyItems);
    final LegacyItemEffects legacyItems = new LegacyItemEffects(
            () -> game.roundLoot == null ? LegacyItemEffects.Definitions.EMPTY : game.roundLoot.effects(),
            this::canUseLegacyItems,
            (player, target) -> game.worlds.samePlayArea(player.getLocation().getBlock(), target.getLocation().getBlock())
                    && (!(target instanceof Player victim) || game.combat() && canHit(player.getUniqueId(), victim)),
            (player, at) -> game.worlds.samePlayArea(player.getLocation().getBlock(), at.getBlock()), () -> game.mutations);
    final LegacyWells legacyWells = new LegacyWells(this::roundId, this::canUseLegacyItems, game.mutations,
            id -> game.roundLoot == null ? null : game.roundLoot.wishes().get(id), game::wellDropContext);
    final LegacyEntityActions.Protection legacyEntityProtection = new LegacyEntityActions.Protection(game.mutations, (round, block) -> {
        if (round.equals(roundId()) && game.blocks != null) game.blocks.registerSpawned(block);
    });
    final TntBow tntBow = new TntBow(player -> game.running() && game.canInteract(player) && game.worlds.owns(player.getWorld()), game.worlds::owns,
            player -> game.running() && game.racing(player));
    final ThrowingStars stars = new ThrowingStars(this::canThrow, game.worlds::owns, this::roundId, this::canHit);
    final ThrowableMilk throwableMilk = new ThrowableMilk(this::canThrow, game.worlds::owns, this::roundId, this::canHit);
    final ParalysisPotion paralysisPotion = new ParalysisPotion(game.worlds::owns);
    final PortableWorkstations workstations = new PortableWorkstations(player -> game.running() && game.canInteract(player) && game.worlds.owns(player.getWorld()));
    final LuckyJumpEntryPolicy entry = new LuckyJumpEntryPolicy(game);
    final LuckyJumpRecovery recovery = new LuckyJumpRecovery(game);
    final LuckyJumpScoreboard scoreboard = new LuckyJumpScoreboard(() -> game.match);
    final LuckyJumpRaceListener raceListener = new LuckyJumpRaceListener(new LuckyJumpRaceListener.Hooks() {
        public LuckyJumpMatch match() {return game.match;}

        public boolean racing(Player player) {return game.racing(player);}

        public boolean finished(Player player) {return game.finished(player);}
        public boolean crossesLane(Player player, Location origin) {return game.worlds.crossesLane(player, origin);}

        public boolean running() {return game.running();}

        public boolean outside(Player player, Location to) {return game.outside(player, to);}

        public void plate(Player player, Block block) {game.plate(player, block);}

        public void failure(Player player, UUID id, boolean death) {game.failure(player, id, death);}

        public void respawn(PlayerRespawnEvent event, UUID id) {game.raceRespawn(event, id);}
    });
    final LuckyJumpCombatListener combatListener = new LuckyJumpCombatListener(new LuckyJumpCombatListener.Hooks() {
        public LuckyJumpMatch match() {return game.match;}

        public boolean combatant(Player player) {return game.combatant(player);}

        public boolean running() {return game.running() && !game.transitioning;}

        public boolean holding(Player player) {return game.pendingRespawn.contains(player.getUniqueId());}

        public boolean protectedFromDamage(Player player) {return (game.protection.containsKey(player.getUniqueId()) || game.pendingRespawn.contains(player.getUniqueId()));}

        public boolean sameSide(Player attacker, Player victim) {
            return game.match.participant(attacker.getUniqueId()).sideId().equals(game.match
                    .participant(victim.getUniqueId())
                    .sideId());
        }

        public void attacked(Player attacker) {game.protection.remove(attacker.getUniqueId());}

        public boolean death(Player player, UUID id) {return game.combatDeath(player, id);}

        public void respawn(PlayerRespawnEvent event, UUID id) {game.combatRespawn(event, id);}
    });
    final LuckyJumpProtectionListener protection = new LuckyJumpProtectionListener(
            game.mutations, game.worlds::owns,
            game::canInteract, () -> game.running() && !game.transitioning, game::race, block -> game.blocks != null && game.blocks.isProtected(block),
            game::open, game::allowsTravel
    );

    public LuckyJump() {game.raceListener = raceListener;}

    private boolean canThrow(Player player) {
        return game.running() && game.canInteract(player) && game.worlds.owns(player.getWorld());
    }

    private boolean canUseLegacyItems(Player player) {
        return game.roundLoot != null && game.roundLoot.packFingerprint() != null && !isRoundFinished() && canThrow(player);
    }

    private UUID roundId() {return game.match == null ? null : game.match.roundId();}

    private boolean canHit(UUID shooterId, Player target) {
        UUID targetId = target.getUniqueId();
        if (!game.running() || !game.canInteract(target) || game.protection.containsKey(targetId)) return false;
        LuckyJumpParticipant shooter = game.match.participant(shooterId);
        LuckyJumpParticipant victim = game.match.participant(targetId);
        return shooter != null && victim != null && ThrowingStars.opposing(shooterId, targetId, shooter.sideId(), victim.sideId());
    }

    @Override
    public @NotNull ChallengeType getType() {return ChallengeType.LUCKY_JUMP;}

    @Override
    public @NotNull List<KatzeCommand> getCommands() {return List.of(new LuckyJumpLootCommand(game));}

    @Override
    public @NotNull List<Listener> getListeners() {
        return List.of(raceListener, combatListener, protection, game.mobs, pack, tntBow, workstations, stars, throwableMilk, paralysisPotion,
                legacyItems, legacyWells, legacyEntityProtection, legacyBlockRecipes, this);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void openPortableBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.useInteractedBlock() == Event.Result.DENY && event.getAction() != Action.RIGHT_CLICK_AIR) return;
        var player = event.getPlayer();
        var hand = event.getHand();
        if (hand == null) return;
        var item = player.getInventory().getItem(hand);
        if ((!LuckyBlockService.portable(item) && !LegacyLootChest.portable(item)) || !canUseLegacyItems(player) || game.blocks == null
                || !game.worlds.withinBounds(player.getLocation().getBlock())) return;
        event.setCancelled(true);
        player.getInventory().setItem(hand, item.getAmount() == 1 ? null : item.asQuantity(item.getAmount() - 1));
        if (LegacyLootChest.portable(item)) LegacyLootChest.open(player, item);
        else game.blocks.openReward(player, player.getLocation().getBlock().getLocation());
    }

    @Override
    public @NotNull List<Runnable> getTasks() {return List.of();}

    @Override
    public ChallengeSettingsManager getSettingsManager() {return settings;}

    @Override
    public KatzeGUI getSettingsGUI() {return new LuckyJumpSettingsGUI(this);}

    @Override
    public GameEntryPolicy getEntryPolicy() {return entry;}

    @Override
    public ScoreboardContent getScoreboardContent() {return scoreboard;}

    @Override
    public boolean showScoreboard(@NotNull KatzePlayer player) {return game.match != null;}

    @Override
    public Component getActionbar(@NotNull KatzePlayer player, boolean running, int seconds) {return Component.empty();}

    @Override
    public int getActionbarPriority() {return 1000;}

    @Override
    public TimerSpec getTimerSpec() {return new TimerSpec(GameTimer.Mode.COUNT_UP, 0);}

    @Override
    public boolean allowsCombination(ChallengeType type) {return type == ChallengeType.LUCKY_JUMP;}

    @Override
    public boolean locksChallengeSelection() {return true;}

    @Override
    public boolean requiresCombatDamage() {return game.combat();}

    @Override
    public boolean isRoundFinished() {return game.match != null && game.match.phase() == LuckyJumpMatch.Phase.RESULTS;}

    @Override
    public void prepareAssets() {pack.prepareAssets();}

    @Override
    public void onEnable() {
        recovery.load();
        pack.enable(resourceArchive());
        game.enable();
    }

    @Override
    public void onDisable() {
        workstations.close();
        legacyItems.clear();
        legacyBlockRecipes.clear();
        game.disable();
        pack.disable();
    }

    @Override
    public void onGameStart() {
        game.start();
        legacyBlockRecipes.install(game.roundLoot.blockRecipes());
        refreshResourcePack();
    }

    void refreshResourcePack() {pack.select(resourceArchive());}

    private String resourceArchive() {
        if (game.match != null && game.roundLoot != null) return game.roundLoot.archive();
        if (LuckyJumpSettings.lootMode(settings) == LuckyJumpSettings.LootMode.NORMAL) return null;
        String archive = LuckyJumpSettings.lootPack(settings).archive();
        if (!archive.isEmpty()) return archive;
        try {
            List<String> archives = LegacyPackSource.archives(KatzeGames.get().getDataDirectory().toPath());
            return archives.size() == 1 ? archives.getFirst() : null;
        } catch (IOException exception) {return null;}
    }

    @Override
    public void onPlayerAdmitted(Player player, EntryReason reason) {
        if (reason != EntryReason.ROUND_START) return;
        ItemStack pickaxe = new ItemStack(Material.IRON_PICKAXE);
        pickaxe.addEnchantment(Enchantment.EFFICIENCY, 1);
        player.getInventory().addItem(new ItemStack(Material.IRON_SWORD), pickaxe);
    }

    @Override
    public void onLobbyJoin(@NotNull KatzePlayer player) {
        Player online = player.getPlayer();
        if (online != null) legacyItems.clearPlayer(online);
    }

    @Override
    public void onGameReset() {
        workstations.close();
        legacyItems.clear();
        legacyBlockRecipes.clear();
        combatListener.clear();
        game.reset();
        refreshResourcePack();
        gg.itzkatze.katze.util.WorldStorage.delete("luckyjump.json");
    }

    @Override
    public void saveData() {recovery.save();}

    @Override
    public void loadData() {recovery.load();}

    @Override
    public void validateRestoredGame() {
        recovery.restore();
        legacyBlockRecipes.install(game.roundLoot.blockRecipes());
        refreshResourcePack();
    }

    @Override
    public Component getStartError() {return game.preflight();}

    @Override
    public java.util.concurrent.CompletableFuture<Component> prepareStart() {return game.prepareStart();}

}


