package com.wl.watchdesk;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Set;

/** 全屏搜索：输入即筛选，点按直达应用。 */
public class SearchOverlay extends ViewGroup {

    private final LauncherActivity act;
    private final EditText input;
    private final ArrayList<AppRepo.App> results = new ArrayList<>();
    private final Set<String> hidden;
    private float gridTop, cellW, cellH;
    private final RectF closeRect = new RectF();
    private final float barH = Ui.u(28);

    public SearchOverlay(LauncherActivity a) {
        super(a);
        act = a;
        hidden = a.prefs().hidden();
        setWillNotDraw(false);
        setFocusable(true);
        gridTop = Ui.u(50);
        cellW = Ui.W / 4f;
        cellH = (Ui.H - gridTop - Ui.u(8)) / 5f;
        closeRect.set(Ui.W - Ui.u(32), Ui.u(6), Ui.W - Ui.u(6), Ui.u(30));

        input = new EditText(a);
        input.setSingleLine(true);
        input.setGravity(android.view.Gravity.CENTER_VERTICAL);
        input.setTextColor(Ui.TXT);
        input.setHintTextColor(0x5FFFFFFF);
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.u(10.5f));
        input.setHint("搜索应用");
        input.setBackground(null);
        input.setPadding(Ui.iu(26), 0, Ui.iu(6), 0);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setFocusableInTouchMode(true);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a2) {
            }

            public void onTextChanged(CharSequence s, int st, int b, int c) {
                filter(s == null ? "" : s.toString());
            }

            public void afterTextChanged(Editable s) {
            }
        });
        addView(input);
        filter("");
    }

    private void filter(String q) {
        results.clear();
        String query = q.trim().toLowerCase();
        for (AppRepo.App app : act.repo().apps) {
            if (hidden.contains(app.key)) continue;
            if (query.length() == 0 || app.label.toLowerCase().contains(query)) {
                results.add(app);
                if (results.size() >= 20) break;
            }
        }
        invalidate();
    }

    public void open() {
        setAlpha(0f);
        setTranslationY(Ui.u(14));
        setScaleX(0.97f);
        setScaleY(0.97f);
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        post(new Runnable() {
            public void run() {
                requestFocus();
            }
        });
    }

    public void close() {
        hideIme();
        animate().alpha(0f).translationY(Ui.u(12)).setDuration(170).withEndAction(new Runnable() {
            public void run() {
                act.removeOverlay(SearchOverlay.this);
            }
        }).start();
    }

    public boolean onBack() {
        close();
        return true;
    }

    private void hideIme() {
        try {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(Ui.W, Ui.H);
        input.measure(MeasureSpec.makeMeasureSpec(Math.max(1, Ui.W - Ui.iu(48)), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((int) barH, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int top = Ui.iu(5);
        input.layout(Ui.iu(8), top, Ui.W - Ui.iu(40), top + (int) barH);
    }

    @Override
    protected void onDraw(Canvas c) {
        Ui.bgOpaque(c);
        Ui.glow(c, Ui.W * 0.5f, Ui.u(10), Ui.u(150), 0x1A000000 | (Ui.ACCENT & 0x00FFFFFF));

        RectF bar = new RectF(Ui.u(6), Ui.u(5), Ui.W - Ui.u(38), Ui.u(5) + barH);
        Ui.rect(c, bar, Ui.u(14), 0x14FFFFFF, 0x2AFFFFFF, 0.8f);
        Ui.glyph(c, Ui.G_SEARCH, bar.left + Ui.u(12), bar.centerY(), Ui.u(10), Ui.TXT3);
        Ui.glyph(c, Ui.G_CLOSE, closeRect.centerX(), closeRect.centerY(), Ui.u(10), Ui.TXT3);

        if (results.isEmpty()) {
            String msg = input.getText().length() == 0 ? "输入名称搜索应用" : "未找到匹配的应用";
            Ui.text(c, msg, Ui.W / 2f, Ui.H / 2f, 10.5f, Ui.TXT3, Ui.TF_REG, Paint.Align.CENTER);
            return;
        }

        for (int i = 0; i < results.size(); i++) {
            AppRepo.App app = results.get(i);
            int col = i % 4;
            int row = i / 4;
            if (row >= 5) break;
            RectF cell = new RectF(col * cellW, gridTop + row * cellH,
                    (col + 1) * cellW, gridTop + (row + 1) * cellH);
            float icon = Math.min(cellW * 0.66f, cellH * 0.62f);
            float cx = cell.centerX();
            float cy = cell.centerY() - Ui.u(4);
            RectF iconRect = new RectF(cx - icon / 2, cy - icon / 2, cx + icon / 2, cy + icon / 2);
            RectF plate = new RectF(iconRect.left - Ui.u(2), iconRect.top - Ui.u(2),
                    iconRect.right + Ui.u(2), iconRect.bottom + Ui.u(2));
            Ui.rect(c, plate, Ui.u(9), 0x0DFFFFFF, 0x20FFFFFF, 0.6f);
            Bitmap bmp = app.icon != null ? app.icon : act.repo().icon(app.key);
            if (bmp != null) Ui.drawIcon(c, bmp, iconRect, Ui.u(7));
            String label = Ui.cut(app.label, cellW - Ui.u(4), 8, Ui.TF_REG);
            Ui.text(c, label, cx, iconRect.bottom + Ui.u(11), 8, Ui.TXT2, Ui.TF_REG, Paint.Align.CENTER);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_UP) {
            return e.getActionMasked() == MotionEvent.ACTION_DOWN;
        }
        if (closeRect.contains(e.getX(), e.getY())) {
            close();
            return true;
        }
        if (e.getY() < gridTop) return true;
        int col = (int) (e.getX() / cellW);
        int row = (int) ((e.getY() - gridTop) / cellH);
        int idx = row * 4 + col;
        if (col >= 0 && col < 4 && row >= 0 && row < 5 && idx < results.size()) {
            act.launchKey(results.get(idx).key);
            close();
        }
        return true;
    }
}
