package com.priyankkompakt.pomodoro;

class SummaryRow {
    final String projectName;
    final int pomodoros;
    final int workMinutes;

    SummaryRow(String projectName, int pomodoros, int workMinutes) {
        this.projectName = projectName;
        this.pomodoros = pomodoros;
        this.workMinutes = workMinutes;
    }
}
