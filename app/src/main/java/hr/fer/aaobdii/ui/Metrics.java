package hr.fer.aaobdii.ui;

import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Pid;
import hr.fer.aaobdii.obd.Pids;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.ui.Metric.Group;
import hr.fer.aaobdii.ui.Metric.Style;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Metrics {
    public static final int MAX_SELECTED = 12;
    public static final String NO_VALUE = "–";

    private static final double NONE = Double.NaN;
    private static final List<Metric> ALL = new ArrayList<>();

    static {
        dial(Group.DRIVING, 0x0D, 240, 40, NONE);
        dial(Group.DRIVING, 0x0C, 8000, 1000, 6500);
        percent(Group.DRIVING, 0x11, 0x04, 0x49, 0x5A);
        number(Group.DRIVING, 0x1F);

        number(Group.ENGINE, 0x43);
        percent(Group.ENGINE, 0x45, 0x47, 0x4A, 0x4C);
        number(Group.ENGINE, 0x0E, 0x61, 0x62, 0x63);

        arc(Group.TEMPERATURES, 0x05, 40, 130, 60, NONE, 110);
        arc(Group.TEMPERATURES, 0x5C, 40, 150, 60, NONE, 130);
        arc(Group.TEMPERATURES, 0x0F, -20, 80, NONE, NONE, NONE);
        arc(Group.TEMPERATURES, 0x46, -20, 50, 3, NONE, NONE);
        for (int id = 0x3C; id <= 0x3F; id++) {
            arc(Group.TEMPERATURES, id, 0, 1000, NONE, NONE, NONE);
        }

        add(Group.FUEL, 0x2F, Style.BAR, 0, 100, 0, NONE, 10, NONE);
        number(Group.FUEL, 0x5E, 0x0A, 0x22, 0x23, 0x59, 0x5D, 0x44, 0x52, 0x06, 0x07, 0x08, 0x09);

        number(Group.AIR, 0x0B, 0x10, 0x33);
        percent(Group.AIR, 0x2C);
        number(Group.AIR, 0x2D);
        percent(Group.AIR, 0x2E);
        number(Group.AIR, 0x14, 0x15, 0x16, 0x17, 0x18, 0x19, 0x1A, 0x1B);

        arc(Group.ELECTRICAL, 0x42, 10, 16, NONE, 11.8, 15);
        percent(Group.ELECTRICAL, 0x5B);

        number(Group.COUNTERS, 0xA6, 0x31, 0x4E, 0x30, 0x21, 0x4D);
    }

    private Metrics() {
    }

    public static List<Metric> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static List<Metric> of(Collection<Integer> ids) {
        List<Metric> metrics = new ArrayList<>();
        for (Metric metric : ALL) {
            if (ids.contains(metric.pid.id)) {
                metrics.add(metric);
            }
        }
        return metrics;
    }

    public static List<Metric> available(List<Metric> metrics, Set<Integer> supported) {
        if (supported.isEmpty()) {
            return metrics;
        }
        List<Metric> available = new ArrayList<>();
        for (Metric metric : metrics) {
            if (supported.contains(metric.pid.id)) {
                available.add(metric);
            }
        }
        return available;
    }

    public static List<Integer> recommended() {
        List<Integer> ids = new ArrayList<>();
        for (int id : Pids.LIVE_DEFAULT) {
            ids.add(id);
        }
        return ids;
    }

    public static Map<String, Reading> readings(ObdResult result) {
        Map<String, Reading> readings = new HashMap<>();
        if (result != null) {
            for (Reading reading : result.readings) {
                readings.put(reading.name, reading);
            }
        }
        return readings;
    }

    public static double number(Reading reading) {
        if (reading == null) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(reading.value);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static void dial(Group group, int id, double max, double step, double high) {
        add(group, id, Style.DIAL, 0, max, step, NONE, NONE, high);
    }

    private static void arc(Group group, int id, double min, double max, double cold, double low, double high) {
        add(group, id, Style.ARC, min, max, 0, cold, low, high);
    }

    private static void percent(Group group, int... ids) {
        for (int id : ids) {
            add(group, id, Style.BAR, 0, 100, 0, NONE, NONE, NONE);
        }
    }

    private static void number(Group group, int... ids) {
        for (int id : ids) {
            add(group, id, Style.NUMBER, 0, 0, 0, NONE, NONE, NONE);
        }
    }

    private static void add(Group group, int id, Style style, double min, double max, double step, double cold,
                            double low, double high) {
        Pid pid = Pids.get(id);
        if (pid != null && pid.isNumeric()) {
            ALL.add(new Metric(pid, group, style, min, max, step, cold, low, high));
        }
    }
}
