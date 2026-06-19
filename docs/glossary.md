# Project Glossary

User-visible terms used throughout the Auto Charge app. Every new user-visible
term MUST be added here before shipping (project constitution, Principle III —
User Experience Consistency).

## Terms

- **monitoring** — The act of the app watching the device's battery level and
  reacting to threshold crossings by calling the configured charging point. Either
  ON (the foreground service is running) or OFF.
- **charging point** — The user's remote, network-controllable charger. The app
  communicates with it via two user-supplied URLs: one that turns charging on,
  one that turns charging off. Each URL is hit verbatim with an HTTP GET
  (`http://` or `https://`), with an optional bearer token from the API key.
- **low threshold** — The user-set battery percentage at or below which the app
  will tell the charging point to start charging. Defaults to `20`. Range `1..99`.
- **high threshold** — The user-set battery percentage above which the app will
  tell the charging point to stop charging. Defaults to `80`. Range `1..99`. MUST
  be strictly greater than the low threshold.
- **crossing** — A transition of the battery level between two distinct integer
  percent values that straddles a threshold. Crossings — not threshold equality —
  are what trigger a start or stop call.
- **latch state** — The persisted internal record of which bracket the battery is
  currently in (`Unknown`, `BelowLow`, `BetweenThresholds`, `AboveHigh`). Prevents
  duplicate calls and survives process death.
- **action log** — The on-device, last-100-entry history of every start/stop call
  attempt the app has made. Never contains the API key or any other secret.
- **API key** — The optional user-supplied bearer token. When set, it is sent
  as `Authorization: Bearer <key>` on every request to the charging point.
  Stored encrypted in the Android Keystore-backed EncryptedSharedPreferences;
  never logged.
- **reliability banner** — The Material 3 card surfaced at the top of the main
  screen when the app is *not* exempt from Android battery optimization. Tapping
  it opens the system battery-optimization settings so the user can grant the
  exemption that keeps the monitoring foreground service running indefinitely.
- **test connection** — A user-initiated single-attempt GET from the Settings
  screen that hits the configured Start-charging URL verbatim and reports
  success or a categorized failure. Does NOT toggle the latch and is never
  retried automatically.
- **retry policy** — Up to three attempts per dispatch; backoff 5±2 s then
  15±5 s; only `5xx`, `429`, network, and timeout outcomes are retried. `401`,
  `403`, and other `4xx` outcomes fail fast.
