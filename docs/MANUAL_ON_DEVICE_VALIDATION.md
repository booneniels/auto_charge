# Manual On-Device Validation Runbook

Pre-release manual checklist for verifying the constitutional non-functional
requirements that cannot be exercised in CI on an emulator-only pipeline.
Constitution Principle II — Performance Discipline — requires these to be re-run
and signed off before every public release.

## Pre-flight

1. Install a `release` (or `releaseDebuggable`) build of the app on a real
   Android device (minSdk 26 or higher).
2. Configure a working charging point URL + API key in Settings → tap
   **Test connection**, expect a success snackbar.
3. Toggle the main switch ON. Confirm the persistent monitoring notification
   appears within 1 s.
4. Open `adb shell dumpsys deviceidle` and confirm the app appears in
   `whitelist` (battery-optimization exemption granted via reliability banner).

## Functional walk-through

| # | Action | Expected outcome |
|---|--------|------------------|
| 1 | `adb shell dumpsys battery set level 15 && adb shell dumpsys battery set status 3` | Within ≤ 2 s app issues `POST /charge/start`; action log shows SUCCESS; latch = `BelowLow`. |
| 2 | `adb shell dumpsys battery set level 50` | No new HTTP call; latch transitions to `BetweenThresholds`. |
| 3 | `adb shell dumpsys battery set level 85` | App issues `POST /charge/stop`; latch = `AboveHigh`. |
| 4 | Force-stop the app, then `adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p com.autocharge.app` | Monitoring notification reappears within 3 s of next foreground service start. |
| 5 | Disconnect Wi-Fi, set battery to 19 % | First attempt fails network; user gets a failure notification within ≤ 35 s (after the 3-attempt retry budget elapses). |
| 6 | TalkBack ON, swipe across every Main + Settings control | Every control announces a meaningful label; no "unlabeled button" reads. |
| 7 | Re-run `adb shell dumpsys battery reset` | App stops sending commands; status card reverts to live battery. |

## Non-functional checks

- **Battery delta**: leave the app monitoring for 8 hours with the screen off.
  Battery delta attributable to `com.autocharge.app` in `adb shell dumpsys
  batterystats --charged com.autocharge.app` must be ≤ 1 % (constitution).
- **Cold-launch time**: run `:benchmark:connectedBenchmarkAndroidTest`. p95
  must be ≤ 600 ms. Update [BENCHMARK_BASELINES.md](BENCHMARK_BASELINES.md).
- **Decision latency**: run `:app:testDebugUnitTest --tests "*ChargingDecisionEnginePerfTest"`.
  Must report ≤ 250 µs / call.

## Sign-off

Record the device, OS build, app `versionCode`, and a checkbox per row in the
release PR description. A failing row blocks the release until either the
defect is fixed or the constitution is amended.
