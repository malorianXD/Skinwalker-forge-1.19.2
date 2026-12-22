package com.malorianxd.skinwalker.games;

/**
 * Kingdom Come: Deliverance 2 style Farkle ("Зонк") dice scoring engine.
 * - Single 1 = 100, Single 5 = 50
 * - Straight 1-2-3-4-5-6 = 1500
 * - Partial straight 1-2-3-4-5 = 500
 * - Partial straight 2-3-4-5-6 = 750
 * - Triple 1s = 1000, Triple N (2..6) = N * 100
 * - 4/5/6 of a kind multiply the triple score by 2 / 4 / 8
 * First player to 4000 points wins.
 */
public final class FarkleRules {
    public static final int TARGET_SCORE = 4000;

    private FarkleRules() {
    }

    public static final class ScoreResult {
        public final int score;
        public final boolean valid;

        public ScoreResult(int score, boolean valid) {
            this.score = score;
            this.valid = valid;
        }
    }

    public static ScoreResult scoreSelection(int[] selectedValues) {
        if (selectedValues == null || selectedValues.length == 0) {
            return new ScoreResult(0, false);
        }
        int[] counts = new int[7]; // indices 1..6
        for (int v : selectedValues) {
            if (v < 1 || v > 6) {
                return new ScoreResult(0, false);
            }
            counts[v]++;
        }

        int total = 0;

        // 1) Full straight 1-2-3-4-5-6 = 1500
        if (selectedValues.length == 6
                && counts[1] == 1 && counts[2] == 1 && counts[3] == 1
                && counts[4] == 1 && counts[5] == 1 && counts[6] == 1) {
            return new ScoreResult(1500, true);
        }

        // 2) Partial straight 2-3-4-5-6 = 750 (may coexist with an extra 1 or 5)
        if (counts[2] >= 1 && counts[3] >= 1 && counts[4] >= 1 && counts[5] >= 1 && counts[6] >= 1) {
            counts[2]--; counts[3]--; counts[4]--; counts[5]--; counts[6]--;
            total += 750;
        } else if (counts[1] >= 1 && counts[2] >= 1 && counts[3] >= 1 && counts[4] >= 1 && counts[5] >= 1) {
            // 3) Partial straight 1-2-3-4-5 = 500
            counts[1]--; counts[2]--; counts[3]--; counts[4]--; counts[5]--;
            total += 500;
        }

        // 4) Triples, quads, quints, sextuples
        for (int face = 1; face <= 6; face++) {
            int c = counts[face];
            if (c >= 3) {
                int baseTriple = (face == 1) ? 1000 : face * 100;
                int mult = 1 << (c - 3); // 3->1, 4->2, 5->4, 6->8
                total += baseTriple * mult;
                counts[face] = 0;
            }
        }

        // 5) Remaining single 1s and 5s
        if (counts[1] > 0) {
            total += counts[1] * 100;
            counts[1] = 0;
        }
        if (counts[5] > 0) {
            total += counts[5] * 50;
            counts[5] = 0;
        }

        // Reject if any non-scoring dice remain selected
        for (int face = 1; face <= 6; face++) {
            if (counts[face] != 0) {
                return new ScoreResult(0, false);
            }
        }
        return new ScoreResult(total, total > 0);
    }

    public static boolean hasAnyScoringDie(int[] dice, int lockedMask) {
        int[] counts = new int[7];
        int activeCount = 0;
        for (int i = 0; i < dice.length; i++) {
            if ((lockedMask & (1 << i)) != 0) {
                continue;
            }
            int v = dice[i];
            if (v >= 1 && v <= 6) {
                counts[v]++;
                activeCount++;
            }
        }
        if (activeCount == 0) {
            return false;
        }
        if (counts[1] > 0 || counts[5] > 0) {
            return true;
        }
        if (counts[2] >= 1 && counts[3] >= 1 && counts[4] >= 1 && counts[5] >= 1 && counts[6] >= 1) {
            return true;
        }
        for (int face = 2; face <= 6; face++) {
            if (counts[face] >= 3) {
                return true;
            }
        }
        return false;
    }

    public static int[] extractSelected(int[] dice, int selectedMask, int lockedMask) {
        int count = 0;
        for (int i = 0; i < dice.length; i++) {
            if ((selectedMask & (1 << i)) != 0 && (lockedMask & (1 << i)) == 0) {
                count++;
            }
        }
        int[] out = new int[count];
        int idx = 0;
        for (int i = 0; i < dice.length; i++) {
            if ((selectedMask & (1 << i)) != 0 && (lockedMask & (1 << i)) == 0) {
                out[idx++] = dice[i];
            }
        }
        return out;
    }
}
