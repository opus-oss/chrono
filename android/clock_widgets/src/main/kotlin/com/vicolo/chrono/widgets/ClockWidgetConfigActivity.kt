package com.vicolo.chrono.widgets

import android.app.Activity
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import java.util.Calendar
import java.util.Date
import kotlin.math.min

/** Opens when a clock widget is added, and again from the widget's edit button. */
class ClockWidgetConfigActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var kind = WidgetKind.CLOCK
    private var alarms = emptyList<ChronoAlarm>()
    private var config = ClockWidgetConfig()
    /** The alarm to create on saving, if the widget is to get a new one. */
    private var new = ChronoAlarms.new(7, 0)
    private val addsAlarm get() = config.alarmId == ChronoAlarms.NEW_ALARM && ChronoAlarms.ready(this)

    private lateinit var preview: FrameLayout
    private lateinit var form: LinearLayout

    /** Re-reads every control whose value or visibility depends on another one. */
    private val refreshers = mutableListOf<() -> Unit>()

    private val datePatterns = listOf(
        "EEE, d MMM", "EEEE, d MMMM", "EEE, MMM d", "EEEE, MMMM d", "d MMMM yyyy",
        "MMM d, yyyy", "dd/MM/yyyy", "MM/dd/yyyy", "dd.MM.yyyy", "yyyy-MM-dd", "EEEE",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        // Backing out of this screen cancels adding the widget.
        setResult(RESULT_CANCELED, resultIntent())
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        kind = WidgetKind.values().find { provider == ComponentName(this, it.provider) } ?: return finish()
        config = ClockWidgetConfig.load(this, widgetId)
        if (kind == WidgetKind.ALARM) {
            alarms = ChronoAlarms.load(this).orEmpty().sortedBy { it.hour * 60 + it.minute }
            ChronoAlarms.load(this)?.let { ChronoAlarms.followEdits(this, it) }
            if (config.alarmId != ChronoAlarms.NEW_ALARM && alarms.none { it.id == config.alarmId }) {
                // Start with the next alarm that has no widget yet, or a new one.
                val taken = ClockWidgetProvider.ids(this, kind).map { ClockWidgetConfig.load(this, it).alarmId }
                val free = alarms.filter { it.id !in taken }
                val first = free.filter { it.next != null }.minByOrNull { it.next!! } ?: free.firstOrNull()
                config = config.copy(alarmId = first?.id ?: ChronoAlarms.NEW_ALARM)
            }
        }
        setContentView(buildScreen())
        update(config)
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun save() {
        config.save(this, widgetId)
        if (kind == WidgetKind.ALARM && addsAlarm) AlarmSwitch.add(this, new.hour, new.minute)
        ClockWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId, kind)
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    private fun update(new: ClockWidgetConfig) {
        config = new
        refreshers.forEach { it() }
        showPreview()
    }

    private fun showPreview() {
        val options = AppWidgetManager.getInstance(this).getAppWidgetOptions(widgetId)
        val available = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 64
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
        val shownWidth = min(width, available)
        val shownHeight = min(height, 200)
        val sample = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        val alarm = ClockWidgetRenderer.nextAlarmText(this) ?: ClockWidgetRenderer.alarmText(this, sample)
        val views = when (kind) {
            WidgetKind.CLOCK -> ClockWidgetRenderer.render(this, config, shownWidth, shownHeight, alarm)
            WidgetKind.DUAL -> DualClockRenderer.render(this, config, shownWidth, shownHeight, null)
            WidgetKind.ALARM -> AlarmRenderer.render(
                this, config, shownWidth, shownHeight,
                alarms.find { it.id == config.alarmId } ?: new.takeIf { addsAlarm }, null,
            )
        }
        preview.removeAllViews()
        preview.addView(
            views.apply(this, preview),
            FrameLayout.LayoutParams(dp(shownWidth), dp(shownHeight), Gravity.CENTER),
        )
    }

    private fun buildScreen(): View {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        screen.addView(TextView(this).apply {
            setText(
                when (kind) {
                    WidgetKind.CLOCK -> R.string.cw_config_title
                    WidgetKind.DUAL -> R.string.cw_dual_name
                    WidgetKind.ALARM -> R.string.cw_alarm_name
                },
            )
            textSize = 22f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            setTextColor(color(R.color.cw_ink))
            setPadding(dp(20), dp(16), dp(20), dp(12))
        })
        preview = FrameLayout(this).apply {
            // A stand-in wallpaper, dark enough for white text on a clear background.
            background = panel(0xFF4A6070.toInt()).apply {
                orientation = GradientDrawable.Orientation.TL_BR
                colors = intArrayOf(0xFF5E7C8C.toInt(), 0xFF2F3A4A.toInt())
            }
        }
        screen.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(216)).apply {
            setMargins(dp(16), 0, dp(16), dp(8))
        })
        form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(16))
        }
        buildForm()
        screen.addView(
            ScrollView(this).apply { addView(form) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )
        screen.addView(Button(this).apply {
            setText(R.string.cw_save)
            setTextColor(color(R.color.cw_on_accent))
            isAllCaps = false
            textSize = 16f
            stateListAnimator = null
            background = RippleDrawable(ColorStateList.valueOf(0x33000000), panel(color(R.color.cw_accent)), null)
            setOnClickListener { save() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply {
            setMargins(dp(16), dp(8), dp(16), dp(12))
        })
        return screen
    }

    private fun buildForm() {
        val clock = kind == WidgetKind.CLOCK
        val dual = kind == WidgetKind.DUAL
        if (kind == WidgetKind.ALARM) section(R.string.cw_alarm) {
            if (!ChronoAlarms.ready(context)) {
                addView(TextView(context).apply {
                    setText(R.string.cw_no_alarms)
                    textSize = 16f
                    setTextColor(color(R.color.cw_ink))
                    setPadding(0, dp(14), 0, dp(14))
                })
            } else {
                val ids = alarms.map { it.id } + ChronoAlarms.NEW_ALARM
                val names = alarms.map { describe(it) } + getString(R.string.cw_new_alarm)
                choice(R.string.cw_alarm, names, { ids.indexOf(config.alarmId) }) { update(config.copy(alarmId = ids[it])) }
                newTime()
            }
            toggle(R.string.cw_show_switch, { config.showSwitch }) { update(config.copy(showSwitch = it)) }
            choice(
                R.string.cw_switch_side,
                listOf(getString(R.string.cw_align_start), getString(R.string.cw_align_end)),
                { if (config.switchLeft) 0 else 1 },
                visible = { config.showSwitch },
            ) { update(config.copy(switchLeft = it == 0)) }
            toggle(R.string.cw_show_utc, { config.showUtc }) { update(config.copy(showUtc = it)) }
        }
        section(R.string.cw_section_look) {
            val themes = ClockTheme.values()
            choice(
                R.string.cw_theme,
                themes.map { it.label } + getString(R.string.cw_theme_custom),
                { config.theme?.ordinal ?: themes.size },
            ) { themes.getOrNull(it)?.let { theme -> update(config.withTheme(theme)) } }
            if (clock) choice(R.string.cw_layout, ClockLayout.values().map { getString(it.label) }, { config.layout.ordinal }) {
                update(config.copy(layout = ClockLayout.values()[it]))
            }
            if (!dual) choice(R.string.cw_alignment, ClockAlignment.values().map { getString(it.label) }, { config.alignment.ordinal }) {
                update(config.copy(alignment = ClockAlignment.values()[it]))
            }
            val fonts = ClockFont.values()
            choice(R.string.cw_font, fonts.map { it.label }, { config.font.ordinal }, { fonts[it].family }) {
                update(config.copy(font = fonts[it]))
            }
            toggle(R.string.cw_bold, { config.bold }) { update(config.copy(bold = it)) }
            toggle(R.string.cw_auto_size, { config.autoSize }) { update(config.copy(autoSize = it)) }
        }
        section(R.string.cw_section_time) {
            choice(R.string.cw_time_format, HourFormat.values().map { getString(it.label) }, { config.hourFormat.ordinal }) {
                update(config.copy(hourFormat = HourFormat.values()[it]))
            }
            toggle(R.string.cw_leading_zero, { config.leadingZero }) { update(config.copy(leadingZero = it)) }
            toggle(R.string.cw_am_pm, { config.showAmPm }, {
                config.layout != ClockLayout.TALL && config.hourFormat != HourFormat.H24
            }) { update(config.copy(showAmPm = it)) }
            if (dual) {
                toggle(R.string.cw_divider, { config.divider }) { update(config.copy(divider = it)) }
                toggle(R.string.cw_accent_utc, { config.accentMinutes }) { update(config.copy(accentMinutes = it)) }
            }
            if (clock) toggle(R.string.cw_accent_minutes, { config.accentMinutes }, { config.layout == ClockLayout.TALL }) {
                update(config.copy(accentMinutes = it))
            }
            slider(R.string.cw_size, 16, 160, { config.timeSize }, { !config.autoSize }) { update(config.copy(timeSize = it)) }
            colorRow({ config.timeColor }) { update(config.copy(timeColor = it)) }
        }
        if (kind != WidgetKind.ALARM) section(if (dual) R.string.cw_section_labels else R.string.cw_section_date) {
            if (dual) {
                field(R.string.cw_local_label, config.localLabel) { update(config.copy(localLabel = it)) }
                field(R.string.cw_utc_label, config.utcLabel) { update(config.copy(utcLabel = it)) }
            }
            toggle(R.string.cw_show_date, { config.showDate }) { update(config.copy(showDate = it)) }
            dateFormat()
            slider(R.string.cw_size, 8, 60, { config.dateSize }, { config.showDate && !config.autoSize }) {
                update(config.copy(dateSize = it))
            }
            colorRow({ config.dateColor }, { config.showDate }) { update(config.copy(dateColor = it)) }
        }
        section(if (clock) R.string.cw_section_alarm else R.string.cw_section_details) {
            if (clock) toggle(R.string.cw_show_alarm, { config.showAlarm }) { update(config.copy(showAlarm = it)) }
            slider(R.string.cw_size, 8, 60, { config.alarmSize }, { !dual && config.showAlarm && !config.autoSize }) {
                update(config.copy(alarmSize = it))
            }
            colorRow({ config.alarmColor }, { config.showAlarm }) { update(config.copy(alarmColor = it)) }
        }
        section(R.string.cw_section_background) {
            colorRow({ config.backgroundColor }) { update(config.copy(backgroundColor = it)) }
            slider(R.string.cw_opacity, 0, 100, { config.backgroundOpacity }) {
                update(config.copy(backgroundOpacity = it))
            }
            toggle(R.string.cw_border, { config.border }, { config.backgroundOpacity > 0 }) {
                update(config.copy(border = it))
            }
        }
    }

    private fun describe(alarm: ChronoAlarm): String {
        val time = DateFormat.getTimeFormat(this).format(Date(alarm.moment()))
        return if (alarm.label.isBlank()) time else "$time  ${alarm.label}"
    }

    private fun LinearLayout.newTime() {
        val time = Button(context).apply {
            isAllCaps = false
            textSize = 18f
            setTextColor(color(R.color.cw_accent))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f)
            setOnClickListener {
                TimePickerDialog(context, { _, hour, minute ->
                    new = ChronoAlarms.new(hour, minute)
                    update(config)
                }, new.hour, new.minute, DateFormat.is24HourFormat(context)).show()
            }
        }
        refreshers += { time.text = describe(new) }
        row(R.string.cw_section_time, time) { addsAlarm }
    }

    private fun LinearLayout.field(label: Int, value: String, onEdit: (String) -> Unit) {
        val field = EditText(context)
        field.contentDescription = getString(label)
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        field.setText(value)
        field.onChange(onEdit)
        field.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f)
        row(label, field) { true }
    }

    private fun LinearLayout.dateFormat() {
        var custom = config.datePattern !in datePatterns
        val today = Date()
        val field = EditText(this@ClockWidgetConfigActivity).apply {
            setHint(R.string.cw_date_pattern)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(config.datePattern)
        }
        choice(
            R.string.cw_date_format,
            datePatterns.map { DateFormat.format(it, today).toString() } + getString(R.string.cw_date_custom),
            { if (custom) datePatterns.size else datePatterns.indexOf(config.datePattern) },
            visible = { config.showDate },
        ) {
            custom = it == datePatterns.size
            if (custom) {
                field.setText(config.datePattern)
                update(config)
            } else {
                update(config.copy(datePattern = datePatterns[it]))
            }
        }
        addView(field)
        refreshers += { field.showIf(config.showDate && custom) }
        field.onChange { if (custom && it != config.datePattern) update(config.copy(datePattern = it)) }
    }

    // Form building blocks

    private fun panel(fill: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(9).toFloat()
    }

    private fun section(title: Int, build: LinearLayout.() -> Unit) {
        form.addView(TextView(this).apply {
            setText(title)
            textSize = 13f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            setTextColor(color(R.color.cw_accent))
            setPadding(dp(4), dp(16), 0, dp(6))
        })
        form.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panel(color(R.color.cw_panel))
            setPadding(dp(16), dp(6), dp(16), dp(6))
            build()
        })
    }

    private fun LinearLayout.row(label: Int, control: View, visible: () -> Boolean) {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            addView(TextView(context).apply {
                setText(label)
                textSize = 16f
                setTextColor(color(R.color.cw_ink))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
            addView(control)
        }
        addView(row)
        refreshers += { row.showIf(visible()) }
    }

    private fun View.showIf(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun LinearLayout.choice(
        label: Int,
        items: List<String>,
        selected: () -> Int,
        family: ((Int) -> String)? = null,
        visible: () -> Boolean = { true },
        onPick: (Int) -> Unit,
    ) {
        val spinner = Spinner(context)
        spinner.contentDescription = getString(label)
        spinner.adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {
            private fun View.styled(position: Int) = apply {
                if (family != null) (this as TextView).typeface = Typeface.create(family(position), Typeface.NORMAL)
            }

            override fun getView(position: Int, view: View?, parent: ViewGroup) =
                super.getView(position, view, parent).styled(position)

            override fun getDropDownView(position: Int, view: View?, parent: ViewGroup) =
                super.getDropDownView(position, view, parent).styled(position)
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinner.setSelection(selected())
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (position != selected()) onPick(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
        refreshers += { if (spinner.selectedItemPosition != selected()) spinner.setSelection(selected()) }
        spinner.layoutParams = LinearLayout.LayoutParams(0, dp(48), 3f)
        row(label, spinner, visible)
    }

    private fun LinearLayout.toggle(
        label: Int,
        value: () -> Boolean,
        visible: () -> Boolean = { true },
        onChange: (Boolean) -> Unit,
    ) {
        val toggle = Switch(context)
        toggle.contentDescription = getString(label)
        toggle.minimumHeight = dp(48)
        toggle.isChecked = value()
        toggle.setOnCheckedChangeListener { _, checked -> if (checked != value()) onChange(checked) }
        row(label, toggle, visible)
    }

    private fun LinearLayout.slider(
        label: Int,
        from: Int,
        to: Int,
        value: () -> Int,
        visible: () -> Boolean = { true },
        onChange: (Int) -> Unit,
    ) {
        val number = TextView(context).apply {
            gravity = Gravity.END
            setTextColor(color(R.color.cw_ink_soft))
        }
        val bar = SeekBar(context)
        bar.contentDescription = getString(label)
        bar.max = to - from
        bar.progress = value() - from
        bar.onChange { if (it + from != value()) onChange(it + from) }
        refreshers += {
            number.text = value().toString()
            if (bar.progress != value() - from) bar.progress = value() - from
        }
        row(label, LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(bar, LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(number, LinearLayout.LayoutParams(dp(32), ViewGroup.LayoutParams.WRAP_CONTENT))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 5f)
        }, visible)
    }

    private fun LinearLayout.colorRow(
        value: () -> Int,
        visible: () -> Boolean = { true },
        onPick: (Int) -> Unit,
    ) {
        val swatch = View(context)
        swatch.layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
        swatch.contentDescription = getString(R.string.cw_color)
        swatch.setOnClickListener {
            ColorPickerDialog.show(this@ClockWidgetConfigActivity, R.string.cw_color, value(), onPick)
        }
        refreshers += { swatch.background = ColorPickerDialog.swatch(this@ClockWidgetConfigActivity, value()) }
        row(R.string.cw_color, swatch, visible)
    }
}
