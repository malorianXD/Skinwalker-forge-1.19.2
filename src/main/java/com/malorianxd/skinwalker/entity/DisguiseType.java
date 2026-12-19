package com.malorianxd.skinwalker.entity;

import net.minecraft.util.RandomSource;

public enum DisguiseType {
    WOLF(0, "wolf"),
    SHEEP(1, "sheep"),
    COW(2, "cow"),
    FOX(3, "fox"),
    PIG(4, "pig");

    private static final DisguiseType[] VALUES = values();

    private final int id;
    private final String serializedName;

    DisguiseType(int id, String serializedName) {
        this.id = id;
        this.serializedName = serializedName;
    }

    public int getId() {
        return id;
    }

    public String getSerializedName() {
        return serializedName;
    }

    public static DisguiseType byId(int id) {
        if (id < 0 || id >= VALUES.length) {
            return WOLF;
        }
        return VALUES[id];
    }

    public static DisguiseType random(RandomSource random) {
        return VALUES[random.nextInt(VALUES.length)];
    }
}
