package com.wl.watchdesk;

import android.appwidget.AppWidgetProviderInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;

import java.util.ArrayList;

/** 小组件选择器。 */
public class WidgetPickerOverlay extends Overlay {

    private final ArrayList<AppWidgetProviderInfo> list = new ArrayList<>();
    private final ArrayList<Bitmap> previews = new ArrayList<>();
    private float scrollY, maxScroll;
    private final float headerH = Ui.u(38);
    private final float rowH = Ui.u(52);
    private float downY, lastY;
    private boolean moved;
    private int pressed = -1;
    private final RectF closeRect = new RectF();

    public WidgetPickerOverlay(LauncherActivity a) {
        super(a);
        list.addAll(a.widgets().providers());
        closeRect.set(Ui.W - Ui.u(34), Ui.u(6), Ui.W - Ui.u(6), Ui.u(30));
        for (AppWidgetProviderInfo info : list) {
            previews.add(loadPreview(info));
        }
        float total = headerH + list.size() * rowH + Ui.u(10);
        maxScroll = Math.max(0, total - Ui.H);
    }

    private Bitmap loadPreview(AppWidgetProviderInfo info) {
        try {
            if (info == null || info.provider == null) return null;
            PackageManager pm = act.getPackageManager();
            Bitmap bmp = Bitmap.createBitmap(Ui.iu(36), Ui.iu(36), Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            Drawable d = null;
            int res = info.previewImage != 0 ? info.previewImage : info.icon;
            if (res != 0) {
                d = pm.getResourcesForApplication(info.provider.getPackageName()).getDrawable(res);
            }
            if (d == null) {
                d = pm.getApplicationIcon(info.provider.getPackageName());
            }
            if (d != null) {
                d.setBounds(0, 0, bmp.getWidth(), bmp.getHeight());
                d.draw(cv);
                return bmp;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public void open() {
        setAlpha(0f);
        setTranslationY(Ui.u(18));
        animate().alpha(1f).translationY(0f).setDuration(210).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        Ui.bgOpaque(c);
        Ui.text(c, "添加小组件", Ui.u(14), Ui.u(23), 12.5f, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
        Ui.glyph(c, Ui.G_CLOSE, closeRect.centerX(), closeRect.centerY(), Ui.u(11), Ui.TXT3);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x14FFFFFF);
        c.drawLine(Ui.u(12), headerH - Ui.u(2), Ui.W - Ui.u(12), headerH - Ui.u(2), line);

        if (list.isEmpty()) {
            Ui.text(c, "系统未提供可用小组件", Ui.W / 2f, Ui.H / 2f, 10, Ui.TXT3,
                    Ui.TF_REG, Paint.Align.CENTER);
            return;
        }

        c.save();
        c.clipRect(0, headerH, Ui.W, Ui.H);
        float y = headerH - scrollY;
        for (int i = 0; i < list.size(); i++) {
            if (y + rowH > headerH && y < Ui.H) {
                AppWidgetProviderInfo info = list.get(i);
                int[] span = act.widgets().spans(info);
                String label = act.widgets().label(info);
                RectF row = new RectF(0, y, Ui.W, y + rowH);
                if (i == pressed) {
                    Paint p = new Paint();
                    p.setColor(0x18FFFFFF);
                    c.drawRect(row, p);
                }
                float iconSize = Ui.u(36);
                RectF icon = new RectF(Ui.u(12), y + (rowH - iconSize) / 2f,
                        Ui.u(12) + iconSize, y + (rowH + iconSize) / 2f);
                Ui.rect(c, icon, Ui.u(8), 0x10FFFFFF, 0x22FFFFFF, 0.6f);
                Bitmap bmp = previews.size() > i ? previews.get(i) : null;
                if (bmp != null) Ui.drawIcon(c, bmp, icon, Ui.u(7));
                else Ui.glyph(c, Ui.G_WIDGET, icon.centerX(), icon.centerY(), Ui.u(16), Ui.TXT3);

                Ui.text(c, Ui.cut(label, Ui.u(140), 10, Ui.TF_MED), icon.right + Ui.u(8),
                        y + rowH / 2f + Ui.u(1.5f), 10, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
                Ui.text(c, span[0] + " × " + span[1] + " 格", icon.right + Ui.u(8),
                        y + rowH / 2f + Ui.u(14), 7.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
                Ui.glyph(c, Ui.G_CHEVRON, Ui.W - Ui.u(16), y + rowH / 2f, Ui.u(9), 0x55FFFFFF);
                line.setColor(0x0DFFFFFF);
                c.drawLine(Ui.u(12), y + rowH, Ui.W - Ui.u(12), y + rowH, line);
            }
            y += rowH;
        }
        c.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                lastY = downY;
                moved = false;
                pressed = rowAt(e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = e.getY() - lastY;
                lastY = e.getY();
                if (Math.abs(e.getY() - downY) > Ui.u(8)) {
                    moved = true;
                    pressed = -1;
                    scrollY -= dy;
                    if (scrollY < 0) scrollY = 0;
                    if (scrollY > maxScroll) scrollY = maxScroll;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int idx = rowAt(e.getY());
                pressed = -1;
                invalidate();
                if (moved) return true;
                if (closeRect.contains(e.getX(), e.getY()) || e.getY() < headerH && e.getX() > Ui.W - Ui.u(44)) {
                    close();
                    return true;
                }
                if (idx >= 0 && idx < list.size()) {
                    act.addWidget(list.get(idx));
                    close();
                }
                return true;
            }
        }
        return true;
    }

    private int rowAt(float y) {
        if (y < headerH) return -1;
        float cy = headerH - scrollY;
        if (cy > y) return -1;
        int idx = (int) ((y - cy) / rowH);
        return (idx >= 0 && idx < list.size()) ? idx : -1;
    }
}
