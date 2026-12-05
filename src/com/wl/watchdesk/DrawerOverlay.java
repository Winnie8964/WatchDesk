package com.wl.watchdesk;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.animation.ValueAnimator;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.Set;

/** 应用抽屉：字母排序、分页滑动、搜索入口、长按菜单。 */
public class DrawerOverlay extends Overlay {

    private final ArrayList<AppRepo.App> list = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int dpage = 0;
    private final int PER_PAGE = 20;
    private final int COLS = 4;
    private final int ROWS = 5;
    private float gridTop, cellW, cellH;

    private AppRepo.App pressed;
    private boolean armed;
    private float downX, downY;
    private boolean swiped;

    private final RectF closeRect = new RectF();
    private final RectF searchRect = new RectF();

    private final Runnable longPress = new Runnable() {
        public void run() {
            if (pressed != null) {
                armed = true;
                act.haptic();
                invalidate();
            }
        }
    };

    private int pickPage = -1;
    private float intro = 1f;
    private ValueAnimator introAnim;
    private float pageShift;
    private ValueAnimator pageAnim;

    public DrawerOverlay(LauncherActivity a) {
        this(a, -1);
    }

    public DrawerOverlay(LauncherActivity a, int pickPage) {
        super(a);
        this.pickPage = pickPage;
        gridTop = Ui.u(40);
        cellW = Ui.W / (float) COLS;
        cellH = (Ui.H - gridTop - Ui.u(28)) / (float) ROWS;
        closeRect.set(Ui.W - Ui.u(30), Ui.u(8), Ui.W - Ui.u(8), Ui.u(28));
        searchRect.set(Ui.W - Ui.u(58), Ui.u(8), Ui.W - Ui.u(34), Ui.u(28));
        refresh();
    }

    public void refresh() {
        Set<String> hidden = act.prefs().hidden();
        list.clear();
        for (AppRepo.App app : act.repo().apps) {
            if (!hidden.contains(app.key)) list.add(app);
        }
        dpage = Math.min(dpage, Math.max(0, pageCount() - 1));
        invalidate();
    }

    private int pageCount() {
        return Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
    }

    @Override
    public void open() {
        setAlpha(0f);
        setTranslationY(Ui.u(52));
        animate().alpha(1f).translationY(0f).setDuration(280)
                .setInterpolator(new DecelerateInterpolator()).start();
        if (introAnim != null) introAnim.cancel();
        intro = 0f;
        introAnim = ValueAnimator.ofFloat(0f, 1f);
        introAnim.setDuration(340);
        introAnim.setInterpolator(new DecelerateInterpolator());
        introAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                intro = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        introAnim.start();
    }

