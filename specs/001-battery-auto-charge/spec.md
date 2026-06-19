# Feature Specification: Battery-Triggered Auto Charging Controller

**Feature Branch**: `001-battery-auto-charge`

**Created**: 2026-06-19

**Status**: Draft

**Input**: User description: "Build an Android native app that serves a very simple purpose. It should detect if the device it is running on is below a certain battery charge percentage and do an API call to a charging point, which will start the charging. When it detects it is above a certain battery charge percentage, it should call the same API to stop charging. This functionality should of course also work when the app is not in the foreground or even if possible when it is not even running in the background. The interface should be simple, a switch to activate or deactivate the functionality. A lowest battery percentage input field defaulting to 20% and a highest battery percentage input field defaulting to 80%."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Hands-free battery-bracket charging (Priority: P1)

As an Android device owner whose phone is wired to a controllable charging point, I want
the app to automatically tell the charger to start charging when my battery gets low and
to stop charging when it's full enough, so that my battery stays inside a healthy bracket
without me having to think about it.

**Why this priority**: This is the entire reason the app exists. Without it, none of the
other functionality has value. It is also a complete, demonstrable MVP on its own using
the default thresholds (20% / 80%).

**Independent Test**: With the app freshly installed and the switch flipped to ON, place
the device on the controllable charger. Drain the battery below 20% and observe that a
"start charging" call is sent to the charging point and the device begins charging. Let
it charge past 80% and observe that a "stop charging" call is sent and charging halts.
Repeat with the app moved to the background and then with the app fully swiped away from
recents — the same behavior must occur.

**Acceptance Scenarios**:

1. **Given** the feature is ON and battery is at 25%, **When** the battery level drops
   to 19%, **Then** the app issues a "start charging" call to the charging point exactly
   once and does not issue another start call until charging has been stopped.
2. **Given** the feature is ON and battery is at 75% and charging, **When** the battery
   level reaches 81%, **Then** the app issues a "stop charging" call to the charging
   point exactly once and does not issue another stop call until charging has been
   started again.
3. **Given** the feature is ON and the app is in the background (or swiped away from
   recents), **When** a threshold is crossed, **Then** the app still issues the
   corresponding start/stop call within the system's normal background-execution latency.
4. **Given** the feature is OFF, **When** the battery crosses any threshold, **Then** the
   app issues no calls to the charging point.
5. **Given** the device has just rebooted with the feature previously ON, **When** the
   OS finishes booting, **Then** monitoring resumes automatically without the user having
   to open the app.

---

### User Story 2 - Configure the charging point (Priority: P1)

As a new user, I want to enter the URL of my charging point and the API key it gave me,
so that the app actually knows what to call when the battery crosses a threshold.

**Why this priority**: This is a hard prerequisite for User Story 1. Without configured
credentials, the app cannot make any call to the charger, so the on/off switch is
disabled. It is bundled at P1 because it must exist on first run for the MVP to work,
but it is independently testable from the monitoring loop.

**Independent Test**: Open the app on first launch, navigate to the charger settings,
enter a base URL and an API key, save. Confirm that (a) the values persist across an app
restart, (b) the on/off switch on the main screen becomes enabled, and (c) clearing
either value disables the switch again and shows an explanatory message. Optionally, a
"test connection" affordance issues a single call to the charger and reports success or
the specific failure reason.

**Acceptance Scenarios**:

1. **Given** the app has never been configured, **When** the user opens it for the first
   time, **Then** the main on/off switch is disabled and the UI directs the user to the
   charger configuration screen.
2. **Given** the user enters a valid URL and an API key and saves, **When** the user
   returns to the main screen, **Then** the on/off switch is enabled.
3. **Given** the user clears the URL or the API key, **When** they save, **Then** the
   on/off switch becomes disabled and any active monitoring stops without sending a
   start/stop call.
4. **Given** an API key is saved, **When** the user revisits the settings screen,
   **Then** the key is masked by default with an option to reveal, and the displayed
   value is never exported to logs, crash reports, or the action history view.

---

### User Story 3 - Customize the charging bracket (Priority: P2)

As a user, I want to change the low and high battery percentages from their defaults so
that I can tune the bracket for my own battery-care preferences (e.g., 30% / 70% for a
tighter range, or 10% / 90% for longer runtime).

**Why this priority**: Defaults of 20% / 80% are sensible for most users (P1 is fully
useful without ever editing them), but users with different goals will want to adjust.
This refines, but does not replace, the MVP.

**Independent Test**: Open the app, change the low threshold to 30 and the high
threshold to 70, save, and verify that subsequent start/stop calls occur at the new
thresholds rather than the defaults. Reopen the app later and confirm the values are
still 30 / 70.

**Acceptance Scenarios**:

1. **Given** the feature is ON with defaults 20 / 80, **When** the user changes the low
   threshold to 30 and the high threshold to 70 and confirms, **Then** subsequent
   monitoring uses 30 / 70 immediately, without requiring an app restart.
2. **Given** the user enters a low threshold ≥ the high threshold, **When** the user
   tries to save, **Then** the app blocks the save and shows an inline validation
   message explaining that low must be strictly less than high.
