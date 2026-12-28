package com.vicolo.chrono.widgets

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** One alarm as Chrono saved it. */
class ChronoAlarm(
    /** The id of the alarm's one-time schedule. Every alarm has one, whatever its type. */
    val id: Long,
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daily: Boolean,
    /** Monday is 1. Only set for weekly alarms. */
    val weekdays: Set<Int>,
    /** When it rings next, or null if it is off. */
    val next: Long?,
    val snoozed: Boolean,
    val skipped: Boolean,
) {
    /** What the alarm will look like once it is switched. */
    fun switched(enable: Boolean) =
        ChronoAlarm(id, label, hour, minute, enable, daily, weekdays, null, snoozed = false, skipped = false)

    /** The next ring, or today at the alarm's time if it is off. */
    fun moment(): Long = next ?: Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
    }.timeInMillis
}

/** Reads the alarm list Chrono keeps in its private storage. Never writes to it. */
object ChronoAlarms {
    const val FILE_NAME = "alarms.txt"
    private const val KNOWN = "known_alarms"

    fun directory(context: Context) = File(context.getDir("flutter", Context.MODE_PRIVATE), "Clock")

    /** Null if the file cannot be read, for example while Chrono is writing it. */
    fun load(context: Context): List<ChronoAlarm>? = try {
        val list = JSONArray(File(directory(context), FILE_NAME).readText())
        (0 until list.length()).map { parse(list.getJSONObject(it)) }
    } catch (_: Exception) {
        null
    }

    private fun parse(json: JSONObject): ChronoAlarm {
        val time = json.getJSONObject("timeOfDay")
        val schedules = json.getJSONArray("schedules")
        val settings = json.getJSONObject("settings")
        val schedule = settings.getJSONObject("Schedule")
        val type = schedule.getInt("Type")
        val enabled = json.optBoolean("enabled")
        val snooze = json.optLong("snoozeTime")
        val planned = if (type == WEEKLY) {
            val days = schedules.getJSONObject(type).getJSONArray("weekdaySchedules")
            (0 until days.length()).map { nextOf(days.getJSONObject(it)) }.filter { it > 0 }.minOrNull() ?: 0
        } else {
            nextOf(schedules.getJSONObject(type))
        }
        val next = if (snooze > 0) snooze else planned
        val days = schedule.optJSONArray("Week Days")
        return ChronoAlarm(
            id = schedules.getJSONObject(0).getJSONObject("alarmRunner").getLong("id"),
            label = settings.optString("Label"),
            hour = time.getInt("hours"),
            minute = time.getInt("minutes"),
            enabled = enabled,
            daily = type == DAILY,
            weekdays = if (type != WEEKLY || days == null) emptySet()
            else (1..days.length()).filter { days.optString(it - 1) == "1" }.toSet(),
            next = next.takeIf { enabled && it > 0 },
            snoozed = snooze > 0,
            skipped = planned > 0 && json.optLong("skippedTime") == planned,
        )
    }

    private fun nextOf(schedule: JSONObject) =
        schedule.getJSONObject("alarmRunner").optLong("currentScheduleDateTime")

    /**
     * Chrono gives an alarm new ids when it is edited. If one id vanished and one
     * appeared since the last look, that was an edit, so its widgets move along.
     */
    fun followEdits(context: Context, alarms: List<ChronoAlarm>) {
        val prefs = context.getSharedPreferences("clock_widgets_alarms", Context.MODE_PRIVATE)
        val now = alarms.map { it.id }
        val before = prefs.getString(KNOWN, null)?.split(",")?.mapNotNull { it.toLongOrNull() } ?: now
        val gone = before - now.toSet()
        val added = now - before.toSet()
        if (gone.size == 1 && added.size == 1) {
            ClockWidgetProvider.ids(context, WidgetKind.ALARM).forEach { widget ->
                val config = ClockWidgetConfig.load(context, widget)
                if (config.alarmId == gone[0]) config.copy(alarmId = added[0]).save(context, widget)
            }
        }
        prefs.edit().putString(KNOWN, now.joinToString(",")).apply()
    }

    private const val DAILY = 1
    private const val WEEKLY = 2
}
