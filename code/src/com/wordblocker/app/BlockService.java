package com.wordblocker.app;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Looks at the apps on screen and covers what is blocked. */
public class BlockService extends AccessibilityService {
    /** Address bars we know. Others are learned when a page is opened. */
    private static final Map<String, String> KNOWN_BARS = new HashMap<>();
    static {
        KNOWN_BARS.put("com.android.chrome", "com.android.chrome:id/url_bar");
    }

    /** Places where this app could be switched off or removed. */
    static final Set<String> GUARDED = new HashSet<>(Arrays.asList(
            "com.android.settings", "com.miui.securitycenter",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.miui.packageinstaller", "com.miui.global.packageinstaller",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller"));

    private static final int MAX_PARTS = 1500; // Enough for a screen, without slowing the phone.

    private enum Why { WORD, SITE, APP, BROWSER, SETTINGS }

    /** What is covered and why. */
    private static final class Hit {
        final Why why;
        final String app;
        final Rules.Block block;

        Hit(Why why, String app, Rules.Block block) {
            this.why = why;
            this.app = app;
            this.block = block;
        }
    }

    /** What we could read in a browser window. */
    private static final class Page {
        String address;
        String title;
        boolean typing;
        AccessibilityNodeInfo web;

        boolean seen() {
            return address != null || title != null;
        }
    }

    /** True while Android has us running. The switch in Settings can be on without that. */
    static volatile boolean running;

    private boolean notified;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private final Map<String, Long> unreadSince = new HashMap<>();
    private Set<String> browsers = new HashSet<>();
    private long browsersRead = -1;
    private Store store;
    private FrameLayout cover; // null when nothing is covered
    private Hit covered;
    private Ui.Ring ring;
    private TextView left;

    @Override
    protected void onServiceConnected() {
        store = new Store(this);
        running = true;
        check();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Many events come at once. One check shortly after is enough.
        if (!handler.hasCallbacks(check)) handler.postDelayed(check, 150);
    }

