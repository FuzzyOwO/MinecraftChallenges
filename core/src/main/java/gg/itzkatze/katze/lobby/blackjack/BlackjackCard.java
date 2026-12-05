
package gg.itzkatze.katze.lobby.blackjack;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BlackjackCard {

    public enum Suit {
        HEARTS("HEART", "♥"),
        DIAMONDS("Diamond", "♦"),
        SPADES("Spades", "♠"),
        CLUBS("Clubs", "♣");

        private final String displayName;
        private final String symbol;

        Suit(String displayName, String symbol) {
            this.displayName = displayName;
            this.symbol = symbol;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getSymbol() {
            return symbol;
        }
    }

    public enum Rank {
        ACE("Ass", 11, Material.NETHER_STAR),
        TWO("2", 2, Material.OAK_PLANKS),
        THREE("3", 3, Material.STONE),
        FOUR("4", 4, Material.IRON_INGOT),
        FIVE("5", 5, Material.GOLD_INGOT),
        SIX("6", 6, Material.DIAMOND),
        SEVEN("7", 7, Material.EMERALD),
        EIGHT("8", 8, Material.LAPIS_LAZULI),
        NINE("9", 9, Material.REDSTONE),
        TEN("10", 10, Material.OBSIDIAN),
        JACK("Jack", 10, Material.NETHERITE_INGOT),
        QUEEN("Queen", 10, Material.NETHERITE_INGOT),
        KING("King", 10, Material.NETHERITE_INGOT);

        private final String displayName;
        private final int value;
        private final Material material;

        Rank(String displayName, int value, Material material) {
            this.displayName = displayName;
            this.value = value;
            this.material = material;
        }

        public String getDisplayName() {
            return displayName;
        }

        public int getValue() {
            return value;
        }

        public Material getMaterial() {
            return material;
        }
    }

    private final Suit suit;
    private final Rank rank;

    public BlackjackCard(Suit suit, Rank rank) {
        this.suit = suit;
        this.rank = rank;
    }

    public Suit getSuit() {
        return suit;
    }

    public Rank getRank() {
        return rank;
    }

    public int getValue() {
        return rank.getValue();
    }

    public boolean isAce() {
        return rank == Rank.ACE;
    }

    public Material getMaterial() {
        return rank.getMaterial();
    }

    public String getDisplayName() {
        return rank.getDisplayName() + " " + suit.getSymbol();
    }

    public static List<BlackjackCard> createDeck() {
        List<BlackjackCard> deck = new ArrayList<>();

        for (Suit suit : Suit.values()) {
            for (Rank rank : Rank.values()) {
                deck.add(new BlackjackCard(suit, rank));
            }
        }

        Collections.shuffle(deck);
        return deck;
    }
}
