package com.vicolo.chrono.widgets

import android.app.PendingIntent
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.vicolo.chrono.widgets.ClockWidgetRenderer.align
import com.vicolo.chrono.widgets.ClockWidgetRenderer.measure
import com.vicolo.chrono.widgets.ClockWidgetRenderer.styled
import com.vicolo.chrono.widgets.ClockWidgetRenderer.text
import com.vicolo.chrono.widgets.ClockWidgetRenderer.trim
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

/** One alarm: its name, its time here and in UTC, and when it rings. */
object AlarmRenderer {
    private const val UTC_SCALE = 0.55f
    private const val DIVIDER_ROOM_DP = 29
    private const val GAP_DP = 11
    private const val ONE_LINE_BELOW_DP = 70

    fun render(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        alarm: ChronoAlarm?,
        onClick: PendingIntent?,
    ): RemoteViews {
        val padding = 2 * context.resources.getDimension(R.dimen.cw_padding)
        val width = max(1f, context.dp(if (widthDp > 0) widthDp else 300) - padding)
        val height = max(1f, context.dp(if (heightDp > 0) heightDp else 130) - padding)
        val body = RemoteViews(context.packageName, R.layout.cw_alarm)
        body.align(R.id.cw_body, config.alignment)
        val perSp = ClockWidgetRenderer.sp(context, 1)

        if (alarm == null) {
            val message = styled(context.getString(R.string.cw_alarm_missing), config)
            val size = measure(context, message, 16)
            body.setTextViewText(R.id.cw_title, message)
            body.text(R.id.cw_title, 16 * min(1f, (width - context.dp(24)) / size.width), config.dateColor)
            icon(body, 16f, config.alarmColor, true)
            body.setViewVisibility(R.id.cw_time_row, View.GONE)
            body.setViewVisibility(R.id.cw_status_row, View.GONE)
            return ClockWidgetRenderer.frame(context, config, body, onClick)
        }

        val on = alarm.enabled && !alarm.skipped
        fun shade(color: Int) = if (on) color
        else Color.argb(Color.alpha(color) / 2, Color.red(color), Color.green(color), Color.blue(color))

        val time = timeText(context, config, alarm, shade(config.dateColor))
        val name = alarm.label.ifBlank { context.getString(R.string.cw_alarm) }
        val status = status(context, config, alarm)
        // A low widget has the UTC time next to the alarm time, a taller one below it.
        val oneLine = height < context.dp(ONE_LINE_BELOW_DP)
        val utcBeside = oneLine && config.showUtc
        val utcBelow = !oneLine && config.showUtc
        val utc = utcText(config, alarm, shade(config.dateColor), if (oneLine) 0.5f else 0.85f)

        val title = if (oneLine) SpannableStringBuilder(styled("$name  ", config)).apply {
            append(status)
            // The days of the week bring their own colors.
            if (alarm.weekdays.isEmpty() || !on) {
                setSpan(ForegroundColorSpan(config.dateColor), length - status.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        } else styled(name, config)
        val small = if (config.autoSize) (min(height, width * 0.8f) / perSp * 0.15f).toInt().coerceIn(12, 18) else config.alarmSize
        val titleSize = measure(context, title, small)
        val statusSize = measure(context, status, small)
        val titleScale = min(1f, (width - context.resources.getDimension(R.dimen.cw_icon_gap)) / (titleSize.width + small * 1.2f * perSp))
        val utcSmall = if (utcBelow) measure(context, utc, small).width + context.dp(DIVIDER_ROOM_DP) else 0f
        val statusScale = min(1f, width / (statusSize.width + utcSmall))

        val timeSize = if (config.autoSize) ClockWidgetRenderer.AUTO_TIME_SP else config.timeSize
        val timeBox = measure(context, time, timeSize)
        val utcWidth = if (utcBeside) measure(context, utc, (timeSize * UTC_SCALE).toInt()).width else 0f
        val dividerRoom = if (utcBeside) context.dp(DIVIDER_ROOM_DP) else 0
        val gap = context.dp(GAP_DP)
        val rows = titleSize.height * titleScale + gap + if (oneLine) 0f else statusSize.height * statusScale + gap + context.dp(4)
        val timeScale = minOf(
            1f,
            max(1f, width - dividerRoom) / (timeBox.width + utcWidth),
            max(height * 0.35f, height - rows) / timeBox.trimmed,
        )

        icon(body, small * titleScale, config.alarmColor, on)
        body.setTextViewText(R.id.cw_title, title)
        body.text(R.id.cw_title, small * titleScale, shade(config.alarmColor))

        body.setViewPadding(R.id.cw_time_row, 0, gap, 0, 0)
        body.setTextViewText(R.id.cw_time, time)
        body.text(R.id.cw_time, timeSize * timeScale, shade(config.timeColor))
        body.trim(R.id.cw_time, timeBox.trimTop * timeScale, timeBox.trimBottom * timeScale)
        divider(body, R.id.cw_divider, utcBeside, config.alarmColor, on)
        body.setViewVisibility(R.id.cw_utc, if (utcBeside) View.VISIBLE else View.GONE)
        body.setTextViewText(R.id.cw_utc, utc)
        body.text(R.id.cw_utc, timeSize * timeScale * UTC_SCALE, shade(config.timeColor))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            body.setViewLayoutHeight(R.id.cw_divider, timeBox.digits * timeScale, TypedValue.COMPLEX_UNIT_PX)
        }

        body.setViewVisibility(R.id.cw_status_row, if (oneLine) View.GONE else View.VISIBLE)
        body.setViewPadding(R.id.cw_status_row, 0, gap + context.dp(4), 0, 0)
        divider(body, R.id.cw_status_divider, utcBelow, config.alarmColor, on)
        body.setViewVisibility(R.id.cw_utc_small, if (utcBelow) View.VISIBLE else View.GONE)
        body.setTextViewText(R.id.cw_utc_small, utc)
        body.text(R.id.cw_utc_small, small * statusScale, shade(config.timeColor))
        body.setTextViewText(R.id.cw_when, status)
        body.text(R.id.cw_when, small * statusScale, config.dateColor)
        return ClockWidgetRenderer.frame(context, config, body, onClick)
    }

    private fun divider(body: RemoteViews, id: Int, visible: Boolean, color: Int, on: Boolean) {
        body.setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
        body.tint(id, color, on)
    }

    private fun RemoteViews.tint(id: Int, color: Int, on: Boolean) {
        setInt(id, "setColorFilter", color)
        setInt(id, "setImageAlpha", if (on) 255 else 127)
    }

    private fun icon(body: RemoteViews, sizeSp: Float, color: Int, on: Boolean) {
        body.tint(R.id.cw_alarm_icon, color, on)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        body.setViewLayoutWidth(R.id.cw_alarm_icon, sizeSp * 1.15f, TypedValue.COMPLEX_UNIT_SP)
        body.setViewLayoutHeight(R.id.cw_alarm_icon, sizeSp * 1.15f, TypedValue.COMPLEX_UNIT_SP)
    }

    private fun timeText(context: Context, config: ClockWidgetConfig, alarm: ChronoAlarm, soft: Int): CharSequence {
        val hours24 = when (config.hourFormat) {
            HourFormat.SYSTEM -> DateFormat.is24HourFormat(context)
            HourFormat.H12 -> false
            HourFormat.H24 -> true
        }
        val amPm = !hours24 && config.showAmPm
        val pattern = if (hours24) "HH:mm" else ClockWidgetRenderer.hours(config, "h") + ":mm" + if (amPm) " a" else ""
        return styled(DateFormat.format(pattern, alarm.moment()).toString(), config.copy(dateColor = soft), if (amPm) 0.3f else 0f)
    }

    /** Marks a UTC day that differs from the local one, as in "01:00 UTC +1d". */
    private fun utcText(config: ClockWidgetConfig, alarm: ChronoAlarm, soft: Int, suffixScale: Float): CharSequence {
        val local = Calendar.getInstance().apply { timeInMillis = alarm.moment() }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = alarm.moment() }
        val shift = when {
            local.get(Calendar.DAY_OF_MONTH) == utc.get(Calendar.DAY_OF_MONTH) -> ""
            local.timeZone.getOffset(alarm.moment()) < 0 -> "\u00A0+1d"
            else -> "\u00A0-1d"
        }
        return styled(DateFormat.format("HH:mm", utc).toString() + " UTC" + shift, config.copy(dateColor = soft), suffixScale)
    }