3. **Given** the user enters a value outside 1–99, **When** the user tries to save,
   **Then** the app blocks the save and shows an inline validation message explaining
   the allowed range.
4. **Given** custom thresholds have been saved, **When** the user closes and reopens the
   app, **Then** the custom values are still shown and are still in use by the
   background monitor.

---

### Edge Cases

- **Same-percentage oscillation**: When the battery hovers exactly at a threshold (e.g.,
  20% reported repeatedly), the app MUST NOT issue start/stop calls repeatedly. A
  crossing event is fired only on a transition (e.g., from ≥ 20% to < 20%, or from
  ≤ 80% to > 80%), not on every reported sample at the threshold.
- **Device not physically connected to the controllable charger**: The app still issues
  the start call when the low threshold is crossed. The charging point itself is
  authoritative about whether anything actually charges. The app surfaces the call's
  success/failure to the user (see Assumptions).
- **Charging from a different power source** (a wall plug, a laptop USB, wireless): The
  app's job is to manage the configured charging point only; it does not attempt to
  prevent or interpret charging from other sources. Threshold crossings still trigger
  the configured API.
- **API call fails** (network down, charger offline, auth rejected): The app retries
  with exponential backoff up to a bounded number of attempts (see Assumptions) and
  surfaces a persistent failure to the user via a system notification.
- **Threshold change while a bracket is mid-cycle** (e.g., battery is 60% and charging,
  user raises low to 65%): The new thresholds take effect immediately for future
  crossing decisions, but no retroactive call is issued for crossings that already
  happened.
- **Device reboot**: Monitoring auto-resumes after boot if the feature was ON.
- **OS battery optimizations / Doze mode**: Detection latency may exceed the OS's
  normal sample rate; the app uses the most resilient background mechanism available to
  minimize this, but cannot guarantee instant reaction during deep idle.
- **Permission revoked at runtime** (e.g., battery-optimization exemption removed,
  notification permission denied): The app surfaces a recoverable warning explaining
  the impact and links the user to the relevant system settings.
- **Battery already above the high threshold when feature is switched ON**: No call is
  issued until a new crossing occurs (the app does not assume the charger's current
  state).
- **Battery already below the low threshold when feature is switched ON**: A single
  start call is issued immediately.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The system MUST provide a single on/off switch that activates or
  deactivates the automatic charging controller.
- **FR-002**: The system MUST provide a numeric input for the low battery threshold,
  defaulting to 20, expressed as a whole-number percentage.
- **FR-003**: The system MUST provide a numeric input for the high battery threshold,
  defaulting to 80, expressed as a whole-number percentage.
- **FR-004**: The system MUST validate that the low threshold is strictly less than the
  high threshold and that both values fall within the inclusive range 1–99, rejecting
  invalid input with a clear inline message.
- **FR-005**: The system MUST persist the on/off state and both threshold values across
  app restarts, device reboots, and OS-initiated process termination.
- **FR-006**: While the switch is ON, the system MUST monitor the device's battery
  charge percentage continuously, including while the app is in the background and
  while no app process is in the foreground.
- **FR-007**: When the monitored battery percentage transitions from at-or-above the
  low threshold to below it, the system MUST issue exactly one "start charging" call
  to the configured charging point per transition.
- **FR-008**: When the monitored battery percentage transitions from at-or-below the
  high threshold to above it, the system MUST issue exactly one "stop charging" call
  to the configured charging point per transition.
- **FR-009**: The system MUST NOT issue duplicate start or stop calls while the battery
  remains on the same side of a threshold (idempotent latching).
- **FR-010**: While the switch is OFF, the system MUST NOT issue any call to the
  charging point under any battery condition.
- **FR-011**: The system MUST automatically resume monitoring after a device reboot if
  the switch was ON before the reboot, without requiring the user to open the app.
- **FR-012**: The system MUST survive being swiped away from the recents list to the
  greatest extent the Android platform allows for a user-installed app, using the
  platform's most persistent background-execution primitives.
- **FR-013**: The system MUST retry a failed charging-point call with exponential
  backoff up to a bounded number of attempts before treating the call as failed (see
  Assumptions).
- **FR-014**: When a call ultimately fails, the system MUST notify the user via a
  system notification explaining that the start or stop action did not complete, and
  MUST attempt the action again on the next threshold crossing (no silent failures).
- **FR-015**: The system MUST display, on its main screen, the current monitoring
  status (ON / OFF), the current battery percentage as last observed by the app, and
  the outcome of the most recent charging-point call (success, failure with reason,
  or "no call yet").
- **FR-016**: The system MUST NOT issue any call when the switch is being toggled OFF
  beyond what is required to bring the charger into a safe state (see Assumptions
  for "what is the safe state on disable").
- **FR-017**: The system MUST handle the user changing thresholds while the switch is
  ON by applying the new thresholds to all future crossing decisions immediately,
  without restart and without retroactively firing past crossings.
