package com.wordblocker.app;

import java.net.URLDecoder;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** The block rules. No Android code in here, so they can be tested on a PC. */
final class Rules {
    static final int MAX_MINUTES = 366 * 24 * 60; // One year, so a wrong date can't lock a word forever.

    /** One blocked word. Strict also checks the text on the page. */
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

    /** Returns an error text, or null if the block was added or made stronger. */
    static String add(Map<String, Block> blocks, String rawWord, boolean strict, long until, long now) {
        String word = rawWord.trim().toLowerCase(Locale.ROOT);
        if (word.length() < 2) return "Use at least 2 letters.";
        if ("https://www.".contains(word)) return "That would block every website.";
        if (until <= now) return "Pick a time in the future.";
        if (until > now + MAX_MINUTES * 60000L) {
            return "Pick a date within one year.";
        }
        Block old = blocks.get(word);
        if (old != null && until < old.until) return "A block can be made longer, not shorter.";
        if (old != null && old.strict && !strict) return "This word stays on Strict until its block ends.";
        blocks.put(word, new Block(old == null ? now : old.from, until, strict));
        return null;
    }

    static Map<String, Block> running(Map<String, Block> blocks, long now) {
        Map<String, Block> left = new TreeMap<>();
        for (Map.Entry<String, Block> b : blocks.entrySet()) {
            if (b.getValue().until > now) left.put(b.getKey(), b.getValue());
        }
        return left;
    }

    /** Looks in a web address. Returns the blocked word, or null. */
    static String inAddress(String address, Map<String, Block> blocks) {
        String text;
        try {
            text = URLDecoder.decode(address, "UTF-8"); // "%20" and "+" become spaces.
        } catch (Exception e) {
            text = address.replace('+', ' '); // Broken encoding: keep the rest as it is.
        }
        return inText(text, blocks, false);
    }

    /** Looks in a title, or in page text (then only Strict words count). */
    static String inText(CharSequence raw, Map<String, Block> blocks, boolean strictOnly) {
        if (raw == null) return null;
        String text = raw.toString().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, Block> b : blocks.entrySet()) {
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
