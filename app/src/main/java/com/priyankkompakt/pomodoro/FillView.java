package com.priyankkompakt.pomodoro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

class FillView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paper = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final Path clip = new Path();
    private float progress = 0f;
    private boolean emptying = false;
    private int completedBlocks = 0;
    private int cycleBlocks = 4;

    FillView(Context context) {
        super(context);
        ink.setColor(0xFF171717);
        ink.setStyle(Paint.Style.FILL);
        paper.setColor(0xFFF7F7F2);
        paper.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF171717);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        markStroke.setColor(0xFF171717);
        markStroke.setStyle(Paint.Style.STROKE);
    }

    void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(1f, progress));
        invalidate();
    }

    void setEmptying(boolean emptying) {
        this.emptying = emptying;
        invalidate();
    }

    void setCycle(int completedBlocks, int cycleBlocks) {
        this.cycleBlocks = Math.max(1, cycleBlocks);
        this.completedBlocks = Math.max(0, Math.min(this.cycleBlocks, completedBlocks));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float outer = Math.min(getWidth(), getHeight());
        float mark = Math.max(12f, outer * 0.065f);
        float markerGap = Math.max(7f, mark * 0.55f);
        float size = outer - ((mark + markerGap) * 4f);
        size = Math.max(72f, size);
        float left = (getWidth() - size) / 2f;
        float top = (getHeight() - size) / 2f;
        bounds.set(left, top, left + size, top + size);

        float strokeWidth = Math.max(5f, size * 0.045f);
        stroke.setStrokeWidth(strokeWidth);

        clip.reset();
        clip.addOval(bounds, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawOval(bounds, emptying ? ink : paper);
        float activeProgress = progress;
        if (emptying) {
            canvas.drawRect(left, top, left + size, top + (size * activeProgress), paper);
        } else {
            float fillTop = top + size - (size * activeProgress);
            canvas.drawRect(left, fillTop, left + size, top + size, ink);
        }
        canvas.restore();

        canvas.drawOval(bounds, stroke);

        markStroke.setStrokeWidth(Math.max(3f, mark * 0.20f));
        float cx = left + size / 2f;
        float cy = top + size / 2f;
        float markerRadius = size / 2f + markerGap + mark / 2f;
        for (int i = 0; i < cycleBlocks; i++) {
            float angleDegrees = -90f + (360f * i / cycleBlocks);
            double angle = Math.toRadians(angleDegrees);
            float mx = cx + (float) Math.cos(angle) * markerRadius;
            float my = cy + (float) Math.sin(angle) * markerRadius;
            drawCMark(canvas, mx, my, mark, angleDegrees, i < completedBlocks);
        }
    }

    private void drawCMark(Canvas canvas, float cx, float cy, float size, float angleDegrees, boolean filled) {
        canvas.save();
        canvas.rotate(angleDegrees, cx, cy);
        float left = cx - size / 2f;
        float top = cy - size / 2f;
        float right = cx + size / 2f;
        float bottom = cy + size / 2f;
        float thick = Math.max(3f, size * (filled ? 0.28f : 0.18f));
        if (filled) {
            canvas.drawRect(left, top, right, bottom, ink);
        } else {
            markStroke.setStrokeWidth(thick);
            canvas.drawLine(right, top, left, top, markStroke);
            canvas.drawLine(left, top, left, bottom, markStroke);
            canvas.drawLine(left, bottom, right, bottom, markStroke);
        }
        canvas.restore();
    }
}
