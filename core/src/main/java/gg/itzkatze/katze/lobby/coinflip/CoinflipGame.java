
package gg.itzkatze.katze.lobby.coinflip;

import java.util.UUID;

public class CoinflipGame {

    private final UUID creator;
    private final UUID opponent;
    private final int bet;
    private final CoinflipSide creatorSide;
    private final CoinflipSide opponentSide;

    public CoinflipGame(CoinflipChallenge challenge, UUID opponent) {
        this.creator = challenge.getCreator();
        this.opponent = opponent;
        this.bet = challenge.getBet();
        this.creatorSide = challenge.getSide();
        this.opponentSide = challenge.getSide().opposite();
    }

    public UUID getCreator() {
        return creator;
    }

    public UUID getOpponent() {
        return opponent;
    }

    public int getBet() {
        return bet;
    }

    public CoinflipSide getCreatorSide() {
        return creatorSide;
    }

    public CoinflipSide getOpponentSide() {
        return opponentSide;
    }
}
