package com.wl.watchdesk;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;

/** 已安装可启动应用清单与图标缓存。 */
public class AppRepo {

    public static class App {
        public String key;
        public String label;
        public String pkg;
        public Bitmap icon;
    }

    public volatile ArrayList<App> apps = new ArrayList<>();
    public volatile HashMap<String, App> map = new HashMap<>();
    private final Context ctx;
    public int iconSize = 40;

    public AppRepo(Context c) {
        ctx = c.getApplicationContext();
        iconSize = Ui.iu(40);
    }

    public void load() {
        ArrayList<App> list = new ArrayList<>();
        HashMap<String, App> m = new HashMap<>();
        PackageManager pm = ctx.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ArrayList<ResolveInfo> ris = new ArrayList<>();
        try {
            ris.addAll(pm.queryIntentActivities(main, 0));
        } catch (Exception ignored) {
        }
        HashSet<String> seen = new HashSet<>();
        for (ResolveInfo ri : ris) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null) continue;
            if (ctx.getPackageName().equals(ai.packageName)) continue;
            String key = new ComponentName(ai.packageName, ai.name).flattenToString();
            if (!seen.add(key)) continue;
            App a = new App();
            a.key = key;
            a.pkg = ai.packageName;
            try {
                CharSequence label = ai.loadLabel(pm);
                a.label = label == null ? ai.name : label.toString().trim();
            } catch (Exception e) {
                a.label = ai.name;
            }
            if (a.label.length() == 0) a.label = ai.packageName;
            try {
                Drawable d = ri.loadIcon(pm);
                if (d != null) {
                    int px = Math.max(24, iconSize);
                    Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(bmp);
                    d.setBounds(0, 0, px, px);
                    d.draw(cv);
                    a.icon = bmp;
                }
            } catch (Throwable ignored) {
            }
            list.add(a);
            m.put(key, a);
        }
        Collections.sort(list, new Comparator<App>() {
            public int compare(App a, App b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        apps = list;
        map = m;
    }

    public App find(String key) {
        return map.get(key);
    }

    public Bitmap icon(String key) {
        App a = map.get(key);
        return a == null ? null : a.icon;
    }

    public String label(String key) {
        App a = map.get(key);
        return a == null ? key : a.label;
    }

    public String pkgOf(String key) {
        App a = map.get(key);
        if (a != null) return a.pkg;
        ComponentName cn = ComponentName.unflattenFromString(key);
        return cn == null ? key : cn.getPackageName();
    }
}
