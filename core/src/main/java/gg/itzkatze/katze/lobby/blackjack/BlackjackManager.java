package gg.itzkatze.katze.lobby.blackjack;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class BlackjackManager {

    private static final BlackjackManager INSTANCE = new BlackjackManager();

    private final Map<UUID, BlackjackGame> games = new HashMap<>();

    public static BlackjackManager get() {
        return INSTANCE;
    }

    public boolean hasGame(Player player) {
        return games.containsKey(player.getUniqueId());
    }

    public BlackjackGame getGame(Player player) {
        return games.get(player.getUniqueId());
    }

    public void startGame(Player player, int bet) {
        games.put(
                player.getUniqueId(),
                new BlackjackGame(player.getUniqueId(), bet)
        );
    }

    public void endGame(Player player) {
        games.remove(player.getUniqueId());
    }
}
