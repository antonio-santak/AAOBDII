package hr.fer.aaobdii.car;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

public final class ObdSession extends Session {
    private static int active;

    public ObdSession() {
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onCreate(@NonNull LifecycleOwner owner) {
                active++;
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                active--;
            }
        });
    }

    public static boolean isActive() {
        return active > 0;
    }

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        return new DashboardScreen(getCarContext());
    }
}
