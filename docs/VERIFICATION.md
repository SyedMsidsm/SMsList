# Sms List — Release Verification Report (`v1.0.0`)

**Date:** 11 December 2026  
**Package:** `com.smlist.app`  
**Version:** `1.0.0` (`versionCode = 12`)  
**SDK targets:** `minSdk = 26` (Android 8.0) · `compileSdk = 36` · `targetSdk = 36`  
**Target phone (D1):** Samsung Galaxy S24 Ultra (`SM-S928B`), Android 17 (API 37), One UI 9.0  
**Build artifact:** `android/app/build/outputs/apk/release/app-release.apk` (R8 minified & resource-shrunk)  
**Signing certificate (S9):** `CN=Sms List, O=Personal, C=IN` · SHA-256 `eb23a6c4f713fc4b45324c17dac0ab25f4f2691c5fed035b5e37db4fe97fb967`

---

## 1. Owner Decisions Recorded (D1–D10)

| # | Decision | Final Choice |
| --- | --- | --- |
| D1 | Target phone & Android version | Samsung Galaxy S24 Ultra (`SM-S928B`), Android 17 / One UI 9.0 |
| D2 | Minimum Android version | Android 8.0 (`minSdk = 26`) |
| D3 | Distribution / installation | Personally signed release APK (no Play Store); keystore kept outside repo |
| D4 | Exact-alarm strategy | `AlarmManager.setAlarmClock()` with approximate fallback + visible label |
| D5 | Offline JSON Export / Import | **Approved (Yes)** — local Android file picker (`TaskJsonBackup`, `schemaVersion = 1`) |
| D6 | Lock-screen privacy default (S5) | **Approved (Yes)** — `VISIBILITY_PRIVATE` showing `"Task reminder"` until unlocked |
| D7 | Optional App Lock (S10) | **Approved (Yes)** — off by default (`BiometricPrompt` + device-credential fallback + optional `FLAG_SECURE`) |
| D8 | Date-only reminder default time | `9:00 AM` local time (configurable in Settings) |
| D9 | Extended repeat rules | **Approved (Yes)** — Daily, Selected weekdays, Weekly, Monthly, Every N days, optional end date |
| D10 | Repository licence | MIT License (`LICENSE`), with SIL OFL 1.1 notice for bundled Inter variable font |

---

## 2. Security & Privacy Verification (S1–S11)

