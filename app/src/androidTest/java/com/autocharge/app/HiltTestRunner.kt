package com.autocharge.app

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Custom JUnit runner that swaps the real [AutoChargeApplication] for
 * Hilt's [HiltTestApplication] during instrumented tests so the test graph can
 * be assembled per-test without booting the production object graph (Timber
 * trees, notification channels, etc.).
 */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        cl: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(cl, HiltTestApplication::class.java.name, context)
}
