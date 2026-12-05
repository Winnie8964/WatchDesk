package com.wl.watchdesk;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 单页桌面：网格图标、文件夹、小组件、拖拽排序、批量选择。 */
public class DesktopView extends ViewGroup {

    private final LauncherActivity act;
    private final Prefs prefs;
    private final Model model;
    private final AppRepo repo;
    private final int page;

    private float gridTop, gridBottom, cellW, cellH;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Item pressedItem;
    private Item dragItem;
    private boolean armed;
    private boolean dragging;
    private boolean emptyLongDone;
    private boolean moved;
    private boolean upSwipe;
    private float downX, downY, dragX, dragY, pressScale = 1f;
    private ValueAnimator pressAnim;

    private final Runnable pressRunnable = new Runnable() {
        public void run() {
            if (pressedItem == null || act.manageMode()) return;
            armed = true;
            animatePress(1.06f, 140);
            act.haptic();
            invalidate();
        }
    };

    private final Runnable emptyRunnable = new Runnable() {
        public void run() {
            if (act.manageMode()) return;
            emptyLongDone = true;
            act.showAddSheet(page);
        }
    };

    public DesktopView(LauncherActivity a, int page) {
        super(a);
        act = a;
        prefs = a.prefs();
        model = a.model();
        repo = a.repo();
        this.page = page;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        setAlpha(0f);
        setTranslationY(Ui.u(5));
        animate().alpha(1f).translationY(0f).setDuration(220).start();
    }

    public int pageIndex() {
        return page;
    }

    private void metrics(int w, int h) {
        gridTop = Ui.u(22);
        gridBottom = h - Ui.u(50);
        cellW = w / (float) model.cols;
        cellH = Math.max(1f, (gridBottom - gridTop) / (float) model.rows);
    }

    private RectF cellRect(int col, int row, int sx, int sy) {
        float l = col * cellW;
        float t = gridTop + row * cellH;
        return new RectF(l, t, l + cellW * sx, t + cellH * sy);
    }

