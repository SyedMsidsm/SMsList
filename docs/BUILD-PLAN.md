# Sms List — build plan in blocks

The Android build is split into blocks. Each block ends with something you can install and try on your phone. **Do not start the next block until you have checked the current one and said it works.** If a check fails, fix it inside the same block.

Rules for every block:

- Builds on the previous block; nothing is half-finished at the end of a block.
- Ships as an installable APK plus a short note: what changed, what to try. From Block 0 on, every APK is signed with **your own key**, so each block installs over the previous one without deleting your tasks.
- Automated tests for the block pass before it is handed over.
- Commit at the end of each block with a message like `Block 3: Today ordering`.
- Security items (S1–S11) and decisions (D1–D10) refer to [SPEC.md](../SPEC.md).

Status: the Android build has **not** started. Block 0 begins only when you ask for it.

---

## Block 0 — Decisions and empty app

**Needs:** D1 phone model, D2 minimum Android version, D3 install method.

**Builds**
- Android Studio project: Kotlin, Jetpack Compose, the app name and SM icon.
- Release signing key created; you store a copy of it and its passwords somewhere safe (not on the phone, not in this repository).
- Security base: no internet permission (S1), backups and device transfer turned off (S2), release hardening switches (S9).
- A build check that fails if `INTERNET` ever appears in the final manifest.

**You check**
1. Install the APK. The app opens to an empty screen with the SM icon.
2. Phone Settings → Apps → Sms List → Permissions: it lists **no permissions**.
3. You can find your backup copy of the signing key.

---

## Block 1 — Local database

**Builds**
- Room database: tasks, categories, repeating series, occurrences, reminders. Stable IDs.
- Database schema saved with each version, and a migration test.
- A temporary debug screen to add and list tasks.

**You check**
1. Add three tasks in the debug screen.
2. Close the app, swipe it away, restart the phone. The three tasks are still there.
3. Turn on airplane mode — everything still works.

---

## Block 2 — Capture, list, details, editor

**Builds**
- Quick Capture (title only), All tasks list, Task details, full editor (notes, category, importance, estimate, start, deadline).
- Validation: deadline must be after start, with a clear message.
- Safe links in notes (S6).

**You check**
1. Tap + and save a task with just a title. It appears with no date.
2. Edit it: add notes with a link `https://example.com` and with `javascript:alert(1)`. Only the first is tappable.
3. Set a deadline before the start — you see an error and cannot save.
4. Long titles and large system font still look right.

---

## Block 3 — Categories, search, Today and “Do this next”

**Builds**
- Categories (delete moves tasks to Uncategorized), search, category and importance filters.
- Today screen with the next-task recommendation and its reason, and pin (“Do first”).
- Unit tests for every ordering rule in the spec: future start, unknown estimate, overdue, deadline within the hour, pin, ties.

**You check**
1. Create: a High task due tomorrow, a Low task due in 50 minutes needing 30 minutes, and an overdue Medium task. The 50-minute one is shown first with a reason.
2. Pin another task — it moves to the top. Pin a task that starts later — it does not.
3. Delete a category — its tasks are kept as Uncategorized.

---

## Block 4 — Repeating tasks, overdue, rescheduling, calendar

**Needs:** D8 date-only reminder time, D9 extra repeat types.

**Builds**
- Daily, selected weekdays, weekly (and monthly / every N days / end date if D9 is approved).
- Overdue section grouped by series; reschedule keeps the start–deadline gap and shows both new times.
- Calendar and day agenda. Conflict warnings.
- Tests for clock changes (daylight saving) and timezone changes.

**You check**
1. Make a daily task. Complete today's — tomorrow's still appears.
2. Change the phone's date forward two days. Missed days show under Overdue, grouped, not marked done.
3. Reschedule an overdue task with a start time — you see both new times before confirming.

---

## Block 5 — Reminders and notifications

**Needs:** D4 exact-alarm strategy, D6 lock-screen privacy.

**Builds**
- Notification permission asked only when you turn on a reminder.
- Reminders at start, deadline, before them, or a custom time. Status screen for notification permission and precise timing.
- Notification with **Done** and **Snooze** (presets and custom), targeting the exact occurrence (S3, S4).
- Alarms restored after restart, time change, timezone change, and app update.
- Lock-screen privacy (S5).

**You check**
1. Set a reminder 2 minutes ahead, lock the phone. It arrives on time; the lock screen shows “Task reminder”, not the title.
2. Tap Done on the notification without opening the app. The task is completed in the app.
3. Snooze 5 minutes — the deadline is unchanged; it comes back in 5 minutes.
4. Set a reminder 10 minutes ahead and restart the phone. It still arrives.
5. Deny notification permission — the app still works and clearly says reminders are off.

---

## Block 6 — Sound, quiet hours, reliability

**Builds**
- Built-in noticeable tone, custom audio from the phone (S7), Test reminder button.
- Tone changes handled with a new channel; quiet hours use the silent channel.
- Battery-optimisation guide for your phone's brand.

**You check**
1. Pick a song from the phone, press Test reminder — you hear it. Delete or move the original file — it still plays.
2. Pick a non-audio or broken file — you get a clear message and the built-in tone is used.
3. Set quiet hours covering now. A reminder appears silently. When quiet hours end, no burst of sounds.
4. Follow the battery steps, leave the phone idle for an hour with a reminder set — it arrives.

---

## Block 7 — Completion, Undo, history, progress

**Builds**
- Complete and delete with Undo; two-step delete that survives the app being killed.
- Completed history and weekly progress, counted once per occurrence.

**You check**
1. Complete a task, tap Undo — it's back and its future reminder still works.
2. Delete a task, swipe the app away straight away, reopen — the task is gone cleanly (no ghost).
3. Tap Done twice quickly on a notification — progress counts it once.

---

## Block 8 — Home-screen widgets

**Builds**
- Compact, wide, and expanded widgets in light and dark, with empty and upcoming states.

**You check**
1. Add each widget size. Resize them — text is never cut off badly.
2. Tap Done on the widget — the app and notification update.
3. Tap a title — the task opens.

---

## Block 9 — Settings, appearance, accessibility, approved extras

**Needs:** D5 export/import, D7 app lock.

**Builds**
- Light, dark, follow-device themes. Settings screens.
- Accessibility pass: TalkBack labels, 48 dp touch targets, largest font, reduced motion.
- Only if approved: offline Export/Import to a JSON file; optional fingerprint/PIN app lock (S10).

**You check**
1. Switch themes. Turn on TalkBack and complete a task using only TalkBack.
2. Set the largest font size — every screen is still usable.
3. If approved: export, uninstall, reinstall, import — all tasks are back.

---

## Block 10 — Hardening and release

**Builds**
- Security checklist S1–S9 verified one by one and written into `docs/VERIFICATION.md`.
- Release APK signed with your key, R8 on, no task text in logs.
- Full run through the acceptance criteria in `SPEC.md`.

**You check**
1. Install the release APK over the Block 9 build. Your tasks are still there.
2. Use the app normally for one week. Note any missed or late reminder with the time.
3. Confirm the final list in `docs/VERIFICATION.md`.
