package com.wordblocker.app;

import java.util.Map;
import java.util.TreeMap;

/** Run by build.ps1 before every build. */
public class RulesTest {
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        long min = 60000;
        Map<String, Rules.Block> b = new TreeMap<>();
        check(Rules.add(b, " Apple Pie ", false, 2 * min, 0) == null, "add");
        check(Rules.add(b, "apple pie", false, min, 0) != null, "shorter refused");
        check(Rules.add(b, "apple pie", false, 3 * min, min) == null, "longer");
        check(b.get("apple pie").until == 3 * min && b.get("apple pie").from == 0, "keeps its start");
        check(Rules.add(b, "x", false, min, 0) != null, "too short a word");
        check(Rules.add(b, "www", false, min, 0) != null, "every website");
        check(Rules.add(b, "banana", false, 367 * 24 * 60 * min, 0) != null, "more than a year");
        check(Rules.add(new TreeMap<>(), "banana", false, 365 * 24 * 60 * min, 0) == null, "one year");
        check(Rules.add(b, "banana", false, 0, 5) != null, "past");

        check(Rules.inAddress("google.com/search?q=Apple+Pie&x=1", b) != null, "plus");
        check(Rules.inAddress("duckduckgo.com/?q=apple%20pie", b) != null, "percent");
        check(Rules.inAddress("a.com/100%/apple+pie", b) != null, "broken encoding");
        check(Rules.inAddress("google.com/search?q=banana", b) == null, "other word");
        check(Rules.running(b, 3 * min).isEmpty(), "finished");

        check(Rules.inText("Best APPLE PIE ever", b, false) != null, "title");
        check(Rules.inText("Best apple pie ever", b, true) == null, "normal ignores page text");
        check(Rules.add(b, "apple pie", true, 3 * min, min) == null, "make strict");
        check(Rules.inText("Best apple pie ever", b, true) != null, "strict reads page text");
        check(Rules.add(b, "apple pie", false, 4 * min, min) != null, "strict can't be undone");
        check(Rules.inText(null, b, false) == null, "no text");

        check(Rules.looksLikeAddress("google.com/search?q=x"), "address");
        check(Rules.looksLikeAddress("https://news.orf.at"), "address with https");
        check(!Rules.looksLikeAddress("Search or type URL"), "not an address");
        check(!Rules.looksLikeAddress("banana"), "word is no address");

        check(Rules.timeLeft(30000).equals("30 s"), "seconds");
        check(Rules.timeLeft(4 * min).equals("4 min"), "minutes");
        check(Rules.timeLeft(130 * min).equals("2 h 10 min"), "hours");
        check(Rules.timeLeft(5 * 24 * 60 * min).equals("5 days"), "days");
        check(new Rules.Block(0, 10, false).left(5) == 0.5f, "half left");

        // Clock moved one hour forward while the phone is on: only 1 minute counts.
        check(Rules.safeNow(61 * min, 11 * min, true, 0, 10 * min, 0) == min, "clock cheat");
        check(Rules.safeNow(62 * min, 0, false, min, 11 * min, -60 * min) == 2 * min, "restart after cheat");
        check(Rules.safeNow(0, 0, false, min, 11 * min, 0) == min, "never goes back");
        System.out.println("All rule tests passed");
    }
}
