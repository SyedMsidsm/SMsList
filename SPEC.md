# Sms List — product specification

Version 1.0 · 6 December 2026 · Status: planning and design

## Objective and boundary

An Android task app for personal use that recommends what to do first and delivers notifications with a noticeable sound. All functionality and task data remain on the phone. No account or internet connection is required.

The owner explicitly requested planning and design before implementation. This repository contains those deliverables and an interactive design prototype. It does not contain a production Android application or APK. Publishing this repository does not authorize starting the Android build.

The app name is **Sms List**. The name does not imply SMS reading, sending, or SMS permissions.

## Confirmed features

| Area | Requirements |
| --- | --- |
| Capture | Save a task using only its title; fill in details later |
| Details | Notes and links, category, High/Medium/Low importance, optional duration estimate |
| Schedule | Separate optional start time and deadline; repeating tasks |
| Prioritization | Automatic next-task recommendation with explanation; manual move-to-top override |
| Organisation | Today, all tasks, calendar/day agenda, search and category/importance filters |
| Missed work | Overdue section with explicit rescheduling |
| Reminders | Noticeable notification sound; built-in tone or audio chosen from the phone; advance reminders |
| Actions | Mark done from notifications; snooze using presets or a custom duration/date/time |
| Quiet hours | Configurable quiet window that silences sound and vibration |
| History | Completed-task history and weekly progress |
| Recovery | Undo accidental completion or deletion |
| Widgets | Next task and completion action on the Android home screen |
| Appearance | Light, dark, and follow-device themes |
| Data | Entirely offline; no account, sync, backup, or restore |

Reminder setup/status checking, a sound-test action, and schedule-conflict warnings were incorporated when the owner authorized closing reliability gaps.

## Explicit exclusions

- Subtasks.
- Focus/Pomodoro timer.
- Backup and restore.
- Morning task-summary notification.
- Automatic repeated follow-up reminders for unfinished tasks.
- A Skip once action for recurring tasks.
- Cloud accounts and synchronization.

Suggested but not approved: In progress status, a time-available filter, blocked/waiting status, bulk rescheduling, task duplication, Recently deleted, and a separate private-notifications feature. Do not silently add these. Normal Android lock-screen privacy settings still apply.

## Task model

Persist a stable task identifier, title, notes, category reference, importance, optional estimate, optional start and deadline, reminder rules, creation/update times, completion time, and pin state. A recurring series has a separate stable identity and schedule; its occurrences have individual identifiers, dates, and completion state.

A reminder targets a specific task occurrence and carries its own identity, trigger time, reference point, delivery state, and any snooze override. A stale action must never operate on the next recurring occurrence.

Quick Capture requires only a nonblank title. Dates and reminders are not invented. Missing duration means unknown. Uncategorized tasks remain accessible. Deleting a category moves its tasks to Uncategorized instead of deleting them.

## Next-task ordering

1. Eligible tasks are unfinished and have no start time or a start time that has arrived.
2. An eligible manually pinned task comes first. Only one task is pinned; pinning another replaces the previous pin. Completion or unpinning clears it.
3. Upcoming deadlines whose latest sensible start is within one hour come next. Calculate latest start as deadline minus estimated duration; if the estimate is unknown, use the deadline alone. Sort these by earliest latest-start time, then importance.
4. Sort the rest by importance, overdue status, earliest deadline (undated last), then oldest creation time.
5. Display a human-readable reason, such as “Needs 45 minutes; due at 6 PM.”

Old low-importance overdue work must not indefinitely block an approaching deadline. Tasks with future start times remain visible as upcoming and are not presented as ready. Pinning does not silently change a start time. No online AI service is required for these rules.

The design prototype demonstrates this hierarchy with sample data; its simplified recommendation function is not the production ordering implementation.

## Scheduling rules

- Start means available to begin; deadline means finish by. Either can be absent.
- Reject a deadline earlier than or equal to a specified start time; offer a clear correction.
- A date-only deadline becomes overdue after that local calendar day ends. Undated tasks never become overdue merely because they are old.
- Warn about overlapping planned work and estimates that cannot fit before a deadline. Do not automatically move tasks.
- Rescheduling changes the plan. When moving a deadline with a scheduled start, preserve their offset and show both resulting times before confirmation.
- Ordinary task schedules use local wall-clock time. Duration-based snooze uses elapsed time. Recalculate future reminders when device time or timezone changes.
- A repeated local time must generate one occurrence, not two. For a nonexistent time during a clock change, use the next valid local instant. Persist occurrence identity to prevent duplicates.

## Repeating tasks

Support daily, selected weekdays, and weekly schedules. Completing an occurrence does not complete the series or delete its next occurrence.

Schedule edits apply to future occurrences, preserving completed history and earlier unfinished occurrences. The UI must identify whether a destructive action affects one occurrence or stops future occurrences. There is no Skip once action.

Missed occurrences stay unfinished and are grouped under their series in Overdue. Today's occurrence remains separate on Today. Grouping must not mark missed tasks completed or skipped. Notification and widget actions reference occurrence IDs.

## Reminder behavior

