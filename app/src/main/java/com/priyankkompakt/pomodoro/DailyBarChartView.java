package com.priyankkompakt.pomodoro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

class DailyBarChartView extends View {
    private static final int INK = 0xFF171717;
    private static final int PAPER = 0xFFF7F7F2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SimpleDateFormat weekFormat = new SimpleDateFormat("EEE", Locale.US);
    private final SimpleDateFormat monthDayFormat = new SimpleDateFormat("MMM d", Locale.US);
    private final SimpleDateFormat monthFormat = new SimpleDateFormat("MMM", Locale.US);
    private final SimpleDateFormat yearFormat = new SimpleDateFormat("yyyy", Locale.US);
    private final List<String> labels = new ArrayList<>();
    private final List<String> sublabels = new ArrayList<>();
    private final List<Integer> values = new ArrayList<>();
    private final List<Integer> bucketDays = new ArrayList<>();
    private int dailyTarget = 0;

    DailyBarChartView(Context context) {
        super(context);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        setBackgroundColor(PAPER);
    }

    void setData(String startDate, String endDate, List<DailyRow> rows, int dailyTarget) {
        labels.clear();
        sublabels.clear();
        values.clear();
        bucketDays.clear();
        this.dailyTarget = Math.max(0, dailyTarget);
        Date start = parse(startDate);
        Date end = parse(endDate);
        if (start == null || end == null) {
            invalidate();
            return;
        }
        int days = daysBetween(start, end);
        if (days <= 7) {
            addDailyBars(start, end, rows);
        } else if (days <= 31) {
            addWeeklyBars(start, end, rows);
        } else if (days <= 366) {
            addMonthlyBars(start, end, rows);
        } else {
            addYearlyBars(start, end, rows);
        }
        invalidate();
    }

    private void addDailyBars(Date start, Date end, List<DailyRow> rows) {
        Calendar day = Calendar.getInstance();
        day.setTime(start);
        while (!day.getTime().after(end)) {
            String key = format.format(day.getTime());
            labels.add(key.substring(5));
            sublabels.add(weekFormat.format(day.getTime()).toUpperCase(Locale.US));
            values.add(countForDate(rows, key));
            bucketDays.add(1);
            day.add(Calendar.DATE, 1);
        }
    }

    private void addWeeklyBars(Date start, Date end, List<DailyRow> rows) {
        Calendar weekStart = Calendar.getInstance();
        weekStart.setTime(start);
        while (!weekStart.getTime().after(end) && labels.size() < 8) {
            Calendar weekEnd = (Calendar) weekStart.clone();
            weekEnd.add(Calendar.DATE, 6);
            if (weekEnd.getTime().after(end)) {
                weekEnd.setTime(end);
            }
            labels.add(monthDayFormat.format(weekStart.getTime()));
            sublabels.add("WEEK");
            values.add(countBetween(rows, format.format(weekStart.getTime()), format.format(weekEnd.getTime())));
            bucketDays.add(daysBetween(weekStart.getTime(), weekEnd.getTime()));
            weekStart.add(Calendar.DATE, 7);
        }
    }

