
package gg.itzkatze.katze.lobby.blackjack;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BlackjackGUI implements Listener {

    private static final int SIZE = 54;

    private static final int HIT_SLOT = 48;
    private static final int STAND_SLOT = 50;
    private static final int SCORE_SLOT = 22;

    private static final int[] DEALER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16
    };

    private static final int[] PLAYER_SLOTS = {
            28, 29, 30, 31, 32, 33, 34
    };

    private final KatzeGames plugin;
    private final Set<UUID> finishing = new HashSet<>();

    public BlackjackGUI(KatzeGames plugin) {
        this.plugin = plugin;
    }

    public static void open(Player player) {
        BlackjackGame game = BlackjackManager.get().getGame(player);

        if (game == null) {
            return;
        }

        BlackjackInventoryHolder holder = new BlackjackInventoryHolder();

        Inventory inventory = Bukkit.createInventory(
                holder,
                SIZE,
                Component.text("♠ Blackjack ♠", NamedTextColor.DARK_GREEN)
        );

        holder.setInventory(inventory);

        updateInventory(inventory, game, false, false);

        player.openInventory(inventory);
    }

    private static void updateInventory(
            Inventory inventory,
            BlackjackGame game,
            boolean revealDealer,
            boolean finished
    ) {
        inventory.clear();

        ItemStack background = createItem(
                Material.GREEN_STAINED_GLASS_PANE,
                " ",
                List.of()
        );

        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, background);
        }

        inventory.setItem(4, createItem(
                Material.GOLD_INGOT,
                "§6§lDEALER",
                List.of(
                        Component.text(
                                revealDealer
                                        ? "Points: " + game.getDealerValue()
                                        : "Points: ?",
                                NamedTextColor.YELLOW
                        )
                )
        ));

        for (int i = 0; i < game.getDealerCards().size()
                && i < DEALER_SLOTS.length; i++) {

            ItemStack card;

            if (i == 1 && !revealDealer) {
                card = createItem(
                        Material.BARRIER,
                        "§cHidden Card",
                        List.of()
                );
            } else {
                card = createCard(game.getDealerCards().get(i));
            }

            inventory.setItem(DEALER_SLOTS[i], card);
        }

        inventory.setItem(SCORE_SLOT, createItem(
                Material.EMERALD,
                "§a§lPOINTS-OVERVIEW",
                List.of(
                        Component.text(
                                "Dealer: " + (revealDealer
                                        ? game.getDealerValue()
                                        : "?"),
                                NamedTextColor.GOLD
                        ),
                        Component.text(
                                "Your Points: " + game.getPlayerValue(),
                                NamedTextColor.GREEN
                        ),
                        Component.text(
                                "Wager: " + game.getBet() + " Punkte",
                                NamedTextColor.YELLOW
                        ),
                        Component.text(
                                finished ? "Round finished" : "Good Luck!",
                                NamedTextColor.GRAY
                        )
                )
        ));

        for (int i = 0; i < game.getPlayerCards().size()
                && i < PLAYER_SLOTS.length; i++) {

            inventory.setItem(
                    PLAYER_SLOTS[i],
                    createCard(game.getPlayerCards().get(i))
            );
        }

        if (!finished) {
            inventory.setItem(HIT_SLOT, createItem(
                    Material.LIME_WOOL,
                    "§a§lDRAW CARD",
                    List.of(
                            Component.text("Press, to draw a Card")
                    )
            ));

            inventory.setItem(STAND_SLOT, createItem(
                    Material.RED_WOOL,
                    "§c§lSTAND",
                    List.of(
                            Component.text("Stop your Draw")
                    )
            ));
        }
    }

    private static ItemStack createCard(BlackjackCard card) {
        return createItem(
                card.getMaterial(),
                "§e§l" + card.getDisplayName(),
                List.of(
                        Component.text(
                                "Cardvalue: " + card.getValue(),
                                NamedTextColor.GRAY
                        )
                )
        );
    }

    private static ItemStack createItem(
            Material material,
            String name,
            List<Component> lore
    ) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text(name));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {

        if (!(event.getInventory().getHolder()
                instanceof BlackjackInventoryHolder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        BlackjackGame game = BlackjackManager.get().getGame(player);

        if (game == null || finishing.contains(player.getUniqueId())) {
            return;
        }

        int slot = event.getRawSlot();

        if (slot < 0 || slot >= SIZE) {
            return;
        }

        if (slot == HIT_SLOT) {
            game.hit();

            if (game.getPlayerValue() > 21) {
                finishing.add(player.getUniqueId());

                Inventory inventory = event.getInventory();
                updateInventory(inventory, game, true, true);

                settle(player, game, false);
                return;
            }

            updateInventory(event.getInventory(), game, false, false);
        }

        if (slot == STAND_SLOT) {
            startDealerTurn(player, game, event.getInventory());
        }
    }

    private void startDealerTurn(
            Player player,
            BlackjackGame game,
            Inventory inventory
    ) {
        UUID playerId = player.getUniqueId();

        if (!finishing.add(playerId)) {
            return;
        }

        updateInventory(inventory, game, true, true);

        new BukkitRunnable() {

            @Override
            public void run() {

                if (!player.isOnline()
                        || BlackjackManager.get().getGame(player) != game) {
                    cancel();
                    finishing.remove(playerId);
                    return;
                }

                if (game.getDealerValue() < 17) {
                    game.dealerHit();

                    Inventory currentInventory =
                            player.getOpenInventory().getTopInventory();

                    if (currentInventory.getHolder()
                            instanceof BlackjackInventoryHolder) {
                        updateInventory(
                                currentInventory,
                                game,
                                true,
                                true
                        );
                    }

                    return;
                }

                cancel();

                settle(player, game, true);
            }

        }.runTaskTimer(plugin, 12L, 12L);
    }


    private void settle(Player player, BlackjackGame game, boolean dealerTurn) {
        UUID playerId = player.getUniqueId();

        if (BlackjackManager.get().getGame(player) != game) {
            finishing.remove(playerId);
            return;
        }

        int playerValue = game.getPlayerValue();
        int dealerValue = game.getDealerValue();

        boolean playerBlackjack =
                game.getPlayerCards().size() == 2 && playerValue == 21;

        boolean dealerBlackjack =
                game.getDealerCards().size() == 2 && dealerValue == 21;

        boolean win = playerValue <= 21
                && (dealerValue > 21 || playerValue > dealerValue);

        boolean draw = playerValue <= 21
                && dealerValue <= 21
                && playerValue == dealerValue;

        String result;
        NamedTextColor resultColor;

        if (playerBlackjack && !dealerBlackjack) {
            int payout = (int) Math.round(game.getBet() * 2.5);
            CosmeticStore.get().addPoints(player, payout);

            result = "BLACKJACK! +" + payout + " Points";
            resultColor = NamedTextColor.GOLD;

            player.sendMessage(Component.text(
                    "§6§lBLACKJACK! §eYou get " + payout + " Points!"
            ));

        } else if (win) {
            int payout = game.getBet() * 2;
            CosmeticStore.get().addPoints(player, payout);

            result = "WINNER! +" + payout + " Points";
            resultColor = NamedTextColor.GREEN;

            player.sendMessage(Component.text(
                    "§aYou Won! Payout: " + payout + " Points."
            ));

        } else if (draw) {
            CosmeticStore.get().addPoints(player, game.getBet());

            result = "DRAW! You get your points back";
            resultColor = NamedTextColor.YELLOW;

            player.sendMessage(Component.text(
                    "§eDraw! Your points got refunded."
            ));

        } else {
            result = "LOST! -" + game.getBet() + " Points";
            resultColor = NamedTextColor.RED;

            player.sendMessage(Component.text(
                    "§cYou Lost! Your points are gone."
            ));
        }

        Inventory inventory = player.getOpenInventory().getTopInventory();

        updateInventory(inventory, game, true, true);

        inventory.setItem(SCORE_SLOT, createItem(
                Material.EMERALD,
                "§6§lROUNDVALUE",
                List.of(
                        Component.text("Dealer: " + dealerValue, NamedTextColor.GOLD),
                        Component.text("Your Points: " + playerValue, NamedTextColor.GREEN),
                        Component.text("Wager: " + game.getBet(), NamedTextColor.YELLOW),
                        Component.text(result, resultColor)
                )
        ));

        BlackjackManager.get().endGame(player);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (player.isOnline()
                        && player.getOpenInventory().getTopInventory() == inventory) {
                    player.closeInventory();
                }

                finishing.remove(playerId);
            }
        }.runTaskLater(plugin, 60L);
    }


    private static class BlackjackInventoryHolder
            implements InventoryHolder {

        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
