package com.agamen.agabridge.service;

final class PhoneBatteryLevel {
    private PhoneBatteryLevel() {}

    static int percent(int level, int scale) {
        if (scale <= 0 || level < 0 || level > scale) {
            return -1;
        }
        return (int) ((100L * level + scale / 2L) / scale);
    }
}
