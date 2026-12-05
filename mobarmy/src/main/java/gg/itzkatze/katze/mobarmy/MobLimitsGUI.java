package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.gui.GUIItem;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.util.KatzeColor;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

final class MobLimitsGUI extends KatzeGUI {

    final MobArmyGame game;
    final int page;

    MobLimitsGUI(MobArmyGame game, int page) {
        super(Component.translatable("katze.mobarmy.gui.limits"), 54);
        this.game = game;
        this.page = page;
    }

    @Override
    public boolean allowItemMoving() {return false;}

    @Override
    public void setItems(KatzePlayer viewer) {
        clear();
        List<Map.Entry<EntityType, Integer>> rows = game.limits().entries().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(Enum::name)))
                .toList();
        MobArmyMatch.Side side = game.side(viewer.getUuid());
        int start = page * 45;
        for (int i = start; i < Math.min(rows.size(), start + 45); i++) {
            EntityType type = rows.get(i).getKey();
            int count = side == null ? -1 : game.cap.count(side.id, type.name());
            int slot = i - start;
            set(new GUIItem(slot) {
                @Override
                public ItemStack getItem(KatzePlayer player) {
                    return MobArmyItems.limitItem(type, game.mobCap(type), count);
                }
            });
        }
        int pages = Math.max(1, (rows.size() + 44) / 45);
        if (page > 0) navigation(45, page - 1);
        set(indicator(49, page + 1, pages));
        if (start + 45 < rows.size()) navigation(53, page + 1);
    }

    private void navigation(int slot, int target) {
        set(MobArmyItems.button(
                slot, MobArmyItems.item(Material.ARROW, Component.translatable(slot == 45 ? "spectatorMenu.previous_page" : "spectatorMenu.next_page"), List.of()),
                (event, player) -> new MobLimitsGUI(game, target).open(player)
        ));
    }

    private GUIItem indicator(int slot, int page, int pages) {
        return new GUIItem(slot) {
            @Override
            public ItemStack getItem(KatzePlayer player) {
                return MobArmyItems.item(
                        Material.PAPER,
                        Component.translatable("book.pageIndicator", Component.text(page), Component.text(pages)).color(KatzeColor.LIGHT_GRAY),
                        List.of()
                );
            }
        };
    }

}
