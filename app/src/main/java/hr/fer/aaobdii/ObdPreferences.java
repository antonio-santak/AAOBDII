package hr.fer.aaobdii;

import android.content.Context;
import android.content.SharedPreferences;

import hr.fer.aaobdii.obd.Pids;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-only access to the settings MainActivity saves (adapter address, live PIDs, interval),
 * so the car screens use the same adapter and values the user picked on the phone.
 * Keys and formats must stay identical to the ones in MainActivity.
 */
public final class ObdPreferences {
    static final String PREFERENCES = "aaobdii";
    static final String KEY_ADDRESS = "device_address";
    static final String KEY_INTERVAL = "interval_ms";
    static final String KEY_LIVE_PIDS = "live_pids";

    private ObdPreferences() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    /** Bluetooth address of the last adapter chosen on the phone, or null. */
    public static String savedAddress(Context context) {
        return prefs(context).getString(KEY_ADDRESS, null);
    }

    public static long liveInterval(Context context) {
        long value = prefs(context).getLong(KEY_INTERVAL, ObdManager.DEFAULT_INTERVAL_MS);
        return Math.max(ObdManager.MIN_INTERVAL_MS, Math.min(ObdManager.MAX_INTERVAL_MS, value));
    }

    /** Live PIDs selected on the phone ("0C,0D,05"), or Pids.LIVE_DEFAULT if none were saved. */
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
}
