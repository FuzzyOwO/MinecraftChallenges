package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.game.entry.EntryReason;
import gg.itzkatze.katze.game.entry.GameEntryPolicy;
import gg.itzkatze.katze.game.entry.GameEntryService;
import gg.itzkatze.katze.game.entry.LeaveReason;
import gg.itzkatze.katze.game.entry.SavedGamePlayerState;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

final class LuckyJumpEntryPolicy implements GameEntryPolicy {

    private final LuckyJumpGame game;

    LuckyJumpEntryPolicy(LuckyJumpGame game) {this.game = game;}

    @Override
    public int priority() {return 300;}

    @Override
    public boolean preparing() {return game.match == null || game.preparing || !game.worlds.ready();}

    @Override
    public boolean finished() {return game.match != null && game.match.phase() == LuckyJumpMatch.Phase.RESULTS;}

    @Override
    public Admission prepare(UUID id, EntryReason reason) {
        LuckyJumpParticipant participant = game.match == null ? null : game.match.participant(id);
        if (participant == null || participant.forfeited() || finished()) return denied();
        Location location;
        if (game.race()) location = participant.finished() ? game.worlds.finish(id) : game.worlds.checkpoint(id, participant.checkpoints());
        else if (game.combat() && game.recoveryTokens.contains(id)) {
            SavedGamePlayerState saved = GameEntryService.get().snapshot().savedStates().get(id);
            if (saved == null) return denied();
            if (game.transitioning && !game.combatPositioned.contains(id)) location = game.worlds.arenaSpawn(game.initialSpawns.get(id));
            else {
                try {location = game.combatOperations.recoveryDestination(id, saved.savedLocation()).orElse(null);} catch (RuntimeException exception) {return denied();}
                if (location == null) return denied();
            }
        } else if (game.combat() && game.transitioning) location = game.worlds.arenaSpawn(game.initialSpawns.get(id));
        else return denied();
        game.authorized.put(id, location.clone());
        return new Admission(true, location, null);
    }

    private Admission denied() {return new Admission(false, null, Component.translatable("katze.game.limbo.rejoin_denied"));}

    @Override
    public void admitted(UUID id, EntryReason reason) {
        game.authorized.remove(id);
        game.admitted(id, reason);
    }

    @Override
    public void left(UUID id, LeaveReason reason) {
        game.departed(id, reason);
    }

    @Override
    public void beforeLobby(UUID id, LeaveReason reason) {
        Location lobby = gg.itzkatze.katze.lobby.LobbyManager.getSpawn();
        if (lobby != null) game.authorized.put(id, lobby);
    }

    @Override
    public void afterLobby(UUID id) {game.authorized.remove(id);}

    @Override
    public void beforeSpectate(UUID id, Location target) {game.authorized.put(id, target.clone());}

    @Override
    public void afterSpectate(UUID id) {game.authorized.remove(id);}

    @Override
    public List<Location> spectatorTargets() {
        if (game.match == null) return List.of();
        return game.match.participants().stream().map(p -> Bukkit.getPlayer(p.playerId())).filter(p -> p != null && !p.isDead())
                .map(Player::getLocation).toList();
    }

}
