package hr.fer.aaobdii.obd;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Pids {
    public static final String STATUS = "Stanje";
    public static final String ENGINE = "Motor";
    public static final String FUEL_AIR = "Gorivo i zrak";
    public static final String TEMPERATURES = "Temperature";
    public static final String VEHICLE = "Vozilo";
    public static final String ELECTRICAL = "Električni sustav";
    public static final int[] LIVE_DEFAULT = {0x0C, 0x0D, 0x05, 0x04, 0x11, 0x0F, 0x10, 0x0B, 0x42, 0x2F};

    private static final String DEGREES = "\u00B0";
    private static final String CELSIUS = "\u00B0C";
    private static final String LAMBDA = "\u03BB";
    private static final String[] OBD_STANDARDS = {
            "nije prijavljeno", "OBD-II (CARB)", "OBD (EPA)", "OBD i OBD-II", "OBD-I", "nije sukladno OBD-u",
            "EOBD (Europa)", "EOBD i OBD-II", "EOBD i OBD", "EOBD, OBD i OBD-II", "JOBD (Japan)",
            "JOBD i OBD-II", "JOBD i EOBD", "JOBD, EOBD i OBD-II"
    };
    private static final String[] FUEL_TYPES = {
            "nije dostupno", "benzin", "metanol", "etanol", "dizel", "UNP", "SPP", "propan", "električni",
            "dvogorivni benzin", "dvogorivni metanol", "dvogorivni etanol", "dvogorivni UNP", "dvogorivni SPP",
            "dvogorivni propan", "dvogorivni električni", "dvogorivni električni i s izgaranjem", "hibridni benzin",
            "hibridni etanol", "hibridni dizel", "hibridni električni", "hibridni električni i s izgaranjem",
            "hibridni s regeneracijom", "dvogorivni dizel"
    };
    private static final List<Pid> ALL = new ArrayList<>();
    private static final Map<Integer, Pid> BY_ID = new HashMap<>();

    static {
        text(0x01, STATUS, "Stanje nadzora", 1,
                d -> ((d[0] & 0x80) != 0 ? "lampica kvara upaljena" : "lampica kvara ugašena")
                        + ", pohranjenih kodova: " + (d[0] & 0x7F));
        text(0x03, STATUS, "Stanje sustava goriva", 1, d -> fuelSystem(d[0]));
        text(0x1C, STATUS, "OBD standard", 1, d -> lookup(OBD_STANDARDS, d[0]));
        text(0x51, STATUS, "Vrsta goriva", 1, d -> lookup(FUEL_TYPES, d[0]));
        number(0x30, STATUS, "Zagrijavanja od brisanja kodova", "", 1, 0, d -> d[0]);
        number(0x4D, STATUS, "Vrijeme rada s upaljenom lampicom kvara", "min", 2, 0, d -> word(d));
        number(0x4E, STATUS, "Vrijeme od brisanja kodova", "min", 2, 0, d -> word(d));

        number(0x04, ENGINE, "Izračunato opterećenje motora", "%", 1, 1, d -> percent(d[0]));
        number(0x0C, ENGINE, "Broj okretaja motora", "o/min", 2, 0, d -> word(d) / 4.0);
        number(0x0E, ENGINE, "Predpaljenje", DEGREES, 1, 1, d -> d[0] / 2.0 - 64);
        number(0x11, ENGINE, "Položaj leptira gasa", "%", 1, 1, d -> percent(d[0]));
        number(0x1F, ENGINE, "Vrijeme rada od pokretanja motora", "s", 2, 0, d -> word(d));
        number(0x43, ENGINE, "Apsolutno opterećenje motora", "%", 2, 1, d -> word(d) * 100.0 / 255);
        number(0x45, ENGINE, "Relativni položaj leptira gasa", "%", 1, 1, d -> percent(d[0]));
        number(0x47, ENGINE, "Apsolutni položaj leptira gasa B", "%", 1, 1, d -> percent(d[0]));
        number(0x49, ENGINE, "Položaj papučice gasa D", "%", 1, 1, d -> percent(d[0]));
        number(0x4A, ENGINE, "Položaj papučice gasa E", "%", 1, 1, d -> percent(d[0]));
        number(0x4C, ENGINE, "Zadani položaj aktuatora leptira", "%", 1, 1, d -> percent(d[0]));
        number(0x5A, ENGINE, "Relativni položaj papučice gasa", "%", 1, 1, d -> percent(d[0]));
        number(0x61, ENGINE, "Zatraženi okretni moment", "%", 1, 0, d -> d[0] - 125);
        number(0x62, ENGINE, "Stvarni okretni moment motora", "%", 1, 0, d -> d[0] - 125);
        number(0x63, ENGINE, "Referentni okretni moment motora", "Nm", 2, 0, d -> word(d));

        number(0x06, FUEL_AIR, "Kratkoročna korekcija goriva, red 1", "%", 1, 1, d -> trim(d[0]));
        number(0x07, FUEL_AIR, "Dugoročna korekcija goriva, red 1", "%", 1, 1, d -> trim(d[0]));
        number(0x08, FUEL_AIR, "Kratkoročna korekcija goriva, red 2", "%", 1, 1, d -> trim(d[0]));
        number(0x09, FUEL_AIR, "Dugoročna korekcija goriva, red 2", "%", 1, 1, d -> trim(d[0]));
        number(0x0A, FUEL_AIR, "Tlak goriva", "kPa", 1, 0, d -> d[0] * 3);
        number(0x0B, FUEL_AIR, "Tlak u usisnoj grani", "kPa", 1, 0, d -> d[0]);
        number(0x10, FUEL_AIR, "Maseni protok zraka", "g/s", 2, 2, d -> word(d) / 100.0);
        number(0x14, FUEL_AIR, "Napon lambda sonde, red 1, sonda 1", "V", 1, 3, d -> d[0] / 200.0);
        number(0x15, FUEL_AIR, "Napon lambda sonde, red 1, sonda 2", "V", 1, 3, d -> d[0] / 200.0);
        number(0x16, FUEL_AIR, "Napon lambda sonde, red 1, sonda 3", "V", 1, 3, d -> d[0] / 200.0);
        number(0x17, FUEL_AIR, "Napon lambda sonde, red 1, sonda 4", "V", 1, 3, d -> d[0] / 200.0);
        number(0x18, FUEL_AIR, "Napon lambda sonde, red 2, sonda 1", "V", 1, 3, d -> d[0] / 200.0);
        number(0x19, FUEL_AIR, "Napon lambda sonde, red 2, sonda 2", "V", 1, 3, d -> d[0] / 200.0);
        number(0x1A, FUEL_AIR, "Napon lambda sonde, red 2, sonda 3", "V", 1, 3, d -> d[0] / 200.0);
        number(0x1B, FUEL_AIR, "Napon lambda sonde, red 2, sonda 4", "V", 1, 3, d -> d[0] / 200.0);
        number(0x22, FUEL_AIR, "Tlak u razdjelniku goriva (relativni)", "kPa", 2, 1, d -> word(d) * 0.079);
        number(0x23, FUEL_AIR, "Manometarski tlak u razdjelniku goriva", "kPa", 2, 0, d -> word(d) * 10);
        number(0x2C, FUEL_AIR, "Zadani EGR", "%", 1, 1, d -> percent(d[0]));
        number(0x2D, FUEL_AIR, "Pogreška EGR-a", "%", 1, 1, d -> trim(d[0]));
        number(0x2E, FUEL_AIR, "Zadano pročišćavanje isparavanja", "%", 1, 1, d -> percent(d[0]));
        number(0x2F, FUEL_AIR, "Razina goriva u spremniku", "%", 1, 1, d -> percent(d[0]));
        number(0x33, FUEL_AIR, "Atmosferski tlak", "kPa", 1, 0, d -> d[0]);
        number(0x44, FUEL_AIR, "Zadani omjer zraka i goriva", LAMBDA, 2, 3, d -> word(d) / 32768.0);
        number(0x52, FUEL_AIR, "Udio etanola u gorivu", "%", 1, 1, d -> percent(d[0]));
        number(0x59, FUEL_AIR, "Apsolutni tlak u razdjelniku goriva", "kPa", 2, 0, d -> word(d) * 10);
        number(0x5D, FUEL_AIR, "Trenutak ubrizgavanja goriva", DEGREES, 2, 2, d -> word(d) / 128.0 - 210);
        number(0x5E, FUEL_AIR, "Potrošnja goriva motora", "L/h", 2, 2, d -> word(d) / 20.0);

        number(0x05, TEMPERATURES, "Temperatura rashladne tekućine", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x0F, TEMPERATURES, "Temperatura usisnog zraka", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x46, TEMPERATURES, "Vanjska temperatura", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x5C, TEMPERATURES, "Temperatura ulja motora", CELSIUS, 1, 0, d -> d[0] - 40);
        number(0x3C, TEMPERATURES, "Temperatura katalizatora, red 1, sonda 1", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3D, TEMPERATURES, "Temperatura katalizatora, red 2, sonda 1", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3E, TEMPERATURES, "Temperatura katalizatora, red 1, sonda 2", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);
        number(0x3F, TEMPERATURES, "Temperatura katalizatora, red 2, sonda 2", CELSIUS, 2, 1, d -> word(d) / 10.0 - 40);

        number(0x0D, VEHICLE, "Brzina vozila", "km/h", 1, 0, d -> d[0]);
        number(0x21, VEHICLE, "Prijeđeno s upaljenom lampicom kvara", "km", 2, 0, d -> word(d));
        number(0x31, VEHICLE, "Prijeđeno od brisanja kodova", "km", 2, 0, d -> word(d));
        number(0xA6, VEHICLE, "Ukupna kilometraža", "km", 4, 1,
                d -> (((long) d[0] << 24) | (d[1] << 16) | (d[2] << 8) | d[3]) / 10.0);

        number(0x42, ELECTRICAL, "Napon upravljačkog modula", "V", 2, 2, d -> word(d) / 1000.0);
        number(0x5B, ELECTRICAL, "Preostali vijek hibridne baterije", "%", 1, 1, d -> percent(d[0]));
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
        return index >= 0 && index < table.length ? table[index] : "kod " + index;
    }

    private static String fuelSystem(int value) {
        switch (value) {
            case 0:
                return "nije prijavljeno";
            case 1:
                return "otvorena petlja, hladan motor";
            case 2:
                return "zatvorena petlja";
            case 4:
                return "otvorena petlja, opterećenje ili usporavanje";
            case 8:
                return "otvorena petlja, kvar sustava";
            case 16:
                return "zatvorena petlja, greška povratne veze";
            default:
                return "kod " + value;
        }
    }
}
