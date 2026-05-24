package com.priyankkompakt.pomodoro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

class ReportSummaryView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paper = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private int percent;
    private int done;
    private int target;
    private int remaining;
    private String timeNeeded = "0m needed";
    private String totalLine = "";
    private String projectLine = "";
    private String statusLine = "ON TRACK";
    private String unitName = "blocks";

    ReportSummaryView(Context context) {
        super(context);
        ink.setColor(0xFF171717);
        ink.setStyle(Paint.Style.FILL);
        paper.setColor(0xFFF7F7F2);
        paper.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF171717);
        stroke.setStyle(Paint.Style.STROKE);
        text.setColor(0xFF171717);
        text.setLetterSpacing(0f);
    }

    void setData(String title, int percent, int done, int target, int remaining, String timeNeeded, String totalTime,
                 String projectLine, boolean onTrack, String deadlineName, String unitName) {
        this.percent = Math.max(0, Math.min(100, percent));
        this.done = Math.max(0, done);
        this.target = Math.max(0, target);
        this.remaining = Math.max(0, remaining);
        this.projectLine = projectLine == null ? "" : projectLine;
        this.statusLine = (onTrack ? "On track by " : "Behind by ") + deadlineName;
        this.unitName = unitName == null || unitName.trim().length() == 0 ? "blocks" : unitName.trim();
        boolean counterUnit = !"blocks".equals(this.unitName) && !"items".equals(this.unitName);
        this.timeNeeded = counterUnit ? this.remaining + " " + this.unitName + " needed" : timeNeeded + " needed";
        this.totalLine = counterUnit ? "Total " + this.done + " " + this.unitName + " logged" : "Total " + totalTime + " worked";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        boolean compact = getHeight() < dp(150);
        float barWidth = width * 0.78f;
        float barHeight = compact ? dp(18) : Math.max(20f, getResources().getDisplayMetrics().density * 22f);
        float left = (width - barWidth) / 2f;
        float top = compact ? dp(8) : dp(12);
        bar.set(left, top, left + barWidth, top + barHeight);
        stroke.setStrokeWidth(Math.max(3f, getResources().getDisplayMetrics().density * 2f));
        canvas.drawRect(bar, paper);
        float fillRight = left + (barWidth * (percent / 100f));
        canvas.drawRect(left, top, fillRight, top + barHeight, ink);
        canvas.drawRect(bar, stroke);

        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(fillRight > width / 2f ? 0xFFF7F7F2 : 0xFF171717);
        drawLine(canvas, percent + "%", width / 2f, top + barHeight - dp(4), compact ? 12f : 15f, Typeface.BOLD);

        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(0xFF171717);
        float textLeft = left;
        float y = top + barHeight + (compact ? dp(16) : dp(24));
        drawLine(canvas, done + " / " + target + " " + unitName, textLeft, y, compact ? 12f : 15f, Typeface.BOLD);
        y += compact ? dp(17) : dp(26);
        drawLine(canvas, statusLine, textLeft, y, compact ? 12f : 15f, Typeface.BOLD);
        y += compact ? dp(17) : dp(21);
        drawLine(canvas, remaining + " left  |  " + timeNeeded, textLeft, y, compact ? 11f : 14f, Typeface.NORMAL);
        y += compact ? dp(17) : dp(23);
        drawLine(canvas, totalLine, textLeft, y, compact ? 11f : 14f, Typeface.NORMAL);
        if (projectLine.length() > 0) {
            y += compact ? dp(17) : dp(21);
            drawLine(canvas, projectLine, textLeft, y, compact ? 11f : 14f, Typeface.BOLD);
        }
    }

    private void drawLine(Canvas canvas, String value, float y, float sizeSp, int style) {
        drawLine(canvas, value, 8f, y, sizeSp, style);
    }

    private void drawLine(Canvas canvas, String value, float x, float y, float sizeSp, int style) {
        text.setTypeface(Typeface.create(Typeface.DEFAULT, style));
        text.setTextSize(sizeSp * getResources().getDisplayMetrics().scaledDensity);
        canvas.drawText(value, x, y, text);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
