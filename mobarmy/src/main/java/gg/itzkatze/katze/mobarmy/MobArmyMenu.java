package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.player.KatzePlayer;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

abstract class MobArmyMenu extends KatzeGUI {

    final MobArmyGame game;
    final MobArmyMatch.Side side;

    MobArmyMenu(MobArmyGame game, MobArmyMatch.Side side, String key, int size) {
        super(Component.translatable("katze.mobarmy.gui." + key), size);
        this.game = game;
        this.side = side;
    }

    boolean owns(Player player) {
        return game.side(player.getUniqueId()) == side && game.match != null
                && !side.finished && player.getGameMode() != GameMode.SPECTATOR;
    }

    boolean editing(KatzePlayer player) {
        return player.getPlayer() != null && owns(player.getPlayer()) && game.running()
                && game.match.phase == MobArmyMatch.Phase.CONFIGURATION;
    }

    @Override
    public boolean allowItemMoving() {return false;}

}
