package com.wl.watchdesk;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** 腕上桌面主界面：表盘开屏页 + 多页桌面 + 抽屉 + 管理 + 设置。 */
public class LauncherActivity extends Activity implements Pager.Listener {

    private Prefs prefs;
    private AppRepo repo;
    private Model model;
    private WidgetCenter widgetCenter;

    private FrameLayout root;
    private Pager pager;
    private DockView dock;
    private ClockView clockView;
    private boolean clockVisible = true;
    private ManageBar manageBar;
    private View overlay;

    private final ArrayList<DesktopView> pages = new ArrayList<>();
    private final HashSet<Item> selected = new HashSet<>();
    private boolean manage;
    private boolean repoReady;

    private int battery = -1;
    private boolean charging;
    private String clockText = "--:--";
    private long clockMinute = -1L;
    private SimpleDateFormat hmFmt;

    private int pendingWidgetId = -1;
    private AppWidgetProviderInfo pendingWidgetInfo;
    private Item movingWidget;

    private final Handler ui = new Handler(Looper.getMainLooper());

    private BroadcastReceiver batteryRx;
    private BroadcastReceiver pkgRx;
    private BroadcastReceiver screenRx;
    private boolean screenWasOff;

    private static final int REQ_BIND = 42;

    private final Runnable clockTick = new Runnable() {
        public void run() {
            for (DesktopView v : pages) v.invalidate();
            ui.postDelayed(this, 15000);
        }
    };

    private final Runnable reloadRunnable = new Runnable() {
        public void run() {
            reloadApps();
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Ui.init(this);
        prefs = new Prefs(this);
        Ui.setTheme(prefs.theme());
        applyWallpaper();
        repo = new AppRepo(this);
        model = new Model();
        widgetCenter = new WidgetCenter(this);

        hmFmt = new SimpleDateFormat(android.text.format.DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm",
                Locale.getDefault());

        model.cols = prefs.cols();
        model.rows = prefs.rows();
        model.pages = prefs.pages();
        String json = prefs.layout();
        if (json != null) model.fromJson(json);
        model.ensureValid();

        buildUi();
        applyKeepAwake();
        registerReceivers();
        loadApps();

        pager.setCurrent(0, false);
        pager.setScaleX(1f);
        pager.setScaleY(1f);
        pager.setAlpha(0f);
        updateBars();
        if (clockView != null) clockView.playIntro();
    }

    private void applyWallpaper() {
        boolean on = prefs.wallpaper();
        Ui.WALLPAPER = on;
        try {
            if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(on ? Color.TRANSPARENT : Color.BLACK));
        } catch (Throwable ignored) {
        }
        if (root != null) root.setBackgroundColor(on ? Color.TRANSPARENT : 0xFF05070C);
        if (pager != null) pager.setBackgroundColor(on ? Color.TRANSPARENT : 0xFF05070C);
        if (pages != null) for (DesktopView v : pages) v.invalidate();
        if (clockView != null) clockView.invalidate();
        if (dock != null) dock.invalidate();
    }

    public void setWallpaperEnabled(boolean on) {
        prefs.setWallpaper(on);
        applyWallpaper();
        toast(on ? "已同步系统壁纸" : "已关闭系统壁纸");
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.WALLPAPER ? Color.TRANSPARENT : 0xFF05070C);

        pager = new Pager(this);
        pager.setListener(this);
        root.addView(pager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        clockView = new ClockView(this, prefs);
        clockView.onSwipeUp = new Runnable() {
            public void run() {
                openDrawer();
            }
        };
        clockView.onSwipeRight = new Runnable() {
            public void run() {
                hideClock();
            }
        };
        root.addView(clockView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        dock = new DockView(this, prefs);
        dock.setListener(new DockView.Listener() {
            public void onDock(int id) {
                switch (id) {
                    case DockView.B_DRAWER:
                        openDrawer();
                        break;
                    case DockView.B_ADD:
                        showAddSheet(currentDesktopPage());
                        break;
                    case DockView.B_MANAGE:
                        enterManage();
                        break;
                    case DockView.B_SETTINGS:
                        showSettings();
                        break;
                }
            }
        });
        root.addView(dock, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.iu(50), Gravity.BOTTOM));
        dock.setVisibility(View.GONE);

        manageBar = new ManageBar(this);
        manageBar.setVisibility(View.GONE);
        manageBar.setListener(new ManageBar.Listener() {
            public void onManage(int action) {
                handleManage(action);
            }
        });
        root.addView(manageBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.iu(52), Gravity.BOTTOM));

