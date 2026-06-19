package com.autocharge.app

import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * Bare activity used by instrumented Compose UI tests so they don't pull in
 * `MainActivity`'s full nav graph. Hilt fields are injected into the host
 * `@AndroidEntryPoint`s rendered inside it (Settings/MainViewModel get their
 * graph via `hiltViewModel()`).
 */
@AndroidEntryPoint
class HiltTestActivity : ComponentActivity()
