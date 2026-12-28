package com.vicolo.chrono.widgets

import android.content.Context
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.SeekBar

internal fun Context.dp(value: Int) = Math.round(value * resources.displayMetrics.density)

@Suppress("DEPRECATION")
internal fun Context.color(id: Int) =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) getColor(id) else resources.getColor(id)

internal fun SeekBar.onChange(action: (Int) -> Unit) =
    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = action(progress)
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    })

internal fun EditText.onChange(action: (String) -> Unit) =
    addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(text: Editable) = action(text.toString())
        override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) = Unit
    })