    private void addMonthlyBars(Date start, Date end, List<DailyRow> rows) {
        Calendar monthStart = Calendar.getInstance();
        monthStart.setTime(start);
        while (!monthStart.getTime().after(end) && labels.size() < 24) {
            Calendar monthEnd = (Calendar) monthStart.clone();
            monthEnd.set(Calendar.DAY_OF_MONTH, monthEnd.getActualMaximum(Calendar.DAY_OF_MONTH));
            if (monthEnd.getTime().after(end)) {
                monthEnd.setTime(end);
            }
            labels.add(monthFormat.format(monthStart.getTime()));
            sublabels.add(yearFormat.format(monthStart.getTime()));
            values.add(countBetween(rows, format.format(monthStart.getTime()), format.format(monthEnd.getTime())));
            bucketDays.add(daysBetween(monthStart.getTime(), monthEnd.getTime()));
            monthStart.add(Calendar.MONTH, 1);
            monthStart.set(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private void addYearlyBars(Date start, Date end, List<DailyRow> rows) {
        Calendar yearStart = Calendar.getInstance();
        yearStart.setTime(start);
        while (!yearStart.getTime().after(end) && labels.size() < 24) {
            Calendar yearEnd = (Calendar) yearStart.clone();
            yearEnd.set(Calendar.MONTH, Calendar.DECEMBER);
            yearEnd.set(Calendar.DAY_OF_MONTH, 31);
            if (yearEnd.getTime().after(end)) {
                yearEnd.setTime(end);
            }
            labels.add(yearFormat.format(yearStart.getTime()));
            sublabels.add("YEAR");
            values.add(countBetween(rows, format.format(yearStart.getTime()), format.format(yearEnd.getTime())));
            bucketDays.add(daysBetween(yearStart.getTime(), yearEnd.getTime()));
            yearStart.add(Calendar.YEAR, 1);
            yearStart.set(Calendar.MONTH, Calendar.JANUARY);
            yearStart.set(Calendar.DAY_OF_MONTH, 1);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (values.isEmpty()) {
            drawEmpty(canvas);
            return;
        }
        int max = 1;
        for (int value : values) {
            max = Math.max(max, value);
        }
        int width = getWidth();
        int height = getHeight();
        int left = dp(8);
        int right = dp(8);
        int top = dp(18);
        int labelHeight = dp(36);
        int chartBottom = height - labelHeight;
        int availableWidth = Math.max(1, width - left - right);
        float slot = availableWidth / (float) values.size();
        float barWidth = Math.max(dp(4), slot * 0.58f);

        paint.setColor(INK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        canvas.drawLine(left, chartBottom, width - right, chartBottom, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(dp(values.size() > 10 ? 8 : 10));
        for (int i = 0; i < values.size(); i++) {
            float center = left + slot * i + slot / 2f;
            int value = values.get(i);
            float barHeight = value == 0 ? dp(2) : (chartBottom - top - dp(4)) * (value / (float) max);
            float bottom = chartBottom - dp(1);
            float barLeft = center - barWidth / 2f;
            float barRight = center + barWidth / 2f;
            canvas.drawRect(barLeft, bottom - barHeight, barRight, bottom, paint);
            String valueLabel = values.size() <= 8 ? String.valueOf(value) : value + "/" + percentComplete(i, value) + "%";
            canvas.drawText(valueLabel, center, Math.max(dp(10), bottom - barHeight - dp(4)), paint);
            if (values.size() <= 10 || i % 3 == 0) {
                canvas.drawText(labels.get(i), center, height - dp(18), paint);
                canvas.drawText(sublabels.get(i), center, height - dp(4), paint);
            }
        }
    }

    private void drawEmpty(Canvas canvas) {
        paint.setColor(INK);
        paint.setTextSize(dp(14));
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("No activity yet", getWidth() / 2f, getHeight() / 2f, paint);
    }

    private Date parse(String value) {
        try {
            format.setLenient(false);
            return format.parse(value);
        } catch (ParseException ignored) {
            return null;
        }
    }

    private int countForDate(List<DailyRow> rows, String date) {
        for (DailyRow row : rows) {
            if (row.date.equals(date)) {
                return row.pomodoros;
            }
        }
        return 0;
    }

    private int countBetween(List<DailyRow> rows, String startDate, String endDate) {
        int count = 0;
        for (DailyRow row : rows) {
            if (row.date.compareTo(startDate) >= 0 && row.date.compareTo(endDate) <= 0) {
                count += row.pomodoros;
            }
        }
        return count;
    }

    private int daysBetween(Date start, Date end) {
        long diff = end.getTime() - start.getTime();
        return Math.max(1, (int) (diff / (24L * 60L * 60L * 1000L)) + 1);
    }

    private int percentComplete(int index, int value) {
        int days = index < bucketDays.size() ? bucketDays.get(index) : 1;
        int target = dailyTarget * Math.max(1, days);
        if (target <= 0) {
            return value > 0 ? 100 : 0;
        }
        return Math.min(999, Math.round(value * 100f / target));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
