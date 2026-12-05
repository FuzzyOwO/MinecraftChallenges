package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.player.KatzePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;

final class BackpackGUI extends MobArmyMenu {

    BackpackGUI(MobArmyGame game, MobArmyMatch.Side side) {super(game, side, "backpack", 27);}

    @Override
    public void setItems(KatzePlayer player) {}

    @Override
    public boolean allowItemMoving() {return true;}

    @Override
    public void onClose(InventoryCloseEvent event, CloseReason reason) {game.dirty();}

    boolean accessible(Player player) {
        return owns(player) && game.running() && !game.preparing(player)
                && game.challenge.settings.isEnabled(MobArmySettings.BACKPACK)
                && (game.match.phase == MobArmyMatch.Phase.COLLECTION || game.match.phase == MobArmyMatch.Phase.CONFIGURATION || game.combat());
    }

}
