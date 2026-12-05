package com.wl.watchdesk;

import android.content.Context;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** 浮层基类：淡入，关闭后由 Activity 移除。 */
public abstract class Overlay extends View {

    protected final LauncherActivity act;

    public Overlay(LauncherActivity a) {
        super(a);
        act = a;
        setFocusable(true);
        setClickable(true);
    }

    public void open() {
        setAlpha(0f);
        setTranslationY(Ui.u(16));
        setScaleX(0.96f);
        setScaleY(0.96f);
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
    }

    public void close() {
        animate().alpha(0f).translationY(Ui.u(12)).scaleX(0.97f).scaleY(0.97f)
                .setDuration(170).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    public void run() {
                        act.removeOverlay(Overlay.this);
                    }
                }).start();
    }

    public boolean onBack() {
        close();
        return true;
    }
}
