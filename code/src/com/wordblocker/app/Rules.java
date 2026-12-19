package com.wordblocker.app;

import java.net.IDN;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** The block rules. No Android code in here, so they can be tested on a PC. */
final class Rules {
    static final int MAX_MINUTES = 184 * 24 * 60; // Six months, so a wrong date can't lock something for years.

    /** One block. Strict is only for words and also checks the text on the page. */
    static final class Block {
        final long from;
        final long until;
        final boolean strict;

        Block(long from, long until, boolean strict) {
            this.from = from;
            this.until = until;
            this.strict = strict;
        }

        /** How much of the time is left, from 1 (just started) to 0 (over). */
        float left(long now) {
            if (until <= from) return 0;
            return Math.max(0, Math.min(1, (until - now) / (float) (until - from)));
        }
    }

    private Rules() {}

    /** What a block is for. Words are always small letters, so they never look like "APP:" or "SITE:". */
    enum Kind { WORD, APP, SITE }

    static Kind kind(String key) {
        return key.startsWith("APP:") ? Kind.APP : key.startsWith("SITE:") ? Kind.SITE : Kind.WORD;
    }

    /** The word, app or website without the mark in front. */
    static String name(String key) {
        return kind(key) == Kind.WORD ? key : key.substring(key.indexOf(':') + 1);
    }

    /** The name under which a block is kept, or null if it is not a website. */
    static String key(Kind kind, String raw) {
        if (kind == Kind.APP) return "APP:" + raw;
        if (kind == Kind.WORD) return raw.trim().toLowerCase(Locale.ROOT);
        String[] site = site(raw);
        return site == null ? null : "SITE:" + site[0] + site[1];
    }

    /** Returns an error text, or null if the block was added or made stronger. */
    static String add(Map<String, Block> blocks, Kind kind, String raw, boolean strict, long until, long now) {
        String key = key(kind, raw);
        if (key == null) return "Type a website, such as youtube.com.";
        if (kind == Kind.WORD && key.length() < 2) return "Use at least 2 letters.";
        if (kind == Kind.WORD && "https://www.".contains(key)) return "That would block every website.";
        if (until <= now) return "Pick a time in the future.";
        if (until > now + MAX_MINUTES * 60000L) return "Pick a time within 6 months (184 days).";
        Block old = blocks.get(key);
        if (old != null && until < old.until) return "A block can be made longer, not shorter.";
        if (old != null && old.strict && !strict) return "This word stays on Strict until its block ends.";
        blocks.put(key, new Block(old == null ? now : old.from, until, strict));
        return null;
    }

    /**
     * Splits an address into the website and the part after it, without "https://", "www." or "m.".
     * Returns null if it is not a web address.
     */
    static String[] site(String raw) {
        String text = raw.trim().toLowerCase(Locale.ROOT).replaceFirst("^(view-source:)?(https?://)?", "");
        String host = text.split("[/?#]", 2)[0];
        String rest = text.substring(host.length());
        host = host.replaceFirst(":\\d+$", "").replaceFirst("\\.$", "");
        try {
            host = IDN.toASCII(host).toLowerCase(Locale.ROOT); // One spelling for names such as "müller.at".
        } catch (Exception e) {
            return null;
        }
        if (!host.matches("([a-z0-9_-]+\\.)+[a-z][a-z0-9-]+")) return null;
        while (host.matches("(www|m|mobile)\\..+\\..+")) host = host.substring(host.indexOf('.') + 1);
        if (rest.matches("/?([?#].*)?")) rest = ""; // The start page stands for the whole website.
        return new String[] {host, decode(rest).replaceFirst("/+$", "")};
    }

    /** Is this address on a blocked website? Returns its key, or null. */
    static String onSite(String address, Map<String, Block> blocks) {
        String[] here = address == null ? null : site(address);
        if (here == null) return null;
        for (String key : blocks.keySet()) {
            if (kind(key) != Kind.SITE) continue;
            String name = name(key);
            String host = name.split("[/?#]", 2)[0];
            String rest = name.substring(host.length());
            boolean sameHost = here[0].equals(host) || here[0].endsWith("." + host);
            // "/r/games" also blocks "/r/games/new", but not "/r/gamesale".
            boolean samePart = here[1].startsWith(rest) && (rest.isEmpty() || here[1].length() == rest.length()
                    || "/?#&".indexOf(here[1].charAt(rest.length())) >= 0);
            if (sameHost && samePart) return key;
        }
        return null;
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, "UTF-8"); // "%20" and "+" become spaces.
        } catch (Exception e) {
            return text.replace('+', ' '); // Broken encoding: keep the rest as it is.
        }
    }

    static Map<String, Block> running(Map<String, Block> blocks, long now) {
        Map<String, Block> left = new TreeMap<>();
        for (Map.Entry<String, Block> b : blocks.entrySet()) {
            if (b.getValue().until > now) left.put(b.getKey(), b.getValue());
        }
        return left;
    }

    /** Looks for words in a web address. Returns the blocked word, or null. */
    static String inAddress(String address, Map<String, Block> blocks) {
        return inText(decode(address), blocks, false);
    }

    /** Looks in a title, or in page text (then only Strict words count). */
    static String inText(CharSequence raw, Map<String, Block> blocks, boolean strictOnly) {
        if (raw == null) return null;
        String text = raw.toString().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, Block> b : blocks.entrySet()) {
            if (kind(b.getKey()) != Kind.WORD) continue;
            if ((b.getValue().strict || !strictOnly) && text.contains(b.getKey())) return b.getKey();
        }
        return null;
    }

    /** Is this text a web address, such as "google.com/search?q=x"? */
    static boolean looksLikeAddress(CharSequence text) {
        return text != null && text.toString().trim()
                .matches("(?i)(https?://)?([\\p{L}0-9-]+\\.)+[a-z]{2,}(:\\d+)?([/?#]\\S*)?");
    }

    /** "5 days", "2 h 10 min", "4 min" or "30 s". */
    static String timeLeft(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        if (s < 60) return s + " s";
        long min = (s + 59) / 60;
        if (min < 60) return min + " min";
        if (min < 48 * 60) return min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min");
        return min / (24 * 60) + " days";
    }

    /**
     * The time, ignoring changes to the phone's clock.
     * "counter" is the time since the phone started, which nobody can change.
     */
    static long safeNow(long wall, long counter, boolean sameStart,
                        long savedNow, long savedCounter, long savedOffset) {
        if (sameStart) return savedNow + (counter - savedCounter);
        return Math.max(savedNow, wall + savedOffset);
    }
}
