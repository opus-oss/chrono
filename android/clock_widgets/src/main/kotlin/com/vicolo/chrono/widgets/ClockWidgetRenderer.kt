package com.vicolo.chrono.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Turns a [ClockWidgetConfig] into the views the launcher or lock screen shows. */
object ClockWidgetRenderer {
    private const val PADDING_DP = 12
    private const val SIDE_GAP_DP = 14
    private const val ALARM_ICON_DP = 18
    private const val ALARM_ICON_GAP_DP = 4
    private const val ALARM_ICON_SCALE = 1.15f

    /**
     * Renders for both orientations. Phones report their portrait size as
     * min width by max height, and landscape as max width by min height.
     */
    fun render(context: Context, config: ClockWidgetConfig, options: Bundle, onClick: PendingIntent?): RemoteViews {
        val alarm = nextAlarmText(context)
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val portrait = render(context, config, minWidth, maxHeight, alarm, onClick)
        if (minWidth == maxWidth && minHeight == maxHeight) return portrait
        return RemoteViews(render(context, config, maxWidth, minHeight, alarm, onClick), portrait)
    }

    /** A size of 0 means unknown, in which case text keeps its configured size. */
    fun render(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        alarm: String?,
        onClick: PendingIntent? = null,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, config.layout.layout)
        onClick?.let { views.setOnClickPendingIntent(R.id.cw_root, it) }
        val tall = config.layout == ClockLayout.TALL
        val alarmText = alarm?.takeIf { config.showAlarm }

        val time12 = if (tall) hours(config, "h") else hours(config, "h") + ":mm" + (if (config.showAmPm) " a" else "")
        val time24 = if (tall) hours(config, "H") else hours(config, "H") + ":mm"
        val format12 = styled(if (config.hourFormat == HourFormat.H24) time24 else time12, config)
        val format24 = styled(if (config.hourFormat == HourFormat.H12) time12 else time24, config)
        val shown = if (DateFormat.is24HourFormat(context)) format24 else format12
        val minutes = styled("mm", config)
        val date = styled(config.datePattern, config)
        val scales = fit(context, config, widthDp, heightDp, shown, date, alarmText)

        views.setCharSequence(R.id.cw_time, "setFormat12Hour", format12)
        views.setCharSequence(R.id.cw_time, "setFormat24Hour", format24)
        views.text(R.id.cw_time, config.timeSize * scales.time, config.timeColor)
        if (tall) {
            views.setCharSequence(R.id.cw_minutes, "setFormat12Hour", minutes)
            views.setCharSequence(R.id.cw_minutes, "setFormat24Hour", minutes)
            views.text(R.id.cw_minutes, config.timeSize * scales.time, config.timeColor)
        }

        views.setViewVisibility(R.id.cw_date, if (config.showDate) View.VISIBLE else View.GONE)
        views.setCharSequence(R.id.cw_date, "setFormat12Hour", date)
        views.setCharSequence(R.id.cw_date, "setFormat24Hour", date)
        views.text(R.id.cw_date, config.dateSize * scales.date, config.dateColor)

