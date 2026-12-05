package com.wl.watchdesk;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;

import java.util.ArrayList;

/** 设置面板：网格、页数、抽屉开关、主题、表盘、屏幕常亮等。 */
public class SettingsOverlay extends Overlay {

    private static final int T_HEAD = 0;
    private static final int T_TOGGLE = 1;
    private static final int T_CHOICE = 2;
    private static final int T_ACTION = 3;
    private static final int T_STEP = 4;
    private static final int T_SWATCH = 5;
    private static final int T_INFO = 6;

    private static final int D_GRID = 1;
    private static final int D_PAGES = 2;
    private static final int D_ARRANGE = 3;
    private static final int D_RESET = 4;
    private static final int F_DRAWER = 5;
    private static final int F_LABELS = 6;
    private static final int L_THEME = 7;
    private static final int L_CLOCK = 8;
    private static final int L_SECONDS = 9;
    private static final int L_BATTERY = 10;
    private static final int M_KEEP = 11;
    private static final int M_HOME = 12;
    private static final int M_WIDGET = 13;
    private static final int M_HELP = 14;
    private static final int A_VERSION = 15;
    private static final int F_WALLPAPER = 16;

    private static class Row {
        int type;
        int id;
        String title = "";
        String value = "";
    }

    private final ArrayList<Row> rows = new ArrayList<>();
    private final float headerH = Ui.u(36);
    private float scrollY, maxScroll;
    private float downY, lastY;
    private boolean moved;
    private int pressedRow = -1;

    public SettingsOverlay(LauncherActivity a) {
        super(a);
        build();
    }

    private void add(int type, int id, String title, String value) {
        Row r = new Row();
        r.type = type;
        r.id = id;
        r.title = title;
        r.value = value;
        rows.add(r);
    }

    private float rowHeight(int type) {
        if (type == T_HEAD) return Ui.u(28);
        if (type == T_SWATCH) return Ui.u(48);
        return Ui.u(42);
    }

    private void build() {
        rows.clear();
        add(T_HEAD, 0, "桌面", "");
        add(T_CHOICE, D_GRID, "网格布局", act.prefs().cols() + " × " + act.prefs().rows());
        add(T_STEP, D_PAGES, "桌面页数", String.valueOf(act.prefs().pages()));
        add(T_ACTION, D_ARRANGE, "自动整理", "按名称重新排列");
        add(T_ACTION, D_RESET, "重置桌面布局", "恢复首次启动状态");

        add(T_HEAD, 0, "功能", "");
        add(T_TOGGLE, F_DRAWER, "应用抽屉", "关闭后全部应用放在桌面");
        add(T_TOGGLE, F_LABELS, "显示图标名称", "");
        add(T_ACTION, M_WIDGET, "小组件管理", "查看 / 移除桌面小组件");

        add(T_HEAD, 0, "外观", "");
        add(T_SWATCH, L_THEME, "主题配色", "");
        add(T_TOGGLE, F_WALLPAPER, "同步系统壁纸", "跟随系统，暗色遮罩");
        add(T_CHOICE, L_CLOCK, "表盘样式", act.prefs().clockStyle() == 1 ? "指针" : "数字");
        add(T_TOGGLE, L_SECONDS, "显示秒数", "");
        add(T_TOGGLE, L_BATTERY, "显示电量", "");
        add(T_TOGGLE, M_KEEP, "屏幕常亮", "桌面常驻时点亮屏幕");

        add(T_HEAD, 0, "关于", "");
        add(T_ACTION, M_HOME, "设为主屏幕", "在系统中选择腕上桌面");
        add(T_ACTION, M_HELP, "手势与使用说明", "");
        add(T_INFO, A_VERSION, "版本", "1.4 · 240×320");

        maxScroll = 0;
        float total = 0;
        for (Row r : rows) total += rowHeight(r.type);
        maxScroll = Math.max(0, total - (Ui.H - headerH - Ui.u(8)));
        scrollY = Math.min(scrollY, maxScroll);
    }

    @Override
    public void open() {
        setAlpha(0f);
        setTranslationX(Ui.u(34));
        setTranslationY(Ui.u(8));
        animate().alpha(1f).translationX(0f).translationY(0f).setDuration(250)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        Ui.bgOpaque(c);
        Ui.glow(c, Ui.W * 0.9f, 0, Ui.u(120), 0x1A000000 | (Ui.ACCENT & 0x00FFFFFF));

        Ui.text(c, "设置", Ui.u(14), Ui.u(23), 13, Ui.TXT, Ui.TF_MED, Paint.Align.LEFT);
        Ui.glyph(c, Ui.G_CLOSE, Ui.W - Ui.u(16), Ui.u(19), Ui.u(11), Ui.TXT3);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x14FFFFFF);
        c.drawLine(Ui.u(12), headerH - Ui.u(2), Ui.W - Ui.u(12), headerH - Ui.u(2), line);

        c.save();
        c.clipRect(0, headerH, Ui.W, Ui.H);

