package hr.fer.aaobdii.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import hr.fer.aaobdii.R;

public final class BarView extends View {
    private static final int STALE_ALPHA = 102;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int track;
    private final int accent;
    private final int alert;
    private final int cold;
    private float fraction = -1;
    private Metric.Level level = Metric.Level.NORMAL;
    private boolean stale;

    public BarView(Context context) {
        this(context, null);
    }

    public BarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        track = context.getColor(R.color.track);
        accent = Views.color(context, android.R.attr.colorAccent);
        alert = context.getColor(R.color.error);
        cold = context.getColor(R.color.cold);
    }

    public void setValue(float fraction, Metric.Level level, boolean stale) {
        if (fraction == this.fraction && level == this.level && stale == this.stale) {
            return;
        }
        this.fraction = fraction;
        this.level = level;
        this.stale = stale;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = getHeight() / 2f;
        rect.set(0, 0, getWidth(), getHeight());
        paint.setColor(track);
        canvas.drawRoundRect(rect, radius, radius, paint);
        if (fraction < 0) {
            return;
        }
        rect.right = Math.max(getHeight(), getWidth() * fraction);
        if (level == Metric.Level.ALERT) {
            paint.setColor(alert);
        } else if (level == Metric.Level.COLD) {
            paint.setColor(cold);
        } else {
            paint.setColor(accent);
        }
        paint.setAlpha(stale ? STALE_ALPHA : 255);
        canvas.drawRoundRect(rect, radius, radius, paint);
    }
}
