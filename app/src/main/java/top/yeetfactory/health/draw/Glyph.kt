package top.yeetfactory.health.draw

import android.graphics.Paint
import androidx.core.graphics.PathParser
import androidx.core.graphics.withTranslation

/** Line icons on a 24 by 24 grid. [solid] is a part that's always filled. */
enum class Glyph(
    val path: String,
    val solid: String? = null,
) {
    TODAY("M4 11.2L12 4.5L20 11.2V18.5A1.5 1.5 0 0 1 18.5 20H5.5A1.5 1.5 0 0 1 4 18.5Z"),
    SLEEP("M20 14.3A8.3 8.3 0 1 1 9.7 4A6.8 6.8 0 0 0 20 14.3Z"),
    FITNESS("M3 12H7L10 5L14 19L17 12H21"),
    HEART("M12 20C5 15.5 3.5 12 3.5 9A4.3 4.3 0 0 1 12 7.5A4.3 4.3 0 0 1 20.5 9C20.5 12 19 15.5 12 20Z"),
    TRENDS("M5 20V13M12 20V5M19 20V10"),
    THEME("M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12", "M12 4A8 8 0 0 1 12 20Z"),
    BACK("M14.5 5.5L8 12L14.5 18.5"),
    NEXT("M9 5.5L15.5 12L9 18.5"),
    CHECK("M5 12.5L10 17.5L19 7.5"),
    PLUS("M12 5V19M5 12H19"),
    MINUS("M5 12H19"),
    CLOSE("M6 6L18 18M18 6L6 18"),
    BELL("M6 16.5V11A6 6 0 0 1 18 11V16.5L19.5 18H4.5ZM10 20.5H14"),
    SHOE("M4 7V17H20V14.5L14 12L10 7ZM4 14H20"),
    PLAY("M8 5.5V18.5L18.5 12Z", "M8 5.5V18.5L18.5 12Z"),
    STOP(
        "M9 7H15A2 2 0 0 1 17 9V15A2 2 0 0 1 15 17H9A2 2 0 0 1 7 15V9A2 2 0 0 1 9 7Z",
        "M9 7H15A2 2 0 0 1 17 9V15A2 2 0 0 1 15 17H9A2 2 0 0 1 7 15V9A2 2 0 0 1 9 7Z",
    ),
    BAND(
        "M8 9V19A2 2 0 0 0 10 21H14A2 2 0 0 0 16 19V9M8.5 5.5V4.5A1.5 1.5 0 0 1 10 3H14A1.5 1.5 0 0 1 15.5 4.5V5.5" +
            "M7.75 5.5H16.25A1.75 1.75 0 0 1 16.25 9H7.75A1.75 1.75 0 0 1 7.75 5.5",
    ),
    WATCH(
        "M10 7H14A3 3 0 0 1 17 10V14A3 3 0 0 1 14 17H10A3 3 0 0 1 7 14V10A3 3 0 0 1 10 7ZM9 7L9.5 3H14.5L15 7M9 17L9.5 21H14.5L15 17",
    ),
    PHONE("M9.5 3H14.5A2.5 2.5 0 0 1 17 5.5V18.5A2.5 2.5 0 0 1 14.5 21H9.5A2.5 2.5 0 0 1 7 18.5V5.5A2.5 2.5 0 0 1 9.5 3ZM11 18H13"),
    LINK(
        "M9.5 14.5L14.5 9.5M11 6.5L13 4.5A4.5 4.5 0 0 1 19.5 11L17.5 13M13 17.5L11 19.5A4.5 4.5 0 0 1 4.5 13L6.5 11",
    ),
    STRENGTH("M8.5 12H15.5M6 7.5V16.5M8.5 6V18M15.5 6V18M18 7.5V16.5M3.5 10.5V13.5M20.5 10.5V13.5"),
    SCALE("M8 4H16A4 4 0 0 1 20 8V16A4 4 0 0 1 16 20H8A4 4 0 0 1 4 16V8A4 4 0 0 1 8 4ZM8 10A5.5 5.5 0 0 1 16 10M12 11L13.5 8.5"),
    LUNGS("M12 4V11M12 11L9 13M12 11L15 13M9 8C6 8 4 13 4 18C4 20 8 20 9 17ZM15 8C18 8 20 13 20 18C20 20 16 20 15 17Z"),
    LOCK(
        "M8 10.5H16A2.5 2.5 0 0 1 18.5 13V17.5A2.5 2.5 0 0 1 16 20H8A2.5 2.5 0 0 1 5.5 17.5V13A2.5 2.5 0 0 1 8 10.5ZM8.5 10.5V8A3.5 3.5 0 0 1 15.5 8V10.5",
    ),
    SETTINGS(
        "M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12M12 3.5V6M12 18V20.5M3.5 12H6M18 12H20.5M6 6L7.8 7.8M16.2 16.2L18 18M6 18L7.8 16.2M16.2 7.8L18 6",
    ),
    WIDGETS(
        "M6 4H9A2 2 0 0 1 11 6V9A2 2 0 0 1 9 11H6A2 2 0 0 1 4 9V6A2 2 0 0 1 6 4Z " +
            "M15 4H18A2 2 0 0 1 20 6V9A2 2 0 0 1 18 11H15A2 2 0 0 1 13 9" +
            "V6A2 2 0 0 1 15 4ZM6 13H18A2 2 0 0 1 20 15V18" +
            "A2 2 0 0 1 18 20H6A2 2 0 0 1 4 18V15A2 2 0 0 1 6 13Z",
    ),
    ;

    fun draw(
        board: Board,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        filled: Boolean = false,
    ) {
        val pen =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                strokeWidth = 1.8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        board.canvas.withTranslation(x, y) {
            scale(size / 24, size / 24)
            drawPath(PathParser.createPathFromPathData(path), pen)
            if (solid != null) {
                pen.style = Paint.Style.FILL
                drawPath(PathParser.createPathFromPathData(solid), pen)
            }
        }
    }
}
