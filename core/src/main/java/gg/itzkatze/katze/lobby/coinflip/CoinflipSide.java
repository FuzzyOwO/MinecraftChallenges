package gg.itzkatze.katze.lobby.coinflip;

public enum CoinflipSide {
    HEADS,
    TAILS;

    public CoinflipSide opposite() {
        return this == HEADS ? TAILS : HEADS;
    }

    public String getDisplayName() {
        return this == HEADS ? "Heads" : "Tails";
    }
}
