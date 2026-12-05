package com.wl.watchdesk;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;

import java.util.ArrayList;

/** 底部弹出式菜单，可用于图标长按菜单、添加菜单等。 */
public class SheetView extends Overlay {

    public static class Opt {
        public String title;
        public String sub;
        public int color = Ui.TXT;
        public Runnable run;

        public Opt(String t, Runnable r) {
            title = t;
            run = r;
        }

        public Opt(String t, String s, Runnable r) {
            title = t;
            sub = s;
            run = r;
        }
    }

    private final String title;
    private final ArrayList<Opt> opts = new ArrayList<>();
    private float panelTop, panelBottom, rowH;
    private float scrollY, maxScroll, downY, lastY;
    private boolean moved;

    public SheetView(LauncherActivity a, String t, ArrayList<Opt> o) {
        super(a);
        title = t == null ? "" : t;
        if (o != null) opts.addAll(o);
        float maxPanel = Ui.H - Ui.u(12);
        float fit = (maxPanel - Ui.u(52)) / Math.max(1, opts.size());
        rowH = Math.min(Ui.u(42), Math.max(Ui.u(30), fit));
        float listH = opts.size() * rowH;
        float panelH = Math.min(maxPanel, Ui.u(40) + listH + Ui.u(10));
        panelTop = Ui.H - panelH - Ui.u(6);
        panelBottom = panelTop + panelH;
        maxScroll = Math.max(0f, listH - (panelH - Ui.u(38)));
        setTranslationY(Ui.u(36));
    }

    @Override
    public void open() {
        setAlpha(0f);
        setTranslationY(Ui.u(28));
        animate().alpha(1f).translationY(0f).setDuration(240)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawRect(0, 0, Ui.W, Ui.H, dimPaint(0xF2000000));
        RectF panel = new RectF(Ui.u(8), panelTop, Ui.W - Ui.u(8), panelBottom);
        Ui.rect(c, panel, Ui.u(16), 0xF20D121D, 0x30FFFFFF, 0.8f);

        Ui.text(c, Ui.cut(title, Ui.W - Ui.u(60), 11, Ui.TF_MED),
                Ui.u(20), panelTop + Ui.u(25), 11, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
        Ui.glyph(c, Ui.G_CLOSE, Ui.W - Ui.u(22), panelTop + Ui.u(21), Ui.u(10), Ui.TXT3);

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x14FFFFFF);
        float y = panelTop + Ui.u(34);
        c.drawLine(panel.left + Ui.u(12), y, panel.right - Ui.u(12), y, line);

        c.save();
        c.clipRect(panel.left, panelTop + Ui.u(34), panel.right, panelBottom - Ui.u(3));
        c.translate(0, -scrollY);
        for (int i = 0; i < opts.size(); i++) {
            Opt o = opts.get(i);
            float top = panelTop + Ui.u(34) + i * rowH;
            if (i > 0) {
                c.drawLine(panel.left + Ui.u(16), top, panel.right - Ui.u(16), top, line);
            }
            float baseline = top + (o.sub == null ? rowH / 2f + Ui.u(4) : Ui.u(17));
            Ui.text(c, Ui.cut(o.title, panel.width() - Ui.u(58), 10.5f, Ui.TF_MED),
                    Ui.u(22), baseline, 10.5f, o.color, Ui.TF_MED, Paint.Align.LEFT);
            if (o.sub != null) {
                Ui.text(c, Ui.cut(o.sub, panel.width() - Ui.u(58), 8, Ui.TF_REG),
                        Ui.u(22), top + Ui.u(31), 8, Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
            }
            Ui.glyph(c, Ui.G_CHEVRON, Ui.W - Ui.u(22), top + rowH / 2f, Ui.u(9), 0x40FFFFFF);
        }
        c.restore();
        if (maxScroll > 0) {
            Paint fade = new Paint();
            fade.setShader(new android.graphics.LinearGradient(0, panelBottom - Ui.u(20), 0, panelBottom,
                    0x00000000, 0x66000000, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(panel.left, panelBottom - Ui.u(20), panel.right, panelBottom, fade);
        }
    }

    private Paint dimPaint(int color) {
        Paint p = new Paint();
        p.setColor(color);
        return p;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                lastY = downY;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = e.getY() - lastY;
                lastY = e.getY();
                if (Math.abs(e.getY() - downY) > Ui.u(8)) moved = true;
                if (moved && maxScroll > 0) {
                    scrollY -= dy;
                    if (scrollY < 0) scrollY = 0;
                    if (scrollY > maxScroll) scrollY = maxScroll;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (moved) return true;
                float y = e.getY();
                if (y < panelTop) {
                    close();
                    return true;
                }
                if (y < panelTop + Ui.u(34) && e.getX() > Ui.W - Ui.u(34)) {
                    close();
                    return true;
                }
                float ry = y - (panelTop + Ui.u(34)) + scrollY;
                int index = (int) (ry / rowH);
                if (ry >= 0 && index >= 0 && index < opts.size()) {
                    Opt o = opts.get(index);
                    close();
                    if (o.run != null) {
                        try {
                            o.run.run();
                        } catch (Exception ignored) {
                        }
                    }
                }
                return true;
            }
        }
        return true;
    }
}
