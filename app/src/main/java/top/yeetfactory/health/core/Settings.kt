package top.yeetfactory.health.core

enum class ThemeMode(
    val label: String,
) {
    SYSTEM("Match phone"),
    LIGHT("Light"),
    DARK("Dark"),
}

data class Settings(
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val device: DeviceKind = DeviceKind.BAND,
    val stepGoal: Int = 10_000,
    /** Minutes of sleep. */
    val sleepGoal: Int = 480,
    /** Minutes a week. The World Health Organization suggests at least 150. */
    val activeGoal: Int = 150,
    val weightGoal: Double? = null,
    val birthYear: Int? = null,
    val miles: Boolean = false,
    /** The phone taps with each beat on the live screen. */
    val tap: Boolean = true,
    val notices: Set<NoticeKind> = NoticeKind.entries.filter { it.byDefault }.toSet(),
    /** The Bluetooth address of the heart rate sensor used last, so the next connection is quick. */
    val sensor: String? = null,
)
