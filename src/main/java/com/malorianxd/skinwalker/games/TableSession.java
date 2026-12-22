package com.malorianxd.skinwalker.games;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Authoritative server state machine for a single Game Table (1..3 human players, zero mobs).
 * Supports solo activation (1 human) so all 4 games can be tested and played alone immediately,
 * and seamlessly scales up to 3 human players with strict per-viewer private card filtering.
 */
public final class TableSession {
    public static final int MAX_PLAYERS = 3;
    public static final int STARTING_CHIPS = 1000;

    private final Random rng;
    private final List<Seat> seats = new ArrayList<>();
    private GameType selectedGame = GameType.POKER;
    private boolean inGame = false;
    private String statusKey = "gui.skinwalker.status.lobby";
    private String statusArg = "";

    // --- Poker state ---
    private List<Integer> pokerDeck = new ArrayList<>();
    private List<Integer> pokerCommunity = new ArrayList<>();
    private List<Integer> pokerTableHand = new ArrayList<>(); // House comparison deal for solo mode only
    private int pokerStage = 0; // 0=Preflop, 1=Flop, 2=Turn, 3=River, 4=Showdown
    private int pokerPot = 0;
    private int pokerCurrentBet = 0;
    private int pokerTurnIdx = 0;
    private int pokerWinnerIdx = -1; // -2 = house table hand in solo, -3 = tie
    private String pokerWinningRankKey = "";

    // --- Blackjack state ---
    private List<Integer> bjDeck = new ArrayList<>();
    private List<Integer> bjDealerHand = new ArrayList<>();
    private boolean bjDealerRevealed = false;
    private boolean bjRoundOver = false;
    private int bjTurnIdx = 0;
    private int bjSelectedBet = 50;

    // --- Dice (Farkle / KCD2) state ---
    private final int[] diceValues = new int[6];
    private int diceLockedMask = 0;
    private int diceSelectedMask = 0;
    private int diceTurnScore = 0;
    private int diceTurnIdx = 0;
    private boolean diceFarkled = false;
    private boolean diceHotDice = false;
    private boolean diceRoundOver = false;
    private int diceWinnerIdx = -1;

    // --- Durak state ---
    private List<Integer> durakDeck = new ArrayList<>();
    private int durakTrumpCard = -1;
    private int durakTrumpSuit = Card.SUIT_SPADES;
    private final List<Integer> durakTableAttacks = new ArrayList<>();
    private final List<Integer> durakTableDefenses = new ArrayList<>();
    private int durakAttackerIdx = 0;
    private int durakDefenderIdx = 0;
    private boolean durakRoundOver = false;
    private int durakLoserIdx = -1; // -2 = player won solo practice!

    public static final class Seat {
        public final UUID uuid;
        public final String name;
        public int chips = STARTING_CHIPS;
        public int bet = 0;
        public boolean folded = false;
        public boolean acted = false;
        public boolean bjDone = false;
        public String bjOutcomeKey = "";
        public int diceTotal = 0;
        public final List<Integer> hand = new ArrayList<>();

        public Seat(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }
    }

    public TableSession(Random rng) {
        this.rng = rng;
    }

    public TableSession() {
        this(new Random());
    }

    // --- Seat / Lobby Management ---

    public int getPlayerCount() {
        return seats.size();
    }

    public boolean isInGame() {
        return inGame;
    }

    public GameType getSelectedGame() {
        return selectedGame;
    }

    public boolean hasPlayer(UUID uuid) {
        return findSeatIndex(uuid) >= 0;
    }

    public List<UUID> getPlayerUuids() {
        List<UUID> out = new ArrayList<>(seats.size());
        for (Seat s : seats) {
            out.add(s.uuid);
        }
        return out;
    }

    public boolean joinPlayer(UUID uuid, String name) {
        int existing = findSeatIndex(uuid);
        if (existing >= 0) {
            return true;
        }
        if (seats.size() >= MAX_PLAYERS) {
            return false;
        }
        seats.add(new Seat(uuid, name));
        if (!inGame) {
            setStatus("gui.skinwalker.status.lobby", "");
        }
        return true;
    }

    public void leavePlayer(UUID uuid) {
        int idx = findSeatIndex(uuid);
        if (idx < 0) {
            return;
        }
        seats.remove(idx);
        if (seats.isEmpty()) {
            inGame = false;
            return;
        }
        if (inGame) {
            inGame = false;
            setStatus("gui.skinwalker.status.player_left", "");
        }
    }

