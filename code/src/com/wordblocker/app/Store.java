package com.wordblocker.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Keeps the blocks on the phone, so they survive a restart. */
final class Store {
    private final Context context;
    private final SharedPreferences blocks; // word, app or website -> end time
    private final SharedPreferences details; // start time and Strict for each word
    private final SharedPreferences clock;
    private final SharedPreferences browsers; // browser -> name of its address bar, or ""

    Store(Context context) {
        this.context = context;
        blocks = context.getSharedPreferences("blocks", Context.MODE_PRIVATE);
        details = context.getSharedPreferences("details", Context.MODE_PRIVATE);
        clock = context.getSharedPreferences("clock", Context.MODE_PRIVATE);
        browsers = context.getSharedPreferences("browsers", Context.MODE_PRIVATE);
    }

    private Map<String, Rules.Block> all() {
        Map<String, Rules.Block> result = new TreeMap<>();
        for (Map.Entry<String, ?> e : blocks.getAll().entrySet()) {
            long until = (Long) e.getValue();
            result.put(e.getKey(), new Rules.Block(details.getLong("from:" + e.getKey(), until - 60000),
                    until, details.getBoolean("strict:" + e.getKey(), false)));
        }
        return result;
    }

    private int startCount() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    synchronized long now() {
        long wall = System.currentTimeMillis();
        // Without blocks there is nothing to protect: just use the phone's clock.
        if (blocks.getAll().isEmpty()) return wall;
        long counter = SystemClock.elapsedRealtime();
        int start = startCount();
        boolean sameStart = clock.getInt("start", -1) == start;
        long now = Rules.safeNow(wall, counter, sameStart,
                clock.getLong("now", wall), clock.getLong("counter", counter), clock.getLong("offset", 0));
        // Saving every 5 seconds is enough to continue after a restart.
        if (!sameStart || now - clock.getLong("now", 0) > 5000) save(now, wall, counter, start);
        return now;
    }

    private void save(long now, long wall, long counter, int start) {
        clock.edit().putLong("now", now).putLong("counter", counter)
                .putLong("offset", now - wall).putInt("start", start).commit();
    }

    /** The blocks that are still running. Finished ones are deleted. */
    synchronized Map<String, Rules.Block> active() {
        Map<String, Rules.Block> all = all();
        if (all.isEmpty()) return all;
        Map<String, Rules.Block> left = Rules.running(all, now());
        if (left.size() != all.size()) write(left);
        return left;
    }

    /** Adds all or, if one is refused, none. With "save" off it only looks for an error. */
    synchronized String add(Rules.Kind kind, List<String> items, boolean strict, long until, boolean save) {
        Map<String, Rules.Block> left = active();
        long now = now();
        for (String item : items) {
            String error = Rules.add(left, kind, item, strict, until, now);
            if (error != null) return error;
        }
        if (!save) return null;
        save(now, System.currentTimeMillis(), SystemClock.elapsedRealtime(), startCount());
        write(left);
        return null;
    }

    private void write(Map<String, Rules.Block> map) {
        SharedPreferences.Editor ends = blocks.edit().clear();
        SharedPreferences.Editor more = details.edit().clear();
        for (Map.Entry<String, Rules.Block> b : map.entrySet()) {
            ends.putLong(b.getKey(), b.getValue().until);
            more.putLong("from:" + b.getKey(), b.getValue().from);
            more.putBoolean("strict:" + b.getKey(), b.getValue().strict);
        }
        more.commit();
        ends.commit();
    }

    /** Android can't tell us if Autostart is on, so we only remember that its page was opened. */
    boolean autostartOpened() {
        return clock.getBoolean("autostart", false);
    }

    void rememberAutostart() {
        clock.edit().putBoolean("autostart", true).apply();
    }

    /** null = we have never been able to read this browser. */
    String addressBar(String browser) {
        return browsers.getString(browser, null);
    }

    void rememberBrowser(String browser, String bar) {
        if (!bar.equals(addressBar(browser))) browsers.edit().putString(browser, bar).apply();
    }
}
