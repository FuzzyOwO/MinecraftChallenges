package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.gui.GUIClickableItem;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrop;
import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyText;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.ItemTranslations;
import gg.itzkatze.katze.util.ItemStackCreator;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class LuckyJumpLootGUI extends KatzeGUI {
    private static final int PAGE_SIZE = 45;
    private final LuckyJumpGame game;
    private final UUID roundId;
    private final int page;

    LuckyJumpLootGUI(LuckyJumpGame game, int page) {
        super(Component.translatable("katze.luckyjump.admin_loot.title"), 54);
        this.game = game;
        this.roundId = game.match.roundId();
        this.page = page;
    }

    static boolean canUse(LuckyJumpGame game, Player player) {
        return player.isOp() && game.match != null && game.worlds.ready() && player.getWorld() == game.worlds.arenaWorld();
    }

    private boolean canClick(Player player) {
        return player != null && canUse(game, player) && roundId.equals(game.match.roundId());
    }

    @Override
    public boolean allowItemMoving() {return false;}

    @Override
    public void setItems(KatzePlayer viewer) {
        clear();
        List<Entry> entries = new ArrayList<>();
        List<LuckyDrop> drops = game.roundLoot.displayedDrops();
        List<Supplier<ItemStack>> finishers = game.finisherItems.entries();
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, drops.size() + finishers.size());
        for (int index = start; index < Math.min(end, drops.size()); index++) {
            LuckyDrop drop = drops.get(index);
            List<ItemStack> rewards = drop.testItems(ThreadLocalRandom.current());
            if (rewards.isEmpty()) {
                entries.add(new Entry(() -> drop.testIcon(ThreadLocalRandom.current()), player -> spawnDrop(drop, player)));
            } else {
                entries.add(new Entry(() -> rewards.getFirst().clone(), player -> rewards.forEach(item -> give(player, item.clone()))));
            }
        }
        for (int index = Math.max(start, drops.size()); index < end; index++) {
            Supplier<ItemStack> item = finishers.get(index - drops.size());
            entries.add(new Entry(() -> finisherIcon(item.get()), player -> give(player, item.get())));
        }
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            set(new GUIClickableItem(i) {
                @Override
                public void run(InventoryClickEvent event, KatzePlayer viewer) {
                    Player player = viewer.getPlayer();
                    if (!canClick(player)) return;
                    entry.give().accept(player);
                    LuckyJumpGame.saveRequested();
                }

                @Override
                public ItemStack getItem(KatzePlayer player) {return entry.icon().get();}
            });
        }
        if (page > 0) set(pageButton(45, page - 1, "katze.gui.back"));
        if (end < drops.size() + finishers.size()) set(pageButton(53, page + 1, "katze.gui.forth"));
        set(GUIClickableItem.getCloseItem(49));
    }

    private GUIClickableItem pageButton(int slot, int destination, String label) {
        return new GUIClickableItem(slot) {
            @Override
            public void run(InventoryClickEvent event, KatzePlayer viewer) {
                Bukkit.getScheduler().runTask(KatzeGames.get(), () -> {
                    Player player = viewer.getPlayer();
                    if (canClick(player) && player.getOpenInventory().getTopInventory().getHolder() == LuckyJumpLootGUI.this) {
                        new LuckyJumpLootGUI(game, destination).open(viewer);
                    }
                });
            }

            @Override
            public ItemStack getItem(KatzePlayer player) {
                return ItemStackCreator.createNamedItemStack(Material.ARROW, Component.translatable(label));
            }
        };
    }

    private void spawnDrop(LuckyDrop drop, Player player) {
        drop.apply(new LuckyDropContext(roundId, player, player.getLocation().getBlock().getLocation(), ThreadLocalRandom.current(), game.mutations,
                (ticks, task) -> game.scheduleDrop(roundId, ticks, task)));
    }

    private void give(Player player, ItemStack item) {
        LegacyText.personalize(item, player.getName());
        ItemStack reward = ItemTranslations.localize(item, player);
        player.getInventory().addItem(reward).values().forEach(extra -> player.getWorld().dropItem(player.getLocation(), extra));
    }

    private static ItemStack finisherIcon(ItemStack item) {
        ItemStack icon = item.clone();
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = new ArrayList<>();
        if (meta.lore() != null) lore.addAll(meta.lore());
        lore.add(Component.translatable("katze.luckyjump.admin_loot.finisher"));
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private record Entry(Supplier<ItemStack> icon, Consumer<Player> give) {}
}
