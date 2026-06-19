# Phase 1 Data Model: Battery-Triggered Auto Charging Controller

**Date**: 2026-06-19
**Plan**: [plan.md](plan.md) | **Research**: [research.md](research.md) | **Spec**: [spec.md](spec.md)

The app is single-user, single-device, single-charger. Models below describe the
in-memory shapes (Kotlin), their persistence target, and validation rules. No multi-row
configuration model is needed.

---

## 1. `MonitoringConfig`

The persisted non-secret configuration that drives the monitor loop.

| Field                  | Type             | Default | Persisted in           | Validation                                          |
|------------------------|------------------|---------|------------------------|-----------------------------------------------------|
| `enabled`              | `Boolean`        | `false` | DataStore              | —                                                   |
| `lowThreshold`         | `Int` (percent)  | `20`    | DataStore              | `1 ≤ lowThreshold ≤ 99` AND `lowThreshold < highThreshold` |
| `highThreshold`        | `Int` (percent)  | `80`    | DataStore              | `1 ≤ highThreshold ≤ 99` AND `lowThreshold < highThreshold` |
| `chargingPointUrl`     | `String?`        | `null`  | DataStore              | When non-null: well-formed `https://` URL, no path-traversal |
| `lastObservedPercent`  | `Int?`           | `null`  | DataStore              | When non-null: `0 ≤ p ≤ 100`                        |
| `latchState`           | `LatchState`     | `Unknown` | DataStore (as string) | One of the four enum values                         |

**Invariants**:

- `enabled = true` requires `chargingPointUrl != null` AND a non-empty API key in
  `SecretRepository`. The UI enforces this by disabling the switch when either is
  missing; the service double-checks on `onStartCommand` and stops itself if violated.
- `lowThreshold < highThreshold` is enforced both at the UI input layer and at the
  DataStore write boundary (any direct write that violates it is rejected).

**Source of truth**: a `Flow<MonitoringConfig>` exposed by `ConfigRepository`. The UI
collects it; the service collects it. Both react to changes immediately, satisfying
FR-017 (no restart required to apply new thresholds).

---

## 2. `LatchState`

The persisted state of the decision-engine latch (see research §3).

```kotlin
sealed interface LatchState {
    object Unknown : LatchState
    object BelowLow : LatchState
    object BetweenThresholds : LatchState
    object AboveHigh : LatchState
}
```

**Persistence**: serialized as one of the four strings `"UNKNOWN"`, `"BELOW_LOW"`,
`"BETWEEN"`, `"ABOVE_HIGH"` in DataStore.

**Transitions** (from research §3):

| From               | Sample condition          | To                  | Side effect           |
|--------------------|---------------------------|---------------------|-----------------------|
| `Unknown`          | `p < low`                 | `BelowLow`          | `StartCharging`       |
| `Unknown`          | `low ≤ p ≤ high`          | `BetweenThresholds` | —                     |
| `Unknown`          | `p > high`                | `AboveHigh`         | —                     |
| `BelowLow`         | `p < low`                 | `BelowLow`          | —                     |
| `BelowLow`         | `p ≥ low`                 | `BetweenThresholds` | —                     |
| `BetweenThresholds`| `p < low`                 | `BelowLow`          | `StartCharging`       |
| `BetweenThresholds`| `low ≤ p ≤ high`          | `BetweenThresholds` | —                     |
| `BetweenThresholds`| `p > high`                | `AboveHigh`         | `StopCharging`        |
| `AboveHigh`        | `p > high`                | `AboveHigh`         | —                     |
| `AboveHigh`        | `p ≤ high`                | `BetweenThresholds` | —                     |

`Unknown` MUST be reset to `Unknown` whenever the user changes either threshold or
toggles `enabled` from `false` → `true`, to honor the spec edge case that flipping the
switch ON does not assume the charger's current state.

---

## 3. `BatterySample`

The decision-engine input.

| Field         | Type     | Notes                                              |
|---------------|----------|----------------------------------------------------|
| `percent`     | `Int`    | `0..100`, derived from `EXTRA_LEVEL * 100 / EXTRA_SCALE` |
| `timestampMs` | `Long`   | Wall-clock epoch ms (injected `Clock` in tests)    |

Not persisted. Only `lastObservedPercent` is kept.

---

## 4. `ChargingAction`

The decision-engine output.

```kotlin
sealed interface ChargingAction {
    object None : ChargingAction
    data class Start(val triggerPercent: Int) : ChargingAction
    data class Stop(val triggerPercent: Int) : ChargingAction
}
```

Not persisted. Consumed by the service, which then dispatches to
`ChargingPointClient`.

---

## 5. `Decision`

The composite return of `ChargingDecisionEngine.decide(...)`.

```kotlin
data class Decision(
    val action: ChargingAction,
    val newLatch: LatchState
)
```

Two-field tuple so the service can persist `newLatch` **before** acting on `action`
(see research §8 — persist-before-dispatch is what guarantees no duplicate calls on
process death).

---

## 6. `ChargingPointCredentials`

Conceptual entity. Physically split across two stores so the secret is isolated.

