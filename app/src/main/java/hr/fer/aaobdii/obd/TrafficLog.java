package hr.fer.aaobdii.obd;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class TrafficLog {
    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final int capacity;

    public TrafficLog(int capacity) {
        this.capacity = capacity;
    }

    public synchronized void add(String line) {
        lines.addLast(clock.format(new Date()) + " " + line);
        while (lines.size() > capacity) {
            lines.removeFirst();
        }
    }

    public synchronized List<String> lines() {
        return new ArrayList<>(lines);
    }
}
