
package gg.itzkatze.katze.lobby.coinflip;

import gg.itzkatze.katze.KatzeGames;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class CoinflipGUI implements Listener {

    private final KatzeGames plugin;
    private static CoinflipGUI instance;

    private final Map<MenuHolder, Map<Integer, UUID>> holderChallenges =
            new WeakHashMap<>();

    private enum MenuType {
        MAIN, SERVER_SIDE, PLAYER_LIST, ANIMATION
    }

    private static class MenuHolder implements InventoryHolder {
        private Inventory inventory;
        private final MenuType type;
        private final int bet;

        private MenuHolder(MenuType type, int bet) {
            this.type = type;
            this.bet = bet;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public CoinflipGUI(KatzeGames plugin) {
        this.plugin = plugin;
        instance = this;
    }

    public static void openMenu(Player player, int bet) {
        if (instance != null) {
            instance.openMain(player, bet);
        }
    }

    public void openMain(Player player, int bet) {
        MenuHolder holder = new MenuHolder(MenuType.MAIN, bet);
        Inventory inventory = Bukkit.createInventory(
                holder, 27, Component.text("Coinflip")
        );
        holder.inventory = inventory;

        inventory.setItem(11, item(
                Material.GOLD_INGOT,
                "§6§lAgainst the Server",
                "§7Your win chance: §a45%",
                "§7Server win chance: §c55%",
                "",
                "§eClick to play"
        ));

        inventory.setItem(15, item(
                Material.PLAYER_HEAD,
                "§b§lAgainst Players",
                "§7Public coinflip challenges",
                "§7Bet: §e" + bet + " Points",
                "",
                "§eClick to open"
        ));

        player.openInventory(inventory);
    }

    private void openServerSide(Player player, int bet) {
        MenuHolder holder = new MenuHolder(MenuType.SERVER_SIDE, bet);
        Inventory inventory = Bukkit.createInventory(
                holder, 27, Component.text("Choose Your Side")
        );
        holder.inventory = inventory;

        inventory.setItem(11, item(
                Material.GOLD_NUGGET,
                "§6§lHeads",
                "§7Your chosen side",
                "",
                "§eClick to play"
        ));

        inventory.setItem(15, item(
                Material.IRON_NUGGET,
                "§f§lTails",
                "§7Your chosen side",
                "",
                "§eClick to play"
        ));

        player.openInventory(inventory);
    }

    private void openPlayerList(Player player, int bet) {
        MenuHolder holder = new MenuHolder(MenuType.PLAYER_LIST, bet);
        Inventory inventory = Bukkit.createInventory(
                holder, 54, Component.text("Public Coinflips")
        );
        holder.inventory = inventory;

        holderChallenges.put(holder, new HashMap<>());

        int slot = 10;

        for (CoinflipChallenge challenge : CoinflipManager.get().getChallenges()) {
            if (challenge.isExpired()) {
                continue;
            }

            if (slot > 44) {
                break;
            }

            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();

            meta.setOwningPlayer(Bukkit.getOfflinePlayer(challenge.getCreator()));
            meta.displayName(Component.text("§e§l" + challenge.getCreatorName()));

            meta.lore(List.of(
                    Component.text("§7Bet: §e" + challenge.getBet() + " Points"),
                    Component.text("§7Their side: §f" + challenge.getSide().getDisplayName()),
                    Component.text("§7Your side: §f" +
                            challenge.getSide().opposite().getDisplayName()),
                    Component.text(""),
                    Component.text(
                            challenge.getCreator().equals(player.getUniqueId())
                                    ? "§cYour own challenge"
                                    : "§aClick to accept"
                    )
            ));

            head.setItemMeta(meta);
            inventory.setItem(slot, head);

            holderChallenges.get(holder).put(slot, challenge.getId());

            slot++;
        }

        CoinflipChallenge ownChallenge =
                CoinflipManager.get().getOwnChallenge(player.getUniqueId());

        if (ownChallenge != null) {
            inventory.setItem(46, item(
                    Material.BARRIER,
                    "§c§lRemove Your Challenge",
                    "§7Bet: §e" + ownChallenge.getBet() + " Points",
                    "§7Your side: §f" + ownChallenge.getSide().getDisplayName(),
                    "",
                    "§cClick to remove your challenge"
            ));
        } else {
            inventory.setItem(46, item(
                    Material.GRAY_STAINED_GLASS_PANE,
                    "§7No Active Challenge"
            ));
        }

        inventory.setItem(45, item(Material.ARROW, "§cBack"));

        if (bet > 0) {
            inventory.setItem(48, item(
                    Material.GOLD_NUGGET,
                    "§6§lCreate Challenge: Heads",
                    "§7Bet: §e" + bet + " Points",
                    "§eClick to create a challenge"
            ));

            inventory.setItem(50, item(
                    Material.IRON_NUGGET,
                    "§f§lCreate Challenge: Tails",
                    "§7Bet: §e" + bet + " Points",
                    "§eClick to create a challenge"
            ));
        }

        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (!(event.getView().getTopInventory().getHolder()
                instanceof MenuHolder holder)) {
            return;
        }

        event.setCancelled(true);

        if (event.getClickedInventory() == null
                || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }

        if (holder.type == MenuType.ANIMATION) {
            return;
        }

        int slot = event.getRawSlot();
        CoinflipManager manager = CoinflipManager.get();

        switch (holder.type) {
            case MAIN -> {
                if (slot == 11) {
                    openServerSide(player, holder.bet);
                } else if (slot == 15) {
                    openPlayerList(player, holder.bet);
                }
            }

            case SERVER_SIDE -> {
                CoinflipSide side;

                if (slot == 11) {
                    side = CoinflipSide.HEADS;
                } else if (slot == 15) {
                    side = CoinflipSide.TAILS;
                } else {
                    return;
                }

                if (!manager.startServerGame(player, holder.bet)) {
                    player.sendMessage("§cYou don't have enough points or are already playing.");
                    player.closeInventory();
                    return;
                }

                playServerFlip(player, holder.bet, side);
            }

            case PLAYER_LIST -> {
                if (slot == 45) {
                    openMain(player, holder.bet);
                    return;
                }

                if (slot == 46) {
                    if (manager.cancelOwnChallenge(player)) {
                        player.sendMessage(
                                "§aYour public challenge has been removed. " +
                                        "§7Your bet has been refunded."
                        );
                    } else {
                        player.sendMessage("§cYou don't have an active challenge.");
                    }

                    openPlayerList(player, holder.bet);
                    return;
                }

                if (slot == 48 || slot == 50) {
                    CoinflipSide side = slot == 48
                            ? CoinflipSide.HEADS
                            : CoinflipSide.TAILS;

                    if (manager.createChallenge(player, holder.bet, side)) {
                        player.sendMessage("§aYour public coinflip challenge has been created!");
                    } else {
                        player.sendMessage("§cYou don't have enough points or are already playing.");
                    }

                    openPlayerList(player, holder.bet);
                    return;
                }

                UUID challengeId = holderChallenges
                        .getOrDefault(holder, Collections.emptyMap())
                        .get(slot);

                if (challengeId == null) {
                    return;
                }

                CoinflipChallenge challenge = manager.getChallenge(challengeId);

                if (challenge == null) {
                    player.sendMessage("§cThis challenge is no longer available.");
                    openPlayerList(player, holder.bet);
                    return;
                }

                if (challenge.getCreator().equals(player.getUniqueId())) {
                    player.sendMessage("§cYou cannot accept your own challenge!");
                    return;
                }

                CoinflipGame game = manager.acceptChallenge(player, challengeId);

                if (game == null) {
                    player.sendMessage(
                            "§cThis challenge is no longer available or you don't have enough points."
                    );
                    openPlayerList(player, holder.bet);
                    return;
                }

                Player creator = Bukkit.getPlayer(game.getCreator());
                player.closeInventory();

                if (creator != null) {
                    creator.closeInventory();
                    creator.sendMessage("§eYour coinflip challenge has been accepted!");
                }

                playPvpFlip(game);
            }

            case ANIMATION -> {
                // All clicks are disabled during the animation.
            }
        }
    }

    private void playServerFlip(Player player, int bet, CoinflipSide selectedSide) {
        boolean playerWon = new Random().nextInt(100) < 45;
        CoinflipSide result = playerWon
                ? selectedSide
                : selectedSide.opposite();

        animateFlip(
                Collections.singletonList(player),
                result,
                () -> {
                    player.sendMessage("§6Result: §e" + result.getDisplayName());
                    CoinflipManager.get().finishServerGame(player, playerWon);
                }
        );
    }

    private void playPvpFlip(CoinflipGame game) {
        Player creator = Bukkit.getPlayer(game.getCreator());
        Player opponent = Bukkit.getPlayer(game.getOpponent());

        if (creator == null || opponent == null) {
            CoinflipManager.get().cancelPvpGame(game);
            return;
        }

        CoinflipSide result = new Random().nextBoolean()
                ? CoinflipSide.HEADS
                : CoinflipSide.TAILS;

        animateFlip(
                Arrays.asList(creator, opponent),
                result,
                () -> {
                    Player currentCreator = Bukkit.getPlayer(game.getCreator());
                    Player currentOpponent = Bukkit.getPlayer(game.getOpponent());

                    if (currentCreator == null || currentOpponent == null) {
                        CoinflipManager.get().cancelPvpGame(game);
                        return;
                    }

                    currentCreator.sendMessage("§6Result: §e" + result.getDisplayName());
                    currentOpponent.sendMessage("§6Result: §e" + result.getDisplayName());

                    CoinflipManager.get().finishPvpGame(game, result);
                }
        );
    }

    private void animateFlip(
            List<Player> players,
            CoinflipSide result,
            Runnable onFinish
    ) {
        List<Player> viewers = new ArrayList<>(players);

        for (Player player : viewers) {
            openAnimationInventory(player);
            player.sendMessage("§eThe coin is being flipped...");
        }

        int[] delays = {
                2, 2, 2, 2,
                3, 3, 3, 3,
                4, 4, 5, 5,
                6, 7
        };

        animateStep(viewers, result, onFinish, delays, 0);
    }

    private void animateStep(
            List<Player> players,
            CoinflipSide result,
            Runnable onFinish,
            int[] delays,
            int step
    ) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean finished = step >= delays.length;

            CoinflipSide shownSide;

            if (finished) {
                shownSide = result;
            } else {
                shownSide = step % 2 == 0
                        ? CoinflipSide.HEADS
                        : CoinflipSide.TAILS;
            }

            for (Player player : players) {
                if (!player.isOnline()) {
                    continue;
                }

                Inventory top = player.getOpenInventory().getTopInventory();

                if (top.getHolder() instanceof MenuHolder holder
                        && holder.type == MenuType.ANIMATION) {
                    top.setItem(13, coinItem(shownSide));
                }
            }

            if (finished) {
                for (Player player : players) {
                    if (player.isOnline()) {
                        player.sendTitle(
                                "§6" + shownSide.getDisplayName(),
                                "§7The coin has landed!",
                                5, 30, 10
                        );
                    }
                }

                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (Player player : players) {
                        if (player.isOnline()
                                && player.getOpenInventory().getTopInventory()
                                .getHolder() instanceof MenuHolder holder
                                && holder.type == MenuType.ANIMATION) {
                            player.closeInventory();
                        }
                    }

                    onFinish.run();
                }, 25L);

                return;
            }

            animateStep(
                    players,
                    result,
                    onFinish,
                    delays,
                    step + 1
            );

        }, step < delays.length ? delays[step] : 1L);
    }

    private void openAnimationInventory(Player player) {
        MenuHolder holder = new MenuHolder(MenuType.ANIMATION, 0);

        Inventory inventory = Bukkit.createInventory(
                holder, 27, Component.text("Flipping the coin...")
        );

        holder.inventory = inventory;

        inventory.setItem(13, coinItem(CoinflipSide.HEADS));

        player.openInventory(inventory);
    }

    private ItemStack coinItem(CoinflipSide side) {
        if (side == CoinflipSide.HEADS) {
            return item(
                    Material.GOLD_NUGGET,
                    "§6§lHEADS",
                    "§7The coin is spinning..."
            );
        }

        return item(
                Material.IRON_NUGGET,
                "§f§lTAILS",
                "§7The coin is spinning..."
        );
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text(name));

        List<Component> lines = new ArrayList<>();

        for (String line : lore) {
            lines.add(Component.text(line));
        }

        meta.lore(lines);
        item.setItemMeta(meta);

        return item;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
    }

    public static void openPublicList(Player player) {
        if (instance != null) {
            instance.openPlayerList(player, 0);
        }
    }
}
