package com.autocharge.app.observability

import com.autocharge.app.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/**
 * Plants the right [Timber.Tree] for the current build:
 *
 *  - debug → [Timber.DebugTree] (full message, line info)
 *  - release → [RedactingReleaseTree] (Log.i+ only, secret-redacting)
 */
@Singleton
class LogTreePlanter @Inject constructor() {
    fun plant() {
        if (Timber.treeCount > 0) return
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(RedactingReleaseTree())
        }
    }
}
