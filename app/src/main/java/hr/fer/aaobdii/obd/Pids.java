package hr.fer.aaobdii.obd;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Pids {
    public static final String STATUS = "Status";
    public static final String ENGINE = "Engine";
    public static final String FUEL_AIR = "Fuel and air";
    public static final String TEMPERATURES = "Temperatures";
    public static final String VEHICLE = "Vehicle";
    public static final String ELECTRICAL = "Electrical";
    public static final int[] LIVE_DEFAULT = {0x0C, 0x0D, 0x05, 0x04, 0x11, 0x0F, 0x10, 0x0B, 0x42, 0x2F};

    private static final String DEGREES = "\u00B0";
    private static final String CELSIUS = "\u00B0C";
    private static final String LAMBDA = "\u03BB";
    private static final String[] OBD_STANDARDS = {
            "not reported", "OBD-II (CARB)", "OBD (EPA)", "OBD and OBD-II", "OBD-I", "not OBD compliant",
            "EOBD (Europe)", "EOBD and OBD-II", "EOBD and OBD", "EOBD, OBD and OBD-II", "JOBD (Japan)",
            "JOBD and OBD-II", "JOBD and EOBD", "JOBD, EOBD and OBD-II"
    };
    private static final String[] FUEL_TYPES = {
            "not available", "gasoline", "methanol", "ethanol", "diesel", "LPG", "CNG", "propane", "electric",
            "bifuel gasoline", "bifuel methanol", "bifuel ethanol", "bifuel LPG", "bifuel CNG", "bifuel propane",
            "bifuel electricity", "bifuel electric and combustion", "hybrid gasoline", "hybrid ethanol",
            "hybrid diesel", "hybrid electric", "hybrid electric and combustion", "hybrid regenerative",
            "bifuel diesel"
    };
    private static final List<Pid> ALL = new ArrayList<>();
    private static final Map<Integer, Pid> BY_ID = new HashMap<>();

    static {
        text(0x01, STATUS, "Monitor status", 1,
                d -> ((d[0] & 0x80) != 0 ? "MIL on" : "MIL off") + ", " + (d[0] & 0x7F) + " stored DTC");
        text(0x03, STATUS, "Fuel system status", 1, d -> fuelSystem(d[0]));
        text(0x1C, STATUS, "OBD standard", 1, d -> lookup(OBD_STANDARDS, d[0]));
        text(0x51, STATUS, "Fuel type", 1, d -> lookup(FUEL_TYPES, d[0]));
        number(0x30, STATUS, "Warm-ups since codes cleared", "", 1, 0, d -> d[0]);
        number(0x4D, STATUS, "Time run with MIL on", "min", 2, 0, d -> word(d));
        number(0x4E, STATUS, "Time since codes cleared", "min", 2, 0, d -> word(d));

        number(0x04, ENGINE, "Calculated engine load", "%", 1, 1, d -> percent(d[0]));
        number(0x0C, ENGINE, "Engine speed", "rpm", 2, 0, d -> word(d) / 4.0);
        number(0x0E, ENGINE, "Timing advance", DEGREES, 1, 1, d -> d[0] / 2.0 - 64);
        number(0x11, ENGINE, "Throttle position", "%", 1, 1, d -> percent(d[0]));
        number(0x1F, ENGINE, "Run time since engine start", "s", 2, 0, d -> word(d));
        number(0x43, ENGINE, "Absolute engine load", "%", 2, 1, d -> word(d) * 100.0 / 255);
        number(0x45, ENGINE, "Relative throttle position", "%", 1, 1, d -> percent(d[0]));
        number(0x47, ENGINE, "Absolute throttle position B", "%", 1, 1, d -> percent(d[0]));
        number(0x49, ENGINE, "Accelerator pedal position D", "%", 1, 1, d -> percent(d[0]));
        number(0x4A, ENGINE, "Accelerator pedal position E", "%", 1, 1, d -> percent(d[0]));
        number(0x4C, ENGINE, "Commanded throttle actuator", "%", 1, 1, d -> percent(d[0]));
        number(0x5A, ENGINE, "Relative accelerator pedal position", "%", 1, 1, d -> percent(d[0]));
        number(0x61, ENGINE, "Driver demand torque", "%", 1, 0, d -> d[0] - 125);
        number(0x62, ENGINE, "Actual engine torque", "%", 1, 0, d -> d[0] - 125);
        number(0x63, ENGINE, "Engine reference torque", "Nm", 2, 0, d -> word(d));

        number(0x06, FUEL_AIR, "Short term fuel trim bank 1", "%", 1, 1, d -> trim(d[0]));
        number(0x07, FUEL_AIR, "Long term fuel trim bank 1", "%", 1, 1, d -> trim(d[0]));
        number(0x08, FUEL_AIR, "Short term fuel trim bank 2", "%", 1, 1, d -> trim(d[0]));
        number(0x09, FUEL_AIR, "Long term fuel trim bank 2", "%", 1, 1, d -> trim(d[0]));
        number(0x0A, FUEL_AIR, "Fuel pressure", "kPa", 1, 0, d -> d[0] * 3);
        number(0x0B, FUEL_AIR, "Intake manifold pressure", "kPa", 1, 0, d -> d[0]);
        number(0x10, FUEL_AIR, "Mass air flow", "g/s", 2, 2, d -> word(d) / 100.0);
        number(0x14, FUEL_AIR, "O2 sensor B1S1 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x15, FUEL_AIR, "O2 sensor B1S2 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x16, FUEL_AIR, "O2 sensor B1S3 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x17, FUEL_AIR, "O2 sensor B1S4 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x18, FUEL_AIR, "O2 sensor B2S1 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x19, FUEL_AIR, "O2 sensor B2S2 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x1A, FUEL_AIR, "O2 sensor B2S3 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x1B, FUEL_AIR, "O2 sensor B2S4 voltage", "V", 1, 3, d -> d[0] / 200.0);
        number(0x22, FUEL_AIR, "Fuel rail pressure (relative)", "kPa", 2, 1, d -> word(d) * 0.079);
        number(0x23, FUEL_AIR, "Fuel rail gauge pressure", "kPa", 2, 0, d -> word(d) * 10);
        number(0x2C, FUEL_AIR, "Commanded EGR", "%", 1, 1, d -> percent(d[0]));
        number(0x2D, FUEL_AIR, "EGR error", "%", 1, 1, d -> trim(d[0]));
        number(0x2E, FUEL_AIR, "Commanded evaporative purge", "%", 1, 1, d -> percent(d[0]));
        number(0x2F, FUEL_AIR, "Fuel tank level", "%", 1, 1, d -> percent(d[0]));
        number(0x33, FUEL_AIR, "Barometric pressure", "kPa", 1, 0, d -> d[0]);
        number(0x44, FUEL_AIR, "Commanded air-fuel ratio", LAMBDA, 2, 3, d -> word(d) / 32768.0);
        number(0x52, FUEL_AIR, "Ethanol fuel", "%", 1, 1, d -> percent(d[0]));
        number(0x59, FUEL_AIR, "Fuel rail absolute pressure", "kPa", 2, 0, d -> word(d) * 10);
        number(0x5D, FUEL_AIR, "Fuel injection timing", DEGREES, 2, 2, d -> word(d) / 128.0 - 210);
        number(0x5E, FUEL_AIR, "Engine fuel rate", "L/h", 2, 2, d -> word(d) / 20.0);

        number(0x05, TEMPERATURES, "Coolant temperature", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x0F, TEMPERATURES, "Intake air temperature", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x46, TEMPERATURES, "Ambient air temperature", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x5C, TEMPERATURES, "Engine oil temperature", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x3C, TEMPERATURES, "Catalyst temperature B1S1", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3D, TEMPERATURES, "Catalyst temperature B2S1", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3E, TEMPERATURES, "Catalyst temperature B1S2", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3F, TEMPERATURES, "Catalyst temperature B2S2", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);

        number(0x0D, VEHICLE, "Vehicle speed", "km/h", 1, 0, d -> d[0]);
        number(0x21, VEHICLE, "Distance with MIL on", "km", 2, 0, d -> word(d));
        number(0x31, VEHICLE, "Distance since codes cleared", "km", 2, 0, d -> word(d));
        number(0xA6, VEHICLE, "Odometer", "km", 4, 1,
                d -> (((long) d[0] << 24) | (d[1] << 16) | (d[2] << 8) | d[3]) / 10.0);

        number(0x42, ELECTRICAL, "Control module voltage", "V", 2, 2, d -> word(d) / 1000.0);
        number(0x5B, ELECTRICAL, "Hybrid battery remaining life", "%", 1, 1, d -> percent(d[0]));
    }

    private Pids() {
    }

    public static List<Pid> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static Pid get(int id) {
        return BY_ID.get(id);
    }

    private static void number(int id, String group, String name, String unit, int bytes, int decimals,
                               Pid.Formula formula) {
        add(new Pid(id, group, name, unit, bytes, decimals, formula, null));
    }

    private static void text(int id, String group, String name, int bytes, Pid.Text text) {
        add(new Pid(id, group, name, "", bytes, 0, null, text));
    }

    private static void add(Pid pid) {
        ALL.add(pid);
        BY_ID.put(pid.id, pid);
    }

    private static double word(int[] d) {
        return d[0] * 256 + d[1];
    }

    private static double percent(int value) {
        return value * 100.0 / 255;
    }

    private static double trim(int value) {
        return value * 100.0 / 128 - 100;
    }

    private static String lookup(String[] table, int index) {
        return index >= 0 && index < table.length ? table[index] : "code " + index;
    }

    private static String fuelSystem(int value) {
        switch (value) {
            case 0:
                return "not reported";
            case 1:
                return "open loop, engine cold";
            case 2:
                return "closed loop";
            case 4:
                return "open loop, load or deceleration";
            case 8:
                return "open loop, system failure";
            case 16:
                return "closed loop, feedback fault";
            default:
                return "code " + value;
        }
    }
}