| Field      | Type      | Persisted in                  | Notes                                         |
|------------|-----------|-------------------------------|-----------------------------------------------|
| `baseUrl`  | `String?` | DataStore (`MonitoringConfig.chargingPointUrl`) | Plain text; required `https://` scheme |
| `apiKey`   | `String?` | EncryptedSharedPreferences (Keystore-backed) | Treated as a secret; masked in UI; never logged |

The `SecretRepository` exposes:

- `suspend fun apiKey(): String?` — read on demand
- `suspend fun setApiKey(value: String?)` — write or clear
- `suspend fun hasApiKey(): Boolean` — for UI gating without exposing the value

---

## 7. `ChargingActionEvent` (action log)

Persisted in Room, table `charging_action_event`, bounded at 100 rows.

| Field         | Type           | Nullable | Notes                                            |
|---------------|----------------|----------|--------------------------------------------------|
| `id`          | `Long`         | no       | autoincrement primary key                         |
| `timestampMs` | `Long`         | no       | when the attempt was issued                       |
| `action`      | `ActionType`   | no       | `START` / `STOP` (stored as TEXT)                 |
| `triggerPct`  | `Int`          | no       | battery percent that caused the attempt           |
| `outcome`     | `OutcomeType`  | no       | `SUCCESS` / `FAILURE` (stored as TEXT)            |
| `failureCode` | `FailureCode?` | yes      | non-null only on `FAILURE`; see enum below        |
| `httpStatus`  | `Int?`         | yes      | non-null only when an HTTP response arrived       |

```kotlin
enum class ActionType { START, STOP }
enum class OutcomeType { SUCCESS, FAILURE }
enum class FailureCode {
    NETWORK_UNREACHABLE,    // no transport — DNS, no route, refused
    TIMEOUT,                // read or call timeout
    UNAUTHORIZED,           // 401 / 403
    CLIENT_ERROR,           // any other 4xx
    SERVER_ERROR,           // 5xx
    UNKNOWN
}
```

**Bound enforcement**: after each insert, the `ActionLogRepository` runs:

```sql
DELETE FROM charging_action_event
WHERE id NOT IN (
    SELECT id FROM charging_action_event
    ORDER BY id DESC
    LIMIT 100
);
```

**Exposed to UI** as a `Flow<List<ChargingActionEvent>>` (newest first, page size 100).

**Hard rule**: this table MUST NOT contain `baseUrl`, request bodies, response bodies,
header values, or anything else that could carry an API key. The columns above are the
*entire* schema.

---

## 8. `MonitoringStatus` (UI-only projection)

A view-model-built composite that the main screen renders. Not persisted; derived
each frame from `MonitoringConfig`, the foreground-service state, and the most recent
`ChargingActionEvent`.

```kotlin
data class MonitoringStatus(
    val isConfigured: Boolean,        // url + apiKey both present
    val isMonitoring: Boolean,         // service is running
    val lastObservedPercent: Int?,
    val lastEvent: ChargingActionEvent?,
    val reliabilityWarning: ReliabilityWarning?
)

sealed interface ReliabilityWarning {
    object BatteryOptimizationActive : ReliabilityWarning
    object PostNotificationsDenied : ReliabilityWarning
    object NetworkPermissionMissing : ReliabilityWarning
}
```

---

## Relationships diagram

```mermaid
classDiagram
    class MonitoringConfig {
        +Boolean enabled
        +Int lowThreshold = 20
        +Int highThreshold = 80
        +String? chargingPointUrl
        +Int? lastObservedPercent
        +LatchState latchState
    }
    class ChargingPointCredentials {
        +String? baseUrl  // mirrors MonitoringConfig.chargingPointUrl
        +String? apiKey   // secret
    }
    class LatchState {
        <<enum>>
        Unknown
        BelowLow
        BetweenThresholds
        AboveHigh
    }
    class BatterySample {
        +Int percent
        +Long timestampMs
    }
    class Decision {
        +ChargingAction action
        +LatchState newLatch
    }
    class ChargingAction {
        <<sealed>>
        None
        Start(triggerPercent)
        Stop(triggerPercent)
    }
    class ChargingActionEvent {
        +Long id
        +Long timestampMs
        +ActionType action
        +Int triggerPct
        +OutcomeType outcome
        +FailureCode? failureCode
        +Int? httpStatus
    }
    class MonitoringStatus {
        +Boolean isConfigured
        +Boolean isMonitoring
        +Int? lastObservedPercent
        +ChargingActionEvent? lastEvent
        +ReliabilityWarning? reliabilityWarning
    }

    MonitoringConfig --> LatchState
    BatterySample --> Decision : input
    MonitoringConfig --> Decision : input
    LatchState --> Decision : input
    Decision --> ChargingAction
    Decision --> LatchState : new
    ChargingAction --> ChargingActionEvent : produces (on dispatch)
    MonitoringConfig --> MonitoringStatus
    ChargingActionEvent --> MonitoringStatus
    ChargingPointCredentials --> MonitoringStatus : (presence check only)
```