        setContentView(root);
        rebuildPages();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (overlay != null) {
            if (overlay instanceof Overlay) ((Overlay) overlay).close();
            else if (overlay instanceof SearchOverlay) ((SearchOverlay) overlay).close();
        }
        showClock();
    }

    @Override
    protected void onStart() {
        super.onStart();
        widgetCenter.start();
        for (DesktopView v : pages) v.syncWidgets();
        ui.removeCallbacks(clockTick);
        ui.post(clockTick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        widgetCenter.stop();
        ui.removeCallbacks(clockTick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (overlay != null) overlay.invalidate();
        for (DesktopView v : pages) v.invalidate();
        if (screenWasOff) {
            screenWasOff = false;
            showClock();
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        try {
            if (batteryRx != null) unregisterReceiver(batteryRx);
        } catch (Exception ignored) {
        }
        try {
            if (pkgRx != null) unregisterReceiver(pkgRx);
        } catch (Exception ignored) {
        }
        try {
            if (screenRx != null) unregisterReceiver(screenRx);
        } catch (Exception ignored) {
        }
        widgetCenter.stop();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) immersive();
    }

    private void immersive() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (movingWidget != null) {
            movingWidget = null;
            for (DesktopView pv : pages) pv.invalidate();
            toast("已取消移动");
            return;
        }
        if (overlay != null) {
            if (overlay instanceof Overlay) ((Overlay) overlay).onBack();
            else if (overlay instanceof SearchOverlay) ((SearchOverlay) overlay).onBack();
            return;
        }
        if (manage) {
            exitManage();
            return;
        }
        if (clockVisible) return;
        int cur = pager.getCurrent();
        if (cur > 0) goPage(cur - 1);
        else showClock();
    }

    private void applyKeepAwake() {
        if (prefs.keepAwake()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    public Prefs prefs() {
        return prefs;
    }

    public AppRepo repo() {
        return repo;
    }

    public Model model() {
        return model;
    }

    public WidgetCenter widgets() {
        return widgetCenter;
    }

    public boolean manageMode() {
        return manage;
    }

    public boolean repoReady() {
        return repoReady;
    }

    public boolean isSelected(Item it) {
        return selected.contains(it);
    }

    public int batteryLevel() {
        return battery;
    }

    public boolean charging() {
        return charging;
    }

    public String timeShort() {
        long minute = System.currentTimeMillis() / 60000L;
        if (minute != clockMinute) {
            clockMinute = minute;
            try {
                clockText = hmFmt.format(new Date());
            } catch (Exception e) {
                clockText = "--:--";
            }
        }
        return clockText;
    }

    public void haptic() {
        try {
            pager.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {
        }
    }

    private void rebuildPages() {
        int cur = pages.isEmpty() ? 0 : pager.getCurrent();

        pages.clear();
        pager.removeAllViews();

        for (int p = 0; p < model.pages; p++) {
            DesktopView v = new DesktopView(this, p);
            pager.addView(v, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pages.add(v);
        }

        int target = Math.min(Math.max(cur, 0), Math.max(0, model.pages - 1));
        pager.setCurrent(target, false);

        for (DesktopView v : pages) v.syncWidgets();
        updateBars();
    }

    public void refreshDesktop() {
        rebuildPages();
    }

    public void refreshClock() {
        if (clockView != null) clockView.invalidate();
    }

    @Override
    public void onPage(int index) {
        updateBars();
    }

    @Override
    public void onSwipeFromFirst() {
        showClock();
    }

    private void updateBars() {
        if (manage) {
            if (dock != null && dock.getVisibility() == View.VISIBLE) {
                dock.animate().alpha(0f).translationY(Ui.u(50)).setDuration(150)
                        .withEndAction(new Runnable() {
                            public void run() {
                                if (manage && dock != null) dock.setVisibility(View.GONE);
                            }
                        }).start();
            }
            if (manageBar != null) {
                if (manageBar.getVisibility() != View.VISIBLE) {
                    manageBar.setVisibility(View.VISIBLE);
                    manageBar.setAlpha(0f);
                    manageBar.setTranslationY(Ui.u(52));
                }
                if (manageBar.getAlpha() < 0.99f || manageBar.getTranslationY() > 0.5f) {
                    manageBar.animate().alpha(1f).translationY(0f).setDuration(200).start();
                }
            }
            return;
        }
        if (manageBar != null && manageBar.getVisibility() == View.VISIBLE
                && (manageBar.getAlpha() > 0.01f || manageBar.getTranslationY() < Ui.u(51))) {
            manageBar.animate().alpha(0f).translationY(Ui.u(52)).setDuration(150)
                    .withEndAction(new Runnable() {
                        public void run() {
                            if (!manage && manageBar != null) manageBar.setVisibility(View.GONE);
                        }
                    }).start();
        }
        if (dock == null) return;
        boolean show = !clockVisible;
        if (show) {
            if (dock.getVisibility() != View.VISIBLE) {
                dock.setVisibility(View.VISIBLE);
                dock.setAlpha(0f);
                dock.setTranslationY(Ui.u(50));
            }
            if (dock.getAlpha() < 0.99f || dock.getTranslationY() > 0.5f) {
                dock.animate().alpha(1f).translationY(0f).setDuration(220).start();
            }
        } else if (dock.getVisibility() == View.VISIBLE) {
            dock.animate().alpha(0f).translationY(Ui.u(50)).setDuration(150)
                    .withEndAction(new Runnable() {
                        public void run() {
                            if (clockVisible && dock != null) dock.setVisibility(View.GONE);
                        }
                    }).start();
        }
    }

    public void goPage(int p) {
        if (p >= 0 && p < model.pages) pager.setCurrent(p, true);
    }

    public void showClock() {
        if (clockView == null) return;
        boolean wasVisible = clockVisible;
        clockVisible = true;
        if (manage) exitManage();
        if (!wasVisible) {
            clockView.setVisibility(View.VISIBLE);
            clockView.setAlpha(0f);
            clockView.setTranslationX(-Ui.u(90));
            clockView.animate().alpha(1f).translationX(0f).setDuration(230).start();
            pager.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f)
                    .setDuration(260).start();
        }
        clockView.playIntro();
        clockView.invalidate();
        updateBars();
    }

    public void hideClock() {
        if (clockView == null || !clockVisible) return;
        clockVisible = false;
        int home = prefs.homePage();
        if (home >= 0 && home < model.pages) pager.setCurrent(home, false);
        updateBars();
        pager.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(270).start();
        clockView.animate().alpha(0f).translationX(Ui.u(150)).setDuration(230)
                .withEndAction(new Runnable() {
                    public void run() {
                        if (clockView != null) {
                            clockView.setVisibility(View.GONE);
                            clockView.setAlpha(1f);
                            clockView.setTranslationX(0f);
                        }
                    }
                }).start();
    }

    public boolean clockVisible() {
        return clockVisible;
    }

    public int currentDesktopPage() {
        int cur = pager.getCurrent();
        return cur >= 0 && cur < model.pages ? cur : 0;
    }

    public void saveModel() {
        prefs.setLayout(model.toJson());
    }

    private void loadApps() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    repo.load();
                } catch (Throwable ignored) {
                }
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        repoReady = true;
                        if (prefs.firstRun()) {
                            firstRunSetup();
                        } else {
                            cleanupModel();
                        }
                        if (!prefs.drawer()) syncAllAppsToDesktop();
                        saveModel();
                        rebuildPages();
                        if (overlay instanceof DrawerOverlay) ((DrawerOverlay) overlay).refresh();
                    }
                });
            }
        }, "app-loader").start();
    }

    private void reloadApps() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    repo.load();
                } catch (Throwable ignored) {
                }
                ui.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        repoReady = true;
                        cleanupModel();
                        if (!prefs.drawer()) syncAllAppsToDesktop();
                        saveModel();
                        rebuildPages();
                        if (overlay instanceof DrawerOverlay) ((DrawerOverlay) overlay).refresh();
                    }
                });
            }
        }, "app-reloader").start();
    }

    private void scheduleReload() {
        ui.removeCallbacks(reloadRunnable);
        ui.postDelayed(reloadRunnable, 500);
    }

    private void firstRunSetup() {
        model.cols = prefs.cols();
        model.rows = prefs.rows();
        model.pages = prefs.pages();
        model.items.clear();

        ArrayList<AppRepo.App> visible = new ArrayList<>();
        Set<String> hidden = prefs.hidden();
        for (AppRepo.App a : repo.apps) {
            if (!hidden.contains(a.key)) visible.add(a);
        }

        int ai = 0;
        for (int p = 0; p < model.pages && ai < visible.size(); p++) {
            for (int s = 0; s < model.slots() && ai < visible.size(); s++) {
                if (p == 0 && s == 12 && model.slots() > 12 && visible.size() - ai >= 4) {
                    Item folder = new Item(Item.FOLDER, "folder://" + prefs.folderSeq(), "工具");
                    folder.folderName = "工具";
                    folder.children = new ArrayList<>();
                    for (int k = 0; k < 4 && ai < visible.size(); k++) {
                        AppRepo.App a = visible.get(ai++);
                        Item child = new Item(Item.APP, a.key, a.label);
                        child.page = p;
                        child.slot = s;
                        folder.children.add(child);
                    }
                    folder.page = p;
                    folder.slot = s;
                    model.items.add(folder);
                    continue;
                }
                AppRepo.App a = visible.get(ai++);
                Item it = new Item(Item.APP, a.key, a.label);
                it.page = p;
                it.slot = s;
                model.items.add(it);
            }
        }
        model.ensureValid();
        int usedPages = 1;
        for (Item it : model.items) if (it.page + 1 > usedPages) usedPages = it.page + 1;
        model.pages = Math.max(1, Math.min(5, usedPages));
        prefs.setPages(model.pages);
        saveModel();
        prefs.firstRunDone();
    }

    private void cleanupModel() {
        Set<String> hidden = prefs.hidden();
        for (int i = model.items.size() - 1; i >= 0; i--) {
            Item it = model.items.get(i);
            if (it.type == Item.APP) {
                AppRepo.App a = repo.find(it.key);
                if (a == null || hidden.contains(it.key)) model.items.remove(i);
                else it.label = a.label;
            } else if (it.type == Item.FOLDER) {
                if (it.children == null) it.children = new ArrayList<>();
                for (int j = it.children.size() - 1; j >= 0; j--) {
                    Item c = it.children.get(j);
                    AppRepo.App a = repo.find(c.key);
                    if (a == null || hidden.contains(c.key)) it.children.remove(j);
                    else c.label = a.label;
                }
            }
        }
        model.ensureValid();
    }

    private boolean desktopHasKey(String key) {
        for (Item it : model.items) {
            if (it.type == Item.APP && key.equals(it.key)) return true;
            if (it.type == Item.FOLDER && it.children != null) {
                for (Item c : it.children) if (key.equals(c.key)) return true;
            }
        }
        return false;
    }

    private void syncAllAppsToDesktop() {
        Set<String> hidden = prefs.hidden();
        for (AppRepo.App a : repo.apps) {
            if (hidden.contains(a.key) || desktopHasKey(a.key)) continue;
            int abs = model.firstFreeAnyPage(1, 1, null);
            if (abs < 0) {
                if (model.pages < 5) {
                    model.pages++;
                    prefs.setPages(model.pages);
                    abs = model.firstFreeAnyPage(1, 1, null);
                }
            }
            if (abs < 0) return;
            Item it = new Item(Item.APP, a.key, a.label);
            it.page = abs / model.slots();
            it.slot = abs % model.slots();
            model.items.add(it);
        }
    }

    public void launchKey(String key) {
        if (key == null || key.length() == 0) return;
        ComponentName cn = ComponentName.unflattenFromString(key);
        if (cn == null) {
            toast("无法启动该应用");
            return;
        }
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setComponent(cn);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            prefs.bumpLaunch(key);
            startActivity(i);
            try {
                overridePendingTransition(R.anim.watch_enter, R.anim.watch_exit);
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            toast("应用已卸载或无法启动");
        }
    }

    public void toggleSelect(Item it) {
        if (selected.contains(it)) selected.remove(it);
        else selected.add(it);
        manageBar.setCount(selected.size());
        for (DesktopView v : pages) v.invalidate();
    }

    public void enterManage() {
        manage = true;
        selected.clear();
        manageBar.setCount(0);
        updateBars();
        for (DesktopView v : pages) v.invalidate();
        toast("批量管理：点按图标选择，长按可拖动");
    }

    public void exitManage() {
        manage = false;
        selected.clear();
        manageBar.setCount(0);
        updateBars();
        for (DesktopView v : pages) v.invalidate();
    }

    private ArrayList<Item> selectedItems() {
        ArrayList<Item> list = new ArrayList<>(selected);
        Collections.sort(list, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                if (a.page != b.page) return a.page - b.page;
                return a.slot - b.slot;
            }
        });
        return list;
    }

    private void handleManage(int action) {
        switch (action) {
            case ManageBar.M_ALL:
                selectAllOnPage();
                break;
            case ManageBar.M_FOLDER:
                makeFolderFromSelection();
                break;
            case ManageBar.M_MOVE:
                moveSelectionToNextPage();
                break;
            case ManageBar.M_MORE:
                showManageMoreSheet();
                break;
            case ManageBar.M_DONE:
                exitManage();
                break;
        }
    }

    private void selectAllOnPage() {
        int page = currentDesktopPage();
        ArrayList<Item> onPage = new ArrayList<>();
        for (Item it : model.items) {
            if (it.page == page && it.type != Item.WIDGET) onPage.add(it);
        }
        boolean all = selected.containsAll(onPage) && !onPage.isEmpty();
        selected.clear();
        if (!all) selected.addAll(onPage);
        manageBar.setCount(selected.size());
        for (DesktopView v : pages) v.invalidate();
    }

    private void makeFolderFromSelection() {
        ArrayList<Item> sel = selectedItems();
        ArrayList<Item> use = new ArrayList<>();
        for (Item it : sel) if (it.type != Item.WIDGET) use.add(it);
        if (use.isEmpty()) {
            toast("请先选择图标");
            return;
        }
        Item first = use.get(0);
        Item folder = new Item(Item.FOLDER, "folder://" + prefs.folderSeq(), "文件夹");
        folder.folderName = "文件夹";
        folder.page = first.page;
        folder.slot = first.slot;
        folder.children = new ArrayList<>();
        for (Item it : use) {
            if (it.type == Item.FOLDER && it.children != null) {
                folder.children.addAll(it.children);
            } else if (it.type == Item.APP) {
                Item c = new Item(Item.APP, it.key, repo.label(it.key));
                c.page = folder.page;
                c.slot = folder.slot;
                folder.children.add(c);
            }
        }
        model.items.removeAll(use);
        model.items.add(folder);
        saveModel();
        exitManage();
        rebuildPages();
        toast("已创建文件夹（" + folder.children.size() + " 个应用）");
    }

    private void moveSelectionToNextPage() {
        ArrayList<Item> sel = selectedItems();
        if (sel.isEmpty()) return;
        int page = currentDesktopPage();
        int target = Math.min(model.pages - 1, page + 1);
        if (target == page) {
            toast("已在最后一页");
            return;
        }
        int moved = 0;
        for (Item it : sel) {
            int slot = model.firstFree(target, it.spanX, it.spanY, it);
            if (slot < 0) break;
            it.page = target;
            it.slot = slot;
            moved++;
        }
        saveModel();
        exitManage();
        rebuildPages();
        toast("已移动 " + moved + " 个图标到第 " + (target + 1) + " 页");
    }

    private void showManageMoreSheet() {
        ArrayList<Item> sel = selectedItems();
        if (sel.isEmpty()) {
            toast("请先选择图标");
            return;
        }
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("隐藏所选", "从桌面与抽屉中隐藏", new Runnable() {
            public void run() {
                hideSelected();
            }
        }));
        opts.add(new SheetView.Opt("从桌面移除", "应用仍保留在应用抽屉", new Runnable() {
            public void run() {
                removeSelected();
            }
        }));
        opts.add(new SheetView.Opt("卸载所选", "打开系统卸载确认（一次一个）", new Runnable() {
            public void run() {
                ArrayList<Item> list = selectedItems();
                if (!list.isEmpty()) uninstallPackage(repo.pkgOf(list.get(0).key));
            }
        }));
        opts.add(new SheetView.Opt("按名称排序", "自动整理桌面", new Runnable() {
            public void run() {
                autoArrange(false);
                exitManage();
            }
        }));
        opts.add(new SheetView.Opt("按使用频率排序", "常用应用靠前", new Runnable() {
            public void run() {
                autoArrange(true);
                exitManage();
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("更多操作", opts);
    }

    private void hideSelected() {
        Set<String> hidden = prefs.hidden();
        for (Item it : selectedItems()) {
            if (it.type == Item.APP) hidden.add(it.key);
            else if (it.type == Item.FOLDER && it.children != null) {
                for (Item c : it.children) hidden.add(c.key);
            }
        }
        prefs.setHidden(hidden);
        model.items.removeAll(selected);
        saveModel();
        exitManage();
        rebuildPages();
        toast("已隐藏所选应用");
    }

    private void removeSelected() {
        model.items.removeAll(selected);
        saveModel();
        exitManage();
        rebuildPages();
        toast("已从桌面移除");
    }

    public void showOverlay(View v) {
        movingWidget = null;
        for (DesktopView pv : pages) pv.invalidate();
        if (dock != null && dock.getVisibility() == View.VISIBLE) {
            dock.animate().cancel();
            dock.animate().alpha(0f).translationY(Ui.u(50)).setDuration(150)
                    .withEndAction(new Runnable() {
                        public void run() {
                            if (dock != null) dock.setVisibility(View.GONE);
                        }
                    }).start();
        }
        if (manageBar != null && manageBar.getVisibility() == View.VISIBLE) {
            manageBar.animate().cancel();
            manageBar.animate().alpha(0f).translationY(Ui.u(30)).setDuration(150)
                    .withEndAction(new Runnable() {
                        public void run() {
                            if (manageBar != null) manageBar.setVisibility(View.GONE);
                        }
                    }).start();
        }
        if (overlay != null) {
            try {
                root.removeView(overlay);
            } catch (Exception ignored) {
            }
            overlay = null;
        }
        overlay = v;
        root.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.invalidate();
        if (v instanceof Overlay) ((Overlay) v).open();
        else if (v instanceof SearchOverlay) ((SearchOverlay) v).open();
    }

    public void removeOverlay(View v) {
        if (overlay == v) overlay = null;
        try {
            root.removeView(v);
        } catch (Exception ignored) {
        }
        root.invalidate();
        updateBars();
    }

    private void showSheet(String title, ArrayList<SheetView.Opt> opts) {
        showOverlay(new SheetView(this, title, opts));
    }

    public void openDrawer() {
        movingWidget = null;
        if (!prefs.drawer()) {
            toast("应用抽屉已关闭，可在设置中开启");
            return;
        }
        if (manage) exitManage();
        showOverlay(new DrawerOverlay(this));
    }

    public void openSearch() {
        showOverlay(new SearchOverlay(this));
    }

    public void showAddSheet(int page) {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("添加应用快捷方式", null, new Runnable() {
            public void run() {
                showOverlay(new DrawerOverlay(LauncherActivity.this, page));
            }
        }));
        opts.add(new SheetView.Opt("添加内置小组件", "时钟、日期、电量、搜索，免绑定", new Runnable() {
            public void run() {
                showBuiltinWidgetSheet(page);
            }
        }));
        opts.add(new SheetView.Opt("添加系统小组件", "使用系统提供的 AppWidget", new Runnable() {
            public void run() {
                showOverlay(new WidgetPickerOverlay(LauncherActivity.this));
            }
        }));
        opts.add(new SheetView.Opt("新建文件夹", "长按应用可放入文件夹", new Runnable() {
            public void run() {
                createEmptyFolder(page);
            }
        }));
        opts.add(new SheetView.Opt("自动整理桌面", null, new Runnable() {
            public void run() {
                autoArrange(false);
            }
        }));
        opts.add(new SheetView.Opt("更换主题", null, new Runnable() {
            public void run() {
                showThemeSheet();
            }
        }));
        opts.add(new SheetView.Opt("桌面页管理", "新建、删除空白页、默认首页", new Runnable() {
            public void run() {
                showPageSheet();
            }
        }));
        opts.add(new SheetView.Opt("设置", null, new Runnable() {
            public void run() {
                showSettings();
            }
        }));
        showSheet("添加 / 桌面设置", opts);
    }

    private void showBuiltinWidgetSheet(final int page) {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("时钟 · 2 × 2", "大号时间与日期", new Runnable() {
            public void run() {
                addBuiltinWidget("clock", page, 2, 2);
            }
        }));
        opts.add(new SheetView.Opt("日期 · 2 × 1", "日期、星期", new Runnable() {
            public void run() {
                addBuiltinWidget("date", page, 2, 1);
            }
        }));
        opts.add(new SheetView.Opt("电量 · 1 × 1", "电量环与充电状态", new Runnable() {
            public void run() {
                addBuiltinWidget("battery", page, 1, 1);
            }
        }));
        opts.add(new SheetView.Opt("搜索 · 2 × 1", "点按直接搜索应用", new Runnable() {
            public void run() {
                addBuiltinWidget("search", page, 2, 1);
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("内置小组件", opts);
    }

    private void addBuiltinWidget(final String kind, final int page, final int sx, final int sy) {
        String label;
        if ("clock".equals(kind)) label = "时钟";
        else if ("date".equals(kind)) label = "日期";
        else if ("battery".equals(kind)) label = "电量";
        else label = "搜索";
        int p = (page >= 0 && page < model.pages) ? page : currentDesktopPage();
        int slot = model.firstFree(p, sx, sy, null);
        if (slot < 0) {
            int abs = model.firstFreeAnyPage(sx, sy, null);
            if (abs >= 0) {
                p = abs / model.slots();
                slot = abs % model.slots();
            }
        }
        if (slot < 0 && model.pages < 5) {
            p = model.pages;
            model.pages++;
            prefs.setPages(model.pages);
            slot = model.firstFree(p, sx, sy, null);
        }
        if (slot < 0) {
            toast("桌面空间不足");
            return;
        }
        Item it = new Item(Item.WIDGET, "builtin://" + kind, label);
        it.kind = kind;
        it.widgetId = -1;
        it.spanX = sx;
        it.spanY = sy;
        it.page = p;
        it.slot = slot;
        model.items.add(it);
        saveModel();
        rebuildPages();
        if (p >= 0 && p < model.pages) pager.setCurrent(p, false);
        updateBars();
        toast("已添加" + label + "小组件" + (p > 0 ? "（第 " + (p + 1) + " 页）" : ""));
    }

    public void beginWidgetMove(Item it) {
        movingWidget = it;
        for (DesktopView v : pages) v.invalidate();
        toast("请点按目标空白格");
    }

    public boolean widgetMoveMode() {
        return movingWidget != null;
    }

    public void placeWidgetAt(int page, float x, float y) {
        Item it = movingWidget;
        if (it == null) return;
        int col = Math.max(0, Math.min(model.cols - 1, (int) (x / (Ui.W / (float) model.cols))));
        int row = Math.max(0, Math.min(model.rows - 1,
                (int) ((y - Ui.u(22)) / Math.max(1f, (Ui.H - Ui.u(22) - Ui.u(50)) / (float) model.rows))));
        int slot = row * model.cols + col;
        if (!model.free(page, col, row, it.spanX, it.spanY, it)) {
            toast("该位置放不下，换个空位");
            return;
        }
        it.page = page;
        it.slot = slot;
        movingWidget = null;
        saveModel();
        rebuildPages();
        toast("小组件已移动");
    }

    private void showPageSheet() {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        if (model.pages < 5) {
            opts.add(new SheetView.Opt("新建桌面页", "当前 " + model.pages + " 页", new Runnable() {
                public void run() {
                    addPageAndJump();
                }
            }));
        }
        final int cur = currentDesktopPage();
        if (model.pages > 1 && cur > 0 && model.countOnPage(cur) == 0) {
            opts.add(new SheetView.Opt("删除当前空白页", "第 " + (cur + 1) + " 页", new Runnable() {
                public void run() {
                    deleteEmptyPage(cur);
                }
            }));
        }
        opts.add(new SheetView.Opt("设当前页为默认首页", "第 " + (currentDesktopPage() + 1) + " 页", new Runnable() {
            public void run() {
                prefs.setHomePage(currentDesktopPage());
                toast("已设为默认首页");
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("桌面页管理", opts);
    }

    private void deleteEmptyPage(int page) {
        if (page <= 0 || page >= model.pages || model.countOnPage(page) > 0) {
            toast("该页不为空，无法删除");
            return;
        }
        for (Item it : model.items) if (it.page > page) it.page--;
        model.pages--;
        prefs.setPages(model.pages);
        int home = prefs.homePage();
        if (home >= model.pages) prefs.setHomePage(model.pages - 1);
        saveModel();
        rebuildPages();
        pager.setCurrent(Math.max(0, Math.min(page - 1, model.pages - 1)), false);
        toast("已删除空白页");
    }

    public void showItemSheet(final Item it) {
        if (it == null) return;
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        if (it.type == Item.WIDGET) {
            opts.add(new SheetView.Opt("移动到空位", "点按桌面上的空白格放置", new Runnable() {
                public void run() {
                    beginWidgetMove(it);
                }
            }));
            opts.add(new SheetView.Opt("调整大小", it.spanX + " × " + it.spanY + " 格",
                    new Runnable() {
                        public void run() {
                            showWidgetSizeSheet(it);
                        }
                    }));
            opts.add(new SheetView.Opt("移除小组件", new Runnable() {
                public void run() {
                    removeWidget(it);
                }
            }));
            opts.add(new SheetView.Opt("小组件管理", new Runnable() {
                public void run() {
                    showWidgetManager();
                }
            }));
            opts.add(new SheetView.Opt("取消", null));
            showSheet(it.label == null ? "小组件" : it.label, opts);
            return;
        }
        if (it.type == Item.FOLDER) {
            final Item folder = it;
            opts.add(new SheetView.Opt("打开文件夹", new Runnable() {
                public void run() {
                    showFolder(folder);
                }
            }));
            opts.add(new SheetView.Opt("重命名文件夹", new Runnable() {
                public void run() {
                    showRenameSheet(folder);
                }
            }));
            opts.add(new SheetView.Opt("从桌面移除", "文件夹内应用仍保留", new Runnable() {
                public void run() {
                    model.items.remove(folder);
                    saveModel();
                    rebuildPages();
                }
            }));
            opts.add(new SheetView.Opt("取消", null));
            showSheet(folder.folderName == null ? "文件夹" : folder.folderName, opts);
            return;
        }

        opts.add(new SheetView.Opt("打开", new Runnable() {
            public void run() {
                launchKey(it.key);
            }
        }));
        opts.add(new SheetView.Opt("添加到文件夹", new Runnable() {
            public void run() {
                showAddToFolderSheet(it);
            }
        }));
        opts.add(new SheetView.Opt("应用信息", new Runnable() {
            public void run() {
                appInfo(repo.pkgOf(it.key));
            }
        }));
        opts.add(new SheetView.Opt("卸载", "打开系统卸载确认", new Runnable() {
            public void run() {
                uninstallPackage(repo.pkgOf(it.key));
            }
        }));
        opts.add(new SheetView.Opt("隐藏", "从桌面与抽屉中隐藏", new Runnable() {
            public void run() {
                Set<String> hidden = prefs.hidden();
                hidden.add(it.key);
                prefs.setHidden(hidden);
                for (Item cur : new ArrayList<>(model.items)) {
                    if (cur.type == Item.APP && it.key.equals(cur.key)) model.items.remove(cur);
                    if (cur.type == Item.FOLDER && cur.children != null) {
                        for (int j = cur.children.size() - 1; j >= 0; j--) {
                            if (it.key.equals(cur.children.get(j).key)) cur.children.remove(j);
                        }
                    }
                }
                saveModel();
                rebuildPages();
                toast("已隐藏 " + repo.label(it.key));
            }
        }));
        opts.add(new SheetView.Opt("从桌面移除", "应用仍保留在抽屉", new Runnable() {
            public void run() {
                model.items.remove(it);
                saveModel();
                rebuildPages();
            }
        }));
        showSheet(repo.label(it.key), opts);
    }

    public void showFolder(Item folder) {
        if (folder == null || folder.children == null) return;
        showOverlay(new FolderOverlay(this, folder));
    }

    public void showFolderChildSheet(final Item folder, final Item child) {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("打开", new Runnable() {
            public void run() {
                launchKey(child.key);
            }
        }));
        opts.add(new SheetView.Opt("从文件夹移出", "移出后放回桌面", new Runnable() {
            public void run() {
                folder.children.remove(child);
                int abs = model.firstFreeAnyPage(1, 1, null);
                if (abs >= 0) {
                    Item it = new Item(Item.APP, child.key, repo.label(child.key));
                    it.page = abs / model.slots();
                    it.slot = abs % model.slots();
                    model.items.add(it);
                    saveModel();
                    rebuildPages();
                    toast("已移出文件夹");
                } else {
                    folder.children.add(child);
                    toast("桌面空间不足，未能移出");
                }
            }
        }));
        opts.add(new SheetView.Opt("应用信息", new Runnable() {
            public void run() {
                appInfo(repo.pkgOf(child.key));
            }
        }));
        opts.add(new SheetView.Opt("卸载", new Runnable() {
            public void run() {
                uninstallPackage(repo.pkgOf(child.key));
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet(repo.label(child.key), opts);
    }

    public void showDrawerItemSheet(final AppRepo.App app) {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("添加到桌面", new Runnable() {
            public void run() {
                addAppToDesktop(app.key, currentDesktopPage());
            }
        }));
        opts.add(new SheetView.Opt("打开", new Runnable() {
            public void run() {
                launchKey(app.key);
            }
        }));
        opts.add(new SheetView.Opt("应用信息", new Runnable() {
            public void run() {
                appInfo(app.pkg);
            }
        }));
        opts.add(new SheetView.Opt("卸载", new Runnable() {
            public void run() {
                uninstallPackage(app.pkg);
            }
        }));
        opts.add(new SheetView.Opt("隐藏", "不在抽屉中显示", new Runnable() {
            public void run() {
                Set<String> hidden = prefs.hidden();
                hidden.add(app.key);
                prefs.setHidden(hidden);
                toast("已隐藏 " + app.label);
                if (overlay instanceof DrawerOverlay) ((DrawerOverlay) overlay).refresh();
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet(app.label, opts);
    }

    private void showAddToFolderSheet(final Item app) {
        ArrayList<Item> folders = new ArrayList<>();
        for (Item it : model.items) if (it.type == Item.FOLDER) folders.add(it);
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        for (final Item folder : folders) {
            String name = folder.folderName == null ? "文件夹" : folder.folderName;
            opts.add(new SheetView.Opt("放入「" + name + "」", new Runnable() {
                public void run() {
                    moveIntoFolder(app, folder);
                }
            }));
        }
        opts.add(new SheetView.Opt("新建文件夹并放入", new Runnable() {
            public void run() {
                if (app.type != Item.APP) return;
                model.items.remove(app);
                Item folder = new Item(Item.FOLDER, "folder://" + prefs.folderSeq(), "文件夹");
                folder.folderName = "文件夹";
                folder.page = app.page;
                folder.slot = app.slot;
                folder.children = new ArrayList<>();
                Item child = new Item(Item.APP, app.key, repo.label(app.key));
                child.page = app.page;
                child.slot = app.slot;
                folder.children.add(child);
                model.items.add(folder);
                saveModel();
                rebuildPages();
                toast("已新建文件夹并放入");
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("添加到文件夹", opts);
    }

    private void moveIntoFolder(Item app, Item folder) {
        if (app == null || folder == null) return;
        if (app.type != Item.APP) return;
        model.items.remove(app);
        if (folder.children == null) folder.children = new ArrayList<>();
        Item child = new Item(Item.APP, app.key, repo.label(app.key));
        child.page = folder.page;
        child.slot = folder.slot;
        folder.children.add(child);
        saveModel();
        rebuildPages();
        toast("已放入「" + (folder.folderName == null ? "文件夹" : folder.folderName) + "」");
    }

    private void createEmptyFolder(int page) {
        int slot = model.firstFree(page, 1, 1, null);
        if (slot < 0) {
            toast("本页空间不足");
            return;
        }
        Item folder = new Item(Item.FOLDER, "folder://" + prefs.folderSeq(), "文件夹");
        folder.folderName = "文件夹";
        folder.children = new ArrayList<>();
        folder.page = page;
        folder.slot = slot;
        model.items.add(folder);
        saveModel();
        rebuildPages();
        toast("已新建文件夹，长按应用可放入");
    }

    private void showRenameSheet(final Item folder) {
        String[] names = {"工具", "常用", "社交", "游戏", "工作"};
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        for (final String name : names) {
            opts.add(new SheetView.Opt(name, new Runnable() {
                public void run() {
                    folder.folderName = name;
                    saveModel();
                    rebuildPages();
                    toast("已重命名为「" + name + "」");
                }
            }));
        }
        opts.add(new SheetView.Opt("取消", null));
        showSheet("重命名文件夹", opts);
    }

    private void showThemeSheet() {
        final String[] names = {"极夜蓝", "石墨灰", "幻夜紫", "幽绿", "落日橙"};
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            opts.add(new SheetView.Opt(names[i], i == prefs.theme() ? "当前主题" : null, new Runnable() {
                public void run() {
                    applyTheme(idx);
                }
            }));
        }
        opts.add(new SheetView.Opt("取消", null));
        showSheet("主题配色", opts);
    }

    public void applyTheme(int t) {
        prefs.setTheme(t);
        Ui.setTheme(t);
        rebuildPages();
        if (overlay != null) overlay.invalidate();
        refreshClock();
        toast("已切换主题");
    }

    public void showSettings() {
        showOverlay(new SettingsOverlay(this));
    }

    public void setDrawerEnabled(boolean on) {
        prefs.setDrawer(on);
        if (!on) syncAllAppsToDesktop();
        saveModel();
        prefs.setPages(model.pages);
        rebuildPages();
        toast(on ? "应用抽屉已开启" : "应用抽屉已关闭，全部应用显示在桌面");
    }

    public void cycleGrid() {
        int c = prefs.cols();
        int r = prefs.rows();
        if (c == 4 && r == 4) {
            c = 4;
            r = 5;
        } else if (c == 4 && r == 5) {
            c = 3;
            r = 4;
        } else if (c == 3 && r == 4) {
            c = 3;
            r = 3;
        } else {
            c = 4;
            r = 4;
        }
        model.cols = c;
        model.rows = r;
        model.ensureValid();
        prefs.setGrid(c, r);
        saveModel();
        rebuildPages();
        toast("网格 " + c + " × " + r);
    }

    public void addPageAndJump() {
        int old = model.pages;
        changePages(1);
        if (model.pages > old) goPage(model.pages - 1);
    }

    public void changePages(int delta) {
        int n = Math.max(1, Math.min(5, model.pages + delta));
        if (n == model.pages) return;
        if (n < model.pages) {
            ArrayList<Item> drop = new ArrayList<>();
            for (Item it : model.items) {
                if (it.page >= n) {
                    int abs = model.firstFreeAnyPage(it.spanX, it.spanY, it);
                    if (abs >= 0 && abs / model.slots() < n) {
                        it.page = abs / model.slots();
                        it.slot = abs % model.slots();
                    } else {
                        drop.add(it);
                    }
                }
            }
            model.items.removeAll(drop);
        }
        model.pages = n;
        prefs.setPages(n);
        model.ensureValid();
        saveModel();
        rebuildPages();
        toast("桌面页数：" + n);
    }

    public void autoArrange() {
        autoArrange(false);
    }

    private void autoArrange(final boolean byUsage) {
        ArrayList<Item> mobile = new ArrayList<>();
        for (Item it : model.items) if (it.type != Item.WIDGET) mobile.add(it);
        model.items.removeAll(mobile);
        Collections.sort(mobile, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                if (byUsage) {
                    long la = prefs.launches(a.type == Item.APP ? a.key : "");
                    long lb = prefs.launches(b.type == Item.APP ? b.key : "");
                    if (la != lb) return la > lb ? -1 : 1;
                }
                return nameOf(a).compareToIgnoreCase(nameOf(b));
            }
        });
        for (Item it : mobile) {
            int abs = model.firstFreeAnyPage(1, 1, null);
            if (abs < 0) {
                if (model.pages < 5) {
                    model.pages++;
                    prefs.setPages(model.pages);
                    abs = model.firstFreeAnyPage(1, 1, null);
                }
            }
            if (abs < 0) break;
            it.page = abs / model.slots();
            it.slot = abs % model.slots();
            model.items.add(it);
        }
        saveModel();
        rebuildPages();
        toast(byUsage ? "已按使用频率整理" : "已按名称整理");
    }

    private String nameOf(Item it) {
        if (it.type == Item.FOLDER) return it.folderName == null ? "文件夹" : it.folderName;
        return repo.label(it.key);
    }

    public void resetLayout() {
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        opts.add(new SheetView.Opt("确认重置", "将清空当前布局并恢复默认", new Runnable() {
            public void run() {
                performReset();
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("重置桌面布局", opts);
    }

    private void performReset() {
        model.pages = 2;
        model.cols = 4;
        model.rows = 4;
        prefs.setPages(2);
        prefs.setGrid(4, 4);
        model.items.clear();
        firstRunSetup();
        rebuildPages();
        toast("桌面布局已重置");
    }

    public void setKeepAwake(boolean on) {
        prefs.setKeepAwake(on);
        applyKeepAwake();
        toast(on ? "屏幕常亮已开启" : "屏幕常亮已关闭");
    }

    public void openHomeSettings() {
        try {
            startActivity(new Intent("android.settings.HOME_SETTINGS"));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable t2) {
                toast("无法打开系统设置");
            }
        }
    }

    public void showHelp() {
        ArrayList<String> lines = new ArrayList<>();
        lines.add("表盘右划：进入桌面首页");
        lines.add("桌面首页右划：回到表盘");
        lines.add("桌面左划：翻到下一页");
        lines.add("上划表盘：打开应用抽屉");
        lines.add("长按图标：功能菜单 / 拖动排序");
        lines.add("长按空白：添加应用、小组件、文件夹");
        lines.add("批量管理：点选后可隐藏、卸载、建夹");
        lines.add("点页面圆点：快速跳到指定页");
        showOverlay(new InfoOverlay(this, "手势与使用说明", lines));
    }

    public ArrayList<Item> widgetItems() {
        ArrayList<Item> list = new ArrayList<>();
        for (Item it : model.items) if (it.type == Item.WIDGET) list.add(it);
        return list;
    }

    public void showWidgetManager() {
        ArrayList<Item> ws = widgetItems();
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        int max = Math.min(4, ws.size());
        for (int i = 0; i < max; i++) {
            final Item it = ws.get(i);
            opts.add(new SheetView.Opt("移除 · " + (it.label == null ? "小组件" : it.label), new Runnable() {
                public void run() {
                    removeWidget(it);
                }
            }));
        }
        if (ws.size() > max) {
            opts.add(new SheetView.Opt("还有 " + (ws.size() - max) + " 个小组件", "请再次进入本页分批移除", null));
        }
        opts.add(new SheetView.Opt("添加小组件", new Runnable() {
            public void run() {
                showOverlay(new WidgetPickerOverlay(LauncherActivity.this));
            }
        }));
        opts.add(new SheetView.Opt("取消", null));
        showSheet("小组件管理", opts);
    }

    private void showWidgetSizeSheet(final Item it) {
        int col = it.slot % model.cols;
        int row = it.slot / model.cols;
        int[][] sizes = {{1, 1}, {2, 1}, {1, 2}, {2, 2}, {3, 2}, {2, 3},
                {3, 3}, {4, 3}, {3, 4}, {4, 4}};
        ArrayList<SheetView.Opt> opts = new ArrayList<>();
        for (int[] sz : sizes) {
            if (sz[0] == it.spanX && sz[1] == it.spanY) continue;
            if (sz[0] > model.cols || sz[1] > model.rows) continue;
            if (!model.free(it.page, col, row, sz[0], sz[1], it)) continue;
            final int sx = sz[0];
            final int sy = sz[1];
            opts.add(new SheetView.Opt(sx + " × " + sy + " 格", "占用 " + (sx * sy) + " 个格位",
                    new Runnable() {
                        public void run() {
                            resizeWidget(it, sx, sy);
                        }
                    }));
        }
        if (opts.isEmpty()) {
            toast("当前位置放不下其他尺寸，可先移动图标");
            return;
        }
        opts.add(new SheetView.Opt("取消", null));
        showSheet("调整大小 · " + (it.label == null ? "小组件" : it.label), opts);
    }

    private void resizeWidget(final Item it, int sx, int sy) {
        int col = it.slot % model.cols;
        int row = it.slot / model.cols;
        if (!model.free(it.page, col, row, sx, sy, it)) {
            toast("当前位置放不下该尺寸");
            return;
        }
        it.spanX = sx;
        it.spanY = sy;
        saveModel();
        for (DesktopView v : pages) v.syncWidgets();
        toast("小组件已调整为 " + sx + " × " + sy);
    }

    private void removeWidget(final Item it) {
        widgetCenter.delete(it.widgetId);
        model.items.remove(it);
        saveModel();
        rebuildPages();
        toast("已移除小组件");
    }

    public void addWidget(AppWidgetProviderInfo info) {
        int id = widgetCenter.allocate();
        if (id < 0) {
            toast("无法分配小组件，请稍后重试");
            return;
        }
        if (widgetCenter.bindExisting(id, info.provider)) {
            placeWidget(id, info);
            return;
        }
        pendingWidgetId = id;
        pendingWidgetInfo = info;
        try {
            Intent bind = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            bind.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            startActivityForResult(bind, REQ_BIND);
        } catch (Throwable t) {
            widgetCenter.delete(id);
            pendingWidgetId = -1;
            pendingWidgetInfo = null;
            toast("系统未允许绑定小组件");
        }
    }

    private void placeWidget(int id, AppWidgetProviderInfo info) {
        int[] span = widgetCenter.spans(info);
        Item it = new Item(Item.WIDGET, "widget:" + id, widgetCenter.label(info));
        it.widgetId = id;
        it.spanX = span[0];
        it.spanY = span[1];
        int page = currentDesktopPage();
        int slot = model.firstFree(page, span[0], span[1], null);
        if (slot < 0) {
            int abs = model.firstFreeAnyPage(span[0], span[1], null);
            if (abs >= 0) {
                page = abs / model.slots();
                slot = abs % model.slots();
            }
        }
        if (slot < 0 && model.pages < 5) {
            model.pages++;
            prefs.setPages(model.pages);
            page = model.pages - 1;
            slot = model.firstFree(page, span[0], span[1], null);
        }
        if (slot < 0) {
            widgetCenter.delete(id);
            toast("桌面空间不足，无法放置小组件");
            return;
        }
        it.page = page;
        it.slot = slot;
        model.items.add(it);
        saveModel();
        rebuildPages();
        toast("小组件已添加");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BIND) {
            if (resultCode == RESULT_OK && pendingWidgetId >= 0 && pendingWidgetInfo != null) {
                placeWidget(pendingWidgetId, pendingWidgetInfo);
            } else {
                if (pendingWidgetId >= 0) widgetCenter.delete(pendingWidgetId);
                toast("未绑定小组件");
            }
            pendingWidgetId = -1;
            pendingWidgetInfo = null;
        }
    }

    public void addAppToDesktop(String key, int page) {
        if (key == null) return;
        if (desktopHasKey(key)) {
            toast("该应用已在桌面");
            return;
        }
        int p = (page >= 0 && page < model.pages) ? page : 0;
        int slot = model.firstFree(p, 1, 1, null);
        if (slot < 0) {
            for (int q = p + 1; q < model.pages; q++) {
                slot = model.firstFree(q, 1, 1, null);
                if (slot >= 0) {
                    p = q;
                    break;
                }
            }
        }
        if (slot < 0 && model.pages < 5) {
            p = model.pages;
            model.pages++;
            prefs.setPages(model.pages);
            slot = model.firstFree(p, 1, 1, null);
        }
        if (slot < 0) {
            toast("桌面空间不足");
            return;
        }
        Item it = new Item(Item.APP, key, repo.label(key));
        it.page = p;
        it.slot = slot;
        model.items.add(it);
        saveModel();
        rebuildPages();
        toast("已添加到桌面");
    }

    public void uninstallPackage(String pkg) {
        if (pkg == null) return;
        try {
            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
        } catch (Throwable t) {
            toast("无法打开卸载界面");
        }
    }

    public void appInfo(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg)));
        } catch (Throwable t) {
            toast("无法打开应用信息");
        }
    }

    private void registerReceivers() {
        batteryRx = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                int lv = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                if (lv >= 0 && scale > 0) battery = Math.min(100, lv * 100 / scale);
                int st = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                        || st == android.os.BatteryManager.BATTERY_STATUS_FULL;
                for (DesktopView v : pages) v.invalidate();
                if (clockView != null) clockView.invalidate();
            }
        };
        try {
            registerReceiver(batteryRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Exception ignored) {
        }

        screenRx = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) screenWasOff = true;
            }
        };
        IntentFilter sf = new IntentFilter();
        sf.addAction(Intent.ACTION_SCREEN_OFF);
        sf.addAction(Intent.ACTION_SCREEN_ON);
        try {
            registerReceiver(screenRx, sf);
        } catch (Exception ignored) {
        }

        pkgRx = new BroadcastReceiver() {
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (Intent.ACTION_PACKAGE_REMOVED.equals(action)
                        && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                    return;
                }
                scheduleReload();
            }
        };
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        try {
            registerReceiver(pkgRx, pf);
        } catch (Exception ignored) {
        }
    }

    public void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }
}
