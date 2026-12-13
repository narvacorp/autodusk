package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SleepSettings
import com.example.scheduler.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches NightGuard Sleep`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NightGuard Sleep", appName)
    }

    @Test
    fun `midnight crossover schedule detects active window accurately`() {
        val settings = SleepSettings(
            startHour = 22,
            startMinute = 0,
            endHour = 6,
            endMinute = 0
        )

        val at2330 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }
        val at0215 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 15)
        }
        val at1400 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
        }

        assertTrue(AlarmScheduler.isCurrentlyInsideWindow(settings, at2330))
        assertTrue(AlarmScheduler.isCurrentlyInsideWindow(settings, at0215))
        assertFalse(AlarmScheduler.isCurrentlyInsideWindow(settings, at1400))
    }
}
