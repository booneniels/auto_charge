# Benchmark Baselines

Tracks the **most recently recorded** values for the constitutional
performance budgets. Updated by the release engineer at every minor release
after running the benchmark suite on the reference device.

## Reference device

- **Model**: _TBD — populate at first release_
- **OS**: _TBD_
- **Build type**: `:app:assembleBenchmark`

## Metrics

| Metric | Budget (constitution) | Last recorded | Recorded on | Recorded by |
|--------|-----------------------|---------------|-------------|-------------|
| Cold launch p95 | ≤ 600 ms | _not yet measured_ | — | — |
| Cold launch p50 | informational | _not yet measured_ | — | — |
| Decision engine latency (per call, JVM) | ≤ 1 ms | _not yet measured_ | — | — |
| 8-hour idle battery delta | ≤ 1 % | _not yet measured_ | — | — |
| Action dispatch latency end-to-end | ≤ 2 s wall-clock from BatterySample to HTTP send | _not yet measured_ | — | — |

## How to refresh

1. `./gradlew :benchmark:connectedBenchmarkAndroidTest` on the reference device.
2. `./gradlew :app:testDebugUnitTest --tests "*ChargingDecisionEnginePerfTest"`.
3. Run the manual scripted scenario in [MANUAL_ON_DEVICE_VALIDATION.md](MANUAL_ON_DEVICE_VALIDATION.md).
4. Update the table above, commit alongside the release tag.

A regression of any cell against its budget MUST be triaged before the
release ships (constitution: Performance Discipline).
