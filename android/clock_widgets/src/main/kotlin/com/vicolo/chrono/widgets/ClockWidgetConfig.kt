package com.vicolo.chrono.widgets

import android.content.Context
import org.json.JSONObject

enum class ClockLayout(val label: Int, val layout: Int) {
    STACKED(R.string.cw_layout_stacked, R.layout.cw_stacked),
    DATE_FIRST(R.string.cw_layout_date_first, R.layout.cw_date_first),
    SIDE_BY_SIDE(R.string.cw_layout_side, R.layout.cw_side_by_side),
    TALL(R.string.cw_layout_tall, R.layout.cw_tall),
}

enum class ClockAlignment(val label: Int) {
    START(R.string.cw_align_start),
    CENTER(R.string.cw_align_center),
    END(R.string.cw_align_end),
}

enum class HourFormat(val label: Int) {
    SYSTEM(R.string.cw_hours_system),
    H12(R.string.cw_hours_12),
    H24(R.string.cw_hours_24),
}

/**
 * Widgets are drawn by the launcher, which refuses to load font files from other
 * apps. These are the families every AOSP build ships, so they work anywhere.
 */
enum class ClockFont(val label: String, val family: String) {
    SANS("Sans", "sans-serif"),
    THIN("Sans thin", "sans-serif-thin"),
    LIGHT("Sans light", "sans-serif-light"),
    MEDIUM("Sans medium", "sans-serif-medium"),
    BLACK("Sans black", "sans-serif-black"),
    CONDENSED("Condensed", "sans-serif-condensed"),
    SMALLCAPS("Small caps", "sans-serif-smallcaps"),
    SERIF("Serif", "serif"),
    MONO("Mono", "monospace"),
    SERIF_MONO("Typewriter", "serif-monospace"),
    CASUAL("Casual", "casual"),
    CURSIVE("Cursive", "cursive"),
}

/** Palettes from the Opus Obsidian theme, plus a plain transparent one. */
enum class ClockTheme(
    val label: String,
    val time: Int,
    val date: Int,
    val alarm: Int,
    val background: Int,
    val opacity: Int,
) {
    OPUS_DARK("Opus dark", 0xFFE7E4D9.toInt(), 0xFFB1AFA1.toInt(), 0xFFD98A3D.toInt(), 0xFF222627.toInt(), 100),
    OPUS_LIGHT("Opus parchment", 0xFF2B2114.toInt(), 0xFF5F5236.toInt(), 0xFFB0631F.toInt(), 0xFFE8D9BF.toInt(), 100),
    CITRINITAS_DARK("Citrinitas dark", 0xFFE6DCC9.toInt(), 0xFFB8AB98.toInt(), 0xFFD79921.toInt(), 0xFF292824.toInt(), 100),
    CITRINITAS_LIGHT("Citrinitas light", 0xFF3A332A.toInt(), 0xFF685B44.toInt(), 0xFFB5741A.toInt(), 0xFFF6F3E5.toInt(), 100),
    CLEAR("White on wallpaper", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0),
}

data class ClockWidgetConfig(
    val layout: ClockLayout = ClockLayout.STACKED,
    val alignment: ClockAlignment = ClockAlignment.CENTER,
    val font: ClockFont = ClockFont.MONO,
    val bold: Boolean = false,
    val hourFormat: HourFormat = HourFormat.SYSTEM,
    val leadingZero: Boolean = false,
    val showAmPm: Boolean = true,
    val timeSize: Int = 56,
    val timeColor: Int = ClockTheme.OPUS_DARK.time,
    val showDate: Boolean = true,
    val datePattern: String = "EEE, d MMM",
    val dateSize: Int = 16,
    val dateColor: Int = ClockTheme.OPUS_DARK.date,
    val showAlarm: Boolean = true,
    val alarmSize: Int = 16,
    val alarmColor: Int = ClockTheme.OPUS_DARK.alarm,
    val backgroundColor: Int = ClockTheme.OPUS_DARK.background,
    val backgroundOpacity: Int = ClockTheme.OPUS_DARK.opacity,
) {
    val theme: ClockTheme?
        get() = ClockTheme.values().find {
            it.time == timeColor && it.date == dateColor && it.alarm == alarmColor &&
                it.background == backgroundColor && it.opacity == backgroundOpacity
        }

    fun withTheme(theme: ClockTheme) = copy(
        timeColor = theme.time,
        dateColor = theme.date,
        alarmColor = theme.alarm,
        backgroundColor = theme.background,
        backgroundOpacity = theme.opacity,
    )

    private fun toJson() = JSONObject()
        .put("layout", layout.name)
        .put("alignment", alignment.name)
        .put("font", font.name)
        .put("bold", bold)
        .put("hourFormat", hourFormat.name)
        .put("leadingZero", leadingZero)
        .put("showAmPm", showAmPm)
        .put("timeSize", timeSize)
        .put("timeColor", timeColor)
        .put("showDate", showDate)
        .put("datePattern", datePattern)
        .put("dateSize", dateSize)
        .put("dateColor", dateColor)
        .put("showAlarm", showAlarm)
        .put("alarmSize", alarmSize)
        .put("alarmColor", alarmColor)
        .put("backgroundColor", backgroundColor)
        .put("backgroundOpacity", backgroundOpacity)

    fun save(context: Context, widgetId: Int) =
        prefs(context).edit().putString(widgetId.toString(), toJson().toString()).apply()

    companion object {
        private fun prefs(context: Context) =
            context.getSharedPreferences("clock_widgets", Context.MODE_PRIVATE)

        fun delete(context: Context, widgetId: Int) =
            prefs(context).edit().remove(widgetId.toString()).apply()

        fun load(context: Context, widgetId: Int): ClockWidgetConfig {
            val stored = prefs(context).getString(widgetId.toString(), null) ?: return ClockWidgetConfig()
            val json = JSONObject(stored)
            val d = ClockWidgetConfig()
            return ClockWidgetConfig(
                layout = json.enum("layout", d.layout),
                alignment = json.enum("alignment", d.alignment),
                font = json.enum("font", d.font),
                bold = json.optBoolean("bold", d.bold),
                hourFormat = json.enum("hourFormat", d.hourFormat),
                leadingZero = json.optBoolean("leadingZero", d.leadingZero),
                showAmPm = json.optBoolean("showAmPm", d.showAmPm),
                timeSize = json.optInt("timeSize", d.timeSize),
                timeColor = json.optInt("timeColor", d.timeColor),
                showDate = json.optBoolean("showDate", d.showDate),
                datePattern = json.optString("datePattern", d.datePattern),
                dateSize = json.optInt("dateSize", d.dateSize),
                dateColor = json.optInt("dateColor", d.dateColor),
                showAlarm = json.optBoolean("showAlarm", d.showAlarm),
                alarmSize = json.optInt("alarmSize", d.alarmSize),
                alarmColor = json.optInt("alarmColor", d.alarmColor),
                backgroundColor = json.optInt("backgroundColor", d.backgroundColor),
                backgroundOpacity = json.optInt("backgroundOpacity", d.backgroundOpacity),
            )
        }

        private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, default: T): T =
            enumValues<T>().find { it.name == optString(key) } ?: default
    }
}
