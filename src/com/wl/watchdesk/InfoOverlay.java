package com.wl.watchdesk;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;

import java.util.ArrayList;

/** 纯文字说明浮层（帮助 / 关于）。 */
public class InfoOverlay extends Overlay {

    private final String title;
    private final ArrayList<String> lines = new ArrayList<>();
    private final RectF card = new RectF();

    public InfoOverlay(LauncherActivity a, String title, ArrayList<String> lines) {
        super(a);
        this.title = title;
        if (lines != null) this.lines.addAll(lines);
        float h = Math.min(Ui.H - Ui.u(40), Ui.u(46) + this.lines.size() * Ui.u(22));
        card.set(Ui.u(10), (Ui.H - h) / 2f, Ui.W - Ui.u(10), (Ui.H + h) / 2f);
    }

    @Override
    public void open() {
        setAlpha(0f);
        animate().alpha(1f).setDuration(180).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        Paint dim = new Paint();
        dim.setColor(0xCC000000);
        c.drawRect(0, 0, Ui.W, Ui.H, dim);
        Ui.rect(c, card, Ui.u(16), 0xF00D121D, 0x2EFFFFFF, 0.8f);
        Ui.text(c, title, card.left + Ui.u(14), card.top + Ui.u(24), 11.5f, Ui.TXT,
                Ui.TF_MED, Paint.Align.LEFT);
        Ui.glyph(c, Ui.G_CLOSE, card.right - Ui.u(16), card.top + Ui.u(20), Ui.u(10), Ui.TXT3);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0x16FFFFFF);
        c.drawLine(card.left + Ui.u(12), card.top + Ui.u(34), card.right - Ui.u(12), card.top + Ui.u(34), line);

        for (int i = 0; i < lines.size(); i++) {
            String s = Ui.cut(lines.get(i), card.width() - Ui.u(28), 8.5f, Ui.TF_REG);
            Ui.text(c, s, card.left + Ui.u(14), card.top + Ui.u(52) + i * Ui.u(22), 8.5f,
                    Ui.TXT2, Ui.TF_REG, Paint.Align.LEFT);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            if (!card.contains(e.getX(), e.getY())) close();
            else if (e.getY() < card.top + Ui.u(36) && e.getX() > card.right - Ui.u(34)) close();
        }
        return true;
    }
}
