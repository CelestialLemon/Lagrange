package com.celestiallemon.lagrange.system

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class PermissionHealthTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `usage and notification access still have their own settings screens`() {
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, PermissionHealthChecker.usageAccessIntent(context).action)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, PermissionHealthChecker.notificationAccessIntent(context).action)
        val health = PermissionHealthChecker.check(context)
        assertEquals(health.usageAccess && health.notificationAccess, health.coreReady)
    }
}
