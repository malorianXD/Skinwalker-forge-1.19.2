package com.malorianxd.skinwalker.entity;

public enum SkinwalkerAttackType {
    NONE(0),
    CLAW_SWIPE(1),
    POUNCE(2);

    private static final SkinwalkerAttackType[] VALUES = values();

    private final int id;

    SkinwalkerAttackType(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static SkinwalkerAttackType byId(int id) {
        if (id < 0 || id >= VALUES.length) {
            return NONE;
        }
        return VALUES[id];
    }
}
