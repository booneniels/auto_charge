# Quickstart: Battery-Triggered Auto Charging Controller

**Date**: 2026-06-19
**Plan**: [plan.md](plan.md) | **Spec**: [spec.md](spec.md) | **Data model**: [data-model.md](data-model.md)

This is the **validation guide** for the feature. It is not the implementation guide —
implementation details (Kotlin code, Gradle config, manifest entries) belong in
`tasks.md` and the implementation phase. The purpose of this document is to make it
unambiguous, after implementation, *whether the feature actually works*.

---

## Prerequisites

- **Toolchain**: Android Studio (Hedgehog or newer), JDK 17, Android SDK with API 35
  platform tools, an Android device (or emulator) running API 26+. A physical device
  is required for true background-execution validation (emulators do not reliably
  model Doze / OEM battery managers).
- **Network**: a charging-point HTTPS endpoint reachable from the device, plus an API
  key. For local validation, run the project's mock charger (see "Mock charger
  fixture" below) on the same network.
- **Permissions to grant during validation**:
  - `POST_NOTIFICATIONS` (Android 13+)
  - Battery-optimization exemption for the app (offered via in-app deep link)

---

## Build and install

```bash
# from repo root
./gradlew :app:installDebug
adb shell am start -n com.autocharge.app/.ui.MainActivity
```

The first-run experience walks the user through Screen 2 (Charger Settings) before
the on/off switch becomes enabled — see [contracts/ui-contracts.md](contracts/ui-contracts.md).

---

## Mock charger fixture (for local end-to-end validation)

The instrumented tests bind an in-process OkHttp `MockWebServer` to a random port and
configure the app to point at it. For interactive testing, a small Node.js script in
`tools/mock-charger/` exposes the same contract on `https://localhost:8443` with a
self-signed cert — usage is documented in that directory's README. The contract it
implements is the one in [contracts/charging-point-api.md](contracts/charging-point-api.md).

---

## Run automated checks (CI parity)

```bash
./gradlew ktlintCheck detekt lint                 # constitution I: code quality gates
./gradlew :app:testDebugUnitTest                  # JVM unit tests (decision core, repos)
./gradlew :app:connectedDebugAndroidTest          # instrumented (Compose UI + E2E)
./gradlew koverHtmlReportDebug                    # constitution II: coverage report
./gradlew :app:benchmarkRelease                   # constitution IV: perf gates
```

Coverage gate: ≥ 85% line on new code (constitution II). The Kover report fails the
build on a regression.

---

## Per-user-story validation matrix

Each row of the matrix below maps to one user story from [spec.md](spec.md). Each
story MUST be demonstrable independently.

### US1 — Hands-free battery-bracket charging (P1, MVP)

| Step | Action                                                                 | Expected outcome                                                                                  | Spec ref       |
|------|------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------|----------------|
| 1    | With switch ON, defaults 20/80, drive battery from 25% → 19%           | Exactly one `POST /charge/start` reaches the mock charger within 10 s; bearer header present       | FR-007, SC-001 |
| 2    | Continue at 19% for two minutes (further `EXTRA_LEVEL` broadcasts)     | No additional `/charge/start` calls (latching)                                                    | FR-009, SC-003 |
| 3    | Drive battery from 75% → 81%                                           | Exactly one `POST /charge/stop` reaches the mock charger; bearer header present                   | FR-008         |
| 4    | Background the app (HOME), drive battery across the low threshold      | Start call still fires within 2 min in 95% of attempts (instrumented bench)                       | FR-006, SC-002 |
| 5    | Swipe app away from recents, drive battery across the high threshold   | Stop call still fires (foreground service + sticky restart)                                       | FR-012         |
| 6    | Toggle switch OFF, drive battery across either threshold               | No call to mock charger                                                                           | FR-010         |
| 7    | With switch previously ON, reboot device, wait 60 s after boot         | Foreground-service notification appears within 60 s; monitoring resumes                            | FR-011, SC-005 |
| 8    | Mock charger returns 503 three times                                   | Three `POST` attempts visible (backoff timings); user gets a "charger error" notification         | FR-013, FR-014, SC-007 |
| 9    | Force-kill the app process between latch-write and HTTP send (test only)| On next sample, the latch is consistent; no duplicate call ever fires                              | FR-009         |

