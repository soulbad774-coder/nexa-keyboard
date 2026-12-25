package com.nexa.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(20))
            setBackgroundColor(0xFFF4F5F8.toInt())
        }
        root.addView(TextView(this).apply {
            text = "NEXA"; textSize = 30f; setTextColor(0xFF171923.toInt()); gravity = Gravity.CENTER_VERTICAL
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Keyboard"; textSize = 19f; setTextColor(0xFF343946.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Private by design • No account required"; textSize = 14f
            setTextColor(0xFF687080.toInt()); setPadding(0, dp(6), 0, dp(24))
        })
        root.addView(action("1. Enable NEXA Keyboard") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(action("2. Choose NEXA Keyboard") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        root.addView(TextView(this).apply {
            text = "Keyboard height"; textSize = 17f; setTextColor(0xFF202532.toInt())
            setPadding(0, dp(24), 0, dp(6))
        })
        val heightLabel = TextView(this).apply { setTextColor(0xFF596273.toInt()) }
        val seek = SeekBar(this).apply {
            max = 160
            progress = (prefs.getInt("keyboard_height", 270) - 180).coerceIn(0, 160)
        }
        fun updateLabel() { heightLabel.text = "${seek.progress + 180} dp • You can also drag the handle on the keyboard" }
        updateLabel()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                updateLabel()
                if (fromUser) prefs.edit().putInt("keyboard_height", p + 180).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        root.addView(heightLabel); root.addView(seek)
        root.addView(TextView(this).apply {
            text = "The keyboard includes a top drag handle for quick manual resizing. More languages, dictionaries, AI providers and themes will arrive in staged updates."
            textSize = 14f; setTextColor(0xFF687080.toInt()); setPadding(0, dp(18), 0, dp(12))
        })
        root.addView(action("Keyboard settings") { startActivity(Intent(this, MainActivity::class.java)) })
        setContentView(root)
    }

    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f
        setOnClickListener { click() }
    }
}
