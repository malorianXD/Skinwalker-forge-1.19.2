package com.malorianxd.skinwalker.games;

public enum GameType {
    POKER(0, "poker"),
    BLACKJACK(1, "blackjack"),
    DICE(2, "dice"),
    DURAK(3, "durak");

    private static final GameType[] VALUES = values();

    private final int id;
    private final String serializedName;

    GameType(int id, String serializedName) {
        this.id = id;
        this.serializedName = serializedName;
    }

    public int getId() {
        return id;
    }

    public String getSerializedName() {
        return serializedName;
    }

    public String getTranslationKey() {
        return "gui.skinwalker.game." + serializedName;
    }

    public static GameType byId(int id) {
        if (id < 0 || id >= VALUES.length) {
            return POKER;
        }
        return VALUES[id];
    }
}
