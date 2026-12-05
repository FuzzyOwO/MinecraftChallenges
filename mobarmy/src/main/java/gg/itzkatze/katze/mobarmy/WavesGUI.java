package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.TextArg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;

import java.util.List;

final class WavesGUI extends MobArmyMenu {

    WavesGUI(MobArmyGame game, MobArmyMatch.Side side) {super(game, side, "waves", 9);}

    @Override
    public void setItems(KatzePlayer viewer) {
        clear();
        for (int wave = 0; wave < 3; wave++) {
            int index = wave;
            set(MobArmyItems.button(
                    wave, MobArmyItems.item(Material.DIAMOND_SWORD, Component.translatable("katze.mobarmy.gui.wave", TextArg.number("wave", wave + 1)), MobArmyItems.waveLore(side, wave)),
                    (event, player) -> {if (editing(player)) new WaveConfigureGUI(game, side, index, 0).open(player);}
            ));
        }
        set(MobArmyItems.button(
                8, MobArmyItems.item(
                        side.ready ? Material.LIME_WOOL : Material.RED_WOOL,
                        Component.translatable(side.ready ? "katze.mobarmy.gui.ready_on" : "katze.mobarmy.gui.ready"), List.of()
                ),
                (event, player) -> {if (editing(player)) game.ready(side);}
        ));
    }

}
