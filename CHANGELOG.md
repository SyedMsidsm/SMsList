# Changelog

All work is grouped in the blocks it was done in. Each block was checked by the owner before the next one started.

## 11 December 2026

### Release `v1.0.1` — Scrollable tasks in all home-screen widgets

- Made all three monochrome widget sizes (**Compact 2×2**, **Wide 4×2**, and **Expanded 4×4**) vertically scrollable on Android 12+ (`RemoteViews.RemoteCollectionItems` with 100% `FLAG_IMMUTABLE` explicit `PendingIntent`s per S3).
- Replaced the tall fixed hero card + footer in `widget_expanded.xml` (which could squeeze the `ListView` out of sight on 4×2 heights) with a slim `48 dp` header and a full-height `ListView` that scrolls through **all** tasks: the inverted **DO THIS NEXT** hero card (`widget_hero_row.xml`), every remaining ready task (`widget_list_row.xml`), and upcoming tasks underneath.
- Upgraded Galaxy S24 Ultra in place to `1.0.1` (`versionCode = 13`); full `gradlew check` (48/48 unit tests, 0 Lint errors, S1/S2/S3/S9 manifest verification) passed.

### Android Block 10 — Hardening and release (`v1.0.0`)

- Decision applied (**D10**): added MIT [LICENSE](LICENSE) at repository root with SIL OFL 1.1 notice for the bundled Inter variable font.
- Strengthened Gradle `VerifyMergedManifestTask` to enforce S1 (0 forbidden permissions), S2 (`allowBackup="false"`, `dataExtractionRules`, `fullBackupContent`), S3 (only `MainActivity` and `*WidgetProvider`s exported; zero exported providers), and S9 (`usesCleartextTraffic="false"`, non-debuggable Release).
- Extracted `ReminderNotificationHelper.buildTaskReminderNotification` and added `SmsListSecurityTest` (4 instrumented security tests verifying S3 runtime `PackageManager` exports, S5 `VISIBILITY_PRIVATE` + `"Task reminder"` public notification & silent quiet channel, S7 `CustomAudioImporter` MIME validation / missing-file fallback / `FileProvider` WAV URI, and S10 App Lock / Recents privacy defaults).
- Added [docs/VERIFICATION.md](docs/VERIFICATION.md) documenting D1–D10, security requirements S1–S11, all 48/48 JVM unit tests, all 23/23 Android instrumented tests, `apksigner` / `aapt2` release verification, live S8 logcat zero-leak check, and the full `SPEC.md` acceptance criteria matrix.
- Added explicit `SecurityException` guards on `NotificationManagerCompat.notify` in `ReminderNotificationHelper` so full Android Lint (`gradlew check`) passes with **0 errors** even if notification permission is revoked at runtime.
- Added `SmsListSoakTest` (7-day full-lifecycle soak test + notification channel version rotation test), bringing the suite to **48/48** JVM unit tests and **25/25** Android instrumented tests passing.
- Built and installed final personally signed R8 release APK **v1.0.0** (`versionCode = 12`) in place on Samsung Galaxy S24 Ultra; verified preserved user tasks live on screen, `POST_NOTIFICATIONS` granted, `SCHEDULE_EXACT_ALARM` allowed, battery whitelist active, and `0` logcat leaks.

### Android Block 9 — Settings, appearance, accessibility, offline export/import, and optional app lock

