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
        check(Rules.add(b, Rules.Kind.WORD, " Apple Pie ", false, 2 * min, 0) == null, "add");
        check(Rules.add(b, Rules.Kind.WORD, "apple pie", false, min, 0) != null, "shorter refused");
        check(Rules.add(b, Rules.Kind.WORD, "apple pie", false, 3 * min, min) == null, "longer");
        check(b.get("apple pie").until == 3 * min && b.get("apple pie").from == 0, "keeps its start");
        check(Rules.add(b, Rules.Kind.WORD, "x", false, min, 0) != null, "too short a word");
        check(Rules.add(b, Rules.Kind.WORD, "www", false, min, 0) != null, "every website");
        check(Rules.add(b, Rules.Kind.WORD, "banana", false, 185L * 24 * 60 * min, 0) != null, "more than six months");
        check(Rules.add(new TreeMap<>(), Rules.Kind.WORD, "banana", false, 184L * 24 * 60 * min, 0) == null, "six months");
        check(Rules.add(b, Rules.Kind.WORD, "banana", false, 0, 5) != null, "past");

        check(Rules.inAddress("google.com/search?q=Apple+Pie&x=1", b) != null, "plus");
        check(Rules.inAddress("duckduckgo.com/?q=apple%20pie", b) != null, "percent");
        check(Rules.inAddress("a.com/100%/apple+pie", b) != null, "broken encoding");
        check(Rules.inAddress("google.com/search?q=banana", b) == null, "other word");
        check(Rules.running(b, 3 * min).isEmpty(), "finished");

        check(Rules.inText("Best APPLE PIE ever", b, false) != null, "title");
        check(Rules.inText("Best apple pie ever", b, true) == null, "normal ignores page text");
        check(Rules.add(b, Rules.Kind.WORD, "apple pie", true, 3 * min, min) == null, "make strict");
        check(Rules.inText("Best apple pie ever", b, true) != null, "strict reads page text");
        check(Rules.add(b, Rules.Kind.WORD, "apple pie", false, 4 * min, min) != null, "strict can't be undone");
        check(Rules.inText(null, b, false) == null, "no text");

        Map<String, Rules.Block> s = new TreeMap<>();
        Rules.Kind site = Rules.Kind.SITE;
        check(Rules.add(s, site, " https://www.YouTube.com/ ", false, min, 0) == null, "full link");
        check(s.containsKey("SITE:youtube.com"), "link is cleaned up");
        check(Rules.add(s, site, "https://m.youtube.com/?app=m", false, 2 * min, 0) == null && s.size() == 1, "phone link");
        check(Rules.add(s, site, "reddit.com/r/games/", false, min, 0) == null, "part of a site");
        check(Rules.add(s, site, "x.com", false, min, 0) == null, "short site");
        check(Rules.add(s, site, "müller.at", false, min, 0) == null, "umlaut");
        for (String bad : new String[] {"youtube", "", "two words.com", "com", "http://", "a..b"}) {
            check(Rules.add(s, site, bad, false, min, 0) != null, "not a website: " + bad);
        }
        for (String yes : new String[] {"youtube.com", "m.youtube.com/watch?v=1", "https://music.youtube.com",
                "youtube.com:443/x", "youtube.com./x", "x.com/home", "reddit.com/r/games", "old.reddit.com/r/games/new",
                "reddit.com/r/games?sort=top", "www.reddit.com/r/Games", "müller.at/x", "xn--mller-kva.at"}) {
            check(Rules.onSite(yes, s) != null, "blocked site: " + yes);
        }
        for (String no : new String[] {"netflix.com", "notyoutube.com", "youtube.com.evil.org", "reddit.com",
                "reddit.com/r/gamesale", "google.com/search?q=youtube.com", "youtube.com is down", "Search or type URL"}) {
            check(Rules.onSite(no, s) == null, "open site: " + no);
        }
        check(Rules.onSite(null, s) == null, "no address");
        check(Rules.add(s, Rules.Kind.APP, "com.zhiliaoapp.musically", false, min, 0) == null, "app");
        check(Rules.name("APP:com.a.b").equals("com.a.b") && Rules.kind("APP:com.a.b") == Rules.Kind.APP, "app name");
        check(Rules.inText("app:com.zhiliaoapp.musically site:x.com youtube.com", s, false) == null, "only words in text");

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
