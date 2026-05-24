# Pomo Blocks

A lightweight pomodoro-style timer designed for Mudita Kompakt and other minimalist Android devices.

Mudita Kompakt target screen: 4.3 inch E Ink, 800 x 480 physical resolution. The app is tuned for a 480 x 800 portrait layout.

## Why this app exists

Pomo Blocks is built for E Ink, degoogled Android, and low-distraction workflows. It avoids Google Play Services, network access, accounts, analytics, ads, and unnecessary visual motion.

## Features

- Project-based Pomodoro tracking
- No-scroll home, timer, and report screens for the 480 x 800 Kompakt layout
- Large project cards on the home screen with project progress summaries
- Per-project focus, short break, long break, and long-break cadence settings
- Optional auto-start for the next work or break interval
- Optional completion sound at the end of work and break intervals
- Per-project E Ink refresh interval
- Per-project total pomodoro goal and target completion date
- Daily and weekly recommendation based on the remaining project goal
- Daily 100% status when the planned number of pomodoros is reached
- Large monochrome timer for E Ink readability
- Vessel-style progress fill with quarter marks for quick E Ink glanceability
- Custom date-range summaries by project
- Local history designed to keep years of completed pomodoros
- No internet permission
- No Google SDK dependency

## Future good-to-have features

- Replace generated timer tones with freely usable gong/chime audio assets after license review. Target behavior: one calm gong when a focus block ends, two calm gongs when a break ends.
- Try Mudita Kompakt red LED completion alerts through Android notification lights, with sound as the fallback if MuditaOS K does not expose the LED to third-party apps.

## See the app

1. Install Android Studio.
2. In Android Studio, choose **File > Open** and open this folder:

```text
KompaktPomodoro
```

3. Let Android Studio install or use its bundled Java runtime if prompted.
4. Wait for Gradle sync to finish.
5. Open **Build Variants** and choose either:

- `trialDebug` to test the 14-day trial app
- `paidDebug` to test the paid app

6. Run the app on an Android emulator, a plugged-in Android phone, or a Mudita Kompakt with app installation enabled.

For the closest Android Studio emulator preview, create a custom phone hardware profile with:

- Resolution: `480 x 800`
- Orientation: portrait
- Screen size: `4.3"`
- System image: Android Open Source / AOSP, Android 12 or newer

To build an APK for testing, use Android Studio's **Build > Build Bundle(s) / APK(s) > Build APK(s)** menu.

The debug APKs are created here:

```text
app/build/outputs/apk/trial/debug/app-trial-debug.apk
app/build/outputs/apk/paid/debug/app-paid-debug.apk
```

## Store positioning

Audience: Mudita Kompakt owners who want a paid, private, distraction-light pomodoro-style timer optimized for their device.

Suggested short description:

```text
A private Pomodoro timer made for Mudita Kompakt and E Ink focus.
```

Suggested price:

```text
$1.99 to $2.99
```

## Paid app model

Recommended model: use two store listings built from the same codebase.

- `paid`: the full paid app, package `com.priyankkompakt.pomodoro`
- `trial`: the free 14-day trial, package `com.priyankkompakt.pomodoro.trial`

The trial app tracks the first launch locally and locks the trial app after 14 days. The paid app has no trial limit.

Sell Pomo Blocks through the app store listing, not through an in-app credit-card form.

This keeps the app simple and private:

- The store handles credit cards, receipts, taxes, and refunds.
- The app does not need payment screens.
- The app does not need internet access.
- The app does not need a login system or license server.
- The app remains friendly to degoogled Android users once installed.

For Aurora Store users, the practical path is usually:

1. The user installs the free Trial app first.
2. If they like it, the user buys the paid app from Google Play using a Google account.
3. The user signs into Aurora Store with that same Google account.
4. Aurora Store downloads the already-purchased paid app.

Avoid building direct credit-card payments into the app unless the distribution strategy changes. Direct payment would require a payment processor, server-side receipt handling, privacy policy expansion, likely network permission, and careful store-policy review.

## Build variants

In Android Studio, choose the desired build variant:

- `trialDebug` or `trialRelease` for the 14-day trial app
- `paidDebug` or `paidRelease` for the paid app

The two variants use separate package names, so they can both be installed on the same device during testing.

Note: the offline trial lock is stored locally on the device. A determined user could bypass a local-only trial by clearing app data or reinstalling. Stronger trial enforcement would require an online account, store billing entitlement, or license server, which would make the app less private and less degoogled.

## Privacy

The app stores timer progress locally on the device. It does not collect, transmit, sell, or share personal data.

Pomodoro history is stored in the app's local SQLite database. There is no fixed app-level year limit; practical history length depends on device storage and Android app data retention.
