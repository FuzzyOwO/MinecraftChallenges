package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.text.Texts;
import gg.itzkatze.katze.util.ItemStackCreator;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.stream.IntStream;

final class MobArmyGuideBook {

    private static final NamespacedKey KEY = new NamespacedKey("katzegames", "mobarmy_guide_book");
    private static final int PAGE_COUNT = 8;

    private MobArmyGuideBook() {}

    static @NotNull ItemStack create(@NotNull Player player) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.title(Texts.render(Component.translatable("katze.mobarmy.guidebook.title"), player));
        meta.author(Texts.render(Component.translatable("katze.mobarmy.guidebook.author"), player));
        Component[] pages = IntStream.rangeClosed(1, PAGE_COUNT)
                .mapToObj(page -> Texts.render(Component.translatable("katze.mobarmy.guidebook.page." + page), player))
                .toArray(Component[]::new);
        meta.addPages(pages);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.INTEGER, 1);
        book.setItemMeta(meta);
        return book;
    }

    static boolean isGuideBook(@NotNull ItemStack stack) {
        return ItemStackCreator.hasData(stack, KEY);
    }

    static void give(@NotNull Player player) {
        PlayerInventory inventory = player.getInventory();
        boolean owned = isGuideBook(player.getItemOnCursor())
                || Arrays.stream(inventory.getContents()).anyMatch(stack -> stack != null && isGuideBook(stack));
        if (owned) {
            refresh(player);
            return;
        }
        inventory.addItem(create(player));
    }

    static void refresh(@NotNull Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !isGuideBook(item)) continue;
            item.setItemMeta(create(player).getItemMeta());
            inventory.setItem(slot, item);
        }
        ItemStack cursor = player.getItemOnCursor();
        if (!isGuideBook(cursor)) return;
        cursor.setItemMeta(create(player).getItemMeta());
        player.setItemOnCursor(cursor);
    }

    static void remove(@NotNull Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && isGuideBook(item)) inventory.setItem(slot, null);
        }
        if (isGuideBook(player.getItemOnCursor())) player.setItemOnCursor(null);
    }
}
