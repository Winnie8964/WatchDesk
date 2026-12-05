package com.wl.watchdesk;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Scroller;

/** 横向分页容器：桌面多页 + 末页表盘。 */
public class Pager extends ViewGroup {

    public interface Listener {
        void onPage(int index);

        void onSwipeFromFirst();
    }

    private final Scroller scroller;
    private VelocityTracker velocity;
    private int pageW = 1;
    private int current = 0;
    private boolean dragging;
    private boolean paging = true;
    private float downX, downY, lastX;
    private final int slop;
    private Listener listener;

    public Pager(Context c) {
        super(c);
        scroller = new Scroller(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClipChildren(false);
        setClipToPadding(false);
        setBackgroundColor(Ui.WALLPAPER ? 0x00000000 : 0xFF05070C);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public int getCurrent() {
        return current;
    }

    public int pageCount() {
        return getChildCount();
    }

    public void setPagingEnabled(boolean on) {
        paging = on;
    }

    public void setCurrent(int page, boolean animate) {
        if (getChildCount() == 0) return;
        page = Math.max(0, Math.min(getChildCount() - 1, page));
        int target = page * pageW;
        current = page;
        if (animate) {
            scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 320);
            postInvalidateOnAnimation();
        } else {
            scrollTo(target, 0);
        }
        if (listener != null) listener.onPage(page);
    }

    private void abortScroll() {
        if (!scroller.isFinished()) scroller.abortAnimation();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        if (w <= 0) w = Ui.W;
        if (h <= 0) h = Ui.H;
        pageW = w;
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            ch.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        pageW = w;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, i * w + w, b - t);
        }
        updateTransforms();
    }

    /** 翻页视差：离中心越远的页略微缩小并变暗，形成纵深过渡。 */
    private void updateTransforms() {
        int w = pageW;
        if (w <= 0) return;
        int sx = getScrollX();
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            float offset = Math.abs(ch.getLeft() - sx) / (float) w;
            float f = Math.min(1f, offset);
            float scale = 1f - 0.10f * f;
            float alpha = 1f - 0.34f * f;
            ch.setScaleX(scale);
            ch.setScaleY(scale);
            ch.setAlpha(alpha);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!paging || getChildCount() < 1) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                dragging = false;
                abortScroll();
                if (velocity == null) velocity = VelocityTracker.obtain();
                else velocity.clear();
                velocity.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > slop * 1.6f && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    dragging = true;
                    lastX = e.getX();
                    return true;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                dragging = false;
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!paging || getChildCount() < 1) return false;
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                abortScroll();
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) return true;
                float x = e.getX();
                float delta = x - lastX;
                lastX = x;
                scrollBy((int) -delta, 0);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return true;
                dragging = false;
                int target = current;
                float vx = 0;
                try {
                    velocity.computeCurrentVelocity(1000);
                    vx = velocity.getXVelocity();
                } catch (Exception ignored) {
                }
                if (vx < -420 && current < getChildCount() - 1) target = current + 1;
                else if (vx > 420 && current > 0) target = current - 1;
                else {
                    float pos = getScrollX() / (float) Math.max(1, pageW);
                    target = Math.round(pos);
                    float frac = pos - (float) Math.floor(pos);
                    if (frac > 0.45f) target = (int) Math.floor(pos) + 1;
                    else if (frac > 0.1f) target = (int) Math.floor(pos);
                    target = Math.max(0, Math.min(getChildCount() - 1, target));
                }
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                if (current == 0 && getScrollX() == 0 && (e.getX() - downX) > slop * 4.5f
                        && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY) * 1.3f) {
                    if (listener != null) listener.onSwipeFromFirst();
                    return true;
                }
                setCurrent(target, true);
                return true;
        }
        return true;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    @Override
    public void scrollTo(int x, int y) {
        int min = 0;
        int max = Math.max(0, (getChildCount() - 1) * pageW);
        int nx = x;
        if (nx < min) nx = min;
        if (nx > max) nx = max;
        super.scrollTo(nx, y);
        updateTransforms();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        pageW = Math.max(1, w);
        scrollTo(current * pageW, 0);
    }
}
