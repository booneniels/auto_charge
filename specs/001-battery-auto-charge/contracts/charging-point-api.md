# Contract: Charging-Point HTTPS API (outbound, user-configured)

**Date**: 2026-06-19
**Scope**: The contract this app sends *to* the user's charging point. The user is
responsible for either (a) running a charger that exposes exactly this shape or (b)
running a small reverse-proxy / adapter in front of their charger that does.

The contract is intentionally tiny: two endpoints, one payload shape, one auth scheme.
The app's view of the world stops at the HTTP response status code.

---

## Transport

- **Scheme**: HTTPS only. The app's `network_security_config.xml` disables cleartext
  traffic; an `http://` URL in the config will be rejected at save time with an inline
  validation message.
- **TLS**: System trust store (no certificate pinning in v1). Self-signed certs are
  not supported in v1.
- **Authentication**: `Authorization: Bearer <apiKey>` on every request. The API key
  is the value the user pasted into the charger-settings screen. The app does not
  inspect or interpret the key.
- **Content type**: `Content-Type: application/json; charset=utf-8` on the request,
  `Accept: application/json` on the request. The app ignores the response body except
  to read it for diagnostic purposes when status ≥ 400 (and only stores a coarse
  category, never the body, in the action log).
- **Timeouts**: connect 5 s, read 10 s, total call 10 s. A timeout is treated as a
  retryable failure (see "Retries" below).

---

## Endpoints

### `POST {baseUrl}/charge/start`

Tell the charging point to begin charging the device.

**Request body**:

```json
{
  "trigger_battery_percent": 18,
  "source": "auto_charge_app"
}
```

| field                      | type   | required | notes                                    |
|----------------------------|--------|----------|------------------------------------------|
| `trigger_battery_percent`  | int    | yes      | `0..100`; the device percent that fired the rule |
| `source`                   | string | yes      | constant `"auto_charge_app"` for v1      |

**Success**: any 2xx. The app considers the request handed off. The app does NOT
require any specific body shape on success and does not parse it.

**Failure**: any non-2xx. The app records the status code in the action log and
classifies it (see "Retries" below).

---

### `POST {baseUrl}/charge/stop`

Tell the charging point to stop charging the device.

**Request body**: identical shape and field semantics as `/charge/start`. The
`trigger_battery_percent` for a stop call is the device percent that fired the high-
threshold crossing (e.g., `81`).

**Success / failure**: same rules as `/charge/start`.

---

## Idempotency

The contract is **at-least-once from the app's perspective**. The app guarantees:

- Exactly one start attempt per low-threshold crossing (FR-007, FR-009).
- Exactly one stop attempt per high-threshold crossing (FR-008, FR-009).
- A retry of an attempt MAY produce two HTTP requests with identical
  `trigger_battery_percent` if the first request succeeded on the wire but the
  response was lost in transit.

**Recommendation to chargers**: treat `/charge/start` and `/charge/stop` as idempotent
state-set operations. "Start" on an already-charging session SHOULD return 2xx with no
side effect. "Stop" on an already-stopped session SHOULD return 2xx with no side
effect. The app provides no client-side request ID in v1.

---

## Retries

Status-code policy:

| Response                                          | Classification         | Retry?                          |
|---------------------------------------------------|------------------------|---------------------------------|
| Any 2xx                                            | `SUCCESS`              | n/a                             |
| 401, 403                                           | `UNAUTHORIZED`         | **no** (config problem)         |
| 408                                                | `TIMEOUT` (server-side)| yes                             |
| 429                                                | `SERVER_ERROR`         | yes                             |
| 4xx (other)                                        | `CLIENT_ERROR`         | **no** (request shape problem)  |
| 5xx                                                | `SERVER_ERROR`         | yes                             |
| Network unreachable / connection refused / DNS     | `NETWORK_UNREACHABLE`  | yes                             |
| OkHttp call timeout / read timeout                 | `TIMEOUT`              | yes                             |

Backoff (see research §7):

- Attempt 1: immediate
- Attempt 2: after ~5 s ± 2 s jitter (only if attempt 1 was a retryable failure)
- Attempt 3: after ~15 s ± 5 s jitter (only if attempt 2 was a retryable failure)
- After attempt 3 fails, the call is recorded as `FAILURE` and a user notification
  fires (FR-014, SC-007).

The latch state is NOT changed on permanent failure (see research §7).

---

## Error notification (informational)

When the final attempt fails, the app posts a notification on the `charging_failures`
channel. The notification body is built from the `FailureCode`:

| `FailureCode`           | Notification body (en-US base string)                            |
|-------------------------|------------------------------------------------------------------|
| `NETWORK_UNREACHABLE`   | "Could not reach the charging point. Check your connection."     |
| `TIMEOUT`               | "The charging point did not respond in time."                    |
| `UNAUTHORIZED`          | "The charging point rejected the API key. Update it in Settings."|
| `CLIENT_ERROR`          | "The charging point rejected the request (HTTP {status})."       |
| `SERVER_ERROR`          | "The charging point reported an error (HTTP {status})."          |
| `UNKNOWN`               | "Something went wrong contacting the charging point."            |

All strings live in `app/src/main/res/values/strings.xml` (i18n per constitution III).

---

## Contract test fixtures

The end-to-end tests use OkHttp `MockWebServer` to assert this contract. See
[../quickstart.md](../quickstart.md) for the test matrix. At minimum:

1. **Start succeeds (200)**: assert the request is `POST /charge/start` with the
   expected JSON body and bearer header; assert action log entry is `SUCCESS`.
2. **Stop succeeds (204)**: assert request shape; assert log entry is `SUCCESS`.
3. **Start fails 503 then succeeds 200 on retry**: assert two requests fired, log
   entry is `SUCCESS`.
4. **Start fails 503 three times**: assert three requests fired, log entry is
   `FAILURE` / `SERVER_ERROR`, notification posted.
5. **Start fails 401**: assert exactly ONE request fired (no retry), log entry is
   `FAILURE` / `UNAUTHORIZED`, notification posted with the "update API key" copy.
6. **No bearer leak**: assert that on any failure, neither the log entry nor the
   notification body contains the API key value.
