package com.messages.app.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun installApk_mustOpenUnknownSourcesSettingsWhenCanRequestPackageInstallsIsFalse() {
        val shadowPackageManager = shadowOf(context.packageManager)
        shadowPackageManager.setCanRequestPackageInstalls(false)

        val apkFile = File(context.cacheDir, "update.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }

        AppUpdateManager.installApk(context, apkFile)

        val shadowApp = shadowOf(context as Application)
        val startedIntent = shadowApp.nextStartedActivity
        assertNotNull("Settings intent should have been launched", startedIntent)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, startedIntent.action)
        assertEquals(Uri.parse("package:${context.packageName}"), startedIntent.data)
        assertTrue(
            "FLAG_ACTIVITY_NEW_TASK must be set",
            startedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0,
        )
    }
}
