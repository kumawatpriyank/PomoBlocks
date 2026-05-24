package com.priyankkompakt.pomodoro;

class Project {
    final long id;
    final String name;
    final String icon;
    final int focusMinutes;
    final int breakMinutes;
    final int longBreakMinutes;
    final int longBreakEvery;
    final int goalPomodoros;
    final String targetDate;
    final boolean weeklyProject;
    final int weeklyTarget;
    final boolean counterProject;
    final String counterUnit;
    final boolean autoStartNext;
    final boolean soundEnabled;
    final long createdAt;
    final boolean archived;
    final boolean pinnedHome;
    final int priority;

    Project(
            long id,
            String name,
            String icon,
            int focusMinutes,
            int breakMinutes,
            int longBreakMinutes,
            int longBreakEvery,
            int goalPomodoros,
            String targetDate,
            boolean weeklyProject,
            int weeklyTarget,
            boolean counterProject,
            String counterUnit,
            boolean autoStartNext,
            boolean soundEnabled,
            long createdAt,
            boolean archived,
            boolean pinnedHome,
            int priority
    ) {
        this.id = id;
        this.name = name;
        this.icon = icon == null || icon.trim().length() == 0 ? "■" : icon.trim();
        this.focusMinutes = focusMinutes;
        this.breakMinutes = breakMinutes;
        this.longBreakMinutes = longBreakMinutes;
        this.longBreakEvery = longBreakEvery;
        this.goalPomodoros = goalPomodoros;
        this.targetDate = targetDate;
        this.weeklyProject = weeklyProject;
        this.weeklyTarget = Math.max(0, weeklyTarget);
        this.counterProject = counterProject;
        this.counterUnit = counterUnit == null || counterUnit.trim().length() == 0 ? "times" : counterUnit.trim();
        this.autoStartNext = autoStartNext;
        this.soundEnabled = soundEnabled;
        this.createdAt = createdAt;
        this.archived = archived;
        this.pinnedHome = pinnedHome;
        this.priority = Math.max(1, Math.min(5, priority));
    }

    @Override
    public String toString() {
        return name;
    }
}
