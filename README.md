# Word Blocker for Android

Block words in your phone's browsers until a date you choose. Made for people who want to keep themselves away from something.

> **Early version. A block can't be undone.** There is no unlock button. Start with a 1 hour block to see if it works on your phone.

## What it does

- Covers web pages that contain a word you blocked.
- **Normal** checks the web address and the page title. **Strict** also checks the text on the page.
- Lasts 1 hour, 1 day, 1 week, or until any date within one year.
- Covers browsers it can't read while a block is running.
- Covers its own pages in Settings during a block, so it is harder to switch off or uninstall.

## Install

You need a phone with Android 10 or newer. iPhones don't work.

1. On your phone, open [Releases](../../releases) and download `word-blocker.apk`.
2. Open the file and allow the installation if Android asks.
3. Open Word Blocker and tap **Turn on blocking (Accessibility)**. Switch on Word Blocker. The badge in the app should say **On**.
4. Optional: tap **Turn on uninstall protection**.
5. Open any website once in each browser you use, so the app can learn to read it.

Google Play Protect may warn about the app or block it, because it doesn't come from the Play Store and uses Accessibility. Only install it if you trust it. The full code is here to check.

## Use

1. Type the word.
2. Pick how long, or tap **Pick a date and time**.
3. Pick **Normal** or **Strict**.
4. Tap **Lock**, check the word and the date, then tap **Yes, lock it**.

When the time is up, everything opens by itself.

Words are also found inside longer words: blocking `art` also blocks `party`.

## Privacy

The app has no internet permission, so it can't send anything. It uses Accessibility to read pages in your browsers and to find its own name in Settings. Your words stay on your phone.

Uninstall protection uses Android's device admin, without any right to erase or lock your phone.

## What it can't do

- Check searches inside apps such as YouTube or TikTok.
- Catch typos, spaced-out letters, other words for the same thing, or pictures.
- Stop safe mode, a factory reset or a computer connected by USB.

It makes giving in slower and harder. It can't make it impossible.

## Tested

| Test | Result |
|---|---|
| Chrome on a virtual phone with Android 17 (version 0.3) | Passed |
| Xiaomi Redmi Note 12 Pro+ with Android 14 | Basic use works |
| Phone restart and clock change during a block | Passed in version 0.2, not repeated since |
| Edge, Opera, Firefox, Mi Browser, Samsung Internet | Not confirmed |

Some phones stop apps to save battery. If blocking stops, turn off the battery limit for Word Blocker.

## Uninstall

Only works when no block is running.

1. In Settings, search for "device admin" and switch off Word Blocker, if you turned on uninstall protection.
2. Uninstall the app as usual.

## Build it yourself

On Windows with Android Studio, SDK platform 35 and build tools 36.0.0:

`powershell -ExecutionPolicy Bypass -File build.ps1`

This runs the rule tests and makes `build\word-blocker.apk`.

## Licence

[MIT](LICENSE). No warranty.