- A reminder states its anchor: start, deadline, or custom date/time. Validate that the referenced start/deadline exists.
- Support configurable advance time, a reminder at the chosen anchor, and a custom time. Deliver only explicitly configured reminders.
- Preset snooze durations include 5, 10, and 30 minutes; a 1-hour preset is also shown in the design. Permit a custom duration or any future date/time.
- Snooze replaces the next reminder for that occurrence without moving the task deadline. Show the snoozed-until time and a warning when it is after the deadline.
- Quiet hours silence sound and vibration, including snoozed reminders. Notifications can appear silently. Do not replay a catch-up sound burst when the window ends.
- Completion/deletion cancels pending reminders and clears obsolete notifications. Editing replaces obsolete schedules. Repeated actions are idempotent.
- Undo restores the prior task state and appropriate future reminders without replaying sounds already delivered.
- Restore future schedules after restart/unlock and reconcile them after permission or clock changes. While powered off or force-stopped, delivery cannot be guaranteed; show missed work after the app resumes without an unsolicited series of catch-up alerts.

## Android permissions and sound

Request notification permission in the context of enabling reminders, not as a barrier to using tasks. Show notification permission, precise-timing access, and sound configuration as distinct states.

Use Android-supported scheduling for user-selected reminders. Precise timing may need Alarms & reminders access. If denied, label delivery as approximate rather than claiming precision. The implementation must confirm API and distribution-policy eligibility before selecting the exact-alarm permission strategy.

Offer a noticeable built-in sound and native audio selection. Retain a stable, local copy of chosen audio, validate playback, and explain any fallback to a built-in tone. Android notification channels, notification volume, Do Not Disturb, and user settings remain authoritative. Never silently override them. A Test reminder action helps verify actual delivery and sound on the target device.

The app does not need contacts, SMS, location, microphone, or internet permissions for the approved feature set. Access only the selected audio file through Android's picker.

## Completion, Undo, and reporting

Completion is recorded once per occurrence with its actual completion time. The app, notification, and widget update from the same stored state. Repeated taps cannot double-count it.

Weekly progress counts completions on their completion date. Reopening/Undo corrects the count. Keep historical schedule/completion information coherent when a series changes. Estimated duration must never be reported as measured work time.

Provide immediate visible Undo after completion and deletion. The UI prototype uses a brief snackbar; its current 9-second duration is a design starting point and should respect Android accessibility timing recommendations during implementation. Recently deleted is not included.

## UI/UX and widgets

See [design handoff](docs/DESIGN.md) and the prototype's Design notes section for full journeys and tokens.

Main navigation: Today, Tasks, Calendar, Progress. Settings is accessible from the top bar. The + action opens Quick Capture. Task details contains notes, schedule, importance, pin, edit, delete, snooze, and completion.

Widgets have compact (2 × 2), wide (4 × 2), and expanded (4 × 4) designs, in both themes. Grid sizes are examples; layouts must adapt to launcher bounds. Compact emphasizes the next task and Done; wide adds deadline, estimate, and quick add; expanded shows a vertically scrollable task list. Include useful empty and upcoming states. Clicking a title opens its task; completing it updates all surfaces.

Touch targets should be at least 48 dp. Support large text, screen readers, adequate contrast, clear labels, and reduced motion. Widgets remain stable between updates; the motion showcase does not imply continuously animated launcher widgets.

## Storage and technical direction

Recommended implementation: native Kotlin, Jetpack Compose, a local Room database as the authoritative task store, DataStore for simple preferences, Android scheduling/notification APIs, and native app widgets. Choose supported dependency versions at build time.

Use transactions and stable IDs for task/occurrence/reminder changes. Reconcile scheduled reminders from stored desired state if a process interruption occurs between saving and scheduling. Validate database migrations; never silently erase task data to recover from a migration failure.

No app account, telemetry upload, or sync backend is required. Exclude task data from OS automatic backup and applicable transfer rules. Closing/restarting/updating the app must preserve tasks. Uninstalling or clearing app data removes them because backup was declined.

## Acceptance criteria for the future Android build

- Quick Capture, full editing, notes, categories, filtering, calendar, and history work offline.
- Ordering covers future starts, unknown estimates, overdue tasks, imminent deadlines, and manual pins.
- Recurrences remain independent across completion, editing, deletion, and missed days.
- Notification Done and Snooze target the correct occurrence and work without opening the main task list.
- Snooze preserves deadlines; custom times reject the past; quiet hours suppress sound/vibration.
- Edit/delete/complete/Undo correctly update notifications, widgets, history, and counts.
- App closure, process death, restart/unlock, permission denial/revocation, power-saving restrictions, clock changes, and timezone changes are tested.
- Sound selection remains usable when the original source file moves; failure paths are visible.
- Light/dark/system themes, large text, screen-reader labels, long titles, and small devices remain usable.
- Widget resizing, empty state, upcoming tasks, duplicate taps, and updates are tested on actual launchers.
- Database migration preserves data. A genuinely offline session performs no app network calls.

The phone model/Android version, minimum supported OS version, final distribution/signing method, and visual approval remain pre-build decisions. The specification cannot replace real-device notification testing.

## References

- [Android local data architecture](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Alarm scheduling](https://developer.android.com/develop/background-work/services/alarms)
- [Notification channels](https://developer.android.com/develop/ui/compose/notifications/channels)
- [Notification permission](https://developer.android.com/develop/ui/compose/notifications/notification-permission)
- [Stopped app behavior](https://developer.android.com/about/versions/15/behavior-changes-all#stopped-state)
- [Backup configuration](https://developer.android.com/identity/data/autobackup)
- [Widget quality](https://developer.android.com/docs/quality-guidelines/widget-quality)
- [Accessible controls](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
