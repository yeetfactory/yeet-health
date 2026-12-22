package top.yeetfactory.health.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import kotlinx.coroutines.launch
import top.yeetfactory.health.BuildConfig
import top.yeetfactory.health.HealthApp
import top.yeetfactory.health.MainActivity
import top.yeetfactory.health.R
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.Sample
import top.yeetfactory.health.draw.Board
import top.yeetfactory.health.draw.Faces
import top.yeetfactory.health.draw.Inks

/** The colours a widget can wear. */
enum class WidgetStyle(
    val label: String,
) {
    WALLPAPER("Wallpaper"),
    LIGHT("Light"),
    DARK("Dark"),
    CLEAR("Clear"),
}

/** The receiver behind every widget. Each kind needs its own class, because that's how Android tells them apart. */
abstract class HealthWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = redraw(context, ids)

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        options: Bundle,
    ) = redraw(context, intArrayOf(id))

    override fun onDeleted(
        context: Context,
        ids: IntArray,
    ) = Widgets.forget(context, ids)

    private fun redraw(
        context: Context,
        ids: IntArray,
    ) {
        val kind = WidgetKind.entries.firstOrNull { it.receiver == javaClass } ?: return
        val app = context.applicationContext as HealthApp
        val pending = goAsync()
        app.scope.launch {
            try {
                val health = app.repository.now()
                for (id in ids) Widgets.draw(app, kind, id, health)
            } finally {
                pending.finish()
            }
        }
    }
}

object Widgets {
    private const val TAG = "HealthWidgets"
    private const val PREFS = "widgets"
    private const val NEXT = "next"

    /** Android refuses a widget whose pictures take more memory than about one and a half screens. */
    private const val MOST_PIXELS = 1_900_000f

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The style for widgets added from now on. */
    fun chooseStyle(
        context: Context,
        style: WidgetStyle,
    ) = prefs(context).edit { putString(NEXT, style.name) }

    fun nextStyle(context: Context): WidgetStyle = named(prefs(context).getString(NEXT, null))

    private fun styleOf(
        context: Context,
        id: Int,
    ): WidgetStyle {
        val saved = prefs(context).getString("$id", null)
        if (saved != null) return named(saved)
        return nextStyle(context).also { prefs(context).edit { putString("$id", it.name) } }
    }

    private fun named(name: String?) = WidgetStyle.entries.firstOrNull { it.name == name } ?: WidgetStyle.WALLPAPER

    internal fun forget(
        context: Context,
        ids: IntArray,
    ) = prefs(context).edit { ids.forEach { remove("$it") } }

