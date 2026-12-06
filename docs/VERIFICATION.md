# Design verification

The design was visually inspected in light and dark themes. Automated prototype checks recorded in [verification.json](../design/verification.json) passed with no JavaScript runtime errors and no horizontal overflow in the checked content containers.

Checked flows: title-only capture; pin; complete and Undo; search and empty results; preset and custom snooze without deadline changes; editor time-order validation; recurring schedule selection; delete and Undo; notification permission simulations; theme changes; widget-size selection. Responsive prototype layouts were checked at 360, 720, and 1024 px. Forty-eight individual screens were exported.

## Motion

Both H.264 exports are 1440 × 1080 and 24 seconds, with no audio:

- 120 fps master: 2,880 frames.
- 60 fps derivative: 1,440 frames.

The frame-difference review in [motion-verification.json](../design/motion-verification.json) identified two large spikes in the snooze card, at frame transitions 1535 and 1979. These are known digit-width/leading-digit discontinuities when switching between one- and two-digit values. The first transition was visually inspected. Do not interpret the report as a zero-discontinuity result. The other 23 cards had no large flagged spikes after the intro. This is a remaining polish limitation of the motion showcase, not an Android runtime claim.

## Not yet verified

No Android build exists. Native notification delivery, precise alarm access, Do Not Disturb behavior, persistence, recurrence execution, database migrations, actual widget placement/refresh, and real-device accessibility have not been implemented or tested. Production acceptance criteria are in `SPEC.md`.
