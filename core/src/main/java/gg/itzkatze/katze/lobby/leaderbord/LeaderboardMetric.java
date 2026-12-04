package gg.itzkatze.katze.lobby.leaderbord;

import gg.itzkatze.katze.level.LevelCurve;
import gg.itzkatze.katze.player.data.PlayerProfile;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.function.ToIntFunction;

public enum LeaderboardMetric {

    LIFETIME_POINTS(profile -> profile.cosmetics().getEarned()),
    BEST_RUN(profile -> profile.cosmetics().getBest()),
    CURRENT_POINTS(profile -> profile.cosmetics().getPoints()),
    CASES_OPENED(profile -> profile.cosmetics().getCasesOpened()),
    LEVEL(profile -> LevelCurve.levelFor(profile.xp()));

    private final ToIntFunction<PlayerProfile> reader;

    LeaderboardMetric(ToIntFunction<PlayerProfile> reader) {
        this.reader = reader;
    }

    public @NotNull Component title() {
        return Component.translatable("katze.cosmetics.leaderboard." + name().toLowerCase(Locale.ROOT));
    }

    public @NotNull LeaderboardMetric next() {
        LeaderboardMetric[] metrics = values();
        return metrics[(ordinal() + 1) % metrics.length];
    }

    public int read(@NotNull PlayerProfile profile) {
        return reader.applyAsInt(profile);
    }

    public int tieBreak(@NotNull PlayerProfile profile) {
        return this == LEVEL ? profile.xp() : 0;
    }

    public boolean qualifies(@NotNull PlayerProfile profile) {
        return read(profile) > (this == LEVEL ? 1 : 0);
    }
}
