package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.challenges.ChallengeType;
import gg.itzkatze.katze.game.SessionPersistence;
import gg.itzkatze.katze.gui.GUIClickableItem;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.gui.impl.SettingsGUI;
import gg.itzkatze.katze.gui.sign.NumberSignInput;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.replay.ReplaySettings;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;

import java.util.List;

final class MobArmySettingsGUI extends KatzeGUI {

    final MobArmy challenge;

    MobArmySettingsGUI(MobArmy challenge) {
        super(Component.translatable("katze.mobarmy.gui.settings"), 27);
        this.challenge = challenge;
    }

    @Override
    public boolean allowItemMoving() {return false;}

    private boolean editable(KatzePlayer player) {
        return player.getPlayer() != null && player.getPlayer().isOp() && !ChallengeManager.isGameStarted();
    }

    @Override
    public void setItems(KatzePlayer viewer) {
        clear();
        int slot = 10;
        for (MobArmySettings setting : MobArmySettings.values()) {
            if (setting == MobArmySettings.REPLAY_SAVING) {
                set(ReplaySettings.button(slot++, ChallengeType.MOB_ARMY, setting, this));
                continue;
            }
            Material material = setting == MobArmySettings.BACKPACK
                    ? Material.CHEST
                    : setting == MobArmySettings.COLLECTION_DURATION ? Material.CLOCK
                    : setting == MobArmySettings.MOB_LIMIT ? Material.ZOMBIE_HEAD : Material.DIAMOND_PICKAXE;
            set(MobArmyItems.button(
                    slot++, MobArmyItems.item(material, setting.getDisplayName(), List.of(challenge.settings.getState(setting).getDisplayName())), (event, player) -> {
                        if (!editable(player)) return;
                        if (setting == MobArmySettings.COLLECTION_DURATION) {
                            int current = ((MobArmySettings.Duration) challenge.settings.getState(setting)).minutes();
                            NumberSignInput.open(
                                    player, setting.getDisplayName(), current, 1, 1440, (who, minutes) -> {
                                        if (editable(who)) {
                                            challenge.settings.setState(setting, new MobArmySettings.Duration(minutes));
                                            SessionPersistence.requestSave();
                                        }
                                        open(who);
                                    }, KatzePlayer::sendMessage
                            );
                        } else {
                            challenge.settings.setState(setting, challenge.settings.getState(setting).next());
                            SessionPersistence.requestSave();
                            open(player);
                        }
                    }
            ));
        }
        set(GUIClickableItem.getGoBackItem(18, new SettingsGUI()));
    }

}
