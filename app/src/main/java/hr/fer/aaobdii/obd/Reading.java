package hr.fer.aaobdii.obd;

import java.util.Locale;

public final class Reading {
    public final String group;
    public final String name;
    public final String value;
    public final String unit;
    public final long time;

    public Reading(String group, String name, String value, String unit) {
        this.group = group;
        this.name = name;
        this.value = value;
        this.unit = unit;
        this.time = System.currentTimeMillis();
    }

    public boolean matches(String filter) {
        return (group + " " + name + " " + value + " " + unit).toLowerCase(Locale.US).contains(filter);
    }

    public String line() {
        String text = unit.isEmpty() ? value : value + " " + unit;
        return name.isEmpty() ? text : name + ": " + text;
    }
}
