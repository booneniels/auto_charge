---

description: "Task list for Battery-Triggered Auto Charging Controller"
---

# Tasks: Battery-Triggered Auto Charging Controller

**Input**: Design documents from [specs/001-battery-auto-charge/](.)

**Prerequisites**: [plan.md](plan.md) (required), [spec.md](spec.md) (required for user stories), [research.md](research.md), [data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: Test tasks are **included** because the project constitution (Principle II — Testing Standards) mandates TDD. Every implementation task is preceded by a failing test task.

**Organization**: Tasks are grouped by user story so each story can be implemented, tested, and demonstrated independently.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (US1, US2, US3)
- Every task lists exact file paths

## Path Conventions

Single-module Android application (see [plan.md → Project Structure](plan.md#source-code-repository-root)):

- App code: `app/src/main/java/com/autocharge/app/...`
- Resources: `app/src/main/res/...`
- JVM tests: `app/src/test/java/com/autocharge/app/...`
- Instrumented tests: `app/src/androidTest/java/com/autocharge/app/...`
- Gradle: repo root + `app/build.gradle.kts` + `gradle/libs.versions.toml`
- Docs: `docs/glossary.md`
- CI: `.github/workflows/android-ci.yml`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Project initialization, toolchain, and CI scaffolding.

- [X] T001 Create root Gradle build with Kotlin 2.0, JDK 17, AGP 8.x in `build.gradle.kts`, `settings.gradle.kts`, and `gradle.properties`
- [X] T002 [P] Create version catalog at `gradle/libs.versions.toml` with all dependencies listed in [plan.md → Primary Dependencies](plan.md#technical-context) (AndroidX, Compose BOM, Hilt, Coroutines, DataStore, Security-Crypto, Room, OkHttp, kotlinx-serialization, Timber, JUnit 5, MockK, Turbine, Robolectric, MockWebServer, Compose UI Test, AndroidX Benchmark / Macrobenchmark, ktlint, detekt, Kover)
- [X] T003 [P] Create `app/build.gradle.kts` with `minSdk 26`, `targetSdk 35`, JVM 17, Compose enabled, Hilt + kapt, kotlinx-serialization plugin, Room schema export, Kover, ktlint, detekt
- [X] T004 [P] Create skeleton `app/src/main/AndroidManifest.xml` declaring `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`; declare the `Application` and a placeholder `MainActivity`
- [X] T005 [P] Create empty package directories `app/src/main/java/com/autocharge/app/{ui,domain,data,monitor,notification}/`, `app/src/test/java/com/autocharge/app/`, `app/src/androidTest/java/com/autocharge/app/`
- [X] T006 [P] Configure ktlint + detekt with project rules in `config/detekt/detekt.yml` (ComplexMethod threshold 10) and `.editorconfig`; wire to Gradle `check`
- [X] T007 [P] Configure Kover line-coverage gate ≥ 85% on new code in `app/build.gradle.kts`
- [X] T008 [P] Add `network_security_config.xml` at `app/src/main/res/xml/network_security_config.xml` with `cleartextTrafficPermitted=false`; reference it from `AndroidManifest.xml` via `android:networkSecurityConfig`
- [X] T009 [P] Create `.github/workflows/android-ci.yml` running ktlint, detekt, lint, unit tests, instrumented tests on emulator, Kover verify, Macrobenchmark, and Dependabot configured at `.github/dependabot.yml`
- [X] T010 [P] Create `CODEOWNERS` at repo root requiring maintainer review (constitution gate)
- [X] T011 [P] Create `docs/glossary.md` with entries: "monitoring", "charging point", "low threshold", "high threshold", "crossing", "latch state" (constitution Principle III)

**Checkpoint**: `./gradlew check` runs successfully on an empty app shell.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core infrastructure that ALL user stories depend on. Includes pure-domain types, persistence layers, DI graph, notifications, and the Compose theme.

**⚠️ CRITICAL**: No user story work begins until Phase 2 is complete.

### Pure domain types (no Android deps)

- [X] T012 [P] Test `MonitoringConfig` defaults and validation in `app/src/test/java/com/autocharge/app/domain/MonitoringConfigTest.kt` — defaults `low=20`, `high=80`, `enabled=false`; rejects `low ≥ high`; rejects out-of-range `[1..99]`
- [X] T013 [P] Implement `MonitoringConfig` data class + `validate()` in `app/src/main/java/com/autocharge/app/domain/MonitoringConfig.kt`
- [X] T014 [P] Test `LatchState` serialization round-trip (`UNKNOWN`/`BELOW_LOW`/`BETWEEN`/`ABOVE_HIGH`) in `app/src/test/java/com/autocharge/app/domain/LatchStateTest.kt`
- [X] T015 [P] Implement `LatchState` sealed interface + `serialize()` / `parse()` in `app/src/main/java/com/autocharge/app/domain/LatchState.kt`
- [X] T016 [P] Implement `BatterySample` data class in `app/src/main/java/com/autocharge/app/domain/BatterySample.kt`
- [X] T017 [P] Implement `ChargingAction` sealed interface (`None`, `Start`, `Stop`) in `app/src/main/java/com/autocharge/app/domain/ChargingAction.kt`
- [X] T018 [P] Implement `Decision` data class in `app/src/main/java/com/autocharge/app/domain/Decision.kt`
- [X] T019 [P] Implement `ActionType`, `OutcomeType`, `FailureCode` enums + `ChargingActionEvent` data class in `app/src/main/java/com/autocharge/app/domain/ChargingActionEvent.kt`

### Persistence — non-secret config (DataStore)

- [X] T020 [P] Test `ConfigRepository` round-trip + atomic threshold save + latch reset on threshold change in `app/src/test/java/com/autocharge/app/data/ConfigRepositoryTest.kt` (Robolectric + Turbine)
- [X] T021 [US-INFRA] Implement `ConfigRepository` over Preferences DataStore (`auto_charge_config`) exposing `Flow<MonitoringConfig>`, `suspend setEnabled`, `setThresholds(low, high)` (atomic, resets latch to `UNKNOWN`), `setUrl`, `setLatch`, `setLastObservedPercent` in `app/src/main/java/com/autocharge/app/data/ConfigRepository.kt`

### Persistence — secret (EncryptedSharedPreferences)

- [X] T022 [P] Test `SecretRepository` set/get/clear + `hasApiKey()` in `app/src/test/java/com/autocharge/app/data/SecretRepositoryTest.kt` (Robolectric)
- [X] T023 Implement `SecretRepository` over `EncryptedSharedPreferences` (file `auto_charge_secrets`, master key `AES256_GCM`) in `app/src/main/java/com/autocharge/app/data/SecretRepository.kt` — exposes `suspend apiKey()`, `setApiKey()`, `hasApiKey()`; never caches the key beyond a single call

### Persistence — action log (Room)

- [X] T024 [P] Test `ActionLogDao` insert + 100-row cap pruning in `app/src/test/java/com/autocharge/app/data/ActionLogRepositoryTest.kt` (Robolectric + Room in-memory)
- [X] T025 [P] Implement Room `@Entity` `charging_action_event` matching [data-model.md §7](data-model.md) in `app/src/main/java/com/autocharge/app/data/ChargingActionEventEntity.kt`
- [X] T026 Implement `ActionLogDao` + `AppDatabase` (Room) in `app/src/main/java/com/autocharge/app/data/AppDatabase.kt` and `app/src/main/java/com/autocharge/app/data/ActionLogDao.kt`
- [X] T027 Implement `ActionLogRepository` (exposes `Flow<List<ChargingActionEvent>>`, `suspend insert(...)` followed by prune to 100) in `app/src/main/java/com/autocharge/app/data/ActionLogRepository.kt`

### DI graph (Hilt)

- [X] T028 Implement `AutoChargeApplication` (`@HiltAndroidApp`) in `app/src/main/java/com/autocharge/app/AutoChargeApplication.kt`; register it in `AndroidManifest.xml`
- [X] T029 Implement Hilt module `DataModule` providing `DataStore`, `MasterKey`, `EncryptedSharedPreferences`, `AppDatabase`, `ActionLogDao` in `app/src/main/java/com/autocharge/app/data/DataModule.kt`

### Observability (Timber)

- [X] T030 [P] Test `RedactingTree` strips `Authorization` header values and `apiKey` keys from logged messages in `app/src/test/java/com/autocharge/app/observability/RedactingTreeTest.kt`
- [X] T031 Implement `RedactingTree` (release Timber tree) + planting in `AutoChargeApplication` in `app/src/main/java/com/autocharge/app/observability/RedactingTree.kt`

### Notifications

- [X] T032 [P] Implement `NotificationChannels` (creates `monitoring` LOW + `charging_failures` HIGH channels on app start) in `app/src/main/java/com/autocharge/app/notification/NotificationChannels.kt`
- [X] T033 [P] Implement `AppNotifications` (builders for the foreground-service notification and the charger-failure notification, all copy from `strings.xml`) in `app/src/main/java/com/autocharge/app/notification/AppNotifications.kt`

### UI baseline

- [X] T034 [P] Create Material 3 theme + tokens in `app/src/main/java/com/autocharge/app/ui/theme/Theme.kt` and `Color.kt`, `Type.kt`
- [X] T035 [P] Create `app/src/main/res/values/strings.xml` with the baseline string set listed in [contracts/ui-contracts.md](contracts/ui-contracts.md) and the notification copy table in [contracts/charging-point-api.md](contracts/charging-point-api.md)
- [X] T036 [P] Implement `MainActivity` (single Activity, sets Compose content, hosts navigation between Main and Settings) in `app/src/main/java/com/autocharge/app/ui/MainActivity.kt`

**Checkpoint**: All four layers (domain, data, notification, ui-baseline) compile and pass their unit tests. The app launches to an empty `MainActivity`. User-story work can now begin.

---

## Phase 3: User Story 2 — Configure the charging point (Priority: P1) 🛠 PREREQUISITE

**Goal**: First-run user configures a charging-point base URL and an API key. Both persist. The on/off switch on the main screen is gated by this configuration. Foundation for US1.

**Independent Test**: Open the app on a fresh install, navigate to Settings, enter `https://...` URL + API key, save. Confirm persistence across app restart, that "Clear" disables the switch on Main, and that "Test connection" issues exactly one POST to the mock charger. (Maps to [quickstart.md → US2 matrix](quickstart.md#us2--configure-the-charging-point-p1-prerequisite).)

### Tests for User Story 2 (TDD, write & fail first) ⚠️

- [X] T037 [P] [US2] Compose UI test — fresh install shows disabled switch + empty-state CTA in `app/src/androidTest/java/com/autocharge/app/ui/settings/SettingsFirstRunUiTest.kt`
- [X] T038 [P] [US2] Compose UI test — `http://` URL is rejected with inline validation error in `app/src/androidTest/java/com/autocharge/app/ui/settings/SettingsUrlValidationUiTest.kt`
- [X] T039 [P] [US2] Compose UI test — valid URL + API key saves; snackbar shown; switch on Main becomes enabled; API key field is masked on revisit in `app/src/androidTest/java/com/autocharge/app/ui/settings/SettingsSaveUiTest.kt`
- [X] T040 [P] [US2] Compose UI test — "Clear" (after confirmation dialog) wipes both stores; switch becomes disabled in `app/src/androidTest/java/com/autocharge/app/ui/settings/SettingsClearUiTest.kt`
- [X] T041 [P] [US2] Unit test — `SettingsViewModel` validates URL scheme, gates Save / Test buttons, exposes loading/empty/error/content state per [contracts/ui-contracts.md](contracts/ui-contracts.md) in `app/src/test/java/com/autocharge/app/ui/settings/SettingsViewModelTest.kt`

### Implementation for User Story 2

- [X] T042 [US2] Implement `UrlValidator` (https-only, well-formed, max length) in `app/src/main/java/com/autocharge/app/domain/UrlValidator.kt` (pure)
- [X] T043 [US2] Implement `SettingsViewModel` (`@HiltViewModel`) exposing `StateFlow<SettingsUiState>` and intents `onUrlChange`, `onKeyChange`, `onSave`, `onClear`, `onTestConnection` in `app/src/main/java/com/autocharge/app/ui/settings/SettingsViewModel.kt` — clears in-memory API-key state on `onCleared()`
- [X] T044 [US2] Implement `SettingsScreen` Composable + sub-composables (`UrlField`, `ApiKeyField` with mask + reveal toggle, `TestConnectionButton`, `ClearButton`, `SaveButton`) in `app/src/main/java/com/autocharge/app/ui/settings/SettingsScreen.kt` — follows the layout + state matrix in [contracts/ui-contracts.md → Screen 2](contracts/ui-contracts.md#screen-2-charger-settings)
- [X] T045 [US2] Wire navigation: `MainActivity` routes to `SettingsScreen` from Main's empty-state CTA and from the overflow menu (one-Activity Compose navigation in `app/src/main/java/com/autocharge/app/ui/AppNavHost.kt`)
- [X] T046 [US2] Add settings-specific strings to `app/src/main/res/values/strings.xml` (titles, helper text, validation errors, snackbars, confirmation dialog copy)

**Checkpoint**: A fresh install → Settings → Save → Main path works. The switch's enabled state is wired to "configured". Action log is untouched by Test Connection.

---

## Phase 4: User Story 1 — Hands-free battery-bracket charging (Priority: P1) 🎯 MVP

**Goal**: With the switch ON and the charger configured (US2), the app monitors the battery and issues exactly one start call on the low-threshold crossing and exactly one stop call on the high-threshold crossing. Works in foreground, background, after swipe-away, and after reboot.

**Independent Test**: With switch ON and a mock charger, drive battery 25% → 19% → expect one `POST /charge/start`. Continue at 19% → no additional calls (latching). Drive 75% → 81% → expect one `POST /charge/stop`. Repeat with app backgrounded, then swiped away, then after reboot. (Maps to [quickstart.md → US1 matrix](quickstart.md#us1--hands-free-battery-bracket-charging-p1-mvp).)

### Tests for User Story 1 (TDD, write & fail first) ⚠️

- [X] T047 [P] [US1] Pure-Kotlin tests for `ChargingDecisionEngine` covering every transition in [data-model.md §2 table](data-model.md), including: first sample below `low` from `Unknown` emits exactly one `Start`; first sample inside `[low..high]` from `Unknown` emits nothing; same-threshold no-op; same-bucket no-op; transition emits exactly once in `app/src/test/java/com/autocharge/app/domain/ChargingDecisionEngineTest.kt`
- [X] T048 [P] [US1] Robolectric test — `BatteryEventSource` converts `EXTRA_LEVEL` + `EXTRA_SCALE` to integer percent in `app/src/test/java/com/autocharge/app/monitor/BatteryEventSourceTest.kt`
- [X] T049 [P] [US1] `MockWebServer` test — `ChargingPointClient` sends bearer header + correct JSON body to `POST /charge/start` and `/charge/stop`; success returns `Outcome.Success`; 401 returns `Outcome.Failure(UNAUTHORIZED)` after ONE attempt; 503 returns `Outcome.Failure(SERVER_ERROR)` after THREE attempts; network error returns `Outcome.Failure(NETWORK_UNREACHABLE)` after THREE attempts; backoff timings within ±50% of plan in `app/src/test/java/com/autocharge/app/data/ChargingPointClientTest.kt`
- [X] T050 [P] [US1] Test — `ChargingPointClient` redacts the bearer header from any thrown / logged message in `app/src/test/java/com/autocharge/app/data/ChargingPointClientRedactionTest.kt`
- [X] T051 [P] [US1] Robolectric test — `BatteryMonitorService` starts as foreground with the `specialUse` type + ongoing notification on `onStartCommand`; stops cleanly on `onDestroy`; tears down receiver in `app/src/test/java/com/autocharge/app/monitor/BatteryMonitorServiceLifecycleTest.kt`
- [X] T052 [P] [US1] Integration test — given an injected fake `BatteryEventSource` and a `MockWebServer`, the service persists `latchState` BEFORE the HTTP attempt; a forced kill between persist and HTTP results in zero duplicate calls on next sample in `app/src/test/java/com/autocharge/app/monitor/BatteryMonitorServicePersistenceTest.kt`
- [X] T053 [P] [US1] Robolectric test — `BootReceiver` starts `BatteryMonitorService` when `enabled = true` was persisted; does nothing when `enabled = false` in `app/src/test/java/com/autocharge/app/monitor/BootReceiverTest.kt`
- [X] T054 [P] [US1] Compose UI test — toggling the Main switch ON requests `POST_NOTIFICATIONS` (Android 13+) and offers the battery-optimization deep link on first ON in `app/src/androidTest/java/com/autocharge/app/ui/main/MainSwitchPermissionUiTest.kt`
- [X] T055 [P] [US1] Compose UI test — Main screen renders loading → empty → content state per [contracts/ui-contracts.md → Screen 1](contracts/ui-contracts.md#screen-1-main) in `app/src/androidTest/java/com/autocharge/app/ui/main/MainScreenStatesUiTest.kt`
- [X] T056 [US1] E2E instrumented test exercising [quickstart.md → US1 steps 1–6](quickstart.md#us1--hands-free-battery-bracket-charging-p1-mvp) end-to-end with `MockWebServer` + fake battery broadcaster in `app/src/androidTest/java/com/autocharge/app/e2e/Us1MonitoringE2eTest.kt`

### Implementation for User Story 1

- [X] T057 [P] [US1] Implement `ChargingDecisionEngine.decide(...)` as a pure function in `app/src/main/java/com/autocharge/app/domain/ChargingDecisionEngine.kt` per [data-model.md §2](data-model.md)
- [X] T058 [P] [US1] Implement `BatteryEventSource` wrapping `ACTION_BATTERY_CHANGED` as `Flow<BatterySample>` with injected `Clock` in `app/src/main/java/com/autocharge/app/monitor/BatteryEventSource.kt`
- [X] T059 [P] [US1] Implement `ChargingPointClient` (OkHttp, bearer interceptor reading `SecretRepository`, 5/10/10 s timeouts, `retryOnConnectionFailure=false`, debug-only `HttpLoggingInterceptor` at `BASIC`) + retry policy with exponential backoff + jitter (5±2 s, 15±5 s) per [contracts/charging-point-api.md → Retries](contracts/charging-point-api.md#retries) in `app/src/main/java/com/autocharge/app/data/ChargingPointClient.kt`
- [X] T060 [P] [US1] Implement OkHttp `EventListener` that records request duration into Timber structured logs in `app/src/main/java/com/autocharge/app/observability/HttpEventListener.kt`
- [X] T061 [US1] Implement Hilt `NetworkModule` providing the shared `OkHttpClient`, the bearer `Interceptor`, the `HttpEventListener`, and `ChargingPointClient` in `app/src/main/java/com/autocharge/app/data/NetworkModule.kt` (depends on T059, T060)
- [X] T062 [US1] Implement `BatteryMonitorService` — `@AndroidEntryPoint` foreground service that: (a) calls `startForeground(...)` with the `monitoring` channel notification immediately on `onStartCommand`; (b) collects `ConfigRepository.config` and `BatteryEventSource.samples`; (c) for each sample calls `ChargingDecisionEngine.decide`; (d) persists `newLatch` and `lastObservedPercent` BEFORE dispatching the action; (e) dispatches via `ChargingPointClient`; (f) records the outcome in `ActionLogRepository`; (g) posts a `charging_failures` notification on permanent failure; uses `START_STICKY` in `app/src/main/java/com/autocharge/app/monitor/BatteryMonitorService.kt`
- [X] T063 [US1] Register `BatteryMonitorService` in `AndroidManifest.xml` with `android:foregroundServiceType="specialUse"` and the `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` `<property>` value `battery_threshold_charging_controller`
- [X] T064 [US1] Implement `BootReceiver` — `@AndroidEntryPoint` `BroadcastReceiver` for `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` that, when `enabled = true`, starts `BatteryMonitorService` via `ContextCompat.startForegroundService` in `app/src/main/java/com/autocharge/app/monitor/BootReceiver.kt`
- [X] T065 [US1] Register `BootReceiver` in `AndroidManifest.xml` with the matching `<intent-filter>` and `android:exported="true"` (required for system broadcasts)
- [X] T066 [US1] Implement `MainViewModel` (`@HiltViewModel`) — combines `ConfigRepository.config`, `ActionLogRepository.latest`, service-running probe, and permission state into `MonitoringStatus`; intents `onToggle(enabled: Boolean)`, `onThresholdsChange(low, high)`, `onSaveThresholds()`, `onRetryNow()`, `onRequestBatteryOptimizationExemption()` in `app/src/main/java/com/autocharge/app/ui/main/MainViewModel.kt`
- [X] T067 [US1] Implement `MainScreen` Composable per [contracts/ui-contracts.md → Screen 1](contracts/ui-contracts.md#screen-1-main) (app bar, configuration-status card, switch row, thresholds card, status card, reliability banner) in `app/src/main/java/com/autocharge/app/ui/main/MainScreen.kt`
- [X] T068 [US1] Implement `BatteryOptimizationExemptionLauncher` (one-tap deep link via `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) in `app/src/main/java/com/autocharge/app/notification/BatteryOptimizationExemptionLauncher.kt`
- [X] T069 [US1] Add main-screen + notification strings (including charger-failure copy table from [contracts/charging-point-api.md → Error notification](contracts/charging-point-api.md#error-notification-informational)) to `app/src/main/res/values/strings.xml`

**Checkpoint**: MVP shippable. Switch ON + configured charger + threshold crossings → start/stop calls in foreground, background, after swipe-away, and after reboot. All US1 E2E tests pass.

---

## Phase 5: User Story 3 — Customize the charging bracket (Priority: P2)

**Goal**: User changes `low` / `high` thresholds from defaults. New values take effect immediately for future crossings without restart; past crossings are not re-fired; values persist; invalid inputs are rejected inline.

**Independent Test**: With switch ON and defaults 20/80, change to 30/70, save. Drive battery across the new thresholds and confirm calls happen at 30 / 70, not at 20 / 80. Restart the app; the custom values are still in use. (Maps to [quickstart.md → US3 matrix](quickstart.md#us3--customize-the-charging-bracket-p2).)

### Tests for User Story 3 (TDD, write & fail first) ⚠️

- [X] T070 [P] [US3] Compose UI test — live-validating input rejects low ≥ high with inline error; Save button disabled while invalid in `app/src/androidTest/java/com/autocharge/app/ui/main/MainThresholdValidationUiTest.kt`
- [X] T071 [P] [US3] Compose UI test — values outside 1–99 rejected inline; Save blocked in `app/src/androidTest/java/com/autocharge/app/ui/main/MainThresholdRangeUiTest.kt`
- [X] T072 [P] [US3] Integration test — saving new thresholds while service is running atomically updates DataStore AND resets `latchState` to `Unknown` AND the next sample is evaluated against the new thresholds without restart in `app/src/test/java/com/autocharge/app/monitor/ThresholdHotSwapTest.kt`
- [X] T073 [P] [US3] Persistence test — custom thresholds survive a full process restart in `app/src/test/java/com/autocharge/app/data/ThresholdPersistenceTest.kt`

### Implementation for User Story 3

- [X] T074 [US3] Extend `MonitoringConfig.validate()` (if not already in T013) to enforce `1 ≤ low < high ≤ 99` with a typed `ValidationError` and surface it in `MainViewModel.uiState`
- [X] T075 [US3] Wire `ConfigRepository.setThresholds(low, high)` to atomically reset `latchState = UNKNOWN` (verify the behavior added in T021 is exercised by T072)
- [X] T076 [US3] Wire `BatteryMonitorService` collector to react to config-flow changes mid-run (verify the design from T062 by adding an assertion-only check; no new production code expected — fail the task if a code change is needed and surface it in review)

**Checkpoint**: All three user stories independently testable end-to-end.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Performance budgets, accessibility, observability hardening, and final docs.

- [X] T077 [P] Macrobenchmark for app cold start in `app/src/androidTest/java/com/autocharge/app/benchmark/StartupBenchmark.kt`; fails on > 10% regression vs baseline (constitution IV)
- [X] T078 [P] Microbenchmark for `ChargingDecisionEngine.decide` in `app/src/androidTest/java/com/autocharge/app/benchmark/DecisionEngineBenchmark.kt`; fails on > 10% regression
- [X] T079 [P] TalkBack accessibility pass — assertions for `contentDescription` / `semantics` on every interactive node on both screens (extend `MainScreenStatesUiTest` and the settings UI tests)
- [X] T080 [P] Add reliability-warning banner logic + tests for `BatteryOptimizationActive` / `PostNotificationsDenied` states in `MainViewModel` and `MainScreen`
- [X] T081 [P] Verify Android Lint `MissingTranslation` / `HardcodedText` baseline is empty; treat as errors in `app/build.gradle.kts`
- [X] T082 [P] Add Dependabot CVE-scanning verification step in `.github/workflows/android-ci.yml`
- [X] T083 [P] Refresh `docs/glossary.md` with any new user-visible terms introduced during US1–US3
- [X] T084 Run [quickstart.md → Constitution-gate validation](quickstart.md#constitution-gate-validation) manually on a physical device and attach results to the merge PR
- [X] T085 Tag baseline benchmark numbers in `app/src/androidTest/java/com/autocharge/app/benchmark/BENCHMARK_BASELINES.md` after a first clean run

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: no dependencies
- **Foundational (Phase 2)**: depends on Setup; BLOCKS all user-story phases
- **User Story 2 (Phase 3, P1)**: depends on Foundational; BLOCKS US1 in practice (US1's E2E run needs a configured charger)
- **User Story 1 (Phase 4, P1)**: depends on Foundational + US2 (for the configured-charger precondition); is the MVP slice
- **User Story 3 (Phase 5, P2)**: depends on Foundational + US1 (the threshold-change-while-running guarantee requires the running monitor)
- **Polish (Phase 6)**: depends on US1 (the system must work end-to-end first)

### Within each user story

- All test tasks (T0xx with [P]) for a story can run in parallel — they live in distinct files
- Tests MUST be written and observed failing BEFORE the matching implementation task
- Pure-domain (decision engine, validator, entities) before persistence-touching tasks
- Persistence + network before the service
- Service + receivers before the UI that depends on them
- UI ViewModel before UI Composable

### User story independence note

US2 is a strict prerequisite for US1 because the switch is gated on configuration. The two are still independently *testable* — US2 has its own checklist and its own UI tests; US1 has its own E2E test that bootstraps configuration via direct repository writes (no UI navigation), so US1 tests can run without manually going through the US2 UI flow.

---

## Parallel Execution Examples

### Phase 1 (Setup) — fully parallel after T001

```
Run together: T002, T003, T004, T005, T006, T007, T008, T009, T010, T011
```

### Phase 2 — parallel groups

Pure domain types (no inter-dependencies):

```
Run together: T012/T013, T014/T015, T016, T017, T018, T019
```

(Each pair is "test then impl" sequentially per TDD; the six pairs are parallel to each other.)

Persistence layer (after pure domain):

```
Run together: T020+T021 group, T022+T023 group, T024+T025+T026+T027 group
```

DI + observability + UI baseline (after persistence):

```
Run together: T028+T029, T030+T031, T032, T033, T034, T035, T036
```

### Phase 3 (US2) — all tests in parallel, then implementations

```
Tests in parallel: T037, T038, T039, T040, T041
Then implementations: T042 (P) → T043 → T044 → T045 → T046
```

### Phase 4 (US1) — all tests in parallel, then implementation chains

```
Tests in parallel: T047, T048, T049, T050, T051, T052, T053, T054, T055
(T056 sequenced last among tests because it exercises the assembled system)

Pure / leaf implementations in parallel: T057, T058, T059, T060
Then: T061 (depends on T059 + T060)
Then: T062 (depends on T057 + T058 + T059 + T061)
Then in parallel: T063, T064, T065, T066, T067, T068, T069
```

### Phase 5 (US3) — all tests in parallel

```
Tests in parallel: T070, T071, T072, T073
Implementations: T074 → T075 → T076
```

### Phase 6 (Polish) — fully parallel

```
Run together: T077, T078, T079, T080, T081, T082, T083
Sequential at end: T084, T085
```

---

## Implementation Strategy

### Recommended MVP scope (ship-able after Phase 4)

Phases 1 + 2 + 3 (US2) + 4 (US1) deliver everything needed to demonstrate the
product's value to a user: configure the charger, flip the switch, and watch the
battery stay inside the bracket — including across background, swipe-away, and reboot.
US3 and Polish are valuable refinements but are not required for the headline demo.

### Incremental delivery checkpoints

1. **End of Phase 2** — empty Compose app installs and launches; CI is green.
2. **End of Phase 3** — Settings screen accepts URL + API key; persistence is real;
   nothing happens at the charger yet.
3. **End of Phase 4** — **MVP**. Monitoring works end-to-end. Demoable on a real device.
4. **End of Phase 5** — user-tunable thresholds; full feature set per spec.
5. **End of Phase 6** — perf gates and accessibility hardened; ready for release.
