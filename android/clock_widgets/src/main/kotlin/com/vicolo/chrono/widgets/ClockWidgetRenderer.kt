package com.vicolo.chrono.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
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
    internal const val AM_PM = " a"
    internal const val AUTO_TIME_SP = 400
    /** Narrower than this, the side by side layout puts the date below the time. */
    private const val MIN_SIDE_WIDTH_DP = 200
    private const val SIDE_GAP_DP = 20
    private const val INFO_GAP_DP = 14
    private const val INLINE_GAP_DP = 16
    private const val LINE_GAP_DP = 6
    private const val ALARM_ICON_DP = 18
    private const val ALARM_ICON_SCALE = 1.15f
    private const val BORDER_ALPHA = 36

    /**
     * Renders for both orientations. Phones report their portrait size as
     * min width by max height, and landscape as max width by min height.
     */
    fun render(
        context: Context,
        kind: WidgetKind,
        config: ClockWidgetConfig,
        options: Bundle,
        alarm: ChronoAlarm?,
        onClick: PendingIntent?,
        onSwitch: PendingIntent?,
    ): RemoteViews {
        val nextAlarm = nextAlarmText(context)
        fun at(width: Int, height: Int) = when (kind) {
            WidgetKind.CLOCK -> render(context, config, width, height, nextAlarm, onClick)
            WidgetKind.DUAL -> DualClockRenderer.render(context, config, width, height, onClick)
            WidgetKind.ALARM -> AlarmRenderer.render(context, config, width, height, alarm, onClick, onSwitch)
        }
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val portrait = at(minWidth, maxHeight)
        if (minWidth == maxWidth && minHeight == maxHeight) return portrait
        return RemoteViews(at(maxWidth, minHeight), portrait)
    }

    /** A size of 0 means unknown, in which case a typical 4 by 2 cell widget is assumed. */
    fun render(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        alarm: String?,
        onClick: PendingIntent? = null,
    ): RemoteViews {
        val tall = config.layout == ClockLayout.TALL
        val alarmText = alarm?.takeIf { config.showAlarm }
        val suffix = if (config.showAmPm) AM_PM else ""
        val time12 = if (tall) hours(config, "h") else hours(config, "h") + ":mm" + suffix
        val time24 = if (tall) hours(config, "H") else hours(config, "H") + ":mm"
        val format12 = styled(if (config.hourFormat == HourFormat.H24) time24 else time12, config)
        val format24 = styled(if (config.hourFormat == HourFormat.H12) time12 else time24, config)
        val shown = if (DateFormat.is24HourFormat(context)) format24 else format12
        val date = styled(config.datePattern, config)
        val fit = fit(
            context, config,
            if (widthDp > 0) widthDp else 300, if (heightDp > 0) heightDp else 130,
            shown, date, alarmText,
        )

        val body = RemoteViews(
            context.packageName,
            when {
                tall && fit.beside -> R.layout.cw_tall_wide
                tall -> R.layout.cw_tall
                config.layout == ClockLayout.SIDE_BY_SIDE && fit.beside -> R.layout.cw_side_by_side
                else -> R.layout.cw_one_line
            },
        )
        body.clock(R.id.cw_time, format12, format24, fit.timeSp, config.timeColor)
        body.trim(R.id.cw_time, fit.trimTop, fit.trimBottom)
        if (tall) {
            val minutes = styled("mm", config)
            val color = if (config.accentMinutes) config.alarmColor else config.timeColor
            body.clock(R.id.cw_minutes, minutes, minutes, fit.timeSp, color)
            body.trim(R.id.cw_minutes, fit.trimTop - fit.rowGap, fit.trimBottom)
        }
        if (config.showDate || alarmText != null) {
            val above = config.layout == ClockLayout.DATE_FIRST
            val slot = if (above) R.id.cw_info_above else R.id.cw_info
            val gap = context.dp(if (fit.beside) SIDE_GAP_DP else INFO_GAP_DP)
            body.addView(slot, info(context, config, fit, date, alarmText))
            when {
                fit.beside -> body.setViewPadding(slot, gap, 0, 0, 0)
                above -> body.setViewPadding(slot, 0, 0, 0, gap)
                else -> body.setViewPadding(slot, 0, gap, 0, 0)
            }
        }
        body.align(R.id.cw_body, config.alignment)
        return frame(context, config, body, onClick)
    }

    /** The panel and border around every widget's content. */
    internal fun frame(context: Context, config: ClockWidgetConfig, body: RemoteViews, onClick: PendingIntent?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.cw_root)
        onClick?.let { views.setOnClickPendingIntent(R.id.cw_root, it) }
        // Launchers reuse the views of the last update, so the old content has to go first.
        views.removeAllViews(R.id.cw_content)
        views.addView(R.id.cw_content, body)
        views.setInt(R.id.cw_background, "setColorFilter", config.backgroundColor)
        views.setInt(R.id.cw_background, "setImageAlpha", config.backgroundOpacity * 255 / 100)
        val border = config.border && config.backgroundOpacity > 0
        views.setViewVisibility(R.id.cw_border, if (border) View.VISIBLE else View.GONE)
        views.setInt(R.id.cw_border, "setColorFilter", config.timeColor)
        views.setInt(R.id.cw_border, "setImageAlpha", BORDER_ALPHA)
        return views
    }

    private fun info(
        context: Context,
        config: ClockWidgetConfig,
        fit: Fit,
        date: CharSequence,
        alarm: String?,
    ): RemoteViews {
        val info = RemoteViews(
            context.packageName,
            if (fit.inline) R.layout.cw_info_row else R.layout.cw_info_column,
        )
        info.setViewVisibility(R.id.cw_date, if (config.showDate) View.VISIBLE else View.GONE)
        info.clock(R.id.cw_date, date, date, fit.dateSp, config.dateColor)
        info.setViewVisibility(R.id.cw_alarm_row, if (alarm != null) View.VISIBLE else View.GONE)
        if (alarm != null) {
            info.setTextViewText(R.id.cw_alarm_text, styled(alarm, config))
            info.text(R.id.cw_alarm_text, fit.alarmSp, config.alarmColor)
            info.setInt(R.id.cw_alarm_icon, "setColorFilter", config.alarmColor)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val icon = fit.alarmSp * ALARM_ICON_SCALE
                info.setViewLayoutWidth(R.id.cw_alarm_icon, icon, TypedValue.COMPLEX_UNIT_SP)
                info.setViewLayoutHeight(R.id.cw_alarm_icon, icon, TypedValue.COMPLEX_UNIT_SP)
            }
            if (config.showDate) {
                val gap = context.dp(if (fit.inline) INLINE_GAP_DP else LINE_GAP_DP)
                if (fit.inline) info.setViewPadding(R.id.cw_alarm_row, gap, 0, 0, 0)
                else info.setViewPadding(R.id.cw_alarm_row, 0, gap, 0, 0)
            }
        }
        // Next to the time, the date and alarm share a left edge.
        info.align(R.id.cw_info_body, if (fit.beside) ClockAlignment.START else config.alignment)
        return info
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

    internal fun hours(config: ClockWidgetConfig, letter: String) =
        if (config.leadingZero) letter + letter else letter

    /** Spans survive both the trip to the launcher and TextClock's own formatting. */
    internal fun styled(text: String, config: ClockWidgetConfig, suffixScale: Float = 0f): CharSequence {
        val result = SpannableString(text)
        if (text.isEmpty()) return result
        val flags = Spannable.SPAN_INCLUSIVE_INCLUSIVE
        result.setSpan(TypefaceSpan(config.font.family), 0, text.length, flags)
        if (config.bold) result.setSpan(StyleSpan(Typeface.BOLD), 0, text.length, flags)
        if (suffixScale > 0f || text.endsWith(":mm$AM_PM")) {
            val start = text.lastIndexOf(' ')
            result.setSpan(RelativeSizeSpan(if (suffixScale > 0f) suffixScale else 0.3f), start, text.length, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
            result.setSpan(ForegroundColorSpan(config.dateColor), start, text.length, Spannable.SPAN_EXCLUSIVE_INCLUSIVE)
        }
        return result
    }

    /** Final text sizes in sp, and distances in px. */
    private class Fit(
        val timeSp: Float,
        val dateSp: Float,
        val alarmSp: Float,
        /** Empty space the font leaves above and below its digits. */
        val trimTop: Float,
        val trimBottom: Float,
        val rowGap: Float,
        /** Date and alarm sit next to the time instead of above or below it. */
        val beside: Boolean,
        /** Date and alarm share one line. */
        val inline: Boolean,
    )

    /** Sizes the text to fill the widget, or shrinks the chosen sizes if they do not fit. */
    private fun fit(
        context: Context,
        config: ClockWidgetConfig,
        widthDp: Int,
        heightDp: Int,
        timeFormat: CharSequence,
        dateFormat: CharSequence,
        alarm: String?,
    ): Fit {
        fun dp(value: Int) = context.dp(value).toFloat()
        val padding = 2 * context.resources.getDimension(R.dimen.cw_padding)
        val width = max(1f, dp(widthDp) - padding)
        val height = max(1f, dp(heightDp) - padding)
        val tall = config.layout == ClockLayout.TALL
        val beside = when (config.layout) {
            ClockLayout.SIDE_BY_SIDE -> width >= dp(MIN_SIDE_WIDTH_DP)
            ClockLayout.TALL -> width > height * 1.6f
            else -> false
        }

        // Next to a one-line time, width is scarce, so the date and alarm stay small.
        val (share, largest) = when {
            !beside -> 0.16f to 20
            tall -> 0.18f to 20
            else -> 0.13f to 15
        }
        val autoInfo = (min(height, width * 0.8f) / sp(context, 1) * share).toInt().coerceIn(12, largest)
        val timeSize = if (config.autoSize) AUTO_TIME_SP else config.timeSize
        val dateSize = if (config.autoSize) autoInfo else config.dateSize
        val alarmSize = if (config.autoSize) autoInfo else config.alarmSize

        // Ten o'clock has the most digits in either hour format.
        val time = listOf(10, 22).map { hour ->
            val ten = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
            }
            measure(context, DateFormat.format(timeFormat, ten), timeSize)
        }.maxByOrNull { it.width }!!
        val trims = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val rowHeight = if (trims) time.digits else time.height
        val rowGap = if (trims) time.digits * 0.2f else 0f
        val timeHeight = if (tall) rowHeight * 2 + rowGap else rowHeight

        val none = Size(0f, 0f, 0f, 0f)
        val date = if (config.showDate) widestDate(context, dateFormat, dateSize) else none
        val icon = if (trims) sp(context, alarmSize) * ALARM_ICON_SCALE else dp(ALARM_ICON_DP)
        val alarmLine = alarm?.let { measure(context, styled(it, config), alarmSize) } ?: none
        val alarmWidth = if (alarm == null) 0f else alarmLine.width + icon + context.resources.getDimension(R.dimen.cw_icon_gap)
        val alarmHeight = if (alarm == null) 0f else max(alarmLine.height, icon)
        val both = config.showDate && alarm != null
        val inline = both && !beside && date.width + dp(INLINE_GAP_DP) + alarmWidth <= width
        val infoWidth = if (inline) date.width + dp(INLINE_GAP_DP) + alarmWidth else max(date.width, alarmWidth)
        val infoHeight = if (inline) max(date.height, alarmHeight)
        else date.height + alarmHeight + if (both) dp(LINE_GAP_DP) else 0f
        val gap = if (infoHeight == 0f) 0f else dp(if (beside) SIDE_GAP_DP else INFO_GAP_DP)

        fun shrink(available: Float, needed: Float) =
            if (needed <= 0f) 1f else (available / needed).coerceIn(0.02f, 1f)

        // The time gives way first, so a huge clock does not make the date unreadable.
        // Once it would drop below 40% of the space, the date and alarm shrink too.
        var timeScale: Float
        var infoScale: Float
        if (beside) {
            val room = width - gap
            timeScale = min(shrink(max(room - infoWidth, room * 0.4f), time.width), shrink(height, timeHeight))
            infoScale = min(shrink(room - time.width * timeScale, infoWidth), shrink(height, infoHeight))
        } else {
            val room = height - gap
            infoScale = shrink(width, infoWidth)
            timeScale = min(
                shrink(width, time.width),
                shrink(max(room - infoHeight * infoScale, room * 0.4f), timeHeight),
            )
            infoScale = min(infoScale, shrink(room - timeHeight * timeScale, infoHeight))
        }
        return Fit(
            timeSp = timeSize * timeScale,
            dateSp = dateSize * infoScale,
            alarmSp = alarmSize * infoScale,
            trimTop = if (trims) (time.ascent - time.digits) * timeScale else 0f,
            trimBottom = if (trims) (time.height - time.ascent) * timeScale else 0f,
            rowGap = rowGap * timeScale,
            beside = beside,
            inline = inline,
        )
    }

    /** The date changes without a redraw, so size for the longest day and month names. */
    internal fun widestDate(context: Context, format: CharSequence, size: Int): Size {
        val day = Calendar.getInstance()
        day.set(day.get(Calendar.YEAR), Calendar.JANUARY, 22)
        var widest = Size(0f, 0f, 0f, 0f)
        repeat(12) { month ->
            repeat(7) { offset ->
                day.set(day.get(Calendar.YEAR), month, 20 + offset)
                val measured = measure(context, DateFormat.format(format, day), size)
                if (measured.width > widest.width) widest = measured
            }
        }
        return widest
    }

    internal class Size(val width: Float, val height: Float, val ascent: Float, val digits: Float) {
        /** Empty space the font leaves above and below its digits. Only removable from Android 12. */
        val trimTop get() = if (TRIMS) ascent - digits else 0f
        val trimBottom get() = if (TRIMS) height - ascent else 0f
        val trimmed get() = height - trimTop - trimBottom
    }

    internal val TRIMS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    internal fun sp(context: Context, value: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        value.toFloat(),
        context.resources.displayMetrics,
    )

    internal fun measure(context: Context, text: CharSequence, sizeSp: Int): Size {
        val spans = text as? Spanned ?: SpannableString(text)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)
        paint.textSize = sp(context, sizeSp)
        val width = Layout.getDesiredWidth(text, paint)
        spans.getSpans(0, text.length, TypefaceSpan::class.java)
            .firstOrNull()?.updateMeasureState(paint)
        if (spans.getSpans(0, text.length, StyleSpan::class.java).isNotEmpty()) {
            paint.typeface = Typeface.create(paint.typeface, Typeface.BOLD)
        }
        val digit = Rect().also { paint.getTextBounds("0", 0, 1, it) }
        // A little slack, since text sizes round differently on the launcher's side.
        return paint.fontMetrics.run {
            Size(width * 1.02f + 1, descent - ascent, -ascent, digit.height().toFloat())
        }
    }

    internal fun RemoteViews.clock(id: Int, format12: CharSequence, format24: CharSequence, sizeSp: Float, color: Int) {
        setCharSequence(id, "setFormat12Hour", format12)
        setCharSequence(id, "setFormat24Hour", format24)
        text(id, sizeSp, color)
    }

    internal fun RemoteViews.text(id: Int, sizeSp: Float, color: Int) {
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(id, color)
    }

    /** Pulls neighbors up to the digits, over the empty space the font reserves around them. */
    internal fun RemoteViews.trim(id: Int, top: Float, bottom: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, -top, TypedValue.COMPLEX_UNIT_PX)
        setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, -bottom, TypedValue.COMPLEX_UNIT_PX)
    }

    internal fun RemoteViews.align(id: Int, alignment: ClockAlignment) {
        // LinearLayout.setGravity only became callable from a widget in Android 12.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val horizontal = when (alignment) {
            ClockAlignment.START -> Gravity.START
            ClockAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
            ClockAlignment.END -> Gravity.END
        }
        setInt(id, "setGravity", horizontal or Gravity.CENTER_VERTICAL)
    }
}
