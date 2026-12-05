package com.wl.watchdesk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.DisplayMetrics;

/** 全局尺寸/配色/绘制工具。所有尺寸均以 240x320 设计稿为基准，按屏宽等比缩放。 */
public final class Ui {

    public static float S = 1f;
    public static boolean WALLPAPER = false;
    public static int W = 240, H = 320;
    private static float DENSITY = 1f;

    public static Typeface TF_BOLD;
    public static Typeface TF_MED;
    public static Typeface TF_REG;
    public static Typeface TF_LIGHT;

    public static int BG_TOP = 0xFF070B14;
    public static int BG_BOT = 0xFF131A2A;
    public static int ACCENT = 0xFF5B8CFF;
    public static int ACCENT_2 = 0xFF5FD6FF;
    public static final int TXT = 0xFFF3F6FB;
    public static final int TXT2 = 0xB8FFFFFF;
    public static final int TXT3 = 0x6EFFFFFF;
    public static final int GLASS = 0x14FFFFFF;
    public static final int STROKE = 0x2AFFFFFF;
    public static final int DANGER = 0xFFFF6B6B;
    public static final int OK = 0xFF4ADE80;

    public static final int G_GRID = 0;
    public static final int G_PLUS = 1;
    public static final int G_PENCIL = 2;
    public static final int G_GEAR = 3;
    public static final int G_CLOSE = 4;
    public static final int G_SEARCH = 5;
    public static final int G_CHECK = 6;
    public static final int G_LIST = 7;
    public static final int G_BACK = 8;
    public static final int G_DOTS = 9;
    public static final int G_CHEVRON = 10;
    public static final int G_WIDGET = 11;

    private Ui() {
    }

