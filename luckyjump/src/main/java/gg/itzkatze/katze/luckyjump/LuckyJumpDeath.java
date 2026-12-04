package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.TextArg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

final class LuckyJumpDeath {

    private LuckyJumpDeath() {}

    static void announceAndRespawn(Player player, boolean combat, LuckyJumpMatch match) {
        Player killer = player.getKiller();
        LuckyJumpParticipant victimParticipant = match == null ? null : match.participant(player.getUniqueId());
        LuckyJumpParticipant killerParticipant = match == null || killer == null ? null : match.participant(killer.getUniqueId());
        Component victimName = victimParticipant == null ? Component.text(player.getName()) : LuckyJumpColors.name(victimParticipant);
        Component killerName = killerParticipant == null ? (killer == null ? Component.empty() : Component.text(killer.getName())) : LuckyJumpColors.name(
                killerParticipant);
        KatzeGames.broadcast(killer == null
                ? Component.translatable("katze.luckyjump.death.environment", TextArg.component("player", victimName))
                : Component.translatable("katze.luckyjump.death.killed", TextArg.component("player", victimName), TextArg.component("killer", killerName)));
        if (combat && killer != null && killerParticipant != null && victimParticipant != null
                && killerParticipant != victimParticipant && !killerParticipant.sideId().equals(victimParticipant.sideId())) {
            KatzePlayer.adapt(killer).sendMessage(Component.translatable("katze.luckyjump.kill.personal", TextArg.text("player", player.getName())));
            KatzePlayer.adapt(player).sendMessage(Component.translatable(
                    "katze.luckyjump.death.personal",
                    TextArg.text("killer", killer.getName()),
                    TextArg.decimal("hearts", killer.getHealth() / 2.0)
            ));
        }
        Bukkit.getScheduler().runTask(
                KatzeGames.get(), () -> {
                    if (player.isOnline() && player.isDead()) player.spigot().respawn();
                }
        );
    }

}


