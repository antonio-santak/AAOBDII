package hr.fer.aaobdii.car;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.car.app.Screen;

/**
 * Limits how often a screen asks the host for a new template. ObdManager can publish
 * every 100 ms; the car display does not need more than about two updates a second.
 */
final class CarRefresh {
    private static final long MIN_GAP_MS = 500;

    private final Screen screen;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable run = this::invalidateNow;
    private long last;
    private boolean pending;

    CarRefresh(Screen screen) {
        this.screen = screen;
    }

    void request() {
        long wait = last + MIN_GAP_MS - SystemClock.elapsedRealtime();
        if (wait <= 0) {
            invalidateNow();
        } else if (!pending) {
            pending = true;
            main.postDelayed(run, wait);
        }
    }

    void cancel() {
        pending = false;
        main.removeCallbacks(run);
    }

    private void invalidateNow() {
        pending = false;
        last = SystemClock.elapsedRealtime();
        screen.invalidate();
    }
}
