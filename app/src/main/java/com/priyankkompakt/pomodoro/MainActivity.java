package com.priyankkompakt.pomodoro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.ColorStateList;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int INK = 0xFF171717;
    private static final int PAPER = 0xFFF7F7F2;
    private static final int MUTED = INK;
    private static final int MINUTE_MS = 60 * 1000;
    private static final String DIAG_PREFS = "diagnostics";
    private static final String KEY_CRASH_CLUE = "crashClue";
    private static final String KEY_LAST_CONTEXT = "lastContext";
    private static final String KEY_LAST_ACTION = "lastAction";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Long, Integer> totalPomodoroCache = new HashMap<>();
    private final Map<String, Integer> countCache = new HashMap<>();
    private final Map<Long, Integer> periodMinutesCache = new HashMap<>();
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (shouldAutoRender()) {
                render();
            }
            handler.postDelayed(this, nextRefreshDelay());
        }
    };

    private KompaktStore store;
    private LinearLayout root;
    private TextView timerLabel;
    private FillView fillView;
    private Button startPauseButton;
    private final List<MediaPlayer> activeSoundPlayers = new ArrayList<>();
    private final Runnable secondBreakGong = this::playSingleGong;

    private List<Project> projects;
    private Project selectedProject;
    private Screen screen = Screen.HOME;
    private TimerMode currentMode = TimerMode.WORK;
    private boolean running = false;
    private long durationMs;
    private long remainingMs;
    private long finishAtMs;
    private long finishAtWallMs;
    private long sessionStartedAt;
    private long timerDisplayStartedAtWallMs;
    private int projectPage = 0;
    private boolean showArchived = false;
    private int settingsPage = 0;
    private String reportStart;
    private String reportEnd;
    private boolean settingsGlobal = false;
    private boolean reportProjectMode = false;
    private int projectStatusPage = 0;
    private int quoteOffset = 0;
    private String reportLabel = "THIS WEEK";
    private Project editingProject;
    private int projectFormPage = 0;
    private String draftName = "";
    private String draftIcon = "■";
    private int draftFocus = 15;
    private int draftBreak = 5;
    private int draftLongBreak = 15;
    private int draftLongEvery = 4;
    private int draftGoal = 200;
    private String draftTarget = "";
    private boolean draftWeeklyProject = false;
    private int draftWeeklyTarget = 7;
    private boolean draftCounterProject = false;
    private String draftCounterUnit = "times";
    private boolean draftAutoStart = false;
    private boolean draftSound = true;
    private int draftPriority = 3;
    private String datePageMode = "";
    private String customStart = "";
    private String customEnd = "";
    private long pendingReviewSessionId = -1L;
    private String pendingReviewMood = "";
    private String pendingReviewNote = "";
    private Screen lastTrackedScreen = null;
    private Thread.UncaughtExceptionHandler previousCrashHandler;
    private String lastDiagnosticContext = "";
    private boolean buttonTouchActive = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashHandler();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        store = new KompaktStore(this);
        loadProjects();
        loadTimerState();
        reportStart = dateKey(new Date());
        reportEnd = reportStart;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(PAPER);
        root.setHapticFeedbackEnabled(true);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));
        setContentView(root);
        writeDiagnosticContext("launch");
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadTimerState();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(secondBreakGong);
        saveTimerState();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(secondBreakGong);
        releaseActiveSoundPlayers();
        if (store != null) {
            store.close();
        }
    }

    @Override
    public void onBackPressed() {
        if (isTrialExpired()) {
            super.onBackPressed();
            return;
        }
        switch (screen) {
            case SETTINGS:
                screen = selectedProject == null ? Screen.HOME : Screen.TIMER;
                settingsPage = 0;
                render();
                return;
            case REPORT:
                screen = reportProjectMode && selectedProject != null ? Screen.TIMER : Screen.HOME;
                render();
                return;
            case INSIGHTS:
                screen = Screen.REPORT;
                render();
                return;
            case ANALYZE:
                screen = Screen.REPORT;
                render();
                return;
            case PROJECT_STATUS:
                screen = Screen.REPORT;
                render();
                return;
            case PROJECT_TREND:
                screen = Screen.PROJECT_STATUS;
                render();
                return;
            case BLOCK_REVIEW:
                saveBlockReflection(false);
                return;
            case PROJECT_FORM:
                screen = editingProject == null ? Screen.HOME : Screen.SETTINGS;
                render();
                return;
            case DATE_STEPPER:
                screen = "custom".equals(datePageMode) ? Screen.REPORT : ("projectForm".equals(datePageMode) ? Screen.PROJECT_FORM : Screen.SETTINGS);
                render();
                return;
            case TIMER:
                screen = Screen.HOME;
                render();
                return;
            case HOME:
            default:
                super.onBackPressed();
        }
    }

    private void render() {
        try {
            renderBody();
        } catch (Throwable throwable) {
            saveCrashClue("render", throwable);
            try {
                running = false;
                if (root != null) {
                    root.removeAllViews();
                    addHeader("Analyze");
                    TextView message = text(crashClueText(), compactScreen() ? 12 : 14, Typeface.BOLD, INK);
                    message.setGravity(Gravity.CENTER);
                    message.setSingleLine(false);
                    message.setMaxLines(3);
                    root.addView(message, fixedHeight(96));
                    Button copy = primaryButton("Copy crash clue");
                    copy.setOnClickListener(v -> copyCrashClue());
                    root.addView(copy, fixedButtonHeight(buttonHeightDp()));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void renderBody() {
        clearMetricCaches();
        writeDiagnosticContext("render");
        if (isTrialExpired()) {
            running = false;
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            drawExpiredTrial();
            return;
        }

        if (running) {
            remainingMs = Math.max(0L, finishAtWallMs - System.currentTimeMillis());
            if (remainingMs == 0L) {
                finishCurrentInterval();
            }
        }

        switch (screen) {
            case TIMER:
                trackPageView();
                if (selectedProject != null && selectedProject.counterProject) {
                    drawCounterProject();
                } else {
                    drawTimer();
                }
                break;
            case REPORT:
                trackPageView();
                drawReport();
                break;
            case SETTINGS:
                trackPageView();
                drawSettings();
                break;
            case PROJECT_FORM:
                trackPageView();
                drawProjectForm();
                break;
            case DATE_STEPPER:
                trackPageView();
                drawDateStepper();
                break;
            case INSIGHTS:
                trackPageView();
                drawInsights();
                break;
            case ANALYZE:
                trackPageView();
                drawAnalyze();
                break;
            case PROJECT_STATUS:
                trackPageView();
                drawProjectStatus();
                break;
            case PROJECT_TREND:
                trackPageView();
                drawProjectTrend();
                break;
            case BLOCK_REVIEW:
                trackPageView();
                drawBlockReview();
                break;
            case HOME:
            default:
                trackPageView();
                drawHome();
                break;
        }

        if (running) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void drawHome() {
        root.removeAllViews();
        addHomeHeader();
        addTrialLine();

        TextView quote = text("\"" + dailyQuote() + "\"", 14, Typeface.ITALIC, INK);
        quote.setGravity(Gravity.CENTER);
        quote.setOnClickListener(v -> {
            quoteOffset = (quoteOffset + 1) % Quotes.ALL.length;
            render();
        });
        root.addView(quote, fixedHeight(quoteHeightDp()));

        LinearLayout tabs = row();
        Button activeTab = showArchived ? secondaryButton("Active") : primaryButton("Active");
        Button archiveTab = showArchived ? primaryButton("Archived") : secondaryButton("Archived");
        activeTab.setOnClickListener(v -> switchArchiveTab(false));
        archiveTab.setOnClickListener(v -> switchArchiveTab(true));
        tabs.addView(activeTab, equalButtonParams());
        tabs.addView(archiveTab, equalButtonParams());
        root.addView(tabs, matchWrap());

        List<Project> homeProjects = homeProjectOrder();
        int perPage = projectsPerPage(homeProjects);
        int totalPages = Math.max(1, (int) Math.ceil(homeProjects.size() / (double) perPage));
        projectPage = Math.min(projectPage, totalPages - 1);
        TextView page = text(homeProjects.size() + (showArchived ? " archived" : " active") + " projects | Page " + (projectPage + 1) + " of " + totalPages, 15, Typeface.BOLD, INK);
        page.setGravity(Gravity.CENTER);
        root.addView(page, fixedHeight(30));

        int start = projectPage * perPage;
        int end = Math.min(homeProjects.size(), start + perPage);
        LinearLayout projectArea = new LinearLayout(this);
        projectArea.setOrientation(LinearLayout.VERTICAL);
        root.addView(projectArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        if (homeProjects.isEmpty()) {
            TextView empty = text(showArchived ? "No archived projects" : "No projects yet\nAdd a project to start your first block.", 18, Typeface.BOLD, INK);
            empty.setGravity(Gravity.CENTER);
            projectArea.addView(empty, weightedProjectSlot());
        } else {
            for (int i = start; i < end; i++) {
                Project project = homeProjects.get(i);
                projectArea.addView(projectCard(project), homeProjectSlot(project));
            }
            projectArea.addView(new View(this), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
            ));
        }

        LinearLayout nav = row();
        Button previous = secondaryButton("Previous");
        Button next = secondaryButton("Next");
        previous.setEnabled(projectPage > 0);
        next.setEnabled((projectPage + 1) * perPage < homeProjects.size());
        previous.setOnClickListener(v -> {
            projectPage = Math.max(0, projectPage - 1);
            render();
        });
        next.setOnClickListener(v -> {
            if ((projectPage + 1) * perPage < homeProjects.size()) {
                projectPage++;
                render();
            }
        });
        nav.addView(previous, equalButtonParams());
        nav.addView(next, equalButtonParams());
        root.addView(nav, matchWrap());

        LinearLayout actions = row();
        Button add = secondaryButton(showArchived ? "Restore" : "Add Project");
        add.setEnabled(!showArchived || selectedProject != null);
        Button reports = secondaryButton("Reports");
        add.setOnClickListener(v -> {
            if (showArchived && selectedProject != null) {
                store.setArchived(selectedProject.id, false);
                switchArchiveTab(false);
            } else {
                openProjectForm(null);
            }
        });
        reports.setOnClickListener(v -> {
            reportProjectMode = false;
            setReportToCurrentWeek();
            screen = Screen.REPORT;
            render();
        });
        actions.addView(add, equalButtonParams());
        actions.addView(reports, equalButtonParams());
        root.addView(actions, matchWrap());
    }

    private void drawTimer() {
        if (selectedProject == null) {
            screen = Screen.HOME;
            drawHome();
            return;
        }
        root.removeAllViews();
        addHeader(selectedProject.name);
        addTrialLine();

        TextView status = text(modeText(), 18, Typeface.BOLD, INK);
        status.setGravity(Gravity.CENTER);
        root.addView(status, matchWrap());

        timerLabel = text(formatTime(remainingMs), 30, Typeface.BOLD, INK);
        timerLabel.setGravity(Gravity.CENTER);
        root.addView(timerLabel, fixedHeight(44));

        fillView = new FillView(this);
        float progress = 1f - (remainingMs / (float) Math.max(1L, durationMs));
        fillView.setProgress(progress);
        fillView.setEmptying(currentMode != TimerMode.WORK);
        fillView.setCycle(completedBlocksInCurrentCycle(), selectedProject.longBreakEvery);
        root.addView(fillView, fixedSquare(timerDialDp()));

        TextView glance = text(progressText(progress), 15, Typeface.BOLD, MUTED);
        glance.setGravity(Gravity.CENTER);
        root.addView(glance, fixedHeight(30));

        TextView goal = text(projectProgressText(selectedProject), 17, Typeface.BOLD, INK);
        goal.setGravity(Gravity.CENTER);
        root.addView(goal, matchWrap());

        TextView plan = text(planText(selectedProject), compactScreen() ? 13 : 15, Typeface.NORMAL, MUTED);
        plan.setGravity(Gravity.CENTER);
        root.addView(plan, matchWrap());

        TextView trend = text(trendText(selectedProject), compactScreen() ? 12 : 14, Typeface.BOLD, INK);
        trend.setGravity(Gravity.CENTER);
        root.addView(trend, matchWrap());

        startPauseButton = primaryButton(running ? "Pause" : "Start");
        startPauseButton.setOnClickListener(v -> toggleTimer());
        root.addView(startPauseButton, fixedButtonHeight(buttonHeightDp() + 2));

        LinearLayout resetRow = row();
        Button reset = secondaryButton(running ? "Stop" : "Reset");
        Button done = secondaryButton(currentMode == TimerMode.WORK ? "Reports" : "Skip Break");
        reset.setOnClickListener(v -> {
            stopTimer();
            render();
        });
        done.setOnClickListener(v -> {
            if (currentMode == TimerMode.WORK) {
                reportProjectMode = true;
                setReportToCurrentWeek();
                screen = Screen.REPORT;
            } else {
                skipBreak();
            }
            render();
        });
        resetRow.addView(reset, equalButtonParams());
        resetRow.addView(done, equalButtonParams());
        root.addView(resetRow, matchWrap());

        addFlexibleSpacer();

        LinearLayout nav = row();
        Button settings = secondaryButton("Settings");
        Button home = secondaryButton("Home");
        settings.setOnClickListener(v -> {
            settingsGlobal = false;
            screen = Screen.SETTINGS;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(settings, equalButtonParams());
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawCounterProject() {
        if (selectedProject == null) {
            screen = Screen.HOME;
            drawHome();
            return;
        }
        root.removeAllViews();
        addHeader(selectedProject.name);
        addTrialLine();

        int total = totalCounter(selectedProject.id);
        int goal = Math.max(0, selectedProject.goalPomodoros);
        TextView progress = text(counterProgressLine(selectedProject, total), compactScreen() ? 20 : 24, Typeface.BOLD, INK);
        progress.setGravity(Gravity.CENTER);
        progress.setSingleLine(false);
        progress.setMaxLines(2);
        root.addView(progress, matchWrap());

        TextView plan = text(planText(selectedProject), compactScreen() ? 12 : 14, Typeface.NORMAL, INK);
        plan.setGravity(Gravity.CENTER);
        plan.setSingleLine(false);
        plan.setMaxLines(2);
        root.addView(plan, matchWrap());

        TextView gap = text(counterLastGapLine(selectedProject), compactScreen() ? 12 : 14, Typeface.BOLD, INK);
        gap.setGravity(Gravity.CENTER);
        gap.setSingleLine(false);
        gap.setMaxLines(2);
        root.addView(gap, matchWrap());

        TextView trend = text(trendText(selectedProject), compactScreen() ? 12 : 14, Typeface.BOLD, INK);
        trend.setGravity(Gravity.CENTER);
        root.addView(trend, matchWrap());

        LinearLayout controls = row();
        Button minus = secondaryButton("-1");
        Button plus = primaryButton("+1");
        minus.setEnabled(total > 0);
        minus.setOnClickListener(v -> addCounterDelta(-1));
        plus.setOnClickListener(v -> addCounterDelta(1));
        controls.addView(minus, equalButtonParams());
        controls.addView(plus, equalButtonParams());
        root.addView(controls, matchWrap());

        TextView recent = text(counterRecentText(selectedProject), compactScreen() ? 12 : 14, Typeface.NORMAL, INK);
        recent.setSingleLine(false);
        recent.setMaxLines(compactScreen() ? 4 : 5);
        root.addView(recent, fixedHeight(compactScreen() ? 88 : 112));

        addFlexibleSpacer();

        LinearLayout actions = row();
        Button reports = secondaryButton("Reports");
        Button settings = secondaryButton("Settings");
        reports.setOnClickListener(v -> {
            reportProjectMode = true;
            setReportToCurrentWeek();
            screen = Screen.REPORT;
            render();
        });
        settings.setOnClickListener(v -> {
            settingsGlobal = false;
            screen = Screen.SETTINGS;
            render();
        });
        actions.addView(reports, equalButtonParams());
        actions.addView(settings, equalButtonParams());
        root.addView(actions, matchWrap());

        LinearLayout nav = row();
        Button home = secondaryButton("Home");
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawReport() {
        if (reportProjectMode && selectedProject == null) {
            reportProjectMode = false;
        }
        root.removeAllViews();
        addHeader(reportProjectMode ? selectedProject.name : "Reports");
        addTrialLine();

        TextView range = text(readableRange(reportStart, reportEnd), 18, Typeface.BOLD, INK);
        range.setGravity(Gravity.CENTER);
        root.addView(range, matchWrap());
        root.addView(separator(), fixedHeight(5));

        DailyBarChartView chart = new DailyBarChartView(this);
        chart.setData(
                reportStart,
                reportEnd,
                reportDailyRows(),
                reportProjectMode ? chartDailyTarget(selectedProject) : chartDailyTargetAllProjects()
        );
        root.addView(chart, fixedHeight(reportChartHeightDp()));

        ReportSummaryData summaryData = reportProjectMode ? projectReportData() : allProjectsReportData();
        ReportSummaryView summary = new ReportSummaryView(this);
        summary.setData(
                summaryData.title,
                summaryData.percent,
                summaryData.done,
                summaryData.target,
                summaryData.remaining,
                summaryData.timeNeeded,
                summaryData.totalTime,
                summaryData.projectLine,
                summaryData.onTrack,
                summaryData.deadline,
                summaryData.unitName
        );
        if (!reportProjectMode) {
            summary.setOnClickListener(v -> {
                projectStatusPage = 0;
                screen = Screen.PROJECT_STATUS;
                render();
            });
        }
        root.addView(summary, fixedHeight(reportSummaryHeightDp()));

        addFlexibleSpacer();

        LinearLayout rangeRow = row();
        Button thisWeek = reportRangeButton("This Week", "THIS WEEK");
        Button lastWeek = reportRangeButton("Last Week", "LAST WEEK");
        thisWeek.setOnClickListener(v -> {
            setReportToCurrentWeek();
            render();
        });
        lastWeek.setOnClickListener(v -> {
            setReportToLastWeek();
            render();
        });
        rangeRow.addView(thisWeek, equalButtonParams());
        rangeRow.addView(lastWeek, equalButtonParams());
        root.addView(rangeRow, matchWrap());

        LinearLayout monthRow = row();
        Button thisMonth = reportRangeButton("This Month", "THIS MONTH");
        Button custom = reportRangeButton("Custom", "CUSTOM");
        thisMonth.setOnClickListener(v -> {
            setReportToCurrentMonth();
            render();
        });
        custom.setOnClickListener(v -> openCustomRange());
        monthRow.addView(thisMonth, equalButtonParams());
        monthRow.addView(custom, equalButtonParams());
        root.addView(monthRow, matchWrap());

        LinearLayout nav = row();
        Button insights = secondaryButton("Insights");
        Button backOrAnalyze = secondaryButton(reportProjectMode ? "Back" : "Analyze");
        insights.setOnClickListener(v -> {
            screen = Screen.INSIGHTS;
            render();
        });
        backOrAnalyze.setOnClickListener(v -> {
            screen = reportProjectMode ? Screen.TIMER : Screen.ANALYZE;
            render();
        });
        nav.addView(insights, equalButtonParams());
        nav.addView(backOrAnalyze, equalButtonParams());
        root.addView(nav, matchWrap());
    }

    private void drawProjectStatus() {
        root.removeAllViews();
        addHeader("Project Status");
        addTrialLine();

        TextView range = text(readableRange(reportStart, reportEnd), 16, Typeface.BOLD, INK);
        range.setGravity(Gravity.CENTER);
        root.addView(range, fixedHeight(compactScreen() ? 26 : 32));

        List<Project> active = store.projects(false);
        Collections.sort(active, (a, b) -> {
            int priority = b.priority - a.priority;
            return priority != 0 ? priority : a.name.compareToIgnoreCase(b.name);
        });
        int perPage = projectStatusRowsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil(active.size() / (double) perPage));
        projectStatusPage = Math.min(projectStatusPage, totalPages - 1);
        int start = projectStatusPage * perPage;
        int end = Math.min(active.size(), start + perPage);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        if (active.isEmpty()) {
            TextView empty = text("No active projects", 17, Typeface.BOLD, INK);
            empty.setGravity(Gravity.CENTER);
            list.addView(empty, weightedProjectSlot());
        } else {
            for (int i = start; i < end; i++) {
                list.addView(projectStatusCard(active.get(i)), weightedProjectSlot());
            }
            while (end - start < perPage) {
                TextView spacer = text("", 1, Typeface.NORMAL, INK);
                list.addView(spacer, weightedProjectSlot());
                end++;
            }
        }

        TextView page = text("Page " + (projectStatusPage + 1) + " / " + totalPages, 14, Typeface.BOLD, INK);
        page.setGravity(Gravity.CENTER);
        root.addView(page, fixedHeight(24));

        LinearLayout pageNav = row();
        Button previous = secondaryButton("Prev");
        Button next = secondaryButton("Next");
        previous.setEnabled(projectStatusPage > 0);
        next.setEnabled(projectStatusPage < totalPages - 1);
        previous.setOnClickListener(v -> {
            projectStatusPage = Math.max(0, projectStatusPage - 1);
            render();
        });
        next.setOnClickListener(v -> {
            projectStatusPage = Math.min(totalPages - 1, projectStatusPage + 1);
            render();
        });
        pageNav.addView(previous, equalButtonParams());
        pageNav.addView(next, equalButtonParams());
        root.addView(pageNav, matchWrap());

        LinearLayout nav = row();
        Button reports = secondaryButton("Reports");
        Button home = secondaryButton("Home");
        reports.setOnClickListener(v -> {
            screen = Screen.REPORT;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(reports, equalButtonParams());
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawSettings() {
        if (!settingsGlobal && selectedProject == null) {
            settingsGlobal = true;
        }
        root.removeAllViews();
        addHeader(settingsGlobal ? "Global Settings" : "Project Settings");
        addTrialLine();

        LinearLayout tabs = row();
        Button projectTab = settingsGlobal ? secondaryButton("Project") : primaryButton("Project");
        Button globalTab = settingsGlobal ? primaryButton("Global") : secondaryButton("Global");
        projectTab.setOnClickListener(v -> {
            settingsGlobal = false;
            settingsPage = 0;
            render();
        });
        globalTab.setOnClickListener(v -> {
            settingsGlobal = true;
            settingsPage = 0;
            render();
        });
        tabs.addView(projectTab, equalButtonParams());
        tabs.addView(globalTab, equalButtonParams());
        root.addView(tabs, matchWrap());

        drawSettingsPageItems();

        addFlexibleSpacer();

        TextView page = text("Page " + (settingsPage + 1) + " / " + (maxSettingsPage() + 1), 15, Typeface.BOLD, INK);
        page.setGravity(Gravity.CENTER);
        root.addView(page, fixedHeight(28));

        LinearLayout pageNav = row();
        Button previous = secondaryButton("Prev Settings");
        Button next = secondaryButton("Next Settings");
        previous.setEnabled(settingsPage > 0);
        next.setEnabled(settingsPage < maxSettingsPage());
        previous.setOnClickListener(v -> {
            settingsPage = Math.max(0, settingsPage - 1);
            render();
        });
        next.setOnClickListener(v -> {
            settingsPage = Math.min(maxSettingsPage(), settingsPage + 1);
            render();
        });
        pageNav.addView(previous, equalButtonParams());
        pageNav.addView(next, equalButtonParams());
        root.addView(pageNav, matchWrap());

        LinearLayout nav = row();
        Button back = secondaryButton("Back");
        Button home = secondaryButton("Home");
        back.setOnClickListener(v -> {
            screen = Screen.TIMER;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(back, equalButtonParams());
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawExpiredTrial() {
        root.removeAllViews();
        addHeader("Pomo Blocks");
        TextView heading = text("Trial ended", 28, Typeface.BOLD, INK);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams headingParams = matchWrap();
        headingParams.setMargins(0, dp(120), 0, dp(14));
        root.addView(heading, headingParams);

        TextView message = text("The 14-day trial is over.\n\nBuy Pomo Blocks from the store to keep using projects, timers, and history.", 18, Typeface.NORMAL, INK);
        message.setGravity(Gravity.CENTER);
        root.addView(message, matchWrap());
    }

    private void drawSettingsPageItems() {
        if (settingsGlobal) {
            settingsPage = Math.min(settingsPage, maxSettingsPage());
            if (settingsPage == 0) {
                addSettingButton("Screen refresh", globalRefreshMinutes() + " minutes between timer updates", v -> showGlobalRefreshDialog());
                addSettingButton("Week starts", dayName(weekStartDay()), v -> showWeekStartDialog());
                addSettingButton("Button feedback", buttonFeedbackLabel(), v -> cycleButtonFeedback());
            } else if (settingsPage == 1) {
                addSettingButton("Smart home", smartHomeEnabled() ? "Pinned and suggested projects first" : "Pinned projects first only", v -> toggleSmartHome());
                addSettingButton("Daily quote", "Changes once each day", v -> showMessage("Daily quote", "Calm, ambitious, lightly humorous quotes are built into the app."));
                addSettingButton("Export data", "Copies backup text", v -> exportDataToClipboard());
            } else {
                addSettingButton("Import data", "Restores copied backup text", v -> importDataFromClipboard());
                addSettingButton("Sample data", "Load 3 demo projects", v -> confirmSampleData());
            }
            return;
        }

        settingsPage = Math.min(settingsPage, maxSettingsPage());
        if (settingsPage == 0) {
            addSettingButton("Name", selectedProject.name, v -> openProjectForm(selectedProject));
            addSettingButton("Icon", selectedProject.icon, v -> openProjectForm(selectedProject));
            addSettingButton("Priority", selectedProject.priority + " / 5", v -> editProjectPriority());
            addSettingButton("Pin home", selectedProject.pinnedHome ? "Pinned to first page" : "Not pinned", v -> toggleSelectedProjectPinned());
        } else if (settingsPage == 1) {
            addSettingButton("Preset", presetName(selectedProject), v -> openProjectForm(selectedProject));
            addSettingButton("Work", selectedProject.focusMinutes + " minutes of focus", v -> editProjectNumber("Work minutes", "Length of each focus interval.", 1, 240, selectedProject.focusMinutes, value -> updateSelectedProject(value, selectedProject.breakMinutes, selectedProject.longBreakMinutes, selectedProject.longBreakEvery, selectedProject.goalPomodoros, selectedProject.targetDate, selectedProject.autoStartNext, selectedProject.soundEnabled)));
            addSettingButton("Break", selectedProject.breakMinutes + " minutes of rest", v -> editProjectNumber("Break minutes", "Length of each short break.", 1, 120, selectedProject.breakMinutes, value -> updateSelectedProject(selectedProject.focusMinutes, value, selectedProject.longBreakMinutes, selectedProject.longBreakEvery, selectedProject.goalPomodoros, selectedProject.targetDate, selectedProject.autoStartNext, selectedProject.soundEnabled)));
        } else if (settingsPage == 2) {
            if (selectedProject.counterProject) {
                addSettingButton("Type", "Counter project", v -> openProjectForm(selectedProject));
                addSettingButton("Goal", selectedProject.goalPomodoros + " " + selectedProject.counterUnit, v -> openProjectForm(selectedProject));
                addSettingButton("Target date", selectedProject.targetDate.length() == 0 ? "No date set" : readableDate(selectedProject.targetDate), v -> openTargetDatePage());
            } else if (selectedProject.weeklyProject) {
                addSettingButton("Long break", selectedProject.longBreakMinutes + " minutes after " + selectedProject.longBreakEvery + " blocks", v -> openProjectForm(selectedProject));
                addSettingButton("Type", "Weekly project", v -> openProjectForm(selectedProject));
                addSettingButton("Weekly target", selectedProject.weeklyTarget + " blocks per week", v -> openProjectForm(selectedProject));
            } else {
                addSettingButton("Long break", selectedProject.longBreakMinutes + " minutes after " + selectedProject.longBreakEvery + " blocks", v -> openProjectForm(selectedProject));
                addSettingButton("Goal", selectedProject.goalPomodoros + " total blocks", v -> editProjectNumber("Goal", "Total blocks planned for this project.", 0, 100000, selectedProject.goalPomodoros, value -> updateSelectedProject(selectedProject.focusMinutes, selectedProject.breakMinutes, selectedProject.longBreakMinutes, selectedProject.longBreakEvery, value, selectedProject.targetDate, selectedProject.autoStartNext, selectedProject.soundEnabled)));
                addSettingButton("Target date", selectedProject.targetDate.length() == 0 ? "No date set" : readableDate(selectedProject.targetDate), v -> openTargetDatePage());
            }
        } else if (settingsPage == 3) {
            addSettingButton("Started", dateKey(new Date(selectedProject.createdAt)), v -> showMessage("Project started", "This project was created on " + dateKey(new Date(selectedProject.createdAt)) + "."));
            addSettingButton(selectedProject.archived ? "Restore project" : "Mark complete", selectedProject.archived ? "Move back to active projects" : "Move to archived projects", v -> confirmArchiveProject());
            addSettingButton("Export data", "Copies backup text", v -> exportDataToClipboard());
        } else {
            addSettingButton("Import data", "Restores copied backup text", v -> importDataFromClipboard());
            addSettingButton("Delete project", "Remove project and history", v -> confirmDeleteProject());
        }
    }

    private int maxSettingsPage() {
        return settingsGlobal ? 2 : 4;
    }

    private View projectCard(Project project) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(5), dp(12), dp(5));
        card.setBackgroundResource(R.drawable.button_secondary);
        card.setOnClickListener(v -> {
            selectedProject = project;
            if (project.counterProject) {
                stopTimer();
            } else {
                resetTimerForProject();
            }
            screen = Screen.TIMER;
            render();
        });

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(project.icon + " " + project.name, compactScreen() ? 14 : 17, Typeface.BOLD, INK);
        name.setSingleLine(false);
        name.setMaxLines(2);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setLineSpacing(0f, 0.92f);
        TextView days = text(daysLeftLabel(project), compactScreen() ? 11 : 13, Typeface.BOLD, INK);
        days.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        days.setSingleLine(false);
        days.setMaxLines(2);
        top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(days, new LinearLayout.LayoutParams(dp(compactScreen() ? 66 : 86), LinearLayout.LayoutParams.WRAP_CONTENT));
        card.addView(top, matchWrap());

        TextView summary = text(projectCompletionPercent(project) + "% complete | " + weekProgressText(project), compactScreen() ? 13 : 15, Typeface.BOLD, INK);
        summary.setSingleLine(false);
        summary.setMaxLines(2);
        summary.setLineSpacing(0f, 0.94f);
        card.addView(summary, matchWrap());

        return card;
    }

    private View projectStatusCard(Project project) {
        ProjectStatus status = projectStatusForReport(project);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(4), dp(10), dp(4));
        card.setBackgroundResource(R.drawable.button_secondary);
        card.setOnClickListener(v -> {
            selectedProject = project;
            screen = Screen.PROJECT_TREND;
            render();
        });

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(project.icon + " " + project.name, compactScreen() ? 13 : 15, Typeface.BOLD, INK);
        name.setSingleLine(false);
        name.setMaxLines(2);
        name.setGravity(Gravity.CENTER_VERTICAL);
        TextView percent = text("P" + project.priority + "\n" + status.percent + "%", compactScreen() ? 12 : 14, Typeface.BOLD, INK);
        percent.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(percent, new LinearLayout.LayoutParams(dp(compactScreen() ? 56 : 64), LinearLayout.LayoutParams.WRAP_CONTENT));
        card.addView(top, matchWrap());

        TextView blocks = text("Done " + status.done + "/" + status.target + " | Due " + status.dueByToday, compactScreen() ? 12 : 13, Typeface.NORMAL, INK);
        blocks.setSingleLine(false);
        blocks.setMaxLines(1);
        blocks.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(blocks, matchWrap());

        TextView pace = text(status.statusText + " | " + trendText(project), compactScreen() ? 12 : 13, Typeface.BOLD, INK);
        pace.setSingleLine(false);
        pace.setMaxLines(2);
        pace.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(pace, matchWrap());
        return card;
    }

    private void drawProjectTrend() {
        root.removeAllViews();
        if (selectedProject == null) {
            screen = Screen.PROJECT_STATUS;
            drawProjectStatus();
            return;
        }
        addHeader("Project Trend");
        addTrialLine();

        TextView title = text(selectedProject.icon + " " + selectedProject.name, compactScreen() ? 16 : 18, Typeface.BOLD, INK);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(false);
        title.setMaxLines(2);
        root.addView(title, fixedHeight(compactScreen() ? 42 : 52));

        TextView metric = text("On-track %", compactScreen() ? 13 : 15, Typeface.BOLD, INK);
        metric.setGravity(Gravity.CENTER);
        root.addView(metric, fixedHeight(compactScreen() ? 22 : 26));

        ProjectTrendLineView graph = new ProjectTrendLineView(this);
        List<Integer> scores = weeklyTrendScores(selectedProject);
        graph.setData(scores, weekTrendLabels(scores.size()));
        root.addView(graph, fixedHeight(compactScreen() ? 168 : 206));

        TextView summary = text(projectTrendSummary(selectedProject, scores), compactScreen() ? 14 : 16, Typeface.BOLD, INK);
        summary.setGravity(Gravity.CENTER);
        summary.setSingleLine(false);
        summary.setMaxLines(3);
        root.addView(summary, fixedHeight(compactScreen() ? 72 : 88));

        addFlexibleSpacer();

        LinearLayout nav = row();
        Button status = secondaryButton("Status");
        Button home = secondaryButton("Home");
        status.setOnClickListener(v -> {
            screen = Screen.PROJECT_STATUS;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(status, equalButtonParams());
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void addHeader(String title) {
        TextView titleView = text(title, 24, Typeface.BOLD, INK);
        titleView.setGravity(Gravity.CENTER);
        root.addView(titleView, fixedHeight(headerHeightDp()));
    }

    private void addHomeHeader() {
        TextView titleView = text("▪▫ Pomo Blocks", 24, Typeface.BOLD, INK);
        titleView.setGravity(Gravity.CENTER);
        root.addView(titleView, fixedHeight(headerHeightDp()));
        root.addView(separator(), fixedHeight(4));
    }

    private void addTrialLine() {
        TextView trial = text(trialText(), 14, Typeface.BOLD, INK);
        trial.setGravity(Gravity.CENTER);
        root.addView(trial, fixedHeight(trialHeightDp()));
    }

    private void toggleTimer() {
        importantHaptic();
        writeDiagnosticContext(running ? "pause_timer" : "start_timer");
        if (running) {
            remainingMs = Math.max(0L, finishAtWallMs - System.currentTimeMillis());
            running = false;
            finishAtWallMs = 0L;
            AlarmScheduler.cancel(this);
        } else {
            running = true;
            finishAtMs = SystemClock.elapsedRealtime() + remainingMs;
            finishAtWallMs = System.currentTimeMillis() + remainingMs;
            timerDisplayStartedAtWallMs = System.currentTimeMillis();
            if (currentMode == TimerMode.WORK) {
                sessionStartedAt = System.currentTimeMillis();
            }
            AlarmScheduler.schedule(this, finishAtWallMs);
        }
        saveTimerState();
        render();
    }

    private void resetTimerForProject() {
        running = false;
        currentMode = TimerMode.WORK;
        durationMs = selectedProject.focusMinutes * (long) MINUTE_MS;
        remainingMs = durationMs;
        finishAtWallMs = 0L;
        sessionStartedAt = 0L;
        timerDisplayStartedAtWallMs = 0L;
        AlarmScheduler.cancel(this);
        saveTimerState();
    }

    private void stopTimer() {
        importantHaptic();
        running = false;
        remainingMs = durationMs;
        finishAtWallMs = 0L;
        sessionStartedAt = 0L;
        timerDisplayStartedAtWallMs = 0L;
        AlarmScheduler.cancel(this);
        saveTimerState();
    }

    private void skipBreak() {
        importantHaptic();
        if (currentMode == TimerMode.WORK) {
            return;
        }
        running = false;
        currentMode = TimerMode.WORK;
        durationMs = durationForCurrentMode();
        remainingMs = durationMs;
        finishAtWallMs = 0L;
        sessionStartedAt = 0L;
        timerDisplayStartedAtWallMs = 0L;
        AlarmScheduler.cancel(this);
        saveTimerState();
    }

    private void finishCurrentInterval() {
        if (selectedProject == null) {
            running = false;
            finishAtWallMs = 0L;
            timerDisplayStartedAtWallMs = 0L;
            AlarmScheduler.cancel(this);
            saveTimerState();
            return;
        }
        long completedFinishAtWallMs = finishAtWallMs;
        SharedPreferences timerPrefs = getSharedPreferences("timer", MODE_PRIVATE);
        if (completedFinishAtWallMs > 0L && timerPrefs.getLong("lastHandledFinishAtWallMs", -1L) == completedFinishAtWallMs) {
            loadTimerState();
            return;
        }
        timerPrefs.edit().putLong("lastHandledFinishAtWallMs", completedFinishAtWallMs).commit();
        running = false;
        finishAtWallMs = 0L;
        AlarmScheduler.cancel(this);
        saveTimerState();
        boolean completedWork = currentMode == TimerMode.WORK;
        playEndSound(completedWork);
        if (currentMode == TimerMode.WORK) {
            long endedAt = sessionStartedAt == 0L
                    ? System.currentTimeMillis()
                    : sessionStartedAt + selectedProject.focusMinutes * (long) MINUTE_MS;
            long startedAt = sessionStartedAt == 0L ? endedAt - selectedProject.focusMinutes * (long) MINUTE_MS : sessionStartedAt;
            long sessionId = store.recordSession(selectedProject.id, startedAt, endedAt, dateKey(new Date(endedAt)), selectedProject.focusMinutes);
            if (sessionId > 0L && !selectedProject.autoStartNext) {
                pendingReviewSessionId = sessionId;
                pendingReviewMood = "";
                pendingReviewNote = "";
            }
            int todayCount = store.pomodorosForProjectOnDate(selectedProject.id, dateKey(new Date()));
            int cycle = Math.max(1, selectedProject.longBreakEvery);
            currentMode = todayCount % cycle == 0 ? TimerMode.LONG_BREAK : TimerMode.SHORT_BREAK;
        } else {
            currentMode = TimerMode.WORK;
        }
        durationMs = durationForCurrentMode();
        remainingMs = durationMs;
        if (selectedProject.autoStartNext) {
            running = true;
            finishAtMs = SystemClock.elapsedRealtime() + remainingMs;
            finishAtWallMs = System.currentTimeMillis() + remainingMs;
            timerDisplayStartedAtWallMs = System.currentTimeMillis();
            sessionStartedAt = currentMode == TimerMode.WORK ? System.currentTimeMillis() : 0L;
            AlarmScheduler.schedule(this, finishAtWallMs);
        } else {
            finishAtWallMs = 0L;
            sessionStartedAt = 0L;
            AlarmScheduler.cancel(this);
        }
        saveTimerState();
        if (pendingReviewSessionId > 0L && completedWork && !selectedProject.autoStartNext) {
            screen = Screen.BLOCK_REVIEW;
        }
    }

    private void addCounterDelta(int delta) {
        if (selectedProject == null || !selectedProject.counterProject) {
            return;
        }
        int total = totalCounter(selectedProject.id);
        if (delta < 0 && total <= 0) {
            toast("Already zero");
            return;
        }
        importantHaptic();
        long now = System.currentTimeMillis();
        store.recordCounterEvent(selectedProject.id, now, dateKey(new Date(now)), delta);
        clearMetricCaches();
        render();
    }

    private void playEndSound(boolean completedWork) {
        if (!selectedProject.soundEnabled) {
            return;
        }
        try {
            AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audioManager != null && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                return;
            }
            playEndGong(completedWork);
        } catch (RuntimeException ignored) {
        }
    }

    private void playEndGong(boolean completedWork) {
        playSingleGong();
        if (!completedWork) {
            handler.removeCallbacks(secondBreakGong);
            handler.postDelayed(secondBreakGong, 500L);
        }
    }

    private void playSingleGong() {
        AssetFileDescriptor descriptor = null;
        MediaPlayer player = null;
        boolean handedOff = false;
        try {
            descriptor = getResources().openRawResourceFd(R.raw.block_end_gong);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setDataSource(descriptor.getFileDescriptor(), descriptor.getStartOffset(), descriptor.getLength());
            player.prepare();
            activeSoundPlayers.add(player);
            player.setOnCompletionListener(mediaPlayer -> {
                activeSoundPlayers.remove(mediaPlayer);
                mediaPlayer.release();
            });
            player.setOnErrorListener((mediaPlayer, what, extra) -> {
                activeSoundPlayers.remove(mediaPlayer);
                mediaPlayer.release();
                return true;
            });
            handedOff = true;
            player.start();
        } catch (RuntimeException ignored) {
            if (!handedOff && player != null) {
                player.release();
            }
        } catch (java.io.IOException ignored) {
            if (!handedOff && player != null) {
                player.release();
            }
        } finally {
            if (descriptor != null) {
                try {
                    descriptor.close();
                } catch (java.io.IOException ignored) {
                }
            }
        }
    }

    private void releaseActiveSoundPlayers() {
        List<MediaPlayer> players = new ArrayList<>(activeSoundPlayers);
        activeSoundPlayers.clear();
        for (MediaPlayer player : players) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void openProjectForm(Project project) {
        editingProject = project;
        projectFormPage = 0;
        draftName = project == null ? "" : project.name;
        draftIcon = project == null ? "■" : project.icon;
        draftFocus = project == null ? 15 : project.focusMinutes;
        draftBreak = project == null ? 5 : project.breakMinutes;
        draftLongBreak = project == null ? 15 : project.longBreakMinutes;
        draftLongEvery = project == null ? 4 : project.longBreakEvery;
        draftGoal = project == null ? 200 : project.goalPomodoros;
        draftTarget = project == null ? "" : project.targetDate;
        draftWeeklyProject = project != null && project.weeklyProject;
        draftWeeklyTarget = project == null ? 7 : Math.max(1, project.weeklyTarget);
        draftCounterProject = project != null && project.counterProject;
        draftCounterUnit = project == null ? "times" : project.counterUnit;
        draftAutoStart = project != null && project.autoStartNext;
        draftSound = project == null || project.soundEnabled;
        draftPriority = project == null ? 3 : project.priority;
        screen = Screen.PROJECT_FORM;
        render();
    }

    private void drawProjectForm() {
        root.removeAllViews();
        addHeader(editingProject == null ? "New Project" : "Edit Project");
        addTrialLine();

        projectFormPage = Math.min(projectFormPage, projectFormMaxPage());
        TextView page = text("Page " + (projectFormPage + 1) + " / " + (projectFormMaxPage() + 1), 15, Typeface.BOLD, INK);
        page.setGravity(Gravity.CENTER);
        root.addView(page, fixedHeight(28));

        if (projectFormPage == 0) {
            EditText name = input("Project name", draftName);
            name.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    draftName = s.toString();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
            root.addView(labeledInput("NAME", name), fixedHeight(74));
            root.addView(label("ICON"), fixedHeight(24));
            root.addView(iconChoiceRow(new String[]{"¢", "☸", "⚡"}), matchWrap());
            root.addView(iconChoiceRow(new String[]{"⌂", "✈", "✎"}), matchWrap());
            root.addView(iconChoiceRow(new String[]{"♥", "☕", "★"}), matchWrap());
            addFlexibleSpacer();
            addProjectFormButtons(() -> {
                draftName = name.getText().toString().trim();
                if (draftName.length() == 0) {
                    draftName = "New Project";
                }
            });
            return;
        }

        if (projectFormPage == 1) {
            root.addView(label("PROJECT TYPE"), fixedHeight(24));
            Button deadline = !draftWeeklyProject && !draftCounterProject ? primaryButton("Deadline") : secondaryButton("Deadline");
            Button weekly = draftWeeklyProject && !draftCounterProject ? primaryButton("Weekly") : secondaryButton("Weekly");
            Button counter = draftCounterProject ? primaryButton("Counter") : secondaryButton("Counter");
            deadline.setTextSize(compactScreen() ? 13 : 15);
            weekly.setTextSize(compactScreen() ? 13 : 15);
            counter.setTextSize(compactScreen() ? 13 : 15);
            deadline.setOnClickListener(v -> {
                draftWeeklyProject = false;
                draftCounterProject = false;
                render();
            });
            weekly.setOnClickListener(v -> {
                draftWeeklyProject = true;
                draftCounterProject = false;
                render();
            });
            counter.setOnClickListener(v -> {
                draftWeeklyProject = false;
                draftCounterProject = true;
                draftAutoStart = false;
                draftSound = false;
                render();
            });
            LinearLayout topTypes = row();
            topTypes.addView(deadline, equalButtonParams());
            topTypes.addView(weekly, equalButtonParams());
            root.addView(topTypes, matchWrap());
            root.addView(counter, fixedButtonHeight(buttonHeightDp()));
            addFlexibleSpacer();
            addProjectFormButtons(() -> {
            });
            return;
        }

        if (projectFormPage == 2 && !draftCounterProject) {
            root.addView(label("FOCUS STYLE"), fixedHeight(24));
            LinearLayout presets = row();
            Button light = draftFocus == 15 && draftBreak == 5 && draftLongBreak == 15 ? primaryButton("Light") : secondaryButton("Light");
            Button classic = draftFocus == 25 && draftBreak == 5 && draftLongBreak == 15 ? primaryButton("Classic") : secondaryButton("Classic");
            light.setOnClickListener(v -> {
                draftFocus = 15;
                draftBreak = 5;
                draftLongBreak = 15;
                render();
            });
            classic.setOnClickListener(v -> {
                draftFocus = 25;
                draftBreak = 5;
                draftLongBreak = 15;
                render();
            });
            presets.addView(light, equalButtonParams());
            presets.addView(classic, equalButtonParams());
            root.addView(presets, matchWrap());
            EditText focus = numberInput("", String.valueOf(draftFocus));
            EditText rest = numberInput("", String.valueOf(draftBreak));
            EditText longRest = numberInput("", String.valueOf(draftLongBreak));
            EditText every = numberInput("", String.valueOf(draftLongEvery));
            root.addView(settingRow("Work min", focus), fixedHeight(48));
            root.addView(settingRow("Break min", rest), fixedHeight(48));
            root.addView(settingRow("Long min", longRest), fixedHeight(48));
            root.addView(settingRow("Long after", every), fixedHeight(48));
            addFlexibleSpacer();
            addProjectFormButtons(() -> {
                draftFocus = boundedInt(focus, 1, 240, draftFocus);
                draftBreak = boundedInt(rest, 1, 120, draftBreak);
                draftLongBreak = boundedInt(longRest, 1, 240, draftLongBreak);
                draftLongEvery = boundedInt(every, 1, 12, draftLongEvery);
            });
            return;
        }

        EditText goal = numberInput("", String.valueOf(draftWeeklyProject && !draftCounterProject ? draftWeeklyTarget : draftGoal));
        root.addView(settingRow(draftWeeklyProject && !draftCounterProject ? "Per week" : "Goal", goal), fixedHeight(52));
        EditText unit = null;
        if (draftCounterProject) {
            unit = input("", draftCounterUnit);
            root.addView(settingRow("Unit", unit), fixedHeight(48));
        }
        if (!draftWeeklyProject) {
            final EditText unitInput = unit;
            Button target = secondaryButton("Target\n" + (draftTarget.length() == 0 ? "No date set" : readableDate(draftTarget)));
            target.setOnClickListener(v -> {
                capturePlanValues(goal, unitInput);
                datePageMode = "projectForm";
                screen = Screen.DATE_STEPPER;
                render();
            });
            root.addView(target, fixedButtonHeight(compactScreen() ? 54 : 62));
        }
        if (!draftCounterProject) {
            LinearLayout toggles = row();
            Button auto = draftAutoStart ? primaryButton("Auto Next") : secondaryButton("Auto Next");
            Button sound = draftSound ? primaryButton("Sound On") : secondaryButton("Sound Off");
            auto.setOnClickListener(v -> {
                draftAutoStart = !draftAutoStart;
                render();
            });
            sound.setOnClickListener(v -> {
                draftSound = !draftSound;
                render();
            });
            toggles.addView(auto, equalButtonParams());
            toggles.addView(sound, equalButtonParams());
            root.addView(toggles, matchWrap());
        }
        addFlexibleSpacer();
        LinearLayout nav = row();
        Button previous = secondaryButton("Previous");
        Button save = primaryButton("Save");
        final EditText unitInput = unit;
        previous.setOnClickListener(v -> {
            capturePlanValues(goal, unitInput);
            projectFormPage = draftCounterProject ? 1 : 2;
            render();
        });
        save.setOnClickListener(v -> {
            capturePlanValues(goal, unitInput);
            saveProjectDraft();
        });
        nav.addView(previous, equalButtonParams());
        nav.addView(save, equalButtonParams());
        root.addView(nav, matchWrap());
        LinearLayout bottom = row();
        Button cancel = secondaryButton("Cancel");
        Button home = secondaryButton("Home");
        cancel.setOnClickListener(v -> {
            screen = editingProject == null ? Screen.HOME : Screen.SETTINGS;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        bottom.addView(cancel, equalButtonParams());
        bottom.addView(home, equalButtonParams());
        root.addView(bottom, bottomRowParams());
    }

    private void addProjectFormButtons(Runnable capture) {
        LinearLayout nav = row();
        Button previous = secondaryButton("Previous");
        Button next = primaryButton("Next");
        previous.setEnabled(projectFormPage > 0);
        previous.setOnClickListener(v -> {
            capture.run();
            projectFormPage = Math.max(0, projectFormPage - 1);
            render();
        });
        next.setOnClickListener(v -> {
            capture.run();
            projectFormPage = Math.min(projectFormMaxPage(), projectFormPage + 1);
            render();
        });
        nav.addView(previous, equalButtonParams());
        nav.addView(next, equalButtonParams());
        root.addView(nav, matchWrap());
        LinearLayout bottom = row();
        Button save = secondaryButton("Save");
        Button cancel = secondaryButton("Cancel");
        save.setOnClickListener(v -> {
            capture.run();
            saveProjectDraft();
        });
        cancel.setOnClickListener(v -> {
            screen = editingProject == null ? Screen.HOME : Screen.SETTINGS;
            render();
        });
        bottom.addView(save, equalButtonParams());
        bottom.addView(cancel, equalButtonParams());
        root.addView(bottom, bottomRowParams());
    }

    private int projectFormMaxPage() {
        return draftCounterProject ? 2 : 3;
    }

    private LinearLayout iconChoiceRow(String[] icons) {
        LinearLayout iconsRow = row();
        for (String icon : icons) {
            Button button = draftIcon.equals(icon) ? primaryButton(icon) : secondaryButton(icon);
            button.setTextSize(24);
            button.setOnClickListener(v -> {
                draftIcon = icon;
                render();
            });
            iconsRow.addView(button, equalButtonParams());
        }
        return iconsRow;
    }

    private void capturePlanValues(EditText goalInput, EditText unitInput) {
        capturePlanValue(goalInput);
        if (draftCounterProject) {
            draftCounterUnit = unitInput == null ? draftCounterUnit : unitInput.getText().toString().trim();
            if (draftCounterUnit.length() == 0) {
                draftCounterUnit = "times";
            }
        }
    }

    private void capturePlanValue(EditText input) {
        if (draftWeeklyProject && !draftCounterProject) {
            draftWeeklyTarget = boundedInt(input, 1, 1000, draftWeeklyTarget);
        } else {
            draftGoal = boundedInt(input, 0, 100000, draftGoal);
        }
    }

    private void saveProjectDraft() {
        importantHaptic();
        if (draftName.trim().length() == 0) {
            draftName = "New Project";
        }
        if (editingProject == null) {
            long id = store.addProject(draftName, draftIcon, draftFocus, draftBreak, draftLongBreak, draftLongEvery, globalRefreshMinutes(), draftGoal, draftTarget, draftWeeklyProject, draftWeeklyTarget, draftCounterProject, draftCounterUnit, draftAutoStart, draftSound, draftPriority);
            if (id <= 0) {
                toast("Project name already exists");
                return;
            }
            selectedProject = id > 0 ? store.projectById(id) : store.projectNamed(draftName);
        } else {
            selectedProject = new Project(editingProject.id, draftName, draftIcon, draftFocus, draftBreak, draftLongBreak, draftLongEvery, draftGoal, draftTarget, draftWeeklyProject, draftWeeklyTarget, draftCounterProject, draftCounterUnit, draftAutoStart, draftSound, editingProject.createdAt, editingProject.archived, editingProject.pinnedHome, draftPriority);
            try {
                store.updateProject(selectedProject);
            } catch (RuntimeException ex) {
                selectedProject = editingProject;
                toast("Project name already exists");
                return;
            }
        }
        loadProjectsKeepingSelection();
        if (selectedProject.counterProject) {
            stopTimer();
        } else {
            resetTimerForProject();
        }
        screen = Screen.TIMER;
        render();
    }

    private void openCustomRange() {
        datePageMode = "custom";
        customStart = reportStart;
        customEnd = reportEnd;
        screen = Screen.DATE_STEPPER;
        render();
    }

    private void openTargetDatePage() {
        datePageMode = "target";
        draftTarget = selectedProject.targetDate;
        screen = Screen.DATE_STEPPER;
        render();
    }

    private void drawDateStepper() {
        root.removeAllViews();
        boolean custom = "custom".equals(datePageMode);
        addHeader(custom ? "Custom Range" : "Target Date");
        addTrialLine();
        if (custom) {
            drawDateBlock("START", customStart, amount -> {
                customStart = shiftDate(customStart, amount);
                if (parseDate(customStart).after(parseDate(customEnd))) {
                    customEnd = customStart;
                }
                render();
            });
            drawDateBlock("END", customEnd, amount -> {
                customEnd = shiftDate(customEnd, amount);
                if (parseDate(customEnd).before(parseDate(customStart))) {
                    customStart = customEnd;
                }
                render();
            });
            TextView selected = text(daysBetweenInclusive(customStart, customEnd) + " days selected\nD day  W week  M month  Y year", 14, Typeface.BOLD, INK);
            selected.setGravity(Gravity.CENTER);
            root.addView(selected, fixedHeight(46));
            addFlexibleSpacer();
            LinearLayout actions = row();
            Button show = primaryButton("Show");
            Button cancel = secondaryButton("Cancel");
            show.setOnClickListener(v -> {
                reportStart = customStart;
                reportEnd = customEnd;
                reportLabel = "CUSTOM";
                screen = Screen.REPORT;
                render();
            });
            cancel.setOnClickListener(v -> {
                screen = Screen.REPORT;
                render();
            });
            actions.addView(show, equalButtonParams());
            actions.addView(cancel, equalButtonParams());
            root.addView(actions, bottomRowParams());
            return;
        }

        drawDateBlock("TARGET", draftTarget.length() == 0 ? dateKey(new Date()) : draftTarget, amount -> {
            draftTarget = shiftDate(draftTarget.length() == 0 ? dateKey(new Date()) : draftTarget, amount);
            render();
        });
        Button clear = secondaryButton("No Date");
        clear.setOnClickListener(v -> {
            draftTarget = "";
            if ("projectForm".equals(datePageMode)) {
                screen = Screen.PROJECT_FORM;
            } else {
                updateSelectedProject(selectedProject.focusMinutes, selectedProject.breakMinutes, selectedProject.longBreakMinutes, selectedProject.longBreakEvery, selectedProject.goalPomodoros, "", selectedProject.autoStartNext, selectedProject.soundEnabled);
                screen = Screen.SETTINGS;
            }
            render();
        });
        root.addView(clear, fixedButtonHeight(buttonHeightDp()));
        addFlexibleSpacer();
        LinearLayout actions = row();
        Button save = primaryButton("Save");
        Button cancel = secondaryButton("Cancel");
        save.setOnClickListener(v -> {
            if ("projectForm".equals(datePageMode)) {
                screen = Screen.PROJECT_FORM;
            } else {
                updateSelectedProject(selectedProject.focusMinutes, selectedProject.breakMinutes, selectedProject.longBreakMinutes, selectedProject.longBreakEvery, selectedProject.goalPomodoros, draftTarget, selectedProject.autoStartNext, selectedProject.soundEnabled);
                screen = Screen.SETTINGS;
            }
            render();
        });
        cancel.setOnClickListener(v -> {
            screen = "projectForm".equals(datePageMode) ? Screen.PROJECT_FORM : Screen.SETTINGS;
            render();
        });
        actions.addView(save, equalButtonParams());
        actions.addView(cancel, equalButtonParams());
        root.addView(actions, bottomRowParams());
    }

    private void drawDateBlock(String title, String value, DateChange change) {
        root.addView(label(title), fixedHeight(22));
        TextView date = text(readableDateWithYear(value), 21, Typeface.BOLD, INK);
        date.setGravity(Gravity.CENTER);
        root.addView(date, fixedHeight(42));
        LinearLayout plus = row();
        Button plusDay = secondaryButton("+D");
        Button plusWeek = secondaryButton("+W");
        Button plusMonth = secondaryButton("+M");
        Button plusYear = secondaryButton("+Y");
        plusDay.setOnClickListener(v -> change.onChange(1));
        plusWeek.setOnClickListener(v -> change.onChange(7));
        plusMonth.setOnClickListener(v -> change.onChange(30));
        plusYear.setOnClickListener(v -> change.onChange(365));
        plus.addView(plusDay, equalButtonParams());
        plus.addView(plusWeek, equalButtonParams());
        plus.addView(plusMonth, equalButtonParams());
        plus.addView(plusYear, equalButtonParams());
        root.addView(plus, matchWrap());
        LinearLayout minus = row();
        Button minusDay = secondaryButton("-D");
        Button minusWeek = secondaryButton("-W");
        Button minusMonth = secondaryButton("-M");
        Button minusYear = secondaryButton("-Y");
        minusDay.setOnClickListener(v -> change.onChange(-1));
        minusWeek.setOnClickListener(v -> change.onChange(-7));
        minusMonth.setOnClickListener(v -> change.onChange(-30));
        minusYear.setOnClickListener(v -> change.onChange(-365));
        minus.addView(minusDay, equalButtonParams());
        minus.addView(minusWeek, equalButtonParams());
        minus.addView(minusMonth, equalButtonParams());
        minus.addView(minusYear, equalButtonParams());
        root.addView(minus, matchWrap());
    }

    private void drawInsights() {
        if (reportProjectMode && selectedProject == null) {
            reportProjectMode = false;
        }
        root.removeAllViews();
        addHeader(reportProjectMode ? selectedProject.name + " Insights" : "Insights");
        addTrialLine();
        Long projectId = reportProjectMode ? selectedProject.id : null;
        root.addView(insightBlock("◆ BEST DAY", bestDayInsight(projectId)), fixedHeight(92));
        root.addView(insightBlock("◷ BEST TIME", bestTimeInsight(projectId)), fixedHeight(92));
        root.addView(insightBlock("▮ WORK RHYTHM", rhythmInsight(projectId)), fixedHeight(104));
        addFlexibleSpacer();
        LinearLayout nav = row();
        Button reports = secondaryButton("Reports");
        Button backOrHome = secondaryButton(reportProjectMode ? "Back" : "Home");
        reports.setOnClickListener(v -> {
            screen = Screen.REPORT;
            render();
        });
        backOrHome.setOnClickListener(v -> {
            screen = reportProjectMode ? Screen.TIMER : Screen.HOME;
            render();
        });
        nav.addView(reports, equalButtonParams());
        nav.addView(backOrHome, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawAnalyze() {
        root.removeAllViews();
        addHeader("Analyze");
        addTrialLine();

        TextView note = text(crashClueText(), compactScreen() ? 12 : 14, Typeface.BOLD, INK);
        note.setGravity(Gravity.CENTER);
        note.setSingleLine(false);
        note.setMaxLines(2);
        root.addView(note, fixedHeight(compactScreen() ? 34 : 42));

        Button copy = secondaryButton("Copy crash clue");
        copy.setOnClickListener(v -> copyCrashClue());
        root.addView(copy, fixedButtonHeight(buttonHeightDp()));

        root.addView(usageBlock("Pages", store.topUsage("page", compactScreen() ? 2 : 3)), fixedHeight(compactScreen() ? 82 : 108));
        root.addView(usageBlock("Buttons", store.topUsage("button", compactScreen() ? 3 : 4)), fixedHeight(compactScreen() ? 110 : 140));

        addFlexibleSpacer();
        LinearLayout nav = row();
        Button reports = secondaryButton("Reports");
        Button home = secondaryButton("Home");
        reports.setOnClickListener(v -> {
            screen = Screen.REPORT;
            render();
        });
        home.setOnClickListener(v -> {
            screen = Screen.HOME;
            render();
        });
        nav.addView(reports, equalButtonParams());
        nav.addView(home, equalButtonParams());
        root.addView(nav, bottomRowParams());
    }

    private void drawBlockReview() {
        root.removeAllViews();
        addHeader("Block Review");
        addTrialLine();

        TextView title = text(selectedProject == null ? "Completed block" : selectedProject.name, compactScreen() ? 15 : 17, Typeface.BOLD, INK);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(false);
        title.setMaxLines(2);
        root.addView(title, fixedHeight(compactScreen() ? 38 : 48));

        root.addView(label("MOOD"), fixedHeight(22));
        LinearLayout moods = row();
        String[] values = new String[]{"Good", "Okay", "Hard"};
        for (String mood : values) {
            Button button = pendingReviewMood.equals(mood) ? primaryButton(mood) : secondaryButton(mood);
            button.setOnClickListener(v -> {
                pendingReviewMood = mood;
                render();
            });
            moods.addView(button, equalButtonParams());
        }
        root.addView(moods, matchWrap());

        EditText noteInput = input("Short note", pendingReviewNote);
        noteInput.setSingleLine(false);
        noteInput.setMaxLines(2);
        noteInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                pendingReviewNote = s.toString();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        root.addView(labeledInput("NOTE", noteInput), fixedHeight(compactScreen() ? 92 : 104));

        addFlexibleSpacer();

        LinearLayout actions = row();
        Button save = primaryButton("Save");
        Button skip = secondaryButton("Skip");
        save.setOnClickListener(v -> {
            pendingReviewNote = noteInput.getText().toString();
            saveBlockReflection(true);
        });
        skip.setOnClickListener(v -> saveBlockReflection(false));
        actions.addView(save, equalButtonParams());
        actions.addView(skip, equalButtonParams());
        root.addView(actions, bottomRowParams());
    }

    private void saveBlockReflection(boolean keepText) {
        if (pendingReviewSessionId > 0L) {
            store.updateSessionReflection(
                    pendingReviewSessionId,
                    keepText ? pendingReviewMood : "",
                    keepText ? compact(pendingReviewNote, 120) : ""
            );
        }
        pendingReviewSessionId = -1L;
        pendingReviewMood = "";
        pendingReviewNote = "";
        screen = Screen.TIMER;
        render();
    }

    private void loadProjects() {
        projects = store.projects(showArchived);
        selectedProject = projects.isEmpty() ? null : projects.get(0);
    }

    private List<Project> homeProjectOrder() {
        List<Project> active = new ArrayList<>(projects);
        if (showArchived) {
            return active;
        }
        List<Project> ordered = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        for (Project project : active) {
            if (project.pinnedHome && used.add(project.id)) {
                ordered.add(project);
            }
        }
        if (smartHomeEnabled()) {
            Project timeFit = bestProjectForNow(active, used);
            if (timeFit != null && used.add(timeFit.id)) {
                ordered.add(timeFit);
            }
            Project behind = mostBehindProject(active, used);
            if (behind != null && used.add(behind.id)) {
                ordered.add(behind);
            }
        }
        List<Project> rest = new ArrayList<>();
        for (Project project : active) {
            if (!used.contains(project.id)) {
                rest.add(project);
            }
        }
        Collections.sort(rest, (a, b) -> {
            long recentA = lastWorkedAt(a.id);
            long recentB = lastWorkedAt(b.id);
            if (recentA != recentB) {
                return Long.compare(recentB, recentA);
            }
            return a.name.compareToIgnoreCase(b.name);
        });
        ordered.addAll(rest);
        return ordered;
    }

    private Project bestProjectForNow(List<Project> candidates, Set<Long> used) {
        Calendar now = Calendar.getInstance();
        int day = now.get(Calendar.DAY_OF_WEEK);
        int window = now.get(Calendar.HOUR_OF_DAY) / 3;
        Project best = null;
        int bestCount = 0;
        for (Project project : candidates) {
            if (used.contains(project.id)) {
                continue;
            }
            int count = matchingTimeBlocks(project.id, day, window);
            if (count > bestCount) {
                bestCount = count;
                best = project;
            }
        }
        return bestCount > 0 ? best : null;
    }

    private Project mostBehindProject(List<Project> candidates, Set<Long> used) {
        Project best = null;
        int bestScore = 0;
        String today = dateKey(new Date());
        for (Project project : candidates) {
            if (used.contains(project.id)) {
                continue;
            }
            int done = totalUnits(project);
            int remaining = project.weeklyProject ? Math.max(0, project.weeklyTarget) : (project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - done));
            int daily = blocksNeededByToday(project, remaining);
            int todayDone = unitsOnDate(project, today);
            int score = Math.max(0, daily - todayDone);
            if (score > bestScore) {
                bestScore = score;
                best = project;
            }
        }
        return bestScore > 0 ? best : null;
    }

    private String homeProjectReason(Project project) {
        if (showArchived) {
            return "Archived";
        }
        if (project.pinnedHome) {
            return "Pinned";
        }
        if (smartHomeEnabled()) {
            Set<Long> used = new HashSet<>();
            for (Project candidate : projects) {
                if (candidate.pinnedHome) {
                    used.add(candidate.id);
                }
            }
            Project suggested = bestProjectForNow(projects, used);
            if (suggested != null && suggested.id == project.id) {
                return "Fits this time";
            }
            if (suggested != null) {
                used.add(suggested.id);
            }
            Project behind = mostBehindProject(projects, used);
            if (behind != null && behind.id == project.id) {
                return "Needs attention";
            }
        }
        return lastActivityAt(project) > 0 ? "Recent" : "Active";
    }

    private int matchingTimeBlocks(long projectId, int dayOfWeek, int timeWindow) {
        int count = 0;
        Calendar calendar = Calendar.getInstance();
        for (SessionRecord session : store.sessions("1900-01-01", "2999-12-31", projectId)) {
            calendar.setTimeInMillis(session.startedAt);
            if (calendar.get(Calendar.DAY_OF_WEEK) == dayOfWeek && calendar.get(Calendar.HOUR_OF_DAY) / 3 == timeWindow) {
                count++;
            }
        }
        return count;
    }

    private long lastWorkedAt(long projectId) {
        return store.lastWorkedAt(projectId);
    }

    private long lastActivityAt(Project project) {
        if (project.counterProject) {
            List<CounterEvent> recent = store.recentCounterEvents(project.id, 1);
            return recent.isEmpty() ? 0L : recent.get(0).happenedAt;
        }
        return lastWorkedAt(project.id);
    }

    private void loadTimerState() {
        if (selectedProject == null) {
            running = false;
            currentMode = TimerMode.WORK;
        durationMs = 25L * MINUTE_MS;
        remainingMs = durationMs;
        finishAtWallMs = 0L;
        sessionStartedAt = 0L;
        timerDisplayStartedAtWallMs = 0L;
        AlarmScheduler.cancel(this);
        return;
        }
        SharedPreferences prefs = getSharedPreferences("timer", MODE_PRIVATE);
        long projectId = prefs.getLong("projectId", selectedProject.id);
        for (Project project : store.allProjects()) {
            if (project.id == projectId) {
                selectedProject = project;
                break;
            }
        }
        try {
            currentMode = TimerMode.valueOf(prefs.getString("mode", TimerMode.WORK.name()));
        } catch (IllegalArgumentException ignored) {
            currentMode = TimerMode.WORK;
        }
        durationMs = durationForCurrentMode();
        remainingMs = prefs.getLong("remainingMs", durationMs);
        running = prefs.getBoolean("running", false);
        finishAtWallMs = prefs.getLong("finishAtWallMs", 0L);
        sessionStartedAt = prefs.getLong("sessionStartedAt", 0L);
        timerDisplayStartedAtWallMs = prefs.getLong("timerDisplayStartedAtWallMs", 0L);
        if (running && finishAtWallMs > 0L) {
            remainingMs = Math.max(0L, finishAtWallMs - System.currentTimeMillis());
            finishAtMs = SystemClock.elapsedRealtime() + remainingMs;
            if (timerDisplayStartedAtWallMs <= 0L) {
                timerDisplayStartedAtWallMs = Math.max(0L, finishAtWallMs - durationMs);
            }
            if (remainingMs > 0L) {
                AlarmScheduler.schedule(this, finishAtWallMs);
            }
        } else {
            running = false;
            timerDisplayStartedAtWallMs = 0L;
        }
    }

    private void saveTimerState() {
        if (selectedProject == null) {
            getSharedPreferences("timer", MODE_PRIVATE)
                    .edit()
                    .putBoolean("running", false)
                    .putLong("projectId", -1L)
                    .apply();
            return;
        }
        getSharedPreferences("timer", MODE_PRIVATE)
                .edit()
                .putLong("projectId", selectedProject.id)
                .putString("mode", currentMode.name())
                .putBoolean("running", running)
                .putLong("durationMs", durationMs)
                .putLong("remainingMs", remainingMs)
                .putLong("finishAtWallMs", finishAtWallMs)
                .putLong("sessionStartedAt", sessionStartedAt)
                .putLong("timerDisplayStartedAtWallMs", timerDisplayStartedAtWallMs)
                .apply();
    }

    private void clearMetricCaches() {
        totalPomodoroCache.clear();
        countCache.clear();
        periodMinutesCache.clear();
    }

    private int totalPomodoros(long projectId) {
        Integer cached = totalPomodoroCache.get(projectId);
        if (cached != null) {
            return cached;
        }
        int value = store.totalPomodorosForProject(projectId);
        totalPomodoroCache.put(projectId, value);
        return value;
    }

    private int pomodorosOnDate(long projectId, String date) {
        return cachedCount(projectId + "|day|" + date, () -> store.pomodorosForProjectOnDate(projectId, date));
    }

    private int pomodorosBetween(long projectId, String startDate, String endDate) {
        return cachedCount(projectId + "|range|" + startDate + "|" + endDate, () -> store.pomodorosForProjectBetween(projectId, startDate, endDate));
    }

    private int totalCounter(long projectId) {
        return cachedCount(projectId + "|counterTotal", () -> store.totalCounterForProject(projectId));
    }

    private int counterBetween(long projectId, String startDate, String endDate) {
        return cachedCount(projectId + "|counter|" + startDate + "|" + endDate, () -> store.counterForProjectBetween(projectId, startDate, endDate));
    }

    private int totalUnits(Project project) {
        return project.counterProject ? totalCounter(project.id) : totalPomodoros(project.id);
    }

    private int unitsBetween(Project project, String startDate, String endDate) {
        return project.counterProject ? counterBetween(project.id, startDate, endDate) : pomodorosBetween(project.id, startDate, endDate);
    }

    private int unitsOnDate(Project project, String date) {
        return project.counterProject ? counterBetween(project.id, date, date) : pomodorosOnDate(project.id, date);
    }

    private int workMinutesBetween(long projectId, String startDate, String endDate) {
        Long key = projectId;
        Integer cached = periodMinutesCache.get(key);
        if (cached != null) {
            return cached;
        }
        int value = store.workMinutesForProjectBetween(projectId, startDate, endDate);
        periodMinutesCache.put(key, value);
        return value;
    }

    private int cachedCount(String key, CountLoader loader) {
        Integer cached = countCache.get(key);
        if (cached != null) {
            return cached;
        }
        int value = loader.load();
        countCache.put(key, value);
        return value;
    }

    private String homeCardText(Project project) {
        int done = totalUnits(project);
        return project.icon + " " + project.name.toUpperCase(Locale.US) + "\n" + done + " / " + goalLabel(project) + " " + unitLabel(project) + "\n" + planText(project);
    }

    private String projectProgressText(Project project) {
        if (project.counterProject) {
            int total = totalCounter(project.id);
            return counterProgressLine(project, total);
        }
        if (project.weeklyProject) {
            int weekDone = pomodorosBetween(project.id, currentWeekStart(), currentWeekEnd());
            return "This week " + weekDone + " / " + Math.max(0, project.weeklyTarget) + " blocks";
        }
        int done = totalPomodoros(project.id);
        return done + " / " + goalLabel(project) + " blocks complete";
    }

    private int projectCompletionPercent(Project project) {
        int done = project.weeklyProject ? unitsBetween(project, currentWeekStart(), currentWeekEnd()) : totalUnits(project);
        int target = project.weeklyProject ? Math.max(0, project.weeklyTarget) : Math.max(0, project.goalPomodoros);
        if (target <= 0) {
            return done > 0 ? 100 : 0;
        }
        return Math.min(100, Math.round(done * 100f / target));
    }

    private String weekProgressText(Project project) {
        int done = unitsBetween(project, currentWeekStart(), currentWeekEnd());
        int target;
        if (project.weeklyProject) {
            target = Math.max(0, project.weeklyTarget);
        } else {
            int remaining = project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - totalUnits(project));
            target = currentWeekTarget(project, remaining);
        }
        return "Week: " + done + "/" + target;
    }

    private String planText(Project project) {
        int done = totalUnits(project);
        int remaining = project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - done);
        int todayDone = unitsOnDate(project, dateKey(new Date()));
        int todayTarget = todayTarget(project, remaining);
        int weekly = currentWeekTarget(project, remaining);
        int weekDone = unitsBetween(project, currentWeekStart(), currentWeekEnd());
        int weekDue = currentWeekDueByToday(project, remaining);
        String dayStatus = todayTarget == 0 ? "Today: 0 due" : "Today: " + todayDone + "/" + todayTarget;
        if (project.counterProject) {
            if (project.goalPomodoros <= 0 || project.targetDate.length() == 0) {
                return dayStatus + " | Set goal and date";
            }
            return dayStatus + " | Week: " + weekDone + "/" + weekly + "\n" + paceStatus(weekDone, weekDue) + " | Need " + Math.max(0, project.goalPomodoros - done);
        }
        if (project.weeklyProject) {
            return dayStatus + " | Week: " + weekDone + "/" + weekly + "\n" + paceStatus(weekDone, weekDue) + " | Need " + Math.max(0, weekly - weekDone);
        }
        if (project.goalPomodoros <= 0 || project.targetDate.length() == 0) {
            return dayStatus + " | Set goal and date for plan";
        }
        return dayStatus + " | Week: " + weekDone + "/" + weekly + "\n" + paceStatus(weekDone, weekDue) + " | Need " + paceText(project, remaining, weekly);
    }

    private String counterProgressLine(Project project, int total) {
        if (project.goalPomodoros > 0) {
            return total + " / " + project.goalPomodoros + " " + unitLabel(project);
        }
        return total + " " + unitLabel(project) + " done";
    }

    private String counterLastGapLine(Project project) {
        List<CounterEvent> increases = store.recentCounterIncreases(project.id, 2);
        if (increases.isEmpty()) {
            return "No +1 yet";
        }
        String line = "Last +1 " + readableDate(increases.get(0).completedDate);
        if (increases.size() > 1) {
            line += " | Gap " + daysBetweenDates(increases.get(1).completedDate, increases.get(0).completedDate) + "d";
        }
        return line;
    }

    private String counterRecentText(Project project) {
        List<CounterEvent> events = store.recentCounterEvents(project.id, compactScreen() ? 4 : 5);
        if (events.isEmpty()) {
            return "Recent\nNo counter history yet";
        }
        StringBuilder builder = new StringBuilder("Recent");
        String previousPositiveDate = null;
        for (CounterEvent event : events) {
            builder.append("\n")
                    .append(readableDate(event.completedDate))
                    .append("  ")
                    .append(event.delta > 0 ? "+" : "")
                    .append(event.delta);
            if (event.delta > 0) {
                if (previousPositiveDate != null) {
                    builder.append("  ").append(daysBetweenDates(event.completedDate, previousPositiveDate)).append("d");
                }
                previousPositiveDate = event.completedDate;
            }
        }
        return builder.toString();
    }

    private String unitLabel(Project project) {
        if (project.counterProject) {
            return project.counterUnit;
        }
        return "blocks";
    }

    private String trendText(Project project) {
        String label = "Trend";
        List<Float> rates = weeklyCompletionRates(project);
        if (rates.size() < 2) {
            return label + " new";
        }
        float slope = completionSlope(rates);
        int percentPerWeek = Math.round(slope * 100f);
        if (Math.abs(percentPerWeek) < 5) {
            return label + " steady";
        }
        if (percentPerWeek > 0) {
            return label + " up +" + percentPerWeek + "%/wk";
        }
        return label + " down " + percentPerWeek + "%/wk";
    }

    private List<Integer> weeklyTrendScores(Project project) {
        List<Float> rates = weeklyCompletionRates(project);
        while (rates.size() > 5) {
            rates.remove(0);
        }
        List<Integer> scores = new ArrayList<>();
        for (float rate : rates) {
            scores.add(Math.max(0, Math.round(rate * 100f)));
        }
        return scores;
    }

    private List<String> weekTrendLabels(int count) {
        List<String> labels = new ArrayList<>();
        if (count <= 0) {
            return labels;
        }
        for (int i = 0; i < count; i++) {
            int weeksAgo = count - i - 1;
            labels.add(weeksAgo == 0 ? "now" : "-" + weeksAgo);
        }
        return labels;
    }

    private String projectTrendSummary(Project project, List<Integer> scores) {
        if (scores.isEmpty()) {
            return "No weekly trend yet\nFinish a few blocks\nThen check again";
        }
        int current = scores.get(scores.size() - 1);
        String direction = "steady";
        if (scores.size() >= 2) {
            int first = scores.get(0);
            int change = current - first;
            if (change >= 10) {
                direction = "improving";
            } else if (change <= -10) {
                direction = "slowing";
            }
        }
        String status;
        if (current >= 110) {
            status = "Ahead";
        } else if (current >= 90) {
            status = "On track";
        } else {
            status = "Behind";
        }
        return "This week " + current + "%\nTrend " + direction + "\n" + status;
    }

    private List<Float> weeklyCompletionRates(Project project) {
        List<Float> rates = new ArrayList<>();
        double weeklyTarget = plannedWeeklyTarget(project);
        if (weeklyTarget <= 0d) {
            return rates;
        }

        Date today = startOfDay(new Date());
        Date created = startOfDay(new Date(project.createdAt));
        Date limit = today;
        if (!project.weeklyProject && project.targetDate.length() > 0) {
            Date target = parseDate(project.targetDate);
            if (target != null && target.before(limit)) {
                limit = target;
            }
        }
        if (limit.before(created)) {
            return rates;
        }

        Calendar week = weekStartFor(created);
        while (!week.getTime().after(limit)) {
            Date weekStart = week.getTime();
            Calendar end = (Calendar) week.clone();
            end.add(Calendar.DATE, 6);
            Date weekEnd = end.getTime();
            Date activeStart = weekStart.before(created) ? created : weekStart;
            Date activeEnd = weekEnd.after(limit) ? limit : weekEnd;
            int activeDays = Math.max(0, (int) ((activeEnd.getTime() - activeStart.getTime()) / (24L * 60L * 60L * 1000L)) + 1);
            double expected = weeklyTarget * activeDays / 7d;
            if (expected > 0d) {
                int done = unitsBetween(project, dateKey(activeStart), dateKey(activeEnd));
                rates.add((float) (done / expected));
            }
            week.add(Calendar.DATE, 7);
        }

        while (rates.size() > 8) {
            rates.remove(0);
        }
        return rates;
    }

    private float completionSlope(List<Float> rates) {
        int n = rates.size();
        float meanX = (n - 1) / 2f;
        float meanY = 0f;
        for (float rate : rates) {
            meanY += rate;
        }
        meanY /= n;
        float numerator = 0f;
        float denominator = 0f;
        for (int i = 0; i < n; i++) {
            float x = i - meanX;
            numerator += x * (rates.get(i) - meanY);
            denominator += x * x;
        }
        return denominator == 0f ? 0f : numerator / denominator;
    }

    private double plannedWeeklyTarget(Project project) {
        if (project.weeklyProject) {
            return Math.max(0, project.weeklyTarget);
        }
        if (project.goalPomodoros <= 0 || project.targetDate.length() == 0) {
            return 0d;
        }
        Date target = parseDate(project.targetDate);
        if (target == null) {
            return 0d;
        }
        Date created = startOfDay(new Date(project.createdAt));
        int days = Math.max(1, (int) ((target.getTime() - created.getTime()) / (24L * 60L * 60L * 1000L)) + 1);
        return project.goalPomodoros / Math.max(1d, days / 7d);
    }

    private int completedBlocksInCurrentCycle() {
        if (selectedProject == null) {
            return 0;
        }
        int cycle = Math.max(1, selectedProject.longBreakEvery);
        int todayCount = pomodorosOnDate(selectedProject.id, dateKey(new Date()));
        if (currentMode == TimerMode.LONG_BREAK && todayCount > 0 && todayCount % cycle == 0) {
            return cycle;
        }
        return todayCount % cycle;
    }

    private ReportSummaryData allProjectsReportData() {
        ReportSummaryData data = new ReportSummaryData();
        int needed = 0;
        int done = 0;
        int onTrack = 0;
        int minutes = 0;
        int timeNeeded = 0;
        int neededByToday = 0;
        int doneByToday = 0;
        List<Project> active = store.projects(false);
        for (Project project : active) {
            int projectNeeded = reportTarget(project);
            int projectDone = unitsBetween(project, reportStart, reportEnd);
            int projectNeededByToday = reportTargetByToday(project);
            int projectDoneByToday = unitsBetween(project, reportStart, reportProgressDate());
            needed += projectNeeded;
            done += projectDone;
            neededByToday += projectNeededByToday;
            doneByToday += projectDoneByToday;
            if (!project.counterProject) {
                minutes += periodWorkMinutes(project.id);
            }
            if (projectNeededByToday == 0 || projectDoneByToday >= projectNeededByToday) {
                onTrack++;
            }
            int left = Math.max(0, projectNeeded - projectDone);
            if (!project.counterProject) {
                timeNeeded += left * project.focusMinutes;
            }
        }
        data.done = done;
        data.title = reportLabel;
        data.target = needed;
        data.remaining = Math.max(0, needed - done);
        data.percent = needed <= 0 ? (done > 0 ? 100 : 0) : Math.min(100, Math.round(done * 100f / needed));
        data.timeNeeded = formatHours(timeNeeded);
        data.projectLine = onTrack + " / " + active.size() + " projects on track";
        data.onTrack = doneByToday >= neededByToday;
        data.deadline = deadlineName();
        data.totalTime = formatHours(minutes);
        data.unitName = "items";
        return data;
    }

    private ReportSummaryData projectReportData() {
        ReportSummaryData data = new ReportSummaryData();
        int periodBlocks = unitsBetween(selectedProject, reportStart, reportEnd);
        int target = reportTarget(selectedProject);
        int remaining = Math.max(0, target - periodBlocks);
        int targetByToday = reportTargetByToday(selectedProject);
        int periodBlocksByToday = unitsBetween(selectedProject, reportStart, reportProgressDate());
        data.done = periodBlocks;
        data.title = selectedProject.name;
        data.target = target;
        data.remaining = remaining;
        data.percent = target <= 0 ? (periodBlocks > 0 ? 100 : 0) : Math.min(100, Math.round(periodBlocks * 100f / target));
        data.timeNeeded = selectedProject.counterProject ? "0m" : formatHours(remaining * selectedProject.focusMinutes);
        data.totalTime = selectedProject.counterProject ? "0m" : formatHours(periodWorkMinutes(selectedProject.id));
        data.projectLine = "";
        data.onTrack = periodBlocksByToday >= targetByToday;
        data.deadline = deadlineName();
        data.unitName = unitLabel(selectedProject);
        return data;
    }

    private String allProjectsReportText() {
        int needed = 0;
        int done = 0;
        int onTrack = 0;
        int minutes = 0;
        int timeNeeded = 0;
        int neededByToday = 0;
        int doneByToday = 0;
        List<Project> active = store.projects(false);
        for (Project project : active) {
            int projectNeeded = reportTarget(project);
            int projectDone = unitsBetween(project, reportStart, reportEnd);
            int projectNeededByToday = reportTargetByToday(project);
            int projectDoneByToday = unitsBetween(project, reportStart, reportProgressDate());
            needed += projectNeeded;
            done += projectDone;
            neededByToday += projectNeededByToday;
            doneByToday += projectDoneByToday;
            if (!project.counterProject) {
                minutes += periodWorkMinutes(project.id);
            }
            if (projectNeededByToday == 0 || projectDoneByToday >= projectNeededByToday) {
                onTrack++;
            }
            int left = Math.max(0, projectNeeded - projectDone);
            if (!project.counterProject) {
                timeNeeded += left * project.focusMinutes;
            }
        }
        int remaining = Math.max(0, needed - done);
        int percent = needed <= 0 ? (done > 0 ? 100 : 0) : Math.min(100, Math.round(done * 100f / needed));
        boolean track = doneByToday >= neededByToday;
        String[] left = new String[]{
                "▮ " + reportLabel,
                underlineFor("▮ " + reportLabel),
                done + "/" + needed + " blocks",
                percent + "% complete",
                "Projects " + onTrack + "/" + active.size(),
                "Total " + formatHours(minutes)
        };
        String[] right = new String[]{
                track ? "▮ ON TRACK" : "▮ BEHIND",
                underlineFor(track ? "▮ ON TRACK" : "▮ BEHIND"),
                "Need " + remaining,
                "By " + deadlineName(),
                "Time " + formatHours(timeNeeded),
                "Avg " + averageNeeded(remaining) + "/day"
        };
        return twoColumnText(left, right);
    }

    private String projectReportText() {
        int periodBlocks = unitsBetween(selectedProject, reportStart, reportEnd);
        int totalDone = totalUnits(selectedProject);
        StringBuilder builder = new StringBuilder();
        int target = reportTarget(selectedProject);
        int remaining = Math.max(0, target - periodBlocks);
        int percent = target <= 0 ? (periodBlocks > 0 ? 100 : 0) : Math.min(100, Math.round(periodBlocks * 100f / target));
        int minutes = selectedProject.counterProject ? 0 : periodWorkMinutes(selectedProject.id);
        int targetByToday = reportTargetByToday(selectedProject);
        int periodBlocksByToday = unitsBetween(selectedProject, reportStart, reportProgressDate());
        boolean track = periodBlocksByToday >= targetByToday;
        String[] left = new String[]{
                "▮ " + reportLabel,
                underlineFor("▮ " + reportLabel),
                periodBlocks + "/" + target + " blocks",
                percent + "% complete",
                "Total " + formatHours(minutes),
                ""
        };
        String[] right = new String[]{
                track ? "▮ ON TRACK" : "▮ BEHIND",
                underlineFor(track ? "▮ ON TRACK" : "▮ BEHIND"),
                "Need " + remaining,
                "By " + deadlineName(),
                "Time " + formatHours(remaining * selectedProject.focusMinutes),
                "Avg " + averageNeeded(remaining) + "/day"
        };
        return twoColumnText(left, right);
    }

    private String twoColumnText(String[] left, String[] right) {
        StringBuilder builder = new StringBuilder();
        int rows = Math.max(left.length, right.length);
        for (int i = 0; i < rows; i++) {
            String l = i < left.length ? left[i] : "";
            String r = i < right.length ? right[i] : "";
            builder.append(String.format(Locale.US, "%-17s %s", l, r));
            if (i < rows - 1) {
                builder.append("\n");
            }
        }
        return builder.toString();
    }

    private String underlineFor(String value) {
        int length = Math.max(10, value.length());
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < length; i++) {
            builder.append("─");
        }
        return builder.toString();
    }

    private ProjectStatus projectStatusForReport(Project project) {
        ProjectStatus status = new ProjectStatus();
        status.done = unitsBetween(project, reportStart, reportEnd);
        status.target = reportTarget(project);
        status.remaining = Math.max(0, status.target - status.done);
        status.percent = status.target <= 0 ? (status.done > 0 ? 100 : 0) : Math.min(100, Math.round(status.done * 100f / status.target));
        status.dueByToday = reportTargetByToday(project);
        status.doneByToday = unitsBetween(project, reportStart, reportProgressDate());
        status.statusText = paceStatus(status.doneByToday, status.dueByToday);
        return status;
    }

    private int todayTarget(Project project, int remaining) {
        double daily = recommendedDaily(project, remaining);
        if (daily <= 0d) {
            return 0;
        }
        if (daily >= 1d) {
            return Math.min(remaining, (int) Math.ceil(daily));
        }
        return blocksNeededForDays(project, remaining, 1);
    }

    private int currentWeekTarget(Project project, int remaining) {
        return blocksNeededForDays(project, remaining, 7);
    }

    private int currentWeekDueByToday(Project project, int remaining) {
        return blocksNeededForElapsedDays(project, remaining, daysElapsedInCurrentWeek(), 7);
    }

    private String paceStatus(int done, int due) {
        if (done > due) {
            return "Ahead by " + (done - due);
        }
        if (done < due) {
            return "Behind by " + (due - done);
        }
        return "On track";
    }

    private int reportTarget(Project project) {
        if (project.weeklyProject) {
            return blocksNeededForDays(project, project.weeklyTarget, daysInSelectedPeriod());
        }
        int done = totalUnits(project);
        int remaining = project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - done);
        return blocksNeededForDays(project, remaining, daysInSelectedPeriod());
    }

    private int reportTargetByToday(Project project) {
        if (project.weeklyProject) {
            return blocksNeededForDays(project, project.weeklyTarget, daysElapsedInSelectedPeriod());
        }
        int done = totalUnits(project);
        int remaining = project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - done);
        return blocksNeededForDays(project, remaining, daysElapsedInSelectedPeriod());
    }

    private int chartDailyTarget(Project project) {
        if (project.weeklyProject) {
            return blocksNeededForDays(project, project.weeklyTarget, 1);
        }
        int done = totalUnits(project);
        int remaining = project.goalPomodoros <= 0 ? 0 : Math.max(0, project.goalPomodoros - done);
        return blocksNeededForDays(project, remaining, 1);
    }

    private int chartDailyTargetAllProjects() {
        int target = 0;
        for (Project project : store.projects(false)) {
            target += chartDailyTarget(project);
        }
        return target;
    }

    private List<DailyRow> reportDailyRows() {
        if (reportProjectMode && selectedProject != null) {
            return selectedProject.counterProject
                    ? store.counterDailySummary(reportStart, reportEnd, selectedProject.id)
                    : store.dailySummary(reportStart, reportEnd, selectedProject.id);
        }
        Map<String, Integer> totals = new HashMap<>();
        for (DailyRow row : store.dailySummary(reportStart, reportEnd, null)) {
            totals.put(row.date, row.pomodoros);
        }
        for (DailyRow row : store.counterDailySummary(reportStart, reportEnd, null)) {
            totals.put(row.date, totals.containsKey(row.date) ? totals.get(row.date) + row.pomodoros : row.pomodoros);
        }
        List<DailyRow> rows = new ArrayList<>();
        Calendar day = calendarForDate(reportStart);
        Date end = parseDate(reportEnd);
        while (end == null || !day.getTime().after(end)) {
            String date = dateKey(day.getTime());
            Integer total = totals.get(date);
            if (total != null && total > 0) {
                rows.add(new DailyRow(date, total));
            }
            day.add(Calendar.DATE, 1);
        }
        return rows;
    }

    private int periodWorkMinutes(long projectId) {
        return workMinutesBetween(projectId, reportStart, reportEnd);
    }

    private String averageNeeded(int remaining) {
        return String.valueOf((int) Math.ceil(remaining / (double) Math.max(1, daysLeftInReport())));
    }

    private int daysLeftInReport() {
        Date today = startOfDay(new Date());
        Date start = parseDate(reportStart);
        Date end = parseDate(reportEnd);
        if (start == null || end == null) {
            return 1;
        }
        Date from = today.after(start) ? today : start;
        if (from.after(end)) {
            return 1;
        }
        return Math.max(1, (int) ((end.getTime() - from.getTime()) / (24L * 60L * 60L * 1000L)) + 1);
    }

    private String deadlineName() {
        Date end = parseDate(reportEnd);
        if (end == null) {
            return "end";
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(end);
        if ("THIS MONTH".equals(reportLabel)) {
            return "month end";
        }
        if ("CUSTOM".equals(reportLabel)) {
            return readableDate(reportEnd);
        }
        return dayName(calendar.get(Calendar.DAY_OF_WEEK));
    }

    private int daysInSelectedPeriod() {
        Date start = parseDate(reportStart);
        Date end = parseDate(reportEnd);
        if (start == null || end == null) {
            return 7;
        }
        long diff = end.getTime() - start.getTime();
        return Math.max(1, (int) (diff / (24L * 60L * 60L * 1000L)) + 1);
    }

    private String currentWeekStart() {
        Calendar start = Calendar.getInstance();
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        return dateKey(start.getTime());
    }

    private Calendar weekStartFor(Date date) {
        Calendar start = Calendar.getInstance();
        start.setTime(date);
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        return start;
    }

    private String currentWeekEnd() {
        Calendar end = Calendar.getInstance();
        end.setFirstDayOfWeek(weekStartDay());
        end.set(Calendar.DAY_OF_WEEK, weekStartDay());
        end.add(Calendar.DATE, 6);
        return dateKey(end.getTime());
    }

    private int daysElapsedInCurrentWeek() {
        Calendar start = Calendar.getInstance();
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        Date today = startOfDay(new Date());
        long diff = today.getTime() - startOfDay(start.getTime()).getTime();
        return Math.max(1, (int) (diff / (24L * 60L * 60L * 1000L)) + 1);
    }

    private int daysElapsedInSelectedPeriod() {
        Date today = startOfDay(new Date());
        Date start = parseDate(reportStart);
        Date end = parseDate(reportEnd);
        if (start == null || end == null) {
            return 1;
        }
        if (today.before(start)) {
            return 0;
        }
        Date through = today.after(end) ? end : today;
        long diff = through.getTime() - start.getTime();
        return Math.max(1, (int) (diff / (24L * 60L * 60L * 1000L)) + 1);
    }

    private String reportProgressDate() {
        Date today = startOfDay(new Date());
        Date start = parseDate(reportStart);
        Date end = parseDate(reportEnd);
        if (start == null || end == null) {
            return dateKey(today);
        }
        if (today.before(start)) {
            return reportStart;
        }
        if (today.after(end)) {
            return reportEnd;
        }
        return dateKey(today);
    }

    private String barChart(List<DailyRow> rows) {
        if (rows.isEmpty()) {
            return "No activity";
        }
        int max = 1;
        for (DailyRow row : rows) {
            max = Math.max(max, row.pomodoros);
        }
        StringBuilder builder = new StringBuilder();
        for (DailyRow row : rows) {
            builder.append(row.date.substring(5)).append(" ");
            int bars = Math.max(1, (int) Math.round(row.pomodoros * 10.0 / max));
            for (int i = 0; i < bars; i++) {
                builder.append("#");
            }
            builder.append(" ").append(row.pomodoros).append("\n");
        }
        return builder.toString().trim();
    }

    private String fullDailyChart(Long projectId) {
        List<DailyRow> rows = store.dailySummary(reportStart, reportEnd, projectId);
        int max = 1;
        for (DailyRow row : rows) {
            max = Math.max(max, row.pomodoros);
        }
        StringBuilder builder = new StringBuilder();
        Calendar day = calendarForDate(reportStart);
        Date endDate = parseDate(reportEnd);
        while (endDate == null || !day.getTime().after(endDate)) {
            String date = dateKey(day.getTime());
            int count = countForDate(rows, date);
            builder.append(date.substring(5)).append(" ");
            int bars = count == 0 ? 0 : Math.max(1, (int) Math.round(count * 8.0 / max));
            for (int i = 0; i < bars; i++) {
                builder.append("#");
            }
            builder.append(bars == 0 ? "-" : "").append(" ").append(count).append("\n");
            day.add(Calendar.DATE, 1);
            if (builder.length() > 420) {
                builder.append("...");
                break;
            }
        }
        return builder.toString().trim();
    }

    private int countForDate(List<DailyRow> rows, String date) {
        for (DailyRow row : rows) {
            if (row.date.equals(date)) {
                return row.pomodoros;
            }
        }
        return 0;
    }

    private String productivityText(Long projectId) {
        List<SessionRecord> sessions = store.sessions(reportStart, reportEnd, projectId);
        if (sessions.isEmpty()) {
            return "Most productive: no data yet";
        }
        int[] days = new int[8];
        int[] periods = new int[3];
        Calendar calendar = Calendar.getInstance();
        for (SessionRecord session : sessions) {
            calendar.setTimeInMillis(session.startedAt);
            days[calendar.get(Calendar.DAY_OF_WEEK)]++;
            int hour = calendar.get(Calendar.HOUR_OF_DAY);
            if (hour < 12) {
                periods[0]++;
            } else if (hour < 18) {
                periods[1]++;
            } else {
                periods[2]++;
            }
        }
        int bestDay = Calendar.MONDAY;
        for (int day = Calendar.SUNDAY; day <= Calendar.SATURDAY; day++) {
            if (days[day] > days[bestDay]) {
                bestDay = day;
            }
        }
        int bestPeriod = periods[1] >= periods[0] && periods[1] >= periods[2] ? 1 : (periods[0] >= periods[2] ? 0 : 2);
        return "Most productive: " + dayName(bestDay) + ", " + periodName(bestPeriod) +
                "\nDays " + compactDayBars(days) +
                "\nTime M:" + periods[0] + " A:" + periods[1] + " N:" + periods[2];
    }

    private String bestDayInsight(Long projectId) {
        List<SessionRecord> sessions = store.sessions("1900-01-01", "2999-12-31", projectId);
        if (sessions.isEmpty()) {
            return "Not enough blocks yet.\nFinish a few blocks first.";
        }
        int[] days = new int[8];
        Calendar calendar = Calendar.getInstance();
        for (SessionRecord session : sessions) {
            calendar.setTimeInMillis(session.startedAt);
            days[calendar.get(Calendar.DAY_OF_WEEK)]++;
        }
        int best = Calendar.MONDAY;
        for (int day = Calendar.SUNDAY; day <= Calendar.SATURDAY; day++) {
            if (days[day] > days[best]) {
                best = day;
            }
        }
        return dayName(best) + "\n" + (projectId == null ? "You complete the most blocks here." : "This project moves best here.");
    }

    private String bestTimeInsight(Long projectId) {
        List<SessionRecord> sessions = store.sessions("1900-01-01", "2999-12-31", projectId);
        if (sessions.isEmpty()) {
            return "No clear window yet.\nKeep building history.";
        }
        int[] windows = new int[8];
        Calendar calendar = Calendar.getInstance();
        for (SessionRecord session : sessions) {
            calendar.setTimeInMillis(session.startedAt);
            windows[calendar.get(Calendar.HOUR_OF_DAY) / 3]++;
        }
        int best = 0;
        for (int i = 1; i < windows.length; i++) {
            if (windows[i] > windows[best]) {
                best = i;
            }
        }
        return timeWindowName(best) + "\n" + timeWindowRange(best);
    }

    private String rhythmInsight(Long projectId) {
        List<SessionRecord> sessions = store.sessions("1900-01-01", "2999-12-31", projectId);
        if (sessions.size() < 4) {
            return "A rhythm will appear soon.\nFinish a few more blocks.";
        }
        int[] days = new int[8];
        Calendar calendar = Calendar.getInstance();
        for (SessionRecord session : sessions) {
            calendar.setTimeInMillis(session.startedAt);
            days[calendar.get(Calendar.DAY_OF_WEEK)]++;
        }
        int early = days[Calendar.MONDAY] + days[Calendar.TUESDAY] + days[Calendar.WEDNESDAY];
        int late = days[Calendar.THURSDAY] + days[Calendar.FRIDAY] + days[Calendar.SATURDAY] + days[Calendar.SUNDAY];
        if (early >= late) {
            return projectId == null ? "You are strongest early week.\nPlan hard blocks before Thursday." : "This project is strongest early week.\nProtect time before Thursday.";
        }
        return projectId == null ? "You build momentum late week.\nKeep space near the weekend." : "This project moves later in the week.\nSchedule it near your stronger days.";
    }

    private String timeWindowName(int index) {
        switch (index) {
            case 0:
                return "Late night";
            case 1:
                return "Pre-dawn";
            case 2:
                return "Early morning";
            case 3:
                return "Late morning";
            case 4:
                return "Afternoon";
            case 5:
                return "Late afternoon";
            case 6:
                return "Evening";
            case 7:
            default:
                return "Night";
        }
    }

    private String timeWindowRange(int index) {
        switch (index) {
            case 0:
                return "12 AM to 3 AM";
            case 1:
                return "3 AM to 6 AM";
            case 2:
                return "6 AM to 9 AM";
            case 3:
                return "9 AM to 12 PM";
            case 4:
                return "12 PM to 3 PM";
            case 5:
                return "3 PM to 6 PM";
            case 6:
                return "6 PM to 9 PM";
            case 7:
            default:
                return "9 PM to 12 AM";
        }
    }

    private String compactDayBars(int[] counts) {
        int[] order = weekOrder();
        StringBuilder builder = new StringBuilder();
        for (int day : order) {
            if (builder.length() > 0) {
                builder.append(" ");
            }
            builder.append(dayName(day).substring(0, 2)).append(":").append(counts[day]);
        }
        return builder.toString();
    }

    private int[] weekOrder() {
        int[] result = new int[7];
        int start = weekStartDay();
        for (int i = 0; i < 7; i++) {
            result[i] = ((start - Calendar.SUNDAY + i) % 7) + Calendar.SUNDAY;
        }
        return result;
    }

    private String periodName(int index) {
        if (index == 0) {
            return "morning";
        }
        if (index == 1) {
            return "afternoon";
        }
        return "night";
    }

    private int blocksNeededByToday(Project project, int remaining) {
        return blocksNeededForDays(project, remaining, 1);
    }

    private int blocksNeededForDays(Project project, int remaining, int days) {
        if (project.weeklyProject) {
            return weeklyTargetForDays(project, days);
        }
        if (project.targetDate.length() == 0 || remaining <= 0 || days <= 0) {
            return 0;
        }
        double daily = recommendedDaily(project, remaining);
        int needed = daily >= 1d ? (int) Math.ceil(daily * days) : (int) Math.floor(daily * days);
        return Math.min(remaining, Math.max(0, needed));
    }

    private int blocksNeededForElapsedDays(Project project, int remaining, int elapsedDays, int totalDays) {
        if (project.weeklyProject) {
            int periodTarget = weeklyTargetForDays(project, totalDays);
            if (periodTarget <= 0 || elapsedDays <= 0) {
                return 0;
            }
            double daily = recommendedDaily(project, project.weeklyTarget);
            int due = daily >= 1d ? (int) Math.ceil(daily * elapsedDays) : (int) Math.floor(daily * elapsedDays);
            return Math.min(periodTarget, Math.max(0, due));
        }
        int periodTarget = blocksNeededForDays(project, remaining, totalDays);
        if (periodTarget <= 0 || elapsedDays <= 0) {
            return 0;
        }
        double daily = recommendedDaily(project, remaining);
        int due = daily >= 1d ? (int) Math.ceil(daily * elapsedDays) : (int) Math.floor(daily * elapsedDays);
        return Math.min(periodTarget, Math.max(0, due));
    }

    private double recommendedDaily(Project project, int remaining) {
        if (project.weeklyProject) {
            return Math.max(0, project.weeklyTarget) / 7d;
        }
        if (project.targetDate.length() == 0 || remaining <= 0) {
            return 0d;
        }
        long days = Math.max(1, daysUntil(project.targetDate));
        return remaining / (double) days;
    }

    private int weeklyTargetForDays(Project project, int days) {
        if (project.weeklyTarget <= 0 || days <= 0) {
            return 0;
        }
        double daily = project.weeklyTarget / 7d;
        int needed = daily >= 1d ? (int) Math.ceil(daily * days) : (int) Math.floor(daily * days);
        return Math.max(0, needed);
    }

    private String paceText(Project project, int remaining, int weekly) {
        double daily = recommendedDaily(project, remaining);
        if (daily <= 0d) {
            return "0/week";
        }
        if (daily >= 1d) {
            return (int) Math.ceil(daily) + "/day, " + weekly + "/week";
        }
        int daysPerBlock = Math.max(1, (int) Math.ceil(1d / daily));
        return "1/" + daysPerBlock + " days";
    }

    private long daysUntil(String targetDate) {
        Date target = parseDate(targetDate);
        if (target == null) {
            return 1;
        }
        long diff = target.getTime() - startOfDay(new Date()).getTime();
        return Math.max(1, (diff / (24L * 60L * 60L * 1000L)) + 1);
    }

    private String daysLeftLabel(Project project) {
        if (project.weeklyProject) {
            return project.weeklyTarget + "/week";
        }
        if (project.targetDate.length() == 0) {
            return "No date";
        }
        long days = daysUntil(project.targetDate);
        return days == 1 ? "1 day" : days + " days";
    }

    private void setReportToCurrentWeek() {
        Calendar start = Calendar.getInstance();
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DATE, 6);
        reportStart = dateKey(start.getTime());
        reportEnd = dateKey(end.getTime());
        reportLabel = "THIS WEEK";
    }

    private void setReportToLastWeek() {
        Calendar start = Calendar.getInstance();
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        start.add(Calendar.DATE, -7);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DATE, 6);
        reportStart = dateKey(start.getTime());
        reportEnd = dateKey(end.getTime());
        reportLabel = "LAST WEEK";
    }

    private void setReportToCurrentMonth() {
        Calendar start = Calendar.getInstance();
        start.set(Calendar.DAY_OF_MONTH, 1);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.MONTH, 1);
        end.add(Calendar.DATE, -1);
        reportStart = dateKey(start.getTime());
        reportEnd = dateKey(end.getTime());
        reportLabel = "THIS MONTH";
    }

    private Date startOfDay(Date date) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }

    private long durationForCurrentMode() {
        switch (currentMode) {
            case SHORT_BREAK:
                return Math.max(1, selectedProject.breakMinutes) * (long) MINUTE_MS;
            case LONG_BREAK:
                return Math.max(1, selectedProject.longBreakMinutes) * (long) MINUTE_MS;
            case WORK:
            default:
                return Math.max(1, selectedProject.focusMinutes) * (long) MINUTE_MS;
        }
    }

    private long nextRefreshDelay() {
        if (!running) {
            return 1000L;
        }
        long now = System.currentTimeMillis();
        long timeLeft = finishAtWallMs > 0L ? Math.max(0L, finishAtWallMs - now) : Math.max(0L, remainingMs);
        if (timeLeft <= 1000L) {
            return 250L;
        }
        if (timeLeft <= MINUTE_MS) {
            return Math.min(1000L, timeLeft);
        }
        long startedAt = timerDisplayStartedAtWallMs <= 0L ? System.currentTimeMillis() : timerDisplayStartedAtWallMs;
        long refreshDelay = now - startedAt < 10_000L ? 1000L : globalRefreshMinutes() * (long) MINUTE_MS;
        long untilFinalMinute = Math.max(250L, timeLeft - MINUTE_MS);
        return Math.min(refreshDelay, untilFinalMinute);
    }

    private boolean shouldAutoRender() {
        if (buttonTouchActive) {
            return false;
        }
        if (screen == Screen.PROJECT_FORM || screen == Screen.DATE_STEPPER) {
            return false;
        }
        return screen == Screen.TIMER || running;
    }

    private String modeText() {
        switch (currentMode) {
            case SHORT_BREAK:
                return "Short Break";
            case LONG_BREAK:
                return "Long Break";
            case WORK:
            default:
                return "Focus";
        }
    }

    private String progressText(float progress) {
        if (progress < 0.10f) {
            return "Just started";
        }
        if (progress < 0.40f) {
            return "Getting going";
        }
        if (progress < 0.65f) {
            return "About halfway";
        }
        if (progress < 0.90f) {
            return "Mostly done";
        }
        return "Almost complete";
    }

    private String goalLabel(Project project) {
        if (project.weeklyProject) {
            return project.weeklyTarget + "/week";
        }
        return project.goalPomodoros <= 0 ? "No goal" : String.valueOf(project.goalPomodoros);
    }

    private String trialText() {
        if (!BuildConfig.TRIAL_BUILD) {
            return "";
        }
        int daysLeft = trialDaysLeft();
        return daysLeft <= 0 ? "Trial ended" : "Trial: " + daysLeft + " days left";
    }

    private String dailyQuote() {
        Calendar calendar = Calendar.getInstance();
        int seed = dateKey(calendar.getTime()).hashCode();
        seed ^= (seed << 13);
        seed ^= (seed >>> 17);
        seed ^= (seed << 5);
        int mixed = seed + quoteOffset;
        int index = ((mixed % Quotes.ALL.length) + Quotes.ALL.length) % Quotes.ALL.length;
        return Quotes.ALL[index];
    }

    private int globalRefreshMinutes() {
        return getSharedPreferences("settings", MODE_PRIVATE).getInt("refreshMinutes", 2);
    }

    private int weekStartDay() {
        return getSharedPreferences("settings", MODE_PRIVATE).getInt("weekStartDay", Calendar.MONDAY);
    }

    private String dayName(int day) {
        switch (day) {
            case Calendar.SUNDAY:
                return "Sunday";
            case Calendar.MONDAY:
                return "Monday";
            case Calendar.TUESDAY:
                return "Tuesday";
            case Calendar.WEDNESDAY:
                return "Wednesday";
            case Calendar.THURSDAY:
                return "Thursday";
            case Calendar.FRIDAY:
                return "Friday";
            case Calendar.SATURDAY:
            default:
                return "Saturday";
        }
    }

    private String presetName(Project project) {
        if (project.focusMinutes == 15 && project.breakMinutes == 5 && project.longBreakMinutes == 15) {
            return "Light Focus 15/5/15";
        }
        if (project.focusMinutes == 25 && project.breakMinutes == 5 && project.longBreakMinutes == 15) {
            return "Deep Focus 25/5/15";
        }
        return "Custom";
    }

    private void showPresetDialog() {
        String[] choices = new String[]{"Light Focus 15/5/15", "Deep Focus 25/5/15", "Custom"};
        new AlertDialog.Builder(this)
                .setTitle("Preset")
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        updateSelectedProject(15, 5, 15, selectedProject.longBreakEvery, selectedProject.goalPomodoros, selectedProject.targetDate, selectedProject.autoStartNext, selectedProject.soundEnabled);
                    } else if (which == 1) {
                        updateSelectedProject(25, 5, 15, selectedProject.longBreakEvery, selectedProject.goalPomodoros, selectedProject.targetDate, selectedProject.autoStartNext, selectedProject.soundEnabled);
                    } else {
                        openProjectForm(selectedProject);
                    }
                })
                .show();
    }

    private void showGlobalRefreshDialog() {
        editNumber("Screen refresh", "How often the timer text and visual update while running, in minutes.", 1, 30, globalRefreshMinutes(), value -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("refreshMinutes", value).apply();
            render();
        });
    }

    private void showWeekStartDialog() {
        String[] labels = new String[]{"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
        int[] values = new int[]{Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY};
        int checked = 1;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == weekStartDay()) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Week starts")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("weekStartDay", values[which]).apply();
                    setReportToCurrentWeek();
                    dialog.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmArchiveProject() {
        boolean archive = !selectedProject.archived;
        new AlertDialog.Builder(this)
                .setTitle(archive ? "Mark complete?" : "Restore project?")
                .setMessage(archive ? "This moves the project to Archived Projects. History stays available." : "This moves the project back to Active Projects.")
                .setPositiveButton(archive ? "Complete" : "Restore", (dialog, which) -> {
                    importantHaptic();
                    store.setArchived(selectedProject.id, archive);
                    showArchived = archive;
                    projectPage = 0;
                    loadProjects();
                    screen = Screen.HOME;
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteProject() {
        new AlertDialog.Builder(this)
                .setTitle("Delete project?")
                .setMessage("This permanently removes the project and its block history.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    importantHaptic();
                    store.deleteProject(selectedProject.id);
                    projectPage = 0;
                    loadProjects();
                    selectedProject = projects.isEmpty() ? null : selectedProject;
                    screen = Screen.HOME;
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void switchArchiveTab(boolean archived) {
        showArchived = archived;
        projectPage = 0;
        loadProjects();
        render();
    }

    private void toggleSmartHome() {
        getSharedPreferences("settings", MODE_PRIVATE)
                .edit()
                .putBoolean("smartHome", !smartHomeEnabled())
                .apply();
        projectPage = 0;
        render();
    }

    private boolean smartHomeEnabled() {
        return getSharedPreferences("settings", MODE_PRIVATE).getBoolean("smartHome", true);
    }

    private int buttonFeedbackMode() {
        return getSharedPreferences("settings", MODE_PRIVATE).getInt("buttonFeedback", 2);
    }

    private String buttonFeedbackLabel() {
        int mode = buttonFeedbackMode();
        if (mode == 0) {
            return "Off";
        }
        if (mode == 1) {
            return "Touch on every button";
        }
        return "Important actions only";
    }

    private void cycleButtonFeedback() {
        int next = (buttonFeedbackMode() + 1) % 3;
        getSharedPreferences("settings", MODE_PRIVATE)
                .edit()
                .putInt("buttonFeedback", next)
                .apply();
        render();
    }

    private void importantHaptic() {
        if (buttonFeedbackMode() == 2) {
            root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    private void toggleSelectedProjectPinned() {
        selectedProject = new Project(
                selectedProject.id,
                selectedProject.name,
                selectedProject.icon,
                selectedProject.focusMinutes,
                selectedProject.breakMinutes,
                selectedProject.longBreakMinutes,
                selectedProject.longBreakEvery,
                selectedProject.goalPomodoros,
                selectedProject.targetDate,
                selectedProject.weeklyProject,
                selectedProject.weeklyTarget,
                selectedProject.counterProject,
                selectedProject.counterUnit,
                selectedProject.autoStartNext,
                selectedProject.soundEnabled,
                selectedProject.createdAt,
                selectedProject.archived,
                !selectedProject.pinnedHome,
                selectedProject.priority
        );
        store.updateProject(selectedProject);
        loadProjectsKeepingSelection();
        projectPage = 0;
        render();
    }

    private void editProjectNumber(String title, String message, int min, int max, int current, IntChange change) {
        editNumber(title, message, min, max, current, value -> {
            change.onChange(value);
            render();
        });
    }

    private void editNumber(String title, String message, int min, int max, int current, IntChange change) {
        EditText input = numberInput("", String.valueOf(current));
        input.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> change.onChange(Math.max(min, Math.min(max, boundedInt(input, min, max, current)))))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editProjectPriority() {
        editProjectNumber("Priority", "5 is highest. 1 is lowest.", 1, 5, selectedProject.priority, value -> {
            selectedProject = new Project(
                    selectedProject.id,
                    selectedProject.name,
                    selectedProject.icon,
                    selectedProject.focusMinutes,
                    selectedProject.breakMinutes,
                    selectedProject.longBreakMinutes,
                    selectedProject.longBreakEvery,
                    selectedProject.goalPomodoros,
                    selectedProject.targetDate,
                    selectedProject.weeklyProject,
                    selectedProject.weeklyTarget,
                    selectedProject.counterProject,
                    selectedProject.counterUnit,
                    selectedProject.autoStartNext,
                    selectedProject.soundEnabled,
                    selectedProject.createdAt,
                    selectedProject.archived,
                    selectedProject.pinnedHome,
                    value
            );
            store.updateProject(selectedProject);
            loadProjectsKeepingSelection();
        });
    }

    private void updateSelectedProject(int focus, int rest, int longRest, int every, int goal, String target, boolean autoStart, boolean sound) {
        selectedProject = new Project(selectedProject.id, selectedProject.name, selectedProject.icon, focus, rest, longRest, every, goal, target, selectedProject.weeklyProject, selectedProject.weeklyTarget, selectedProject.counterProject, selectedProject.counterUnit, autoStart, sound, selectedProject.createdAt, selectedProject.archived, selectedProject.pinnedHome, selectedProject.priority);
        store.updateProject(selectedProject);
        loadProjectsKeepingSelection();
        resetTimerForProject();
    }

    private void loadProjectsKeepingSelection() {
        long id = selectedProject.id;
        projects = store.projects();
        for (Project project : projects) {
            if (project.id == id) {
                selectedProject = project;
                return;
            }
        }
    }

    private void addSettingButton(String label, String value, View.OnClickListener listener) {
        Button button = secondaryButton(label + "\n" + value);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setOnClickListener(listener);
        root.addView(button, fixedButtonHeight(settingsButtonHeightDp()));
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showDataDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Data")
                .setItems(new String[]{"Export all data", "Import data", "Load sample data"}, (dialog, which) -> {
                    if (which == 0) {
                        showExportDialog();
                    } else if (which == 1) {
                        showImportDialog();
                    } else {
                        confirmSampleData();
                    }
                })
                .show();
    }

    private void exportDataToClipboard() {
        importantHaptic();
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("PomoBlock data", exportText()));
            toast("Export copied");
        } else {
            toast("Copy failed");
        }
    }

    private void importDataFromClipboard() {
        importantHaptic();
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null || clipboard.getPrimaryClip().getItemCount() == 0) {
            toast("Clipboard empty");
            return;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(this);
        try {
            ImportBundle bundle = parseImportText(text == null ? "" : text.toString());
            store.replaceAll(bundle.projects, bundle.sessions, bundle.counterEvents);
            getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("weekStartDay", bundle.weekStartDay).apply();
            loadProjects();
            resetTimerForProject();
            screen = Screen.HOME;
            toast("Import complete");
            render();
        } catch (JSONException | IllegalArgumentException ex) {
            toast("Import failed");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void confirmSampleData() {
        new AlertDialog.Builder(this)
                .setTitle("Load sample data?")
                .setMessage("This replaces current projects and history with demo timer, weekly, and counter projects so you can evaluate reports.")
                .setPositiveButton("Load", (dialog, which) -> {
                    loadSampleData();
                    loadProjects();
                    showArchived = false;
                    projectPage = 0;
                    reportProjectMode = false;
                    setReportToCurrentWeek();
                    screen = Screen.REPORT;
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadSampleData() {
        long now = System.currentTimeMillis();
        Calendar start = Calendar.getInstance();
        start.setFirstDayOfWeek(weekStartDay());
        start.set(Calendar.DAY_OF_WEEK, weekStartDay());
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        String target = dateKey(offsetDate(start, 45));
        List<Project> sampleProjects = new ArrayList<>();
        sampleProjects.add(new Project(1, "Deep Work", "■", 25, 5, 15, 4, 120, target, false, 0, false, "times", false, true, now - 28L * 24L * 60L * 60L * 1000L, false, true, 5));
        sampleProjects.add(new Project(2, "Writing", "◆", 15, 5, 15, 4, 80, target, false, 0, false, "times", false, true, now - 21L * 24L * 60L * 60L * 1000L, false, false, 4));
        sampleProjects.add(new Project(3, "Study", "▲", 25, 5, 20, 4, 0, "", true, 7, false, "times", false, true, now - 35L * 24L * 60L * 60L * 1000L, false, false, 3));
        sampleProjects.add(new Project(4, "Visits", "⌂", 15, 5, 15, 4, 10, target, false, 0, true, "visits", false, false, now - 30L * 24L * 60L * 60L * 1000L, false, false, 2));
        List<SessionRecord> sessions = new ArrayList<>();
        List<CounterEvent> counterEvents = new ArrayList<>();
        long id = 1;
        int[][] plan = new int[][]{
                {0, 1, 9, 25}, {0, 1, 10, 25}, {0, 2, 14, 15},
                {1, 1, 9, 25}, {1, 2, 15, 15}, {1, 3, 21, 25},
                {2, 1, 10, 25}, {2, 1, 11, 25}, {2, 2, 16, 15}, {2, 3, 20, 25},
                {3, 2, 9, 15}, {3, 3, 19, 25},
                {4, 1, 8, 25}, {4, 1, 9, 25}, {4, 2, 13, 15},
                {-7, 1, 9, 25}, {-7, 2, 14, 15}, {-6, 3, 21, 25},
                {-5, 1, 10, 25}, {-5, 2, 15, 15}, {-4, 1, 8, 25}, {-4, 3, 20, 25},
                {-3, 2, 11, 15}, {-2, 1, 9, 25}, {-2, 1, 10, 25}
        };
        for (int[] item : plan) {
            Calendar session = (Calendar) start.clone();
            session.add(Calendar.DATE, item[0]);
            session.set(Calendar.HOUR_OF_DAY, item[2]);
            session.set(Calendar.MINUTE, 0);
            long started = session.getTimeInMillis();
            long ended = started + item[3] * (long) MINUTE_MS;
            sessions.add(new SessionRecord(id++, item[1], started, ended, dateKey(new Date(ended)), item[3], "", ""));
        }
        long counterId = 1;
        int[] counterDays = new int[]{-28, -21, -15, -8, -2};
        for (int dayOffset : counterDays) {
            Calendar event = (Calendar) start.clone();
            event.add(Calendar.DATE, dayOffset);
            event.set(Calendar.HOUR_OF_DAY, 10);
            long happenedAt = event.getTimeInMillis();
            counterEvents.add(new CounterEvent(counterId++, 4, happenedAt, dateKey(new Date(happenedAt)), 1));
        }
        store.replaceAll(sampleProjects, sessions, counterEvents);
    }

    private Date offsetDate(Calendar start, int days) {
        Calendar copy = (Calendar) start.clone();
        copy.add(Calendar.DATE, days);
        return copy.getTime();
    }

    private void showExportDialog() {
        EditText output = input("", exportText());
        output.setSingleLine(false);
        output.setMinLines(10);
        output.setGravity(Gravity.TOP | Gravity.START);
        output.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("Export data")
                .setMessage("Copy this text and keep it somewhere safe.")
                .setView(output)
                .setPositiveButton("Copy", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("PomoBlock data", output.getText().toString()));
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showImportDialog() {
        EditText input = input("", "");
        input.setSingleLine(false);
        input.setMinLines(10);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("Import data")
                .setMessage("Paste exported PomoBlock text here. This replaces current local projects and history.")
                .setView(input)
                .setPositiveButton("Review", (dialog, which) -> {
                    try {
                        ImportBundle bundle = parseImportText(input.getText().toString());
                        confirmImport(bundle);
                    } catch (JSONException | IllegalArgumentException ex) {
                        showMessage("Import failed", "The pasted text was not recognized as PomoBlock export data.");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmImport(ImportBundle bundle) {
        int archived = 0;
        long first = Long.MAX_VALUE;
        long last = 0L;
        for (Project project : bundle.projects) {
            if (project.archived) {
                archived++;
            }
        }
        for (SessionRecord session : bundle.sessions) {
            first = Math.min(first, session.startedAt);
            last = Math.max(last, session.endedAt);
        }
        for (CounterEvent event : bundle.counterEvents) {
            first = Math.min(first, event.happenedAt);
            last = Math.max(last, event.happenedAt);
        }
        String range = bundle.sessions.isEmpty() && bundle.counterEvents.isEmpty()
                ? "No sessions"
                : dateKey(new Date(first)) + " to " + dateKey(new Date(last));
        new AlertDialog.Builder(this)
                .setTitle("Import preview")
                .setMessage(
                        "Projects: " + bundle.projects.size() + "\n" +
                                "Archived: " + archived + "\n" +
                                "Blocks: " + bundle.sessions.size() + "\n" +
                                "Counters: " + bundle.counterEvents.size() + "\n" +
                                "Dates: " + range + "\n\n" +
                                "Importing replaces current local data."
                )
                .setPositiveButton("Import", (dialog, which) -> {
                    store.replaceAll(bundle.projects, bundle.sessions, bundle.counterEvents);
                    getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("weekStartDay", bundle.weekStartDay).apply();
                    loadProjects();
                    resetTimerForProject();
                    screen = Screen.HOME;
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String exportText() {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "PomoBlock");
            root.put("version", 1);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("weekStartDay", weekStartDay());
            JSONArray projectArray = new JSONArray();
            for (Project project : store.allProjects()) {
                JSONObject item = new JSONObject();
                item.put("id", project.id);
                item.put("name", project.name);
                item.put("icon", project.icon);
                item.put("focusMinutes", project.focusMinutes);
                item.put("breakMinutes", project.breakMinutes);
                item.put("longBreakMinutes", project.longBreakMinutes);
                item.put("longBreakEvery", project.longBreakEvery);
                item.put("goalPomodoros", project.goalPomodoros);
                item.put("targetDate", project.targetDate);
                item.put("weeklyProject", project.weeklyProject);
                item.put("weeklyTarget", project.weeklyTarget);
                item.put("counterProject", project.counterProject);
                item.put("counterUnit", project.counterUnit);
                item.put("autoStartNext", project.autoStartNext);
                item.put("soundEnabled", project.soundEnabled);
                item.put("createdAt", project.createdAt);
                item.put("archived", project.archived);
                item.put("pinnedHome", project.pinnedHome);
                item.put("priority", project.priority);
                projectArray.put(item);
            }
            root.put("projects", projectArray);
            JSONArray sessionArray = new JSONArray();
            for (SessionRecord session : store.allSessions()) {
                JSONObject item = new JSONObject();
                item.put("id", session.id);
                item.put("projectId", session.projectId);
                item.put("startedAt", session.startedAt);
                item.put("endedAt", session.endedAt);
                item.put("completedDate", session.completedDate);
                item.put("workMinutes", session.workMinutes);
                item.put("mood", session.mood);
                item.put("note", session.note);
                sessionArray.put(item);
            }
            root.put("sessions", sessionArray);
            JSONArray counterArray = new JSONArray();
            for (CounterEvent event : store.allCounterEvents()) {
                JSONObject item = new JSONObject();
                item.put("id", event.id);
                item.put("projectId", event.projectId);
                item.put("happenedAt", event.happenedAt);
                item.put("completedDate", event.completedDate);
                item.put("delta", event.delta);
                counterArray.put(item);
            }
            root.put("counterEvents", counterArray);
            return "PomoBlock export\n" +
                    "Projects: " + projectArray.length() + "\n" +
                    "Blocks: " + sessionArray.length() + "\n" +
                    "Counters: " + counterArray.length() + "\n" +
                    "Copy everything below when moving phones.\n\n" +
                    "POMO_BLOCKS_DATA:" + root;
        } catch (JSONException ex) {
            return "PomoBlock export failed";
        }
    }

    private ImportBundle parseImportText(String text) throws JSONException {
        int marker = text.indexOf("POMO_BLOCKS_DATA:");
        String payload = marker >= 0 ? text.substring(marker + "POMO_BLOCKS_DATA:".length()).trim() : text.trim();
        JSONObject root = new JSONObject(payload);
        JSONArray projectArray = root.getJSONArray("projects");
        JSONArray sessionArray = root.getJSONArray("sessions");
        JSONArray counterArray = root.optJSONArray("counterEvents");
        List<Project> importedProjects = new ArrayList<>();
        List<SessionRecord> importedSessions = new ArrayList<>();
        List<CounterEvent> importedCounterEvents = new ArrayList<>();
        for (int i = 0; i < projectArray.length(); i++) {
            JSONObject item = projectArray.getJSONObject(i);
            importedProjects.add(new Project(
                    item.getLong("id"),
                    item.getString("name"),
                    item.optString("icon", "■"),
                    item.getInt("focusMinutes"),
                    item.getInt("breakMinutes"),
                    item.getInt("longBreakMinutes"),
                    item.getInt("longBreakEvery"),
                    item.getInt("goalPomodoros"),
                    item.optString("targetDate", ""),
                    item.optBoolean("weeklyProject", false),
                    item.optInt("weeklyTarget", 0),
                    item.optBoolean("counterProject", false),
                    item.optString("counterUnit", "times"),
                    item.optBoolean("autoStartNext", false),
                    item.optBoolean("soundEnabled", true),
                    item.optLong("createdAt", System.currentTimeMillis()),
                    item.optBoolean("archived", false),
                    item.optBoolean("pinnedHome", false),
                    item.optInt("priority", 3)
            ));
        }
        for (int i = 0; i < sessionArray.length(); i++) {
            JSONObject item = sessionArray.getJSONObject(i);
                importedSessions.add(new SessionRecord(
                    item.getLong("id"),
                    item.getLong("projectId"),
                    item.getLong("startedAt"),
                    item.getLong("endedAt"),
                    item.getString("completedDate"),
                    item.getInt("workMinutes"),
                    item.optString("mood", ""),
                    item.optString("note", "")
            ));
        }
        if (counterArray != null) {
            for (int i = 0; i < counterArray.length(); i++) {
                JSONObject item = counterArray.getJSONObject(i);
                importedCounterEvents.add(new CounterEvent(
                        item.getLong("id"),
                        item.getLong("projectId"),
                        item.getLong("happenedAt"),
                        item.getString("completedDate"),
                        item.getInt("delta")
                ));
            }
        }
        if (importedProjects.isEmpty()) {
            throw new IllegalArgumentException("No projects");
        }
        return new ImportBundle(importedProjects, importedSessions, importedCounterEvents, root.optInt("weekStartDay", Calendar.MONDAY));
    }

    private boolean isTrialExpired() {
        return BuildConfig.TRIAL_BUILD && trialDaysLeft() <= 0;
    }

    private int trialDaysLeft() {
        long firstLaunch = trialFirstLaunchAt();
        long elapsedMs = Math.max(0L, System.currentTimeMillis() - firstLaunch);
        int elapsedDays = (int) (elapsedMs / (24L * 60L * 60L * 1000L));
        return Math.max(0, BuildConfig.TRIAL_DAYS - elapsedDays);
    }

    private long trialFirstLaunchAt() {
        SharedPreferences prefs = getSharedPreferences("trial", MODE_PRIVATE);
        long firstLaunch = prefs.getLong("firstLaunchAt", 0L);
        if (firstLaunch == 0L) {
            firstLaunch = System.currentTimeMillis();
            prefs.edit().putLong("firstLaunchAt", firstLaunch).apply();
        }
        return firstLaunch;
    }

    private String formatTime(long ms) {
        long totalSeconds = Math.max(0L, ms / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    private String formatHours(int minutes) {
        int hours = minutes / 60;
        int mins = minutes % 60;
        return hours == 0 ? mins + "m" : hours + "h " + mins + "m";
    }

    private String dateKey(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date);
    }

    private String readableDate(String value) {
        Date date = parseDate(value);
        if (date == null) {
            return "No date";
        }
        return new SimpleDateFormat("MMM d", Locale.US).format(date);
    }

    private String readableDateWithYear(String value) {
        Date date = parseDate(value);
        if (date == null) {
            return "No date";
        }
        return new SimpleDateFormat("MMM d, yyyy", Locale.US).format(date);
    }

    private String readableRange(String start, String end) {
        return readableDate(start) + " to " + readableDate(end);
    }

    private String shiftDate(String value, int days) {
        Calendar calendar = calendarForDate(value);
        calendar.add(Calendar.DATE, days);
        return dateKey(calendar.getTime());
    }

    private int daysBetweenInclusive(String startValue, String endValue) {
        Date start = parseDate(startValue);
        Date end = parseDate(endValue);
        if (start == null || end == null) {
            return 1;
        }
        return Math.max(1, (int) ((end.getTime() - start.getTime()) / (24L * 60L * 60L * 1000L)) + 1);
    }

    private int daysBetweenDates(String startValue, String endValue) {
        Date start = parseDate(startValue);
        Date end = parseDate(endValue);
        if (start == null || end == null) {
            return 0;
        }
        return Math.max(0, (int) ((end.getTime() - start.getTime()) / (24L * 60L * 60L * 1000L)));
    }

    private String dateFromParts(int year, int month, int dayOfMonth) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.YEAR, year);
        calendar.set(Calendar.MONTH, month);
        calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return dateKey(calendar.getTime());
    }

    private Calendar calendarForDate(String value) {
        Calendar calendar = Calendar.getInstance();
        Date parsed = parseDate(value);
        if (parsed != null) {
            calendar.setTime(parsed);
        }
        return calendar;
    }

    private Date parseDate(String value) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            return format.parse(value.trim());
        } catch (ParseException ignored) {
            return null;
        }
    }

    private String cleanDate(String value) {
        Date parsed = parseDate(value);
        return parsed == null ? "" : dateKey(parsed);
    }

    private int boundedInt(EditText input, int min, int max, int fallback) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(input.getText().toString().trim())));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private EditText input(String hint, String value) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(value);
        editText.setSingleLine(true);
        editText.setTextColor(INK);
        editText.setHintTextColor(MUTED);
        return editText;
    }

    private EditText numberInput(String hint, String value) {
        EditText editText = input(hint, value);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER);
        return editText;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private LinearLayout settingRow(String label, EditText input) {
        LinearLayout row = row();
        TextView labelView = text(label, 15, Typeface.BOLD, INK);
        labelView.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(labelView, new LinearLayout.LayoutParams(dp(116), dp(42)));
        row.addView(input, new LinearLayout.LayoutParams(0, dp(42), 1f));
        return row;
    }

    private CheckBox checkbox(String label, boolean checked) {
        CheckBox checkBox = new CheckBox(this);
        checkBox.setText(label);
        checkBox.setTextColor(INK);
        checkBox.setTextSize(15);
        checkBox.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        checkBox.setChecked(checked);
        return checkBox;
    }

    private TextView text(String value, int sp, int style, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTypeface(Typeface.DEFAULT, style);
        view.setTextColor(color);
        view.setIncludeFontPadding(true);
        return view;
    }

    private TextView label(String value) {
        TextView view = text(value, 15, Typeface.BOLD, INK);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private View separator() {
        View line = new View(this);
        line.setBackgroundColor(INK);
        return line;
    }

    private LinearLayout labeledInput(String label, EditText input) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView labelView = text(label, 14, Typeface.BOLD, INK);
        labelView.setGravity(Gravity.CENTER);
        box.addView(labelView, fixedHeight(22));
        box.addView(input, fixedHeight(46));
        return box;
    }

    private LinearLayout insightBlock(String heading, String body) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(heading, 16, Typeface.BOLD, INK);
        title.setGravity(Gravity.CENTER);
        block.addView(title, fixedHeight(24));
        block.addView(separator(), fixedHeight(3));
        TextView content = text(body, 16, Typeface.NORMAL, INK);
        content.setGravity(Gravity.CENTER);
        block.addView(content, matchWrap());
        return block;
    }

    private LinearLayout usageBlock(String heading, List<UsageRow> rows) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(heading, compactScreen() ? 15 : 16, Typeface.BOLD, INK);
        title.setGravity(Gravity.CENTER);
        block.addView(title, fixedHeight(compactScreen() ? 20 : 24));
        block.addView(separator(), fixedHeight(3));
        if (rows.isEmpty()) {
            TextView empty = text("Use the app for a while", compactScreen() ? 13 : 15, Typeface.NORMAL, INK);
            empty.setGravity(Gravity.CENTER);
            block.addView(empty, matchWrap());
            return block;
        }
        int rank = 1;
        for (UsageRow row : rows) {
            TextView line = text(rank + ". " + row.name + "  " + row.count, compactScreen() ? 13 : 15, Typeface.NORMAL, INK);
            line.setGravity(Gravity.CENTER_VERTICAL);
            block.addView(line, fixedHeight(compactScreen() ? 20 : 24));
            rank++;
        }
        return block;
    }

    private Button primaryButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(compactScreen() ? 14 : 17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(PAPER);
        button.setTextColor(buttonTextColor(false));
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(true);
        button.setMinHeight(dp(buttonHeightDp()));
        button.setMinWidth(0);
        button.setPadding(dp(6), dp(4), dp(6), dp(6));
        button.setBackgroundResource(R.drawable.button_primary);
        attachTouchFeedback(button);
        return button;
    }

    private Button secondaryButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(compactScreen() ? 13 : 15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(INK);
        button.setTextColor(buttonTextColor(true));
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(true);
        button.setMinHeight(dp(buttonHeightDp()));
        button.setMinWidth(0);
        button.setPadding(dp(6), dp(4), dp(6), dp(6));
        button.setBackgroundResource(R.drawable.button_secondary);
        attachTouchFeedback(button);
        return button;
    }

    private void attachTouchFeedback(Button button) {
        button.setHapticFeedbackEnabled(true);
        button.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                buttonTouchActive = true;
                if (buttonFeedbackMode() == 1) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                buttonTouchActive = false;
                if (action == MotionEvent.ACTION_UP && button.isEnabled()) {
                    trackButton(button.getText().toString());
                }
            }
            return false;
        });
    }

    private Button reportRangeButton(String text, String label) {
        return reportLabel.equals(label) ? primaryButton(text) : secondaryButton(text);
    }

    private void installCrashHandler() {
        previousCrashHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            saveCrashClue("uncaught", throwable);
            if (previousCrashHandler != null) {
                previousCrashHandler.uncaughtException(thread, throwable);
            }
        });
    }

    private void saveCrashClue(String source, Throwable throwable) {
        try {
            getSharedPreferences(DIAG_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CRASH_CLUE, crashSummary(source, throwable))
                    .putString(KEY_LAST_CONTEXT, shortContext(source))
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    private void writeDiagnosticContext(String event) {
        try {
            String context = shortContext(event);
            if (context.equals(lastDiagnosticContext)) {
                return;
            }
            lastDiagnosticContext = context;
            getSharedPreferences(DIAG_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CONTEXT, context)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private void writeDiagnosticAction(String label) {
        try {
            getSharedPreferences(DIAG_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_ACTION, compact(label, 18))
                    .apply();
        } catch (RuntimeException ignored) {
        }
    }

    private String crashSummary(String source, Throwable throwable) {
        SharedPreferences prefs = getSharedPreferences(DIAG_PREFS, MODE_PRIVATE);
        String type = throwable == null ? "Crash" : throwable.getClass().getSimpleName();
        String context = prefs.getString(KEY_LAST_CONTEXT, shortContext("unknown"));
        String action = prefs.getString(KEY_LAST_ACTION, "");
        String message = throwable == null || throwable.getMessage() == null ? "" : compact(throwable.getMessage(), 24);
        return compact("Crash " + type + " " + source + " at " + context + (action.length() == 0 ? "" : " after " + action) + (message.length() == 0 ? "" : " - " + message), 92);
    }

    private String shortContext(String event) {
        String project = selectedProject == null ? "none" : compact(selectedProject.name, 12);
        String mode = currentMode == null ? "?" : currentMode.name();
        String run = running ? "run" : "idle";
        return compact(screenLabel(screen) + "/" + mode + "/" + run + "/" + formatTime(remainingMs) + "/" + project + "/" + event, 82);
    }

    private String crashClueText() {
        String clue = getSharedPreferences(DIAG_PREFS, MODE_PRIVATE).getString(KEY_CRASH_CLUE, "");
        if (clue == null || clue.length() == 0) {
            return "Crash clue: none saved";
        }
        return "Crash clue: " + clue;
    }

    private void copyCrashClue() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("PomoBlock crash clue", crashClueText()));
            toast("Crash clue copied");
        } else {
            toast("Copy failed");
        }
    }

    private String compact(String value, int max) {
        if (value == null) {
            return "";
        }
        String clean = value.replace('\n', ' ').replace('\r', ' ').trim();
        while (clean.contains("  ")) {
            clean = clean.replace("  ", " ");
        }
        if (clean.length() <= max) {
            return clean;
        }
        return clean.substring(0, Math.max(0, max - 1)) + "...";
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams fixedHeight(int dp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                scaledDp(dp)
        );
        params.setMargins(0, scaledDp(3), 0, scaledDp(3));
        return params;
    }

    private LinearLayout.LayoutParams fixedSquare(int dp) {
        int size = scaledDp(dp);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(0, scaledDp(2), 0, scaledDp(8));
        return params;
    }

    private LinearLayout.LayoutParams fixedButtonHeight(int dp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(Math.max(buttonHeightDp(), dp))
        );
        params.setMargins(0, scaledDp(3), 0, scaledDp(3));
        return params;
    }

    private LinearLayout.LayoutParams bottomRowParams() {
        LinearLayout.LayoutParams params = matchWrap();
        params.setMargins(0, 0, 0, compactScreen() ? 0 : dp(10));
        return params;
    }

    private LinearLayout.LayoutParams equalButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(buttonHeightDp()), 1f);
        params.setMargins(scaledDp(3), scaledDp(3), scaledDp(3), scaledDp(3));
        return params;
    }

    private LinearLayout.LayoutParams weightedProjectSlot() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        params.setMargins(0, scaledDp(4), 0, scaledDp(4));
        return params;
    }

    private LinearLayout.LayoutParams homeProjectSlot(Project project) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(estimatedHomeCardHeightDp(project))
        );
        params.setMargins(0, scaledDp(3), 0, scaledDp(3));
        return params;
    }

    private void addFlexibleSpacer() {
        View spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
    }

    private ColorStateList buttonTextColor(boolean secondary) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_pressed},
                new int[]{android.R.attr.state_enabled},
                new int[]{}
        };
        int normal = secondary ? INK : PAPER;
        int pressed = secondary ? PAPER : INK;
        return new ColorStateList(states, new int[]{pressed, normal, normal});
    }

    private int projectsPerPage(List<Project> homeProjects) {
        if (homeProjects.isEmpty()) {
            return 1;
        }
        int tallestNeeded = minimumHomeCardHeightDp();
        for (Project project : homeProjects) {
            tallestNeeded = Math.max(tallestNeeded, estimatedHomeCardHeightDp(project));
        }
        int available = homeProjectAreaHeightDp();
        int slotHeight = tallestNeeded + 8;
        int maxCards = compactScreen() ? 2 : 3;
        return Math.max(1, Math.min(maxCards, available / Math.max(1, slotHeight)));
    }

    private int minimumHomeCardHeightDp() {
        return compactScreen() ? 80 : 86;
    }

    private int estimatedHomeCardHeightDp(Project project) {
        int height = minimumHomeCardHeightDp();
        int nameLimit = compactScreen() ? 18 : 28;
        if (project.name.length() > nameLimit) {
            height += compactScreen() ? 14 : 12;
        }
        return Math.min(compactScreen() ? 98 : 110, height);
    }

    private int homeProjectAreaHeightDp() {
        int buttonRows = 3;
        int rowMargins = 8;
        int fixedRows = headerHeightDp()
                + trialHeightDp()
                + quoteHeightDp()
                + 30
                + buttonRows * (buttonHeightDp() + rowMargins)
                + 18;
        return Math.max(120, usableHeightDp() - fixedRows);
    }

    private int projectStatusRowsPerPage() {
        return 3;
    }

    private int screenHeightDp() {
        float density = getResources().getDisplayMetrics().density;
        if (root != null && root.getHeight() > 0) {
            return Math.round(root.getHeight() / density);
        }
        return Math.round(getResources().getDisplayMetrics().heightPixels / density);
    }

    private int usableHeightDp() {
        return Math.max(360, screenHeightDp() - 16);
    }

    private int headerHeightDp() {
        if (compactScreen()) {
            return 52;
        }
        return screenHeightDp() < 700 ? 34 : 42;
    }

    private int trialHeightDp() {
        if (BuildConfig.TRIAL_BUILD) {
            return compactScreen() ? 18 : 24;
        }
        return compactScreen() ? 0 : 8;
    }

    private int quoteHeightDp() {
        if (compactScreen()) {
            return 38;
        }
        return 58;
    }

    private int projectCardHeightDp() {
        if (compactScreen()) {
            return 140;
        }
        if (screenHeightDp() < 700) {
            return 108;
        }
        if (screenHeightDp() < 760) {
            return 126;
        }
        return 134;
    }

    private int timerDialDp() {
        if (compactScreen()) {
            return 116;
        }
        int reserved = headerHeightDp() + trialHeightDp() + buttonHeightDp() * 3 + 190;
        return Math.max(166, Math.min(232, usableHeightDp() - reserved));
    }

    private int reportChartHeightDp() {
        if (compactScreen()) {
            return 92;
        }
        if (screenHeightDp() < 700) {
            return 104;
        }
        return 132;
    }

    private int reportSummaryHeightDp() {
        if (compactScreen()) {
            return 112;
        }
        int reserved = headerHeightDp() + trialHeightDp() + reportChartHeightDp() + buttonHeightDp() * 3 + 52;
        return Math.max(150, usableHeightDp() - reserved);
    }

    private int reportTextSp() {
        return screenHeightDp() < 720 ? 14 : 15;
    }

    private int settingsFillerHeightDp() {
        int settingsRows = settingsGlobal && settingsPage == 1 ? 3 : 4;
        int reserved = headerHeightDp() + trialHeightDp() + buttonHeightDp() * 4 + settingsRows * settingsButtonHeightDp() + 32;
        return Math.max(16, usableHeightDp() - reserved);
    }

    private int settingsButtonHeightDp() {
        if (compactScreen()) {
            return 68;
        }
        if (screenHeightDp() < 700) {
            return 64;
        }
        if (screenHeightDp() < 800) {
            return 70;
        }
        return 76;
    }

    private int buttonHeightDp() {
        if (compactScreen()) {
            return 54;
        }
        return screenHeightDp() < 700 ? 52 : 60;
    }

    private float layoutScale() {
        int height = screenHeightDp();
        if (height < 560) {
            return 0.88f;
        }
        if (height < 680) {
            return 0.82f;
        }
        if (height < 740) {
            return 0.90f;
        }
        if (height < 800) {
            return 0.95f;
        }
        return 1f;
    }

    private int scaledDp(int value) {
        return Math.max(1, Math.round(dp(value) * layoutScale()));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean compactScreen() {
        return screenHeightDp() < 560;
    }

    private void trackPageView() {
        if (store == null || screen == lastTrackedScreen) {
            return;
        }
        lastTrackedScreen = screen;
        store.recordUsage("page", screenLabel(screen));
    }

    private void trackButton(String label) {
        if (store == null || label == null) {
            return;
        }
        String clean = label.replace('\n', ' ').trim();
        if (clean.length() > 0) {
            writeDiagnosticAction(clean);
            store.recordUsage("button", clean);
        }
    }

    private String screenLabel(Screen value) {
        switch (value) {
            case TIMER:
                return "Timer";
            case REPORT:
                return "Reports";
            case SETTINGS:
                return settingsGlobal ? "Global settings" : "Project settings";
            case PROJECT_FORM:
                return editingProject == null ? "New project" : "Edit project";
            case DATE_STEPPER:
                return "Date picker";
            case INSIGHTS:
                return "Insights";
            case ANALYZE:
                return "Analyze";
            case PROJECT_STATUS:
                return "Project status";
            case PROJECT_TREND:
                return "Project trend";
            case BLOCK_REVIEW:
                return "Block review";
            case HOME:
            default:
                return "Home";
        }
    }

    private enum Screen {
        HOME,
        TIMER,
        REPORT,
        SETTINGS,
        PROJECT_FORM,
        DATE_STEPPER,
        INSIGHTS,
        ANALYZE,
        PROJECT_STATUS,
        PROJECT_TREND,
        BLOCK_REVIEW
    }

    private enum TimerMode {
        WORK,
        SHORT_BREAK,
        LONG_BREAK
    }

    private interface IntChange {
        void onChange(int value);
    }

    private interface CountLoader {
        int load();
    }

    private interface DateChange {
        void onChange(int days);
    }

    private static class ReportSummaryData {
        String title = "";
        int percent;
        int done;
        int target;
        int remaining;
        boolean onTrack;
        String timeNeeded = "0m";
        String totalTime = "0m";
        String projectLine = "";
        String deadline = "";
        String unitName = "blocks";
    }

    private static class ProjectStatus {
        int done;
        int target;
        int remaining;
        int percent;
        int doneByToday;
        int dueByToday;
        String statusText = "On track";
    }

    private static class ImportBundle {
        final List<Project> projects;
        final List<SessionRecord> sessions;
        final List<CounterEvent> counterEvents;
        final int weekStartDay;

        ImportBundle(List<Project> projects, List<SessionRecord> sessions, List<CounterEvent> counterEvents, int weekStartDay) {
            this.projects = projects;
            this.sessions = sessions;
            this.counterEvents = counterEvents;
            this.weekStartDay = weekStartDay;
        }
    }
}
