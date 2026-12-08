# Lagrange

A local-first behavioral analytics app for Android, built to replace Digital Wellbeing on a personal
Pixel (Pixel 7a, Android 17).

Lagrange continuously harvests Android usage events and notification metadata into a permanent, compact on-device SQLite
ledger, then reconstructs honest behavioral episodes from it: pickups, glances, app-hop chains, rabbit holes and the
notifications that triggered them. Every
measurement carries visible coverage so incomplete days never masquerade as quiet ones.

## Principles

- **Raw events first, unlimited history.** Immutable raw ledgers, derived tables that can always be recomputed.
- **Honest measurement.** Harvest gaps, listener downtime and backfilled days are tracked explicitly; a day with a gap is
  shown as a lower bound and never compared.
- **Strictly local.** No `INTERNET`, no `ACCESS_NETWORK_STATE`, no `SYSTEM_ALERT_WINDOW`, no cloud backup.

## What's in v1

### Three tabs

| Tab | What it shows |
| --- | --- |
| **Today** | Opens on a two-ring sunburst of where the day went (categories inside, apps outside) with total screen time and your usual in the middle, a legend per category, then the distracting budget as one bar and every app used with its time and opens (tap a category or an arc to narrow the list). Below: pickups, the phone-free stretch and notifications; the session timeline and the rest of the day's details stay folded until you open them. The history icon opens earlier days. |
| **Trends** | 7D to All-Time (or custom) charts. The default chart stacks each day's screen time by category; other metrics (distracting, pickups, glances, rabbit holes…) keep the budget line, moving averages and coverage-gap shading. Tap a bar, or a row in *Day by day*, to open that day: step day by day or pick a date and see its budget, screen time, every app and its sessions, like Digital Wellbeing's history. Weekday/weekend splits and a searchable app list lead to the per-app deep dive. |
| **Settings** | Permission Health (including hibernation checks), collection stats, backups and exports, Reflection Digest settings, the logical-day rollover, and the Debug Timeline Inspector. |

### Home-screen widget

- **Widget (Jetpack Glance, Material You colours):** today's distracting time against the budget with a progress bar,
  the phone-free stretch (*since 14:05*, or the gap before the current pickup), and today's longest. Missing Usage Access shows *Grant access*, a collection gap shows
  *Coverage gap* and data older than two hours shows *As of 14:05*, each with a `≥` lower bound and no phone-free
  stretch, never a confident `0m` or *On track*. Tap to open Today. It is redrawn by the app after
  rollups, budget changes, boot and data reset; it never polls.

### Reflection digests

Optional local notifications on their own channels (`lagrange_daily_digest`, `lagrange_weekly_digest`): budget
performance against your weekday/weekend baseline, the biggest rabbit hole, the longest phone-free stretch, plus launch-pause exits where older builds recorded them. The weekly digest compares with the week before only when both weeks have at least three fully covered
days. Times and the weekday are configurable; each digest is posted at most once per logical day / ISO week, and the
schedule follows time-zone and clock changes. A third channel, `lagrange_coverage_alerts`, warns once when nothing has
been recorded for over 48 hours (Android keeps only about a week of usage events). If a harvest fails before a
digest, it says *Nothing has been recorded since …* and reports lower bounds. Digests are marked local-only (not
bridged to watches) and show only a generic line on a secure lock screen. *Send preview digest* shows what tonight's
digest would say.

### Backups and exports

All file access goes through the Storage Access Framework.

- **Automatic weekly backups** into a folder you pick once (local storage or Syncthing stays fully self-hosted; a cloud
  provider syncs the files under its own rules). The newest 8 are kept.
- **Backup bundle (`.zip`)**: an integrity-checked `VACUUM INTO` snapshot, `preferences.json`, and a manifest with
  SHA-256 checksums. Restores are validated in staging and swapped in on the next start, with a rollback copy.
- **Raw `.sqlite` export** for DuckDB, Python or DB Browser.
- **CSV bundle (`lagrange-csv-YYYYMMDD-HHmmss.zip`)**: six RFC 4180 files, `daily_summary.csv`,
  `daily_app_usage.csv`, `sessions.csv`, `session_segments.csv`, `notifications.csv` and `friction_events.csv`. Every
  instant appears both as ISO-8601 local time with its offset (resolved through `tz_history`, so travel shows the clock
  you lived) and as UTC epoch milliseconds; apps carry package, name and category. Notifications are metadata only:
  no title, text, sender or key hashes, and conversation channels are pseudonymous. Rows are streamed in pages from a
  snapshot, so large histories export in constant memory.
- **Delete / Reset data** wipes everything before the database reopens, cancels all jobs (digests included), withdraws
  posted digests, and makes the reset time a permanent import cutoff.

## Privacy

Nothing leaves the phone unless you save a file somewhere yourself. The merged release manifest requests no
`INTERNET`, `ACCESS_NETWORK_STATE` (WorkManager's is stripped) or `SYSTEM_ALERT_WINDOW` permission, which
`ManifestHardeningTest` enforces. OS cloud backup and device-to-device transfer are disabled. Notification titles,
text and senders are never stored; notification keys are hashed and conversation channel ids are pseudonymized with a
per-install key.

## Setup on Android 17 (Restricted Settings)

Sideloaded apps may need Android's Restricted Settings confirmation for optional Notification Access:

1. Install the APK and open Lagrange; grant **Usage Access** from the onboarding screen.
2. If you want notification attribution, enable **Notification Access**. If Android shows a *Restricted setting* dialog, follow the next step.
3. Open **Settings → Apps → Lagrange → ⋮ → Allow restricted settings**, confirm with your PIN, then enable Notification Access again.
4. Allow notifications if you want digests, and exempt Lagrange from battery optimization (Permission Health links to
   each screen).
5. Long-press the home screen to add the **Lagrange today** widget.

Lagrange no longer registers an Accessibility service. The old Friction controls, overlays and Focus Boost tile have
been removed to prevent conflicts with app-access security checks in payment apps. Existing usage history and backup
formats are unchanged; historical launch-pause logs remain exportable.

## Building and installing

Requires JDK 21 and the Android SDK with API 37.

```sh
./gradlew testDebugUnitTest assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Release builds are signed with a local keystore described by `~/.lagrange/keystore.properties`; keep that keystore,
since updates signed with another key require an uninstall (and lose history). When the file is absent (for example on
CI), the release build is produced unsigned. The Room schema lives in `app/schemas/` and every schema change must ship
with a tested migration: the database never falls back to destructive migration.

## Tech

Kotlin, Jetpack Compose with Material 3, Jetpack Glance, Room, WorkManager, DataStore. `minSdk 33`, `targetSdk 37`.
See [`docs/DESIGN_SPEC.md`](docs/DESIGN_SPEC.md) for the full design and [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) for
the UI design system (colour, type, motion, components). The display face, Fraunces, is bundled under the SIL Open
Font License ([`docs/licenses/Fraunces-OFL.txt`](docs/licenses/Fraunces-OFL.txt)).
