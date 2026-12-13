package hr.fer.aaobdii.ui;

import hr.fer.aaobdii.R;
import hr.fer.aaobdii.obd.Pid;

public final class Metric {
    public enum Style {
        DIAL, ARC, BAR, NUMBER
    }

    public enum Level {
        NORMAL, COLD, ALERT
    }

    public enum Group {
        DRIVING(R.string.group_driving),
        ENGINE(R.string.group_engine),
        TEMPERATURES(R.string.group_temperatures),
        FUEL(R.string.group_fuel),
        AIR(R.string.group_air),
        ELECTRICAL(R.string.group_electrical),
        COUNTERS(R.string.group_counters);

        public final int title;

        Group(int title) {
            this.title = title;
        }
    }

    public final Pid pid;
    public final Group group;
    public final Style style;
    public final double min;
    public final double max;
    public final double step;
    public final double cold;
    public final double low;
    public final double high;

    Metric(Pid pid, Group group, Style style, double min, double max, double step, double cold, double low,
           double high) {
        this.pid = pid;
        this.group = group;
        this.style = style;
        this.min = min;
        this.max = max;
        this.step = step;
        this.cold = cold;
        this.low = low;
        this.high = high;
    }

    public boolean hasScale() {
        return style != Style.NUMBER;
    }

    public float fraction(double value) {
        if (Double.isNaN(value) || max <= min) {
            return 0;
        }
        return (float) Math.max(0, Math.min(1, (value - min) / (max - min)));
    }

    public Level level(double value) {
        if (value >= high || value <= low) {
            return Level.ALERT;
        }
        if (value < cold) {
            return Level.COLD;
        }
        return Level.NORMAL;
    }

    public double labelScale() {
        return step >= 1000 ? 1000 : 1;
    }
}
