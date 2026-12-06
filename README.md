# Sms List

An entirely offline Android to-do app concept: know what to do next and receive a notification with a noticeable sound.

**Status: specification and UI/UX design. The Android app has not been implemented.** Implementation requires the owner's explicit instruction.

## Start here

> **Building the app with an AI agent (Antigravity etc.)?** Start with [AGENTS.md](AGENTS.md). Recent work is in [CHANGELOG.md](CHANGELOG.md).
> The design is now **black and white** with the SM “Tick M” logo. PNG screenshots below still show the earlier blue design; the HTML prototype is current.

- [Product specification](SPEC.md)
- [Build plan in checkable blocks](docs/BUILD-PLAN.md)
- [UI/UX design notes](docs/DESIGN.md)
- [Logo guide](docs/LOGO.md) / [Logo animation](design/logo/sm-logo-animation.html)
- [Verification and limitations](docs/VERIFICATION.md)
- [Interactive design source](design/index.html)
- [Light screen atlas](design/screen-atlas-light.png) / [Dark screen atlas](design/screen-atlas-dark.png)
- [Widget board](design/widgets.png)
- [60 fps motion preview](design/sms-list-motion-60fps.mp4) / [120 fps master](design/sms-list-motion-120fps.mp4)
- [Complete downloadable design archive](deliverables/Sms-List-UI-UX-Design.zip)

![Sms List design overview](design/overview.png)

## Explore the prototype

Download/clone this repository and open `design/index.html` in Chrome or Edge. Keep the adjacent assets and source files together. Alternatively:

```sh
python -m http.server 8134 --bind 127.0.0.1 --directory design
```

Open `http://127.0.0.1:8134`. GitHub's file viewer displays source, not the interactive prototype. No site has been deployed.

The prototype has 24 screens and states in both themes, three widget sizes, an interactive motion board, and design notes. Its fictional sample clock is 6 December 2026 at 5 PM. Changes reset on reload. Sound plays only after an explicit test action. No real notifications or Android widgets are installed.

## Repository contents

| Path | Contents |
| --- | --- |
| `SPEC.md` | Confirmed features, exclusions, behavior, technical direction, acceptance criteria |
| `design/` | Full HTML/CSS/JS prototype, local font, screen exports, widget board, motion videos and reports |
| `docs/` | Design handoff and verification context |
| `scripts/` | Portable motion rendering, continuity checking, and prototype verification scripts |
| `deliverables/` | Original complete design archive |

Temporary dependencies, browser profiles, raw frames, machine-specific logs, and scratch revisions are intentionally excluded. Final source and exports are included.

## Reproduce design checks

Python 3.10+ and Node.js are needed for the supplied checks. FFmpeg and FFprobe must be on PATH to encode motion exports.

```sh
python -m pip install -r scripts/requirements.txt
python -m playwright install chromium
node --check design/design.js
python scripts/verify_design.py
python scripts/render_motion.py --workers 6
python scripts/check_motion.py
```

Set `SMS_CHROME` to an existing Chrome/Chromium executable to use it instead of Playwright's installed browser. Motion rendering writes intermediate files under `work/`, which Git ignores. The 24-second master is 1440 × 1080 at 120 fps, with a 60 fps derivative.

The bundled Inter font retains its [SIL Open Font License](design/assets/Inter-LICENSE.txt). No application source license has been selected by the owner.
