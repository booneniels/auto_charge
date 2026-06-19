# Contract: UI Screens & States

**Date**: 2026-06-19
**Scope**: The two screens this feature ships. Each screen MUST explicitly handle the
four-state matrix (loading, empty, error, content) per constitution III. Strings shown
below are the **source English** strings; they live in
`app/src/main/res/values/strings.xml` and route through the i18n layer.

---

## Screen 1: Main

**Route**: app entry / launcher.

### Layout (top to bottom)

1. **App bar**: title "Auto Charge"; overflow menu with "Charger settings" and
   "History".
2. **Configuration status card** (shown only when not configured):
   - Title: "Charging point not configured"
   - Body: "Add the charger URL and API key before monitoring can start."
   - Action: "Open settings" → Screen 2.
3. **Monitoring switch row**:
   - Label: "Auto charging"
   - Material 3 `Switch`. Disabled when `isConfigured = false`.
4. **Thresholds card**:
   - "Low threshold (%)" — numeric input, default `20`, range `1..99`, inline error
     when invalid.
   - "High threshold (%)" — numeric input, default `80`, range `1..99`, inline error
     when invalid OR when `low ≥ high`.
   - "Save" button — enabled only when both inputs are valid and at least one has
     changed.
5. **Status card**:
   - "Battery: {lastObservedPercent}%" or "Battery: —" when unknown.
   - "Last action: {ACTION} at {timestamp}: {outcome}" or "Last action: none".
6. **Reliability warning banner** (shown only when a `ReliabilityWarning` is present):
   - Body explains the issue.
   - CTA opens the relevant system settings page.

### State matrix

| State        | Trigger                                            | What the screen shows                                                                                  |
|--------------|----------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| **Loading**  | DataStore first read in progress                   | A centered Material `CircularProgressIndicator`; the rest of the layout is hidden. ≤ 200 ms typical.   |
| **Empty**    | Configured but `isMonitoring = false` and no events| Status card shows "Battery: —" and "Last action: none". Switch is OFF.                                  |
| **Error**    | Last event was a `FAILURE` AND no later `SUCCESS`  | Status card shows the failure copy from charging-point-api.md; "Retry now" button issues a single attempt. |
| **Content**  | Normal operation                                   | Switch state, thresholds, latest battery sample, latest event.                                          |

### Interactions

- **Toggle switch ON**:
  - Precondition: `isConfigured == true`.
  - Effect: persist `enabled = true`, reset `latchState = Unknown`, start the
    foreground service.
  - On first ON ever: prompt for `POST_NOTIFICATIONS` (Android 13+) and offer the
    battery-optimization-exemption deep link.
- **Toggle switch OFF**:
  - Effect: persist `enabled = false`, stop the foreground service.
  - Does NOT send a `/charge/stop` (spec Assumptions: "disable means stop monitoring,
    not stop charging").
- **Edit a threshold**:
  - Live-validate per keystroke; show inline error on invalid input.
  - "Save" persists both thresholds atomically and resets `latchState = Unknown` so the
    new range takes effect cleanly.

### Accessibility

- Every interactive element has a `contentDescription` or a Material `semantics`
  `Role`.
- Switch announces its on/off state and the consequence ("Auto charging is on /
  off").
- TalkBack reading order: app bar → configuration card → switch → thresholds →
  status → reliability banner.
- Color is never the sole signal: the reliability banner pairs color with an icon and
  text.

---

## Screen 2: Charger Settings

**Route**: From main app bar → "Charger settings"; also auto-opened on first run when
nothing is configured (via the empty-state CTA on screen 1).

### Layout

1. **App bar**: title "Charger settings"; back arrow.
2. **Base URL field**:
   - Label: "Charging point URL"
   - Helper: "Must start with https://"
   - Inline error when scheme is not `https`, URL is malformed, or empty after blur.
3. **API key field**:
   - Label: "API key"
   - Masked input by default with an "eye" toggle to reveal.
   - Inline error when empty after blur.
4. **"Test connection" button**:
   - Sends a single `POST /charge/start` call **only after the user confirms via a
     dialog** ("This will send a real start command to your charger"). Result is
     surfaced inline; no notification, no log entry.
   - Disabled while either field is empty / invalid.
5. **"Clear" button**: clears both fields after a confirmation dialog. Stops
   monitoring if currently ON.
6. **"Save" button**: enabled only when both fields are valid and at least one has
   changed.

### State matrix

| State        | Trigger                                          | What the screen shows                                                                |
|--------------|--------------------------------------------------|--------------------------------------------------------------------------------------|
| **Loading**  | DataStore + secret first read in progress        | `CircularProgressIndicator`. ≤ 200 ms typical.                                       |
| **Empty**    | No previously saved values                       | Both fields empty; "Save" disabled; "Test connection" / "Clear" hidden.              |
| **Error**    | A save was attempted with invalid input          | Inline errors on the offending fields; a snackbar "Please fix the errors above".     |
| **Content**  | Values previously saved                          | Fields pre-filled (API key masked). Buttons enabled per field validity / change.     |

### Interactions

- **Save**: persists URL to DataStore and API key to EncryptedSharedPreferences in a
  single coroutine; on success a snackbar "Charging point updated" and pop back to
  Screen 1.
- **Clear** (after confirmation): writes `null` to both stores; pops back to Screen 1
  with switch disabled.
- **Test connection** (after confirmation): issues a single attempt with the *unsaved*
  values; renders inline "Success" or the failure copy from
  [charging-point-api.md](charging-point-api.md). Does NOT add to the action log.

### Accessibility / security UX

- API key field uses `KeyboardOptions(keyboardType = KeyboardType.Password,
  imeAction = ImeAction.Done)` and `VisualTransformation.PasswordVisualTransformation`.
- The "reveal" toggle's `contentDescription` flips between "Show API key" and "Hide
  API key".
- The API key value never appears in any Compose preview screenshot baseline (the
  test harness writes a placeholder for snapshots).
- On screen leave (back, app backgrounded), the in-memory copy of the API key is
  cleared from the view-model state.

---

## Cross-screen invariants

- The on/off switch on Screen 1 is **always** disabled when either the URL or the API
  key is missing. The disabled-explanation copy MUST be present (FR-018: "the UI MUST
  explain why").
- Threshold inputs accept integers `1..99` only; any non-integer input is rejected at
  the keyboard layer (numeric keyboard) and at the input filter.
- All copy referenced above (titles, bodies, labels, errors, snackbars, notification
  bodies) is defined in `strings.xml`. No hard-coded user-visible strings in Kotlin.
- Both screens MUST render correctly under the device default dark and light themes,
  using Material 3 dynamic color where available.
