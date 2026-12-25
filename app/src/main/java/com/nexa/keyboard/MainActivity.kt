package com.nexa.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(0xFFF4F5F8.toInt())
        }
        content.addView(TextView(this).apply {
            text = "NEXA"; textSize = 30f; setTextColor(0xFF171923.toInt())
            gravity = Gravity.CENTER_VERTICAL
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        content.addView(TextView(this).apply {
            text = "Keyboard"; textSize = 19f; setTextColor(0xFF343946.toInt())
        })
        content.addView(TextView(this).apply {
            text = "Private by design • No login or signup"; textSize = 14f
            setTextColor(0xFF687080.toInt()); setPadding(0, dp(6), 0, dp(18))
        })
        content.addView(section("Get started"))
        content.addView(action("1. Enable NEXA Keyboard") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        content.addView(action("2. Choose NEXA Keyboard") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        content.addView(section("Try your keyboard"))
        content.addView(EditText(this).apply {
            hint = "Tap here and start typing…"
            textSize = 16f
            minLines = 2
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFFFFFFFF.toInt())
        })

        content.addView(section("Keyboard appearance"))
        val heightLabel = TextView(this).apply { setTextColor(0xFF596273.toInt()) }
        val seek = SeekBar(this).apply {
            max = 240
            progress = (prefs.getInt("keyboard_height", 290) - 180).coerceIn(0, 240)
        }
        fun updateLabel() { heightLabel.text = "${seek.progress + 180} dp • Drag the handle on the keyboard for quick resizing" }
        updateLabel()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                updateLabel()
                if (fromUser) prefs.edit().putInt("keyboard_height", p + 180).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        content.addView(heightLabel)
        content.addView(seek)
        content.addView(Switch(this).apply {
            text = "Show number row"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("number_row", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("number_row", checked).apply()
            }
        })

        content.addView(section("About this build"))
        content.addView(TextView(this).apply {
            text = "This foundation build includes basic English typing, shift, symbols, emoji insertion, clipboard paste and keyboard resizing. Language prediction, Kashmiri, translation, AI writing and clipboard history are not implemented yet. No text is uploaded to a server."
            textSize = 14f; setTextColor(0xFF687080.toInt())
            setPadding(0, dp(4), 0, dp(14))
        })
        val scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
    }

    private fun section(title: String) = TextView(this).apply {
        text = title; textSize = 17f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(0xFF202532.toInt()); setPadding(0, dp(20), 0, dp(8))
    }

    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f
        setOnClickListener { click() }
    }
}
