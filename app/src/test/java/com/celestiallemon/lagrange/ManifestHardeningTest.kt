package com.celestiallemon.lagrange

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ManifestHardeningTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the app cannot reach the network and opts out of OS backups`() {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions.orEmpty().toSet()
        assertFalse("INTERNET must never be requested", "android.permission.INTERNET" in requested)
        assertFalse("android.permission.ACCESS_NETWORK_STATE" in requested)
        assertFalse("SYSTEM_ALERT_WINDOW must never be requested", "android.permission.SYSTEM_ALERT_WINDOW" in requested)
        assertEquals(0, info.applicationInfo!!.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `no accessibility service or focus tile is registered and the notification listener remains`() {
        @Suppress("DEPRECATION")
        val services = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES)
            .services.orEmpty()
        val permissions = services.mapNotNull { it.permission }.toSet()
        assertFalse("android.permission.BIND_ACCESSIBILITY_SERVICE" in permissions)
        assertFalse("android.permission.BIND_QUICK_SETTINGS_TILE" in permissions)
        assertTrue("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" in permissions)
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse(manifest.contains("android.accessibilityservice.AccessibilityService"))
        assertFalse(manifest.contains("android.service.quicksettings.action.QS_TILE"))
    }

    @Test
    fun `widget receiver remains declared`() {
        val pm = context.packageManager
        val widget = pm.getReceiverInfo(
            android.content.ComponentName(context, com.celestiallemon.lagrange.widget.LagrangeWidgetReceiver::class.java),
            PackageManager.ComponentInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
        )
        assertTrue(widget.metaData?.containsKey("android.appwidget.provider") == true)

        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        // Boot refresh receiver only takes system broadcasts.
        val boot = pm.getReceiverInfo(
            android.content.ComponentName(context, com.celestiallemon.lagrange.widget.BootRefreshReceiver::class.java),
            PackageManager.ComponentInfoFlags.of(0),
        )
        assertFalse(boot.exported)

        val info = File("src/main/res/xml/lagrange_widget_info.xml").readText()
        assertTrue("the widget is redrawn by the app, never polled", info.contains("android:updatePeriodMillis=\"0\""))
    }

    @Test
    fun `digest notification channels are distinct`() {
        val ids = listOf(
            com.celestiallemon.lagrange.digest.DigestNotifier.CHANNEL_DAILY,
            com.celestiallemon.lagrange.digest.DigestNotifier.CHANNEL_WEEKLY,
            com.celestiallemon.lagrange.digest.DigestNotifier.CHANNEL_COVERAGE,
        )
        assertEquals(listOf("lagrange_daily_digest", "lagrange_weekly_digest", "lagrange_coverage_alerts"), ids)
        com.celestiallemon.lagrange.digest.DigestNotifier(context).ensureChannels()
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        ids.forEach { assertTrue(it, nm.getNotificationChannel(it) != null) }
    }

    @Test
    fun `merged source manifest keeps backup exclusions for the database and datastore`() {
        val rules = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(rules.contains("cloud-backup") && rules.contains("device-transfer"))
        assertTrue(rules.contains("domain=\"database\""))
        assertTrue(rules.contains("domain=\"file\""))
    }
}