- **FR-018**: The system MUST allow the user to configure, in the app, the charging-point
  base URL and an API key (or bearer token), and MUST use those credentials to
  authenticate every start/stop call. The user MUST be able to enter, edit, and clear
  these values from a settings area. The API key MUST be stored encrypted on-device
  using the platform's standard secure-storage facility and MUST never be written to
  application logs, crash reports, or charging-action event records. The app MUST NOT
  attempt any charging-point call until both the URL and the API key have been
  configured; while either is missing, the on/off switch MUST be disabled and the UI
  MUST explain why.
- **FR-019**: The system MUST log every charging-point call (timestamp, action,
  outcome) locally for the most recent N entries so that the user can verify the
  app's behavior (see Assumptions for retention size).
- **FR-020**: The system MUST request and clearly explain any OS permissions or
  battery-optimization exemptions it requires for reliable background operation, and
  MUST surface a warning if the user later revokes them.

### Key Entities *(include if feature involves data)*

- **Monitoring Configuration**: The persisted user choices — on/off state, low
  threshold (1–99), high threshold (1–99, > low). One record per device.
- **Charging Point Credentials**: The user-supplied connection details for the
  configured charging point — base URL and API key (or bearer token). The API key is
  held in secure storage and is treated as a secret throughout the app.
- **Charging Point**: The remote endpoint that can be told to start or stop charging.
  Identified by the configured base URL and authenticated with the configured API key.
  The app interacts with it only through "start" and "stop" requests.
- **Charging Action Event**: A record of a single attempt to call the charging point.
  Captures timestamp, intended action (start / stop), trigger (battery percentage that
  caused it), and outcome (success, failure with reason / error code). MUST NOT contain
  the API key or any other secret.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: When the feature is ON and the device crosses the low threshold while the
  app is in the foreground, a "start charging" call reaches the charging point within
  10 seconds in 95% of cases.
- **SC-002**: When the feature is ON and the device crosses a threshold while the app is
  in the background or has been swiped away from recents, the corresponding
  start/stop call reaches the charging point within 2 minutes in 95% of cases under
  typical device usage (not in Doze deep-idle).
- **SC-003**: Over any 24-hour period of continuous use with the feature ON, the app
  issues at most one "start charging" call per low-threshold crossing and at most one
  "stop charging" call per high-threshold crossing — i.e., zero duplicate API calls
  in normal operation.
- **SC-004**: A new user can install the app, switch the feature ON with the default
  thresholds, and confirm that auto-charging is working within 2 minutes of first
  launch, without consulting documentation.
- **SC-005**: After a device reboot with the feature previously ON, monitoring
  automatically resumes within 60 seconds of boot completion in 99% of cases.
- **SC-006**: Background battery consumption attributable to the app remains under 2%
  of total daily battery use on a typical device under typical conditions.
- **SC-007**: 100% of permanently-failed charging-point calls (after retries are
  exhausted) result in a user-visible notification within 30 seconds of the final
  failure.

## Assumptions

- The user owns or controls a charging point that exposes an HTTPS network API capable
  of receiving "start charging" and "stop charging" commands and that authenticates via
  a bearer token / API key passed in a request header. Procurement and physical setup
  of that charger are out of scope.
- The user is able to obtain the charging point's base URL and an API key from the
  charger's own management UI / vendor portal. Discovery or provisioning of those
  credentials is out of scope.
- The Android device has the necessary network connectivity (Wi-Fi or mobile data) to
  reach the charging point at the moments thresholds are crossed. Behavior when
  offline is the "retry then notify" path described in FR-013 / FR-014.
- Battery percentage is read from the standard Android battery broadcast / battery
  manager APIs; the app does not attempt to read battery state via hardware-specific
  means.
- Crossings are evaluated against integer-percent samples. A "crossing" is a transition
  between two distinct integer percent values that straddles the threshold, not a
  sample exactly at the threshold.
- Retry policy default: 3 attempts with exponential backoff (e.g., ~5s, ~15s, ~45s)
  before declaring permanent failure for a given crossing.
- Charging-action event log default retention: the most recent 100 events, kept locally
  on-device.
- On disable: when the user switches the feature OFF, the app does not automatically
  send a "stop charging" call to the charger. Disabling means "stop monitoring", not
  "stop charging". The user can plug/unplug or use the charger's own controls to halt
  charging if currently active. (This is a deliberate UX assumption to avoid the
  surprise of physically unrelated charging being interrupted by a UI toggle.)
- The feature is single-device, single-charger in v1. Managing multiple chargers or
  multiple devices is out of scope.
- The app targets a current, supported Android version using Android's standard
  persistent background-execution mechanisms (e.g., a long-running foreground service
  combined with boot-receiver and platform scheduler) — the specific mechanism is a
  plan/implementation concern, not a spec concern, but the resulting user-visible
  behavior is captured in FR-006, FR-011, FR-012.
- The app requires the OS-mandated persistent notification while the monitor is
  running; this is treated as expected and explained to the user, not as a UX flaw.
- Accessibility (WCAG 2.1 AA equivalents on Android) and localization are required per
  project constitution; the visible English defaults shown in this spec are the source
  strings that will be routed through the platform's localization layer.
