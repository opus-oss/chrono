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
    /** The time's digits are at least this high, or the layout gives up something else. */
    private const val MIN_DIGITS_DP = 24
    private const val MIN_DIGITS_BESIDE_UTC_DP = 14
    private const val MIN_TITLE_SCALE = 0.75f
    private const val SWITCH_WIDTH_DP = 62
    private const val SWITCH_HEIGHT_DP = 40

    fun render(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        alarm: ChronoAlarm?,
        onClick: PendingIntent?,
        onSwitch: PendingIntent? = null,
    ): RemoteViews {
        val padding = 2 * context.resources.getDimension(R.dimen.cw_padding)
        val fullWidth = max(1f, context.dp(if (widthDp > 0) widthDp else 300) - padding)
        val height = max(1f, context.dp(if (heightDp > 0) heightDp else 130) - padding)
        val switch = config.showSwitch && alarm != null
        val perSp = ClockWidgetRenderer.sp(context, 1)
        val small = if (config.autoSize) (min(height, fullWidth * 0.8f) / perSp * 0.15f).toInt().coerceIn(12, 18) else config.alarmSize
        val line = measure(context, styled("0", config), small).height
        val gap = context.dp(GAP_DP)
        val switchHeight = if (switch) context.dp(SWITCH_HEIGHT_DP).toFloat() else 0f
        val belowRow = line + gap + context.dp(4)
        // A widget too low for the title, time and status rows has the switch beside the text instead.
        val room = height - max(line, switchHeight) - gap - belowRow
        val oneLine = room < max(height * 0.35f, context.dp(MIN_DIGITS_DP).toFloat())
        val switchWidth = if (switch) context.dp(SWITCH_WIDTH_DP) else 0
        val width = if (oneLine) max(1f, fullWidth - switchWidth) else fullWidth
        val titleWidth = fullWidth - switchWidth
        val body = RemoteViews(context.packageName, if (oneLine) R.layout.cw_alarm_low else R.layout.cw_alarm)
        body.align(R.id.cw_column, config.alignment)
        // With a switch in its row, the title starts right after it or at the other end.
        body.align(R.id.cw_title_row, if (switch && !oneLine) ClockAlignment.START else config.alignment)
        switch(context, body, config, alarm?.takeIf { switch }, onSwitch)

        if (alarm == null) {
            val message = styled(
                context.getString(
                    if (config.alarmId == ChronoAlarms.NEW_ALARM) R.string.cw_alarm_create else R.string.cw_alarm_missing,
                ),
                config,
            )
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
        val timeSize = if (config.autoSize) ClockWidgetRenderer.AUTO_TIME_SP else config.timeSize
        val timeBox = measure(context, time, timeSize)
        fun utc(suffixScale: Float) = utcText(config, alarm, shade(config.dateColor), suffixScale)
        fun besideWidth(utc: CharSequence) = measure(context, utc, (timeSize * UTC_SCALE).toInt()).width
        // A low widget has the UTC time next to the alarm time. If that is too narrow, or
        // the widget is taller, it goes below, and a widget with room for neither has none.
        val besideScale = max(1f, width - context.dp(DIVIDER_ROOM_DP)) / (timeBox.width + besideWidth(utc(0.5f)))
        val utcBeside = oneLine && config.showUtc &&
            (besideScale >= 1f || timeBox.digits * besideScale >= context.dp(MIN_DIGITS_BESIDE_UTC_DP))
        val utcBelow = config.showUtc && !utcBeside &&
            (!oneLine || height - line - gap - belowRow >= context.dp(MIN_DIGITS_DP))
        val below = !oneLine || utcBelow
        val utc = utc(if (utcBeside) 0.5f else 0.85f)

        val nameText = styled(name, config)
        val both = if (oneLine) SpannableStringBuilder(styled("$name  ", config)).apply {
            append(status)
            // The days of the week bring their own colors.
            if (alarm.weekdays.isEmpty() || !on) {
                setSpan(ForegroundColorSpan(config.dateColor), length - status.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        } else nameText
        val titleRoom = titleWidth - context.resources.getDimension(R.dimen.cw_icon_gap)
        fun titleFit(text: CharSequence) = min(1f, titleRoom / (measure(context, text, small).width + small * 1.2f * perSp))
        // Rather than a tiny title, the date goes. Snoozed, skipped and off always stay.
        val title = if (titleFit(both) < MIN_TITLE_SCALE && on && !alarm.snoozed) nameText else both
        val titleSize = measure(context, title, small)
        val statusSize = measure(context, status, small)
        val titleScale = titleFit(title)
        val utcSmall = if (utcBelow) measure(context, utc, small).width else 0f
        val statusRoom = width - if (utcBelow && !oneLine) context.dp(DIVIDER_ROOM_DP) else 0
        val statusScale = min(1f, max(1f, statusRoom) / max(1f, utcSmall + if (oneLine) 0f else statusSize.width))

        val utcWidth = if (utcBeside) besideWidth(utc) else 0f
        val dividerRoom = if (utcBeside) context.dp(DIVIDER_ROOM_DP) else 0
        val titleHeight = max(titleSize.height * titleScale, if (oneLine) 0f else switchHeight)
        val rows = titleHeight + gap + if (below) statusSize.height * statusScale + gap + context.dp(4) else 0f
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

        body.setViewVisibility(R.id.cw_status_row, if (below) View.VISIBLE else View.GONE)
        body.setViewPadding(R.id.cw_status_row, 0, gap + context.dp(4), 0, 0)
        divider(body, R.id.cw_status_divider, utcBelow && !oneLine, config.alarmColor, on)
        body.setViewVisibility(R.id.cw_utc_small, if (utcBelow) View.VISIBLE else View.GONE)
        body.setTextViewText(R.id.cw_utc_small, utc)
        body.text(R.id.cw_utc_small, small * statusScale, shade(config.timeColor))
        body.setViewVisibility(R.id.cw_when, if (oneLine) View.GONE else View.VISIBLE)
        body.setTextViewText(R.id.cw_when, status)
        body.text(R.id.cw_when, small * statusScale, config.dateColor)
        return ClockWidgetRenderer.frame(context, config, body, onClick)
    }

    private fun switch(
        context: Context,
        body: RemoteViews,
        config: ClockWidgetConfig,
        alarm: ChronoAlarm?,
        onSwitch: PendingIntent?,
    ) {
        // The layouts have a switch on either side, and one of them is shown.
        val left = config.switchLeft
        body.setViewVisibility(R.id.cw_switch_left, if (alarm != null && left) View.VISIBLE else View.GONE)
        body.setViewVisibility(R.id.cw_switch, if (alarm != null && !left) View.VISIBLE else View.GONE)
        if (alarm == null) return
        val button = if (left) R.id.cw_switch_left else R.id.cw_switch
        val track = if (left) R.id.cw_switch_track_left else R.id.cw_switch_track
        val thumb = if (left) R.id.cw_switch_thumb_left else R.id.cw_switch_thumb
        val on = alarm.enabled
        body.setInt(track, "setColorFilter", if (on) config.alarmColor else config.timeColor)
        body.setInt(track, "setImageAlpha", if (on) 255 else 70)
        body.setImageViewResource(
            thumb,
            if (on) R.drawable.cw_switch_thumb_on else R.drawable.cw_switch_thumb_off,
        )
        body.setInt(thumb, "setColorFilter", if (on) config.backgroundColor else config.timeColor)
        body.setContentDescription(
            button,
            context.getString(if (on) R.string.cw_turn_off else R.string.cw_turn_on),
        )
        onSwitch?.let { body.setOnClickPendingIntent(button, it) }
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
