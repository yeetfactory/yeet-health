package top.yeetfactory.health.draw

import androidx.core.graphics.ColorUtils
import top.yeetfactory.health.core.Stage
import top.yeetfactory.health.core.Zone

/** Every colour in the app, as plain numbers so widgets can use them too. */
data class Inks(
    val page: Int,
    val card: Int,
    /** A soft fill inside a card. */
    val well: Int,
    val ink: Int,
    val sub: Int,
    val line: Int,
    /** Your usual, and anything that isn't today. */
    val dim: Int,
    val sleep: Int,
    val sleep2: Int,
    val sleep3: Int,
    val heart: Int,
    val move: Int,
    val good: Int,
    val steady: Int,
    val hard: Int,
) {
    fun of(stage: Stage): Int =
        when (stage) {
            Stage.AWAKE -> move
            Stage.REM -> sleep2
            Stage.LIGHT -> sleep3
            Stage.DEEP -> sleep
        }

    fun of(zone: Zone): Int =
        when (zone) {
            Zone.PEAK -> heart
            Zone.HARD -> hard
            Zone.STEADY -> steady
            Zone.LIGHT -> sleep
            Zone.REST -> dim
        }

    private fun all() = listOf(page, card, well, ink, sub, line, dim, sleep, sleep2, sleep3, heart, move, good, steady, hard)

    /** Between this and [other], for fading from light to dark. */
    fun mix(
        other: Inks,
        share: Float,
    ): Inks {
        if (share <= 0f) return this
        if (share >= 1f) return other
        return of(all().zip(other.all()) { a, b -> ColorUtils.blendARGB(a, b, share) })
    }

    companion object {
        private fun of(all: List<Int>) =
            Inks(
                all[0],
                all[1],
                all[2],
                all[3],
                all[4],
                all[5],
                all[6],
                all[7],
                all[8],
                all[9],
                all[10],
                all[11],
                all[12],
                all[13],
                all[14],
            )

        private fun rgb(value: Long) = value.toInt()

        val Light =
            Inks(
                page = rgb(0xFFF2F3F5),
                card = rgb(0xFFFFFFFF),
                well = rgb(0xFFF2F3F5),
                ink = rgb(0xFF0C0E12),
                sub = rgb(0xFF5D636D),
                line = rgb(0xFFE3E5E9),
                dim = rgb(0xFFD8DBE0),
                sleep = rgb(0xFF4F55E3),
                sleep2 = rgb(0xFF8F94F2),
                sleep3 = rgb(0xFFC3C6FA),
                heart = rgb(0xFFE02D55),
                move = rgb(0xFFE8590C),
                good = rgb(0xFF0B7A62),
                steady = rgb(0xFFFFB21F),
                hard = rgb(0xFFFF6A26),
            )
        val Dark =
            Inks(
                page = rgb(0xFF050607),
                card = rgb(0xFF131518),
                well = rgb(0xFF202327),
                ink = rgb(0xFFF5F6F8),
                sub = rgb(0xFF9CA3AE),
                line = rgb(0xFF262A2F),
                dim = rgb(0xFF33383F),
                sleep = rgb(0xFF7A80FF),
                sleep2 = rgb(0xFF6268DE),
                sleep3 = rgb(0xFF474CA3),
                heart = rgb(0xFFFF5577),
                move = rgb(0xFFFF8142),
                good = rgb(0xFF45D3AC),
                steady = rgb(0xFFFFB21F),
                hard = rgb(0xFFFF8142),
            )
    }
}