    public RectF cellRect(Item it) {
        int col = it.slot % model.cols;
        int row = it.slot / model.cols;
        if (col < 0) col = 0;
        if (row < 0) row = 0;
        return cellRect(col, row, it.spanX, it.spanY);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        if (w <= 0) w = Ui.W;
        if (h <= 0) h = Ui.H;
        setMeasuredDimension(w, h);
        metrics(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch instanceof WidgetHandle) {
                int hs = Ui.iu(20);
                ch.measure(MeasureSpec.makeMeasureSpec(hs, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(hs, MeasureSpec.EXACTLY));
                continue;
            }
            Object tag = ch.getTag();
            if (!(tag instanceof Item)) continue;
            RectF r = cellRect((Item) tag);
            ch.measure(MeasureSpec.makeMeasureSpec(Math.max(1, (int) r.width()), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(1, (int) r.height()), MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch instanceof WidgetHandle) {
                WidgetHandle h = (WidgetHandle) ch;
                RectF cell = cellRect(h.item);
                int hs = h.getMeasuredWidth();
                int left = Math.max((int) cell.left, (int) cell.right - hs - Ui.iu(2));
                int top = (int) cell.top + Ui.iu(2);
                h.layout(left, top, left + hs, top + hs);
                continue;
            }
            Object tag = ch.getTag();
            if (!(tag instanceof Item)) continue;
            Item it = (Item) tag;
            RectF rect = cellRect(it);
            ch.layout((int) rect.left, (int) rect.top, (int) rect.right, (int) rect.bottom);
            act.widgets().updateOptions(it.widgetId, rect.width() - Ui.u(3), rect.height() - Ui.u(3));
        }
    }

    public void syncWidgets() {
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View ch = getChildAt(i);
            if (ch instanceof WidgetHandle) continue;
            Object tag = ch.getTag();
            if (!(tag instanceof Item) || ((Item) tag).page != page || !model.items.contains(tag)) {
                removeView(ch);
            }
        }
        for (Item it : model.items) {
            if (it.page != page || it.type != Item.WIDGET || it.kind != null) continue;
            boolean has = false;
            for (int i = 0; i < getChildCount(); i++) {
                if (getChildAt(i).getTag() == it) {
                    has = true;
                    break;
                }
            }
            if (has) continue;
            View host = act.widgets().createView(it);
            if (host != null) {
                host.setTag(it);
                host.setLongClickable(true);
                host.setOnLongClickListener(new OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        if (act.manageMode()) return false;
                        act.showItemSheet(it);
                        return true;
                    }
                });
                addView(host);
            }
        }
        syncHandles();
        requestLayout();
        invalidate();
    }

    private void syncHandles() {
        for (int i = getChildCount() - 1; i >= 0; i--) {
            if (getChildAt(i) instanceof WidgetHandle) removeViewAt(i);
        }
        for (Item it : model.items) {
            if (it.page != page || it.type != Item.WIDGET) continue;
            addView(new WidgetHandle(act, it));
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelLong();
        pressedItem = null;
        dragItem = null;
        dragging = false;
        armed = false;
        cancelPress();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        drawWallpaper(c);
        drawStatus(c);

        for (Item it : model.items) {
            if (it.page != page) continue;
            if (it.type == Item.WIDGET) {
                drawWidgetPlate(c, it);
            } else if (it != dragItem) {
                drawEntry(c, it, cellRect(it), it == pressedItem ? pressScale : 1f, 255, 0, 0);
            }
        }

        if (dragItem != null) {
            drawDragGhost(c);
        }

        if (act.manageMode()) drawSelection(c);
        if (act.widgetMoveMode()) drawPlacementGrid(c);

        if (!act.repoReady()) {
            Ui.text(c, "正在加载应用…", getWidth() / 2f, gridTop + (gridBottom - gridTop) / 2f,
                    10, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        } else if (model.countOnPage(page) == 0 && !act.manageMode()) {
            Ui.text(c, "长按空白处添加应用或小组件", getWidth() / 2f,
                    gridTop + (gridBottom - gridTop) / 2f, 9, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        }
    }

    private void drawWallpaper(Canvas c) {
        Ui.bg(c);
        Ui.glow(c, getWidth() * 0.85f, Ui.u(50), Ui.u(180), 0x1A000000 | (Ui.ACCENT & 0x00FFFFFF));
        Ui.glow(c, Ui.u(20), getHeight() * 0.9f, Ui.u(150), 0x12000000 | (Ui.ACCENT_2 & 0x00FFFFFF));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x10FFFFFF);
        p.setStrokeWidth(Ui.u(0.8f));
        c.drawCircle(getWidth() * 0.9f, Ui.u(60), Ui.u(90), p);
    }

    private void drawStatus(Canvas c) {
        int lvl = act.batteryLevel();
        if (prefs.showBattery() && lvl >= 0) {
            Ui.batteryGlyph(c, Ui.u(9), Ui.u(6.5f), lvl, act.charging());
            Ui.text(c, lvl + "%", Ui.u(27), Ui.u(12.5f), 7, Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
        }
        String time = act.timeShort();
        Ui.text(c, time, getWidth() - Ui.u(9), Ui.u(12.5f), 9, Ui.TXT2, Ui.TF_MED, Paint.Align.RIGHT);

        float start = dotsStartX();
        float y = Ui.u(10);
        for (int i = 0; i < model.pages; i++) {
            float x = start + i * dotSpacing();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (i == page) {
                p.setColor(Ui.ACCENT);
                RectF pill = new RectF(x - Ui.u(3.5f), y - Ui.u(1.6f), x + Ui.u(3.5f), y + Ui.u(1.6f));
                c.drawRoundRect(pill, Ui.u(2), Ui.u(2), p);
            } else {
                p.setColor(0x4DFFFFFF);
                c.drawCircle(x, y, Ui.u(1.6f), p);
            }
        }
    }

    private float dotSpacing() {
        return Ui.u(7.5f);
    }

    private float dotsStartX() {
        return getWidth() / 2f - (model.pages - 1) * dotSpacing() / 2f;
    }

    private int hitDot(float x, float y) {
        if (y > gridTop) return -1;
        float start = dotsStartX();
        int best = -1;
        float bestD = Ui.u(5.5f);
        for (int i = 0; i < model.pages; i++) {
            float d = Math.abs(x - (start + i * dotSpacing()));
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private void drawWidgetPlate(Canvas c, Item it) {
        RectF r = cellRect(it);
        r.inset(Ui.u(1), Ui.u(1));
        Ui.rect(c, r, Ui.u(12), 0x0CFFFFFF, 0x1FFFFFFF, 0.7f);
        if (it.kind != null) drawBuiltin(c, it, r);
    }

    private void drawBuiltin(Canvas c, Item it, RectF r) {
        String kind = it.kind == null ? "" : it.kind;
        if ("clock".equals(kind)) {
            String time = act.timeShort();
            boolean compact = r.width() < Ui.u(84);
            float size = compact ? Math.min(r.width() * 0.40f, r.height() * 0.42f)
                    : Math.min(r.width() * 0.34f, r.height() * 0.36f);
            while (size > 9 && Ui.measure(time, size, Ui.TF_LIGHT) > r.width() - Ui.u(6)) size -= 1f;
            float baseline = compact ? r.centerY() + size * 0.34f
                    : r.top + r.height() * 0.47f + size * 0.28f;
            Ui.text(c, time, r.centerX(), baseline, size, Ui.TXT, Ui.TF_LIGHT, Paint.Align.CENTER);
            if (!compact && r.height() >= Ui.u(72)) {
                String date = new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date());
                Ui.text(c, date, r.centerX(), r.bottom - Ui.u(8), 8.5f, Ui.TXT2,
                        Ui.TF_REG, Paint.Align.CENTER);
            }
            if (act.prefs().showSeconds() && !compact) {
                Ui.text(c, new SimpleDateFormat("ss", Locale.CHINA).format(new Date()),
                        r.right - Ui.u(8), r.top + Ui.u(15), 8, Ui.ACCENT, Ui.TF_MED,
                        Paint.Align.RIGHT);
            }
        } else if ("date".equals(kind)) {
            Date now = new Date();
            String day = new SimpleDateFormat("d", Locale.CHINA).format(now);
            String month = new SimpleDateFormat("M月", Locale.CHINA).format(now);
            String week = new SimpleDateFormat("EEEE", Locale.CHINA).format(now);
            float size = Math.min(r.width() * 0.24f, r.height() * 0.46f);
            Ui.text(c, day, r.left + r.width() * 0.32f, r.centerY() + size * 0.30f,
                    size, Ui.TXT, Ui.TF_LIGHT, Paint.Align.CENTER);
            Ui.text(c, month, r.left + r.width() * 0.61f, r.top + r.height() * 0.40f,
                    8, Ui.TXT2, Ui.TF_MED, Paint.Align.LEFT);
            Ui.text(c, Ui.cut(week, r.width() * 0.42f, 7.5f, Ui.TF_REG),
                    r.left + r.width() * 0.61f, r.top + r.height() * 0.64f,
                    7.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
        } else if ("battery".equals(kind)) {
            int lvl = Math.max(0, act.batteryLevel());
            float ring = Math.min(r.width(), r.height()) * 0.25f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.u(2.6f));
            p.setColor(0x33FFFFFF);
            c.drawCircle(r.centerX(), r.centerY(), ring, p);
            p.setColor(lvl <= 20 ? 0xFFFF6B6B : Ui.ACCENT);
            c.drawArc(new RectF(r.centerX() - ring, r.centerY() - ring,
                    r.centerX() + ring, r.centerY() + ring), -90f, lvl * 3.6f, false, p);
            Ui.text(c, lvl + "%", r.centerX(), r.centerY() + Ui.u(4f), 10, Ui.TXT,
                    Ui.TF_MED, Paint.Align.CENTER);
            Ui.text(c, act.charging() ? "充电中" : "电量", r.centerX(), r.bottom - Ui.u(8),
                    6.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
        } else if ("search".equals(kind)) {
            Ui.glyph(c, Ui.G_SEARCH, r.left + Ui.u(18), r.centerY(), Ui.u(13), Ui.ACCENT);
            Ui.text(c, "搜索应用", r.left + Ui.u(34), r.centerY() + Ui.u(3.5f), 9,
                    Ui.TXT2, Ui.TF_REG, Paint.Align.LEFT);
            Ui.text(c, "点按打开", r.right - Ui.u(8), r.centerY() + Ui.u(3.5f), 6.5f,
                    Ui.TXT3, Ui.TF_REG, Paint.Align.RIGHT);
        }
    }

    private void drawEntry(Canvas c, Item it, RectF cell, float scale, int alpha,
                           float dx, float dy) {
        boolean labels = prefs.labels();
        float iconSize = Math.min(cellW * 0.74f, cellH * 0.62f);
        float cx = cell.centerX() + dx;
        float cy;
        if (labels) {
            cy = cell.top + cellH * 0.08f + iconSize / 2f + dy;
        } else {
            cy = cell.centerY() + dy;
        }
        float iconLeft = cx - iconSize / 2f;
        float iconTop = cy - iconSize / 2f;
        RectF iconRect = new RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize);

        c.save();
        c.scale(scale, scale, cx, cy);
        if (alpha < 255) {
            c.saveLayerAlpha(0, 0, getWidth(), getHeight(), alpha);
        }

        RectF plate = new RectF(iconRect.left - Ui.u(2f), iconRect.top - Ui.u(2f),
                iconRect.right + Ui.u(2f), iconRect.bottom + Ui.u(2f));
        Ui.rect(c, plate, Ui.u(10), 0x0DFFFFFF, 0x22FFFFFF, 0.6f);

        if (it.type == Item.FOLDER) {
            drawFolderIcons(c, it, iconRect);
        } else {
            Bitmap bmp = repo.icon(it.key);
            if (bmp != null) {
                Ui.drawIcon(c, bmp, iconRect, Ui.u(8));
            } else {
                drawPlaceholder(c, it, iconRect);
            }
        }

        if (labels) {
            String label = it.type == Item.FOLDER
                    ? (it.folderName == null ? "文件夹" : it.folderName)
                    : repo.label(it.key);
            if (it.type == Item.WIDGET && (label == null || label.length() == 0)) label = "小组件";
            label = Ui.cut(label, cellW - Ui.u(4), 8.5f, Ui.TF_REG);
            Ui.text(c, label, cx, iconRect.bottom + Ui.u(10.5f), 8.5f, Ui.TXT2,
                    Ui.TF_REG, Paint.Align.CENTER);
        }

        if (it.type == Item.FOLDER && it.children != null && it.children.size() > 4) {
            float bx = iconRect.right + Ui.u(1);
            float by = iconRect.bottom + Ui.u(1);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setColor(Ui.ACCENT);
            c.drawCircle(bx, by, Ui.u(4.4f), bp);
            Ui.text(c, String.valueOf(it.children.size()), bx, by + Ui.u(3), 6.5f, 0xFF10141E,
                    Ui.TF_BOLD, Paint.Align.CENTER);
        }

        if (alpha < 255) c.restore();
        c.restore();
    }

    private void drawFolderIcons(Canvas c, Item it, RectF iconRect) {
        float in = iconRect.width() * 0.07f;
        float mini = (iconRect.width() - in * 3f) / 2f;
        int n = it.children == null ? 0 : Math.min(4, it.children.size());
        for (int i = 0; i < n; i++) {
            Item child = it.children.get(i);
            float l = iconRect.left + in + (i % 2) * (mini + in);
            float t = iconRect.top + in + (i / 2) * (mini + in);
            RectF r = new RectF(l, t, l + mini, t + mini);
            Bitmap bmp = repo.icon(child.key);
            if (bmp != null) Ui.drawIcon(c, bmp, r, Ui.u(4));
        }
    }

    private void drawPlaceholder(Canvas c, Item it, RectF r) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(r.left, r.top, r.right, r.bottom,
                Ui.ACCENT, Ui.ACCENT_2, android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(r, Ui.u(8), Ui.u(8), p);
        Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        dim.setColor(0x33000000);
        c.drawRoundRect(r, Ui.u(8), Ui.u(8), dim);
        String s = "?";
        if (it.type == Item.FOLDER) s = "夹";
        else {
            String label = repo.label(it.key);
            if (label != null && label.length() > 0) s = label.substring(0, 1);
        }
        Ui.text(c, s, r.centerX(), r.centerY() + Ui.u(6), 16, 0xFFFFFFFF, Ui.TF_BOLD, Paint.Align.CENTER);
    }

    private void drawDragGhost(Canvas c) {
        RectF cell = cellRect(dragItem);
        float dx = dragX - cell.centerX();
        float dy = dragY - cell.centerY();
        Ui.glow(c, dragX, dragY, Ui.u(30), 0x33000000 | (Ui.ACCENT & 0x00FFFFFF));
        drawEntry(c, dragItem, cell, 1.1f, 250, dx, dy);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Ui.ACCENT);
        p.setStrokeWidth(Ui.u(1.2f));
        RectF ring = new RectF(dragX - Ui.u(22), dragY - Ui.u(22), dragX + Ui.u(22), dragY + Ui.u(22));
        c.drawCircle(ring.centerX(), ring.centerY(), Ui.u(21), p);
    }

    private void drawPlacementGrid(Canvas c) {
        if (act.currentDesktopPage() != page) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.u(0.7f));
        p.setColor(0x665B8CFF);
        for (int r = 0; r < model.rows; r++) {
            for (int col = 0; col < model.cols; col++) {
                RectF cell = cellRect(col, r, 1, 1);
                cell.inset(Ui.u(2), Ui.u(2));
                c.drawRoundRect(cell, Ui.u(7), Ui.u(7), p);
            }
        }
    }

    private void drawSelection(Canvas c) {
        for (Item it : model.items) {
            if (it.page != page || it.type == Item.WIDGET) continue;
            RectF cell = cellRect(it);
            boolean sel = act.isSelected(it);
            float cx = cell.right - Ui.u(9);
            float cy = cell.top + Ui.u(9);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (sel) {
                p.setColor(Ui.ACCENT);
                c.drawCircle(cx, cy, Ui.u(7.5f), p);
                Ui.glyph(c, Ui.G_CHECK, cx, cy, Ui.u(9), 0xFF0B1020);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Ui.u(1f));
                p.setColor(0x66FFFFFF);
                c.drawCircle(cx, cy, Ui.u(7f), p);
            }
        }
    }

    private Item findItem(float x, float y) {
        for (Item it : model.items) {
            if (it.page != page) continue;
            if (cellRect(it).contains(x, y)) return it;
        }
        return null;
    }

    private void cancelLong() {
        handler.removeCallbacks(pressRunnable);
        handler.removeCallbacks(emptyRunnable);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = e.getX();
                downY = e.getY();
                dragX = downX;
                dragY = downY;
                cancelPress();
                armed = false;
                dragging = false;
                emptyLongDone = false;
                moved = false;
                upSwipe = false;
                int dot = hitDot(downX, downY);
                if (dot >= 0) {
                    act.goPage(dot);
                    return true;
                }
                pressedItem = findItem(downX, downY);
                if (pressedItem != null) {
                    animatePress(0.94f, 90);
                    handler.postDelayed(pressRunnable, 420);
                } else {
                    handler.postDelayed(emptyRunnable, 460);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dragging) {
                    dragX = e.getX();
                    dragY = e.getY();
                    invalidate();
                    return true;
                }
                if (dist > Ui.u(9)) moved = true;
                if (upSwipe && dy > -Ui.u(24)) upSwipe = false;
                if (!dragging && !armed && dy < -Ui.u(30)
                        && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                    upSwipe = true;
                    cancelLong();
                }
                if (pressedItem != null) {
                    if (!armed && dist > Ui.u(9)) {
                        cancelLong();
                    }
                    if (armed && dist > Ui.u(10)) {
                        startDrag(e.getX(), e.getY());
                    }
                } else if (dist > Ui.u(9)) {
                    cancelLong();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                cancelLong();
                if (!dragging && act.widgetMoveMode() && !moved) {
                    act.placeWidgetAt(page, e.getX(), e.getY());
                    pressedItem = null;
                    armed = false;
                    cancelPress();
                    invalidate();
                    return true;
                }
                if (dragging) {
                    finishDrag();
                } else if (upSwipe && !emptyLongDone && !act.manageMode()) {
                    act.openDrawer();
                } else if (pressedItem != null && !moved) {
                    if (armed) {
                        act.showItemSheet(pressedItem);
                    } else if (!emptyLongDone) {
                        onTap(pressedItem);
                    }
                }
                pressedItem = null;
                armed = false;
                dragging = false;
                moved = false;
                upSwipe = false;
                cancelPress();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                cancelLong();
                pressedItem = null;
                armed = false;
                dragging = false;
                moved = false;
                upSwipe = false;
                cancelPress();
                invalidate();
                return true;
            }
        }
        return true;
    }

    private void animatePress(float to, long dur) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(pressScale, to);
        pressAnim.setDuration(dur);
        pressAnim.setInterpolator(new DecelerateInterpolator());
        pressAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                pressScale = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        pressAnim.start();
    }

    private void cancelPress() {
        if (pressAnim != null) {
            pressAnim.cancel();
            pressAnim = null;
        }
        pressScale = 1f;
    }

    private void onTap(Item it) {
        if (act.manageMode()) {
            if (it.type != Item.WIDGET) act.toggleSelect(it);
            return;
        }
        if (it.type == Item.FOLDER) {
            act.showFolder(it);
        } else if (it.type == Item.APP) {
            act.launchKey(it.key);
        } else if (it.type == Item.WIDGET) {
            if ("search".equals(it.kind)) act.openSearch();
            else if ("clock".equals(it.kind) || "date".equals(it.kind)) act.showClock();
        }
    }

    private void startDrag(float x, float y) {
        if (pressedItem == null) return;
        dragging = true;
        armed = false;
        dragItem = pressedItem;
        dragX = x;
        dragY = y;
        upSwipe = false;
        cancelPress();
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        act.haptic();
        invalidate();
    }

    private void finishDrag() {
        Item item = dragItem;
        dragItem = null;
        if (item == null) {
            invalidate();
            return;
        }
        if ((item.type != Item.WIDGET || item.kind != null)
                && dragY >= gridTop && dragY < gridBottom
                && dragX >= 0 && dragX < getWidth()) {
            int col = Math.min(model.cols - 1, Math.max(0, (int) (dragX / cellW)));
            int row = Math.min(model.rows - 1, Math.max(0, (int) ((dragY - gridTop) / cellH)));
            int slot = row * model.cols + col;
            if (slot != item.slot) {
                Item target = model.at(page, slot);
                if (target != null && target.type != Item.WIDGET && item.type != Item.WIDGET) {
                    int oldSlot = item.slot;
                    item.slot = slot;
                    target.slot = oldSlot;
                    act.saveModel();
                } else if (target == null
                        && model.free(page, col, row, item.spanX, item.spanY, item)) {
                    item.slot = slot;
                    act.saveModel();
                }
            }
        }
        act.haptic();
        syncWidgets();
    }

    private static class WidgetHandle extends View {
        final Item item;
        private final LauncherActivity act;

        WidgetHandle(LauncherActivity a, Item it) {
            super(a);
            act = a;
            item = it;
            setClickable(true);
            setFocusable(true);
            setContentDescription("小组件设置");
            setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    act.showItemSheet(item);
                }
            });
        }

        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0) return;
            float pad = Ui.u(1.2f);
            RectF r = new RectF(pad, pad, getWidth() - pad, getHeight() - pad);
            int fill = isPressed() ? 0xE01A2536 : 0xB3101722;
            Ui.rect(c, r, Ui.u(7), fill, 0x4DD8E4FF, 0.7f);
            Ui.glyph(c, Ui.G_WIDGET, r.centerX(), r.centerY(), Ui.u(10),
                    isPressed() ? 0xFFFFFFFF : 0xCCE8F1FF);
        }
    }
}