        float y = headerH - scrollY;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            float h = rowHeight(r.type);
            if (y + h < headerH - Ui.u(4) || y > Ui.H) {
                y += h;
                continue;
            }
            drawRow(c, r, y, h, i == pressedRow);
            y += h;
        }
        c.restore();

        if (maxScroll > 0) {
            Paint fade = new Paint();
            fade.setShader(new android.graphics.LinearGradient(0, Ui.H - Ui.u(26), 0, Ui.H,
                    0x00000000, 0x99000000, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, Ui.H - Ui.u(26), Ui.W, Ui.H, fade);
        }
    }

    private void drawRow(Canvas c, Row r, float top, float h, boolean pressed) {
        if (pressed) {
            Paint p = new Paint();
            p.setColor(0x14FFFFFF);
            c.drawRect(0, top, Ui.W, top + h, p);
        }
        float centerY = top + h / 2f;
        if (r.type == T_HEAD) {
            Ui.text(c, r.title, Ui.u(14), centerY + Ui.u(4), 9, Ui.TXT3, Ui.TF_MED, Paint.Align.LEFT);
            return;
        }

        Ui.text(c, r.title, Ui.u(14), centerY + Ui.u(3.5f), 10, Ui.TXT, Ui.TF_REG, Paint.Align.LEFT);
        String sub = null;
        if (r.type == T_TOGGLE && r.value.length() > 0) sub = r.value;
        if (r.type == T_ACTION && r.value.length() > 0) sub = r.value;
        if (sub != null) {
            Ui.text(c, Ui.cut(sub, Ui.u(140), 7.5f, Ui.TF_REG), Ui.u(14), centerY + Ui.u(15),
                    7.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.LEFT);
        }
        if (r.type == T_ACTION && sub == null) {
            Ui.text(c, r.value, Ui.W - Ui.u(28), centerY + Ui.u(3.5f), 8.5f, Ui.TXT3,
                    Ui.TF_REG, Paint.Align.RIGHT);
        }

        switch (r.type) {
            case T_TOGGLE: {
                boolean on = toggleValue(r.id);
                drawSwitch(c, Ui.W - Ui.u(46), centerY - Ui.u(8), Ui.u(32), Ui.u(16), on);
                break;
            }
            case T_CHOICE: {
                float vw = Ui.measure(r.value, 8.5f, Ui.TF_MED);
                float right = Ui.W - Ui.u(14);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0x0FFFFFFF);
                RectF pill = new RectF(right - vw - Ui.u(16), centerY - Ui.u(9),
                        right, centerY + Ui.u(9));
                c.drawRoundRect(pill, Ui.u(8), Ui.u(8), p);
                Ui.text(c, r.value, pill.centerX(), centerY + Ui.u(3.2f), 8.5f, Ui.ACCENT,
                        Ui.TF_MED, Paint.Align.CENTER);
                break;
            }
            case T_STEP: {
                drawStep(c, centerY, act.prefs().pages());
                break;
            }
            case T_ACTION: {
                Ui.glyph(c, Ui.G_CHEVRON, Ui.W - Ui.u(16), centerY, Ui.u(9), 0x55FFFFFF);
                break;
            }
            case T_SWATCH: {
                drawSwatches(c, centerY);
                break;
            }
            case T_INFO: {
                Ui.text(c, r.value, Ui.W - Ui.u(16), centerY + Ui.u(3.5f), 8.5f, Ui.TXT3,
                        Ui.TF_REG, Paint.Align.RIGHT);
                break;
            }
        }

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x0DFFFFFF);
        c.drawLine(Ui.u(14), top + h, Ui.W - Ui.u(14), top + h, line);
    }

    private boolean toggleValue(int id) {
        Prefs p = act.prefs();
        switch (id) {
            case F_DRAWER: return p.drawer();
            case F_LABELS: return p.labels();
            case F_WALLPAPER: return p.wallpaper();
            case L_SECONDS: return p.showSeconds();
            case L_BATTERY: return p.showBattery();
            case M_KEEP: return p.keepAwake();
            default: return false;
        }
    }

    private void drawSwitch(Canvas c, float left, float top, float w, float h, boolean on) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(on ? ((Ui.ACCENT & 0x00FFFFFF) | 0x55000000) : 0x1AFFFFFF);
        RectF r = new RectF(left, top, left + w, top + h);
        c.drawRoundRect(r, h / 2f, h / 2f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.u(0.7f));
        p.setColor(on ? ((Ui.ACCENT & 0x00FFFFFF) | 0xAA000000) : 0x33FFFFFF);
        c.drawRoundRect(r, h / 2f, h / 2f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? 0xFFFFFFFF : 0x88FFFFFF);
        float cx = on ? left + w - h / 2f : left + h / 2f;
        c.drawCircle(cx, top + h / 2f, h / 2f - Ui.u(2), p);
    }

    private void drawStep(Canvas c, float centerY, int value) {
        float y = centerY - Ui.u(8);
        float box = Ui.u(18);
        float right = Ui.W - Ui.u(14);
        RectF plus = new RectF(right - box, y, right, y + box * 2);
        RectF minus = new RectF(right - box * 3 - Ui.u(22), y, right - box * 2 - Ui.u(22), y + box * 2);
        Ui.rect(c, plus, Ui.u(8), 0x12FFFFFF, 0x26FFFFFF, 0.6f);
        Ui.rect(c, minus, Ui.u(8), 0x12FFFFFF, 0x26FFFFFF, 0.6f);
        Ui.glyph(c, Ui.G_PLUS, plus.centerX(), plus.centerY(), Ui.u(8), Ui.TXT2);
        Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
        mp.setColor(0xAAFFFFFF);
        mp.setStrokeWidth(Ui.u(1.2f));
        c.drawLine(minus.centerX() - Ui.u(3), minus.centerY(), minus.centerX() + Ui.u(3), minus.centerY(), mp);
        Ui.text(c, String.valueOf(value), (plus.left + minus.right) / 2f, centerY + Ui.u(3.5f),
                9, Ui.TXT, Ui.TF_MED, Paint.Align.CENTER);
    }

    private void drawSwatches(Canvas c, float centerY) {
        int[] colors = {0xFF5B8CFF, 0xFFA9B6CC, 0xFFA17CFF, 0xFF3EE0A5, 0xFFFFA45B};
        float r = Ui.u(6.5f);
        float gap = Ui.u(21);
        float startX = Ui.W - Ui.u(14) - 4 * gap;
        for (int i = 0; i < colors.length; i++) {
            float cx = startX + i * gap;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (act.prefs().theme() == i) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Ui.u(1.4f));
                p.setColor(0xAAFFFFFF);
                c.drawCircle(cx, centerY, r + Ui.u(3), p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(colors[i]);
            c.drawCircle(cx, centerY, r, p);
        }
    }

    private int rowAt(float y) {
        if (y < headerH) return -1;
        float cy = headerH - scrollY;
        for (int i = 0; i < rows.size(); i++) {
            float h = rowHeight(rows.get(i).type);
            if (y >= cy && y < cy + h) return i;
            cy += h;
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                lastY = downY;
                moved = false;
                pressedRow = rowAt(downY);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = e.getY() - lastY;
                lastY = e.getY();
                if (Math.abs(e.getY() - downY) > Ui.u(8)) {
                    moved = true;
                    pressedRow = -1;
                    scrollY -= dy;
                    if (scrollY < 0) scrollY = 0;
                    if (scrollY > maxScroll) scrollY = maxScroll;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int idx = rowAt(e.getY());
                pressedRow = -1;
                invalidate();
                if (moved) return true;
                if (e.getY() < headerH) {
                    if (e.getX() > Ui.W - Ui.u(40)) close();
                    return true;
                }
                if (idx >= 0 && idx < rows.size()) {
                    Row r = rows.get(idx);
                    if (r.type == T_SWATCH) {
                        float gap = Ui.u(21);
                        float startX = Ui.W - Ui.u(14) - 4 * gap;
                        int sel = Math.round((e.getX() - startX) / gap);
                        if (sel >= 0 && sel < 5 && Math.abs(e.getX() - (startX + sel * gap)) < Ui.u(12)) {
                            act.applyTheme(sel);
                            build();
                            invalidate();
                        }
                        return true;
                    }
                    if (r.type == T_STEP) {
                        float boxRight = Ui.W - Ui.u(14);
                        if (e.getX() > boxRight - Ui.u(24)) {
                            act.changePages(1);
                            build();
                            invalidate();
                        } else if (e.getX() < boxRight - Ui.u(46) && e.getX() > boxRight - Ui.u(80)) {
                            act.changePages(-1);
                            build();
                            invalidate();
                        }
                        return true;
                    }
                    onRow(r);
                    build();
                    invalidate();
                }
                return true;
            }
        }
        return true;
    }

    private void onRow(Row r) {
        switch (r.id) {
            case D_GRID:
                act.cycleGrid();
                break;
            case D_ARRANGE:
                act.autoArrange();
                break;
            case D_RESET:
                act.resetLayout();
                break;
            case F_DRAWER:
                act.setDrawerEnabled(!act.prefs().drawer());
                break;
            case F_WALLPAPER:
                act.setWallpaperEnabled(!act.prefs().wallpaper());
                invalidate();
                break;
            case F_LABELS:
                act.prefs().setLabels(!act.prefs().labels());
                act.refreshDesktop();
                break;
            case L_CLOCK:
                act.prefs().setClockStyle(act.prefs().clockStyle() == 1 ? 0 : 1);
                act.refreshClock();
                break;
            case L_SECONDS:
                act.prefs().setShowSeconds(!act.prefs().showSeconds());
                act.refreshClock();
                break;
            case L_BATTERY:
                act.prefs().setShowBattery(!act.prefs().showBattery());
                act.refreshDesktop();
                act.refreshClock();
                break;
            case M_KEEP:
                act.setKeepAwake(!act.prefs().keepAwake());
                break;
            case M_HOME:
                act.openHomeSettings();
                break;
            case M_WIDGET:
                act.showWidgetManager();
                break;
            case M_HELP:
                act.showHelp();
                break;
            default:
                break;
        }
    }

    @Override
    public boolean onBack() {
        close();
        return true;
    }
}
