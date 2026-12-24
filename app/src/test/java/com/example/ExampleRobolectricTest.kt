package com.example

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.MinalogSplashCard
import com.example.widget.AffirmationWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeRule = createComposeRule()

  @Test
  fun `app name matches Minalog`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Minalog", context.getString(R.string.app_name))
    assertEquals("Minalog Affirmation", context.getString(R.string.widget_name))
    assertEquals("About Minalog", context.getString(R.string.settings_about_title))
  }

  @Test
  fun `minalog splash card displays wordmark and tagline`() {
    composeRule.setContent { MinalogSplashCard() }
    composeRule.onNodeWithTag("minalog_splash_card").assertIsDisplayed()
    composeRule.onNodeWithText("minalog").assertIsDisplayed()
    composeRule.onNodeWithText("Your Personal Thought Space.").assertIsDisplayed()
  }

  @Test
  fun `main activity launches cleanly`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()
    assertFalse(activity.isFinishing)
  }

  @Test
  fun `widget receiver is registered for appwidget updates`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val packageManager = context.packageManager
    val intent =
      Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
        component = ComponentName(context, AffirmationWidgetProvider::class.java)
      }

    val receivers =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.queryBroadcastReceivers(
          intent,
          PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        packageManager.queryBroadcastReceivers(intent, PackageManager.GET_META_DATA)
      }

    assertTrue(
      "AffirmationWidgetProvider must be registered in AndroidManifest",
      receivers.any { it.activityInfo.name == AffirmationWidgetProvider::class.java.name },
    )
  }

  @Test
  fun `manifest requests no internet or unnecessary permissions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val packageInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
      }

    val permissions = packageInfo.requestedPermissions?.toList().orEmpty()
    assertFalse(
      "Offline app must not declare INTERNET permission",
      permissions.contains(Manifest.permission.INTERNET),
    )
    assertFalse(
      "Offline app must not declare ACCESS_NETWORK_STATE permission",
      permissions.contains(Manifest.permission.ACCESS_NETWORK_STATE),
    )
  }
}
