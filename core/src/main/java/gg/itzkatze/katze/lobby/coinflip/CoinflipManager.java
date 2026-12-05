
package gg.itzkatze.katze.lobby.coinflip;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticStore;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.*;

public class CoinflipManager implements Listener {

    private static CoinflipManager instance;

    private final KatzeGames plugin;
    private final Map<UUID, CoinflipChallenge> challenges = new LinkedHashMap<>();
    private final Map<UUID, CoinflipGame> activeGames = new HashMap<>();
    private final Map<UUID, Integer> pendingPoints = new HashMap<>();

    public CoinflipManager(KatzeGames plugin) {
        this.plugin = plugin;
        instance = this;

        Bukkit.getScheduler().runTaskTimer(plugin, this::expireChallenges, 20L, 20L);
    }

    public static CoinflipManager get() {
        return instance;
    }

    public Collection<CoinflipChallenge> getChallenges() {
        return Collections.unmodifiableCollection(challenges.values());
    }

    public boolean isPlaying(UUID player) {
        return activeGames.containsKey(player) || serverGames.containsKey(player);
    }

    public boolean createChallenge(Player player, int bet, CoinflipSide side) {
        if (bet <= 0
                || isPlaying(player.getUniqueId())
                || getOwnChallenge(player.getUniqueId()) != null) {
            return false;
        }

        if (!CosmeticStore.get().spendPoints(player, bet)) {
            return false;
        }

        CoinflipChallenge challenge = new CoinflipChallenge(
                player.getUniqueId(),
                player.getName(),
                bet,
                side
        );

        challenges.put(challenge.getId(), challenge);
        return true;
    }

    public CoinflipGame acceptChallenge(Player opponent, UUID challengeId) {
        CoinflipChallenge challenge = challenges.get(challengeId);

        if (challenge == null || challenge.isExpired()) {
            if (challenge != null) {
                challenges.remove(challengeId);
                refund(challenge.getCreator(), challenge.getBet());
            }
            return null;
        }

        if (challenge.getCreator().equals(opponent.getUniqueId())) {
            return null;
        }

        if (isPlaying(opponent.getUniqueId()) || isPlaying(challenge.getCreator())) {
            return null;
        }

        Player creator = Bukkit.getPlayer(challenge.getCreator());

        if (creator == null || !creator.isOnline()) {
            challenges.remove(challengeId);
            refund(challenge.getCreator(), challenge.getBet());
            return null;
        }

        if (!CosmeticStore.get().spendPoints(opponent, challenge.getBet())) {
            return null;
        }

        challenges.remove(challengeId);

        CoinflipGame game = new CoinflipGame(challenge, opponent.getUniqueId());

        activeGames.put(game.getCreator(), game);
        activeGames.put(game.getOpponent(), game);

        return game;
    }

    public CoinflipChallenge getChallenge(UUID challengeId) {
        return challenges.get(challengeId);
    }

    public boolean startServerGame(Player player, int bet) {
        if (bet <= 0 || isPlaying(player.getUniqueId())) {
            return false;
        }

        if (!CosmeticStore.get().spendPoints(player, bet)) {
            return false;
        }

        serverGames.put(player.getUniqueId(), bet);
        return true;
    }

    private final Map<UUID, Integer> serverGames = new HashMap<>();

    public void finishServerGame(Player player, boolean playerWon) {
        UUID uuid = player.getUniqueId();
        Integer bet = serverGames.remove(uuid);

        if (bet == null) {
            return;
        }

        if (playerWon) {
            credit(uuid, bet * 2);
            player.sendMessage(Component.text("§aYou Won! §7+" + (bet * 2) + " Points."));
        } else {
            player.sendMessage(Component.text("§cThe Server Won. §7DYou lost your bet."));
        }
    }

    public void finishPvpGame(CoinflipGame game, CoinflipSide result) {
        if (game == null || activeGames.get(game.getCreator()) != game) {
            return;
        }

        activeGames.remove(game.getCreator());
        activeGames.remove(game.getOpponent());

        UUID winner = result == game.getCreatorSide()
                ? game.getCreator()
                : game.getOpponent();

        int payout = game.getBet() * 2;
        credit(winner, payout);

        sendResult(Bukkit.getPlayer(game.getCreator()), winner, payout);
        sendResult(Bukkit.getPlayer(game.getOpponent()), winner, payout);
    }

    private void sendResult(Player player, UUID winner, int payout) {
        if (player == null) {
            return;
        }

        if (player.getUniqueId().equals(winner)) {
            player.sendMessage(Component.text("§aYou won the Coinflip! §7+" + payout + " Points."));
        } else {
            player.sendMessage(Component.text("§cYou lost the Coinflip."));
        }
    }

    public void cancelPvpGame(CoinflipGame game) {
        if (game == null || activeGames.get(game.getCreator()) != game) {
            return;
        }

        activeGames.remove(game.getCreator());
        activeGames.remove(game.getOpponent());

        refund(game.getCreator(), game.getBet());
        refund(game.getOpponent(), game.getBet());
    }

    private void expireChallenges() {
        Iterator<CoinflipChallenge> iterator = challenges.values().iterator();

        while (iterator.hasNext()) {
            CoinflipChallenge challenge = iterator.next();

            if (challenge.isExpired()) {
                iterator.remove();
                refund(challenge.getCreator(), challenge.getBet());
            }
        }
    }

    private void refund(UUID uuid, int amount) {
        credit(uuid, amount);

        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            player.sendMessage(Component.text("§eYour Coinflip bet was refunded."));
        }
    }

    private void credit(UUID uuid, int amount) {
        Player player = Bukkit.getPlayer(uuid);

        if (player != null) {
            CosmeticStore.get().addPoints(player, amount);
        } else {
            pendingPoints.merge(uuid, amount, Integer::sum);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Integer points = pendingPoints.remove(player.getUniqueId());

        if (points != null && points > 0) {
            CosmeticStore.get().addPoints(player, points);
            player.sendMessage(Component.text("§aYou collected " + points + " leftover points."));
        }
    }

    public CoinflipChallenge getOwnChallenge(UUID playerId) {
        for (CoinflipChallenge challenge : challenges.values()) {
            if (challenge.getCreator().equals(playerId)) {
                return challenge;
            }
        }

        return null;
    }

    public boolean cancelOwnChallenge(Player player) {
        CoinflipChallenge challenge = getOwnChallenge(player.getUniqueId());

        if (challenge == null) {
            return false;
        }

        challenges.remove(challenge.getId());
        refund(challenge.getCreator(), challenge.getBet());

        return true;
    }
}