    private fun status(context: Context, config: ClockWidgetConfig, alarm: ChronoAlarm): CharSequence {
        val date = alarm.next?.let { DateFormat.format("EEE, d MMM", it).toString() }
        return when {
            !alarm.enabled -> styled(context.getString(R.string.cw_alarm_off), config)
            alarm.snoozed -> styled(context.getString(R.string.cw_alarm_snoozed), config)
            alarm.skipped -> styled(context.getString(R.string.cw_alarm_skipped), config)
            alarm.daily -> styled(context.getString(R.string.cw_alarm_daily), config)
            alarm.weekdays.isNotEmpty() -> week(config, alarm.weekdays)
            else -> styled(date ?: "", config)
        }
    }

    /** The week as initials, with the days it rings in the accent color. */
    private fun week(config: ClockWidgetConfig, days: Set<Int>): CharSequence {
        val names = DateFormatSymbols.getInstance().shortWeekdays
        val result = SpannableStringBuilder()
        (1..7).forEach { day ->
            // DateFormatSymbols counts from Sunday as 1, Chrono from Monday as 1.
            val initial = names[day % 7 + 1].take(1).uppercase()
            val start = result.length
            result.append(initial)
            val color = if (day in days) config.alarmColor else config.dateColor
            result.setSpan(ForegroundColorSpan(color), start, result.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (day < 7) result.append("  ")
        }
        val base = styled(result.toString(), config) as Spanned
        base.getSpans(0, base.length, Any::class.java).forEach {
            result.setSpan(it, base.getSpanStart(it), base.getSpanEnd(it), base.getSpanFlags(it))
        }
        return result
    }
}
