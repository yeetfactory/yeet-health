package top.yeetfactory.health.draw

import top.yeetfactory.health.core.DeviceKind

/** Simple drawings of a band, a watch and a phone. Health Connect names a device but has no picture of it. */
object DeviceArt {
    private const val SHELL = 0xFF0C0E12.toInt()
    private const val STRAP = 0xFF3A3F47.toInt()
    private const val GLASS = 0xFF2A2D33.toInt()
    private const val NIGHT_SHELL = 0xFF34393F.toInt()
    private const val NIGHT_STRAP = 0xFF4B515A.toInt()
    private const val NIGHT_GLASS = 0xFF0C0E12.toInt()

    /** Fills the board's height and stands in the middle of its width. */
    fun draw(
        board: Board,
        kind: DeviceKind,
        night: Boolean,
    ) = with(board) {
        val u = height / 180
        val x = width / 2
        val shell = if (night) NIGHT_SHELL else SHELL
        val strap = if (night) NIGHT_STRAP else STRAP
        val glass = if (night) NIGHT_GLASS else GLASS
        when (kind) {
            DeviceKind.BAND -> {
                box(x - 26 * u, 0f, 52 * u, 180 * u, 18 * u, shell)
                box(x - 26 * u, 47 * u, 52 * u, 86 * u, 0f, strap)
                box(x - 33 * u, 56 * u, 66 * u, 68 * u, 20 * u, shell)
                box(x - 25 * u, 64 * u, 50 * u, 52 * u, 14 * u, glass)
                box(x - 3 * u, 84 * u, 6 * u, 12 * u, 2.5f * u, inks.heart)
            }

            DeviceKind.WATCH -> {
                box(x - 26 * u, 0f, 52 * u, 180 * u, 16 * u, shell)
                dot(x, 90 * u, 52 * u, inks.card)
                dot(x, 90 * u, 47 * u, shell)
                dot(x, 90 * u, 38 * u, glass)
                pulse(this, x - 27 * u, 90 * u, 54 * u)
            }

            DeviceKind.PHONE -> {
                box(x - 44 * u, 0f, 88 * u, 180 * u, 18 * u, shell)
                box(x - 38 * u, 6 * u, 76 * u, 168 * u, 13 * u, inks.card)
                box(x - 8 * u, 14 * u, 16 * u, 5 * u, 2.5f * u, shell)
                box(x - 28 * u, 34 * u, 56 * u, 40 * u, 8 * u, inks.dim)
                box(x - 28 * u, 82 * u, 25 * u, 30 * u, 8 * u, inks.dim)
                box(x + 3 * u, 82 * u, 25 * u, 30 * u, 8 * u, inks.dim)
                pulse(this, x - 23 * u, 54 * u, 46 * u)
            }
        }
    }

    private fun pulse(
        board: Board,
        x: Float,
        y: Float,
        width: Float,
    ) {
        val s = width / 54
        val points = listOf(0 to 0, 14 to 0, 22 to -16, 32 to 15, 39 to 0, 54 to 0)
        board.stroke(Board.straight(points.map { (px, py) -> x + px * s to y + py * s }), board.inks.heart, 4 * s)
    }
}
