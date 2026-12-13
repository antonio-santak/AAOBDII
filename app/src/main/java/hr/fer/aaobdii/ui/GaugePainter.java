package hr.fer.aaobdii.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.Locale;

public final class GaugePainter {
    private static final float START = 150;
    private static final float SWEEP = 240;
    private static final float HEIGHT = 1.86f;
    private static final int STALE_ALPHA = 102;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Typeface regular = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final int primary;
    private final int secondary;
    private final int accent;
    private final int alert;
    private final boolean compact;

    public GaugePainter(int primary, int secondary, int accent, int alert, boolean compact) {
        this.primary = primary;
        this.secondary = secondary;
        this.accent = accent;
        this.alert = alert;
        this.compact = compact;
        line.setStyle(Paint.Style.STROKE);
        needle.setStyle(Paint.Style.STROKE);
        needle.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFontFeatureSettings("tnum");
    }

    public void draw(Canvas canvas, float width, float height, Metric metric, double value, String readout,
                     boolean stale) {
        float weight = compact ? 1.8f : 1;
        float pad = Math.min(width, height) * 0.04f;
        float radius = Math.min((width - 2 * pad) / 2, (height - 2 * pad) / HEIGHT);
        float cx = width / 2;
        float cy = (height - HEIGHT * radius) / 2 + radius;

        line.setColor(secondary);
        line.setStrokeWidth(Math.max(1, radius * 0.015f * weight));
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(oval, START, SWEEP, false, line);

        if (!Double.isNaN(metric.high)) {
            float from = metric.fraction(metric.high);
            float inset = radius * 0.05f;
            line.setColor(alert);
            line.setStrokeWidth(radius * 0.06f);
            oval.inset(inset, inset);
            canvas.drawArc(oval, START + SWEEP * from, SWEEP * (1 - from), false, line);
        }

        double minor = metric.step / 2;
        int count = (int) Math.round((metric.max - metric.min) / minor);
        text.setTypeface(regular);
        text.setTextSize(radius * 0.13f);
        for (int i = 0; i <= count; i++) {
            boolean major = i % 2 == 0;
            double angle = Math.toRadians(START + SWEEP * i / count);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float inner = radius * (major ? 0.88f : 0.94f);
            line.setColor(major ? primary : secondary);
            line.setStrokeWidth(Math.max(1, radius * (major ? 0.025f : 0.012f) * weight));
            canvas.drawLine(cx + cos * inner, cy + sin * inner, cx + cos * radius, cy + sin * radius, line);
            if (major && !compact) {
                float at = radius * 0.74f;
                String label = String.format(Locale.US, "%.0f", (metric.min + minor * i) / metric.labelScale());
                text.setColor(secondary);
                canvas.drawText(label, cx + cos * at, cy + sin * at - (text.descent() + text.ascent()) / 2, text);
            }
        }

        if (!compact && metric.labelScale() > 1) {
            text.setTextSize(radius * 0.11f);
            canvas.drawText(String.format(Locale.US, "×%.0f", metric.labelScale()), cx, cy - radius * 0.36f, text);
        }

        if (!Double.isNaN(value)) {
            double angle = Math.toRadians(START + SWEEP * metric.fraction(value));
            float length = radius * 0.8f;
            needle.setColor(accent);
            needle.setAlpha(stale ? STALE_ALPHA : 255);
            needle.setStrokeWidth(Math.max(2, radius * 0.035f * weight));
            canvas.drawLine(cx, cy, cx + (float) Math.cos(angle) * length, cy + (float) Math.sin(angle) * length, needle);
        }
        hub.setColor(primary);
        canvas.drawCircle(cx, cy, radius * (compact ? 0.08f : 0.06f), hub);

        if (stale) {
            text.setColor(secondary);
        } else if (metric.level(value) == Metric.Level.ALERT) {
            text.setColor(alert);
        } else {
            text.setColor(primary);
        }
        text.setTypeface(medium);
        text.setTextSize(radius * (compact ? 0.5f : 0.34f));
        canvas.drawText(readout, cx, cy + radius * (compact ? 0.6f : 0.62f), text);
        text.setTypeface(regular);
        text.setColor(secondary);
        text.setTextSize(radius * (compact ? 0.24f : 0.13f));
        canvas.drawText(metric.pid.unit, cx, cy + radius * (compact ? 0.9f : 0.82f), text);
    }
}
