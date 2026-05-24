package com.priyankkompakt.pomodoro;

class SessionRecord {
    final long id;
    final long projectId;
    final long startedAt;
    final long endedAt;
    final String completedDate;
    final int workMinutes;
    final String mood;
    final String note;

    SessionRecord(long id, long projectId, long startedAt, long endedAt, String completedDate, int workMinutes, String mood, String note) {
        this.id = id;
        this.projectId = projectId;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.completedDate = completedDate;
        this.workMinutes = workMinutes;
        this.mood = mood == null ? "" : mood.trim();
        this.note = note == null ? "" : note.trim();
    }
}
