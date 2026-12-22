package top.yeetfactory.health.widget

import android.app.Application
import android.content.Context
import android.util.SizeF
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Sample
import top.yeetfactory.health.core.Settings
import top.yeetfactory.health.core.tuesday
import top.yeetfactory.health.core.utc
import top.yeetfactory.health.draw.Inks
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class WidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val format = Format(false, locale = Locale.US)
    private val full = Sample.health(tuesday, utc)
    private val empty = Health(tuesday.atTime(9, 0), utc, Settings(), emptyList(), emptyList(), emptyList(), emptyList())
    private val sizes = listOf(SizeF(70f, 80f), SizeF(170f, 85f), SizeF(170f, 190f), SizeF(360f, 190f), SizeF(360f, 400f))

    @Test fun `every widget draws at every size, with data and without`() {
        for (kind in WidgetKind.entries) {
            for (size in sizes) {
                for (health in listOf(full, empty)) {
                    val picture = Widgets.paint(context, kind, health, format, Inks.Light, size, 1f)
                    val pixels =
                        IntArray(
                            picture.width * picture.height,
                        ).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }
                    assertTrue("${kind.name} is blank at $size", pixels.any { it != 0 })
                }
            }
        }
    }

    @Test fun `every widget says what it shows`() {
        for (kind in WidgetKind.entries) assertTrue(kind.name, kind.say(full, format).isNotBlank() && kind.say(empty, format).isNotBlank())
        assertEquals("Readiness ${full.readiness(tuesday)?.score}", WidgetKind.READINESS.say(full, format))
    }
}
