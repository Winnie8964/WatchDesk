package com.wl.watchdesk;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** 本地设置与桌面布局持久化。 */
public class Prefs {

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences("watchdesk", Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    public boolean wallpaper() {
        return sp.getBoolean("wallpaper", true);
    }

    public void setWallpaper(boolean v) {
        sp.edit().putBoolean("wallpaper", v).apply();
    }

    public boolean drawer() {
        return sp.getBoolean("drawer", true);
    }

    public void setDrawer(boolean v) {
        sp.edit().putBoolean("drawer", v).apply();
    }

    public boolean labels() {
        return sp.getBoolean("labels", true);
    }

    public void setLabels(boolean v) {
        sp.edit().putBoolean("labels", v).apply();
    }

    public boolean showSeconds() {
        return sp.getBoolean("seconds", false);
    }

    public void setShowSeconds(boolean v) {
        sp.edit().putBoolean("seconds", v).apply();
    }

    public boolean showBattery() {
        return sp.getBoolean("battery", true);
    }

    public void setShowBattery(boolean v) {
        sp.edit().putBoolean("battery", v).apply();
    }

    public boolean keepAwake() {
        return sp.getBoolean("keep", false);
    }

    public void setKeepAwake(boolean v) {
        sp.edit().putBoolean("keep", v).apply();
    }

    public int cols() {
        return sp.getInt("cols", 4);
    }

    public int rows() {
        return sp.getInt("rows", 4);
    }

    public void setGrid(int c, int r) {
        sp.edit().putInt("cols", c).putInt("rows", r).apply();
    }

    public int pages() {
        return sp.getInt("pages", 2);
    }

    public void setPages(int n) {
        sp.edit().putInt("pages", n).apply();
    }

    public int homePage() {
        return sp.getInt("home_page", 0);
    }

    public void setHomePage(int p) {
        sp.edit().putInt("home_page", Math.max(0, p)).apply();
    }

    public int theme() {
        return sp.getInt("theme", 0);
    }

    public void setTheme(int t) {
        sp.edit().putInt("theme", t).apply();
    }

    public int clockStyle() {
        return sp.getInt("clock", 0);
    }

    public void setClockStyle(int s) {
        sp.edit().putInt("clock", s).apply();
    }

    public String layout() {
        return sp.getString("layout", null);
    }

    public void setLayout(String json) {
        sp.edit().putString("layout", json).apply();
    }

    public Set<String> hidden() {
        return new HashSet<>(sp.getStringSet("hidden", new HashSet<String>()));
    }

    public void setHidden(Set<String> s) {
        sp.edit().putStringSet("hidden", new HashSet<>(s)).apply();
    }

    public boolean firstRun() {
        return sp.getBoolean("first_run", true);
    }

    public void firstRunDone() {
        sp.edit().putBoolean("first_run", false).apply();
    }

    public long launches(String key) {
        return sp.getLong("l_" + key, 0L);
    }

    public void bumpLaunch(String key) {
        sp.edit().putLong("l_" + key, launches(key) + 1).apply();
    }

    public int folderSeq() {
        int n = sp.getInt("folder_seq", 0) + 1;
        sp.edit().putInt("folder_seq", n).apply();
        return n;
    }
}
