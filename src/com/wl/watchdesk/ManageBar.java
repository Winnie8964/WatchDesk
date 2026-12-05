package com.wl.watchdesk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 批量管理模式底部操作条。 */
public class ManageBar extends View {

    public interface Listener {
        void onManage(int action);
    }

    public static final int M_ALL = 0;
    public static final int M_FOLDER = 1;
    public static final int M_MOVE = 2;
    public static final int M_MORE = 3;
    public static final int M_DONE = 4;

    private static final String[] LABEL = {"全选", "建夹", "移动", "更多", "完成"};

    private Listener listener;
    private int count;
    private int pressed = -1;
    private final RectF[] rects = new RectF[5];

    public ManageBar(Context c) {
        super(c);
        setClickable(true);
        for (int i = 0; i < rects.length; i++) rects[i] = new RectF();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setCount(int n) {
        count = n;
        invalidate();
    }

    private void layout() {
        float w = getWidth();
        float h = getHeight();
        float bw = Ui.u(43);
        float gap = Ui.u(2.5f);
        float total = bw * 5 + gap * 4;
        float start = (w - total) / 2f;
        float top = h - Ui.u(26);
        for (int i = 0; i < 5; i++) {
            float l = start + i * (bw + gap);
            rects[i].set(l, top, l + bw, top + Ui.u(24));
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layout();
    }

    @Override
    protected void onDraw(Canvas c) {
        layout();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xF00A0F19);
        c.drawRect(0, 0, getWidth(), getHeight(), p);
        p.setColor(0x1CFFFFFF);
        c.drawRect(0, 0, getWidth(), Ui.u(0.8f), p);

        Ui.text(c, "已选 " + count + " 项", Ui.u(14), Ui.u(15), 9, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
        String tip = count > 0 ? "长按图标可拖动排序" : "点按桌面图标进行选择";
        Ui.text(c, tip, getWidth() - Ui.u(14), Ui.u(15), 7.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.RIGHT);

        for (int i = 0; i < 5; i++) {
            RectF r = rects[i];
            boolean enabled = (i != M_FOLDER && i != M_MOVE && i != M_MORE) || count > 0;
            int fill = (pressed == i) ? 0x26FFFFFF : 0x10FFFFFF;
            if (i == M_DONE) fill = (pressed == i) ? 0x66FFFFFF : ((Ui.ACCENT & 0x00FFFFFF) | 0x40000000);
            Ui.rect(c, r, Ui.u(8), fill, 0x26FFFFFF, 0.6f);
            int color = !enabled ? 0x44FFFFFF : (i == M_DONE ? Ui.TXT : Ui.TXT2);
            Ui.text(c, LABEL[i], r.centerX(), r.centerY() + Ui.u(3.4f), 8.2f, color,
                    i == M_DONE ? Ui.TF_MED : Ui.TF_REG, Paint.Align.CENTER);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = hit(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                pressed = hit(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_UP: {
                int id = hit(e.getX(), e.getY());
                pressed = -1;
                invalidate();
                if (id >= 0 && listener != null) {
                    boolean enabled = (id != M_FOLDER && id != M_MOVE && id != M_MORE) || count > 0;
                    if (enabled) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        listener.onManage(id);
                    }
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
        for (int i = 0; i < rects.length; i++) {
            if (rects[i].contains(x, y)) return i;
        }
        return -1;
    }
}
