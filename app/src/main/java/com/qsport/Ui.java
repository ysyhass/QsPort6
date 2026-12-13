package com.qsport;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small helpers so the app's screens share one look. */
final class Ui {
    private Ui() {}

    static final int BG = Color.rgb(10, 14, 25);
    static final int CARD = Color.rgb(22, 29, 45);
    static final int CARD_2 = Color.rgb(32, 41, 64);
    static final int WHITE = Color.rgb(245, 247, 255);
    static final int MUTED = Color.rgb(155, 168, 190);
    static final int ACCENT = Color.rgb(104, 126, 255);
    static final int ACCENT_SOFT = Color.rgb(37, 48, 88);
    static final int GREEN = Color.rgb(82, 210, 145);
    static final int AMBER = Color.rgb(255, 190, 85);
    static final int RED = Color.rgb(255, 105, 105);

    static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }

    static GradientDrawable shape(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    /** Rounded background with a ripple, for tappable surfaces. */
    static RippleDrawable ripple(Context c, int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape(c, color, radiusDp), shape(c, Color.WHITE, radiusDp));
    }

    static TextView text(Context c, CharSequence value, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView bold(TextView t) { t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); return t; }

    static TextView label(Context c, String value) {
        TextView t = bold(text(c, value, 12, MUTED));
        t.setLetterSpacing(0.1f);
        return t;
    }

    static LinearLayout card(Context c, int color, float radiusDp, float padDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, padDp);
        l.setPadding(p, p, p, p);
        l.setBackground(shape(c, color, radiusDp));
        return l;
    }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, float top, float bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(c, top);
        p.bottomMargin = dp(c, bottom);
        return p;
    }

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** Filled button. */
    static TextView button(Context c, String label, int bg, int fg) {
        TextView b = bold(text(c, label, 15, fg));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        b.setBackground(ripple(c, bg, 16));
        b.setClickable(true);
        return b;
    }

    static View spacer(Context c, float heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, heightDp)));
        return v;
    }
}