| # | Requirement | Enforcement & Evidence | Status |
| --- | --- | --- | --- |
| **S1** | Truly offline (no `INTERNET` or `ACCESS_NETWORK_STATE`) | `AndroidManifest.xml` strips `INTERNET` & `ACCESS_NETWORK_STATE` via `tools:node="remove"`. Gradle tasks `verifyMergedManifestDebug` & `verifyMergedManifestRelease` fail the build if any forbidden permission (`INTERNET`, `ACCESS_NETWORK_STATE`, SMS, Contacts, Location, Microphone) appears. `aapt2 dump permissions app-release.apk` lists only: `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `USE_BIOMETRIC`, `USE_FINGERPRINT`, and `com.smlist.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. | **PASS** |
| **S2** | No cloud backup or device transfer | `android:allowBackup="false"`, `android:dataExtractionRules="@xml/data_extraction_rules"` (excludes `root`, `file`, `database`, `sharedpref`, `external` for both `cloud-backup` and `device-transfer`), and `android:fullBackupContent="@xml/backup_rules"` (same exclusions for Android 8–11). Enforced automatically by `VerifyMergedManifestTask`. | **PASS** |
| **S3** | Other apps cannot trigger actions | All 10 `PendingIntent` call sites (`ReminderAlarmScheduler`, `ReminderNotificationHelper`, `SmsListWidgetUpdater`) use `FLAG_UPDATE_CURRENT \| FLAG_IMMUTABLE` with explicit target components; zero `FLAG_MUTABLE` usages. Expanded widget uses API 31+ `RemoteCollectionItems` + `RemoteResponse.fromPendingIntent`. `VerifyMergedManifestTask` and `SmsListSecurityTest.s3OnlyLauncherActivityAndWidgetProvidersAreExported` verify that only `MainActivity` and the 3 `*WidgetProvider`s are exported (`SnoozeActivity`, 4 internal receivers, and `FileProvider` are all `exported="false"`). | **PASS** |
| **S4** | Actions are validated & idempotent | `ReminderActionReceiver` and `WidgetActionReceiver` pass explicit task/occurrence/reminder IDs, re-read Room, ignore unknown/stale/completed rows, cancel pending alarms & notifications, and are idempotent on duplicate taps. Verified by `SmsListReminderTest.completingTaskCancelsPendingRemindersAndSurvivesDuplicateCompletion` and `SmsListReminderTest.widgetDoneCompletesTaskCancelsReminderAndIsIdempotentOnDoubleTap`. | **PASS** |
| **S5** | Lock-screen privacy (D6) | Default `lockScreenPrivate = true`. `ReminderNotificationHelper.buildTaskReminderNotification` attaches `VISIBILITY_PRIVATE` + a `publicVersion` displaying `"Task reminder"` with no task title. Verified by `SmsListSecurityTest.s5NotificationChannelsEnforcePrivateLockScreenAndSilentQuietHours`. | **PASS** |
| **S6** | Safe links in notes (no `WebView`) | `SafeLinkParser` allows only `http`, `https`, `mailto`, and `tel` schemes; `javascript:`, `intent:`, `file:`, `content:` stay plain text. Zero `WebView` references in codebase. Verified by `SafeLinkParserTest` (3 unit tests). | **PASS** |
| **S7** | Safe custom audio | `CustomAudioImporter` accepts `audio/*` only, caps copies at 10 MB into app-private `files/sounds/`, validates real playback via `MediaPlayer.prepare()`, exposes via non-exported `FileProvider` (`file_paths.xml` restricted to `sounds/`), and falls back to bundled `smlist_chime.wav` with a visible message. Verified by `SmsListSecurityTest.s7CustomAudioImporterValidatesMimeFallbackAndFileProviderUri`. | **PASS** |
| **S8** | No task text in logs | Source scan confirms 0 `Log.*`, `println`, or `print(` calls in `android/app/src/main/java`. `proguard-rules.pro` strips `android.util.Log.v/d/i/isLoggable` under R8. Live `adb logcat --pid` check on Galaxy S24 Ultra running `v1.0.0` confirmed `0` task-text leaks. | **PASS** |
| **S9** | Release build hardening | `isMinifyEnabled = true`, `isShrinkResources = true`, `isDebuggable = false`, `usesCleartextTraffic="false"`, R8 mapping generated (`mapping.txt` exists). `aapt2 dump badging` confirms `application-debuggable` absent; `apksigner verify --print-certs` confirms personal release signature; `.gitignore` excludes `*.jks`, `*.keystore`, `local.properties`. | **PASS** |
| **S10** | Optional App Lock & Recents privacy (D7) | `AppLockHelper` (`BiometricPrompt` with `BIOMETRIC_STRONG \| BIOMETRIC_WEAK \| DEVICE_CREDENTIAL` fallback), `AppLockGateScreen` (re-locks on `ON_STOP`), and `FLAG_SECURE` toggle for Recent Apps. Both default to `false`. Verified by `SmsListSecurityTest.s10AppLockAndHideInRecentsDefaultOff` and `SmsListUiTest.appLockGateScreenShowsLockPromptAndTriggersUnlock`. | **PASS** |
| **S11** | Data at rest | Room database (`sms_list.db`), DataStore preferences, and copied reminder tones live strictly inside Android File-Based Encrypted app-private storage (`filesDir` / `databases/`). | **PASS** |

---

## 3. Automated Test Summary

### JVM Unit Tests — **48 / 48 passed (0 failed)**
Run via `.\gradlew.bat test --no-daemon`:

| Test Suite | Tests | Scope |
| --- | ---: | --- |
| `LocalWallClockResolverTest` | 3 | DST spring-forward, DST fall-back, timezone wall-clock consistency |
| `NextTaskOrdererTest` | 7 | Eligibility, single manual pin, future-start protection, 1-hour imminent start window, unknown estimate fallback, importance/overdue/deadline/creation tie-breaks, plain-English reasons |
| `ProgressCalculatorTest` | 3 | Weekly Mon–Sun aggregation, single-task deduplication, reopen correction |
| `QuietHoursAndSnoozeTest` | 3 | Same-day & overnight quiet windows, snooze presets/custom, past-deadline warning |
| `RecurrenceEngineTest` | 4 | Daily, selected weekdays, monthly, every-N-days, end dates, idempotent materialization |
| `ReminderPlannerTest` | 3 | Start/deadline/advance/custom anchors, D8 9:00 AM date-only default, validation |
| `RescheduleAndConflictTest` | 3 | Start–deadline offset preservation, estimate-fit & overlap conflict warnings |
| `SafeLinkParserTest` | 3 | S6 allowed (`http/https/mailto/tel`) vs blocked (`javascript/intent/file/content`) schemes |
| `SmLogoGeometryTest` | 3 | Canonical `SM / List` path data & animation timings |
| `StableIdAndConvertersTest` | 2 | Stable UUIDs & Room enum converters |
| `TaskFilterTest` | 3 | Title/notes search, importance & category/Uncategorized filtering |
| `TaskJsonBackupTest` | 3 | D5 JSON v1 round-trip, soft-deleted omission, malformed/wrong-version rejection |
| `TaskScheduleValidatorTest` | 6 | Nonblank title, deadline > start validation, date-only end-of-day overdue rule |
| `WidgetSnapshotBuilderTest` | 2 | Compact/Wide/Expanded states, empty & upcoming widget snapshots |

### Android Instrumented Tests — **25 / 25 passed (0 failed)**
Run on Android 17 emulator (`Medium_Phone_API_37.0`, API 37) via `.\gradlew.bat connectedDebugAndroidTest --no-daemon`, plus full Android Lint (`.\gradlew.bat check --no-daemon` — **0 lint errors**):

