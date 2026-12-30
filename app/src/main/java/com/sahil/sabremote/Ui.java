package com.sahil.sabremote;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

final class Ui {
    static final int BG = 0xFF0F1419, KEY = 0xFF222B35, ACCENT = 0xFF0D9488, RED = 0xFFDC2626,
            GREEN = 0xFF16A34A, BLUE = 0xFF2563EB, YELLOW = 0xFFCA8A04;

    static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density); }

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** Scroll wala page; content column return karta hai. */
    static LinearLayout page(Activity a) {
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(BG);
        sv.setFitsSystemWindows(true);
        LinearLayout root = column(a);
        root.setPadding(dp(a, 14), dp(a, 18), dp(a, 14), dp(a, 30));
        sv.addView(root);
        a.setContentView(sv);
        return root;
    }

    static TextView text(LinearLayout root, String s, int size) {
        TextView t = new TextView(root.getContext());
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(root.getContext(), 8), 0, dp(root.getContext(), 8));
        root.addView(t);
        return t;
    }

    static Button button(Context c, String s, int color, Runnable action) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 22));
        b.setBackground(g);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(dp(c, 60));
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setStateListAnimator(null);
        b.setOnClickListener(v -> {
            if (c.getSharedPreferences("sabremote", 0).getBoolean("vibrate", true))
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
        return b;
    }

    static void add(LinearLayout root, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        int m = dp(root.getContext(), 5);
        lp.setMargins(m, m, m, m);
        root.addView(v, lp);
    }

    /** Barabar chaudai wali line; null = khaali jagah. */
    static void row(LinearLayout root, View... views) {
        Context c = root.getContext();
        LinearLayout line = new LinearLayout(c);
        for (View v : views) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(c, 5), dp(c, 5), dp(c, 5), dp(c, 5));
            line.addView(v == null ? new View(c) : v, lp);
        }
        root.addView(line, new LinearLayout.LayoutParams(-1, -2));
    }
}
