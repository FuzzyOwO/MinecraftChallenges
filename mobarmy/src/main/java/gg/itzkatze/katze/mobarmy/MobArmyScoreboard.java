package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.scoreboard.ScoreboardContent;
import gg.itzkatze.katze.spectator.SpectatorManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

final class MobArmyScoreboard implements ScoreboardContent {

    private final MobArmyGame game;

    MobArmyScoreboard(MobArmyGame game) {
        this.game = game;
    }

    static Map<String, Integer> remaining(MobArmyMatch.Side side, Function<UUID, String> liveType) {
        Map<String, Integer> counts = new HashMap<>();
        for (MobArmyMatch.CapturedMob mob : side.queue) counts.merge(mob.type, 1, Integer::sum);
        for (String type : side.summons.values()) counts.merge(type, 1, Integer::sum);
        for (UUID entity : side.live.keySet()) {
            String type = liveType.apply(entity);
            if (type != null) counts.merge(type, 1, Integer::sum);
        }
        Map<String, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    boolean applicable(UUID viewer) {
        if (!game.combat() || !SpectatorManager.isSpectator(viewer)) return false;
        MobArmyMatch.Side side = game.side(viewer);
        return side == null || side.finished;
    }

    @Override
    public @NotNull Component getTitle() {
        return Component.translatable("katze.mobarmy.scoreboard.title");
    }

    @Override
    public @NotNull Component[] getLines(@NotNull KatzePlayer viewer) {
        Map<String, Integer> remaining = viewedRemaining(viewer);
        if (remaining == null) return new Component[0];
        Component[] lines = new Component[remaining.size()];
        int index = 0;
        for (String type : remaining.keySet())
            lines[index++] = Component.translatable("entity.minecraft." + type.toLowerCase(Locale.ROOT));
        return lines;
    }

    @Override
    public Integer getLineValue(@NotNull KatzePlayer viewer, int index) {
        Map<String, Integer> remaining = viewedRemaining(viewer);
        if (remaining == null) return null;
        return remaining.values().stream().skip(index).findFirst().orElse(null);
    }

    private @Nullable Map<String, Integer> viewedRemaining(KatzePlayer viewer) {
        MobArmyMatch.Side side = viewedSide(viewer);
        return side == null ? null : remaining(side, MobArmyScoreboard::liveType);
    }

    private @Nullable MobArmyMatch.Side viewedSide(KatzePlayer viewer) {
        MobArmyMatch match = game.match;
        Player camera = viewer.getPlayer();
        if (!applicable(viewer.getUuid()) || match == null || camera == null) return null;
        if (camera.getSpectatorTarget() instanceof Player watched) {
            MobArmyMatch.Side target = match.side(watched.getUniqueId());
            if (target != null && !target.finished) return target;
        }
        int index = game.arena.index(camera.getLocation(), match.sides.size());
        if (index < 0 || index >= match.sides.size()) return null;
        MobArmyMatch.Side side = match.sides.get(index);
        return side.finished ? null : side;
    }

    private static @Nullable String liveType(UUID entity) {
        Entity target = Bukkit.getEntity(entity);
        return target == null ? null : target.getType().name();
    }
}
