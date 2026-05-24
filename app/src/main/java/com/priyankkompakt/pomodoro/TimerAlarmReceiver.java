package com.priyankkompakt.pomodoro;

import android.content.BroadcastReceiver;
import android.content.BroadcastReceiver.PendingResult;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class TimerAlarmReceiver extends BroadcastReceiver {
    private static final int MINUTE_MS = 60 * 1000;
    private static final String DIAG_PREFS = "diagnostics";
    private static final String KEY_CRASH_CLUE = "crashClue";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            handleReceive(context);
        } catch (RuntimeException ex) {
            context.getSharedPreferences(DIAG_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CRASH_CLUE, "Crash " + ex.getClass().getSimpleName() + " alarm - " + compact(ex.getMessage(), 36))
                    .commit();
            throw ex;
        }
    }

    private void handleReceive(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE);
        if (!prefs.getBoolean("running", false)) {
            return;
        }
        long finishAtWallMs = prefs.getLong("finishAtWallMs", 0L);
        if (finishAtWallMs == 0L) {
            return;
        }
        if (System.currentTimeMillis() < finishAtWallMs) {
            AlarmScheduler.schedule(context, finishAtWallMs);
            return;
        }
        if (prefs.getLong("lastHandledFinishAtWallMs", -1L) == finishAtWallMs) {
            return;
        }
        prefs.edit().putLong("lastHandledFinishAtWallMs", finishAtWallMs).commit();
        long projectId = prefs.getLong("projectId", -1L);
        KompaktStore store = new KompaktStore(context);
        Project project = store.projectById(projectId);
        if (project == null) {
            store.close();
            prefs.edit().putBoolean("running", false).apply();
            return;
        }

        String mode = prefs.getString("mode", "WORK");
        long sessionStartedAt = prefs.getLong("sessionStartedAt", 0L);
        playEndSound(context, project.soundEnabled, "WORK".equals(mode), goAsync());

        String nextMode;
        long nextDuration;
        if ("WORK".equals(mode)) {
            long endedAt = finishAtWallMs;
            long startedAt = sessionStartedAt == 0L ? endedAt - project.focusMinutes * (long) MINUTE_MS : sessionStartedAt;
            store.recordSession(project.id, startedAt, endedAt, dateKey(new Date(endedAt)), project.focusMinutes);
            int todayCount = store.pomodorosForProjectOnDate(project.id, dateKey(new Date()));
            int cycle = Math.max(1, project.longBreakEvery);
            nextMode = todayCount % cycle == 0 ? "LONG_BREAK" : "SHORT_BREAK";
            nextDuration = ("LONG_BREAK".equals(nextMode) ? project.longBreakMinutes : project.breakMinutes) * (long) MINUTE_MS;
        } else {
            nextMode = "WORK";
            nextDuration = project.focusMinutes * (long) MINUTE_MS;
        }
        nextDuration = Math.max(MINUTE_MS, nextDuration);

        SharedPreferences.Editor editor = prefs.edit()
                .putString("mode", nextMode)
                .putLong("durationMs", nextDuration)
                .putLong("remainingMs", nextDuration);
        if (project.autoStartNext) {
            long nextFinish = System.currentTimeMillis() + nextDuration;
            editor.putBoolean("running", true)
                    .putLong("finishAtWallMs", nextFinish)
                    .putLong("sessionStartedAt", "WORK".equals(nextMode) ? System.currentTimeMillis() : 0L);
            AlarmScheduler.schedule(context, nextFinish);
        } else {
            editor.putBoolean("running", false)
                    .putLong("finishAtWallMs", 0L)
                    .putLong("sessionStartedAt", 0L);
            AlarmScheduler.cancel(context);
        }
        editor.apply();
        store.close();
    }

    private static String compact(String value, int max) {
        if (value == null) {
            return "";
        }
        String clean = value.replace('\n', ' ').replace('\r', ' ').trim();
        return clean.length() <= max ? clean : clean.substring(0, Math.max(0, max - 1)) + "...";
    }

    private static void playEndSound(Context context, boolean enabled, boolean completedWork, PendingResult pendingResult) {
        if (!enabled) {
            pendingResult.finish();
            return;
        }
        try {
            AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (audioManager != null && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                pendingResult.finish();
                return;
            }
            playEndGong(context.getApplicationContext(), completedWork, pendingResult);
        } catch (RuntimeException ignored) {
            pendingResult.finish();
        }
    }

    private static void playEndGong(Context context, boolean completedWork, PendingResult pendingResult) {
        PlaybackTracker tracker = new PlaybackTracker(pendingResult, completedWork ? 1 : 2);
        playSingleGong(context, tracker);
        if (!completedWork) {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> playSingleGong(context, tracker), 500L);
        }
    }

    private static void playSingleGong(Context context, PlaybackTracker tracker) {
        if (tracker.finished) {
            return;
        }
        AssetFileDescriptor descriptor = null;
        MediaPlayer player = null;
        boolean handedOff = false;
        try {
            descriptor = context.getResources().openRawResourceFd(R.raw.block_end_gong);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setDataSource(descriptor.getFileDescriptor(), descriptor.getStartOffset(), descriptor.getLength());
            player.prepare();
            player.setOnCompletionListener(mediaPlayer -> {
                mediaPlayer.release();
                tracker.oneFinished();
            });
            player.setOnErrorListener((mediaPlayer, what, extra) -> {
                mediaPlayer.release();
                tracker.oneFinished();
                return true;
            });
            handedOff = true;
            player.start();
        } catch (RuntimeException ignored) {
            if (!handedOff && player != null) {
                player.release();
            }
            tracker.oneFinished();
        } catch (java.io.IOException ignored) {
            if (!handedOff && player != null) {
                player.release();
            }
            tracker.oneFinished();
        } finally {
            if (descriptor != null) {
                try {
                    descriptor.close();
                } catch (java.io.IOException ignored) {
                }
            }
        }
    }

    private static final class PlaybackTracker {
        private final PendingResult pendingResult;
        private int remaining;
        private boolean finished;

        PlaybackTracker(PendingResult pendingResult, int expectedPlayers) {
            this.pendingResult = pendingResult;
            this.remaining = expectedPlayers;
        }

        void oneFinished() {
            if (finished) {
                return;
            }
            remaining--;
            if (remaining <= 0) {
                finished = true;
                pendingResult.finish();
            }
        }

    }

    private static String dateKey(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date);
    }
}
