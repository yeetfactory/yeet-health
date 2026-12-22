package top.yeetfactory.health.data

import org.json.JSONArray
import org.json.JSONObject
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.SLOT_MINUTES
import top.yeetfactory.health.core.Stage

/** A copy of everything the app holds, as plain JSON that any other tool can read. */
object Export {
    fun json(health: Health): String =
        JSONObject()
            .put("app", "Yeet Health")
            .put("version", 1)
            .put("slotMinutes", SLOT_MINUTES)
            .put(
                "days",
                JSONArray(
                    health.days.values.sortedBy { it.date }.map { day ->
                        JSONObject()
                            .put("date", day.date.toString())
                            .put("steps", day.totalSteps)
                            .put("distanceMetres", day.distance)
                            .put("energyKcal", day.energy)
                            .put("restingHeartRate", day.resting)
                            .put("hrvMs", day.hrv)
                            .put("breathingRate", day.breathing)
                            .put("skinTemperatureDelta", day.skin)
                            .put("heartRate", JSONArray(day.heart.toList()))
                    },
                ),
            ).put(
                "nights",
                JSONArray(
                    health.nights.values.sortedBy { it.day }.map { night ->
                        JSONObject()
                            .put("day", night.day.toString())
                            .put("start", night.start)
                            .put("end", night.end)
                            .put("asleepMinutes", night.asleepMinutes)
                            .put("stages", JSONObject(Stage.entries.associate { it.name.lowercase() to night.minutes(it) }))
                    },
                ),
            ).put(
                "workouts",
                JSONArray(
                    health.workouts.map { workout ->
                        JSONObject()
                            .put("start", workout.start)
                            .put("end", workout.end)
                            .put("type", workout.kind.label)
                            .put("title", workout.title)
                            .put("distanceMetres", workout.distance)
                            .put("energyKcal", workout.energy)
                            .put("averageHeartRate", workout.average)
                            .put("route", JSONArray(workout.route.map { JSONArray(listOf(it.time, it.lat, it.lng)) }))
                    },
                ),
            ).put("weights", JSONArray(health.weights.map { JSONObject().put("time", it.time).put("kg", it.kg) }))
            .toString(2)
}
