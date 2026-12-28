package com.vicolo.chrono.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
    private var config = ClockWidgetConfig()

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
        if (provider != ComponentName(this, ClockWidgetProvider::class.java)) {
            finish()
            return
        }
        config = ClockWidgetConfig.load(this, widgetId)
        setContentView(buildScreen())
        update(config)
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun save() {
        config.save(this, widgetId)
        ClockWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId)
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
        val views = ClockWidgetRenderer.render(this, config, shownWidth, shownHeight, alarm)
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
            setText(R.string.cw_config_title)
            textSize = 22f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            setTextColor(color(R.color.cw_ink))
            setPadding(dp(20), dp(16), dp(20), dp(12))
        })
        preview = FrameLayout(this).apply {
            // Mid grey, so both light and dark text show up on a clear background.
            background = panel(0xFF6F7678.toInt())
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
            backgroundTintList = ColorStateList.valueOf(color(R.color.cw_accent))
            setOnClickListener { save() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply {
            setMargins(dp(12), dp(4), dp(12), dp(8))
        })
        return screen
    }

    private fun buildForm() {
        section(R.string.cw_section_look) {
            val themes = ClockTheme.values()
            choice(
                R.string.cw_theme,
                themes.map { it.label } + getString(R.string.cw_theme_custom),
                { config.theme?.ordinal ?: themes.size },
            ) { themes.getOrNull(it)?.let { theme -> update(config.withTheme(theme)) } }
            choice(R.string.cw_layout, ClockLayout.values().map { getString(it.label) }, { config.layout.ordinal }) {
                update(config.copy(layout = ClockLayout.values()[it]))
            }
            choice(R.string.cw_alignment, ClockAlignment.values().map { getString(it.label) }, { config.alignment.ordinal }) {
                update(config.copy(alignment = ClockAlignment.values()[it]))
            }
            val fonts = ClockFont.values()
            choice(R.string.cw_font, fonts.map { it.label }, { config.font.ordinal }, { fonts[it].family }) {
                update(config.copy(font = fonts[it]))
            }
            toggle(R.string.cw_bold, { config.bold }) { update(config.copy(bold = it)) }
        }
        section(R.string.cw_section_time) {
            choice(R.string.cw_time_format, HourFormat.values().map { getString(it.label) }, { config.hourFormat.ordinal }) {
                update(config.copy(hourFormat = HourFormat.values()[it]))
            }
            toggle(R.string.cw_leading_zero, { config.leadingZero }) { update(config.copy(leadingZero = it)) }
            toggle(R.string.cw_am_pm, { config.showAmPm }, {
                config.layout != ClockLayout.TALL && config.hourFormat != HourFormat.H24
            }) { update(config.copy(showAmPm = it)) }
            slider(R.string.cw_size, 16, 160, { config.timeSize }) { update(config.copy(timeSize = it)) }
            colorRow({ config.timeColor }) { update(config.copy(timeColor = it)) }
        }
        section(R.string.cw_section_date) {
            toggle(R.string.cw_show_date, { config.showDate }) { update(config.copy(showDate = it)) }
            dateFormat()
            slider(R.string.cw_size, 8, 60, { config.dateSize }, { config.showDate }) {
                update(config.copy(dateSize = it))
            }
            colorRow({ config.dateColor }, { config.showDate }) { update(config.copy(dateColor = it)) }
        }
        section(R.string.cw_section_alarm) {
            toggle(R.string.cw_show_alarm, { config.showAlarm }) { update(config.copy(showAlarm = it)) }
            slider(R.string.cw_size, 8, 60, { config.alarmSize }, { config.showAlarm }) {
                update(config.copy(alarmSize = it))
            }
            colorRow({ config.alarmColor }, { config.showAlarm }) { update(config.copy(alarmColor = it)) }
        }
        section(R.string.cw_section_background) {
            colorRow({ config.backgroundColor }) { update(config.copy(backgroundColor = it)) }
            slider(R.string.cw_opacity, 0, 100, { config.backgroundOpacity }) {
                update(config.copy(backgroundOpacity = it))
            }
        }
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
