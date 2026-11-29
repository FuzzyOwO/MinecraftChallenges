package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.TimerRegistry;
import gg.itzkatze.katze.luckyjump.arena.ArenaCatalog;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpWorlds;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpRoundEndTest {

    private LuckyJumpMatch finished(UUID winner, UUID eliminated) {
        LuckyJumpMatch match = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(winner, "Winner", null), new LuckyJumpMatch.RosterEntry(eliminated, "Eliminated", null)),
                0
        );
        match.ready();
        for (int i = 0; i < LuckyJumpMatch.RACE_TICKS; i++) match.tick(true);
        for (int i = 0; i < 3; i++) match.arenaDeath(eliminated, UUID.randomUUID(), winner);
        assertTrue(match.finishResults());
        return match;
    }

    @Test
    void resultsStopTheRunningTimerOnce() {
        GameTimer previous = TimerRegistry.getTimer();
        TimerRegistry.resetToNoOp();
        GameTimer timer = TimerRegistry.getTimer();
        timer.setMode(GameTimer.Mode.COUNT_UP);
        timer.start();
        try {
            LuckyJumpResults results = new LuckyJumpResults(message -> {});
            LuckyJumpMatch match = finished(UUID.randomUUID(), UUID.randomUUID());
            assertTrue(results.emit(match));
            assertFalse(timer.isRunning());
            assertFalse(results.emit(match));
        } finally {TimerRegistry.setTimer(previous);}
    }

    @Test
    void eliminatedPlayerRespawnsInArenaEvenAfterResults() throws Exception {
        UUID eliminated = UUID.randomUUID();
        LuckyJumpGame game = new LuckyJumpGame(null);
        game.match = finished(UUID.randomUUID(), eliminated);
        World arena = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class}, (proxy, method, args) -> null);
        World forest = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class}, (proxy, method, args) -> null);
        Field worldField = LuckyJumpWorlds.class.getDeclaredField("arenaWorld");
        worldField.setAccessible(true);
        worldField.set(game.worlds, arena);
        Field arenaField = LuckyJumpWorlds.class.getDeclaredField("arena");
        arenaField.setAccessible(true);
        arenaField.set(game.worlds, ArenaCatalog.development());
        Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> method.getName().equals("getUniqueId") ? eliminated : null
        );
        AtomicInteger scheduled = new AtomicInteger();
        BukkitScheduler scheduler = (BukkitScheduler) Proxy.newProxyInstance(
                BukkitScheduler.class.getClassLoader(),
                new Class<?>[]{BukkitScheduler.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("runTask")) scheduled.incrementAndGet();
                    return null;
                }
        );
        Server server = (Server) Proxy.newProxyInstance(
                Server.class.getClassLoader(),
                new Class<?>[]{Server.class},
                (proxy, method, args) -> method.getName().equals("getScheduler") ? scheduler : null
        );
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        Object previous = serverField.get(null);
        serverField.set(null, server);
        try {
            PlayerRespawnEvent event = new PlayerRespawnEvent(player, new Location(forest, 1, 70, 1), false, false, false, PlayerRespawnEvent.RespawnReason.DEATH);
            game.combatOperations.respawn(event, UUID.randomUUID());
            assertSame(arena, event.getRespawnLocation().getWorld());
            assertEquals(1, scheduled.get());
        } finally {serverField.set(null, previous);}
    }

}
