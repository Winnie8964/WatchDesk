package com.wl.watchdesk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** 桌面布局模型（每页 cols*rows 个格位，小组件可占多格）。 */
public class Model {

    public final ArrayList<Item> items = new ArrayList<>();
    public int cols = 4;
    public int rows = 4;
    public int pages = 2;

    public int slots() {
        return cols * rows;
    }

    public Item at(int page, int slot) {
        for (Item it : items) {
            if (it.page == page && it.slot == slot) return it;
        }
        return null;
    }

    public boolean free(int page, int col, int row, int sx, int sy, Item ignore) {
        if (col < 0 || row < 0 || col + sx > cols || row + sy > rows) return false;
        for (Item it : items) {
            if (it == ignore || it.page != page) continue;
            int c = it.slot % cols;
            int r = it.slot / cols;
            if (col < c + it.spanX && col + sx > c && row < r + it.spanY && row + sy > r) {
                return false;
            }
        }
        return true;
    }

    public int firstFree(int page, int sx, int sy, Item ignore) {
        if (page < 0) return -1;
        for (int r = 0; r <= rows - sy; r++) {
            for (int c = 0; c <= cols - sx; c++) {
                if (free(page, c, r, sx, sy, ignore)) return r * cols + c;
            }
        }
        return -1;
    }

    public int firstFreeAnyPage(int sx, int sy, Item ignore) {
        for (int p = 0; p < pages; p++) {
            int s = firstFree(p, sx, sy, ignore);
            if (s >= 0) return p * slots() + s;
        }
        return -1;
    }

    public int pageOfSlot(int absolute) {
        return absolute / slots();
    }

    public int slotOfAbsolute(int absolute) {
        return absolute % slots();
    }

    public void remove(Item it) {
        items.remove(it);
    }

    public int countOnPage(int page) {
        int n = 0;
        for (Item it : items) if (it.page == page) n++;
        return n;
    }

    /** 清空重叠：把越界/冲突的元素挪到空位。 */
    public void ensureValid() {
        for (int i = items.size() - 1; i >= 0; i--) {
            Item it = items.get(i);
            it.spanX = Math.max(1, Math.min(it.spanX, cols));
            it.spanY = Math.max(1, Math.min(it.spanY, rows));
            if (it.page < 0) it.page = 0;
            if (it.page >= pages) it.page = Math.max(0, pages - 1);
            int col = it.slot % cols;
            int row = it.slot / cols;
            if (col + it.spanX > cols || row + it.spanY > rows) it.slot = -1;
        }
        ArrayList<Item> sorted = new ArrayList<>(items);
        items.clear();
        for (Item it : sorted) {
            int col = it.slot % cols;
            int row = it.slot / cols;
            int s = free(it.page, col, row, it.spanX, it.spanY, null) ? it.slot : -1;
            if (s < 0) {
                int abs = firstFreeAnyPage(it.spanX, it.spanY, null);
                if (abs >= 0) {
                    it.page = abs / slots();
                    s = abs % slots();
                } else {
                    continue;
                }
            }
            it.slot = s;
            items.add(it);
        }
    }

    public String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("cols", cols);
            root.put("rows", rows);
            root.put("pages", pages);
            JSONArray arr = new JSONArray();
            for (Item it : items) arr.put(obj(it));
            root.put("items", arr);
            return root.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private JSONObject obj(Item it) throws Exception {
        JSONObject o = new JSONObject();
        o.put("t", it.type);
        o.put("k", it.key);
        o.put("l", it.label);
        o.put("p", it.page);
        o.put("s", it.slot);
        o.put("sx", it.spanX);
        o.put("sy", it.spanY);
        if (it.type == Item.WIDGET) {
            o.put("wid", it.widgetId);
            if (it.kind != null) o.put("kind", it.kind);
        }
        if (it.type == Item.FOLDER) {
            o.put("fn", it.folderName == null ? "文件夹" : it.folderName);
            JSONArray ca = new JSONArray();
            if (it.children != null) for (Item c : it.children) ca.put(obj(c));
            o.put("c", ca);
        }
        return o;
    }

    public boolean fromJson(String json) {
        if (json == null || json.length() == 0) return false;
        try {
            JSONObject root = new JSONObject(json);
            cols = root.optInt("cols", 4);
            rows = root.optInt("rows", 4);
            pages = root.optInt("pages", 2);
            cols = Math.max(2, Math.min(6, cols));
            rows = Math.max(2, Math.min(6, rows));
            pages = Math.max(1, Math.min(6, pages));
            items.clear();
            JSONArray arr = root.optJSONArray("items");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    Item it = read(arr.optJSONObject(i));
                    if (it != null) items.add(it);
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Item read(JSONObject o) {
        if (o == null) return null;
        try {
            Item it = new Item();
            it.type = o.optInt("t", 0);
            it.key = o.optString("k", "");
            it.label = o.optString("l", it.key);
            it.page = o.optInt("p", 0);
            it.slot = o.optInt("s", 0);
            it.spanX = Math.max(1, o.optInt("sx", 1));
            it.spanY = Math.max(1, o.optInt("sy", 1));
            it.widgetId = o.optInt("wid", -1);
            it.kind = o.has("kind") ? o.optString("kind", null) : null;
            if (it.type == Item.FOLDER) {
                it.folderName = o.optString("fn", "文件夹");
                it.children = new ArrayList<>();
                JSONArray ca = o.optJSONArray("c");
                if (ca != null) {
                    for (int i = 0; i < ca.length(); i++) {
                        Item c = read(ca.optJSONObject(i));
                        if (c != null) {
                            c.page = it.page;
                            c.slot = it.slot;
                            it.children.add(c);
                        }
                    }
                }
                if (it.children.isEmpty()) {
                    it.children = new ArrayList<>();
                }
            }
            return it;
        } catch (Exception e) {
            return null;
        }
    }
}