| Test Suite | Tests | Scope |
| --- | ---: | --- |
| `SmsListDatabaseTest` | 4 | Exported schema v1 migration & reopen preservation, category-delete → Uncategorized + task-delete cascade, unique recurring `(seriesId, occurrenceDateIso)` index, full DB wipe + JSON export/import restore with category collision remapping |
| `SmsListReminderTest` | 6 | Deep-Doze (`deviceidle force-idle`) exact alarm delivery, boot reconciliation into `AlarmManager`, completion cancelling reminders + duplicate-tap idempotency, Undo restoring only future reminders, two-step crash-safe deletion purge on launch, widget Done idempotency |
| `SmsListUiTest` | 9 | Editor deadline-before-start error, recurring occurrence-vs-series delete dialog, Today imminent-first & grouped overdue series, Reminders setup distinct states, Progress history & Reopen, Settings appearance/lock/backup controls, Today usability at 2.0× largest font scale, App Lock gate UI, Calendar TalkBack labels |
| `SmsListSecurityTest` | 4 | S3 exported component lockdown (`PackageManager`), S5 `VISIBILITY_PRIVATE` + `"Task reminder"` public notification & silent quiet channel, S7 `CustomAudioImporter` MIME rejection / missing-file fallback / `FileProvider` WAV validation, S10 App Lock & Recents privacy defaults |
| `SmsListSoakTest` | 2 | Full 7-day daily-usage soak test (recurrence, missed overdue separation, next-task ordering, rescheduling gap preservation, past-deadline snooze warning, timezone wall-clock shifts, Mon–Sun progress counts, full JSON export/restore) + notification channel version rotation deleting superseded channels while keeping quiet hours silent |

---

## 4. `SPEC.md` Acceptance Criteria Audit

| Acceptance Criterion | Status | Evidence |
| --- | --- | --- |
| Quick Capture, full editing, notes, categories, filtering, calendar, history work offline | **Verified** | Unit + Compose UI tests + real S24 Ultra checks (Blocks 2–4, 7) |
| Ordering covers future starts, unknown estimates, overdue tasks, imminent deadlines, manual pins | **Verified** | `NextTaskOrdererTest` (7/7) + `SmsListUiTest` + S24 Ultra check |
| Recurrences remain independent across completion, editing, deletion, missed days | **Verified** | `RecurrenceEngineTest` + `SmsListDatabaseTest` + `SmsListUiTest` |
| Notification Done & Snooze target exact occurrence without opening main task list | **Verified** | `SmsListReminderTest` + `ReminderActionReceiver` + S24 Ultra check |
| Snooze preserves deadlines; custom rejects past; quiet hours suppress sound/vibration | **Verified** | `QuietHoursAndSnoozeTest` + `SmsListSecurityTest` (quiet channel verified silent) |
| Edit/delete/complete/Undo update notifications, widgets, history, counts | **Verified** | `SmsListReminderTest` + `ProgressCalculatorTest` + `SmsListWidgetUpdater` |
| Process death, restart/unlock, permission denial, Doze/power-saving, clock/TZ changes | **Verified** | `AlarmRestoreReceiver`, `LocalWallClockResolverTest`, deep-Doze emulator test, S24 Ultra battery guide |
| Sound selection survives moved source file; failure paths visible | **Verified** | `CustomAudioImporter` copies into `files/sounds/` + `SmsListSecurityTest` (S7) |
| Light/dark/system themes, large text (2.0×), screen-reader labels, long titles | **Verified** | `SmsListUiTest` (2.0× font scale + TalkBack labels) + live S24 Ultra accessibility dump |
| Widget resizing, empty state, upcoming tasks, duplicate taps, live updates | **Verified** | `WidgetSnapshotBuilderTest` + `SmsListReminderTest` + S24 Ultra launcher check (Block 8) |
| Database migration preserves data; offline session performs zero network calls | **Verified** | `SmsListDatabaseTest` + S1 zero network permissions + in-place APK upgrades (v1 → v11) |
| Security S1–S11 verified | **Verified** | Section 2 above — all 11 items passed |
| Deleting a task and killing app during Undo leaves no half-deleted data | **Verified** | `SmsListReminderTest.twoStepDeleteCrashRecoveryPurgesSoftDeletedTaskAndOrphanedSeries` |
| Release APK upgrade over Block 9 preserves tasks | **Verified** | Upgraded Galaxy S24 Ultra cleanly in place to `1.0.0` (`versionCode = 12`); live unlocked UI dump confirmed existing user tasks preserved on Today, `POST_NOTIFICATIONS` granted, `SCHEDULE_EXACT_ALARM` allowed, and `deviceidle` battery whitelist active |
| 7-day lifecycle soak & channel rotation | **Verified** | `SmsListSoakTest` (2/2 passed on Android 17 emulator); ready for ongoing daily use on Galaxy S24 Ultra |