    fun update(
        context: Context,
        health: Health,
    ) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for (kind in WidgetKind.entries) {
            for (id in manager.getAppWidgetIds(ComponentName(context, kind.receiver))) draw(context, kind, id, health)
        }
    }

    internal fun draw(
        context: Context,
        kind: WidgetKind,
        id: Int,
        health: Health,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val sizes =
            manager
                .getAppWidgetOptions(
                    id,
                ).getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                ?.distinct()
                ?.take(4)
                ?.ifEmpty {
                    null
                }
                ?: listOf(sizeOf(kind))
        manager.updateAppWidget(id, views(context, kind, health, styleOf(context, id), sizes))
    }

    private fun sizeOf(kind: WidgetKind) = SizeF(kind.columns * 88f, kind.rows * 98f - 8)

    private fun views(
        context: Context,
        kind: WidgetKind,
        health: Health,
        style: WidgetStyle,
        sizes: List<SizeF>,
    ): RemoteViews {
        val pictures = sizes.size * if (style == WidgetStyle.WALLPAPER) 2 else 1
        val area = sizes.sumOf { (it.width * it.height).toDouble() }.toFloat() / sizes.size
        val density = context.resources.displayMetrics.density
        val scale = minOf(density, kotlin.math.sqrt(MOST_PIXELS / pictures / area))
        return RemoteViews(sizes.associateWith { view(context, kind, health, style, it, scale) })
    }

    private fun view(
        context: Context,
        kind: WidgetKind,
        health: Health,
        style: WidgetStyle,
        size: SizeF,
        scale: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget)
        val format = Format(DateFormat.is24HourFormat(context), health.settings.miles)
        val (light, dark) = inks(context, style)

        fun picture(inks: Inks) = Icon.createWithBitmap(paint(context, kind, health, format, inks, size, scale))
        if (light ==
            dark
        ) {
            views.setImageViewIcon(R.id.picture, picture(light))
        } else {
            views.setIcon(R.id.picture, "setImageIcon", picture(light), picture(dark))
        }
        views.setColorStateList(
            android.R.id.background,
            "setBackgroundTintList",
            ColorStateList.valueOf(light.card),
            ColorStateList.valueOf(dark.card),
        )
        views.setContentDescription(android.R.id.background, kind.say(health, format))
        views.setOnClickPendingIntent(android.R.id.background, open(context, kind))
        return views
    }

    private fun open(
        context: Context,
        kind: WidgetKind,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            1000 + kind.ordinal,
            MainActivity.intent(context, kind.opens),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun paint(
        context: Context,
        kind: WidgetKind,
        health: Health,
        format: Format,
        inks: Inks,
        size: SizeF,
        scale: Float,
    ): Bitmap {
        val bitmap = createBitmap(maxOf(1, (size.width * scale).toInt()), maxOf(1, (size.height * scale).toInt()))
        val faces = Faces.load(context)
        Canvas(bitmap).withScale(scale, scale) { kind.draw(Scene(Board(this, size.width, size.height, inks, faces), health, format)) }
        return bitmap
    }

    fun inks(
        context: Context,
        style: WidgetStyle,
    ): Pair<Inks, Inks> =
        when (style) {
            WidgetStyle.LIGHT -> Inks.Light to Inks.Light
            WidgetStyle.DARK -> Inks.Dark to Inks.Dark
            WidgetStyle.CLEAR -> clear to clear
            WidgetStyle.WALLPAPER -> wallpaper(context, false) to wallpaper(context, true)
        }

    /** White on a thin veil, for people who want to see their wallpaper. */
    private val clear =
        Inks.Dark.copy(
            card = 0x47000000,
            well = 0x33FFFFFF,
            ink = 0xFFFFFFFF.toInt(),
            sub = 0xD9FFFFFF.toInt(),
            line = 0x40FFFFFF,
            dim = 0x59FFFFFF,
            sleep = 0xFFFFFFFF.toInt(),
            sleep2 = 0xCCFFFFFF.toInt(),
            sleep3 = 0x99FFFFFF.toInt(),
            heart = 0xFFFFFFFF.toInt(),
            move = 0xFFFFC2A1.toInt(),
            good = 0xFFFFFFFF.toInt(),
        )

    /** Android's own colours from the wallpaper, so a widget sits quietly next to the phone's. */
    private fun wallpaper(
        context: Context,
        dark: Boolean,
    ): Inks {
        fun color(id: Int) = context.getColor(id)
        return if (dark) {
            Inks.Dark.copy(
                card = color(android.R.color.system_accent2_900),
                well = color(android.R.color.system_accent2_800),
                ink = color(android.R.color.system_accent1_50),
                sub = color(android.R.color.system_accent2_200),
                line = color(android.R.color.system_accent2_800),
                dim = color(android.R.color.system_accent2_700),
                sleep = color(android.R.color.system_accent1_200),
                sleep2 = color(android.R.color.system_accent1_400),
                sleep3 = color(android.R.color.system_accent1_600),
                heart = color(android.R.color.system_accent1_200),
                move = color(android.R.color.system_accent3_200),
                good = color(android.R.color.system_accent1_200),
            )
        } else {
            Inks.Light.copy(
                card = color(android.R.color.system_accent1_50),
                well = color(android.R.color.system_accent2_100),
                ink = color(android.R.color.system_accent1_900),
                sub = color(android.R.color.system_accent2_700),
                line = color(android.R.color.system_accent2_200),
                dim = color(android.R.color.system_accent2_200),
                sleep = color(android.R.color.system_accent1_700),
                sleep2 = color(android.R.color.system_accent1_500),
                sleep3 = color(android.R.color.system_accent1_300),
                heart = color(android.R.color.system_accent1_600),
                move = color(android.R.color.system_accent3_600),
                good = color(android.R.color.system_accent1_600),
            )
        }
    }

    /** Asks the launcher to add one. Returns false when the launcher can't. */
    fun add(
        context: Context,
        kind: WidgetKind,
        style: WidgetStyle,
        health: Health,
    ): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        chooseStyle(context, style)
        // Without this the launcher asks "add this?" over an empty box.
        val look =
            Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views(context, kind, health, style, listOf(sizeOf(kind))))
            }
        return manager.requestPinAppWidget(ComponentName(context, kind.receiver), look, null)
    }

    /**
     * Gives Android's widget picker real pictures, drawn from invented data. Android only allows this now and then, so
     * it happens once for each version of the app, and carries on next time if it's told to stop.
     */
    fun publishPreviews(context: Context) {
        val done = prefs(context).getInt("previews", 0)
        val from = if (done / 100 == BuildConfig.VERSION_CODE) done % 100 else 0
        if (from >= WidgetKind.entries.size) return
        val manager = AppWidgetManager.getInstance(context) ?: return
        val sample = Sample.health()
        for (kind in WidgetKind.entries.drop(from)) {
            val views = views(context, kind, sample, WidgetStyle.WALLPAPER, listOf(sizeOf(kind)))
            val both = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
            val taken =
                runCatching { manager.setWidgetPreview(ComponentName(context, kind.receiver), both, views) }
                    .onFailure { Log.w(TAG, "No preview for ${kind.name}", it) }
                    .getOrDefault(false)
            if (!taken) return
            prefs(context).edit { putInt("previews", BuildConfig.VERSION_CODE * 100 + kind.ordinal + 1) }
        }
    }
}
