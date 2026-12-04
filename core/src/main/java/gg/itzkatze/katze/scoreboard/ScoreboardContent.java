package gg.itzkatze.katze.scoreboard;

import gg.itzkatze.katze.player.KatzePlayer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;

public interface ScoreboardContent {

    @NotNull Component getTitle();

    @NotNull Component[] getLines(@NotNull KatzePlayer player);

    default Integer getLineValue(@NotNull KatzePlayer player, int index) { return null; }

    default TextColor getLineValueColor(@NotNull KatzePlayer player, int index) { return null; }

    // Higher priority content appears first.
    default int getPriority() {
        return 0;
    }
}

