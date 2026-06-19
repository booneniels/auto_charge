# Phase 0 Research: Battery-Triggered Auto Charging Controller

**Date**: 2026-06-19
**Plan**: [plan.md](plan.md)

This document resolves the open questions surfaced by the Technical Context. Every
"NEEDS CLARIFICATION" from the plan template has been answered below. Each entry
follows the format: **Decision → Rationale → Alternatives considered**.

---

## 1. How does the app keep monitoring the battery when not in the foreground and after being swiped away from recents?

**Decision**: Use a **long-running foreground service** (`Service` whose lifetime is
anchored by `startForeground()`), started by the UI on toggle-ON and re-started by a
`BOOT_COMPLETED` `BroadcastReceiver` on reboot. Inside `onStartCommand` the service
registers a runtime `BroadcastReceiver` for `Intent.ACTION_BATTERY_CHANGED`, evaluates
each sample through the decision core, and dispatches start/stop calls.

The service uses:

- `Service.START_STICKY` so the OS recreates it if it is killed by memory pressure
- `foregroundServiceType="specialUse"` (Android 14+) with a manifest
  `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
  android:value="battery_threshold_charging_controller"/>` declaring the use case
- An ongoing, low-importance notification on a dedicated `NotificationChannel`
- `setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)` so
  the notification appears immediately and is not deferrable

**Rationale**:

- `ACTION_BATTERY_CHANGED` CANNOT be received via a manifest-declared receiver on any
  modern Android version. It can only be received by a runtime-registered receiver in a
  process that is currently alive. A foreground service is the only sanctioned way to
  keep that process alive across foreground / background / swipe-away transitions.
- `WorkManager` is not appropriate: it cannot schedule on arbitrary battery-percent
  events. Its battery triggers (`requiresBatteryNotLow`) fire at the OS's own ~15%
  threshold and are not user-configurable.
- `JobScheduler` has the same limitation as WorkManager and adds nothing.
- `AlarmManager` can poll, but polling drains battery and still does not solve the
  process-alive problem.

**Alternatives considered**:

- *Pure WorkManager periodic worker (15-min minimum)*: too coarse to satisfy SC-002
  (2-minute background latency); also fights Doze.
- *Manifest-registered receiver for `ACTION_BATTERY_LOW` / `ACTION_BATTERY_OKAY`*: the
  thresholds are OS-defined (15% / 20%) and not configurable; spec requires user-set
  thresholds.
- *Bound service*: dies when no client is bound; useless for background operation.

**Known limit** (transparently documented to user, see UI contracts):

- OEM-specific battery managers on Xiaomi (MIUI), Huawei (EMUI), Samsung, OnePlus, etc.
  MAY kill the foreground service. The app surfaces a "monitoring health" indicator
  and links to the relevant battery-optimization-exemption settings on first run.
- During Doze deep-idle the OS may suspend the service; on the next interactive
  window or charger event the service resumes and re-evaluates immediately.

---

## 2. Why a runtime `BroadcastReceiver` for battery events instead of polling `BatteryManager`?

**Decision**: Subscribe to `ACTION_BATTERY_CHANGED` from inside the foreground service
(runtime registration). Read `BatteryManager.EXTRA_LEVEL` and
`BatteryManager.EXTRA_SCALE` from each broadcast and compute the integer percent.

**Rationale**:

- `ACTION_BATTERY_CHANGED` is a sticky broadcast emitted by the OS whenever the
  level/scale/plugged/temperature changes. It is the lowest-latency, lowest-battery
  way to learn about battery changes.
- Polling `BatteryManager.getIntProperty(BATTERY_PROPERTY_CAPACITY)` on a timer wastes
  CPU and battery and is strictly worse than the broadcast.

**Alternatives considered**:

- *Polling every N seconds*: drains battery (violates SC-006), adds latency, and gains
  nothing.
- *Listening only to `ACTION_POWER_CONNECTED` / `ACTION_POWER_DISCONNECTED`*: tells us
  *that* the charge state changed, not the percent — cannot drive threshold logic.

---

## 3. What is the decision-core algorithm? How are duplicate calls prevented?

**Decision**: A pure-Kotlin `ChargingDecisionEngine` function with the signature:

```kotlin
fun decide(
    sample: BatterySample,            // (percent: Int, timestampMs: Long)
    config: MonitoringConfig,         // (enabled: Boolean, low: Int, high: Int)
    lastState: LatchState              // sealed: Unknown | BelowLow | BetweenThresholds | AboveHigh
): Decision                            // sealed: NoAction | StartCharging | StopCharging
                                       //         each carrying the new LatchState
```

The latch state machine is the source of truth for "have we already fired for this
crossing?":

