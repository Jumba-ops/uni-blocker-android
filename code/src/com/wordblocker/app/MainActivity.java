package com.wordblocker.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The app's only screen: setup, new block and the list of blocks. */
public class MainActivity extends Activity {
    private static final int[] QUICK = {60, 24 * 60, 7 * 24 * 60}; // minutes
    private static final String[] QUICK_NAMES = {"1 hour", "1 day", "1 week"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Map<String, TextView> leftTexts = new HashMap<>();
    private final TextView[] quick = new TextView[QUICK.length];
    private Store store;
    private int minutes = QUICK[0]; // 0 = a date was picked instead
    private long picked;
    private boolean strict;
    private Rules.Kind kind = Rules.Kind.WORD;
    private final Map<String, String> chosen = new TreeMap<>(); // Ticked apps: id -> name
    private boolean loading;
    private State shown;

    private LinearLayout setup;
    private TextView status;
    private Ui.Lock lock;
    private TextView words;
    private TextView apps;
    private TextView sites;
    private EditText word;
    private TextView choose;
    private View strictPart;
    private View strictLabel;
    private TextView date;
    private TextView normal;
    private TextView strictly;
    private TextView hint;
    private TextView go;
    private TextView message;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        page.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, getString(R.string.app_name), 22, R.color.text, true),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        status = Ui.text(this, "", 14, R.color.main, true);
        status.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        top.addView(status);
        page.addView(top);

        setup = new LinearLayout(this);
        setup.setOrientation(LinearLayout.VERTICAL);
        page.addView(setup, Ui.wide(this, 8));

        lock = new Ui.Lock(this);
        LinearLayout.LayoutParams size = Ui.wide(this, 12);
        size.height = Ui.dp(this, 64);
        page.addView(lock, size);

        words = Ui.button(this, "Words", false, v -> setKind(Rules.Kind.WORD));
        apps = Ui.button(this, "Apps", false, v -> setKind(Rules.Kind.APP));
        sites = Ui.button(this, "Websites", false, v -> setKind(Rules.Kind.SITE));
        page.addView(Ui.row(this, words, apps, sites), Ui.wide(this, 12));
        word = Ui.field(this, "");
        page.addView(word, Ui.wide(this, 12));
        choose = Ui.button(this, "", false, v -> chooseApps());
        page.addView(choose, Ui.wide(this, 12));
        hint = Ui.text(this, "", 14, R.color.soft, false);
        page.addView(hint, Ui.wide(this, 6));

        page.addView(Ui.text(this, "Block for", 14, R.color.soft, false), Ui.wide(this, 16));
        for (int i = 0; i < QUICK.length; i++) {
            int m = QUICK[i];
            quick[i] = Ui.button(this, QUICK_NAMES[i], false, v -> {
                minutes = m;
                choices();
            });
        }
        page.addView(Ui.row(this, quick), Ui.wide(this, 6));
        date = Ui.button(this, "", false, v -> pickDate());
        page.addView(date, Ui.wide(this, 8));

        strictLabel = Ui.text(this, "How strict", 14, R.color.soft, false);
        page.addView(strictLabel, Ui.wide(this, 16));
        normal = Ui.button(this, "Normal", false, v -> setStrict(false));
        strictly = Ui.button(this, "Strict", false, v -> setStrict(true));
        strictPart = Ui.row(this, normal, strictly);
        page.addView(strictPart, Ui.wide(this, 6));

        go = Ui.button(this, "Lock", true, v -> confirm());
        page.addView(go, Ui.wide(this, 20));
        message = Ui.text(this, "", 15, R.color.bad, false);
        page.addView(message, Ui.wide(this, 8));

