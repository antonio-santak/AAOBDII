package hr.fer.aaobdii.car;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import androidx.car.app.model.CarIcon;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.IconCompat;

import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.ui.GaugePainter;
import hr.fer.aaobdii.ui.Metric;
import hr.fer.aaobdii.ui.Metrics;

import java.util.Objects;

final class CardPainter {
    private static final int SIZE = 256;
    private static final float CORNER = 0.11f;
    private static final float PAD = 0.09f;
    private static final float START = 150;
    private static final float SWEEP = 240;
    private static final float RING = 0.085f;
    private static final float ZONE = 0.4f;
    private static final float GLYPH = 0.42f;

    private static final int DARK_CARD = 0xFF26292E;
    private static final int DARK_PRIMARY = 0xFFFFFFFF;
    private static final int DARK_SECONDARY = 0xB3FFFFFF;
    private static final int DARK_TRACK = 0x33FFFFFF;
    private static final int DARK_ACCENT = 0xFFFF9800;
    private static final int DARK_ALERT = 0xFFFF6B6B;
    private static final int DARK_COLD = 0xFF64B5F6;
    private static final int LIGHT_CARD = 0xFFFFFFFF;
    private static final int LIGHT_PRIMARY = 0xFF202124;
    private static final int LIGHT_SECONDARY = 0x99000000;
    private static final int LIGHT_TRACK = 0x1F000000;
    private static final int LIGHT_ACCENT = 0xFFE65100;
    private static final int LIGHT_ALERT = 0xFFD32F2F;
    private static final int LIGHT_COLD = 0xFF1976D2;

    private final Context context;
    private final int card;
    private final int primary;
    private final int secondary;
    private final int track;
    private final int accent;
    private final int alert;
    private final int cold;
    private final GaugePainter gauge;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Typeface regular = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    CardPainter(Context context, boolean dark) {
        this.context = context;
        card = dark ? DARK_CARD : LIGHT_CARD;
        primary = dark ? DARK_PRIMARY : LIGHT_PRIMARY;
        secondary = dark ? DARK_SECONDARY : LIGHT_SECONDARY;
        track = dark ? DARK_TRACK : LIGHT_TRACK;
        accent = dark ? DARK_ACCENT : LIGHT_ACCENT;
        alert = dark ? DARK_ALERT : LIGHT_ALERT;
        cold = dark ? DARK_COLD : LIGHT_COLD;
        gauge = new GaugePainter(primary, secondary, accent, alert, true);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFontFeatureSettings("tnum");
    }

    CarIcon metric(Metric metric, Reading reading) {
        double value = Metrics.number(reading);
        String readout = reading == null ? Metrics.NO_VALUE : reading.value;
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = background(bitmap);
        switch (metric.style) {
            case DIAL:
                float pad = SIZE * PAD;
                canvas.translate(pad, pad);
                gauge.draw(canvas, SIZE - 2 * pad, SIZE - 2 * pad, metric, value, readout, false);
                break;
            case ARC:
                ring(canvas, metric, value, readout);
                break;
            case BAR:
                bar(canvas, metric, value, readout);
                break;
            case NUMBER:
            default:
                number(canvas, metric, readout);
                break;
        }
        return icon(bitmap);
    }

    CarIcon glyph(int drawable) {
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = background(bitmap);
        Drawable icon = Objects.requireNonNull(context.getDrawable(drawable)).mutate();
        icon.setTint(accent);
        int size = Math.round(SIZE * GLYPH);
        int start = (SIZE - size) / 2;
        icon.setBounds(start, start, start + size, start + size);
        icon.draw(canvas);
        return icon(bitmap);
    }

    private Canvas background(Bitmap bitmap) {
        Canvas canvas = new Canvas(bitmap);
        fill.setColor(card);
        rect.set(0, 0, SIZE, SIZE);
        canvas.drawRoundRect(rect, SIZE * CORNER, SIZE * CORNER, fill);
        return canvas;
    }

    private void ring(Canvas canvas, Metric metric, double value, String readout) {
        float width = SIZE * RING;
        float radius = (SIZE * (1 - 2 * PAD) - width) / 2;
        float cx = SIZE / 2f;
        float cy = SIZE / 2f + (radius + width / 2) / 2 - radius * 0.33f;
        rect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(width);
        stroke.setColor(track);
        canvas.drawArc(rect, START, SWEEP, false, stroke);
        zone(canvas, metric, metric.min, metric.low, alert);
        zone(canvas, metric, metric.min, metric.cold, cold);
        zone(canvas, metric, metric.high, metric.max, alert);
        if (!Double.isNaN(value)) {
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(color(metric.level(value)));
            canvas.drawArc(rect, START, Math.max(1, SWEEP * metric.fraction(value)), false, stroke);
        }

        value(readout, metric, value, SIZE * 0.21f, radius * 1.3f);
        canvas.drawText(readout, cx, cy + text.getTextSize() * 0.36f, text);
        unit();
        canvas.drawText(metric.pid.unit, cx, cy + radius * 0.66f, text);
    }