- Decisions applied (owner-approved): **D5** manual offline JSON Export/Import via Android file picker; **D7 / S10** optional biometric/device-PIN App Lock (`BiometricPrompt`) + `FLAG_SECURE` hide-in-Recents toggle, both off by default.
- Added the **Settings** screen (opened from the top-right **Settings** button on Today):
  - **Appearance:** Follow device, Light, or Dark strictly monochrome themes (persisted in DataStore; updates system bar contrast and Today's hero card immediately).
  - **Reminders & sound:** Shortcut to the Reminders & sound setup screen plus configurable **Date-only reminder time** (default 9:00 AM, automatically reconciles future alarms on change).
  - **Privacy & app lock (D7 / S10):** Optional fingerprint/face/device-PIN lock (`AppLockHelper` + `AppLockGateScreen`, re-locks when the app stops) and optional **Hide in Recents** (`FLAG_SECURE`).
  - **Offline Export & Import (D5):** Pure-Kotlin `TaskJsonBackup` (`schemaVersion = 1`) exporting/importing categories, recurring series, tasks, occurrences, and reminders via Android's local document picker with transactional `@Upsert` restore, category name-collision remapping, automatic alarm reconciliation, and widget refresh — 100% offline with zero network permissions.
- Accessibility pass across screens: TalkBack `contentDescription` labels on Done buttons (`Mark <task> done`), Settings switches, Calendar month navigation and day cells, merged Mon–Sun Progress bars, single-line ellipsis-safe bottom navigation tabs, 48 dp minimum touch targets, and 2.0× largest system font compatibility.
- Added 3 unit tests (`TaskJsonBackupTest`), 1 Room round-trip export/import test (`SmsListDatabaseTest`), and 2 Compose UI tests (`SettingsScreen` + 2.0× font scale `TodayScreen`) — 48/48 unit tests and 17/17 instrumented tests passing; bumped `versionCode = 10` (`0.10.0-block9`).

### Android Block 8 — Home-screen widgets

- Added three monochrome home-screen widget entries (**Compact 2×2**, **Wide 4×2**, **Expanded 4×4**) backed by adaptive `AppWidgetProvider`s (`CompactWidgetProvider`, `WideWidgetProvider`, `ExpandedWidgetProvider`) that re-adapt smoothly on launcher resize (`onAppWidgetOptionsChanged`) in both light (`res/values/colors.xml`) and dark (`res/values-night/colors.xml`) themes.
- Built `WidgetSnapshotBuilder` reusing `TodayProjection` + `NextTaskOrderer` so widgets always match Today, including Empty (*"All caught up"* + **Add task**) and Upcoming (*"Starts …"*) states.
- Expanded (4×4) widget displays a natively scrollable `ListView` (`RemoteViews.RemoteCollectionItems` on API 31+) where every title tap opens Task Details and every **Done** button uses a `FLAG_IMMUTABLE` explicit `PendingIntent` (S3) targeting non-exported `WidgetActionReceiver`.
- `WidgetActionReceiver` validates IDs against Room (S4), is idempotent on double-taps, cancels pending alarms & notifications, and refreshes all widgets; `MainActivity`, `ReminderActionReceiver`, and `AlarmRestoreReceiver` also refresh widgets automatically on every change.
- Added `+ Add` / `Add task` Quick Capture deep-link from widgets into `MainActivity`.
- Added 2 unit tests (`WidgetSnapshotBuilderTest`) and 1 instrumented widget-Done idempotency test — 45/45 unit tests and 14/14 instrumented tests passing; bumped `versionCode = 9` (`0.9.0-block8`).

### Android Block 7 — Completion, Undo, history, and weekly progress

- Added immediate monochrome **Undo** snackbar on completion and deletion:
  - Completing a task or occurrence cancels pending reminders; tapping **Undo** restores the prior task/pin state and re-schedules only still-future reminders without replaying already-delivered sounds.
  - Two-step crash-safe deletion: marks `deletedAtEpochMs` and cancels alarms immediately, hard-erases the task and orphaned series once the Undo window ends, and finishes erasing any pending soft-deleted rows on cold launch (`purgePendingDeletedOnLaunch`) if the process died during Undo.
- Added pure-Kotlin `ProgressCalculator` counting each occurrence strictly once on its actual completion date (deduplicating single tasks even when a primary occurrence row also holds a completion timestamp; never reporting estimated duration as measured work time).
- Added the 4th main tab **Progress** (**Today** | **Tasks** | **Calendar** | **Progress**) with a monochrome Mon–Sun weekly bar chart and **Completed history** with **Reopen** (immediately correcting counts).
- Added 3 unit tests (`ProgressCalculatorTest`), 2 instrumented Undo & crash-purge tests (`SmsListReminderTest`), and 1 Compose UI test (`SmsListUiTest`) — 43/43 unit tests and 13/13 instrumented tests passing; bumped `versionCode = 8` (`0.8.0-block7`).

### Android Blocks 5 & 6 — Reminders, notifications, sound, quiet hours, and reliability

- Decisions applied: **D4** `AlarmManager.setAlarmClock()` with approximate fallback + visible label when exact-alarm access is denied; **D6 / S5** lock-screen privacy enabled by default (`VISIBILITY_PRIVATE` showing `"Task reminder"` until unlocked).
- Added pure-Kotlin `ReminderPlanner` (start, deadline, advance before either, custom date/time, D8 9:00 AM date-only default, DST-safe), `QuietHoursEvaluator` (same-day and overnight wrap-around windows), and `SnoozeCalculator` (5/10/30/60 min presets, custom minutes, custom future date/time, deadline-unchanged warning when snoozed past deadline).
- Added DataStore preferences (`ReminderPreferences`), bundled built-in noticeable chime (`res/raw/smlist_chime.wav`), and Security S7 `CustomAudioImporter` (`audio/*` only, ≤ 10 MB, app-private copy, `MediaPlayer` playback check, `FileProvider` read grant, visible fallback to built-in tone).
- Added versioned notification channels (`reminders_sound_vN` rotated on sound change + permanent silent `reminders_quiet` channel with no catch-up burst), non-exported `ReminderAlarmReceiver`, `ReminderActionReceiver` (idempotent Done & Snooze validated against Room per S3/S4), `AlarmRestoreReceiver` (`BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`), and non-exported `SnoozeActivity`.
- Added reminder controls to **Task Editor** (with contextual `POST_NOTIFICATIONS` request on first reminder added) and **Task Details** (with **Snooze** action), plus the **Reminders & sound** setup screen showing notification permission, exact timing, sound configuration + **Test reminder**, quiet hours, lock-screen privacy, and Samsung Galaxy One UI battery steps.
- Strengthened Gradle manifest check to also verify S3 (no exported app receivers).
- Added 6 unit tests (`ReminderPlannerTest`, `QuietHoursAndSnoozeTest`) and 1 Compose UI test — 40/40 unit tests and 7/7 instrumented tests passing; bumped `versionCode = 7` (`0.7.0-block5-6`).

### Blocks 0–4 polish — Inter font, per-occurrence delete scope, and Compose UI tests

- Converted and bundled the repo's SIL OFL **Inter** variable font (`design/assets/InterVariable.woff2` → `android/app/src/main/res/font/inter_variable.ttf`) and wired it into `SmsListTheme` (`SmsListTypography`) with tabular digits (`tnum`).
- Added explicit **per-occurrence vs whole-series delete scope** on recurring tasks (`SPEC.md` repeating rules): Task Details offers *"Delete this occurrence only"* vs *"Stop future repeats & delete series"*, and each missed occurrence in Today's Overdue section has its own *"Delete"* action. Deleted occurrences are soft-marked so re-materialization never recreates them.
- Added Compose UI tests (`SmsListUiTest`, Espresso `3.7.0` for Android 17) covering editor validation, recurring delete scope choices, and Today ordering + overdue grouping; verified all 6/6 instrumented tests (3 Room migration/relation + 3 Compose UI) on the local Android 17 emulator alongside 34/34 unit tests.
- Bumped `versionCode = 6` (`0.5.1-block4`) and rebuilt the signed R8 release APK.

## 8 December 2026

### Android Block 4 — Repeating tasks, overdue, rescheduling, calendar

- Decisions applied (suggested defaults): **D8** date-only reminder time `9:00 AM` local time; **D9** added monthly, every-N-days, and optional series end date in addition to daily, selected weekdays, and weekly.
- Added pure-Kotlin engines: `RecurrenceEngine` (idempotent occurrence materialization keeping start–deadline offsets), `LocalWallClockResolver` (DST spring-forward next valid instant, DST fall-back single deterministic instant, timezone-independent local wall-clock), `RescheduleCalculator` (preserves start–deadline gap and previews both new times), `ConflictDetector` (estimate-fit and overlapping-work warnings without auto-moving tasks), and `TodayProjection`.
- Added repeat controls, live estimate-fit warnings, and date-only 9:00 AM note to **Task Editor**.
- Enhanced **Today** with an **Overdue** section grouped by recurring series (missed days stay unfinished and separate from today's occurrence), **Done** actions targeting exact occurrence IDs, **Reschedule** dialog previewing both resulting times before confirmation, and automatic `ON_RESUME` date/occurrence refresh.
- Added the **Calendar & Day Agenda** tab (**Today** | **Tasks** | **Calendar**) with a monochrome month grid, scheduled-day markers, conflict warnings, and day agenda actions.
- Added 9 new unit tests (`RecurrenceEngineTest`, `LocalWallClockResolverTest`, `RescheduleAndConflictTest`) — 33/33 unit tests passing, plus S1/S2/S9 manifest checks and signed R8 release APK (`0.5.0-block4`, `versionCode 5`).

## 6 December 2026

### Android Block 3 — Categories, search, Today and “Do this next”

- Implemented pure-Kotlin `NextTaskOrderer` following every `SPEC.md` rule: eligible tasks (unfinished, start time absent or arrived), single manual pin ("Do first") that never overrides a future start time, imminent deadlines (latest sensible start within 1 hour, using deadline alone if estimate is unknown), then importance → overdue status → earliest deadline (undated last) → oldest creation time, with plain-English reasons.
- Built the monochrome **Today** screen with the high-contrast **DO THIS NEXT** hero card, **Ready next** list with quick Pin, and **Upcoming (starts later)** section; added Pin / Unpin to **Task Details** backed by an atomic `pinExclusively` Room transaction.
- Added **Tasks** search (title and notes), importance filters, category filters (including Uncategorized), and the **Categories** management screen (deleting a category keeps its tasks as Uncategorized).
- Added monochrome bottom navigation (**Today** | **Tasks**) with the `+` Quick Capture FAB available on both tabs.
- Added 10 new unit tests (`NextTaskOrdererTest`, `TaskFilterTest`) bringing the total to 24 passing unit tests.
- Bumped `versionCode = 4` (`0.4.0-block3`), passed S1/S2/S9 manifest checks and R8 release build, and produced the signed release APK ready for in-place upgrade on the Galaxy S24 Ultra.

### Android Block 2 — Capture, list, details, editor

- Replaced the temporary Block 1 debug screen with the full monochrome **All Tasks** list, **Quick Capture** bottom sheet (`+` FAB, title-only save or "More details"), **Task Details**, and full **Task Editor** (title, notes, category with inline new-category creation, High/Medium/Low importance, optional duration estimate, separate local start date/time and deadline date/optional time).
- Added pure-Kotlin schedule validation (`TaskScheduleValidator`): rejects blank titles, non-positive estimates, and deadlines earlier than or equal to start time (or date-only deadlines before start date) with a clear monochrome error callout.
- Added Security S6 safe-link filtering (`SafeLinkParser`): only `http`, `https`, `mailto`, and `tel` links in notes are tappable via `ACTION_VIEW`; `javascript:`, `intent:`, `file:`, `content:`, `data:`, and other schemes stay plain text. No `WebView`.
- Added unit tests (`TaskScheduleValidatorTest`, `SafeLinkParserTest`) covering all validation and link-filtering rules.
- Bumped `versionCode = 3` (`0.3.0-block2`), passed S1/S2/S9 manifest checks and R8 release build, and upgraded the installed APK in place on the Galaxy S24 Ultra.

### Android Block 1 — Local Room database

- Added Room (`2.7.1`) + KSP (`2.1.20-2.0.1`) with 5 tables and stable UUID primary keys: `tasks`, `categories`, `recurring_series`, `task_occurrences`, and `reminders`.
- Enforced relational rules in the schema: deleting a category sets `tasks.categoryId` to `NULL` (Uncategorized), deleting a task cascades to occurrences and reminders, and a unique `(seriesId, occurrenceDateIso)` index prevents duplicate recurring occurrences across clock/timezone shifts. Never uses destructive migration fallback.
- Exported Room schema v1 to `android/app/schemas/com.smlist.app.data.db.SmsListDatabase/1.json`.
- Added temporary monochrome Block 1 debug screen to add and list tasks backed live by Room.
- Added unit tests (`StableIdAndConvertersTest`) and on-device Room migration/relation tests (`SmsListDatabaseTest` via `MigrationTestHelper`), all passing on Galaxy S24 Ultra (`SM-S928B`, Android 17).
- Bumped `versionCode = 2` (`0.2.0-block1`), passed S1/S2/S9 manifest checks, and installed the signed release APK on the S24 Ultra.

### Android Block 0 — Decisions, skeleton app, signing, icon, and security base

- Decisions recorded: **D1** Samsung Galaxy S24 Ultra (`SM-S928B`, Android 17 / API 37, One UI 9.0), **D2** minimum Android 8.0 (API 26), **D3** personally signed APK, package `com.smlist.app`.
- Created the Kotlin + Jetpack Compose + Material 3 monochrome Android project in `android/` using Gradle 8.13 and a version catalog (`android/gradle/libs.versions.toml`).
- Added the SM "Tick M" adaptive launcher icon from `design/logo/android/`, Android 12+ static splash screen, and cold-start `SM / List` draw-on opening animation in Compose (exact paths/timings from `design/logo/logo-geometry.json` and `docs/LOGO.md`, tap-to-skip, reduced-motion fade fallback).
- Generated a personal release signing keystore outside the repository (configured via gitignored `android/local.properties`).
- Added security base: S1 (`INTERNET` and `ACCESS_NETWORK_STATE` stripped + `verifyMergedManifestDebug`/`verifyMergedManifestRelease` Gradle checks), S2 (`allowBackup="false"`, `dataExtractionRules`, `fullBackupContent`), S8 (release log stripping via R8), S9 (R8 minify + shrink, `debuggable=false`, `usesCleartextTraffic="false"`).
- Built signed release APK (`753 KB`), passed unit tests and manifest checks, and installed/launched on the Galaxy S24 Ultra.

### Block 4 — Black-and-white app and “SM / List” opening screen

- The whole prototype is now black and white. `scripts/to_monochrome.py` converted every colour (253 values in `design/design.css`, `design/design.js`, `design/motion.html`) to a neutral grey of the same luminance, so contrast is unchanged.
  - Primary accent: `#111111` in light mode, `#F2F2F2` in dark mode.
  - Dark mode inverts primary buttons, the + button and the SM tile so they stay visible.
  - Overdue and error states are grey too and rely on their text labels.
- New opening screen in the prototype: the SM mark draws itself, then “List” writes in underneath (reads **SM / List**), holds, and fades into the app (≈ 2.6 s, once). It plays on load and when the first-launch screen opens. It is hidden in still exports and with reduced motion.
- Logo kit switched to black and white: app icon is white SM on black; dark-mode icon is black SM on near-white. Android icon background is `#111111`. Web icons re-exported.
- New stacked lockup (`sm-lockup-stacked*.svg`): SM with “List” underneath.
- Docs updated: `docs/LOGO.md`, `docs/DESIGN.md` (tokens), `docs/VERIFICATION.md`.

### Block 3 — SM “Tick M” logo and animation

- Three concepts explored in `design/logo/concepts/`; **A, “Tick M”**, chosen: the second half of the M is a check mark that rises past the cap height.
- Final kit generated by `design/logo/build_logo.py`: symbol, small-size cut, reversed, app-icon tiles, horizontal and stacked lockups with a custom monoline wordmark, Android adaptive icon XML (`design/logo/android/`, mark scaled to stay inside the 66 dp safe circle), web/PNG icons (`design/logo/exports/`), and `logo-geometry.json`.
- Logo animation: S draws, M follows, tick flicks up, last stem drops, small pop (1.26 s). Standalone page: `design/logo/sm-logo-animation.html`.
- The SM mark replaced the old checklist icon everywhere in the prototype (sidebar, Today header, first launch, notification, widgets). The prototype now has an SM favicon, fixing a 404.
- `docs/LOGO.md` usage guide added.

### Block 2 — Specification and build plan

- `SPEC.md` → version 1.1:
  - Android constraints: notification-channel sound is fixed once created; quiet hours need a silent channel; custom sounds need a `FileProvider`; exact-alarm options; phone makers that kill background apps; events that must re-register alarms.
  - New **Security and privacy requirements S1–S11** (truly offline, no backup/transfer, non-exported receivers and immutable pending intents, validated actions, lock-screen privacy, safe links, safe audio, no task text in logs, release hardening, optional app lock, data at rest).
  - New **Data-loss risks** section and a proposed offline export/import (needs owner approval).
  - New **Open decisions D1–D10**, each tied to a build block.
  - Proposed defaults for date-only reminders, travelling, snooze vs other reminders, and safe Undo-after-delete.
  - Extra acceptance criteria.
- New `docs/BUILD-PLAN.md`: the Android build split into Blocks 0–10, each with what is built and what the owner checks on the phone.

### Block 1 — Prototype bug fixes

- Fixed script injection through the address bar: `view`, `screen` and `theme` now only accept known values.
- Fixed unescaped category names (script injection and broken buttons with quotes).
- The prototype's “Do this next” now follows the ordering rules in `SPEC.md` (pin only when ready, deadlines within the hour, then importance, overdue, deadline, age).

## Known gaps

- PNG exports in `design/screens/`, the screen atlases, `design/overview.png`, `design/widgets.png`, the motion videos and `deliverables/Sms-List-UI-UX-Design.zip` still show the **earlier blue design**. The HTML/CSS prototype is the source of truth. Re-export with `scripts/verify_design.py` (needs Playwright).
- Trademark clearance for the SM mark has not been checked.
- The Android app has not been started.
