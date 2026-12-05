package com.wl.watchdesk;

import java.util.ArrayList;

/** 桌面元素：应用图标 / 文件夹 / 小组件。 */
public class Item {
    public static final int APP = 0;
    public static final int FOLDER = 1;
    public static final int WIDGET = 2;

    public int type = APP;
    public String key = "";
    public String label = "";
    public int page = 0;
    public int slot = 0;
    public int spanX = 1;
    public int spanY = 1;
    public int widgetId = -1;
    /** 内置小组件类型：clock/date/battery/search；null 表示系统 AppWidget。 */
    public String kind = null;
    public String folderName = null;
    public ArrayList<Item> children = null;

    public Item() {
    }

    public Item(int type, String key, String label) {
        this.type = type;
        this.key = key;
        this.label = label;
    }
}
