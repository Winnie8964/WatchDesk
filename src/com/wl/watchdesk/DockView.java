package com.wl.watchdesk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 桌面底部悬浮操作条：抽屉 / 添加 / 批量管理 / 设置。 */
public class DockView extends View {

    public interface Listener {
        void onDock(int id);
    }

    public static final int B_DRAWER = 0;
    public static final int B_ADD = 1;
    public static final int B_MANAGE = 2;
    public static final int B_SETTINGS = 3;

    private final Prefs prefs;
    private Listener listener;
    private final RectF[] rects = new RectF[4];
    private int pressed = -1;

    public DockView(Context c, Prefs p) {
        super(c);
        prefs = p;
        setClickable(true);
        for (int i = 0; i < rects.length; i++) rects[i] = new RectF();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private int visibleCount() {
        return prefs.drawer() ? 4 : 3;
    }

    /** 抽屉关闭时按钮前移一位，避免索引错位。 */
    private int btnId(int index) {
        return prefs.drawer() ? index : index + 1;
    }

    private void layoutButtons() {
        int n = visibleCount();
        float w = getWidth();
        float h = getHeight();
        if (w <= 0) return;
        float r = Ui.u(15.5f);
        float margin = Ui.u(10);
        float gap = Ui.u(13);
        float total = n * r * 2 + (n - 1) * gap;
        float start = (w - total) / 2f;
        float cy = h / 2f;
        for (int i = 0; i < rects.length; i++) rects[i].setEmpty();
        for (int i = 0; i < n; i++) {
            float l = start + i * (r * 2 + gap);
            rects[i].set(l, cy - r, l + r * 2, cy + r);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutButtons();
    }

    @Override
    protected void onDraw(Canvas c) {
        layoutButtons();
        for (int i = 0; i < visibleCount(); i++) {
            RectF r = rects[i];
            if (r.isEmpty()) continue;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            p.setColor(pressed == i ? 0x26FFFFFF : 0x10FFFFFF);
            c.drawCircle(r.centerX(), r.centerY(), r.width() / 2f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.u(0.8f));
            p.setColor(pressed == i ? 0x55FFFFFF : 0x22FFFFFF);
            c.drawCircle(r.centerX(), r.centerY(), r.width() / 2f, p);

            int glyph = Ui.G_GRID;
            int color = Ui.TXT2;
            int id = btnId(i);
            switch (id) {
                case B_DRAWER:
                    glyph = Ui.G_GRID;
                    color = Ui.ACCENT;
                    break;
                case B_ADD:
                    glyph = Ui.G_PLUS;
                    break;
                case B_MANAGE:
                    glyph = Ui.G_LIST;
                    break;
                case B_SETTINGS:
                    glyph = Ui.G_GEAR;
                    break;
            }
            Ui.glyph(c, glyph, r.centerX(), r.centerY(), Ui.u(17), color);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = hit(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                int now = hit(e.getX(), e.getY());
                if (now != pressed) {
                    pressed = now;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int id = hit(e.getX(), e.getY());
                int was = pressed;
                pressed = -1;
                invalidate();
                if (id >= 0 && id == was && listener != null) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    listener.onDock(btnId(id));
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                invalidate();
                return true;
        }
        return true;
    }

    private int hit(float x, float y) {
        for (int i = 0; i < visibleCount(); i++) {
            if (!rects[i].isEmpty() && rects[i].contains(x, y)) return i;
        }
        return -1;
    }
}
