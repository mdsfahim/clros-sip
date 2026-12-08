package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.telecom.ScheduledCallReminderManager
import com.example.ui.screens.ScheduleFilterIconButton
import com.example.ui.theme.CLrosSipTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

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

  @Test
  fun `schedule filter button hides badge when empty and invokes click`() {
    var clicked = false
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 0,
          onClick = { clicked = true }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recents_schedule_badge").assertDoesNotExist()
    composeTestRule.onNodeWithTag("recents_schedule_button").performClick()
    assertTrue(clicked)
  }

  @Test
  fun `schedule filter button shows count badge when schedules exist and caps at 99 plus`() {
    var clickedCount = 0
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 3,
          onClick = { clickedCount++ }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_badge", useUnmergedTree = true)
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("3")))
    composeTestRule.onNodeWithTag("recents_schedule_button").performClick()
    assertEquals(1, clickedCount)
  }

  @Test
  fun `schedule filter button caps large count badge at 99 plus`() {
    composeTestRule.setContent {
      CLrosSipTheme {
        ScheduleFilterIconButton(
          upcomingCount = 120,
          onClick = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recents_schedule_badge", useUnmergedTree = true)
      .assertIsDisplayed()
      .assert(hasAnyDescendant(hasText("99+")))
  }
}