    /** Asks Android which apps can open any website. New browsers are found within 30 seconds. */
    private Set<String> browsers() {
        long now = SystemClock.elapsedRealtime();
        if (browsersRead < 0 || now - browsersRead > 30000) {
            browsersRead = now;
            Set<String> found = new HashSet<>(KNOWN_BARS.keySet());
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))
                    .addCategory(Intent.CATEGORY_BROWSABLE);
            for (ResolveInfo r : getPackageManager().queryIntentActivities(web, PackageManager.MATCH_ALL)) {
                found.add(r.activityInfo.packageName);
            }
            found.remove(getPackageName());
            found.remove("android");
            browsers = found;
        }
        return browsers;
    }

    private void check() {
        handler.removeCallbacks(check);
        if (store == null) return;
        Map<String, Rules.Block> blocks = store.active();
        boolean strict = false;
        boolean sites = false;
        Rules.Block longest = null; // Of all blocks.
        Rules.Block longestWeb = null; // Of the words and websites: only these matter in browsers.
        for (Map.Entry<String, Rules.Block> e : blocks.entrySet()) {
            Rules.Block b = e.getValue();
            strict |= b.strict;
            sites |= Rules.kind(e.getKey()) == Rules.Kind.SITE;
            if (longest == null || b.until > longest.until) longest = b;
            if (Rules.kind(e.getKey()) == Rules.Kind.APP) continue;
            if (longestWeb == null || b.until > longestWeb.until) longestWeb = b;
        }

        notice(longest != null);

        Hit hit = null;
        boolean keep = false;
        boolean again = false;
        for (AccessibilityWindowInfo window : getWindows()) {
            if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            // A small floating video stays on top of the home screen. Covering it would lock the whole phone.
            if (window.isInPictureInPictureMode()) continue;
            AccessibilityNodeInfo root = window.getRoot();
            if (root == null || root.getPackageName() == null) {
                again |= longest != null; // Still starting: look again in a moment.
                continue;
            }
            String app = root.getPackageName().toString();
            Rules.Block whole = blocks.get(Rules.key(Rules.Kind.APP, app));
            if (whole != null) {
                hit = new Hit(Why.APP, app, whole);
                continue;
            }

            if (GUARDED.contains(app)) {
                again |= longest != null;
                if (longest != null && canStopUs(root)) {
                    hit = new Hit(Why.SETTINGS, app, longest);
                }
                continue;
            }
            if (!browsers().contains(app)) continue;
            boolean known = KNOWN_BARS.containsKey(app) || store.addressBar(app) != null;
            if (longestWeb == null && known) continue; // Nothing blocked, nothing to learn.

            Page page = read(app, root);
            if (page.seen()) {
                known = true;
                unreadSince.remove(app);
            }
            if (longestWeb == null) continue;
            again = true;
            if (!known) {
                // Give a browser a moment to start before closing it off.
                long since = unreadSince.computeIfAbsent(app, a -> SystemClock.elapsedRealtime());
                if (SystemClock.elapsedRealtime() - since >= 1500) hit = new Hit(Why.BROWSER, app, longestWeb);
                continue;
            }
            if (page.typing) continue; // No page has been opened yet.
            String word = page.address == null ? null : Rules.inAddress(page.address, blocks);
            if (word == null) word = Rules.inText(page.title, blocks, false);
            if (word == null && strict && page.web != null) word = inPage(page.web, blocks);
            String site = word == null ? Rules.onSite(page.address, blocks) : null;
            boolean ours = covered != null && covered.app.equals(app);
            if (word != null) hit = new Hit(Why.WORD, app, blocks.get(word));
            else if (site != null) hit = new Hit(Why.SITE, app, blocks.get(site));
            // A page is open, but this browser doesn't show us its address.
            else if (sites && page.title != null && "".equals(store.addressBar(app))) {
                hit = new Hit(Why.BROWSER, app, longestWeb);
            }
            // Nothing readable for a moment, such as while loading: leave the cover on.
            else if (ours && (!page.seen() || covered.why == Why.SITE && page.address == null)) keep = true;
        }

        if (hit != null) show(hit);
        else if (!keep || longest == null) hide();
        // Android does not report every change. So keep looking while Settings or a browser is open.
        if (cover != null || again) handler.postDelayed(check, 500);
    }

    /** Shows a notification while something is blocked. That makes the phone less likely to stop us. */
    private void notice(boolean on) {
        if (on == notified) return;
        notified = on;
        if (!on) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            return;
        }
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                "running", "Blocking is on", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "running")
                .setSmallIcon(R.drawable.small_lock)
                .setContentTitle("Blocking is on")
                .setContentText("Tap to see your blocks.")
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, n);
            }
        } catch (RuntimeException e) {
            Log.w("UniBlocker", "No notification", e); // Blocking still works without it.
        }
    }

    /** Finds the address, the title and the web page in a browser window. */
    private Page read(String app, AccessibilityNodeInfo root) {
        Page page = new Page();
        String bar = KNOWN_BARS.containsKey(app) ? KNOWN_BARS.get(app) : store.addressBar(app);
        if ("".equals(bar)) bar = null; // Only the title was readable so far: keep looking for the address.
        if (bar != null) {
            for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByViewId(bar)) address(page, node);
        }
        ArrayDeque<AccessibilityNodeInfo> todo = new ArrayDeque<>();
        todo.add(root);
        for (int i = 0; i < MAX_PARTS && !todo.isEmpty() && (page.title == null || bar == null); i++) {
            AccessibilityNodeInfo node = todo.poll();
            if ("android.webkit.WebView".contentEquals(node.getClassName() == null ? "" : node.getClassName())) {
                if (page.web == null) page.web = node;
                CharSequence title = node.getText() != null ? node.getText() : node.getContentDescription();
                // Some browsers have an empty one first, with the real page inside it.
                if (page.title == null && title != null && title.length() > 0) page.title = title.toString();
            }
            String id = node.getViewIdResourceName();
            if (bar == null && id != null && id.matches("(?i).*(url|address|omnibox|omnibar|location).*")
                    && Rules.looksLikeAddress(node.getText())) {
                bar = id;
                address(page, node);
                store.rememberBrowser(app, id);
            }
            addChildren(node, todo);
        }
        // No address bar found, but the title is readable: that is enough to check it.
        if (bar == null && page.title != null) store.rememberBrowser(app, "");
        return page;
    }

    private static void address(Page page, AccessibilityNodeInfo node) {
        if (node.isFocused()) page.typing = true;
        if (node.getText() != null) page.address = node.getText().toString();
    }

    /** Strict: looks at the text that is on screen now. Scrolling starts a new check. */
    private static String inPage(AccessibilityNodeInfo web, Map<String, Rules.Block> blocks) {
        return firstText(web, text -> Rules.inText(text, blocks, true));
    }

    /**
     * Could this app be switched off or removed on this Settings page? A list that only leads to our page is fine.
     * Looks at every text itself, because Android's own text search misses the newer pages.
     */
    private boolean canStopUs(AccessibilityNodeInfo root) {
        String name = getString(R.string.app_name);
        ArrayDeque<AccessibilityNodeInfo> todo = new ArrayDeque<>();
        todo.add(root);
        for (int i = 0; i < MAX_PARTS && !todo.isEmpty(); i++) {
            AccessibilityNodeInfo node = todo.poll();
            boolean ours = has(node.getText(), name) || has(node.getContentDescription(), name);
            if (ours && !node.isEditable() && !plainRow(node)) return true;
            addChildren(node, todo);
        }
        return false;
    }

    private static boolean has(CharSequence text, String name) {
        return text != null && text.toString().contains(name);
    }

    /** Is this text in a list row that only opens another page? If unsure: no, so the page gets covered. */
    private static boolean plainRow(AccessibilityNodeInfo text) {
        boolean opens = false;
        AccessibilityNodeInfo row = text;
        for (int i = 0; i < 30; i++) {
            opens |= row.isClickable();
            AccessibilityNodeInfo parent = row.getParent();
            if (parent == null) return false; // Not in a list: a page title or a question.
            if (parent.getCollectionInfo() != null || parent.isScrollable()) return opens && !hasSwitch(row);
            row = parent;
        }
        return false;
    }

    private static boolean hasSwitch(AccessibilityNodeInfo row) {
        ArrayDeque<AccessibilityNodeInfo> todo = new ArrayDeque<>();
        todo.add(row);
        while (!todo.isEmpty()) {
            AccessibilityNodeInfo node = todo.poll();
            if (node.isCheckable()) return true;
            addChildren(node, todo);
        }
        return false;
    }

    private static void addChildren(AccessibilityNodeInfo node, ArrayDeque<AccessibilityNodeInfo> todo) {
        for (int c = 0; c < node.getChildCount(); c++) {
            AccessibilityNodeInfo child = node.getChild(c);
            if (child != null) todo.add(child);
        }
    }

    /** Goes through all texts until "look" returns something. */
    private static String firstText(AccessibilityNodeInfo root, Function<CharSequence, String> look) {
        ArrayDeque<AccessibilityNodeInfo> todo = new ArrayDeque<>();
        todo.add(root);
        for (int i = 0; i < MAX_PARTS && !todo.isEmpty(); i++) {
            AccessibilityNodeInfo node = todo.poll();
            String found = look.apply(node.getText());
            if (found == null) found = look.apply(node.getContentDescription());
            if (found != null) return found;
            addChildren(node, todo);
        }
        return null;
    }

    private void show(Hit hit) {
        if (cover != null && covered.why == hit.why && covered.app.equals(hit.app)) {
            covered = hit;
            update();
            return;
        }
        hide();
        covered = hit;
        // Takes the light or dark colours the phone uses right now.
        android.content.Context c = new android.view.ContextThemeWrapper(this, R.style.App);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle = new FrameLayout(c);
        ring = new Ui.Ring(c);
        left = Ui.text(c, "", 20, R.color.text, true);
        left.setGravity(Gravity.CENTER);
        circle.addView(ring);
        circle.addView(left);
        box.addView(circle, new LinearLayout.LayoutParams(Ui.dp(c, 152), Ui.dp(c, 152)));
        center(box, Ui.text(c, hit.why == Why.BROWSER ? "Browser closed" : "Blocked", 28, R.color.text, true), 24);
        center(box, Ui.text(c, reason(hit), 16, R.color.soft, false), 8);
        boolean page = hit.why == Why.WORD || hit.why == Why.SITE;
        if (page) {
            box.addView(Ui.button(c, "Search something else", true, v -> searchElse()), Ui.wide(c, 32));
        }
        box.addView(Ui.button(c, "Go to home screen", !page,
                v -> performGlobalAction(GLOBAL_ACTION_HOME)), Ui.wide(c, page ? 8 : 32));

        cover = new FrameLayout(c);
        cover.setBackgroundColor(c.getColor(R.color.page));
        int pad = Ui.dp(c, 28);
        cover.setPadding(pad, pad, pad, pad);
        cover.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        // The page is hidden at once. Only what is on the cover moves.
        getSystemService(WindowManager.class).addView(cover, new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.OPAQUE));
        Ui.slideIn(box);
        ring.fill(hit.block.left(store.now()));
        update();
    }

    private static void center(LinearLayout box, TextView text, int top) {
        text.setGravity(Gravity.CENTER);
        box.addView(text, Ui.wide(text.getContext(), top));
    }

    private String reason(Hit hit) {
        String until = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(hit.block.until));
        switch (hit.why) {
            case SETTINGS:
                return "You can change Uni Blocker again after " + until + ".";
            case BROWSER:
                return "Uni Blocker can't check this browser yet, so it stays closed until " + until
                        + ". To use it next time, open a website in it before you start a block.";
            case APP:
                return "You locked " + Apps.name(this, hit.app) + " until " + until + ".";
            default:
                return "You locked this until " + until + ".";
        }
    }

    private void update() {
        long now = store.now();
        left.setText(Rules.timeLeft(covered.block.until - now));
        ring.set(covered.block.left(now));
    }

    private void hide() {
        covered = null;
        if (cover == null) return;
        getSystemService(WindowManager.class).removeView(cover);
        cover = null;
    }

    /**
     * Puts the cursor in the address bar, so you can type something else.
     * Opening a new page from here does not work: Xiaomi silently refuses it.
     */
    private void searchElse() {
        String app = covered == null ? "" : covered.app;
        String bar = KNOWN_BARS.containsKey(app) ? KNOWN_BARS.get(app) : store.addressBar(app);
        for (AccessibilityWindowInfo window : getWindows()) {
            AccessibilityNodeInfo root = window.getRoot();
            if (bar == null || bar.isEmpty() || root == null || !app.contentEquals(root.getPackageName())) continue;
            List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(bar);
            for (AccessibilityNodeInfo node : found) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            }
        }
        // If that did not help, at least leave the browser.
        handler.postDelayed(() -> {
            check();
            if (cover != null) performGlobalAction(GLOBAL_ACTION_HOME);
        }, 1500);
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        running = false;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        hide();
        super.onDestroy();
    }
}
