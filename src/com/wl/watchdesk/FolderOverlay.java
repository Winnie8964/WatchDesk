package com.wl.watchdesk;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;

import java.util.ArrayList;

/** 文件夹展开浮层。 */
public class FolderOverlay extends Overlay {

    private final Item folder;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int fpage = 0;
    private int perPage = 9;
    private float cardTop, cardBottom, gridTop;
    private float cellW, cellH;
    private final RectF card = new RectF();

    private Item pressed;
    private boolean armed;
    private float downX, downY, lastY;
    private boolean swiped;

    private final Runnable longPress = new Runnable() {
        public void run() {
            if (pressed != null) {
                armed = true;
                act.haptic();
                invalidate();
            }
        }
    };

    public FolderOverlay(LauncherActivity a, Item f) {
        super(a);
        folder = f;
        cardTop = Ui.u(26);
        cardBottom = Ui.H - Ui.u(16);
        card.set(Ui.u(9), cardTop, Ui.W - Ui.u(9), cardBottom);
        gridTop = cardTop + Ui.u(46);
        cellW = (card.width() - Ui.u(14)) / 3f;
        cellH = Math.min(Ui.u(58), (cardBottom - Ui.u(34) - gridTop) / 3f);
    }

    @Override
    public void open() {
        setAlpha(0f);
        setScaleX(0.92f);
        setScaleY(0.92f);
        setTranslationY(Ui.u(10));
        animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(230).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private int pageCount() {
        int n = folder.children == null ? 0 : folder.children.size();
        return Math.max(1, (n + perPage - 1) / perPage);
    }

    @Override
    protected void onDraw(Canvas c) {
        Paint dim = new Paint();
        dim.setColor(0xCC000000);
        c.drawRect(0, 0, Ui.W, Ui.H, dim);

        Ui.rect(c, card, Ui.u(18), 0xF00D121D, 0x2EFFFFFF, 0.8f);

        String name = folder.folderName == null ? "文件夹" : folder.folderName;
        Ui.text(c, name, card.left + Ui.u(14), cardTop + Ui.u(24), 11.5f, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
        int total = folder.children == null ? 0 : folder.children.size();
        Ui.text(c, total + " 个应用", card.left + Ui.u(14), cardTop + Ui.u(37), 7.5f,
                Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
        Ui.glyph(c, Ui.G_CLOSE, card.right - Ui.u(16), cardTop + Ui.u(20), Ui.u(11), Ui.TXT3);

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x14FFFFFF);
        c.drawLine(card.left + Ui.u(12), cardTop + Ui.u(42), card.right - Ui.u(12), cardTop + Ui.u(42), line);

        int start = fpage * perPage;
        int end = Math.min(total, start + perPage);
        if (total == 0) {
            Ui.text(c, "文件夹为空", card.centerX(), card.centerY(), 10, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        }
        for (int i = start; i < end; i++) {
            Item child = folder.children.get(i);
            int idx = i - start;
            int col = idx % 3;
            int row = idx / 3;
            RectF cell = new RectF(card.left + Ui.u(7) + col * cellW,
                    gridTop + row * cellH,
                    card.left + Ui.u(7) + (col + 1) * cellW,
                    gridTop + (row + 1) * cellH);
            drawChild(c, child, cell, child == pressed && armed);
        }

        if (pageCount() > 1) {
            float dotsY = cardBottom - Ui.u(12);
            float spacing = Ui.u(9);
            float startX = card.centerX() - (pageCount() - 1) * spacing / 2f;
            for (int i = 0; i < pageCount(); i++) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(i == fpage ? Ui.ACCENT : 0x4DFFFFFF);
                c.drawCircle(startX + i * spacing, dotsY, i == fpage ? Ui.u(2.2f) : Ui.u(1.6f), p);
            }
        }
    }

    private void drawChild(Canvas c, Item child, RectF cell, boolean pressedNow) {
        float size = Math.min(cell.width() * 0.66f, cell.height() * 0.48f);
        float cx = cell.centerX();
        float cy = cell.top + cell.height() * 0.34f;
        RectF icon = new RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
        RectF plate = new RectF(icon.left - Ui.u(2), icon.top - Ui.u(2), icon.right + Ui.u(2), icon.bottom + Ui.u(2));
        float scale = pressedNow ? 1.06f : 1f;
        c.save();
        c.scale(scale, scale, cx, cy);
        Ui.rect(c, plate, Ui.u(9), 0x0DFFFFFF, 0x22FFFFFF, 0.6f);
        Bitmap bmp = act.repo().icon(child.key);
        if (bmp != null) Ui.drawIcon(c, bmp, icon, Ui.u(7));
        else {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Ui.ACCENT);
            c.drawRoundRect(icon, Ui.u(7), Ui.u(7), p);
        }
        c.restore();
        String label = Ui.cut(act.repo().label(child.key), cell.width() - Ui.u(4), 7.5f, Ui.TF_REG);
        Ui.text(c, label, cx, icon.bottom + Ui.u(9), 7.5f, Ui.TXT2, Ui.TF_REG, Paint.Align.CENTER);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastY = downY;
                swiped = false;
                armed = false;
                pressed = find(e.getX(), e.getY());
                if (pressed != null) handler.postDelayed(longPress, 420);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = e.getY() - lastY;
                if (Math.abs(e.getY() - downY) > Ui.u(12)) {
                    swiped = true;
                    handler.removeCallbacks(longPress);
                }
                lastY = e.getY();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(longPress);
                float dy = e.getY() - downY;
                if (swiped) {
                    if (dy < -Ui.u(28) && fpage < pageCount() - 1) {
                        fpage++;
                        invalidate();
                    } else if (dy > Ui.u(28) && fpage > 0) {
                        fpage--;
                        invalidate();
                    }
                } else if (e.getX() > card.right - Ui.u(34) && e.getY() < cardTop + Ui.u(38)) {
                    close();
                } else if (pressed != null) {
                    if (armed) {
                        act.showFolderChildSheet(folder, pressed);
                    } else {
                        act.launchKey(pressed.key);
                        close();
                    }
                } else if (!card.contains(e.getX(), e.getY())) {
                    close();
                }
                pressed = null;
                armed = false;
                return true;
            }
        }
        return true;
    }

    private Item find(float x, float y) {
        if (folder.children == null) return null;
        int start = fpage * perPage;
        int end = Math.min(folder.children.size(), start + perPage);
        for (int i = start; i < end; i++) {
            int idx = i - start;
            int col = idx % 3;
            int row = idx / 3;
            RectF cell = new RectF(card.left + Ui.u(7) + col * cellW,
                    gridTop + row * cellH,
                    card.left + Ui.u(7) + (col + 1) * cellW,
                    gridTop + (row + 1) * cellH);
            if (cell.contains(x, y)) return folder.children.get(i);
        }
        return null;
    }
}