    @Override
    public void close() {
        if (introAnim != null) {
            introAnim.cancel();
            introAnim = null;
        }
        if (pageAnim != null) {
            pageAnim.cancel();
            pageAnim = null;
        }
        animate().alpha(0f).translationY(Ui.u(52)).setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    public void run() {
                        act.removeOverlay(DrawerOverlay.this);
                    }
                }).start();
    }

    private void flipPage(int delta) {
        dpage += delta;
        if (pageAnim != null) pageAnim.cancel();
        pageShift = delta * Ui.u(30);
        pageAnim = ValueAnimator.ofFloat(pageShift, 0f);
        pageAnim.setDuration(230);
        pageAnim.setInterpolator(new DecelerateInterpolator());
        pageAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                pageShift = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        pageAnim.start();
    }

    protected void drawBackdrop(Canvas c) {
        Paint p = new Paint();
        p.setColor(0xFF070B14);
        c.drawRect(0, 0, Ui.W, Ui.H, p);
        Ui.glow(c, Ui.W * 0.16f, Ui.u(20), Ui.u(160), 0x1C000000 | (Ui.ACCENT & 0x00FFFFFF));
    }

    @Override
    protected void onDraw(Canvas c) {
        drawBackdrop(c);

        Ui.text(c, pickPage >= 0 ? "添加到桌面" : "全部应用", Ui.u(12), Ui.u(21), 12, Ui.TXT,
                Ui.TF_MED, Paint.Align.LEFT);
        Ui.text(c, list.size() + " 个", Ui.u(pickPage >= 0 ? 88 : 66), Ui.u(21), 8, Ui.TXT3,
                Ui.TF_REG, Paint.Align.LEFT);

        if (pickPage < 0) {
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setStyle(Paint.Style.STROKE);
            sp.setColor(0x33FFFFFF);
            sp.setStrokeWidth(Ui.u(0.8f));
            c.drawRoundRect(searchRect, Ui.u(9), Ui.u(9), sp);
            Ui.glyph(c, Ui.G_SEARCH, searchRect.centerX(), searchRect.centerY(), Ui.u(11), Ui.TXT2);
        }

        Ui.glyph(c, Ui.G_CLOSE, closeRect.centerX(), closeRect.centerY(), Ui.u(11), Ui.TXT3);

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x14FFFFFF);
        c.drawLine(Ui.u(12), Ui.u(32), Ui.W - Ui.u(12), Ui.u(32), line);

        if (list.isEmpty()) {
            Ui.text(c, "暂无应用", Ui.W / 2f, Ui.H / 2f, 11, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
            return;
        }

        c.save();
        c.translate(0, pageShift);
        int start = dpage * PER_PAGE;
        int end = Math.min(list.size(), start + PER_PAGE);
        for (int i = start; i < end; i++) {
            AppRepo.App app = list.get(i);
            int idx = i - start;
            int col = idx % COLS;
            int row = idx / COLS;
            RectF cell = new RectF(col * cellW, gridTop + row * cellH,
                    (col + 1) * cellW, gridTop + (row + 1) * cellH);
            float icon = Math.min(cellW * 0.68f, cellH * 0.62f);
            float cx = cell.centerX();
            float cy = cell.centerY() - Ui.u(4);
            RectF iconRect = new RectF(cx - icon / 2, cy - icon / 2, cx + icon / 2, cy + icon / 2);
            RectF plate = new RectF(iconRect.left - Ui.u(2), iconRect.top - Ui.u(2),
                    iconRect.right + Ui.u(2), iconRect.bottom + Ui.u(2));
            float rowP = Math.min(1f, Math.max(0f, intro * 1.5f - row * 0.08f));
            float introScale = 0.86f + 0.14f * rowP;
            float scale = ((app == pressed && armed) ? 1.06f : 1f) * introScale;
            c.save();
            c.translate(0, (1f - rowP) * Ui.u(10));
            c.scale(scale, scale, cx, cy);
            Ui.rect(c, plate, Ui.u(9), 0x0DFFFFFF, 0x20FFFFFF, 0.6f);
            if (app.icon != null) Ui.drawIcon(c, app.icon, iconRect, Ui.u(7));
            else {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Ui.ACCENT);
                c.drawRoundRect(iconRect, Ui.u(7), Ui.u(7), p);
            }
            c.restore();
            String label = Ui.cut(app.label, cellW - Ui.u(4), 8, Ui.TF_REG);
            Ui.text(c, label, cx, iconRect.bottom + Ui.u(11), 8, Ui.TXT2, Ui.TF_REG, Paint.Align.CENTER);
        }

        c.restore();

        if (pageCount() > 1) {
            float dotsY = Ui.H - Ui.u(12);
            float spacing = Ui.u(9);
            float sx = Ui.W / 2f - (pageCount() - 1) * spacing / 2f;
            for (int i = 0; i < pageCount(); i++) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(i == dpage ? Ui.ACCENT : 0x4DFFFFFF);
                c.drawCircle(sx + i * spacing, dotsY, i == dpage ? Ui.u(2.2f) : Ui.u(1.5f), p);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swiped = false;
                armed = false;
                pressed = find(e.getX(), e.getY());
                if (pressed != null) handler.postDelayed(longPress, 430);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getY() - downY) > Ui.u(18) || Math.abs(e.getX() - downX) > Ui.u(18)) {
                    swiped = true;
                    handler.removeCallbacks(longPress);
                }
                return true;
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(longPress);
                float dy = e.getY() - downY;
                if (swiped) {
                    if (dy < -Ui.u(30) && dpage < pageCount() - 1) {
                        flipPage(1);
                    } else if (dy > Ui.u(30) && dpage > 0) {
                        flipPage(-1);
                    }
                } else if (closeRect.contains(e.getX(), e.getY())) {
                    close();
                } else if (searchRect.contains(e.getX(), e.getY()) && pickPage < 0) {
                    act.openSearch();
                    close();
                } else if (pressed != null) {
                    if (pickPage >= 0) {
                        act.addAppToDesktop(pressed.key, pickPage);
                        close();
                    } else if (armed) {
                        act.showDrawerItemSheet(pressed);
                    } else {
                        act.launchKey(pressed.key);
                        close();
                    }
                }
                pressed = null;
                armed = false;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPress);
                pressed = null;
                armed = false;
                invalidate();
                return true;
        }
        return true;
    }

    private AppRepo.App find(float x, float y) {
        if (y < gridTop) return null;
        int col = (int) (x / cellW);
        int row = (int) ((y - gridTop) / cellH);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) return null;
        int idx = dpage * PER_PAGE + row * COLS + col;
        if (idx >= 0 && idx < list.size()) return list.get(idx);
        return null;
    }
}
