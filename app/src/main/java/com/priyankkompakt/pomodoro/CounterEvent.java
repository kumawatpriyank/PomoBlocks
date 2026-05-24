package com.priyankkompakt.pomodoro;

class CounterEvent {
    final long id;
    final long projectId;
    final long happenedAt;
    final String completedDate;
    final int delta;

    CounterEvent(long id, long projectId, long happenedAt, String completedDate, int delta) {
        this.id = id;
        this.projectId = projectId;
        this.happenedAt = happenedAt;
        this.completedDate = completedDate;
        this.delta = delta;
    }
}
