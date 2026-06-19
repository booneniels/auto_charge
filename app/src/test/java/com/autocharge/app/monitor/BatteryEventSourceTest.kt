package com.autocharge.app.monitor

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BatteryEventSourceTest {

    private lateinit var source: BatteryEventSource

    @Before
    fun setUp() {
        source = BatteryEventSource(
            context = ApplicationProvider.getApplicationContext(),
            clock = { 1_234L },
        )
    }

    private fun intent(level: Int, scale: Int): Intent =
        Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, level)
            putExtra(BatteryManager.EXTRA_SCALE, scale)
        }

    @Test
    fun `level 50 of scale 100 yields 50 percent`() {
        val sample = source.emit(intent(50, 100))
        assertNotNull(sample)
        assertEquals(50, sample!!.percent)
        assertEquals(1_234L, sample.timestampMs)
    }

    @Test
    fun `level 1 of scale 100 yields 1 percent`() {
        assertEquals(1, source.emit(intent(1, 100))!!.percent)
    }

    @Test
    fun `level 100 of scale 100 yields 100 percent`() {
        assertEquals(100, source.emit(intent(100, 100))!!.percent)
    }

    @Test
    fun `level higher than scale clamps to 100`() {
        assertEquals(100, source.emit(intent(101, 100))!!.percent)
    }

    @Test
    fun `non-100 scale is converted proportionally`() {
        // level=125 scale=500 → 25%
        assertEquals(25, source.emit(intent(125, 500))!!.percent)
    }

    @Test
    fun `missing level returns null`() {
        val sample = source.emit(Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_SCALE, 100)
        })
        assertNull(sample)
    }

    @Test
    fun `zero scale returns null instead of dividing by zero`() {
        assertNull(source.emit(intent(50, 0)))
    }
}
