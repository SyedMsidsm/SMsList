# Sms List — design handoff

The requested `bento-ui-motion-grid` skill supplied the visual and motion vocabulary. The product uses calm cards and event-driven transitions; the separate 24-card motion study deliberately loops to demonstrate the system.

## Visual system

| Token | Value |
| --- | --- |
| Canvas | `#F7F7F7` |
| Surface | `#FFFFFF` |
| Hero | `#252525` |
| Primary accent | `#111111` (dark mode `#F2F2F2`) |
| Accent tint | `#F0F0F0` |
| Typeface | Inter variable; system fallback; tabular digits |
| Spacing | 4, 8, 12, 16, 20, 24, 32 dp |
| Radius targets | 12 dp controls, 20 dp cards, 28 dp sheets |
| Type targets | 32–34 sp screen titles; 24–28 sp hero; 16 sp body; 14 sp labels; 12 sp secondary |
| Touch areas | At least 48 × 48 dp in the Android implementation |

The whole interface is black and white (Block 4): every colour was converted to a neutral grey of the same luminance, so contrast ratios are unchanged, and the accent became near-black (near-white in dark mode). Overdue and error states are grey too, so they must always carry a text label or icon, never colour alone. Production typography must use scalable units and be tested with large text; the HTML reference is not a substitute for that testing.

## Logo

The SM “Tick M” lettermark replaces the earlier checklist icon everywhere in the prototype: sidebar, Today header, first launch, notification, and widgets. When the prototype opens, and when the first-launch screen opens, an opening screen draws the mark, writes “List” underneath (reading SM / List), and fades into the app (≈ 2.6 s, once). See [LOGO.md](LOGO.md).

## Screen inventory

1. Today
2. All tasks
3. Calendar/day agenda
4. Progress
5. Quick Capture
6. Task editor
7. Task details
8. Repeat schedule
9. Snooze
10. System notification concept
11. Overdue
12. Search and filters
13. Categories
14. Completed history
15. Settings
16. Reminder setup
17. Quiet hours
18. Appearance
19. Widget setup
20. First launch
21. Empty Today
22. Notifications off
23. Schedule conflict
24. Task completed with Undo

Each screen has a light and dark export under `design/screens/`. Some screens scroll; exports show their initial viewport. The interactive prototype exposes the remaining controls and supplementary sheets.

## Key journeys

- Capture: + → title → Save → task list; More details opens the full editor.
- Prioritise: Today → recommendation reason → task details → pin or complete.
- Remind: notification → Done, or Snooze → preset/custom time → confirmation with unchanged deadline.
- Replan: Overdue → task → Reschedule → inspect new time → confirm.
- Configure: Settings → reminder status/tone, quiet hours, appearance, or widgets.

## Motion

| Interaction | Target |
| --- | --- |
| Button response | 80–120 ms |
| Sheet/navigation | 220–320 ms; from-rest spring or soft easing |
| Completion/reflow | 260–360 ms |
| Theme | 180–240 ms gentle crossfade |
| Reduced motion | Immediate layout with minimal opacity feedback |

The deterministic showcase exposes `draw(t)` in `design/motion.html`. It uses 24 independent components, a staggered intro, spring/soft/expo helpers, and rolling digits. The stage is 1024 × 768 CSS pixels, captured at 2.8125 scale and downsampled to 1440 × 1080. Exports are 24 seconds, silent, at 120 and 60 fps.

## Widget family

- Compact 2 × 2: next task, title opens details, Done.
- Wide 4 × 2: next task, deadline, estimated duration, Done, quick add.
- Expanded 4 × 4: today list, individual completion, open-list action.
- Empty: clear all-caught-up message and Add task.

Use adaptive layouts rather than scaling text down. Final launcher grid sizes and corners vary. Verify update behavior and native accessibility during the Android build. The widget gallery is a visual/interactive preview, not a launcher implementation.

## Prototype boundaries

The design uses fictional data and a fixed demonstration clock. Sample edits reset on reload. Android permission screens and widget placement are simulated. Recurrence, ordering, stats, native pickers, and scheduling need production implementations according to `SPEC.md`; some prototype states use illustrative static data. The date-only and custom-duration requirements extend beyond the simplified HTML controls shown.

The sound test is an explicit user-triggered browser audio preview. System notification appearance is illustrative: Android owns the final rendering and sound controls.
