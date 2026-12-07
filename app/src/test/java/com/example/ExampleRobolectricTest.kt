package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.telecom.ScheduledCallReminderManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CLros Phone", appName)
  }

  @Test
  fun `scheduled call reminder creates notification channel`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ScheduledCallReminderManager.ensureChannel(context)
    val nm = context.getSystemService(NotificationManager::class.java)
    assertNotNull(nm?.getNotificationChannel(ScheduledCallReminderManager.CHANNEL_ID))
  }
}
