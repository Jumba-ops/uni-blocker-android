# Uni Blocker for Android

Block words, apps and websites on your phone until a date you choose. Made for people who want to keep themselves away from something.

## ⬇ Download

| Version | Blocks | Longest block | Download |
|---|---|---|---|
| **0.8** (newest) | Words, apps and websites | 6 months | **[⬇ Download 0.8](https://github.com/Jumba-ops/uni-blocker-android/releases/download/v0.8/uni-blocker.apk)** |
| **0.5** | Words, apps and websites | 1 month | **[⬇ Download 0.5](https://github.com/Jumba-ops/uni-blocker-android/releases/download/v0.5/uni-blocker.apk)** |
| **0.4** (old name: Word Blocker) | Words only | 1 year | **[⬇ Download 0.4](https://github.com/Jumba-ops/uni-blocker-android/releases/download/v0.4/word-blocker.apk)** |

Needs Android 10 or newer. [How to install](#install)

You can only have one version on your phone. Installing a newer version over an older one keeps your blocks. To go back to an older one, uninstall the app first, which only works when no block is running.

> **Early version. A block can't be undone.** There is no unlock button. Start with a 1 hour block to see if it works on your phone.

## What it does

This describes version 0.8. Version 0.5 blocks the same things for up to 1 month, but covers more of Settings and phones stop it more easily. Version 0.4 only blocks words, for up to 1 year.

- **Words:** covers web pages that contain a word you blocked. **Normal** checks the web address and the page title. **Strict** also checks the text on the page.
- **Apps:** covers the apps you picked when you open them.
- **Websites:** covers the websites you typed in. `youtube.com` blocks the whole site, `reddit.com/r/games` only that part.
- Lasts 1 hour, 1 day, 1 week, or until any date within 6 months (184 days).
- Covers browsers it can't read while a word or website block is running.
- Covers the pages in Settings where you could switch it off or uninstall it during a block. The rest of Settings stays open.
- Shows a notification while a block is running, if you allow it.

## Install

You need a phone with Android 10 or newer. iPhones don't work.

1. On your phone, tap a version under [Download](#-download).
2. Open the file and allow the installation if Android asks.
3. Open the app and tap **Turn on blocking (Accessibility)**. Switch on the app there. The badge in the app should say **On**.
4. Optional: tap **Turn on uninstall protection**.
5. Tap **Don't stop it to save battery** and allow it. On Xiaomi, Redmi and POCO phones, also tap **Turn on Autostart (Xiaomi)** and switch on Uni Blocker. Do this before you start a block.
6. Open any website once in each browser you use, so the app can learn to read it.

Google Play Protect may warn about the app or block it, because it doesn't come from the Play Store and uses Accessibility. Only install it if you trust it. The full code is here to check.

Is the switch in Accessibility greyed out? Open Settings > Apps > Uni Blocker, tap the three dots at the top and tap **Allow restricted settings**.

## Use

1. Tap **Words**, **Apps** or **Websites**.
2. Type the word or website, or tap **Choose apps** and tick the apps.
3. Pick how long, or tap **Pick a date and time**.
4. For words, pick **Normal** or **Strict**.
5. Tap **Lock**, check what you lock and the date, then tap **Yes, lock it**.

When the time is up, everything opens by itself.

Words are also found inside longer words: blocking `art` also blocks `party`.

Phone, Contacts, Settings, your home screen and your keyboard can't be blocked, so your phone stays usable.

## Privacy

The app has no internet permission, so it can't send anything. It uses Accessibility to see which app is open, to read pages in your browsers and to find its own name in Settings. Your blocks stay on your phone.

Uninstall protection uses Android's device admin, without any right to erase or lock your phone.

## What it can't do

- Check words or websites inside other apps. You can block the whole app instead.
- Stop notifications, sound that is already playing, or a small floating video that is already open.
- Block a website in a browser that doesn't show its address. Some of these browsers are covered completely instead.
- Catch typos, spaced-out letters, other words for the same thing, or pictures.
- Stop safe mode, a factory reset or a computer connected by USB.

It makes giving in slower and harder. It can't make it impossible.

## Tested

| Test | Result |
|---|---|
| Chrome on a virtual phone with Android 17 (version 0.3) | Passed |
| Xiaomi Redmi Note 12 Pro+ with Android 14 | Basic use works (version 0.8) |
| Settings pages on a virtual phone with Android 17 | Lists stay open, the app's own pages are covered (version 0.8) |
| Phone restart and clock change during a block | Passed in version 0.2, not repeated since |
| Edge, Opera, Firefox, Mi Browser, Samsung Internet | Not confirmed |

Some phones stop apps to save battery. Then the badge in the app says **Stopped** and nothing is blocked. Tap **Restart blocking (Accessibility)**, switch Uni Blocker off and on again there, and do step 5 of [Install](#install).

## Uninstall

Only works when no block is running.

1. In Settings, search for "device admin" and switch off Uni Blocker, if you turned on uninstall protection.
2. Uninstall the app as usual.

## Build it yourself

On Windows with Android Studio, SDK platform 35 and build tools 36.0.0:

`powershell -ExecutionPolicy Bypass -File code\build.ps1`

This runs the rule tests and makes `code\build\uni-blocker.apk`.

## Licence

[MIT](LICENSE). No warranty.
