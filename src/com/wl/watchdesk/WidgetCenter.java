package com.wl.watchdesk;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.os.Bundle;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/** AppWidget 宿主：分配 ID、绑定、生成视图、更新尺寸。 */
public class WidgetCenter {

    private final LauncherActivity act;
    private final AppWidgetManager awm;
    private AppWidgetHost host;
    private boolean listening;

    public WidgetCenter(LauncherActivity a) {
        act = a;
        awm = AppWidgetManager.getInstance(a);
        host = new AppWidgetHost(a, 0x7761);
    }

    public void start() {
        if (listening) return;
        try {
            host.startListening();
            listening = true;
        } catch (Exception ignored) {
        }
    }

    public void stop() {
        if (!listening) return;
        try {
            host.stopListening();
        } catch (Exception ignored) {
        }
        listening = false;
    }

    public ArrayList<AppWidgetProviderInfo> providers() {
        ArrayList<AppWidgetProviderInfo> list = new ArrayList<>();
        try {
            list.addAll(awm.getInstalledProviders());
        } catch (Exception ignored) {
        }
        Collections.sort(list, new Comparator<AppWidgetProviderInfo>() {
            public int compare(AppWidgetProviderInfo a, AppWidgetProviderInfo b) {
                return label(a).compareToIgnoreCase(label(b));
            }
        });
        return list;
    }

    public String label(AppWidgetProviderInfo info) {
        if (info == null) return "小组件";
        try {
            CharSequence cs = info.loadLabel(act.getPackageManager());
            if (cs != null && cs.length() > 0) return cs.toString();
        } catch (Exception ignored) {
        }
        return info.provider == null ? "小组件" : info.provider.getPackageName();
    }

    public int allocate() {
        try {
            start();
            return host.allocateAppWidgetId();
        } catch (Exception e) {
            return -1;
        }
    }

    public boolean bindExisting(int id, android.content.ComponentName provider) {
        if (id < 0 || provider == null) return false;
        try {
            return awm.bindAppWidgetIdIfAllowed(id, provider);
        } catch (Exception e) {
            return false;
        }
    }

    public int bind(AppWidgetProviderInfo info) {
        if (info == null || info.provider == null) return -1;
        int id = allocate();
        if (id < 0) return -1;
        if (bindExisting(id, info.provider)) return id;
        try {
            host.deleteAppWidgetId(id);
        } catch (Exception ignored) {
        }
        return -1;
    }

    public View createView(Item it) {
        if (it == null || it.widgetId < 0) return null;
        try {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(it.widgetId);
            if (info == null) return null;
            AppWidgetHostView v = host.createView(act, it.widgetId, info);
            v.setAppWidget(it.widgetId, info);
            return v;
        } catch (Throwable t) {
            return null;
        }
    }

    public void updateOptions(int widgetId, float wpx, float hpx) {
        if (widgetId < 0) return;
        try {
            Bundle b = new Bundle();
            int w = Math.max(40, (int) Ui.dp(wpx));
            int h = Math.max(40, (int) Ui.dp(hpx));
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w - 4);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h - 4);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h);
            awm.updateAppWidgetOptions(widgetId, b);
        } catch (Throwable ignored) {
        }
    }

    public void delete(int widgetId) {
        if (widgetId < 0) return;
        try {
            host.deleteAppWidgetId(widgetId);
        } catch (Exception ignored) {
        }
    }

    public int[] spans(AppWidgetProviderInfo info) {
        float cellDp = Ui.dp(Ui.W / (float) act.model().cols);
        float cellDpH = Ui.dp((Ui.H - Ui.u(22) - Ui.u(50)) / (float) act.model().rows);
        int sx = 1;
        int sy = 1;
        if (info != null) {
            sx = Math.max(1, Math.min(act.model().cols,
                    (int) Math.ceil(info.minWidth / Math.max(1f, cellDp))));
            sy = Math.max(1, Math.min(act.model().rows,
                    (int) Math.ceil(info.minHeight / Math.max(1f, cellDpH))));
        }
        return new int[]{sx, sy};
    }
}
