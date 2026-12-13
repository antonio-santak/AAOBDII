package hr.fer.aaobdii.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;

import hr.fer.aaobdii.R;
import hr.fer.aaobdii.obd.Reading;

public final class DialView extends View {
    private static final float ASPECT = 0.93f;
    private static final int MAX_HEIGHT_DP = 240;

    private final GaugePainter painter;
    private final int maxHeight;
    private Metric metric;
    private double value = Double.NaN;
    private String readout = Metrics.NO_VALUE;
    private boolean stale;

    public DialView(Context context) {
        this(context, null);
    }

    public DialView(Context context, AttributeSet attrs) {
        super(context, attrs);
        painter = new GaugePainter(Views.color(context, android.R.attr.textColorPrimary),
                Views.color(context, android.R.attr.textColorSecondary),
                Views.color(context, android.R.attr.colorAccent), context.getColor(R.color.error), false);
        int limit = Math.min(MAX_HEIGHT_DP, getResources().getConfiguration().screenHeightDp / 2);
        maxHeight = Math.round(limit * getResources().getDisplayMetrics().density);
    }

    public Metric getMetric() {
        return metric;
    }

    public void setMetric(Metric metric) {
        this.metric = metric;
        describe();
        invalidate();
    }

    public void setReading(Reading reading, boolean stale) {
        double newValue = Metrics.number(reading);
        String newReadout = reading == null ? Metrics.NO_VALUE : reading.value;
        if (newReadout.equals(readout) && stale == this.stale) {
            return;
        }
        value = newValue;
        readout = newReadout;
        this.stale = stale;
        describe();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Math.min(Math.round(width * ASPECT), maxHeight);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (metric != null) {
            painter.draw(canvas, getWidth(), getHeight(), metric, value, readout, stale);
        }
    }

    private void describe() {
        if (metric != null) {
            setContentDescription(metric.pid.name + " " + readout + " " + metric.pid.unit);
        }
    }
}
