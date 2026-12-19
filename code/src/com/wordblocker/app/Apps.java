package com.wordblocker.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.telecom.TelecomManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Finds the apps that can be blocked and lets you tick them. */
final class Apps {
    static final class App {
        final String id;
        final String name;
        final Drawable icon;

        App(String id, String name, Drawable icon) {
            this.id = id;
            this.name = name;
            this.icon = icon;
        }
    }

    private Apps() {}

    static String name(Context c, String id) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(id, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return id; // Uninstalled in the meantime.
        }
    }

    /** Without these the phone can't be used, or a block can't be trusted. They can't be blocked. */
    private static Set<String> needed(Context c) {
        Set<String> result = new HashSet<>(BlockService.GUARDED);
        result.addAll(Arrays.asList(c.getPackageName(), "com.android.phone", "com.android.contacts",
                "com.google.android.contacts", "com.android.emergency", "com.android.systemui"));
        TelecomManager phone = c.getSystemService(TelecomManager.class);
        if (phone != null) {
            result.add(phone.getDefaultDialerPackage());
            result.add(phone.getSystemDialerPackage());
        }
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            result.add(r.activityInfo.packageName);
        }
        for (InputMethodInfo keyboard : c.getSystemService(InputMethodManager.class).getInputMethodList()) {
            result.add(keyboard.getPackageName());
        }
        return result;
    }

    /** Takes a moment: don't call it on the screen's thread. */
    static List<App> all(Context c) {
        PackageManager pm = c.getPackageManager();
        Set<String> needed = needed(c);
        Map<String, App> found = new TreeMap<>();
        Intent start = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(start, 0)) {
            String id = r.activityInfo.packageName;
            if (!needed.contains(id) && !found.containsKey(id)) {
                found.put(id, new App(id, name(c, id), r.loadIcon(pm)));
            }
        }
        List<App> result = new ArrayList<>(found.values());
        Collator order = Collator.getInstance();
        result.sort((a, b) -> order.compare(a.name, b.name));
        return result;
    }

    /** A list with a search field. "done" gets the ticked apps. */
    static void choose(Context c, List<App> apps, Set<String> ticked, Consumer<Set<String>> done) {
        Set<String> chosen = new HashSet<>(ticked);
        List<App> shown = new ArrayList<>(apps);
        BaseAdapter rows = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public App getItem(int i) {
                return shown.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View old, ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) old;
                if (row == null) {
                    row = new CheckedTextView(c);
                    row.setTextSize(16);
                    row.setTextColor(c.getColor(R.color.text));
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinHeight(Ui.dp(c, 56));
                    row.setPadding(Ui.dp(c, 20), 0, Ui.dp(c, 20), 0);
                    row.setCompoundDrawablePadding(Ui.dp(c, 14));
                    android.content.res.TypedArray look = c.obtainStyledAttributes(
                            new int[] {android.R.attr.listChoiceIndicatorMultiple});
                    row.setCheckMarkDrawable(look.getDrawable(0));
                    look.recycle();
                }
                App app = shown.get(i);
                app.icon.setBounds(0, 0, Ui.dp(c, 36), Ui.dp(c, 36));
                row.setCompoundDrawablesRelative(app.icon, null, null, null);
                row.setText(app.name);
                row.setChecked(chosen.contains(app.id));
                return row;
            }
        };
        ListView list = new ListView(c);
        list.setDivider(null);
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, view, i, id) -> {
            String app = shown.get(i).id;
            if (!chosen.remove(app)) chosen.add(app);
            rows.notifyDataSetChanged();
        });

        EditText search = Ui.field(c, "Search apps");
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int n) {}

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int n) {}

            @Override
            public void afterTextChanged(Editable s) {
                String text = s.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (App app : apps) {
                    if (app.name.toLowerCase(Locale.ROOT).contains(text)) shown.add(app);
                }
                rows.notifyDataSetChanged();
            }
        });

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams top = Ui.wide(c, 8);
        top.leftMargin = top.rightMargin = Ui.dp(c, 20);
        top.bottomMargin = Ui.dp(c, 8);
        box.addView(search, top);
        box.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        new AlertDialog.Builder(c)
                .setTitle("Choose apps")
                .setView(box)
                .setPositiveButton("Done", (d, which) -> done.accept(chosen))
                .setNegativeButton("Cancel", null)
                .show();
    }
}