    public static void init(Context c) {
        DisplayMetrics dm = new DisplayMetrics();
        try {
            android.view.WindowManager wm = (android.view.WindowManager)
                    c.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) wm.getDefaultDisplay().getRealMetrics(dm);
        } catch (Throwable ignored) {
            dm = c.getResources().getDisplayMetrics();
        }
        if (dm.widthPixels <= 0) dm = c.getResources().getDisplayMetrics();
        W = dm.widthPixels;
        H = dm.heightPixels;
        DENSITY = dm.density > 0 ? dm.density : 1f;
        S = Math.min(W / 240f, Math.max(1, H) / 320f);
        if (S <= 0f) S = 1f;
        TF_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
        TF_MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        TF_REG = Typeface.create("sans-serif", Typeface.NORMAL);
        TF_LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    }

    public static float u(float v) {
        return v * S;
    }

    public static int iu(float v) {
        return Math.round(v * S);
    }

    public static float dp(float px) {
        return px / DENSITY;
    }

    public static void setTheme(int t) {
        switch (t) {
            case 1:
                BG_TOP = 0xFF08090B; BG_BOT = 0xFF1B1D22;
                ACCENT = 0xFFA9B6CC; ACCENT_2 = 0xFFE4ECF9;
                break;
            case 2:
                BG_TOP = 0xFF0B0714; BG_BOT = 0xFF1D1133;
                ACCENT = 0xFFA17CFF; ACCENT_2 = 0xFFFF8AD4;
                break;
            case 3:
                BG_TOP = 0xFF05110D; BG_BOT = 0xFF10251D;
                ACCENT = 0xFF3EE0A5; ACCENT_2 = 0xFF9CF7D9;
                break;
            case 4:
                BG_TOP = 0xFF140C07; BG_BOT = 0xFF2A1A12;
                ACCENT = 0xFFFFA45B; ACCENT_2 = 0xFFFFD9A3;
                break;
            default:
                BG_TOP = 0xFF070B14; BG_BOT = 0xFF131A2A;
                ACCENT = 0xFF5B8CFF; ACCENT_2 = 0xFF5FD6FF;
                break;
        }
    }

    public static void bg(Canvas c) {
        if (!WALLPAPER) {
            bgOpaque(c);
            return;
        }
        Paint p = new Paint();
        int top = (BG_TOP & 0x00FFFFFF) | 0xA6000000;
        int bottom = (BG_BOT & 0x00FFFFFF) | 0x70000000;
        p.setShader(new LinearGradient(0, 0, W * 0.2f, H, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
    }

    public static void bgOpaque(Canvas c) {
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, W * 0.35f, H, BG_TOP, BG_BOT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
    }

    public static void glow(Canvas c, float cx, float cy, float radius, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.RadialGradient(cx, cy, Math.max(1f, radius),
                new int[]{color, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, p);
    }

    public static void text(Canvas c, String s, float x, float y, float size, int color,
                            Typeface tf, Paint.Align align) {
        if (s == null) s = "";
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTypeface(tf == null ? TF_REG : tf);
        p.setTextSize(size * S);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    public static float measure(String s, float size, Typeface tf) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(tf == null ? TF_REG : tf);
        p.setTextSize(size * S);
        return p.measureText(s == null ? "" : s);
    }

    public static void rect(Canvas c, RectF r, float radius, int fill, int stroke, float strokeW) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (fill != 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(fill);
            c.drawRoundRect(r, radius * S, radius * S, p);
        }
        if (stroke != 0 && strokeW > 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(stroke);
            p.setStrokeWidth(strokeW * S);
            c.drawRoundRect(r, radius * S, radius * S, p);
        }
    }

    public static void drawIcon(Canvas c, Bitmap b, RectF r, float radius) {
        if (b == null) return;
        Path path = new Path();
        path.addRoundRect(r, radius * S, radius * S, Path.Direction.CW);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.save();
        c.clipPath(path);
        c.drawBitmap(b, null, r, p);
        c.restore();
    }

    public static String cut(String s, float maxPx, float size, Typeface tf) {
        if (s == null) return "";
        if (measure(s, size, tf) <= maxPx) return s;
        String dots = "…";
        for (int len = s.length() - 1; len > 0; len--) {
            String t = s.substring(0, len) + dots;
            if (measure(t, size, tf) <= maxPx) return t;
        }
        return dots;
    }

    public static void glyph(Canvas c, int id, float cx, float cy, float size, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStrokeWidth(Math.max(1f, size * 0.085f));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        float h = size / 2f;
        switch (id) {
            case G_GRID: {
                p.setStyle(Paint.Style.FILL);
                float q = size * 0.29f;
                float d = size * 0.11f;
                float ox = cx - (q * 2f + d) / 2f;
                float oy = cy - (q * 2f + d) / 2f;
                for (int i = 0; i < 2; i++) {
                    for (int j = 0; j < 2; j++) {
                        RectF r = new RectF(ox + j * (q + d), oy + i * (q + d),
                                ox + j * (q + d) + q, oy + i * (q + d) + q);
                        c.drawRoundRect(r, q * 0.26f, q * 0.26f, p);
                    }
                }
                break;
            }
            case G_PLUS: {
                c.drawLine(cx - h * 0.72f, cy, cx + h * 0.72f, cy, p);
                c.drawLine(cx, cy - h * 0.72f, cx, cy + h * 0.72f, p);
                break;
            }
            case G_PENCIL: {
                float x1 = cx - h * 0.62f;
                float y1 = cy + h * 0.62f;
                float x2 = cx + h * 0.58f;
                float y2 = cy - h * 0.58f;
                c.drawLine(x1, y1, x2, y2, p);
                c.drawLine(x1, y1, x1 + h * 0.34f, y1, p);
                c.drawLine(x1, y1, x1, y1 - h * 0.34f, p);
                break;
            }
            case G_LIST: {
                p.setStyle(Paint.Style.FILL);
                float r = size * 0.055f;
                for (int i = -1; i <= 1; i++) {
                    c.drawCircle(cx - h * 0.72f, cy + i * h * 0.52f, r, p);
                    RectF rr = new RectF(cx - h * 0.30f, cy + i * h * 0.52f - size * 0.035f,
                            cx + h * 0.72f, cy + i * h * 0.52f + size * 0.035f);
                    c.drawRoundRect(rr, size * 0.03f, size * 0.03f, p);
                }
                break;
            }
            case G_GEAR: {
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(cx, cy, h * 0.40f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i + Math.PI / 8;
                    float x1 = (float) (cx + Math.cos(a) * h * 0.52f);
                    float y1 = (float) (cy + Math.sin(a) * h * 0.52f);
                    float x2 = (float) (cx + Math.cos(a) * h * 0.74f);
                    float y2 = (float) (cy + Math.sin(a) * h * 0.74f);
                    c.drawLine(x1, y1, x2, y2, p);
                }
                break;
            }
            case G_CLOSE: {
                c.drawLine(cx - h * 0.62f, cy - h * 0.62f, cx + h * 0.62f, cy + h * 0.62f, p);
                c.drawLine(cx + h * 0.62f, cy - h * 0.62f, cx - h * 0.62f, cy + h * 0.62f, p);
                break;
            }
            case G_SEARCH: {
                float r = h * 0.58f;
                c.drawCircle(cx - h * 0.10f, cy - h * 0.10f, r, p);
                c.drawLine(cx + h * 0.32f, cy + h * 0.32f, cx + h * 0.74f, cy + h * 0.74f, p);
                break;
            }
            case G_CHECK: {
                p.setStrokeWidth(Math.max(1f, size * 0.11f));
                c.drawLine(cx - h * 0.62f, cy, cx - h * 0.16f, cy + h * 0.42f, p);
                c.drawLine(cx - h * 0.16f, cy + h * 0.42f, cx + h * 0.64f, cy - h * 0.42f, p);
                break;
            }
            case G_BACK: {
                c.drawLine(cx + h * 0.42f, cy - h * 0.55f, cx - h * 0.30f, cy, p);
                c.drawLine(cx - h * 0.30f, cy, cx + h * 0.42f, cy + h * 0.55f, p);
                break;
            }
            case G_DOTS: {
                p.setStyle(Paint.Style.FILL);
                float r = size * 0.075f;
                c.drawCircle(cx - size * 0.30f, cy, r, p);
                c.drawCircle(cx, cy, r, p);
                c.drawCircle(cx + size * 0.30f, cy, r, p);
                break;
            }
            case G_CHEVRON: {
                c.drawLine(cx - h * 0.35f, cy - h * 0.35f, cx + h * 0.25f, cy, p);
                c.drawLine(cx + h * 0.25f, cy, cx - h * 0.35f, cy + h * 0.35f, p);
                break;
            }
            case G_WIDGET: {
                p.setStyle(Paint.Style.STROKE);
                float q = size * 0.62f;
                RectF outer = new RectF(cx - q, cy - q, cx + q, cy + q);
                c.drawRoundRect(outer, size * 0.12f, size * 0.12f, p);
                c.drawLine(cx - q, cy - q * 0.18f, cx + q, cy - q * 0.18f, p);
                c.drawCircle(cx - q * 0.42f, cy - q * 0.55f, size * 0.045f, p);
                break;
            }
            default:
                break;
        }
    }

    public static void batteryGlyph(Canvas c, float x, float y, int level, boolean charging) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeWidth(Math.max(1f, u(0.8f)));
        p.setStyle(Paint.Style.STROKE);
        p.setColor(TXT3);
        RectF body = new RectF(x, y, x + u(13), y + u(6.5f));
        c.drawRoundRect(body, u(2), u(2), p);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(x + u(13), y + u(2f), x + u(15f), y + u(4.5f), p);
        if (level >= 0) {
            int col = level <= 20 ? DANGER : (charging ? OK : ACCENT);
            RectF fill = new RectF(body.left + u(1.2f), body.top + u(1.2f),
                    body.left + u(1.2f) + (body.width() - u(2.4f)) * (level / 100f), body.bottom - u(1.2f));
            p.setColor(col);
            c.drawRoundRect(fill, u(1f), u(1f), p);
        }
    }
}
