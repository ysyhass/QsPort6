package com.qsport;

import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** The soft, quick-start long-settle curves of the One UI 6 era. */
final class Motion {
    static final Interpolator ONE_UI = new PathInterpolator(0.22f, 0.25f, 0f, 1f);

    static void popIn(View v, float from) {
        v.setScaleX(from);
        v.setScaleY(from);
        v.setAlpha(0f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420).setInterpolator(ONE_UI).start();
    }
}
