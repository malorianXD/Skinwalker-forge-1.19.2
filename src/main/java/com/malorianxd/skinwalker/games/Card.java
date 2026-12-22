package com.malorianxd.skinwalker.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Compact 0..51 playing card encoding:
 * suit = card / 13 (0=Clubs, 1=Diamonds, 2=Hearts, 3=Spades)
 * rank = card % 13 (0=2, 1=3, ..., 8=10, 9=J, 10=Q, 11=K, 12=A)
 */
public final class Card {
    public static final int SUIT_CLUBS = 0;
    public static final int SUIT_DIAMONDS = 1;
    public static final int SUIT_HEARTS = 2;
    public static final int SUIT_SPADES = 3;

    private static final String[] RANK_LABELS = {"2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A"};
    private static final String[] SUIT_SYMBOLS = {"♣", "♦", "♥", "♠"};

    private Card() {
    }

    public static int of(int suit, int rank) {
        return suit * 13 + rank;
    }

    public static int suit(int card) {
        return Math.floorDiv(card, 13);
    }

    public static int rank(int card) {
        return Math.floorMod(card, 13);
    }

    public static boolean isRed(int card) {
        int s = suit(card);
        return s == SUIT_DIAMONDS || s == SUIT_HEARTS;
    }

    public static String rankLabel(int card) {
        return RANK_LABELS[rank(card)];
    }

    public static String suitSymbol(int card) {
        return SUIT_SYMBOLS[suit(card)];
    }

    public static String suitSymbolBySuit(int suit) {
        return SUIT_SYMBOLS[Math.floorMod(suit, 4)];
    }

    public static String label(int card) {
        if (card < 0 || card >= 52) {
            return "??";
        }
        return rankLabel(card) + suitSymbol(card);
    }

    /** Standard Blackjack value (Ace returns 11; caller reduces to 1 while busting). */
    public static int blackjackValue(int card) {
        int r = rank(card);
        if (r <= 8) {
            return r + 2; // 2..10
        }
        if (r <= 11) {
            return 10; // J, Q, K
        }
        return 11; // Ace
    }

    public static int blackjackTotal(List<Integer> hand) {
        int total = 0;
        int aces = 0;
        for (int c : hand) {
            int v = blackjackValue(c);
            total += v;
            if (rank(c) == 12) {
                aces++;
            }
        }
        while (total > 21 && aces > 0) {
            total -= 10;
            aces--;
        }
        return total;
    }

    public static boolean canDurakBeat(int defenseCard, int attackCard, int trumpSuit) {
        int defSuit = suit(defenseCard);
        int atkSuit = suit(attackCard);
        if (defSuit == atkSuit) {
            return rank(defenseCard) > rank(attackCard);
        }
        return defSuit == trumpSuit && atkSuit != trumpSuit;
    }

    public static List<Integer> shuffledDeck52(Random rng) {
        List<Integer> deck = new ArrayList<>(52);
        for (int i = 0; i < 52; i++) {
            deck.add(i);
        }
        Collections.shuffle(deck, rng);
        return deck;
    }

    /** 36-card Russian deck (6 through Ace) for Durak. */
    public static List<Integer> shuffledDeck36(Random rng) {
        List<Integer> deck = new ArrayList<>(36);
        for (int s = 0; s < 4; s++) {
            for (int r = 4; r < 13; r++) {
                deck.add(of(s, r));
            }
        }
        Collections.shuffle(deck, rng);
        return deck;
    }
}
