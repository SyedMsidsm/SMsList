# Design verification

The design was visually inspected in light and dark themes. Automated prototype checks recorded in [verification.json](../design/verification.json) passed with no JavaScript runtime errors and no horizontal overflow in the checked content containers.

Checked flows: title-only capture; pin; complete and Undo; search and empty results; preset and custom snooze without deadline changes; editor time-order validation; recurring schedule selection; delete and Undo; notification permission simulations; theme changes; widget-size selection. Responsive prototype layouts were checked at 360, 720, and 1024 px. Forty-eight individual screens were exported.

## Prototype fixes (6 December 2026)

- Address-bar values `view`, `screen` and `theme` are limited to known names, which closes a script-injection hole through crafted links.
- Category names are escaped wherever they are shown or used in buttons.
- The prototype's “Do this next” now follows the ordering in `SPEC.md` (pin only when ready, deadlines within the hour, then importance, overdue, deadline, age). Sample data still recommends the same task, so existing exports remain accurate.

These were checked in Chromium: injection links and category names no longer run code, names with quotes still work, and pin/future-start/overdue/empty cases give the expected recommendation.

## Black-and-white theme and opening screen (Block 4)

- `scripts/to_monochrome.py` converted all 253 colour values in `design.css`, `design.js` and `motion.html` to neutral greys of equal luminance; the blue accent family became `#111111` / `#F2F2F2`. A check confirmed no non-grey hex colour remains.
- The opening screen (SM, then “List” underneath) was reviewed frame by frame at 0.5, 1.15, 1.5, 2.0, 2.45 and 3.0 s. It is hidden by default, so `still=1` exports and reduced-motion users never see a stuck overlay.
- The PNG exports in `design/screens/`, the atlases and `overview.png` were **not** regenerated and still show the earlier blue design.

## Motion

Both H.264 exports are 1440 × 1080 and 24 seconds, with no audio:

- 120 fps master: 2,880 frames.
- 60 fps derivative: 1,440 frames.

The frame-difference review in [motion-verification.json](../design/motion-verification.json) identified two large spikes in the snooze card, at frame transitions 1535 and 1979. These are known digit-width/leading-digit discontinuities when switching between one- and two-digit values. The first transition was visually inspected. Do not interpret the report as a zero-discontinuity result. The other 23 cards had no large flagged spikes after the intro. This is a remaining polish limitation of the motion showcase, not an Android runtime claim.

## Not yet verified

No Android build exists. Native notification delivery, precise alarm access, Do Not Disturb behavior, persistence, recurrence execution, database migrations, actual widget placement/refresh, and real-device accessibility have not been implemented or tested. Production acceptance criteria are in `SPEC.md`.
