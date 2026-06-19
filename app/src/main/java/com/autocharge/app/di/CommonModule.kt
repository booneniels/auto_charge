package com.autocharge.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlin.random.Random
import kotlinx.coroutines.delay

fun interface Sleeper {
    suspend fun sleep(ms: Long)
}

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {

    @Provides
    fun provideClock(): () -> Long = { System.currentTimeMillis() }

    @Provides
    fun provideRandom(): Random = Random.Default

    @Provides
    fun provideSleeper(): Sleeper = Sleeper { delay(it) }
}
