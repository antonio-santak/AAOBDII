package hr.fer.aaobdii.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

import java.util.Locale;

public final class Views {
    private Views() {
    }

    public static void applyWindowInsets(View root) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    public static int color(Context context, int attr) {
        TypedArray values = context.obtainStyledAttributes(new int[] {attr});
        try {
            return values.getColor(0, 0xFFFFFFFF);
        } finally {
            values.recycle();
        }
    }

    public static String sentence(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.substring(0, 1).toUpperCase(Locale.getDefault()) + text.substring(1);
    }
}
