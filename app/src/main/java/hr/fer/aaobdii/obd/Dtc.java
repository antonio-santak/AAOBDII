package hr.fer.aaobdii.obd;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class Dtc {
    private static final String SYSTEMS = "PCBU";

    private final Properties descriptions = new Properties();

    public synchronized void load(InputStream in) throws IOException {
        descriptions.load(new InputStreamReader(in, "UTF-8"));
    }

    public synchronized String describe(String code) {
        String text = descriptions.getProperty(code);
        if (text != null) {
            return text;
        }
        return code.charAt(1) == '1' ? "kod specifičan za proizvođača, pogledajte servisni priručnik" : "opis nije dostupan";
    }

    public static String code(int value) {
        return String.format(Locale.US, "%c%d%03X", SYSTEMS.charAt((value >> 14) & 3), (value >> 12) & 3, value & 0xFFF);
    }

    public static List<String> parse(ElmResponse response, int service) {
        List<String> codes = new ArrayList<>();
        for (int[] frame : response.frames(service)) {
            int start = frame.length % 2 == 0 ? 2 : 1;
            for (int i = start; i + 1 < frame.length; i += 2) {
                int value = (frame[i] << 8) | frame[i + 1];
                String code = code(value);
                if (value != 0 && !codes.contains(code)) {
                    codes.add(code);
                }
            }
        }
        return codes;
    }
}