    private void bar(Canvas canvas, Metric metric, double value, String readout) {
        float pad = SIZE * PAD;
        float height = SIZE * 0.09f;
        float top = SIZE * 0.63f;
        float gap = SIZE * 0.03f;
        unit();
        float unitWidth = text.measureText(metric.pid.unit);
        value(readout, metric, value, SIZE * 0.3f, SIZE - 2 * pad - unitWidth - gap);
        float valueWidth = text.measureText(readout);
        float left = (SIZE - valueWidth - gap - unitWidth) / 2;
        canvas.drawText(readout, left + valueWidth / 2, SIZE * 0.5f, text);
        unit();
        canvas.drawText(metric.pid.unit, left + valueWidth + gap + unitWidth / 2, SIZE * 0.5f, text);

        rect.set(pad, top, SIZE - pad, top + height);
        fill.setColor(track);
        canvas.drawRoundRect(rect, height / 2, height / 2, fill);
        path.reset();
        path.addRoundRect(rect, height / 2, height / 2, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        span(canvas, metric, metric.min, metric.low);
        span(canvas, metric, metric.high, metric.max);
        canvas.restore();
        if (!Double.isNaN(value)) {
            rect.right = Math.max(pad + height, pad + (SIZE - 2 * pad) * metric.fraction(value));
            fill.setColor(color(metric.level(value)));
            canvas.drawRoundRect(rect, height / 2, height / 2, fill);
        }
    }

    private void number(Canvas canvas, Metric metric, String readout) {
        value(readout, metric, Double.NaN, SIZE * 0.32f, SIZE * (1 - 2 * PAD));
        canvas.drawText(readout, SIZE / 2f, SIZE * 0.56f, text);
        unit();
        canvas.drawText(metric.pid.unit, SIZE / 2f, SIZE * 0.74f, text);
    }

    private void zone(Canvas canvas, Metric metric, double from, double to, int color) {
        if (Double.isNaN(from) || Double.isNaN(to)) {
            return;
        }
        float start = metric.fraction(from);
        float end = metric.fraction(to);
        int tint = ColorUtils.blendARGB(card, color, ZONE);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setColor(tint);
        canvas.drawArc(rect, START + SWEEP * start, SWEEP * (end - start), false, stroke);
        fill.setColor(tint);
        if (start == 0) {
            cap(canvas, START);
        }
        if (end == 1) {
            cap(canvas, START + SWEEP);
        }
    }

    private void cap(Canvas canvas, float angle) {
        double radians = Math.toRadians(angle);
        float radius = rect.width() / 2;
        canvas.drawCircle(rect.centerX() + (float) Math.cos(radians) * radius,
                rect.centerY() + (float) Math.sin(radians) * radius, stroke.getStrokeWidth() / 2, fill);
    }

    private void span(Canvas canvas, Metric metric, double from, double to) {
        if (Double.isNaN(from) || Double.isNaN(to)) {
            return;
        }
        float width = rect.width();
        fill.setColor(ColorUtils.blendARGB(card, alert, ZONE));
        canvas.drawRect(rect.left + width * metric.fraction(from), rect.top, rect.left + width * metric.fraction(to),
                rect.bottom, fill);
    }

    private void value(String readout, Metric metric, double value, float size, float width) {
        text.setTypeface(medium);
        text.setColor(metric.level(value) == Metric.Level.ALERT ? alert : primary);
        text.setTextSize(size);
        float measured = text.measureText(readout);
        if (measured > width) {
            text.setTextSize(size * width / measured);
        }
    }

    private void unit() {
        text.setTypeface(regular);
        text.setColor(secondary);
        text.setTextSize(SIZE * 0.1f);
    }

    private int color(Metric.Level level) {
        if (level == Metric.Level.ALERT) {
            return alert;
        }
        if (level == Metric.Level.COLD) {
            return cold;
        }
        return accent;
    }

    private static CarIcon icon(Bitmap bitmap) {
        return new CarIcon.Builder(IconCompat.createWithBitmap(bitmap)).build();
    }
}
