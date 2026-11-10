package hr.fer.aaobdii.obd;

import java.util.Locale;

public final class Pid {
    public interface Formula {
        double apply(int[] d);
    }

    public interface Text {
        String apply(int[] d);
    }

    public final int id;
    public final String group;
    public final String name;
    public final String unit;
    public final int bytes;
    private final int decimals;
    private final Formula formula;
    private final Text text;

    Pid(int id, String group, String name, String unit, int bytes, int decimals, Formula formula, Text text) {
        this.id = id;
        this.group = group;
        this.name = name;
        this.unit = unit;
        this.bytes = bytes;
        this.decimals = decimals;
        this.formula = formula;
        this.text = text;
    }

    public String command() {
        return String.format(Locale.US, "01%02X", id);
    }

    public String label() {
        return unit.isEmpty() ? name : name + " (" + unit + ")";
    }

    public boolean isNumeric() {
        return formula != null;
    }

    public double value(int[] data) {
        return formula == null ? Double.NaN : formula.apply(data);
    }

    public String format(int[] data) {
        if (text != null) {
            return text.apply(data);
        }
        return String.format(Locale.US, "%." + decimals + "f", formula.apply(data));
    }
}