        page.addView(Ui.text(this, "Active blocks", 14, R.color.soft, false), Ui.wide(this, 12));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list, Ui.wide(this, 0));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        setKind(kind);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(Set.of());
        tick();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private String when(long time) {
        Date d = new Date(time);
        return DateFormat.getMediumDateFormat(this).format(d) + ", " + DateFormat.getTimeFormat(this).format(d);
    }

    private enum State { ON, OFF, WAITING, STOPPED }

    /** The switch in Settings stays on when the phone has stopped us. So also check that we really run. */
    private State state() {
        if (!switchedOn()) return State.OFF;
        if (BlockService.running) return State.ON;
        // Right after the app starts, Android needs a moment to connect the service.
        return SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < 4000 ? State.WAITING : State.STOPPED;
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private boolean switchedOn() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName ours = new ComponentName(this, BlockService.class);
        for (String name : on.split(":")) {
            if (ours.equals(ComponentName.unflattenFromString(name))) return true;
        }
        return false;
    }

    private void choices() {
        for (int i = 0; i < QUICK.length; i++) Ui.pick(quick[i], minutes == QUICK[i]);
        Ui.pick(date, minutes == 0);
        date.setText(minutes == 0 ? when(picked) : "Pick a date and time");
        Ui.pick(normal, !strict);
        Ui.pick(strictly, strict);
        boolean isWord = kind == Rules.Kind.WORD, isApp = kind == Rules.Kind.APP;
        Ui.pick(words, isWord);
        Ui.pick(apps, isApp);
        Ui.pick(sites, kind == Rules.Kind.SITE);
        word.setVisibility(isApp ? View.GONE : View.VISIBLE);
        choose.setVisibility(isApp ? View.VISIBLE : View.GONE);
        strictLabel.setVisibility(isWord ? View.VISIBLE : View.GONE);
        strictPart.setVisibility(isWord ? View.VISIBLE : View.GONE);
        choose.setText(loading ? "Loading…" : chosen.isEmpty() ? "Choose apps" : String.join(", ", chosen.values()));
        hint.setText(isApp ? "Covers the app when you open it. Phone and Settings can't be blocked."
                : !isWord ? "Blocks the whole website in your browsers. A longer link blocks only that part."
                : strict ? "Strict: also checks the text on the page. Blocks more pages."
                : "Normal: checks the web address and the page title.");
    }

    private void setKind(Rules.Kind k) {
        if (k != kind) word.setText("");
        kind = k;
        boolean site = k == Rules.Kind.SITE;
        word.setHint(site ? "Website, such as youtube.com" : "Word to block");
        word.setInputType(site ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                : InputType.TYPE_CLASS_TEXT);
        message.setText("");
        choices();
    }

    /** Reading all names and icons takes a moment, so it runs next to the screen. */
    private void chooseApps() {
        if (loading) return;
        loading = true;
        choices();
        new Thread(() -> {
            List<Apps.App> all = Apps.all(this);
            runOnUiThread(() -> {
                loading = false;
                choices();
                if (isFinishing() || isDestroyed()) return;
                Apps.choose(this, all, chosen.keySet(), ticked -> {
                    chosen.clear();
                    for (Apps.App a : all) if (ticked.contains(a.id)) chosen.put(a.id, a.name);
                    choices();
                });
            });
        }).start();
    }

    private String title(String key) {
        String name = Rules.name(key);
        return Rules.kind(key) == Rules.Kind.APP ? Apps.name(this, name) : name;
    }

    private void setStrict(boolean on) {
        strict = on;
        choices();
    }

    /** Shows what is turned on and lists the blocks. Those in "added" slide in. */
    private void refresh(Set<String> added) {
        shown = state();
        boolean on = shown == State.ON;
        boolean good = on || shown == State.WAITING;
        Map<String, Rules.Block> blocks = store.active();
        ComponentName admin = new ComponentName(this, Admin.class);
        boolean safe = getSystemService(DevicePolicyManager.class).isAdminActive(admin);
        status.setText(on ? "On" : shown == State.OFF ? "Off" : shown == State.STOPPED ? "Stopped" : "Starting…");
        status.setTextColor(getColor(good ? R.color.main : R.color.bad));
        status.setBackground(Ui.box(this, good ? R.color.tint : R.color.card, good ? 0 : R.color.bad));

        setup.removeAllViews();
        // While we run during a block, these pages are covered, because they could also switch us off.
        if (!on || blocks.isEmpty()) {
            if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) {
                setup.addView(Ui.button(this, "Don't stop it to save battery", false, v -> open(
                        new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())))), Ui.wide(this, 8));
            }
            if (Build.MANUFACTURER.equalsIgnoreCase("Xiaomi") && !store.autostartOpened()) {
                setup.addView(Ui.button(this, "Turn on Autostart (Xiaomi)", false, v -> {
                    store.rememberAutostart();
                    open(new Intent().setClassName("com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                }), Ui.wide(this, 8));
            }
        }
        if (shown == State.STOPPED) {
            setup.addView(Ui.text(this, "Your phone stopped Uni Blocker, so nothing is blocked right now. "
                    + "Switch it off and on again in Accessibility.", 15, R.color.bad, false), Ui.wide(this, 8));
        }
        if (!good) {
            setup.addView(Ui.button(this, shown == State.STOPPED ? "Restart blocking (Accessibility)"
                            : "Turn on blocking (Accessibility)", true,
                    v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), Ui.wide(this, 8));
        }
        if (!safe) {
            setup.addView(Ui.button(this, "Turn on uninstall protection", false, v -> startActivity(
                    new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_description)))),
                    Ui.wide(this, 8));
        }

        list.removeAllViews();
        leftTexts.clear();
        if (blocks.isEmpty()) list.addView(Ui.text(this, "Nothing is blocked.", 16, R.color.text, false), Ui.wide(this, 8));
        for (Map.Entry<String, Rules.Block> b : blocks.entrySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.box(this, R.color.card, R.color.line));
            int pad = Ui.dp(this, 14);
            row.setPadding(pad, pad, pad, pad);
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(Ui.text(this, title(b.getKey()), 17, R.color.text, true));
            Rules.Kind what = Rules.kind(b.getKey());
            names.addView(Ui.text(this, (what == Rules.Kind.APP ? "App, until " : what == Rules.Kind.SITE
                    ? "Website, until " : b.getValue().strict ? "Strict, until " : "Normal, until ") + when(b.getValue().until), 13, R.color.soft, false));
            row.addView(names, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            TextView left = Ui.text(this, "", 15, R.color.text, false);
            leftTexts.put(b.getKey(), left);
            row.addView(left);
            list.addView(row, Ui.wide(this, 8));
            if (added.contains(b.getKey())) Ui.slideIn(row);
        }
        lock.set(blocks.isEmpty());
        times(blocks);
    }

    private void times(Map<String, Rules.Block> blocks) {
        long now = store.now();
        for (Map.Entry<String, Rules.Block> b : blocks.entrySet()) {
            TextView t = leftTexts.get(b.getKey());
            if (t != null) t.setText(Rules.timeLeft(b.getValue().until - now) + " left");
        }
    }

    /** Once a second, only while the app is on screen. */
    private void tick() {
        handler.removeCallbacks(tick);
        Map<String, Rules.Block> blocks = store.active();
        if (blocks.size() != leftTexts.size() || state() != shown) refresh(Set.of());
        else times(blocks);
        handler.postDelayed(tick, 1000);
    }

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, 1);
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            c.set(year, month, day);
            new TimePickerDialog(this, (clock, hour, minute) -> {
                c.set(Calendar.HOUR_OF_DAY, hour);
                c.set(Calendar.MINUTE, minute);
                c.set(Calendar.SECOND, 0);
                picked = c.getTimeInMillis();
                minutes = 0;
                choices();
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), DateFormat.is24HourFormat(this)).show();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis() + Rules.MAX_MINUTES * 60000L);
        dialog.show();
    }

    private void confirm() {
        if (state() != State.ON) {
            message.setText("Turn on blocking first, with the button at the top.");
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(word.getWindowToken(), 0);
        Rules.Kind what = kind;
        List<String> items = what == Rules.Kind.APP
                ? new ArrayList<>(chosen.keySet()) : List.of(word.getText().toString().trim());
        if (items.isEmpty()) {
            message.setText("Choose at least one app first.");
            return;
        }
        // Look for mistakes first, so you only confirm what will really be locked.
        String error = store.add(what, items, what == Rules.Kind.WORD && strict, until(), false);
        message.setText(error == null ? "" : error);
        if (error != null) return;
        String names = what == Rules.Kind.APP ? String.join(", ", chosen.values())
                : Rules.name(Rules.key(what, items.get(0)));
        new AlertDialog.Builder(this)
                .setTitle(items.size() > 1 ? "Lock " + items.size() + " apps?" : "Lock \"" + names + "\"?")
                .setMessage((items.size() > 1 ? names + "\n\n" : "") + "It unlocks on " + when(until())
                        + ". You can't undo this before then."
                        + (what == Rules.Kind.APP ? "" : " Browsers that can't be checked stay closed too."))
                .setPositiveButton("Yes, lock it", (d, which) -> lockIt(what, items))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private long until() {
        return minutes == 0 ? picked : store.now() + minutes * 60000L;
    }

    private void lockIt(Rules.Kind what, List<String> items) {
        String error = store.add(what, items, what == Rules.Kind.WORD && strict, until(), true);
        message.setText(error == null ? "" : error);
        if (error != null) return;
        word.setText("");
        chosen.clear();
        choices();
        Set<String> added = new HashSet<>();
        for (String item : items) added.add(Rules.key(what, item));
        refresh(added);
        lock.close();
        lock.announceForAccessibility("Locked");
        // The notification helps to keep us running. Blocking also works if you refuse it.
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }
}
