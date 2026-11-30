package com.example.tecapp;

import android.app.Activity;
import android.graphics.Insets;
import android.view.View;
import android.view.WindowInsets;

/** Draws a screen behind the system bars and pads its root so nothing sits under them. */
final class EdgeToEdge {

    private EdgeToEdge() {}

    static void apply(Activity activity, View root) {
        activity.getWindow().setDecorFitsSystemWindows(false);
        int pad = root.getPaddingLeft();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom);
            return WindowInsets.CONSUMED;
        });
    }
}
