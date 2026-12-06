# Directions for AI coding agents (Antigravity and others)

You are building **Sms List**, an offline Android to-do app for one person (the owner). This file tells you how to work in this repository. Read it fully before doing anything, and follow it over your own defaults.

## 1. What exists today

- `SPEC.md` (v1.1) — the product specification. **The source of truth.**
- `docs/BUILD-PLAN.md` — the Android build split into **Blocks 0–10**, each with a list of things the owner checks on the phone.
- `docs/LOGO.md` — logo, icon, colours, and the logo animation timings.
- `docs/DESIGN.md` — design tokens, screens, journeys, motion.
- `design/` — an HTML/CSS/JS prototype of all 24 screens (`design/index.html`). It is a visual reference, not production code.
- `design/logo/` — the SM “Tick M” logo kit, Android icon XML, and `logo-geometry.json` (the logo's path data).
- `CHANGELOG.md` — everything done so far.

**The Android app has not been started.** There is no Gradle project yet.

**Read the sources in this order.** If two of them disagree, the higher one wins:

1. `SPEC.md`
2. `docs/BUILD-PLAN.md`
3. `docs/LOGO.md`
4. `docs/DESIGN.md`
5. The HTML prototype in `design/`
6. The PNG screenshots

The PNG screenshots in `design/screens/`, the atlases, `overview.png`, `widgets.png`, the videos and the zip in `deliverables/` are **outdated**: they show an earlier blue design. The app is **black and white**. Use the live HTML prototype, not the PNGs.

To view the prototype:

```sh
python -m http.server 8140 --bind 127.0.0.1 --directory design
```

Then open `http://127.0.0.1:8140/?view=prototype`.

## 2. How to work: one block at a time

1. Work only on the block the owner asks for. Blocks are defined in `docs/BUILD-PLAN.md`.
2. Before starting a block, check its **Needs:** line. If a decision (D1–D10 in `SPEC.md`) is unanswered, **ask the owner first** and wait. Do not guess.
3. Build the whole block. Nothing half-finished. Automated tests for the block must pass.
4. **Stop at the end of the block.** Give the owner a handover note in this format:
   - **What I built** — short, plain words, no jargon.
   - **How to install** — the exact APK path or Android Studio steps.
   - **What to check on your phone** — copy the block's “You check” list, with exact taps.
   - **Tests** — which ran and that they passed (paste the summary).
   - **Questions / decisions needed** — if any.
5. Do not start the next block until the owner says the current one works. If a check fails, fix it inside the same block.
6. The owner is building this with you and may not be an Android expert. Explain things simply. Never claim something works on a phone unless it was run on a phone or emulator.

## 3. Scope rules

- Build only what `SPEC.md` lists under **Confirmed features**.
- **Never add** anything in **Explicit exclusions**: subtasks, Pomodoro, backup/restore, morning summary, repeated follow-up reminders, Skip once, cloud accounts or sync.
- Items marked **Proposed** or **Suggested but not approved** need the owner's yes first. Examples: export/import, app lock, lock-screen privacy default, monthly repeats.
- The name “Sms List” has nothing to do with SMS. **Never request SMS, contacts, location, microphone, or internet permissions.**

## 4. Technical direction

| Area | Use |
| --- | --- |
| Language/UI | Kotlin, Jetpack Compose, Material 3 with a custom **monochrome** colour scheme |
| Storage | Room (with exported schemas and migration tests) as the single source of truth; DataStore for preferences |
| Reminders | `AlarmManager` (strategy per decision D4), `NotificationCompat`, notification channels |
| Widgets | Jetpack Glance (or classic `AppWidgetProvider`), adaptive to launcher size |
| Splash | `androidx.core:core-splashscreen` with the static SM icon |
| Tests | JUnit for ordering/recurrence/reminder logic (pure Kotlin, no Android dependencies), Room tests, Compose UI tests |

- Put the Android project in a folder named `android/` at the repo root. Keep `design/` and `docs/` untouched except for doc updates.
- Package name: ask the owner (decision with D1–D3). Suggested: `com.smlist.app`.
- Keep the ordering, recurrence and reminder-planning rules in plain Kotlin classes with thorough unit tests. The spec's rules (next-task ordering, clock changes, timezone changes, occurrence IDs) are the hardest part. Test every rule listed in `SPEC.md`.
- Choose current stable library versions at build time. Use the Gradle version catalog (`libs.versions.toml`).

**Dependency policy:**
- Do not add networking libraries (Retrofit, OkHttp, Ktor), Firebase, Crashlytics, analytics, ads, `WebView`, or anything that adds the `INTERNET` permission.
- If a library adds `INTERNET`, remove it with `tools:node="remove"`.
- Add a Gradle check that fails the build if the merged manifest contains `INTERNET` (security requirement S1).

## 5. Security requirements (from SPEC.md S1–S11): must be met

- **S1 — truly offline.** The merged manifest has no `INTERNET` or `ACCESS_NETWORK_STATE` permission, enforced by a build check.
- **S2 — no backup or transfer.** Set `android:allowBackup="false"`, plus `dataExtractionRules` that exclude everything from cloud backup and device transfer, plus `fullBackupContent` for older Android.
- **S3 — other apps can't trigger actions.**
  - Every `PendingIntent` uses `FLAG_IMMUTABLE` and an explicit component.
  - Receivers are `exported="false"`. The only exported components are the launcher activity and the widget provider.
- **S4 — actions are validated.** Notification and widget actions carry occurrence and reminder IDs. The receiver re-reads the database, ignores stale or unknown IDs, and is idempotent.
- **S5 — lock-screen privacy.** `VISIBILITY_PRIVATE` with a public “Task reminder” version, if the owner approves D6.
- **S6 — safe links.** Only `http`, `https`, `mailto` and `tel` links in notes are tappable. Everything else stays plain text. No `WebView`.
- **S7 — safe custom audio.** Accept `audio/*` only, at most 10 MB, copied into app-private storage, played back to validate it, and shared with the system via a `FileProvider`. Fall back to the built-in tone with a visible message.
- **S8 — no task text in logs.** Never log titles, notes or links. Strip debug logs in release builds.
- **S9 — release hardening.** R8 on, `debuggable=false`, `usesCleartextTraffic="false"`. The signing key and its passwords never go in the repo; `.gitignore` already covers `*.jks`, `*.keystore` and `local.properties`.

Write one test or check per item and list the results in `docs/VERIFICATION.md` (Block 10).

## 6. Design: black and white

- The whole app is black and white. Take the tokens from `docs/DESIGN.md` and `design/design.css`:
  - Light mode: primary `#111111`, canvas `#F7F7F7`, surface `#FFFFFF`.
  - Dark mode: primary `#F2F2F2`, background `#131313`, surface `#1F1F1F`.
  - Primary buttons, the + button and the SM tile invert in dark mode.
- **No colour anywhere**, including overdue and error states. These must always carry a text label or icon, never colour alone.
- Font: Inter (bundled in `design/assets/`, SIL OFL licence, which allows bundling in the app). Use `sp` units and support the largest system font.
- Accessibility: touch targets at least 48 dp, TalkBack labels on every control, respect reduced motion.

## 7. Logo, icon and opening animation

- **App icon.** Copy `design/logo/android/` into the app:
  - `ic_launcher.xml` goes in `res/mipmap-anydpi-v26/`.
  - `ic_launcher_foreground.xml` and `ic_launcher_monochrome.xml` go in `res/drawable/`.
  - `ic_launcher_background.xml` goes in `res/values/`.
  - This gives white SM on black, with themed-icon support.
- **Do not redraw the logo.** All logo files are generated by `design/logo/build_logo.py`, and `design/logo/logo-geometry.json` holds the exact path data:
  - `paths.s`, `paths.m`, `paths.tick`, `paths.stem` are the SM mark on a 256 × 256 canvas, stroke width 22, round caps and joins.
  - `wordmark` holds the “List” strokes, plus the `translateX`, `baseline` and `scale` values that place them under the mark.
- **System splash (Android 12+).** Shows the static SM icon on black, for as short a time as possible.
- **In-app opening screen (Compose), on cold start only.** Recreate the prototype's opening screen:
  1. SM draws itself.
  2. “List” writes in underneath, so it reads SM / List.
  3. It holds, then fades into Today.
- **Timings** (from `docs/LOGO.md`):

  | Part | Start | Length |
  | --- | --- | --- |
  | S | 0 ms | 520 ms |
  | M stem and diagonal | 380 ms | 340 ms |
  | Tick | 720 ms | 180 ms |
  | Right stem | 860 ms | 260 ms |
  | Pop (scale 1 → 1.07 → 1) | 900 ms | 380 ms |
  | “List” | 1050 ms | 4 strokes × 340 ms, 75 ms apart |
  | Fade out | starts ≈ 2.1 s | ends by 2.6 s |

- **How to build it in Compose:**
  - Parse each path with `PathParser().parsePathString(d).toPath()`.
  - Draw a growing segment with `PathMeasure.getSegment`, driven by an `Animatable` per stroke.
- **Rules for the animation:**
  - Reference: open `design/logo/sm-logo-animation.html` and compare side by side.
  - Reduced motion (animator duration scale 0): fade in over 200 ms instead.
  - Never loop it.
  - Never block the user for more than about 2.6 s. Tapping skips it.

## 8. Git workflow

- One branch per block: `block-0-skeleton`, `block-1-database`, and so on. Open a pull request per block and let the owner merge it after checking.
- Commit messages look like `Block 3: Today ordering and pin`.
- Never commit signing keys, passwords, `local.properties`, or build outputs.
- Never force-push to `main`.
- Update `CHANGELOG.md` at the end of every block.
- If you change the logo, edit `design/logo/build_logo.py` and re-run it. Never hand-edit the generated SVG or XML.

## 9. Never do

- Start a block without the owner asking, or start the next block before the owner confirms the current one.
- Add features, permissions or libraries that the spec doesn't allow.
- Use network calls, telemetry, crash upload, ads, or `WebView`.
- Silently delete or reset user data, for example on a failed migration. Fail visibly instead.
- Override the user's Do Not Disturb, volume or notification-channel settings.
- Claim reminders are “exact” when precise-alarm access is denied. Label them approximate.
- Treat the prototype's JavaScript logic as production logic. Implement from `SPEC.md`.
