package top.yeetfactory.health.draw

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import top.yeetfactory.health.R

/** The app's two fonts: a soft serif for big numbers and headlines, and a plain-spoken sans that stays clear when it's small. */
class Faces(
    private val text: Typeface,
    private val display: Typeface,
) {
    fun of(size: Float): Typeface = if (size >= DISPLAY_FROM) display else text

    companion object {
        /** Text this big or bigger uses the serif. */
        const val DISPLAY_FROM = 20

        fun load(context: Context) =
            Faces(
                ResourcesCompat.getFont(context, R.font.bricolage) ?: Typeface.DEFAULT,
                ResourcesCompat.getFont(context, R.font.fraunces) ?: Typeface.SERIF,
            )
    }
}
