package hr.fer.aaobdii;

import android.content.Context;
import android.content.SharedPreferences;

import hr.fer.aaobdii.obd.Pids;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ObdPreferences {
    private static final String PREFERENCES = "aaobdii";
    private static final String KEY_ADDRESS = "device_address";
    private static final String KEY_NAME = "device_name";
    private static final String KEY_PROTOCOL = "protocol";
    private static final String KEY_INTERVAL = "interval_ms";
    private static final String KEY_LIVE_PIDS = "live_pids";
    private static final String KEY_SETUP_DONE = "setup_done";

    private ObdPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    public static String savedAddress(Context context) {
        return prefs(context).getString(KEY_ADDRESS, null);
    }

    public static String savedName(Context context) {
        return prefs(context).getString(KEY_NAME, null);
    }

    public static void saveAdapter(Context context, String address, String name) {
        prefs(context).edit().putString(KEY_ADDRESS, address).putString(KEY_NAME, name).apply();
    }

    public static int protocol(Context context) {
        return prefs(context).getInt(KEY_PROTOCOL, 0);
    }

    public static void saveProtocol(Context context, int protocol) {
        prefs(context).edit().putInt(KEY_PROTOCOL, protocol).apply();
    }

    public static long liveInterval(Context context) {
        long value = prefs(context).getLong(KEY_INTERVAL, ObdManager.DEFAULT_INTERVAL_MS);
        return Math.max(ObdManager.MIN_INTERVAL_MS, Math.min(ObdManager.MAX_INTERVAL_MS, value));
    }

    public static void saveInterval(Context context, long intervalMs) {
        prefs(context).edit().putLong(KEY_INTERVAL, intervalMs).apply();
    }

    public static List<Integer> livePids(Context context) {
        List<Integer> ids = new ArrayList<>();
        String saved = prefs(context).getString(KEY_LIVE_PIDS, null);
        if (saved != null) {
            for (String part : saved.split(",")) {
                if (part.matches("[0-9A-F]{2}")) {
                    ids.add(Integer.parseInt(part, 16));
                }
            }
        }
        if (ids.isEmpty()) {
            for (int id : Pids.LIVE_DEFAULT) {
                ids.add(id);
            }
        }
        return ids;
    }

    public static void saveLivePids(Context context, List<Integer> ids) {
        StringBuilder text = new StringBuilder();
        for (int id : ids) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(String.format(Locale.US, "%02X", id));
        }
        prefs(context).edit()
                .putString(KEY_LIVE_PIDS, text.toString())
                .putBoolean(KEY_SETUP_DONE, true)
                .apply();
    }

    public static boolean isSetupDone(Context context) {
        return prefs(context).getBoolean(KEY_SETUP_DONE, false);
    }
}
