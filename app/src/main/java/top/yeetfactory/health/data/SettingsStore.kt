package top.yeetfactory.health.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.LastBeat
import top.yeetfactory.health.core.NoticeKind
import top.yeetfactory.health.core.Settings
import top.yeetfactory.health.core.ThemeMode

/** Settings, and small bits of sync state that must outlive the process. */
class SettingsStore(
    context: Context,
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("health", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state.asStateFlow()
    val value: Settings get() = state.value

    private val beat = MutableStateFlow(readBeat())
    val lastBeat: StateFlow<LastBeat?> = beat.asStateFlow()

    private val synced = MutableStateFlow(prefs.getLong("syncedAt", 0).takeIf { it > 0 })
    val syncedAt: StateFlow<Long?> = synced.asStateFlow()

    fun change(block: (Settings) -> Settings) {
        state.update(block)
        write(state.value)
    }

    /** Where Health Connect's list of changes was last read up to. */
    var changesToken: String?
        get() = prefs.getString("changesToken", null)
        set(value) = prefs.edit { putString("changesToken", value) }

    /** The permissions the last full read had. Granting another one later means reading everything again. */
    var readWith: Set<String>
        get() = prefs.getStringSet("readWith", null).orEmpty()
        set(value) = prefs.edit { putStringSet("readWith", value) }

    var sent: Set<String>
        get() = prefs.getStringSet("sent", null).orEmpty()
        set(value) = prefs.edit { putStringSet("sent", value.toList().takeLast(200).toSet()) }

    fun heard(last: LastBeat) {
        if (last.time <= (beat.value?.time ?: 0)) return
        beat.value = last
        prefs.edit {
            putLong("beatAt", last.time)
            putInt("beatBpm", last.bpm)
        }
    }

    fun syncedNow(at: Long) {
        synced.value = at
        prefs.edit { putLong("syncedAt", at) }
    }

    fun clear() {
        prefs.edit(commit = true) { clear() }
        state.value = read()
        beat.value = null
        synced.value = null
    }

    private fun readBeat() = prefs.getLong("beatAt", 0).takeIf { it > 0 }?.let { LastBeat(it, prefs.getInt("beatBpm", 0)) }

    private fun read(): Settings {
        val base = Settings()
        return Settings(
            onboarded = prefs.getBoolean("onboarded", base.onboarded),
            theme = named(prefs.getString("theme", null), base.theme),
            device = named(prefs.getString("device", null), base.device),
            stepGoal = prefs.getInt("stepGoal", base.stepGoal),
            sleepGoal = prefs.getInt("sleepGoal", base.sleepGoal),
            activeGoal = prefs.getInt("activeGoal", base.activeGoal),
            weightGoal = prefs.getFloat("weightGoal", 0f).takeIf { it > 0 }?.toDouble(),
            birthYear = prefs.getInt("birthYear", 0).takeIf { it > 0 },
            miles = prefs.getBoolean("miles", base.miles),
            tap = prefs.getBoolean("tap", base.tap),
            notices =
                prefs
                    .getStringSet("notices", null)
                    ?.let { on -> NoticeKind.entries.filter { it.name in on }.toSet() } ?: base.notices,
            sensor = prefs.getString("sensor", null),
        )
    }

    private fun write(settings: Settings) =
        prefs.edit {
            putBoolean("onboarded", settings.onboarded)
            putString("theme", settings.theme.name)
            putString("device", settings.device.name)
            putInt("stepGoal", settings.stepGoal)
            putInt("sleepGoal", settings.sleepGoal)
            putInt("activeGoal", settings.activeGoal)
            putFloat("weightGoal", settings.weightGoal?.toFloat() ?: 0f)
            putInt("birthYear", settings.birthYear ?: 0)
            putBoolean("miles", settings.miles)
            putBoolean("tap", settings.tap)
            putStringSet("notices", settings.notices.map { it.name }.toSet())
            putString("sensor", settings.sensor)
        }

    private inline fun <reified T : Enum<T>> named(
        name: String?,
        otherwise: T,
    ): T = enumValues<T>().firstOrNull { it.name == name } ?: otherwise
}
