package gg.itzkatze.katze.lobby.leaderbord;

import gg.itzkatze.katze.level.LevelCurve;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticCatalog;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticStore;
import gg.itzkatze.katze.lobby.cosmetics.Standing;
import gg.itzkatze.katze.player.data.PlayerDataStore;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeaderboardLevelRankingTest {

    @TempDir Path directory;

    @Test
    void levelBoardOrdersByLevelThenXp() {
        PlayerDataStore data = store();
        int base = 3;
        leveled(data, "alice", LevelCurve.totalFor(base));
        leveled(data, "bob", LevelCurve.totalFor(base + 1) - 1);
        leveled(data, "clara", LevelCurve.totalFor(base + 1));
        CosmeticStore boards = new CosmeticStore(data, CosmeticCatalog.of(List.of()));

        List<Standing> standings = boards.top(LeaderboardMetric.LEVEL, 10);

        assertEquals(List.of("clara", "bob", "alice"), standings.stream().map(Standing::name).toList());
        assertEquals(List.of(base + 1, base, base), standings.stream().map(Standing::value).toList());
    }

    @Test
    void levelBoardExcludesZeroXpPlayers() {
        PlayerDataStore data = store();
        UUID rookie = UUID.randomUUID();
        data.profile(rookie, "rookie");
        UUID pro = UUID.randomUUID();
        data.profile(pro, "pro").setXp((int) LevelCurve.totalFor(2));
        CosmeticStore boards = new CosmeticStore(data, CosmeticCatalog.of(List.of()));

        List<String> names = boards.top(LeaderboardMetric.LEVEL, 10).stream().map(Standing::name).toList();

        assertFalse(names.contains("rookie"));
        assertTrue(names.contains("pro"));
        assertEquals(OptionalInt.empty(), boards.rank(LeaderboardMetric.LEVEL, rookie));
    }

    @Test
    void cosmeticBoardStillExcludesZeroAndRanksPoints() {
        PlayerDataStore data = store();
        UUID flat = UUID.randomUUID();
        data.profile(flat, "flat").setXp((int) LevelCurve.totalFor(5));
        CosmeticStore boards = new CosmeticStore(data, CosmeticCatalog.of(List.of()));
        boards.addPoints(player(UUID.randomUUID(), "earner"), 100);

        List<Standing> standings = boards.top(LeaderboardMetric.LIFETIME_POINTS, 10);

        assertEquals(List.of("earner"), standings.stream().map(Standing::name).toList());
        assertEquals(100, standings.get(0).value());
    }

    private PlayerDataStore store() {
        return new PlayerDataStore(directory.resolve("players.json"), (task, ticks) -> {});
    }

    private static void leveled(PlayerDataStore data, String name, long xp) {
        data.profile(UUID.randomUUID(), name).setXp((int) Math.min(xp, Integer.MAX_VALUE));
    }

    private static Player player(UUID id, String name) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (instance, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getName" -> name;
                    default -> throw new AssertionError(method.getName());
                });
    }
}
