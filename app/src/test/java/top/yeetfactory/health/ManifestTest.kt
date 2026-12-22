package top.yeetfactory.health

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.HealthPermissions
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import top.yeetfactory.health.data.Access
import top.yeetfactory.health.widget.WidgetKind

/** Reads the merged manifest, so a permission added by a library counts too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val requested =
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions
            .orEmpty()
            .toList()

    @Test fun `the app can never reach the internet`() {
        assertTrue("The merged manifest wasn't read", Manifest.permission.POST_NOTIFICATIONS in requested)
        assertFalse("Yeet Health promises that nothing leaves the phone", Manifest.permission.INTERNET in requested)
    }

    @Test fun `the app only ever reads from Health Connect`() {
        assertEquals(emptyList<String>(), requested.filter { it.startsWith("android.permission.health.WRITE") })
    }

    @Test fun `every permission the setup asks for is in the manifest`() {
        val asked =
            Access.entries.flatMap { it.permissions } + HealthPermissions.READ_HEALTH_DATA_HISTORY +
                HealthPermissions.READ_HEALTH_DATA_IN_BACKGROUND
        assertEquals(emptyList<String>(), asked - requested.toSet())
        // Asking for one that no screen explains would be worse than missing one.
        assertEquals(emptyList<String>(), requested.filter { it.startsWith("android.permission.health.") } - asked.toSet())
    }

    @Test fun `every widget has its own receiver`() {
        val receivers =
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_RECEIVERS)
                .receivers
                .orEmpty()
                .map { it.name }
        assertEquals(emptyList<String>(), WidgetKind.entries.map { it.receiver.name } - receivers.toSet())
        assertEquals(
            WidgetKind.entries.size,
            WidgetKind.entries
                .map { it.receiver }
                .toSet()
                .size,
        )
    }
}
