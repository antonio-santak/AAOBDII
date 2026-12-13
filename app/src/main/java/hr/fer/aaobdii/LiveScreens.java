package hr.fer.aaobdii;

import android.content.Context;

import java.util.HashSet;
import java.util.Set;

public final class LiveScreens {
    private static final Set<Object> VISIBLE = new HashSet<>();

    private LiveScreens() {
    }

    public static void shown(Object screen) {
        VISIBLE.add(screen);
    }

    public static void hidden(Context context, Object screen) {
        VISIBLE.remove(screen);
        if (VISIBLE.isEmpty()) {
            ObdManager.get(context).stopLive();
        }
    }
}