- `Unknown` → first sample after enable / boot: classifies into the right bucket but
  does NOT emit a call (rationale: spec Edge Cases — "battery already above the high
  threshold when feature is switched ON: no call until a new crossing")
  - **Exception**: if the first sample is *strictly below* `low`, emit a single
    `StartCharging` and move to `BelowLow` (spec Edge Cases — "battery already below
    the low threshold when feature is switched ON: a single start call is issued
    immediately")
- `BelowLow` → emits `StartCharging` only on entry; subsequent samples below `low`
  return `NoAction`; on the first sample `≥ low` it transitions to
  `BetweenThresholds` (no call)
- `BetweenThresholds` → emits no call. On `< low` → `BelowLow` + `StartCharging`. On
  `> high` → `AboveHigh` + `StopCharging`
- `AboveHigh` → emits `StopCharging` only on entry; subsequent samples above `high`
  return `NoAction`; on the first sample `≤ high` it transitions to
  `BetweenThresholds` (no call)

`lastState` is persisted (DataStore) so the latch survives process death.

**Rationale**:

- Models FR-007 / FR-008 / FR-009 (idempotent latching) explicitly.
- Pure function with no Android dependencies → fast, deterministic, fully unit-testable
  without Robolectric.
- Persisting `lastState` means a kill-and-restart of the service cannot emit a spurious
  duplicate call: we resume in the same bucket we left.

**Alternatives considered**:

- *Edge-detection by comparing previous vs current sample only*: fails on the
  "process killed mid-bucket" case — without persistence the engine has no memory.
- *Hysteresis-only (no latch)*: introduces ambiguity at the threshold boundary and
  risks both duplicate calls (at the threshold) and missed calls.

---

## 4. Where is configuration stored and how is the API key secured?

**Decision**:

- **Non-secret config** (`enabled`, `lowThreshold`, `highThreshold`, `chargingPointUrl`,
  `latchState`, `lastObservedPercent`): **Jetpack Preferences DataStore** in a single
  store named `auto_charge_config`. Read as a `Flow<MonitoringConfig>` so the UI and
  service observe the same source of truth and react to changes immediately
  (satisfies FR-005, FR-017).
- **Secret** (`apiKey`): **EncryptedSharedPreferences** (`androidx.security.crypto`)
  using `AES256_SIV` keys and `AES256_GCM` values, with the master key generated and
  stored in the **Android Keystore** (`MasterKey.Builder(...).setKeyScheme(AES256_GCM)`).
- The `SecretRepository` exposes a `suspend fun apiKey(): String?` and a
  `suspend fun setApiKey(value: String?)`. It deliberately does NOT expose the key as a
  Flow — read-on-demand at HTTP-dispatch time only, never cached in memory longer than
  the call.

**Rationale**:

- DataStore replaces SharedPreferences cleanly for non-secret config: it is
  transactional, type-safe, coroutine-native, and survives reboots.
- EncryptedSharedPreferences keeps the API key out of plaintext disk storage. It is
  the AndroidX-blessed wrapper around Keystore-backed Tink primitives, requires no
  custom crypto, and works on the API levels we target.
- Splitting secret and non-secret stores prevents accidental serialization of the key
  through generic config-export paths.

**Alternatives considered**:

- *SharedPreferences for everything*: fails the "no PII / secrets in plaintext"
  compliance rule for the API key.
- *Single Room database for both*: more machinery than needed for ≤ 10 scalar values;
  Room is the right choice for the action log because that is genuinely a many-row
  collection (see #5).
- *Storing the key only in memory*: violates FR-005 (persistence across restarts /
  reboots).

---

## 5. Where is the Charging Action Event log stored?

**Decision**: **Room** database with a single table `charging_action_event`, capped at
the last 100 rows by a trigger / pre-insert prune in the DAO. Schema:

| column          | type    | notes                                       |
|-----------------|---------|---------------------------------------------|
| `id`            | INTEGER | autoincrement primary key                   |
| `timestamp_ms`  | INTEGER | epoch ms when the *attempt* was issued      |
| `action`        | TEXT    | `START` / `STOP`                            |
| `trigger_pct`   | INTEGER | battery percent that caused the attempt     |
| `outcome`       | TEXT    | `SUCCESS` / `FAILURE`                       |
| `failure_code`  | TEXT?   | non-null only on `FAILURE`; coarse category |
| `http_status`   | INTEGER?| non-null only when an HTTP response arrived |

**Rationale**:

- Genuine collection data (≤ 100 rows, queried for the history UI), not a handful of
  scalars. Room is the AndroidX-standard fit.
- Cap of 100 (per spec Assumptions) implemented as a `DELETE FROM ... WHERE id NOT IN
  (SELECT id ... ORDER BY id DESC LIMIT 100)` invoked from the repository after each
  insert — keeps the table bounded without a background pruner.
- Schema deliberately omits the URL, the request/response bodies, and anything that
  could carry the API key — secrets are never written here (FR-018).

**Alternatives considered**:

- *JSON list in DataStore*: requires rewriting the whole list on every append; loses
  type-safe querying; awkward for a UI that paginates.
- *SQLite directly without Room*: more boilerplate, no schema migrations, no compile-
  time query validation.

---

## 6. What HTTP client and what does the start/stop request look like?

**Decision**: **OkHttp 4.x**, called from coroutines via the `await()` extension
(`okhttp3.Call.await()` from `coroutines-okhttp` — actually a tiny in-repo
`suspendCancellableCoroutine` wrapper to avoid an extra dependency).

- Single shared `OkHttpClient` instance, configured with:
  - `callTimeout = 10s`, `connectTimeout = 5s`, `readTimeout = 10s`
  - `retryOnConnectionFailure = false` (we own retries explicitly — see #7)
  - A custom `Interceptor` that adds `Authorization: Bearer <apiKey>` to every request
    (key fetched from `SecretRepository` at interceptor time)
  - In debug builds only: an `HttpLoggingInterceptor` at `BASIC` level (NOT `HEADERS`
    — that would leak the bearer token); release builds do not include the interceptor
- Request shape (see [contracts/charging-point-api.md](contracts/charging-point-api.md)):
  - `POST {baseUrl}/charge/start` and `POST {baseUrl}/charge/stop`
  - Body: `application/json` with `{"trigger_battery_percent": <int>, "source":
    "auto_charge_app"}`
  - Success: any 2xx; everything else is a failure
- Payloads serialized via `kotlinx-serialization-json` with a generated
  `@Serializable` data class.

**Rationale**:

- OkHttp is the de-facto Android HTTP client, battle-tested, small footprint, and the
  base that almost every other Android HTTP layer is built on. Adding Retrofit on top
  for two endpoints would be over-engineering.
- The single fixed payload shape lets us write a single contract document that any
  user's reverse-proxy / adapter can match. (The spec's assumption: the user owns
  charger config and can adapt their endpoint or an adapter to this shape.)

**Alternatives considered**:

- *Retrofit*: overkill for two endpoints; would add a second dependency and a code-gen
  step for almost no benefit.
- *Ktor client*: heavier dep graph than OkHttp on Android, no offsetting wins here.
- *HttpURLConnection*: pre-Cupcake-era API; lacks modern timeout / interceptor
  ergonomics.

---

## 7. Retry policy and failure-notification policy

**Decision**:

- **Retries**: 3 attempts (1 initial + 2 retries), exponential backoff with full jitter:
  attempt 2 after ~5 s ± 2 s, attempt 3 after ~15 s ± 5 s. Only retry on:
  network errors, 5xx responses, and 429. Do NOT retry on 4xx other than 429 (those
  indicate a bad request or bad credentials; retrying cannot fix them and would mask
  the real problem).
- **Permanent failure**: emit a system notification on a separate
  `charging_failures` `NotificationChannel` (HIGH importance) titled "Charging point
  did not respond" with a coarse reason ("network", "unauthorized",
  "charger returned error 503", "request timed out"). Tapping the notification opens
  the main screen.
- **Latch update on failure**: on permanent failure, **do not** change the latch
  state. Rationale: if we wanted to start charging and we failed, the next time the
  battery drops past the threshold we still want to try (and FR-014 says "MUST attempt
  the action again on the next threshold crossing"). The current undershoot is
  recorded in the action log so the user sees what happened.

**Rationale**:

- Bounded retries cover transient network blips without unbounded battery drain.
- Distinguishing retryable from non-retryable status codes prevents pointless retries
  on a 401.
- Latch-preservation on failure matches the spec wording exactly and avoids the bug
  where a one-off network blip permanently silences the controller.

**Alternatives considered**:

- *Infinite retry*: drains battery and never surfaces the problem to the user.
- *Retry forever in the background via WorkManager*: spec wants notification within
  30 s of the final failure (SC-007); deferred WorkManager retries can't meet that.

---

## 8. Process death / persistence guarantees

**Decision**: Every piece of state that could matter after a kill is persisted **before**
the action is taken:

| State                         | Persisted in           | Written when                          |
|-------------------------------|------------------------|---------------------------------------|
| `enabled` (switch on/off)     | DataStore              | Immediately on toggle, before service start/stop |
| `lowThreshold`, `highThreshold` | DataStore            | Immediately on save (validated first)  |
| `chargingPointUrl`            | DataStore              | Immediately on save                    |
| `apiKey`                      | EncryptedSharedPreferences | Immediately on save                |
| `latchState`                  | DataStore              | After each state transition, before HTTP dispatch (so a kill mid-HTTP doesn't replay) |
| `lastObservedPercent`         | DataStore              | After each evaluated sample            |
| Action log                    | Room                   | Once per HTTP attempt outcome          |

**Rationale**: Ordering the persist *before* the HTTP attempt means: if the process is
killed between latch-write and HTTP-call, the worst case is a missed call (which the
next sample will re-evaluate cleanly), never a duplicate.

**Alternatives considered**:

- *Persist after the HTTP call*: opens a duplicate-call window on kill.
- *In-memory state only*: violates FR-005 and breaks the spec.

---

## 9. Permissions, manifest declarations, and battery-optimization UX

**Decision**: The app declares:

- `<uses-permission android:name="android.permission.INTERNET"/>`
- `<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>`
- `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>`
  (Android 14+)
- `<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>`
- `<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>`
  (Android 13+, runtime-requested on first launch)

The first-run flow:

1. Show the main screen with the switch disabled and a one-line explanation that the
   charger needs to be configured.
2. When the user opens settings and saves a URL + API key, return to main.
3. The first time the user flips the switch ON, request `POST_NOTIFICATIONS` (if not
   granted) and offer a one-tap deep link to "battery optimization exemption"
   (`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) with copy explaining why.
   The switch turns ON regardless of the exemption choice; the app surfaces a
   persistent "reliability may be reduced" banner if the exemption was declined.

**Rationale**: The minimum permission set required by the chosen design. The
battery-optimization-exemption flow is honest about the platform reality (covers
SC-005 and FR-020).

**Alternatives considered**:

- *Hard-block the switch until exemption is granted*: hostile to users who legitimately
  want the constrained behavior.
- *Silently rely on exemption without asking*: violates Android UX guidelines and
  Play Store policy.

---

## 10. Dependency choices (justification per constitution Quality & Compliance gate)

| Dependency | Why needed | Maintainer / activity | License |
|------------|------------|-----------------------|---------|
| AndroidX Core / Lifecycle / Activity-Compose | Standard Android baselines | Google, active | Apache-2.0 |
| Jetpack Compose + Material 3 | UI framework + design system (constitution III) | Google, active | Apache-2.0 |
| Hilt | DI for testable service / repository wiring | Google, active | Apache-2.0 |
| Kotlin Coroutines + Flow | Standard concurrency + reactive data flow | JetBrains, active | Apache-2.0 |
| Jetpack DataStore (Preferences) | Type-safe, transactional kv store for config | Google, active | Apache-2.0 |
| AndroidX Security `EncryptedSharedPreferences` | Keystore-backed secret storage for API key | Google, active | Apache-2.0 |
| Jetpack Room | Bounded action-log table | Google, active | Apache-2.0 |
| OkHttp 4.x | HTTP client for start/stop calls | Square, active | Apache-2.0 |
| kotlinx-serialization-json | Type-safe JSON payload serialization | JetBrains, active | Apache-2.0 |
| Timber | Tagged structured logging with release-mode tree | Jake Wharton, active | Apache-2.0 |
| **Test only** | | | |
| JUnit 5 (`junit-jupiter`) | Unit test framework | JUnit team, active | EPL-2.0 |
| MockK | Idiomatic Kotlin mocking | mockk.io, active | Apache-2.0 |
| Turbine | Flow assertion library | Cash App, active | Apache-2.0 |
| Robolectric | JVM Android framework tests | Pivotal/Maven, active | MIT |
| OkHttp `MockWebServer` | Local HTTP server for E2E tests | Square, active | Apache-2.0 |
| AndroidX Test / Compose UI Test | Instrumented test harness | Google, active | Apache-2.0 |
| AndroidX Benchmark / Macrobenchmark | CI perf gates | Google, active | Apache-2.0 |
| **Static analysis** | | | |
| ktlint | Formatter | Pinterest, active | MIT |
| detekt | Static analysis (complexity, etc.) | detekt.dev, active | Apache-2.0 |
| Kover | Kotlin coverage | JetBrains, active | Apache-2.0 |

**Rationale**: Every entry is either a Google AndroidX library or a long-standing,
well-maintained ecosystem standard (JetBrains / Square / Pinterest). No novel or
single-maintainer-bus-factor dependencies. All permissively licensed (Apache-2.0 / MIT /
EPL-2.0); none copyleft.

**Alternatives considered**: explicit per-row above where there was a meaningful choice
(OkHttp vs Retrofit, DataStore vs SharedPreferences, Room vs JSON-in-DataStore).

---

## Open questions: **none remaining**

All technical-context items are resolved. Proceed to Phase 1.
