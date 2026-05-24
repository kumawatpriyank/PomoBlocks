package com.priyankkompakt.pomodoro;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

class KompaktStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "kompakt_pomodoro.db";
    private static final int DB_VERSION = 13;
    private static final String PROJECT_COLUMNS =
            "id, name, icon, focus_minutes, break_minutes, long_break_minutes, long_break_every, " +
                    "goal_pomodoros, target_date, weekly_project, weekly_target, counter_project, " +
                    "counter_unit, auto_start_next, sound_enabled, created_at, archived, pinned_home, priority ";

    KompaktStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE projects (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL UNIQUE," +
                "icon TEXT NOT NULL DEFAULT '■'," +
                "focus_minutes INTEGER NOT NULL," +
                "break_minutes INTEGER NOT NULL," +
                "long_break_minutes INTEGER NOT NULL," +
                "long_break_every INTEGER NOT NULL," +
                "refresh_minutes INTEGER NOT NULL DEFAULT 2," +
                "goal_pomodoros INTEGER NOT NULL DEFAULT 0," +
                "target_date TEXT NOT NULL DEFAULT ''," +
                "weekly_project INTEGER NOT NULL DEFAULT 0," +
                "weekly_target INTEGER NOT NULL DEFAULT 0," +
                "counter_project INTEGER NOT NULL DEFAULT 0," +
                "counter_unit TEXT NOT NULL DEFAULT 'times'," +
                "auto_start_next INTEGER NOT NULL DEFAULT 0," +
                "sound_enabled INTEGER NOT NULL DEFAULT 1," +
                "archived INTEGER NOT NULL DEFAULT 0," +
                "pinned_home INTEGER NOT NULL DEFAULT 0," +
                "priority INTEGER NOT NULL DEFAULT 3," +
                "created_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE sessions (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "project_id INTEGER NOT NULL," +
                "started_at INTEGER NOT NULL," +
                "ended_at INTEGER NOT NULL," +
                "completed_date TEXT NOT NULL," +
                "work_minutes INTEGER NOT NULL," +
                "mood TEXT NOT NULL DEFAULT ''," +
                "note TEXT NOT NULL DEFAULT ''," +
                "FOREIGN KEY(project_id) REFERENCES projects(id)" +
                ")");
        createCounterEventsTable(db);
        createUsageTable(db);
        createIndexes(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE projects ADD COLUMN goal_pomodoros INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE projects ADD COLUMN target_date TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE projects ADD COLUMN auto_start_next INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE projects ADD COLUMN sound_enabled INTEGER NOT NULL DEFAULT 1");
        }
        if (oldVersion < 4) {
            db.execSQL("UPDATE projects SET refresh_minutes = 2 WHERE refresh_minutes IS NULL");
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE projects ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE projects ADD COLUMN icon TEXT NOT NULL DEFAULT '■'");
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE projects ADD COLUMN pinned_home INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 11) {
            createCounterEventsTable(db);
        }
        if (oldVersion < 8) {
            createIndexes(db);
        }
        if (oldVersion < 9) {
            createUsageTable(db);
        }
        if (oldVersion < 10) {
            db.execSQL("ALTER TABLE projects ADD COLUMN weekly_project INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE projects ADD COLUMN weekly_target INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 11) {
            db.execSQL("ALTER TABLE projects ADD COLUMN counter_project INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE projects ADD COLUMN counter_unit TEXT NOT NULL DEFAULT 'times'");
            createIndexes(db);
        }
        if (oldVersion < 12) {
            db.execSQL("ALTER TABLE projects ADD COLUMN priority INTEGER NOT NULL DEFAULT 3");
        }
        if (oldVersion < 13) {
            db.execSQL("ALTER TABLE sessions ADD COLUMN mood TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE sessions ADD COLUMN note TEXT NOT NULL DEFAULT ''");
        }
    }

    private static void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_project_date ON sessions(project_id, completed_date)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_date ON sessions(completed_date)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_started ON sessions(started_at)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_counter_events_project_date ON counter_events(project_id, completed_date)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_counter_events_happened ON counter_events(happened_at)");
    }

    private static void createCounterEventsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS counter_events (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "project_id INTEGER NOT NULL," +
                "happened_at INTEGER NOT NULL," +
                "completed_date TEXT NOT NULL," +
                "delta INTEGER NOT NULL," +
                "FOREIGN KEY(project_id) REFERENCES projects(id)" +
                ")");
    }

    private static void createUsageTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS usage_counts (" +
                "type TEXT NOT NULL," +
                "name TEXT NOT NULL," +
                "count INTEGER NOT NULL DEFAULT 0," +
                "last_at INTEGER NOT NULL," +
                "PRIMARY KEY(type, name)" +
                ")");
    }

    List<Project> projects() {
        return projects(false);
    }

    List<Project> projects(boolean archived) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT " + PROJECT_COLUMNS +
                        "FROM projects WHERE archived = ? ORDER BY name COLLATE NOCASE",
                new String[]{archived ? "1" : "0"}
        );
        List<Project> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(projectFromCursor(cursor));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    Project firstProject() {
        List<Project> all = projects();
        return all.isEmpty() ? null : all.get(0);
    }

    long addProject(String name, String icon, int focus, int rest, int longRest, int longEvery, int refresh, int goal, String targetDate, boolean weeklyProject, int weeklyTarget, boolean counterProject, String counterUnit, boolean autoStart, boolean sound, int priority) {
        SQLiteDatabase db = getWritableDatabase();
        return insertProject(db, name, icon, focus, rest, longRest, longEvery, refresh, goal, targetDate, weeklyProject, weeklyTarget, counterProject, counterUnit, autoStart, sound, priority);
    }

    Project projectNamed(String name) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT " + PROJECT_COLUMNS +
                        "FROM projects WHERE name = ?",
                new String[]{name.trim()}
        );
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return projectFromCursor(cursor);
        } finally {
            cursor.close();
        }
    }

    Project projectById(long id) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT " + PROJECT_COLUMNS +
                        "FROM projects WHERE id = ?",
                new String[]{String.valueOf(id)}
        );
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return projectFromCursor(cursor);
        } finally {
            cursor.close();
        }
    }

    void updateProject(Project project) {
        ContentValues values = projectValues(
                project.name,
                project.icon,
                project.focusMinutes,
                project.breakMinutes,
                project.longBreakMinutes,
                project.longBreakEvery,
                2,
                project.goalPomodoros,
                project.targetDate,
                project.weeklyProject,
                project.weeklyTarget,
                project.counterProject,
                project.counterUnit,
                project.autoStartNext,
                project.soundEnabled,
                project.priority
        );
        values.put("archived", project.archived ? 1 : 0);
        values.put("pinned_home", project.pinnedHome ? 1 : 0);
        getWritableDatabase().update("projects", values, "id = ?", new String[]{String.valueOf(project.id)});
    }

    void setArchived(long projectId, boolean archived) {
        ContentValues values = new ContentValues();
        values.put("archived", archived ? 1 : 0);
        getWritableDatabase().update("projects", values, "id = ?", new String[]{String.valueOf(projectId)});
    }

    void deleteProject(long projectId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("sessions", "project_id = ?", new String[]{String.valueOf(projectId)});
        db.delete("counter_events", "project_id = ?", new String[]{String.valueOf(projectId)});
        db.delete("projects", "id = ?", new String[]{String.valueOf(projectId)});
    }

    long recordSession(long projectId, long startedAt, long endedAt, String completedDate, int workMinutes) {
        ContentValues values = new ContentValues();
        values.put("project_id", projectId);
        values.put("started_at", startedAt);
        values.put("ended_at", endedAt);
        values.put("completed_date", completedDate);
        values.put("work_minutes", workMinutes);
        values.put("mood", "");
        values.put("note", "");
        return getWritableDatabase().insert("sessions", null, values);
    }

    void updateSessionReflection(long sessionId, String mood, String note) {
        ContentValues values = new ContentValues();
        values.put("mood", mood == null ? "" : mood.trim());
        values.put("note", note == null ? "" : note.trim());
        getWritableDatabase().update("sessions", values, "id = ?", new String[]{String.valueOf(sessionId)});
    }

    void recordCounterEvent(long projectId, long happenedAt, String completedDate, int delta) {
        if (delta == 0) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("project_id", projectId);
        values.put("happened_at", happenedAt);
        values.put("completed_date", completedDate);
        values.put("delta", delta);
        getWritableDatabase().insert("counter_events", null, values);
    }

    int pomodorosForProjectOnDate(long projectId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM sessions WHERE project_id = ? AND completed_date = ?",
                new String[]{String.valueOf(projectId), date}
        );
        try {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        } finally {
            cursor.close();
        }
    }

    int totalPomodorosForProject(long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM sessions WHERE project_id = ?",
                new String[]{String.valueOf(projectId)}
        );
        try {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        } finally {
            cursor.close();
        }
    }

    int pomodorosForProjectBetween(long projectId, String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM sessions WHERE project_id = ? AND completed_date >= ? AND completed_date <= ?",
                new String[]{String.valueOf(projectId), startDate, endDate}
        );
        try {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        } finally {
            cursor.close();
        }
    }

    int workMinutesForProjectBetween(long projectId, String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COALESCE(SUM(work_minutes), 0) FROM sessions WHERE project_id = ? AND completed_date >= ? AND completed_date <= ?",
                new String[]{String.valueOf(projectId), startDate, endDate}
        );
        try {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        } finally {
            cursor.close();
        }
    }

    int totalCounterForProject(long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COALESCE(SUM(delta), 0) FROM counter_events WHERE project_id = ?",
                new String[]{String.valueOf(projectId)}
        );
        try {
            return cursor.moveToFirst() ? Math.max(0, cursor.getInt(0)) : 0;
        } finally {
            cursor.close();
        }
    }

    int counterForProjectBetween(long projectId, String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COALESCE(SUM(delta), 0) FROM counter_events WHERE project_id = ? AND completed_date >= ? AND completed_date <= ?",
                new String[]{String.valueOf(projectId), startDate, endDate}
        );
        try {
            return cursor.moveToFirst() ? Math.max(0, cursor.getInt(0)) : 0;
        } finally {
            cursor.close();
        }
    }

    List<CounterEvent> recentCounterEvents(long projectId, int limit) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT id, project_id, happened_at, completed_date, delta FROM counter_events " +
                        "WHERE project_id = ? ORDER BY happened_at DESC, id DESC LIMIT ?",
                new String[]{String.valueOf(projectId), String.valueOf(limit)}
        );
        return counterEventsFromCursor(cursor);
    }

    List<CounterEvent> recentCounterIncreases(long projectId, int limit) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT id, project_id, happened_at, completed_date, delta FROM counter_events " +
                        "WHERE project_id = ? AND delta > 0 ORDER BY happened_at DESC, id DESC LIMIT ?",
                new String[]{String.valueOf(projectId), String.valueOf(limit)}
        );
        return counterEventsFromCursor(cursor);
    }

    List<DailyRow> counterDailySummary(String startDate, String endDate, Long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        String whereProject = projectId == null ? "" : " AND project_id = ?";
        String[] args = projectId == null
                ? new String[]{startDate, endDate}
                : new String[]{startDate, endDate, String.valueOf(projectId)};
        Cursor cursor = db.rawQuery(
                "SELECT completed_date, MAX(0, COALESCE(SUM(delta), 0)) FROM counter_events " +
                        "WHERE completed_date >= ? AND completed_date <= ?" + whereProject +
                        " GROUP BY completed_date ORDER BY completed_date",
                args
        );
        List<DailyRow> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new DailyRow(cursor.getString(0), cursor.getInt(1)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    long lastWorkedAt(long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COALESCE(MAX(ended_at), 0) FROM sessions WHERE project_id = ?",
                new String[]{String.valueOf(projectId)}
        );
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0L;
        } finally {
            cursor.close();
        }
    }

    List<SummaryRow> summary(String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT p.name, COUNT(s.id), COALESCE(SUM(s.work_minutes), 0) " +
                        "FROM projects p LEFT JOIN sessions s ON s.project_id = p.id " +
                        "AND s.completed_date >= ? AND s.completed_date <= ? " +
                        "GROUP BY p.id, p.name ORDER BY p.name COLLATE NOCASE",
                new String[]{startDate, endDate}
        );
        List<SummaryRow> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new SummaryRow(cursor.getString(0), cursor.getInt(1), cursor.getInt(2)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    List<Project> allProjects() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT " + PROJECT_COLUMNS +
                        "FROM projects ORDER BY archived, name COLLATE NOCASE",
                null
        );
        List<Project> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(projectFromCursor(cursor));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    List<DailyRow> dailySummary(String startDate, String endDate, Long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        String whereProject = projectId == null ? "" : " AND project_id = ?";
        String[] args = projectId == null
                ? new String[]{startDate, endDate}
                : new String[]{startDate, endDate, String.valueOf(projectId)};
        Cursor cursor = db.rawQuery(
                "SELECT completed_date, COUNT(*) FROM sessions WHERE completed_date >= ? AND completed_date <= ?" +
                        whereProject + " GROUP BY completed_date ORDER BY completed_date",
                args
        );
        List<DailyRow> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new DailyRow(cursor.getString(0), cursor.getInt(1)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    List<SessionRecord> sessions(String startDate, String endDate, Long projectId) {
        SQLiteDatabase db = getReadableDatabase();
        String whereProject = projectId == null ? "" : " AND project_id = ?";
        String[] args = projectId == null
                ? new String[]{startDate, endDate}
                : new String[]{startDate, endDate, String.valueOf(projectId)};
        Cursor cursor = db.rawQuery(
                "SELECT id, project_id, started_at, ended_at, completed_date, work_minutes, mood, note " +
                        "FROM sessions WHERE completed_date >= ? AND completed_date <= ?" +
                        whereProject + " ORDER BY started_at",
                args
        );
        List<SessionRecord> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new SessionRecord(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getLong(2),
                        cursor.getLong(3),
                        cursor.getString(4),
                        cursor.getInt(5),
                        cursor.getString(6),
                        cursor.getString(7)
                ));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    List<SessionRecord> allSessions() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT id, project_id, started_at, ended_at, completed_date, work_minutes, mood, note FROM sessions ORDER BY started_at",
                null
        );
        List<SessionRecord> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new SessionRecord(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getLong(2),
                        cursor.getLong(3),
                        cursor.getString(4),
                        cursor.getInt(5),
                        cursor.getString(6),
                        cursor.getString(7)
                ));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    List<CounterEvent> allCounterEvents() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT id, project_id, happened_at, completed_date, delta FROM counter_events ORDER BY happened_at",
                null
        );
        return counterEventsFromCursor(cursor);
    }

    void recordUsage(String type, String name) {
        if (type == null || name == null || name.trim().length() == 0) {
            return;
        }
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        ContentValues update = new ContentValues();
        update.put("last_at", now);
        int rows = db.update("usage_counts", update, "type = ? AND name = ?", new String[]{type, name});
        if (rows == 0) {
            ContentValues values = new ContentValues();
            values.put("type", type);
            values.put("name", name);
            values.put("count", 1);
            values.put("last_at", now);
            db.insertWithOnConflict("usage_counts", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        } else {
            db.execSQL("UPDATE usage_counts SET count = count + 1 WHERE type = ? AND name = ?", new Object[]{type, name});
        }
    }

    List<UsageRow> topUsage(String type, int limit) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT name, count, last_at FROM usage_counts WHERE type = ? ORDER BY count DESC, last_at DESC LIMIT ?",
                new String[]{type, String.valueOf(limit)}
        );
        List<UsageRow> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new UsageRow(cursor.getString(0), cursor.getInt(1), cursor.getLong(2)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    void replaceAll(List<Project> projects, List<SessionRecord> sessions, List<CounterEvent> counterEvents) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("counter_events", null, null);
            db.delete("sessions", null, null);
            db.delete("projects", null, null);
            for (Project project : projects) {
                ContentValues values = projectValues(
                        project.name,
                        project.icon,
                        project.focusMinutes,
                        project.breakMinutes,
                        project.longBreakMinutes,
                        project.longBreakEvery,
                        2,
                        project.goalPomodoros,
                        project.targetDate,
                        project.weeklyProject,
                        project.weeklyTarget,
                        project.counterProject,
                        project.counterUnit,
                        project.autoStartNext,
                        project.soundEnabled,
                        project.priority
                );
                values.put("id", project.id);
                values.put("created_at", project.createdAt);
                values.put("archived", project.archived ? 1 : 0);
                values.put("pinned_home", project.pinnedHome ? 1 : 0);
                db.insertWithOnConflict("projects", null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }
            for (SessionRecord session : sessions) {
                ContentValues values = new ContentValues();
                values.put("id", session.id);
                values.put("project_id", session.projectId);
                values.put("started_at", session.startedAt);
                values.put("ended_at", session.endedAt);
                values.put("completed_date", session.completedDate);
                values.put("work_minutes", session.workMinutes);
                values.put("mood", session.mood);
                values.put("note", session.note);
                db.insertWithOnConflict("sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }
            for (CounterEvent event : counterEvents) {
                ContentValues values = new ContentValues();
                values.put("id", event.id);
                values.put("project_id", event.projectId);
                values.put("happened_at", event.happenedAt);
                values.put("completed_date", event.completedDate);
                values.put("delta", event.delta);
                db.insertWithOnConflict("counter_events", null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static long insertProject(SQLiteDatabase db, String name, String icon, int focus, int rest, int longRest, int longEvery, int refresh, int goal, String targetDate, boolean weeklyProject, int weeklyTarget, boolean counterProject, String counterUnit, boolean autoStart, boolean sound, int priority) {
        ContentValues values = projectValues(name, icon, focus, rest, longRest, longEvery, refresh, goal, targetDate, weeklyProject, weeklyTarget, counterProject, counterUnit, autoStart, sound, priority);
        values.put("created_at", System.currentTimeMillis());
        return db.insertWithOnConflict("projects", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private static ContentValues projectValues(String name, String icon, int focus, int rest, int longRest, int longEvery, int refresh, int goal, String targetDate, boolean weeklyProject, int weeklyTarget, boolean counterProject, String counterUnit, boolean autoStart, boolean sound, int priority) {
        ContentValues values = new ContentValues();
        values.put("name", name.trim());
        values.put("icon", icon == null || icon.trim().length() == 0 ? "■" : icon.trim());
        values.put("focus_minutes", focus);
        values.put("break_minutes", rest);
        values.put("long_break_minutes", longRest);
        values.put("long_break_every", longEvery);
        values.put("refresh_minutes", refresh);
        values.put("goal_pomodoros", goal);
        values.put("target_date", targetDate == null ? "" : targetDate.trim());
        values.put("weekly_project", weeklyProject ? 1 : 0);
        values.put("weekly_target", Math.max(0, weeklyTarget));
        values.put("counter_project", counterProject ? 1 : 0);
        values.put("counter_unit", counterUnit == null || counterUnit.trim().length() == 0 ? "times" : counterUnit.trim());
        values.put("auto_start_next", autoStart ? 1 : 0);
        values.put("sound_enabled", sound ? 1 : 0);
        values.put("priority", Math.max(1, Math.min(5, priority)));
        values.put("archived", 0);
        return values;
    }

    private static List<CounterEvent> counterEventsFromCursor(Cursor cursor) {
        List<CounterEvent> result = new ArrayList<>();
        try {
            while (cursor.moveToNext()) {
                result.add(new CounterEvent(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getLong(2),
                        cursor.getString(3),
                        cursor.getInt(4)
                ));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    private static Project projectFromCursor(Cursor cursor) {
        return new Project(
                cursor.getLong(0),
                cursor.getString(1),
                cursor.getString(2),
                cursor.getInt(3),
                cursor.getInt(4),
                cursor.getInt(5),
                cursor.getInt(6),
                cursor.getInt(7),
                cursor.getString(8),
                cursor.getInt(9) == 1,
                cursor.getInt(10),
                cursor.getInt(11) == 1,
                cursor.getString(12),
                cursor.getInt(13) == 1,
                cursor.getInt(14) == 1,
                cursor.getLong(15),
                cursor.getInt(16) == 1,
                cursor.getInt(17) == 1,
                cursor.getInt(18)
        );
    }
}
