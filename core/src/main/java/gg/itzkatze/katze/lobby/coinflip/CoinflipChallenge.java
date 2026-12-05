package gg.itzkatze.katze.lobby.coinflip;

import java.util.UUID;

public class CoinflipChallenge {

    private final UUID id;
    private final UUID creator;
    private final String creatorName;
    private final int bet;
    private final CoinflipSide side;
    private final long createdAt;

    public CoinflipChallenge(UUID creator, String creatorName, int bet, CoinflipSide side) {
        this.id = UUID.randomUUID();
        this.creator = creator;
        this.creatorName = creatorName;
        this.bet = bet;
        this.side = side;
        this.createdAt = System.currentTimeMillis();
    }

    public UUID getId() {
        return id;
    }

    public UUID getCreator() {
        return creator;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public int getBet() {
        return bet;
    }

    public CoinflipSide getSide() {
        return side;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() - createdAt >= 600_000L;
    }
}
