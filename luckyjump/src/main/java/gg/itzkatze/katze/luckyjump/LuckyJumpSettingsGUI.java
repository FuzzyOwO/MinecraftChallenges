package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.game.SessionPersistence;
import gg.itzkatze.katze.gui.GUIClickableItem;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.gui.impl.SettingsGUI;
import gg.itzkatze.katze.gui.sign.NumberSignInput;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyPackSource;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.util.ItemStackCreator;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.List;

final class LuckyJumpSettingsGUI extends KatzeGUI {

    private final LuckyJump challenge;

    LuckyJumpSettingsGUI(LuckyJump challenge) {
        super(Component.translatable("katze.luckyjump.settings"), 27);
        this.challenge = challenge;
    }

    @Override
    public boolean allowItemMoving() {return false;}

    private boolean editable(KatzePlayer player) {return player.getPlayer() != null && player.getPlayer().isOp() && !ChallengeManager.isGameStarted();}

    @Override
    public void setItems(KatzePlayer viewer) {
        clear();
        int slot = 10;
        for (LuckyJumpSettings setting : LuckyJumpSettings.values()) {
            set(new GUIClickableItem(slot++) {
                @Override
                public void run(InventoryClickEvent event, KatzePlayer player) {
                    if (!editable(player)) return;
                    if (setting == LuckyJumpSettings.LOOT_MODE) {
                        challenge.settings.setState(setting, LuckyJumpSettings.lootMode(challenge.settings).next());
                        SessionPersistence.requestSave();
                        challenge.refreshResourcePack();
                        updateInventory(player);
                        return;
                    }
                    if (setting == LuckyJumpSettings.LOOT_PACK) {
                        try {
                            var archives = LegacyPackSource.archives(KatzeGames.get().getDataDirectory().toPath());
                            challenge.settings.setState(setting, LuckyJumpSettings.lootPack(challenge.settings).next(archives));
                            SessionPersistence.requestSave();
                            challenge.refreshResourcePack();
                            updateInventory(player);
                        } catch (IOException exception) {
                            player.sendMessage(Component.translatable("katze.luckyjump.error.overpowered_loot"));
                        }
                        return;
                    }
                    int current = ((LuckyJumpSettings.Count) challenge.settings.getState(setting)).value();
                    NumberSignInput.open(
                            player, setting.getDisplayName(), current, 0, 62, (who, value) -> {
                                if (editable(who)) {
                                    challenge.settings.setState(setting, new LuckyJumpSettings.Count(value));
                                    SessionPersistence.requestSave();
                                }
                                open(who);
                            }, KatzePlayer::sendMessage
                    );
                }

                @Override
                public ItemStack getItem(KatzePlayer player) {
                    Material icon = switch (setting) {
                        case LOOT_MODE -> Material.NETHER_STAR;
                        case LOOT_PACK -> Material.CHEST;
                        default -> Material.SPONGE;
                    };
                    return ItemStackCreator.getStack(setting.getDisplayName(), icon, 1, List.of(challenge.settings.getState(setting).getDisplayName()));
                }
            });
        }
        set(GUIClickableItem.getGoBackItem(18, new SettingsGUI()));
    }

}
