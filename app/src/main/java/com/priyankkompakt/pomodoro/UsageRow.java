package com.priyankkompakt.pomodoro;

class UsageRow {
    final String name;
    final int count;
    final long lastAt;

    UsageRow(String name, int count, long lastAt) {
        this.name = name;
        this.count = count;
        this.lastAt = lastAt;
    }
}
