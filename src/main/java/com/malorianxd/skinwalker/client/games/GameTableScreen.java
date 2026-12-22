package com.malorianxd.skinwalker.client.games;

import com.malorianxd.skinwalker.games.Card;
import com.malorianxd.skinwalker.games.GameType;
import com.malorianxd.skinwalker.network.ModNetwork;
import com.malorianxd.skinwalker.network.TableActionPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Forest-camp wooden & green-felt table GUI supporting up to 3 human players (solo playable!):
 * - Poker (Texas Hold'em)
 * - Blackjack
 * - Dice (Kingdom Come: Deliverance 2 style Farkle)
 * - Durak (36-card Podkidnoy Durak)
 *
 * Includes a "Rules" ("Правила") button pinned to the right edge of the screen that opens
 * a scrollable guide drawer for the active game.
 */
public class GameTableScreen extends Screen {
    private static final int TABLE_W = 360;
    private static final int TABLE_H = 224;
    private static final int RULES_PANEL_W = 194;

    private static final int COL_WOOD_DARK = 0xFF331F12;
    private static final int COL_WOOD_MID = 0xFF5A371E;
    private static final int COL_WOOD_TRIM = 0xFF8A5A32;
    private static final int COL_GOLD = 0xFFE2BA57;
    private static final int COL_FELT = 0xFF19452B;
    private static final int COL_FELT_INNER = 0xFF205536;
    private static final int COL_CARD_BG = 0xFFF7F1E1;
    private static final int COL_CARD_BACK = 0xFF5E2121;
    private static final int COL_CARD_BACK_TRIM = 0xFFB88F4A;
    private static final int COL_CARD_RED = 0xFFB82B2B;
    private static final int COL_CARD_DARK = 0xFF201A17;
    private static final int COL_PARCHMENT = 0xF0251A12;
    private static final int COL_TEXT_CREAM = 0xFFF0E4C8;
    private static final int COL_TEXT_DIM = 0xFFB8A98C;

    private record ClickRect(int x, int y, int w, int h, String action, int arg) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final BlockPos tablePos;
    private CompoundTag state;
    private boolean showRules = false;
    private int rulesScroll = 0;
    private boolean leaveSent = false;
    private final List<ClickRect> clickZones = new ArrayList<>();

    public GameTableScreen(BlockPos tablePos, CompoundTag initialState) {
        super(Component.translatable("block.skinwalker.game_table"));
        this.tablePos = tablePos;
        this.state = initialState;
    }

    public BlockPos getTablePos() {
        return tablePos;
    }

    public void updateState(CompoundTag newState) {
        int prevGame = this.state.getInt("Game");
        this.state = newState;
        if (prevGame != newState.getInt("Game")) {
            this.rulesScroll = 0;
        }
        refreshWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false; // Keep world live for horror tension & multiplayer!
    }

    @Override
    protected void init() {
        super.init();
        refreshWidgets();
    }

    private int tableLeft() {
        int availW = showRules ? Math.max(TABLE_W, this.width - RULES_PANEL_W - 8) : this.width;
        return Math.max(4, (availW - TABLE_W) / 2);
    }

    private int tableTop() {
        return Math.max(6, (this.height - TABLE_H) / 2);
    }

    private GameType activeGame() {
        return GameType.byId(state.getInt("Game"));
    }

    private void sendAction(String action, int arg) {
        ModNetwork.CHANNEL.sendToServer(new TableActionPacket(tablePos, action, arg));
    }

    private void refreshWidgets() {
        clearWidgets();
        boolean inGame = state.getBoolean("InGame");
        GameType game = activeGame();
        int tx = tableLeft();
        int ty = tableTop();

        // Always keep "Rules" ("Правила") button pinned cleanly to the RIGHT EDGE of the screen
        int rulesBtnW = 70;
        int rulesBtnX = this.width - rulesBtnW - 4;
        Component rulesLabel = showRules
                ? Component.translatable("gui.skinwalker.rules.close")
                : Component.translatable("gui.skinwalker.rules.open");
        addRenderableWidget(new Button(rulesBtnX, 10, rulesBtnW, 20, rulesLabel, btn -> {
            this.showRules = !this.showRules;
            this.rulesScroll = 0;
            refreshWidgets();
        }));

        if (showRules) {
            int px = this.width - RULES_PANEL_W - 4;
            int py = 36;
            int ph = this.height - 46;
            addRenderableWidget(new Button(px + RULES_PANEL_W - 46, py + 4, 20, 16, Component.literal("▲"), btn -> {
                this.rulesScroll = Math.max(0, this.rulesScroll - 2);
            }));
            addRenderableWidget(new Button(px + RULES_PANEL_W - 24, py + 4, 20, 16, Component.literal("▼"), btn -> {
                this.rulesScroll += 2;
            }));
        }

        if (!inGame) {
            // Lobby: 4 game selector tabs + Start (enabled even with 1 human!) + Leave
            int tabW = 78;
            int startX = tx + 16;
            int tabY = ty + 114;
            for (int i = 0; i < GameType.values().length; i++) {
                GameType gt = GameType.values()[i];
                Component label = (gt == game)
                        ? Component.literal("[").append(Component.translatable(gt.getTranslationKey())).append("]")
                        : Component.translatable(gt.getTranslationKey());
                final int id = gt.getId();
                addRenderableWidget(new Button(startX + i * (tabW + 5), tabY, tabW, 22, label,
                        btn -> sendAction("select_game", id)));
            }

            addRenderableWidget(new Button(tx + 96, ty + 154, 168, 24,
                    Component.translatable("gui.skinwalker.btn.start"),
                    btn -> sendAction("start_game", 0)));

            addRenderableWidget(new Button(tx + 128, ty + 188, 104, 20,
                    Component.translatable("gui.skinwalker.btn.leave"),
                    btn -> this.onClose()));
            return;
        }

        // Top-left Lobby & Exit buttons inside table bar
        addRenderableWidget(new Button(tx + 8, ty + 6, 56, 16,
                Component.translatable("gui.skinwalker.btn.lobby"),
                btn -> sendAction("return_lobby", 0)));
        addRenderableWidget(new Button(tx + TABLE_W - 60, ty + 6, 52, 16,
                Component.translatable("gui.skinwalker.btn.leave"),
                btn -> this.onClose()));

        int btnY = ty + TABLE_H - 28;
        int viewerSeat = state.getInt("ViewerSeat");

        switch (game) {
            case POKER -> {
                int stage = state.getInt("PokerStage");
                boolean myTurn = viewerSeat == state.getInt("PokerTurn") && stage < 4;
                if (stage >= 4) {
                    addRenderableWidget(new Button(tx + 118, btnY, 124, 20,
                            Component.translatable("gui.skinwalker.btn.new_round"),
                            btn -> sendAction("new_round", 0)));
                } else {
                    Button callBtn = new Button(tx + 34, btnY, 92, 20,
                            Component.translatable("gui.skinwalker.poker.call"),
                            btn -> sendAction("check_call", 0));
                    Button raiseBtn = new Button(tx + 134, btnY, 92, 20,
                            Component.translatable("gui.skinwalker.poker.raise"),
                            btn -> sendAction("raise", 0));
                    Button foldBtn = new Button(tx + 234, btnY, 92, 20,
                            Component.translatable("gui.skinwalker.poker.fold"),
                            btn -> sendAction("fold", 0));
                    callBtn.active = myTurn;
                    raiseBtn.active = myTurn;
                    foldBtn.active = myTurn;
                    addRenderableWidget(callBtn);
                    addRenderableWidget(raiseBtn);
                    addRenderableWidget(foldBtn);
                }
            }
            case BLACKJACK -> {
                boolean over = state.getBoolean("BjOver");
                boolean myTurn = viewerSeat == state.getInt("BjTurn") && !over;
                if (over) {
                    addRenderableWidget(new Button(tx + 22, btnY, 44, 20, Component.literal("-25"),
                            btn -> sendAction("bet_down", 0)));
                    addRenderableWidget(new Button(tx + 70, btnY, 44, 20, Component.literal("+25"),
                            btn -> sendAction("bet_up", 0)));
                    addRenderableWidget(new Button(tx + 130, btnY, 140, 20,
                            Component.translatable("gui.skinwalker.btn.new_round"),
                            btn -> sendAction("new_round", 0)));
                } else {
                    Button hitBtn = new Button(tx + 36, btnY, 88, 20,
                            Component.translatable("gui.skinwalker.bj.hit"),
                            btn -> sendAction("hit", 0));
                    Button standBtn = new Button(tx + 134, btnY, 88, 20,
                            Component.translatable("gui.skinwalker.bj.stand"),
                            btn -> sendAction("stand", 0));
                    Button dblBtn = new Button(tx + 232, btnY, 88, 20,
                            Component.translatable("gui.skinwalker.bj.double"),
                            btn -> sendAction("double", 0));
                    hitBtn.active = myTurn;
                    standBtn.active = myTurn;
                    dblBtn.active = myTurn;
                    addRenderableWidget(hitBtn);
                    addRenderableWidget(standBtn);
                    addRenderableWidget(dblBtn);
                }
            }
            case DICE -> {
                boolean over = state.getBoolean("DiceOver");
                boolean myTurn = viewerSeat == state.getInt("DiceTurn") && !over;
                boolean farkled = state.getBoolean("DiceFarkled");
                if (over) {
                    addRenderableWidget(new Button(tx + 118, btnY, 124, 20,
                            Component.translatable("gui.skinwalker.btn.new_round"),
                            btn -> sendAction("new_round", 0)));
                } else {
                    Button rollBtn = new Button(tx + 46, btnY, 132, 20,
                            Component.translatable(farkled ? "gui.skinwalker.dice.next_turn" : "gui.skinwalker.dice.roll"),
                            btn -> sendAction("roll_keep", 0));
                    Button bankBtn = new Button(tx + 188, btnY, 126, 20,
                            Component.translatable("gui.skinwalker.dice.bank"),
                            btn -> sendAction("bank", 0));
                    rollBtn.active = myTurn && (farkled || state.getBoolean("DiceSelValid"));
                    bankBtn.active = myTurn && !farkled && (state.getInt("DiceTurnScore") > 0 || state.getBoolean("DiceSelValid"));
                    addRenderableWidget(rollBtn);
                    addRenderableWidget(bankBtn);
                }
            }
            case DURAK -> {
                boolean over = state.getBoolean("DurakOver");
                if (over) {
                    addRenderableWidget(new Button(tx + 118, btnY, 124, 20,
                            Component.translatable("gui.skinwalker.btn.new_round"),
                            btn -> sendAction("new_round", 0)));
                } else {
                    addRenderableWidget(new Button(tx + 68, btnY, 102, 20,
                            Component.translatable("gui.skinwalker.durak.pass"),
                            btn -> sendAction("pass", 0)));
                    addRenderableWidget(new Button(tx + 190, btnY, 102, 20,
                            Component.translatable("gui.skinwalker.durak.take"),
                            btn -> sendAction("take", 0)));
                }
            }
        }
    }

    @Override
    public void render(@NotNull PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(poseStack);
        this.clickZones.clear();

        int tx = tableLeft();
        int ty = tableTop();

        // Carved oak outer border + brass corners + deep forest felt interior
        fill(poseStack, tx - 4, ty - 4, tx + TABLE_W + 4, ty + TABLE_H + 4, COL_WOOD_DARK);
        fill(poseStack, tx - 2, ty - 2, tx + TABLE_W + 2, ty + TABLE_H + 2, COL_WOOD_TRIM);
        fill(poseStack, tx, ty, tx + TABLE_W, ty + TABLE_H, COL_WOOD_MID);
        fill(poseStack, tx + 6, ty + 26, tx + TABLE_W - 6, ty + TABLE_H - 34, COL_FELT);
        fill(poseStack, tx + 9, ty + 29, tx + TABLE_W - 9, ty + TABLE_H - 37, COL_FELT_INNER);

        // Brass corner studs
        fill(poseStack, tx + 1, ty + 1, tx + 4, ty + 4, COL_GOLD);
        fill(poseStack, tx + TABLE_W - 4, ty + 1, tx + TABLE_W - 1, ty + 4, COL_GOLD);
        fill(poseStack, tx + 1, ty + TABLE_H - 4, tx + 4, ty + TABLE_H - 1, COL_GOLD);
        fill(poseStack, tx + TABLE_W - 4, ty + TABLE_H - 4, tx + TABLE_W - 1, ty + TABLE_H - 1, COL_GOLD);

        boolean inGame = state.getBoolean("InGame");
        GameType game = activeGame();

        // Header title
        Component title = inGame
                ? Component.translatable(game.getTranslationKey())
                : Component.translatable("block.skinwalker.game_table");
        drawCenteredString(poseStack, this.font, title, tx + TABLE_W / 2, ty + 10, COL_GOLD);

        if (!inGame) {
            renderLobby(poseStack, tx, ty);
        } else {
            switch (game) {
                case POKER -> renderPoker(poseStack, tx, ty);
                case BLACKJACK -> renderBlackjack(poseStack, tx, ty);
                case DICE -> renderDice(poseStack, tx, ty, mouseX, mouseY);
                case DURAK -> renderDurak(poseStack, tx, ty, mouseX, mouseY);
            }
        }

        if (showRules) {
            renderRulesDrawer(poseStack, game);
        }

        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    private void renderLobby(PoseStack ps, int tx, int ty) {
        ListTag seats = state.getList("Seats", Tag.TAG_COMPOUND);
        drawCenteredString(ps, this.font,
                Component.translatable("gui.skinwalker.lobby.players", seats.size(), state.getInt("MaxPlayers")),
                tx + TABLE_W / 2, ty + 38, COL_TEXT_CREAM);

        for (int i = 0; i < 3; i++) {
            int sx = tx + 22 + i * 108;
            int sy = ty + 54;
            fill(ps, sx, sy, sx + 98, sy + 28, COL_WOOD_DARK);
            fill(ps, sx + 1, sy + 1, sx + 97, sy + 27, i < seats.size() ? 0xFF285939 : 0xFF1F3025);
            if (i < seats.size()) {
                CompoundTag st = seats.getCompound(i);
                drawCenteredString(ps, this.font, st.getString("Name"), sx + 49, sy + 10, COL_TEXT_CREAM);
            } else {
                drawCenteredString(ps, this.font,
                        Component.translatable("gui.skinwalker.lobby.empty_seat"),
                        sx + 49, sy + 10, COL_TEXT_DIM);
            }
        }

        drawCenteredString(ps, this.font,
                Component.translatable("gui.skinwalker.lobby.solo_note"),
                tx + TABLE_W / 2, ty + 94, COL_GOLD);
    }

    private void renderPoker(PoseStack ps, int tx, int ty) {
        ListTag seats = state.getList("Seats", Tag.TAG_COMPOUND);
        int viewerSeat = state.getInt("ViewerSeat");
        int stage = state.getInt("PokerStage");

        // Top seat summary / House table hand in solo
        if (state.getBoolean("PokerSoloTable")) {
            drawString(ps, this.font, Component.translatable("gui.skinwalker.poker.table_hand"),
                    tx + 18, ty + 34, COL_TEXT_DIM);
            int[] tableCards = stage >= 4 ? state.getIntArray("PokerTableHand") : new int[]{-1, -1};
            for (int i = 0; i < tableCards.length; i++) {
                drawCard(ps, tx + 18 + i * 34, ty + 46, 30, 42, tableCards[i], false);
            }
        } else {
            int ox = tx + 16;
            for (int i = 0; i < seats.size(); i++) {
                if (i == viewerSeat) continue;
                CompoundTag s = seats.getCompound(i);
                String name = s.getString("Name") + " (" + s.getInt("Chips") + ")";
                drawString(ps, this.font, name, ox, ty + 34,
                        i == state.getInt("PokerTurn") && stage < 4 ? COL_GOLD : COL_TEXT_CREAM);
                int[] oppHand = s.getIntArray("Hand");
                if (oppHand.length == 2) {
                    drawCard(ps, ox, ty + 46, 28, 38, oppHand[0], false);
                    drawCard(ps, ox + 32, ty + 46, 28, 38, oppHand[1], false);
                } else {
                    drawCard(ps, ox, ty + 46, 28, 38, -1, false);
                    drawCard(ps, ox + 32, ty + 46, 28, 38, -1, false);
                }
                ox += 116;
            }
        }

        // Pot & stage status
        drawCenteredString(ps, this.font,
                Component.translatable("gui.skinwalker.poker.pot", state.getInt("PokerPot")),
                tx + TABLE_W - 76, ty + 46, COL_GOLD);
        renderStatusLine(ps, tx + TABLE_W / 2, ty + 90);

        // Community cards (5 slots)
        int[] comm = state.getIntArray("PokerCommunity");
        int commStartX = tx + (TABLE_W - (5 * 36 - 4)) / 2;
        for (int i = 0; i < 5; i++) {
            int cx = commStartX + i * 36;
            int cy = ty + 102;
            if (i < comm.length) {
                drawCard(ps, cx, cy, 32, 44, comm[i], false);
            } else {
                fill(ps, cx, cy, cx + 32, cy + 44, 0x550E2A1A);
            }
        }

        // Viewer hole cards + chips + live hand name
        if (viewerSeat >= 0 && viewerSeat < seats.size()) {
            CompoundTag me = seats.getCompound(viewerSeat);
            int[] myHand = me.getIntArray("Hand");
            for (int i = 0; i < myHand.length; i++) {
                drawCard(ps, tx + 110 + i * 38, ty + 148, 34, 42, myHand[i], false);
            }
            drawString(ps, this.font,
                    Component.translatable("gui.skinwalker.chips", me.getInt("Chips")),
                    tx + 18, ty + 162, COL_GOLD);
            String myRank = state.getString("PokerMyRankKey");
            if (!myRank.isEmpty()) {
                drawString(ps, this.font, Component.translatable(myRank),
                        tx + 194, ty + 162, COL_TEXT_CREAM);
            }
        }
        String winRank = state.getString("PokerRankKey");
        if (stage >= 4 && !winRank.isEmpty()) {
            drawString(ps, this.font, Component.translatable(winRank), tx + TABLE_W - 122, ty + 62, COL_GOLD);
        }
    }

    private void renderBlackjack(PoseStack ps, int tx, int ty) {
        // Dealer row
        int[] dealer = state.getIntArray("BjDealer");
        drawString(ps, this.font,
                Component.translatable("gui.skinwalker.bj.dealer", state.getInt("BjDealerTotal")),
                tx + 18, ty + 34, COL_TEXT_CREAM);
        for (int i = 0; i < dealer.length; i++) {
            drawCard(ps, tx + 18 + i * 36, ty + 46, 32, 44, dealer[i], false);
        }

        drawString(ps, this.font,
                Component.translatable("gui.skinwalker.bj.bet", state.getInt("BjBet")),
                tx + TABLE_W - 102, ty + 46, COL_GOLD);
        renderStatusLine(ps, tx + TABLE_W / 2, ty + 96);

        // Player seats (1..3 humans)
        ListTag seats = state.getList("Seats", Tag.TAG_COMPOUND);
        int slotW = TABLE_W - 28;
        int colW = slotW / Math.max(1, seats.size());
        for (int i = 0; i < seats.size(); i++) {
            CompoundTag s = seats.getCompound(i);
            int sx = tx + 14 + i * colW;
            int sy = ty + 112;
            int[] hand = s.getIntArray("Hand");
            int total = 0;
            List<Integer> hList = new ArrayList<>();
            for (int c : hand) hList.add(c);
            if (!hList.isEmpty()) {
                total = Card.blackjackTotal(hList);
            }
            int nameCol = (i == state.getInt("BjTurn") && !state.getBoolean("BjOver")) ? COL_GOLD : COL_TEXT_CREAM;
            drawString(ps, this.font, s.getString("Name") + " (" + total + ")", sx + 4, sy, nameCol);
            for (int j = 0; j < hand.length; j++) {
                drawCard(ps, sx + 4 + j * 24, sy + 12, 28, 38, hand[j], false);
            }
            drawString(ps, this.font,
                    Component.translatable("gui.skinwalker.chips", s.getInt("Chips")),
                    sx + 4, sy + 54, COL_GOLD);
            String outKey = s.getString("BjOutcome");
            if (!outKey.isEmpty()) {
                drawString(ps, this.font, Component.translatable(outKey), sx + 4, sy + 65, 0xFFFFD873);
            }
        }
    }

    private void renderDice(PoseStack ps, int tx, int ty, int mouseX, int mouseY) {
        ListTag seats = state.getList("Seats", Tag.TAG_COMPOUND);
        for (int i = 0; i < seats.size(); i++) {
            CompoundTag s = seats.getCompound(i);
            int sx = tx + 18 + i * 112;
            int col = i == state.getInt("DiceTurn") ? COL_GOLD : COL_TEXT_CREAM;
            drawString(ps, this.font, s.getString("Name") + ": " + s.getInt("DiceTotal") + "/4000",
                    sx, ty + 36, col);
        }

        renderStatusLine(ps, tx + TABLE_W / 2, ty + 54);
        drawCenteredString(ps, this.font,
                Component.translatable("gui.skinwalker.dice.turn_score", state.getInt("DiceTurnScore")),
                tx + TABLE_W / 2, ty + 70, COL_GOLD);

        int[] vals = state.getIntArray("DiceValues");
        int locked = state.getInt("DiceLocked");
        int selected = state.getInt("DiceSelected");
        boolean farkled = state.getBoolean("DiceFarkled");

        int startX = tx + (TABLE_W - (6 * 48 - 8)) / 2;
        int dy = ty + 96;
        for (int i = 0; i < vals.length && i < 6; i++) {
            boolean isLocked = (locked & (1 << i)) != 0;
            boolean isSel = (selected & (1 << i)) != 0;
            int dx = startX + i * 48;
            int drawY = isSel ? dy - 8 : dy;

            drawDie(ps, dx, drawY, 40, vals[i], isLocked, isSel, mouseX >= dx && mouseX < dx + 40 && mouseY >= drawY && mouseY < drawY + 40);
            if (!isLocked && !farkled && !state.getBoolean("DiceOver")) {
                clickZones.add(new ClickRect(dx, drawY, 40, 40, "toggle_die", i));
            }
        }

        if (state.getInt("DiceSelected") != 0) {
            boolean valid = state.getBoolean("DiceSelValid");
            Component selText = valid
                    ? Component.translatable("gui.skinwalker.dice.selected", state.getInt("DiceSelScore"))
                    : Component.translatable("gui.skinwalker.dice.invalid_sel");
            drawCenteredString(ps, this.font, selText, tx + TABLE_W / 2, ty + 158, valid ? 0xFF8BE28B : 0xFFE86F6F);
        }
    }

    private void renderDurak(PoseStack ps, int tx, int ty, int mouseX, int mouseY) {
        int deckCount = state.getInt("DurakDeckCount");
        int trumpCard = state.getInt("DurakTrumpCard");
        int trumpSuit = state.getInt("DurakTrumpSuit");

        // Deck & trump indicator (top left)
        drawString(ps, this.font,
                Component.translatable("gui.skinwalker.durak.trump", Card.suitSymbolBySuit(trumpSuit), deckCount),
                tx + 16, ty + 34, COL_GOLD);
        if (trumpCard >= 0) {
            drawCard(ps, tx + 16, ty + 46, 26, 36, trumpCard, false);
        }

        // Other human players card counts
        ListTag seats = state.getList("Seats", Tag.TAG_COMPOUND);
        int viewerSeat = state.getInt("ViewerSeat");
        int ox = tx + 116;
        for (int i = 0; i < seats.size(); i++) {
            if (i == viewerSeat) continue;
            CompoundTag s = seats.getCompound(i);
            String role = (i == state.getInt("DurakAttacker")) ? " [A]"
                    : (i == state.getInt("DurakDefender") ? " [D]" : "");
            drawString(ps, this.font, s.getString("Name") + role + ": " + s.getInt("HandCount"),
                    ox, ty + 34, COL_TEXT_CREAM);
            ox += 116;
        }

        renderStatusLine(ps, tx + TABLE_W / 2, ty + 50);

        // Central attack/defense pairs
        int[] attacks = state.getIntArray("DurakAttacks");
        int[] defs = state.getIntArray("DurakDefenses");
        int pairStartX = tx + 62;
        for (int i = 0; i < attacks.length && i < 6; i++) {
            int px = pairStartX + i * 48;
            drawCard(ps, px, ty + 68, 30, 42, attacks[i], false);
            if (i < defs.length && defs[i] >= 0) {
                drawCard(ps, px + 8, ty + 78, 30, 42, defs[i], false);
            }
        }

        // Viewer clickable hand fanned at bottom
        if (viewerSeat >= 0 && viewerSeat < seats.size()) {
            int[] hand = seats.getCompound(viewerSeat).getIntArray("Hand");
            if (hand.length > 0) {
                int cardW = 32;
                int cardH = 44;
                int spacing = Math.min(34, Math.max(16, (TABLE_W - 36 - cardW) / Math.max(1, hand.length - 1)));
                int totalW = (hand.length - 1) * spacing + cardW;
                int startX = tx + (TABLE_W - totalW) / 2;
                int hy = ty + 140;

                for (int i = 0; i < hand.length; i++) {
                    int cx = startX + i * spacing;
                    boolean hovered = mouseX >= cx && mouseX < cx + (i == hand.length - 1 ? cardW : spacing)
                            && mouseY >= hy && mouseY < hy + cardH;
                    int drawY = hovered ? hy - 5 : hy;
                    drawCard(ps, cx, drawY, cardW, cardH, hand[i], hovered);
                    clickZones.add(new ClickRect(cx, drawY, (i == hand.length - 1 ? cardW : spacing), cardH, "play_card", i));
                }
            }
        }
    }

    private void renderStatusLine(PoseStack ps, int cx, int y) {
        String key = state.getString("StatusKey");
        String arg = state.getString("StatusArg");
        Component msg = arg.isEmpty() ? Component.translatable(key) : Component.translatable(key, arg);
        drawCenteredString(ps, this.font, msg, cx, y, COL_TEXT_CREAM);
    }

    private void drawCard(PoseStack ps, int x, int y, int w, int h, int card, boolean highlight) {
        fill(ps, x - 1, y - 1, x + w + 1, y + h + 1, highlight ? COL_GOLD : 0xFF14110E);
        if (card < 0) {
            fill(ps, x, y, x + w, y + h, COL_CARD_BACK);
            fill(ps, x + 3, y + 3, x + w - 3, y + h - 3, COL_CARD_BACK_TRIM);
            fill(ps, x + 5, y + 5, x + w - 5, y + h - 5, COL_CARD_BACK);
            return;
        }
        fill(ps, x, y, x + w, y + h, COL_CARD_BG);
        int col = Card.isRed(card) ? COL_CARD_RED : COL_CARD_DARK;
        String rank = Card.rankLabel(card);
        String suit = Card.suitSymbol(card);
        this.font.draw(ps, rank, x + 3, y + 3, col);
        drawCenteredString(ps, this.font, suit, x + w / 2, y + h / 2 - 4, col);
    }

    private void drawDie(PoseStack ps, int x, int y, int size, int value, boolean locked, boolean selected, boolean hover) {
        int border = selected ? 0xFF7BE87B : (locked ? COL_GOLD : (hover ? 0xFFFFFFFF : 0xFF2B2118));
        int body = locked ? 0xFFC0B18A : 0xFFEFE6CE;
        fill(ps, x - 2, y - 2, x + size + 2, y + size + 2, border);
        fill(ps, x, y, x + size, y + size, body);

        int pip = locked ? 0xFF4A3D28 : 0xFF1E1610;
        int l = x + 7;
        int m = x + size / 2 - 3;
        int r = x + size - 13;
        int t = y + 7;
        int c = y + size / 2 - 3;
        int b = y + size - 13;

        switch (value) {
            case 1 -> drawPip(ps, m, c, pip);
            case 2 -> { drawPip(ps, l, t, pip); drawPip(ps, r, b, pip); }
            case 3 -> { drawPip(ps, l, t, pip); drawPip(ps, m, c, pip); drawPip(ps, r, b, pip); }
            case 4 -> { drawPip(ps, l, t, pip); drawPip(ps, r, t, pip); drawPip(ps, l, b, pip); drawPip(ps, r, b, pip); }
            case 5 -> { drawPip(ps, l, t, pip); drawPip(ps, r, t, pip); drawPip(ps, m, c, pip); drawPip(ps, l, b, pip); drawPip(ps, r, b, pip); }
            case 6 -> {
                drawPip(ps, l, t, pip); drawPip(ps, r, t, pip);
                drawPip(ps, l, c, pip); drawPip(ps, r, c, pip);
                drawPip(ps, l, b, pip); drawPip(ps, r, b, pip);
            }
        }
    }

    private void drawPip(PoseStack ps, int px, int py, int color) {
        fill(ps, px, py, px + 6, py + 6, color);
    }

    private void renderRulesDrawer(PoseStack ps, GameType game) {
        int px = this.width - RULES_PANEL_W - 4;
        int py = 34;
        int ph = this.height - 42;

        fill(ps, px - 2, py - 2, px + RULES_PANEL_W + 2, py + ph + 2, COL_GOLD);
        fill(ps, px, py, px + RULES_PANEL_W, py + ph, COL_PARCHMENT);

        drawString(ps, this.font,
                Component.translatable("gui.skinwalker.rules.title", Component.translatable(game.getTranslationKey())),
                px + 8, py + 8, COL_GOLD);

        String rulesKey = "gui.skinwalker.rules." + game.getSerializedName();
        Component body = Component.translatable(rulesKey);
        List<FormattedCharSequence> lines = this.font.split(body, RULES_PANEL_W - 16);

        int lineH = 10;
        int visibleLines = Math.max(1, (ph - 30) / lineH);
        int maxScroll = Math.max(0, lines.size() - visibleLines);
        this.rulesScroll = Math.min(this.rulesScroll, maxScroll);

        int drawY = py + 24;
        for (int i = this.rulesScroll; i < Math.min(lines.size(), this.rulesScroll + visibleLines); i++) {
            this.font.draw(ps, lines.get(i), px + 8, drawY, COL_TEXT_CREAM);
            drawY += lineH;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = clickZones.size() - 1; i >= 0; i--) {
                ClickRect z = clickZones.get(i);
                if (z.contains(mouseX, mouseY)) {
                    sendAction(z.action, z.arg);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (showRules && mouseX >= this.width - RULES_PANEL_W - 8) {
            this.rulesScroll = Math.max(0, this.rulesScroll + (delta > 0 ? -2 : 2));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (!leaveSent) {
            leaveSent = true;
            sendAction("leave", 0);
        }
        super.onClose();
    }
}