    public int findSeatIndex(UUID uuid) {
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).uuid.equals(uuid)) {
                return i;
            }
        }
        return -1;
    }

    public void handleAction(UUID actor, String action, int arg) {
        int seatIdx = findSeatIndex(actor);
        if (seatIdx < 0) {
            return;
        }

        switch (action) {
            case "select_game" -> {
                if (!inGame) {
                    selectedGame = GameType.byId(arg);
                    setStatus("gui.skinwalker.status.lobby", "");
                }
            }
            case "start_game" -> startGame();
            case "return_lobby" -> {
                inGame = false;
                setStatus("gui.skinwalker.status.lobby", "");
            }
            case "new_round" -> {
                if (inGame) {
                    startCurrentGameRound();
                }
            }
            default -> {
                if (!inGame) {
                    return;
                }
                switch (selectedGame) {
                    case POKER -> handlePokerAction(seatIdx, action);
                    case BLACKJACK -> handleBlackjackAction(seatIdx, action);
                    case DICE -> handleDiceAction(seatIdx, action, arg);
                    case DURAK -> handleDurakAction(seatIdx, action, arg);
                }
            }
        }
    }

    public boolean startGame() {
        if (seats.isEmpty()) {
            return false;
        }
        inGame = true;
        for (Seat s : seats) {
            if (s.chips < 50) {
                s.chips = STARTING_CHIPS;
            }
            s.diceTotal = 0;
        }
        startCurrentGameRound();
        return true;
    }

    private void startCurrentGameRound() {
        switch (selectedGame) {
            case POKER -> startPokerRound();
            case BLACKJACK -> startBlackjackRound();
            case DICE -> startDiceGame();
            case DURAK -> startDurakRound();
        }
    }

    // ==================== POKER (TEXAS HOLD'EM) ====================

    private void startPokerRound() {
        pokerDeck = Card.shuffledDeck52(rng);
        pokerCommunity = new ArrayList<>(5);
        pokerTableHand = new ArrayList<>(2);
        pokerStage = 0;
        pokerPot = 0;
        pokerCurrentBet = 10;
        pokerTurnIdx = 0;
        pokerWinnerIdx = -1;
        pokerWinningRankKey = "";

        for (Seat s : seats) {
            s.hand.clear();
            s.folded = false;
            s.acted = false;
            if (s.chips < 20) {
                s.chips = STARTING_CHIPS;
            }
            int ante = Math.min(10, s.chips);
            s.chips -= ante;
            s.bet = ante;
            pokerPot += ante;
            s.hand.add(draw(pokerDeck));
            s.hand.add(draw(pokerDeck));
        }

        if (seats.size() == 1) {
            // House comparison deal for solo testing (no mob player!)
            pokerTableHand.add(draw(pokerDeck));
            pokerTableHand.add(draw(pokerDeck));
            pokerPot += 10;
        }

        for (int i = 0; i < 5; i++) {
            pokerCommunity.add(draw(pokerDeck));
        }
        setStatus("gui.skinwalker.status.poker.preflop", "");
    }

    private void handlePokerAction(int seatIdx, String action) {
        if (pokerStage >= 4 || seatIdx != pokerTurnIdx) {
            return;
        }
        Seat seat = seats.get(seatIdx);
        if (seat.folded) {
            return;
        }

        switch (action) {
            case "check_call" -> {
                int toCall = Math.max(0, pokerCurrentBet - seat.bet);
                int pay = Math.min(toCall, seat.chips);
                seat.chips -= pay;
                seat.bet += pay;
                pokerPot += pay;
                if (seats.size() == 1 && pay > 0) {
                    pokerPot += pay;
                }
                seat.acted = true;
                advancePokerTurn();
            }
            case "raise" -> {
                int raiseAmt = 50;
                int targetBet = pokerCurrentBet + raiseAmt;
                int toPay = Math.max(0, targetBet - seat.bet);
                int pay = Math.min(toPay, seat.chips);
                if (pay <= 0) {
                    seat.acted = true;
                } else {
                    seat.chips -= pay;
                    seat.bet += pay;
                    pokerPot += pay;
                    if (seats.size() == 1) {
                        pokerPot += pay;
                    }
                    pokerCurrentBet = Math.max(pokerCurrentBet, seat.bet);
                    for (Seat other : seats) {
                        if (other != seat && !other.folded && other.chips > 0) {
                            other.acted = false;
                        }
                    }
                    seat.acted = true;
                }
                advancePokerTurn();
            }
            case "fold" -> {
                seat.folded = true;
                seat.acted = true;
                if (countActivePokerSeats() <= 1 && seats.size() > 1) {
                    resolvePokerShowdown();
                } else if (seats.size() == 1) {
                    pokerStage = 4;
                    pokerWinnerIdx = -2;
                    setStatus("gui.skinwalker.status.poker.folded", "");
                } else {
                    advancePokerTurn();
                }
            }
        }
    }

    private void advancePokerTurn() {
        if (seats.size() == 1) {
            advancePokerStage();
            return;
        }
        int next = -1;
        for (int i = 1; i <= seats.size(); i++) {
            int idx = (pokerTurnIdx + i) % seats.size();
            Seat s = seats.get(idx);
            if (!s.folded && (!s.acted || (s.bet < pokerCurrentBet && s.chips > 0))) {
                next = idx;
                break;
            }
        }
        if (next >= 0) {
            pokerTurnIdx = next;
        } else {
            advancePokerStage();
        }
    }

    private void advancePokerStage() {
        pokerStage++;
        if (pokerStage >= 4 || (seats.size() > 1 && countActivePokerSeats() <= 1)) {
            resolvePokerShowdown();
            return;
        }
        pokerCurrentBet = 0;
        for (Seat s : seats) {
            s.bet = 0;
            s.acted = false;
        }
        pokerTurnIdx = firstActivePokerSeat();
        String key = switch (pokerStage) {
            case 1 -> "gui.skinwalker.status.poker.flop";
            case 2 -> "gui.skinwalker.status.poker.turn";
            default -> "gui.skinwalker.status.poker.river";
        };
        setStatus(key, "");
    }

    private void resolvePokerShowdown() {
        pokerStage = 4;
        List<Integer> active = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).folded) {
                active.add(i);
            }
        }

        if (seats.size() == 1) {
            Seat p = seats.get(0);
            if (p.folded) {
                pokerWinnerIdx = -2;
                setStatus("gui.skinwalker.status.poker.folded", "");
                return;
            }
            List<Integer> pCards = new ArrayList<>(p.hand);
            pCards.addAll(pokerCommunity);
            List<Integer> tCards = new ArrayList<>(pokerTableHand);
            tCards.addAll(pokerCommunity);
            PokerEvaluator.HandScore pScore = PokerEvaluator.evaluateBest(pCards);
            PokerEvaluator.HandScore tScore = PokerEvaluator.evaluateBest(tCards);
            int cmp = pScore.compareTo(tScore);
            if (cmp > 0) {
                p.chips += pokerPot;
                pokerWinnerIdx = 0;
                pokerWinningRankKey = pScore.getTranslationKey();
                setStatus("gui.skinwalker.status.poker.win", p.name);
            } else if (cmp < 0) {
                pokerWinnerIdx = -2;
                pokerWinningRankKey = tScore.getTranslationKey();
                setStatus("gui.skinwalker.status.poker.table_win", "");
            } else {
                p.chips += pokerPot / 2;
                pokerWinnerIdx = -3;
                pokerWinningRankKey = pScore.getTranslationKey();
                setStatus("gui.skinwalker.status.poker.tie", "");
            }
            return;
        }

        if (active.size() == 1) {
            int winner = active.get(0);
            seats.get(winner).chips += pokerPot;
            pokerWinnerIdx = winner;
            setStatus("gui.skinwalker.status.poker.win", seats.get(winner).name);
            return;
        }

        PokerEvaluator.HandScore best = null;
        List<Integer> winners = new ArrayList<>();
        for (int idx : active) {
            List<Integer> cards = new ArrayList<>(seats.get(idx).hand);
            cards.addAll(pokerCommunity);
            PokerEvaluator.HandScore score = PokerEvaluator.evaluateBest(cards);
            if (best == null || score.compareTo(best) > 0) {
                best = score;
                winners.clear();
                winners.add(idx);
            } else if (score.compareTo(best) == 0) {
                winners.add(idx);
            }
        }
        int share = pokerPot / Math.max(1, winners.size());
        for (int idx : winners) {
            seats.get(idx).chips += share;
        }
        pokerWinningRankKey = best != null ? best.getTranslationKey() : "";
        if (winners.size() == 1) {
            pokerWinnerIdx = winners.get(0);
            setStatus("gui.skinwalker.status.poker.win", seats.get(pokerWinnerIdx).name);
        } else {
            pokerWinnerIdx = -3;
            setStatus("gui.skinwalker.status.poker.tie", "");
        }
    }

    private int countActivePokerSeats() {
        int c = 0;
        for (Seat s : seats) {
            if (!s.folded) c++;
        }
        return c;
    }

    private int firstActivePokerSeat() {
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).folded) return i;
        }
        return 0;
    }

    // ==================== BLACKJACK ====================

    private void startBlackjackRound() {
        bjDeck = Card.shuffledDeck52(rng);
        bjDealerHand = new ArrayList<>(4);
        bjDealerRevealed = false;
        bjRoundOver = false;
        bjTurnIdx = 0;

        for (Seat s : seats) {
            s.hand.clear();
            s.bjDone = false;
            s.bjOutcomeKey = "";
            if (s.chips < 25) {
                s.chips = STARTING_CHIPS;
            }
            int bet = Math.min(bjSelectedBet, s.chips);
            s.chips -= bet;
            s.bet = bet;
            s.hand.add(draw(bjDeck));
            s.hand.add(draw(bjDeck));
            if (Card.blackjackTotal(s.hand) == 21) {
                s.bjDone = true;
            }
        }
        bjDealerHand.add(draw(bjDeck));
        bjDealerHand.add(draw(bjDeck));

        setStatus("gui.skinwalker.status.bj.playing", "");
        advanceBlackjackTurn();
    }

    private void handleBlackjackAction(int seatIdx, String action) {
        if (action.equals("bet_up")) {
            bjSelectedBet = Math.min(200, bjSelectedBet + 25);
            return;
        }
        if (action.equals("bet_down")) {
            bjSelectedBet = Math.max(25, bjSelectedBet - 25);
            return;
        }
        if (bjRoundOver || seatIdx != bjTurnIdx) {
            return;
        }
        Seat seat = seats.get(seatIdx);
        if (seat.bjDone) {
            return;
        }
        switch (action) {
            case "hit" -> {
                seat.hand.add(draw(bjDeck));
                if (Card.blackjackTotal(seat.hand) >= 21) {
                    seat.bjDone = true;
                    advanceBlackjackTurn();
                }
            }
            case "stand" -> {
                seat.bjDone = true;
                advanceBlackjackTurn();
            }
            case "double" -> {
                if (seat.hand.size() == 2 && seat.chips >= seat.bet) {
                    seat.chips -= seat.bet;
                    seat.bet *= 2;
                    seat.hand.add(draw(bjDeck));
                    seat.bjDone = true;
                    advanceBlackjackTurn();
                }
            }
        }
    }

    private void advanceBlackjackTurn() {
        for (int i = 0; i < seats.size(); i++) {
            int idx = (bjTurnIdx + i) % seats.size();
            if (!seats.get(idx).bjDone) {
                bjTurnIdx = idx;
                return;
            }
        }
        // All human seats finished -> Dealer draws to 17
        bjDealerRevealed = true;
        bjRoundOver = true;
        boolean anyAlive = false;
        for (Seat s : seats) {
            if (Card.blackjackTotal(s.hand) <= 21) {
                anyAlive = true;
            }
        }
        if (anyAlive) {
            while (Card.blackjackTotal(bjDealerHand) < 17) {
                bjDealerHand.add(draw(bjDeck));
            }
        }
        int dealerTotal = Card.blackjackTotal(bjDealerHand);
        boolean dealerNat = dealerTotal == 21 && bjDealerHand.size() == 2;

        for (Seat s : seats) {
            int pTotal = Card.blackjackTotal(s.hand);
            boolean pNat = pTotal == 21 && s.hand.size() == 2;
            if (pTotal > 21) {
                s.bjOutcomeKey = "gui.skinwalker.bj.bust";
            } else if (pNat && !dealerNat) {
                s.chips += s.bet + (s.bet * 3) / 2;
                s.bjOutcomeKey = "gui.skinwalker.bj.blackjack";
            } else if (dealerTotal > 21 || pTotal > dealerTotal) {
                s.chips += s.bet * 2;
                s.bjOutcomeKey = "gui.skinwalker.bj.win";
            } else if (pTotal == dealerTotal && pNat == dealerNat) {
                s.chips += s.bet;
                s.bjOutcomeKey = "gui.skinwalker.bj.push";
            } else {
                s.bjOutcomeKey = "gui.skinwalker.bj.lose";
            }
        }
        setStatus("gui.skinwalker.status.bj.finished", String.valueOf(dealerTotal));
    }

    // ==================== DICE (FARKLE / KCD2) ====================

    private void startDiceGame() {
        for (Seat s : seats) {
            s.diceTotal = 0;
        }
        diceTurnIdx = 0;
        diceRoundOver = false;
        diceWinnerIdx = -1;
        beginDiceTurn();
    }

    private void beginDiceTurn() {
        diceLockedMask = 0;
        diceSelectedMask = 0;
        diceTurnScore = 0;
        diceFarkled = false;
        diceHotDice = false;
        rollUnlockedDice();
    }

    private void rollUnlockedDice() {
        diceHotDice = false;
        for (int i = 0; i < 6; i++) {
            if ((diceLockedMask & (1 << i)) == 0) {
                diceValues[i] = 1 + rng.nextInt(6);
            }
        }
        if (!FarkleRules.hasAnyScoringDie(diceValues, diceLockedMask)) {
            diceFarkled = true;
            diceTurnScore = 0;
            diceSelectedMask = 0;
            setStatus("gui.skinwalker.status.dice.farkle", seats.get(diceTurnIdx).name);
        } else {
            diceFarkled = false;
            setStatus("gui.skinwalker.status.dice.turn", seats.get(diceTurnIdx).name);
        }
    }

    private void handleDiceAction(int seatIdx, String action, int arg) {
        if (diceRoundOver || seatIdx != diceTurnIdx) {
            return;
        }
        switch (action) {
            case "toggle_die" -> {
                if (diceFarkled || arg < 0 || arg >= 6) return;
                if ((diceLockedMask & (1 << arg)) != 0) return;
                diceSelectedMask ^= (1 << arg);
            }
            case "roll_keep" -> {
                if (diceFarkled) {
                    advanceDiceTurn();
                    return;
                }
                int[] sel = FarkleRules.extractSelected(diceValues, diceSelectedMask, diceLockedMask);
                FarkleRules.ScoreResult res = FarkleRules.scoreSelection(sel);
                if (!res.valid) {
                    setStatus("gui.skinwalker.status.dice.invalid", "");
                    return;
                }
                diceTurnScore += res.score;
                diceLockedMask |= diceSelectedMask;
                diceSelectedMask = 0;
                if (diceLockedMask == 0b111111) {
                    // Hot Dice! All 6 scored -> roll all 6 fresh dice!
                    diceLockedMask = 0;
                    rollUnlockedDice();
                    if (!diceFarkled) {
                        diceHotDice = true;
                        setStatus("gui.skinwalker.status.dice.hot", String.valueOf(diceTurnScore));
                    }
                } else {
                    rollUnlockedDice();
                }
            }
            case "bank" -> {
                if (diceFarkled) {
                    advanceDiceTurn();
                    return;
                }
                int extra = 0;
                if (diceSelectedMask != 0) {
                    int[] sel = FarkleRules.extractSelected(diceValues, diceSelectedMask, diceLockedMask);
                    FarkleRules.ScoreResult res = FarkleRules.scoreSelection(sel);
                    if (!res.valid) {
                        setStatus("gui.skinwalker.status.dice.invalid", "");
                        return;
                    }
                    extra = res.score;
                }
                int totalAdd = diceTurnScore + extra;
                if (totalAdd <= 0) {
                    setStatus("gui.skinwalker.status.dice.invalid", "");
                    return;
                }
                Seat seat = seats.get(diceTurnIdx);
                seat.diceTotal += totalAdd;
                if (seat.diceTotal >= FarkleRules.TARGET_SCORE) {
                    diceRoundOver = true;
                    diceWinnerIdx = diceTurnIdx;
                    setStatus("gui.skinwalker.status.dice.win", seat.name);
                } else {
                    advanceDiceTurn();
                }
            }
        }
    }

    private void advanceDiceTurn() {
        diceTurnIdx = (diceTurnIdx + 1) % seats.size();
        beginDiceTurn();
    }

    // ==================== DURAK (36-CARD DECK) ====================

    private void startDurakRound() {
        durakDeck = Card.shuffledDeck36(rng);
        durakTableAttacks.clear();
        durakTableDefenses.clear();
        durakRoundOver = false;
        durakLoserIdx = -1;

        for (Seat s : seats) {
            s.hand.clear();
        }
        // Reveal bottom card as trump
        durakTrumpCard = durakDeck.remove(durakDeck.size() - 1);
        durakTrumpSuit = Card.suit(durakTrumpCard);

        for (int i = 0; i < 6; i++) {
            for (Seat s : seats) {
                if (!durakDeck.isEmpty()) {
                    s.hand.add(draw(durakDeck));
                }
            }
        }
        // Lowest trump attacks first in multiplayer
        if (seats.size() == 1) {
            durakAttackerIdx = 0;
            durakDefenderIdx = 0;
            flipSoloDurakChallenge();
        } else {
            durakAttackerIdx = findLowestTrumpHolder();
            durakDefenderIdx = (durakAttackerIdx + 1) % seats.size();
            setStatus("gui.skinwalker.status.durak.attack", seats.get(durakAttackerIdx).name);
        }
    }

    private int findLowestTrumpHolder() {
        int bestSeat = 0;
        int bestRank = 99;
        for (int i = 0; i < seats.size(); i++) {
            for (int c : seats.get(i).hand) {
                if (Card.suit(c) == durakTrumpSuit && Card.rank(c) < bestRank) {
                    bestRank = Card.rank(c);
                    bestSeat = i;
                }
            }
        }
        return bestSeat;
    }

    private void flipSoloDurakChallenge() {
        if (!durakDeck.isEmpty()) {
            durakTableAttacks.add(draw(durakDeck));
            durakTableDefenses.add(-1);
            setStatus("gui.skinwalker.status.durak.solo_defend", "");
        } else if (durakTrumpCard >= 0) {
            durakTableAttacks.add(durakTrumpCard);
            durakTableDefenses.add(-1);
            durakTrumpCard = -1;
            setStatus("gui.skinwalker.status.durak.solo_defend", "");
        } else {
            durakRoundOver = true;
            durakLoserIdx = -2;
            setStatus("gui.skinwalker.status.durak.solo_win", "");
        }
    }

    private void handleDurakAction(int seatIdx, String action, int arg) {
        if (durakRoundOver) {
            return;
        }
        Seat actor = seats.get(seatIdx);

        // Solo practice mode (1 human, zero mobs)
        if (seats.size() == 1) {
            switch (action) {
                case "play_card" -> {
                    if (arg < 0 || arg >= actor.hand.size()) return;
                    int card = actor.hand.get(arg);
                    int undef = firstUndefendedIndex();
                    if (undef >= 0) {
                        if (Card.canDurakBeat(card, durakTableAttacks.get(undef), durakTrumpSuit)) {
                            actor.hand.remove(arg);
                            durakTableDefenses.set(undef, card);
                            if (firstUndefendedIndex() < 0) {
                                setStatus("gui.skinwalker.status.durak.can_bito", "");
                            }
                        } else {
                            setStatus("gui.skinwalker.status.durak.cant_beat", "");
                        }
                    } else if (durakTableAttacks.size() < 6 && matchesTableRank(card)) {
                        actor.hand.remove(arg);
                        durakTableAttacks.add(card);
                        durakTableDefenses.add(card); // Self-cleared throw-in drill
                    }
                }
                case "pass" -> {
                    if (firstUndefendedIndex() >= 0) {
                        setStatus("gui.skinwalker.status.durak.cant_beat", "");
                        return;
                    }
                    durakTableAttacks.clear();
                    durakTableDefenses.clear();
                    refillHand(actor);
                    if (durakDeck.isEmpty() && durakTrumpCard < 0 && actor.hand.isEmpty()) {
                        durakRoundOver = true;
                        durakLoserIdx = -2;
                        setStatus("gui.skinwalker.status.durak.solo_win", "");
                    } else {
                        flipSoloDurakChallenge();
                    }
                }
                case "take" -> {
                    if (durakTableAttacks.isEmpty()) return;
                    collectTableIntoHand(actor);
                    durakTableAttacks.clear();
                    durakTableDefenses.clear();
                    flipSoloDurakChallenge();
                }
            }
            return;
        }

        // Multiplayer Podkidnoy Durak (2 - 3 humans)
        switch (action) {
            case "play_card" -> {
                if (arg < 0 || arg >= actor.hand.size()) return;
                int card = actor.hand.get(arg);
                if (seatIdx == durakDefenderIdx) {
                    int undef = firstUndefendedIndex();
                    if (undef >= 0 && Card.canDurakBeat(card, durakTableAttacks.get(undef), durakTrumpSuit)) {
                        actor.hand.remove(arg);
                        durakTableDefenses.set(undef, card);
                        if (firstUndefendedIndex() < 0) {
                            setStatus("gui.skinwalker.status.durak.can_bito", "");
                        } else {
                            setStatus("gui.skinwalker.status.durak.defend", actor.name);
                        }
                    } else {
                        setStatus("gui.skinwalker.status.durak.cant_beat", "");
                    }
                } else {
                    // Attacker or throw-in seat
                    Seat defender = seats.get(durakDefenderIdx);
                    int undefCount = countUndefended();
                    boolean canStart = durakTableAttacks.isEmpty() && seatIdx == durakAttackerIdx;
                    boolean canThrowIn = !durakTableAttacks.isEmpty()
                            && durakTableAttacks.size() < 6
                            && undefCount < defender.hand.size()
                            && matchesTableRank(card);
                    if (canStart || canThrowIn) {
                        actor.hand.remove(arg);
                        durakTableAttacks.add(card);
                        durakTableDefenses.add(-1);
                        setStatus("gui.skinwalker.status.durak.defend", defender.name);
                    }
                }
            }
            case "pass" -> {
                if (seatIdx != durakAttackerIdx || durakTableAttacks.isEmpty() || firstUndefendedIndex() >= 0) {
                    return;
                }
                durakTableAttacks.clear();
                durakTableDefenses.clear();
                refillDurakHands();
                if (checkDurakGameOver()) return;
                durakAttackerIdx = nextNonEmptySeat(durakDefenderIdx);
                durakDefenderIdx = nextNonEmptySeat((durakAttackerIdx + 1) % seats.size());
                setStatus("gui.skinwalker.status.durak.attack", seats.get(durakAttackerIdx).name);
            }
            case "take" -> {
                if (seatIdx != durakDefenderIdx || durakTableAttacks.isEmpty()) {
                    return;
                }
                collectTableIntoHand(actor);
                durakTableAttacks.clear();
                durakTableDefenses.clear();
                refillDurakHands();
                if (checkDurakGameOver()) return;
                durakAttackerIdx = nextNonEmptySeat((durakDefenderIdx + 1) % seats.size());
                durakDefenderIdx = nextNonEmptySeat((durakAttackerIdx + 1) % seats.size());
                setStatus("gui.skinwalker.status.durak.attack", seats.get(durakAttackerIdx).name);
            }
        }
    }

    private int firstUndefendedIndex() {
        for (int i = 0; i < durakTableDefenses.size(); i++) {
            if (durakTableDefenses.get(i) < 0) return i;
        }
        return -1;
    }

    private int countUndefended() {
        int c = 0;
        for (int d : durakTableDefenses) {
            if (d < 0) c++;
        }
        return c;
    }

    private boolean matchesTableRank(int card) {
        int r = Card.rank(card);
        for (int c : durakTableAttacks) {
            if (Card.rank(c) == r) return true;
        }
        for (int c : durakTableDefenses) {
            if (c >= 0 && Card.rank(c) == r) return true;
        }
        return false;
    }

    private void collectTableIntoHand(Seat seat) {
        seat.hand.addAll(durakTableAttacks);
        for (int d : durakTableDefenses) {
            if (d >= 0) seat.hand.add(d);
        }
    }

    private void refillDurakHands() {
        refillHand(seats.get(durakAttackerIdx));
        for (int i = 0; i < seats.size(); i++) {
            if (i != durakAttackerIdx && i != durakDefenderIdx) {
                refillHand(seats.get(i));
            }
        }
        refillHand(seats.get(durakDefenderIdx));
    }

    private void refillHand(Seat s) {
        while (s.hand.size() < 6) {
            if (!durakDeck.isEmpty()) {
                s.hand.add(draw(durakDeck));
            } else if (durakTrumpCard >= 0) {
                s.hand.add(durakTrumpCard);
                durakTrumpCard = -1;
            } else {
                break;
            }
        }
    }

    private boolean checkDurakGameOver() {
        if (!durakDeck.isEmpty() || durakTrumpCard >= 0) {
            return false;
        }
        int withCards = 0;
        int lastIdx = -1;
        for (int i = 0; i < seats.size(); i++) {
            if (!seats.get(i).hand.isEmpty()) {
                withCards++;
                lastIdx = i;
            }
        }
        if (withCards <= 1) {
            durakRoundOver = true;
            durakLoserIdx = lastIdx;
            if (lastIdx >= 0) {
                setStatus("gui.skinwalker.status.durak.loser", seats.get(lastIdx).name);
            } else {
                setStatus("gui.skinwalker.status.durak.draw", "");
            }
            return true;
        }
        return false;
    }

    private int nextNonEmptySeat(int startIdx) {
        for (int i = 0; i < seats.size(); i++) {
            int idx = (startIdx + i) % seats.size();
            if (!seats.get(idx).hand.isEmpty()) return idx;
        }
        return startIdx % seats.size();
    }

    private static int draw(List<Integer> deck) {
        return deck.remove(0);
    }

    private void setStatus(String key, String arg) {
        this.statusKey = key;
        this.statusArg = arg == null ? "" : arg;
    }

    // ==================== FILTERED PER-VIEWER SNAPSHOT ====================

    public CompoundTag buildSnapshotFor(UUID viewer) {
        CompoundTag tag = new CompoundTag();
        int viewerSeat = findSeatIndex(viewer);

        tag.putBoolean("InGame", inGame);
        tag.putInt("Game", selectedGame.getId());
        tag.putInt("MaxPlayers", MAX_PLAYERS);
        tag.putInt("ViewerSeat", viewerSeat);
        tag.putString("StatusKey", statusKey);
        tag.putString("StatusArg", statusArg);

        ListTag seatList = new ListTag();
        for (int i = 0; i < seats.size(); i++) {
            Seat s = seats.get(i);
            CompoundTag st = new CompoundTag();
            st.putString("Name", s.name);
            st.putInt("Chips", s.chips);
            st.putInt("Bet", s.bet);
            st.putBoolean("Folded", s.folded);
            st.putBoolean("BjDone", s.bjDone);
            st.putString("BjOutcome", s.bjOutcomeKey);
            st.putInt("DiceTotal", s.diceTotal);
            st.putInt("HandCount", s.hand.size());
            st.putBoolean("IsViewer", i == viewerSeat);

            // Privacy filter: reveal card faces ONLY to owner (or at Poker/BJ showdown)
            boolean showCards = (i == viewerSeat)
                    || (inGame && selectedGame == GameType.BLACKJACK)
                    || (inGame && selectedGame == GameType.POKER && pokerStage >= 4 && !s.folded);
            if (showCards) {
                st.putIntArray("Hand", toIntArray(s.hand));
            }
            seatList.add(st);
        }
        tag.put("Seats", seatList);

        if (!inGame) {
            return tag;
        }

        switch (selectedGame) {
            case POKER -> {
                tag.putInt("PokerStage", pokerStage);
                tag.putInt("PokerPot", pokerPot);
                tag.putInt("PokerCurrentBet", pokerCurrentBet);
                tag.putInt("PokerTurn", pokerTurnIdx);
                tag.putInt("PokerWinner", pokerWinnerIdx);
                tag.putString("PokerRankKey", pokerWinningRankKey);
                int revealed = switch (pokerStage) {
                    case 0 -> 0;
                    case 1 -> 3;
                    case 2 -> 4;
                    default -> 5;
                };
                List<Integer> comm = new ArrayList<>();
                for (int i = 0; i < revealed && i < pokerCommunity.size(); i++) {
                    comm.add(pokerCommunity.get(i));
                }
                tag.putIntArray("PokerCommunity", toIntArray(comm));
                if (!pokerTableHand.isEmpty()) {
                    tag.putBoolean("PokerSoloTable", true);
                    if (pokerStage >= 4) {
                        tag.putIntArray("PokerTableHand", toIntArray(pokerTableHand));
                    }
                }
                if (viewerSeat >= 0) {
                    List<Integer> mine = new ArrayList<>(seats.get(viewerSeat).hand);
                    mine.addAll(comm);
                    if (!mine.isEmpty()) {
                        tag.putString("PokerMyRankKey", PokerEvaluator.evaluateBest(mine).getTranslationKey());
                    }
                }
            }
            case BLACKJACK -> {
                tag.putBoolean("BjRevealed", bjDealerRevealed);
                tag.putBoolean("BjOver", bjRoundOver);
                tag.putInt("BjTurn", bjTurnIdx);
                tag.putInt("BjBet", bjSelectedBet);
                if (bjDealerRevealed) {
                    tag.putIntArray("BjDealer", toIntArray(bjDealerHand));
                    tag.putInt("BjDealerTotal", Card.blackjackTotal(bjDealerHand));
                } else if (!bjDealerHand.isEmpty()) {
                    tag.putIntArray("BjDealer", new int[]{bjDealerHand.get(0), -1});
                    tag.putInt("BjDealerTotal", Card.blackjackValue(bjDealerHand.get(0)));
                }
            }
            case DICE -> {
                tag.putIntArray("DiceValues", diceValues.clone());
                tag.putInt("DiceLocked", diceLockedMask);
                tag.putInt("DiceSelected", diceSelectedMask);
                tag.putInt("DiceTurnScore", diceTurnScore);
                tag.putInt("DiceTurn", diceTurnIdx);
                tag.putBoolean("DiceFarkled", diceFarkled);
                tag.putBoolean("DiceHot", diceHotDice);
                tag.putBoolean("DiceOver", diceRoundOver);
                tag.putInt("DiceWinner", diceWinnerIdx);
                int[] sel = FarkleRules.extractSelected(diceValues, diceSelectedMask, diceLockedMask);
                FarkleRules.ScoreResult sr = FarkleRules.scoreSelection(sel);
                tag.putInt("DiceSelScore", sr.score);
                tag.putBoolean("DiceSelValid", sr.valid);
            }
            case DURAK -> {
                tag.putInt("DurakDeckCount", durakDeck.size() + (durakTrumpCard >= 0 ? 1 : 0));
                tag.putInt("DurakTrumpCard", durakTrumpCard);
                tag.putInt("DurakTrumpSuit", durakTrumpSuit);
                tag.putIntArray("DurakAttacks", toIntArray(durakTableAttacks));
                tag.putIntArray("DurakDefenses", toIntArray(durakTableDefenses));
                tag.putInt("DurakAttacker", durakAttackerIdx);
                tag.putInt("DurakDefender", durakDefenderIdx);
                tag.putBoolean("DurakOver", durakRoundOver);
                tag.putInt("DurakLoser", durakLoserIdx);
            }
        }
        return tag;
    }

    private static int[] toIntArray(List<Integer> list) {
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            arr[i] = list.get(i);
        }
        return arr;
    }
}
