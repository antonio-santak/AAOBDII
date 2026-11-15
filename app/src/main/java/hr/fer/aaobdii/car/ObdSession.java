package hr.fer.aaobdii.car;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import hr.fer.aaobdii.ObdManager;

/**
 * One Android Auto session (car screen open). When Android Auto goes away, polling stops;
 * the Bluetooth link is left open so the phone app keeps working if it is in use.
 */
public final class ObdSession extends Session {

    public ObdSession() {
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                ObdManager.get(getCarContext()).stopLive();
            }
        });
    }

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        return new DashboardScreen(getCarContext());
    }
}
