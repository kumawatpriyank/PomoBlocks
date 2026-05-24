package com.priyankkompakt.pomodoro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

class ProjectTrendLineView extends View {
    private static final int INK = 0xFF171717;
    private static final int PAPER = 0xFFF7F7F2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Integer> scores = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();

    ProjectTrendLineView(Context context) {
        super(context);
        setBackgroundColor(PAPER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void setData(List<Integer> values, List<String> weekLabels) {
        scores.clear();
        labels.clear();
        scores.addAll(values);
        labels.addAll(weekLabels);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (scores.isEmpty()) {
            drawEmpty(canvas);
            return;
        }

        int width = getWidth();
        int height = getHeight();
        int left = dp(36);
        int right = dp(10);
        int top = dp(14);
        int bottom = height - dp(24);
        int max = graphMax();
        int chartWidth = Math.max(1, width - left - right);
        int chartHeight = Math.max(1, bottom - top);

        paint.setColor(INK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        canvas.drawLine(left, bottom, width - right, bottom, paint);
        canvas.drawLine(left, top, left, bottom, paint);

        drawGuide(canvas, left, width - right, top, bottom, max, 50);
        drawGuide(canvas, left, width - right, top, bottom, max, 100);
        drawGuide(canvas, left, width - right, top, bottom, max, 150);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(dp(10));
        drawAxisLabel(canvas, "150", left - dp(5), top, bottom, max, 150);
        drawAxisLabel(canvas, "100", left - dp(5), top, bottom, max, 100);
        drawAxisLabel(canvas, "50", left - dp(5), top, bottom, max, 50);

        float[] xs = new float[scores.size()];
        float[] ys = new float[scores.size()];
        for (int i = 0; i < scores.size(); i++) {
            float slot = scores.size() == 1 ? chartWidth / 2f : chartWidth * i / (float) (scores.size() - 1);
            xs[i] = left + slot;
            ys[i] = yFor(top, bottom, max, scores.get(i));
        }

        paint.setColor(INK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(3));
        for (int i = 1; i < scores.size(); i++) {
            canvas.drawLine(xs[i - 1], ys[i - 1], xs[i], ys[i], paint);
        }

        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < scores.size(); i++) {
            canvas.drawCircle(xs[i], ys[i], dp(3), paint);
        }

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(dp(10));
        for (int i = 0; i < labels.size() && i < xs.length; i++) {
            canvas.drawText(labels.get(i), xs[i], height - dp(5), paint);
        }
    }

    private void drawGuide(Canvas canvas, int left, int right, int top, int bottom, int max, int value) {
        if (value > max) {
            return;
        }
        paint.setColor(INK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(value == 100 ? dp(2) : dp(1));
        float y = yFor(top, bottom, max, value);
        canvas.drawLine(left, y, right, y, paint);
    }

    private void drawAxisLabel(Canvas canvas, String label, float x, int top, int bottom, int max, int value) {
        if (value > max) {
            return;
        }
        canvas.drawText(label, x, yFor(top, bottom, max, value) + dp(4), paint);
    }

    private float yFor(int top, int bottom, int max, int value) {
        int clamped = Math.max(0, Math.min(max, value));
        return bottom - (bottom - top) * (clamped / (float) max);
    }

    private int graphMax() {
        int max = 150;
        for (int score : scores) {
            max = Math.max(max, score);
        }
        return Math.min(300, ((max + 49) / 50) * 50);
    }

    private void drawEmpty(Canvas canvas) {
        paint.setColor(INK);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(dp(14));
        canvas.drawText("No weekly data yet", getWidth() / 2f, getHeight() / 2f, paint);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