        views.setViewVisibility(R.id.cw_alarm_row, if (alarmText != null) View.VISIBLE else View.GONE)
        if (alarmText != null) {
            views.setTextViewText(R.id.cw_alarm_text, styled(alarmText, config))
            views.text(R.id.cw_alarm_text, config.alarmSize * scales.alarm, config.alarmColor)
            views.setInt(R.id.cw_alarm_icon, "setColorFilter", config.alarmColor)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val iconSize = config.alarmSize * scales.alarm * ALARM_ICON_SCALE
                views.setViewLayoutWidth(R.id.cw_alarm_icon, iconSize, TypedValue.COMPLEX_UNIT_SP)
                views.setViewLayoutHeight(R.id.cw_alarm_icon, iconSize, TypedValue.COMPLEX_UNIT_SP)
            }
        }

        views.setInt(R.id.cw_background, "setColorFilter", config.backgroundColor)
        views.setInt(R.id.cw_background, "setImageAlpha", config.backgroundOpacity * 255 / 100)

        // LinearLayout.setGravity only became callable from a widget in Android 12.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val horizontal = when (config.alignment) {
                ClockAlignment.START -> Gravity.START
                ClockAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
                ClockAlignment.END -> Gravity.END
            }
            views.setInt(R.id.cw_content, "setGravity", horizontal or Gravity.CENTER_VERTICAL)
        }
        return views
    }

    /**
     * The system's next alarm, the same one the status bar shows. Chrono registers
     * its alarms there, so this needs no hook into the alarm code.
     */
    fun nextAlarmText(context: Context): String? {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return manager.nextAlarmClock?.let { alarmText(context, it.triggerTime) }
    }

    fun alarmText(context: Context, timeMillis: Long): String {
        val skeleton = if (DateFormat.is24HourFormat(context)) "EHm" else "Ehma"
        return DateFormat.format(
            DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton),
            timeMillis,
        ).toString()
    }

    private fun hours(config: ClockWidgetConfig, letter: String) =
        if (config.leadingZero) letter + letter else letter

    /** Spans survive both the trip to the launcher and TextClock's own formatting. */
    private fun styled(text: String, config: ClockWidgetConfig): CharSequence {
        val result = SpannableString(text)
        if (text.isEmpty()) return result
        val flags = Spannable.SPAN_INCLUSIVE_INCLUSIVE
        result.setSpan(TypefaceSpan(config.font.family), 0, text.length, flags)
        if (config.bold) result.setSpan(StyleSpan(Typeface.BOLD), 0, text.length, flags)
        if (text.endsWith(":mm a")) {
            result.setSpan(RelativeSizeSpan(0.4f), text.length - 2, text.length, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
        }
        return result
    }

    private class Scales(val time: Float, val date: Float, val alarm: Float)

    /** Shrinks text that would otherwise be cut off. Never enlarges it. */
    private fun fit(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        timeFormat: CharSequence,
        dateFormat: CharSequence,
        alarm: String?,
    ): Scales {
        if (widthDp <= 0 || heightDp <= 0) return Scales(1f, 1f, 1f)
        val metrics = context.resources.displayMetrics
        fun dp(value: Int) = value * metrics.density
        val width = max(1f, dp(widthDp - 2 * PADDING_DP))
        val height = max(1f, dp(heightDp - 2 * PADDING_DP))

        // Ten o'clock has the most digits in either hour format.
        val time = listOf(10, 22).map { hour ->
            val ten = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
            }
            measure(context, DateFormat.format(timeFormat, ten), config.timeSize)
        }.maxByOrNull { it.width }!!
        val date = if (config.showDate) widestDate(context, dateFormat, config.dateSize) else Size(0f, 0f)

        // Gaps keep their size while text shrinks. So does the icon before Android 12.
        val iconScales = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val icon = if (iconScales) sp(context, config.alarmSize) * ALARM_ICON_SCALE else dp(ALARM_ICON_DP)
        val alarmGap = if (alarm == null) 0f else dp(ALARM_ICON_GAP_DP) + if (iconScales) 0f else icon
        val alarmSize = alarm
            ?.let { measure(context, styled(it, config), config.alarmSize) }
            ?.let { Size(it.width + if (iconScales) icon else 0f, max(it.height, icon)) }
            ?: Size(0f, 0f)

        fun shrink(available: Float, needed: Float) =
            if (needed <= 0f) 1f else min(1f, max(0.05f, available / needed))

        // The time gives way first, so a huge clock does not make the date unreadable.
        // Once it would drop below 40% of the space, everything shrinks together.
        fun fitTime(available: Float, time: Float, others: Float) =
            shrink(max(available - others, available * 0.4f), time)

        if (config.layout == ClockLayout.SIDE_BY_SIDE) {
            val room = width - dp(SIDE_GAP_DP)
            val side = max(date.width, alarmSize.width + alarmGap)
            val timeScale = min(fitTime(room, time.width, side), shrink(height, time.height))
            val scale = minOf(
                shrink(room, time.width * timeScale + date.width),
                shrink(room - alarmGap, time.width * timeScale + alarmSize.width),
                shrink(height, date.height + alarmSize.height),
            )
            return Scales(timeScale * scale, scale, scale)
        }
        val dateScale = shrink(width, date.width)
        val alarmScale = shrink(width - alarmGap, alarmSize.width)
        val timeRows = if (config.layout == ClockLayout.TALL) 2 else 1
        val timeHeight = time.height * timeRows
        val others = date.height * dateScale + alarmSize.height * alarmScale
        val timeScale = min(shrink(width, time.width), fitTime(height, timeHeight, others))
        val vertical = shrink(height, timeHeight * timeScale + others)
        return Scales(timeScale * vertical, dateScale * vertical, alarmScale * vertical)
    }

    /** The date changes without a redraw, so size for the longest day and month names. */
    private fun widestDate(context: Context, format: CharSequence, size: Int): Size {
        val day = Calendar.getInstance()
        day.set(day.get(Calendar.YEAR), Calendar.JANUARY, 22)
        var widest = Size(0f, 0f)
        repeat(12) { month ->
            repeat(7) { offset ->
                day.set(day.get(Calendar.YEAR), month, 20 + offset)
                val measured = measure(context, DateFormat.format(format, day), size)
                if (measured.width > widest.width) widest = measured
            }
        }
        return widest
    }

    private class Size(val width: Float, val height: Float)

    private fun sp(context: Context, value: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        value.toFloat(),
        context.resources.displayMetrics,
    )

    private fun measure(context: Context, text: CharSequence, sizeSp: Int): Size {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)
        paint.textSize = sp(context, sizeSp)
        val width = Layout.getDesiredWidth(text, paint)
        (text as? Spannable ?: SpannableString(text)).getSpans(0, text.length, TypefaceSpan::class.java)
            .firstOrNull()?.updateMeasureState(paint)
        // A little slack, since text sizes round differently on the launcher's side.
        return Size(width * 1.02f + 1, paint.fontMetrics.run { descent - ascent })
    }

    private fun RemoteViews.text(id: Int, sizeSp: Float, color: Int) {
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(id, color)
    }
}
