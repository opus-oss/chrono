package com.vicolo.chrono.widgets

import android.app.PendingIntent
import android.content.Context
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import com.vicolo.chrono.widgets.ClockWidgetRenderer.clock
import com.vicolo.chrono.widgets.ClockWidgetRenderer.measure
import com.vicolo.chrono.widgets.ClockWidgetRenderer.styled
import com.vicolo.chrono.widgets.ClockWidgetRenderer.trim
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/** Local time and UTC in two equal halves. */
object DualClockRenderer {
    private const val UTC = "UTC"
    private const val CAPTION_GAP_DP = 9

    fun render(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        onClick: PendingIntent?,
    ): RemoteViews {
        val padding = context.resources.getDimension(R.dimen.cw_padding)
        val half = max(1f, context.dp(if (widthDp > 0) widthDp else 340) / 2f - padding * 1.75f)
        val height = max(1f, context.dp(if (heightDp > 0) heightDp else 80) - 2 * padding)

        val local12 = styled(
            ClockWidgetRenderer.hours(config, "h") + ":mm" + if (config.showAmPm) ClockWidgetRenderer.AM_PM else "",
            config,
        )
        val local24 = styled("HH:mm", config)
        val format12 = if (config.hourFormat == HourFormat.H24) local24 else local12
        val format24 = if (config.hourFormat == HourFormat.H12) local12 else local24
        val utc = styled("HH:mm", config)
        val localCaption = styled(caption(config.localLabel, config), config)
        val utcCaption = styled(caption(config.utcLabel, config), config)

        val timeSize = if (config.autoSize) ClockWidgetRenderer.AUTO_TIME_SP else config.timeSize
        val ten = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
        }
        val shown = if (DateFormat.is24HourFormat(context)) format24 else format12
        val local = measure(context, DateFormat.format(shown, ten), timeSize)
        val timeWidth = max(local.width, measure(context, DateFormat.format(utc, ten), timeSize).width)

        val perSp = ClockWidgetRenderer.sp(context, 1)
        val captionSize = if (config.autoSize) (height / perSp * 0.2f).toInt().coerceIn(12, 18) else config.dateSize
        val captions = listOf(localCaption, utcCaption).filter { it.isNotEmpty() }
            .map { ClockWidgetRenderer.widestDate(context, it, captionSize) }
        val captionScale = min(1f, half / (captions.maxOfOrNull { it.width } ?: 1f))
        val captionHeight = (captions.maxOfOrNull { it.height } ?: 0f) * captionScale
        val gap = if (captions.isEmpty()) 0 else context.dp(CAPTION_GAP_DP)
        val room = max(height * 0.4f, height - gap - captionHeight)
        val timeScale = minOf(1f, half / timeWidth, room / local.trimmed)

        val body = RemoteViews(context.packageName, R.layout.cw_dual)
        val timeSp = timeSize * timeScale
        val utcColor = if (config.accentMinutes) config.alarmColor else config.timeColor
        body.clock(R.id.cw_time, format12, format24, timeSp, config.timeColor)
        body.clock(R.id.cw_utc, utc, utc, timeSp, utcColor)
        listOf(R.id.cw_time, R.id.cw_utc).forEach {
            body.trim(it, local.trimTop * timeScale, local.trimBottom * timeScale)
        }
        listOf(R.id.cw_date to localCaption, R.id.cw_utc_date to utcCaption).forEach { (id, text) ->
            body.setViewVisibility(id, if (captions.isEmpty()) View.GONE else View.VISIBLE)
            body.clock(id, text, text, captionSize * captionScale, config.dateColor)
            body.setViewPadding(id, 0, gap, 0, 0)
        }
        listOf(R.id.cw_utc, R.id.cw_utc_date).forEach { body.setString(it, "setTimeZone", UTC) }
        body.setViewVisibility(R.id.cw_divider, if (config.divider) View.VISIBLE else View.INVISIBLE)
        body.setInt(R.id.cw_divider, "setColorFilter", config.alarmColor)
        return ClockWidgetRenderer.frame(context, config, body, onClick)
    }

    /** A TextClock pattern: the label in quotes, then the date, which can differ between the halves. */
    private fun caption(label: String, config: ClockWidgetConfig): String {
        val quoted = label.trim().takeIf { it.isNotEmpty() }?.let { "'" + it.replace("'", "''") + "'" }
        return listOfNotNull(quoted, config.datePattern.takeIf { config.showDate }).joinToString("  ")
    }
}
