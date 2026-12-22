package com.malorianxd.skinwalker.games;

import java.util.Arrays;
import java.util.List;

/**
 * Exact Texas Hold'em 5-to-7 card evaluator.
 * Categories:
 * 0 = High Card, 1 = Pair, 2 = Two Pair, 3 = Three of a Kind, 4 = Straight,
 * 5 = Flush, 6 = Full House, 7 = Four of a Kind, 8 = Straight Flush, 9 = Royal Flush.
 */
public final class PokerEvaluator {
    private PokerEvaluator() {
    }

    public static final class HandScore implements Comparable<HandScore> {
        public final int category;
        public final int[] tiebreakers;

        public HandScore(int category, int[] tiebreakers) {
            this.category = category;
            this.tiebreakers = tiebreakers;
        }

        public String getTranslationKey() {
            return switch (category) {
                case 9 -> "gui.skinwalker.poker.rank.royal_flush";
                case 8 -> "gui.skinwalker.poker.rank.straight_flush";
                case 7 -> "gui.skinwalker.poker.rank.four_of_a_kind";
                case 6 -> "gui.skinwalker.poker.rank.full_house";
                case 5 -> "gui.skinwalker.poker.rank.flush";
                case 4 -> "gui.skinwalker.poker.rank.straight";
                case 3 -> "gui.skinwalker.poker.rank.three_of_a_kind";
                case 2 -> "gui.skinwalker.poker.rank.two_pair";
                case 1 -> "gui.skinwalker.poker.rank.pair";
                default -> "gui.skinwalker.poker.rank.high_card";
            };
        }

        @Override
        public int compareTo(HandScore o) {
            if (this.category != o.category) {
                return Integer.compare(this.category, o.category);
            }
            int len = Math.min(this.tiebreakers.length, o.tiebreakers.length);
            for (int i = 0; i < len; i++) {
                int cmp = Integer.compare(this.tiebreakers[i], o.tiebreakers[i]);
                if (cmp != 0) {
                    return cmp;
                }
            }
            return Integer.compare(this.tiebreakers.length, o.tiebreakers.length);
        }
    }

    public static HandScore evaluateBest(List<Integer> cards) {
        int n = cards.size();
        if (n < 5) {
            int[] ranks = new int[n];
            for (int i = 0; i < n; i++) {
                ranks[i] = Card.rank(cards.get(i));
            }
            Arrays.sort(ranks);
            reverse(ranks);
            int[] counts = new int[13];
            for (int r : ranks) {
                counts[r]++;
            }
            int pairRank = -1;
            int tripsRank = -1;
            for (int r = 12; r >= 0; r--) {
                if (counts[r] == 3 && tripsRank < 0) tripsRank = r;
                if (counts[r] == 2 && pairRank < 0) pairRank = r;
            }
            if (tripsRank >= 0) {
                return new HandScore(3, new int[]{tripsRank});
            }
            if (pairRank >= 0) {
                return new HandScore(1, new int[]{pairRank});
            }
            return new HandScore(0, ranks);
        }

        HandScore best = null;
        int[] chosen = new int[5];
        for (int a = 0; a < n - 4; a++) {
            chosen[0] = cards.get(a);
            for (int b = a + 1; b < n - 3; b++) {
                chosen[1] = cards.get(b);
                for (int c = b + 1; c < n - 2; c++) {
                    chosen[2] = cards.get(c);
                    for (int d = c + 1; d < n - 1; d++) {
                        chosen[3] = cards.get(d);
                        for (int e = d + 1; e < n; e++) {
                            chosen[4] = cards.get(e);
                            HandScore s = evaluate5(chosen);
                            if (best == null || s.compareTo(best) > 0) {
                                best = s;
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    private static HandScore evaluate5(int[] five) {
        int[] rankCounts = new int[13];
        int[] ranks = new int[5];
        boolean flush = true;
        int firstSuit = Card.suit(five[0]);

        for (int i = 0; i < 5; i++) {
            int r = Card.rank(five[i]);
            ranks[i] = r;
            rankCounts[r]++;
            if (Card.suit(five[i]) != firstSuit) {
                flush = false;
            }
        }
        Arrays.sort(ranks);
        reverse(ranks);

        int straightHigh = findStraightHigh(rankCounts);
        boolean straight = straightHigh >= 0;

        if (flush && straight) {
            if (straightHigh == 12) {
                return new HandScore(9, new int[]{12}); // Royal Flush
            }
            return new HandScore(8, new int[]{straightHigh}); // Straight Flush
        }

        int quad = -1;
        int trip = -1;
        int pairHigh = -1;
        int pairLow = -1;
        for (int r = 12; r >= 0; r--) {
            int c = rankCounts[r];
            if (c == 4) {
                quad = r;
            } else if (c == 3) {
                trip = r;
            } else if (c == 2) {
                if (pairHigh < 0) pairHigh = r;
                else pairLow = r;
            }
        }

        if (quad >= 0) {
            int kicker = singleHighestExcluding(rankCounts, quad, -1);
            return new HandScore(7, new int[]{quad, kicker});
        }
        if (trip >= 0 && pairHigh >= 0) {
            return new HandScore(6, new int[]{trip, pairHigh});
        }
        if (flush) {
            return new HandScore(5, ranks);
        }
        if (straight) {
            return new HandScore(4, new int[]{straightHigh});
        }
        if (trip >= 0) {
            int[] kickers = kickersExcluding(rankCounts, trip, -1, 2);
            return new HandScore(3, new int[]{trip, kickers[0], kickers[1]});
        }
        if (pairHigh >= 0 && pairLow >= 0) {
            int kicker = singleHighestExcluding(rankCounts, pairHigh, pairLow);
            return new HandScore(2, new int[]{pairHigh, pairLow, kicker});
        }
        if (pairHigh >= 0) {
            int[] kickers = kickersExcluding(rankCounts, pairHigh, -1, 3);
            return new HandScore(1, new int[]{pairHigh, kickers[0], kickers[1], kickers[2]});
        }
        return new HandScore(0, ranks);
    }

    private static int findStraightHigh(int[] rankCounts) {
        // Wheel straight: A-2-3-4-5
        if (rankCounts[12] > 0 && rankCounts[0] > 0 && rankCounts[1] > 0 && rankCounts[2] > 0 && rankCounts[3] > 0) {
            return 3; // 5-high straight
        }
        for (int high = 12; high >= 4; high--) {
            if (rankCounts[high] > 0
                    && rankCounts[high - 1] > 0
                    && rankCounts[high - 2] > 0
                    && rankCounts[high - 3] > 0
                    && rankCounts[high - 4] > 0) {
                return high;
            }
        }
        return -1;
    }

    private static int singleHighestExcluding(int[] rankCounts, int ex1, int ex2) {
        for (int r = 12; r >= 0; r--) {
            if (rankCounts[r] > 0 && r != ex1 && r != ex2) {
                return r;
            }
        }
        return 0;
    }

    private static int[] kickersExcluding(int[] rankCounts, int ex1, int ex2, int count) {
        int[] out = new int[count];
        int idx = 0;
        for (int r = 12; r >= 0 && idx < count; r--) {
            if (rankCounts[r] > 0 && r != ex1 && r != ex2) {
                out[idx++] = r;
            }
        }
        return out;
    }

    private static void reverse(int[] arr) {
        for (int i = 0, j = arr.length - 1; i < j; i++, j--) {
            int tmp = arr[i];
            arr[i] = arr[j];
            arr[j] = tmp;
        }
    }
}
