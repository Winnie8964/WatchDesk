package com.wl.watchdesk;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.Calendar;
import java.util.Locale;

/** 开屏表盘：大号时间 + 日期 + 电量，右划进入桌面，上划打开应用抽屉。 */
public class ClockView extends View {

    public Runnable onSwipeUp;
    public Runnable onSwipeRight;

    private final Prefs prefs;
    private int level = -1;
    private boolean charging;
    private boolean receiverOn;
    private float intro = 1f;
    private boolean animating = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        public void run() {
            if (getVisibility() == VISIBLE) invalidate();
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver batteryRx = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            int lv = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (lv >= 0 && scale > 0) level = Math.min(100, lv * 100 / scale);
            int st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING
                    || st == BatteryManager.BATTERY_STATUS_FULL;
            invalidate();
        }
    };

    private float downX, downY;

    private static final String[] WEEK = {"日", "一", "二", "三", "四", "五", "六"};

    public ClockView(Context c, Prefs p) {
        super(c);
        prefs = p;
        setFocusable(true);
        setClickable(true);
    }

    public void playIntro() {
        if (animating) return;
        animating = true;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(520);
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                intro = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                animating = false;
                intro = 1f;
            }

            @Override
            public void onAnimationCancel(android.animation.Animator a) {
                animating = false;
            }
        });
        va.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!receiverOn) {
            try {
                getContext().registerReceiver(batteryRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                receiverOn = true;
            } catch (Exception ignored) {
            }
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
        playIntro();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(tick);
        if (receiverOn) {
            try {
                getContext().unregisterReceiver(batteryRx);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                return true;
            case MotionEvent.ACTION_UP:
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > Math.abs(dy) * 1.35f && dx > Ui.u(46)) {
                    if (onSwipeRight != null) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        onSwipeRight.run();
                    }
                } else if (dy < -Ui.u(46) && Math.abs(dy) > Math.abs(dx) * 1.4f && onSwipeUp != null) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    onSwipeUp.run();
                }
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        Ui.bg(c);
        drawBackdrop(c);

        Calendar cal = Calendar.getInstance();
        boolean is24 = DateFormat.is24HourFormat(getContext());
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        int second = cal.get(Calendar.SECOND);

        c.save();
        float s = 0.96f + 0.04f * intro;
        c.scale(s, s, Ui.W / 2f, Ui.H * 0.45f);
        c.saveLayerAlpha(0, 0, Ui.W, Ui.H, (int) (255 * intro));

        if (prefs.clockStyle() == 1) {
            drawAnalog(c, cal, hour, minute, second);
        } else {
            drawDigital(c, cal, is24, hour, minute, second);
        }
        c.restore();
        c.restore();

        drawHints(c);
    }

    private void drawBackdrop(Canvas c) {
        Ui.glow(c, Ui.W * 0.5f, Ui.H * 0.30f, Ui.W * 0.95f, 0x1E000000 | (Ui.ACCENT & 0x00FFFFFF));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x14FFFFFF);
        p.setStrokeWidth(Ui.u(0.8f));
        c.drawCircle(Ui.W / 2f, Ui.H * 0.36f, Ui.u(96), p);
        p.setColor(0x0DFFFFFF);
        c.drawCircle(Ui.W / 2f, Ui.H * 0.36f, Ui.u(78), p);

        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(Ui.TF_MED);
        t.setTextSize(Ui.u(8));
        t.setColor(Ui.TXT3);
        String brand = "腕 上 桌 面";
        c.drawText(brand, Ui.W / 2f - t.measureText(brand) / 2f, Ui.u(28), t);

        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(0x66FFFFFF);
        c.drawCircle(Ui.W / 2f, Ui.u(37), Ui.u(0.9f), dot);
    }

    private void drawDigital(Canvas c, Calendar cal, boolean is24, int hour, int minute, int second) {
        int h12 = hour % 12;
        if (h12 == 0) h12 = 12;
        String hm = String.format(Locale.US, is24 ? "%02d:%02d" : "%d:%02d",
                is24 ? hour : h12, minute);

        float cx = Ui.W / 2f;
        float baseY = Ui.H * 0.44f;
        float size = 62;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Ui.TF_MED);
        p.setTextSize(Ui.u(size));
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Ui.TXT);
        c.drawText(hm, cx, baseY, p);

        float tw = p.measureText(hm);
        if (prefs.showSeconds()) {
            Ui.text(c, String.format(Locale.US, "%02d", second), cx + tw / 2f + Ui.u(4),
                    baseY - Ui.u(2), 12, Ui.ACCENT_2, Ui.TF_MED, Paint.Align.LEFT);
        }
        if (!is24) {
            Ui.text(c, hour < 12 ? "AM" : "PM", cx + tw / 2f + Ui.u(4), baseY - Ui.u(20),
                    8, Ui.TXT3, Ui.TF_MED, Paint.Align.LEFT);
        }

        String date = (cal.get(Calendar.MONTH) + 1) + "月" + cal.get(Calendar.DAY_OF_MONTH) + "日";
        String week = " 星期" + WEEK[cal.get(Calendar.DAY_OF_WEEK) - 1];
        float dy = baseY + Ui.u(42);
        float dw = Ui.measure(date, 13.5f, Ui.TF_LIGHT);
        float ww = Ui.measure(week, 13.5f, Ui.TF_LIGHT);
        float dx0 = cx - (dw + ww) / 2f;
        Ui.text(c, date, dx0, dy, 13.5f, Ui.TXT2, Ui.TF_LIGHT, Paint.Align.LEFT);
        Ui.text(c, week, dx0 + dw, dy, 13.5f, Ui.TXT3, Ui.TF_LIGHT, Paint.Align.LEFT);

        drawDivider(c, dy + Ui.u(12));
        drawBattery(c, cx, dy + Ui.u(34));
    }

    private void drawDivider(Canvas c, float y) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x1FFFFFFF);
        p.setStrokeWidth(Ui.u(0.8f));
        float half = Ui.u(52);
        c.drawLine(Ui.W / 2f - half, y, Ui.W / 2f + half, y, p);
        p.setColor(Ui.ACCENT & 0x40FFFFFF);
        c.drawCircle(Ui.W / 2f, y, Ui.u(2), p);
    }

    private void drawBattery(Canvas c, float cx, float cy) {
        if (!prefs.showBattery()) return;
        float w = Ui.u(60), hh = Ui.u(16);
        RectF r = new RectF(cx - w / 2f, cy - hh / 2f, cx + w / 2f, cy + hh / 2f);
        Ui.rect(c, r, Ui.u(8), 0x10FFFFFF, 0x22FFFFFF, 0.8f);
        if (level >= 0) {
            float fw = (w - Ui.u(4)) * level / 100f;
            RectF f = new RectF(r.left + Ui.u(2), r.top + Ui.u(2), r.left + Ui.u(2) + fw, r.bottom - Ui.u(2));
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            fp.setColor((charging ? Ui.OK : Ui.ACCENT) & 0x55FFFFFF);
            c.drawRoundRect(f, Ui.u(6), Ui.u(6), fp);
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setColor((charging ? Ui.OK : Ui.ACCENT) & 0xA0FFFFFF);
            edge.setStrokeWidth(Ui.u(0.8f));
            edge.setStyle(Paint.Style.STROKE);
            c.drawRoundRect(f, Ui.u(6), Ui.u(6), edge);
        }
        String txt = level >= 0 ? (level + "%") : "电量 --";
        Ui.text(c, txt, cx, cy + Ui.u(4), 9, Ui.TXT2, Ui.TF_MED, Paint.Align.CENTER);
        if (charging) {
            Ui.text(c, "充电中", cx + w / 2f + Ui.u(10), cy + Ui.u(4), 8, Ui.OK, Ui.TF_REG, Paint.Align.LEFT);
        }
    }

    private void drawAnalog(Canvas c, Calendar cal, int hour, int minute, int second) {
        float cx = Ui.W / 2f;
        float cy = Ui.H * 0.40f;
        float r = Ui.u(78);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x2AFFFFFF);
        p.setStrokeWidth(Ui.u(0.9f));
        c.drawCircle(cx, cy, r, p);
        p.setColor(0x12FFFFFF);
        c.drawCircle(cx, cy, r - Ui.u(4), p);

        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60.0 - Math.PI / 2;
            float len = (i % 5 == 0) ? Ui.u(6) : Ui.u(3);
            float x1 = (float) (cx + Math.cos(a) * (r - Ui.u(5)));
            float y1 = (float) (cy + Math.sin(a) * (r - Ui.u(5)));
            float x2 = (float) (cx + Math.cos(a) * (r - Ui.u(5) - len));
            float y2 = (float) (cy + Math.sin(a) * (r - Ui.u(5) - len));
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(i % 5 == 0 ? 0x66FFFFFF : 0x26FFFFFF);
            tp.setStrokeWidth(i % 5 == 0 ? Ui.u(1.2f) : Ui.u(0.7f));
            c.drawLine(x1, y1, x2, y2, tp);
        }

        Ui.text(c, "12", cx, cy - r + Ui.u(18), 7, Ui.TXT3, Ui.TF_MED, Paint.Align.CENTER);
        Ui.text(c, "3", cx + r - Ui.u(15), cy + Ui.u(3), 7, Ui.TXT3, Ui.TF_MED, Paint.Align.CENTER);
        Ui.text(c, "6", cx, cy + r - Ui.u(8), 7, Ui.TXT3, Ui.TF_MED, Paint.Align.CENTER);
        Ui.text(c, "9", cx - r + Ui.u(15), cy + Ui.u(3), 7, Ui.TXT3, Ui.TF_MED, Paint.Align.CENTER);

        float minA = (minute + second / 60f) * 6f;
        float hourA = (hour % 12 + minute / 60f) * 30f;
        drawHand(c, cx, cy, r * 0.46f, hourA, Ui.u(2.4f), Ui.TXT);
        drawHand(c, cx, cy, r * 0.72f, minA, Ui.u(1.6f), Ui.TXT);
        drawHand(c, cx, cy, r * 0.80f, second * 6f, Ui.u(1.0f), Ui.ACCENT_2);

        Paint center = new Paint(Paint.ANTI_ALIAS_FLAG);
        center.setColor(Ui.ACCENT);
        c.drawCircle(cx, cy, Ui.u(2.4f), center);

        String date = (cal.get(Calendar.MONTH) + 1) + "月" + cal.get(Calendar.DAY_OF_MONTH) + "日  星期"
                + WEEK[cal.get(Calendar.DAY_OF_WEEK) - 1];
        Ui.text(c, date, cx, Ui.H * 0.75f, 12, Ui.TXT2, Ui.TF_LIGHT, Paint.Align.CENTER);
        drawBattery(c, cx, Ui.H * 0.75f + Ui.u(26));
    }

    private void drawHand(Canvas c, float cx, float cy, float len, float deg, float width, int color) {
        double a = Math.PI * deg / 180.0 - Math.PI / 2;
        float ex = (float) (cx + Math.cos(a) * len);
        float ey = (float) (cy + Math.sin(a) * len);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx, cy, ex, ey, p);
    }

    private void drawHints(Canvas c) {
        int alpha = 0x86;
        String hint = "右划进入桌面";
        float size = 10.5f;
        float tw = Ui.measure(hint, size, Ui.TF_MED);
        float cx = Ui.W / 2f;
        float y = Ui.H - Ui.u(36);
        Ui.text(c, hint, cx - Ui.u(3), y, size, (alpha << 24) | 0x00FFFFFF, Ui.TF_MED, Paint.Align.CENTER);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor((alpha << 24) | (Ui.ACCENT & 0x00FFFFFF));
        p.setStrokeWidth(Ui.u(1.2f));
        float bx = cx + tw / 2f + Ui.u(1);
        float by = y - Ui.u(4);
        c.drawLine(bx, by - Ui.u(3), bx + Ui.u(4), by, p);
        c.drawLine(bx + Ui.u(4), by, bx, by + Ui.u(3), p);

        if (prefs.drawer()) {
            Ui.text(c, "上划打开应用抽屉", cx, Ui.H - Ui.u(16), 8.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        } else {
            Ui.text(c, "全部应用已在桌面", cx, Ui.H - Ui.u(16), 8.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        }
    }
}
