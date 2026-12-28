package com.vicolo.chrono.widgets

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** Swatches, sliders and a hex field for picking one opaque color. */
object ColorPickerDialog {
    private val swatches = listOf(
        0xFFFFFFFF, 0xFFE7E4D9, 0xFFB1AFA1, 0xFF5F5236, 0xFF2B2114, 0xFF000000,
        0xFFD98A3D, 0xFFD79921, 0xFFD0655C, 0xFF4BBFA6, 0xFF8FA8C9, 0xFFAB8FC0,
        0xFF222627, 0xFF1B1E1F, 0xFF292824, 0xFFE8D9BF, 0xFFF6F3E5, 0xFF97AB8A,
    ).map { it.toInt() }

    fun swatch(activity: Activity, color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(activity.dp(1), activity.color(R.color.cw_ink_soft))
    }

    fun show(activity: Activity, title: Int, initial: Int, onPick: (Int) -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)
        var picked = initial
        var updating = false

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(24), activity.dp(16), activity.dp(24), 0)
        }
        val sample = View(activity)
        content.addView(sample, LinearLayout.LayoutParams(activity.dp(56), activity.dp(56)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = activity.dp(12)
        })

        val hex = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(7))
            contentDescription = activity.getString(R.string.cw_hex)
        }
        val bars = listOf(
            Triple(R.string.cw_hue, 360, 1f),
            Triple(R.string.cw_saturation, 100, 100f),
            Triple(R.string.cw_brightness, 100, 100f),
        ).map { (label, max, factor) ->
            SeekBar(activity).apply {
                this.max = max
                tag = factor
                contentDescription = activity.getString(label)
            }
        }

        fun refresh(source: View?) {
            updating = true
            sample.background = swatch(activity, picked)
            if (source !is SeekBar) {
                Color.colorToHSV(picked, hsv)
                bars.forEachIndexed { i, bar -> bar.progress = Math.round(hsv[i] * bar.tag as Float) }
            }
            if (source !== hex) hex.setText(String.format("#%06X", picked and 0xFFFFFF))
            updating = false
        }

        swatches.chunked(6).forEach { colors ->
            val row = LinearLayout(activity)
            colors.forEach { color ->
                val button = View(activity).apply {
                    background = swatch(activity, color)
                    contentDescription = String.format("#%06X", color and 0xFFFFFF)
                    setOnClickListener {
                        picked = color
                        refresh(null)
                    }
                }
                val cell = LinearLayout(activity).apply {
                    gravity = Gravity.CENTER
                    addView(button, LinearLayout.LayoutParams(activity.dp(36), activity.dp(36)))
                }
                row.addView(cell, LinearLayout.LayoutParams(0, activity.dp(44), 1f))
            }
            content.addView(row)
        }

        bars.forEachIndexed { index, bar ->
            content.addView(TextView(activity).apply {
                text = bar.contentDescription
                setPadding(0, activity.dp(10), 0, 0)
            })
            content.addView(bar)
            bar.onChange { value ->
                if (!updating) {
                    hsv[index] = value / (bar.tag as Float)
                    picked = Color.HSVToColor(hsv)
                    refresh(bar)
                }
            }
        }
        content.addView(hex)
        hex.onChange { text ->
            val digits = text.removePrefix("#")
            if (!updating && digits.length == 6) {
                digits.toIntOrNull(16)?.let {
                    picked = it or 0xFF000000.toInt()
                    refresh(hex)
                }
            }
        }
        refresh(null)

        AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(ScrollView(activity).apply { addView(content) })
            .setPositiveButton(R.string.cw_ok) { _, _ -> onPick(picked) }
            .setNegativeButton(R.string.cw_cancel, null)
            .show()
    }
}
