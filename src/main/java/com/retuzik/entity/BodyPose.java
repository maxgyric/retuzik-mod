package com.retuzik.entity;

/** Поза тіла, у якій Ретузік перебуває, коли не рухається. Синхронізується з клієнтом. */
public enum BodyPose {
    STAND, SIT, LIE, SLEEP;

    public static BodyPose byId(int id) {
        BodyPose[] v = values();
        return id >= 0 && id < v.length ? v[id] : STAND;
    }
}
