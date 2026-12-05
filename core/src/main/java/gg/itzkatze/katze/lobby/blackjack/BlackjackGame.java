
package gg.itzkatze.katze.lobby.blackjack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class BlackjackGame {

    private final UUID playerId;
    private final int bet;

    private final List<BlackjackCard> deck = BlackjackCard.createDeck();
    private final List<BlackjackCard> playerCards = new ArrayList<>();
    private final List<BlackjackCard> dealerCards = new ArrayList<>();

    public BlackjackGame(UUID playerId, int bet) {
        this.playerId = playerId;
        this.bet = bet;

        playerCards.add(drawCard());
        dealerCards.add(drawCard());
        playerCards.add(drawCard());
        dealerCards.add(drawCard());
    }

    private BlackjackCard drawCard() {
        if (deck.isEmpty()) {
            throw new IllegalStateException("Deck is empty!");
        }

        return deck.remove(0);
    }

    public void hit() {
        playerCards.add(drawCard());
    }

    public void dealerHit() {
        dealerCards.add(drawCard());
    }

    public int getPlayerValue() {
        return calculateValue(playerCards);
    }

    public int getDealerValue() {
        return calculateValue(dealerCards);
    }

    private int calculateValue(List<BlackjackCard> cards) {
        int value = 0;
        int aces = 0;

        for (BlackjackCard card : cards) {
            value += card.getValue();

            if (card.isAce()) {
                aces++;
            }
        }

        while (value > 21 && aces > 0) {
            value -= 10;
            aces--;
        }

        return value;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public int getBet() {
        return bet;
    }

    public List<BlackjackCard> getPlayerCards() {
        return playerCards;
    }

    public List<BlackjackCard> getDealerCards() {
        return dealerCards;
    }
}