### US2 — Configure the charging point (P1, prerequisite)

| Step | Action                                                                 | Expected outcome                                                                                  | Spec ref |
|------|------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------|----------|
| 1    | Fresh install, open the app                                            | Switch on main screen is disabled; empty-state card directs to settings                            | FR-018   |
| 2    | Enter `http://...` URL and save                                        | Inline validation error: scheme must be `https`                                                   | FR-018, charging-point-api.md (Transport) |
| 3    | Enter a valid `https://` URL and an API key, save                      | Snackbar "Charging point updated"; switch on main screen becomes enabled                          | FR-018, FR-005 |
| 4    | Clear either field via the "Clear" action                              | Switch becomes disabled again; monitoring stops if it was running                                  | FR-018   |
| 5    | Restart the app                                                        | URL is still shown; API key is shown masked; values still in use                                   | FR-005   |
| 6    | Tap "Test connection" with mock charger up                             | Inline "Success"; no entry added to the action log                                                | charging-point-api.md (UI) |
| 7    | Inspect the action log + any notification body after a deliberate failure | API key value appears nowhere                                                                  | FR-018   |

### US3 — Customize the charging bracket (P2)

| Step | Action                                                                 | Expected outcome                                                                                  | Spec ref      |
|------|------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------|---------------|
| 1    | Change low to 30 and high to 70, save                                  | Future crossings use 30/70 immediately (no app restart needed); `latchState` resets to `Unknown`   | FR-017        |
| 2    | Enter low = 80, high = 70, save                                        | Inline error: "Low must be less than high"; save blocked                                          | FR-004        |
| 3    | Enter low = 0 or 100                                                   | Inline error: "Must be between 1 and 99"; save blocked                                            | FR-004        |
| 4    | Restart app                                                            | Custom values still shown and still in use                                                        | FR-005        |

---

## Constitution-gate validation

These are not user-visible, but they MUST pass before the feature ships.

| Gate                          | How to verify                                                              | Pass condition                                  |
|-------------------------------|----------------------------------------------------------------------------|-------------------------------------------------|
| Code Quality                  | `./gradlew check`                                                          | Zero warnings, zero violations                  |
| Testing — coverage            | `./gradlew koverVerifyDebug`                                               | ≥ 85% line on new code                          |
| Testing — TDD                 | Git history of `tasks.md` work                                             | Test task commit precedes its impl task commit  |
| UX — i18n                     | `./gradlew lint` `MissingTranslation` / `HardcodedText`                     | No hardcoded user-visible strings               |
| UX — accessibility            | Manual TalkBack pass on both screens; Compose UI test `assertContentDescription` | All interactive nodes labeled              |
| UX — design system            | Visual review against Material 3 components                                | No custom drawables for primitives              |
| Performance — start-up        | `./gradlew :app:benchmarkRelease` Macrobenchmark                            | Cold start ≤ 1500 ms p95 on Pixel 5-class device|
| Performance — decision core   | Microbenchmark                                                              | ≤ 1 ms p99 per evaluation                       |
| Performance — background drain| `adb shell dumpsys batterystats` after 24 h of monitoring                  | App attribution < 2% of daily battery use       |
| Security — secrets            | `grep -r` the action log database + Timber log buffers for the test key    | Zero matches                                    |
| Security — transit            | Save an `http://` URL                                                       | Rejected at the input layer                     |
| Observability                 | Inspect `adb logcat` with the structured tag filter                         | Every threshold evaluation + every HTTP attempt visible |

---

## Known limits (set user expectations during validation)

- On Xiaomi (MIUI), Huawei (EMUI), and some Samsung devices, the OEM battery manager
  may still kill the foreground service. The first-run flow surfaces this risk and
  links the user to the manufacturer-specific settings page. This is a platform limit,
  not a defect.
- During Doze deep-idle (typically several hours of complete inactivity with the
  screen off), battery broadcasts are throttled. The next interactive window resumes
  monitoring within seconds.
- Validation step US1#9 (kill mid-HTTP) requires a debug-only hook to deterministically
  reproduce the race. The hook is excluded from release builds via `BuildConfig.DEBUG`.
