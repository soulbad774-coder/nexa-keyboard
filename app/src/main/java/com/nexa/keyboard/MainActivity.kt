package com.nexa.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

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
            gravity = Gravity.CENTER_VERTICAL; typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        content.addView(TextView(this).apply {
            text = "Keyboard • One combined offline-first app"; textSize = 15f; setTextColor(0xFF343946.toInt())
        })
        content.addView(TextView(this).apply {
            text = "No login or signup. Basic typing works locally."; textSize = 14f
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
            hint = "Tap here and start typing…"; textSize = 16f; minLines = 2
            setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(0xFFFFFFFF.toInt())
        })

        content.addView(section("Keyboard appearance"))
        val heightLabel = TextView(this).apply { setTextColor(0xFF596273.toInt()) }
        val seek = SeekBar(this).apply {
            max = 240
            progress = (prefs.getInt("keyboard_height", 290) - 180).coerceIn(0, 240)
        }
        fun updateLabel() { heightLabel.text = "${seek.progress + 180} dp • Drag the keyboard handle to resize quickly" }
        updateLabel()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                updateLabel()
                if (fromUser) prefs.edit().putInt("keyboard_height", p + 180).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        content.addView(heightLabel); content.addView(seek)
        content.addView(fieldLabel("Keyboard theme"))
        val theme = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Light", "Dark", "Ocean"))
            setSelection(listOf("Light", "Dark", "Ocean").indexOf(prefs.getString("keyboard_theme", "Light")).coerceAtLeast(0))
        }
        theme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("keyboard_theme", listOf("Light", "Dark", "Ocean")[position]).apply()
            }
        }
        content.addView(theme)
        content.addView(fieldLabel("Typing layout"))
        val layouts = listOf("English QWERTY", "Hindi Devanagari", "Kashmiri Devanagari", "Kashmiri Arabic", "Urdu Arabic", "Punjabi Gurmukhi")
        val layoutSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, layouts)
            setSelection(layouts.indexOf(prefs.getString("typing_layout", "English QWERTY")).coerceAtLeast(0))
        }
        layoutSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("typing_layout", layouts[position]).apply()
            }
        }
        content.addView(layoutSpinner)
        content.addView(Switch(this).apply {
            text = "Double-space inserts period"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("double_space_period", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("double_space_period", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Show number row"; setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("number_row", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("number_row", checked).apply() }
        })

        content.addView(section("Translation & AI provider"))
        content.addView(TextView(this).apply {
            text = "When you tap Translate, NEXA sends the selected text and, only if local learning is enabled, up to 30 frequently used words as wording hints. Online use is off until you enable consent below."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        val provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Gemini", "OpenAI-compatible (GPT / Grok / custom)"))
            setSelection(if ((prefs.getString("ai_provider", "Gemini") ?: "Gemini") == "Gemini") 0 else 1)
        }
        content.addView(fieldLabel("Provider")); content.addView(provider)
        content.addView(fieldLabel("Input language for Translate"))
        val sourceLanguage = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("English", "Kashmiri"))
            setSelection(if ((prefs.getString("translation_source_language", "English") ?: "English") == "English") 0 else 1)
        }
        content.addView(sourceLanguage)
        val endpoint = editField("API endpoint", "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent")
        endpoint.setText(prefs.getString("ai_endpoint", "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"))
        content.addView(endpoint)
        val model = editField("Model name", "gemini-2.0-flash")
        model.setText(prefs.getString("ai_model", "gemini-2.0-flash"))
        var lastProviderPosition = provider.selectedItemPosition
        provider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (position == lastProviderPosition) return
                lastProviderPosition = position
                if (position == 0) {
                    endpoint.setText("https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent")
                    model.setText("gemini-2.0-flash")
                } else {
                    endpoint.setText("https://api.openai.com/v1/chat/completions")
                    model.setText("gpt-4o-mini")
                }
            }
        }
        content.addView(model)
        val apiKey = EditText(this).apply {
            hint = "API key (stored encrypted on this device)"
            textSize = 14f; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true); setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        content.addView(apiKey)
        content.addView(Switch(this).apply {
            text = "Allow selected text and optional learned-word hints to be sent for translation"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("online_translation_consent", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("online_translation_consent", checked).apply()
            }
        })
        content.addView(action("Clear saved API key") {
            SecretStore.save(this, "")
            Toast.makeText(this, "Saved API key cleared", Toast.LENGTH_SHORT).show()
        })
        content.addView(action("Save provider settings") {
            val selected = provider.selectedItemPosition == 0
            prefs.edit()
                .putString("ai_provider", if (selected) "Gemini" else "OpenAI-compatible")
                .putString("ai_endpoint", endpoint.text.toString().trim())
                .putString("ai_model", model.text.toString().trim())
                .putString("translation_source_language", if (sourceLanguage.selectedItemPosition == 0) "English" else "Kashmiri")
                .apply()
            if (apiKey.text.isNotBlank()) SecretStore.save(this, apiKey.text.toString().trim())
            Toast.makeText(this, "Provider settings saved on this device", Toast.LENGTH_SHORT).show()
        })

        content.addView(section("Daily typing learning"))
        content.addView(Switch(this).apply {
            text = "Learn my frequently used words on this device"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("local_learning_enabled", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("local_learning_enabled", checked).apply()
            }
        })
        content.addView(TextView(this).apply {
            text = "Learning stores word counts only, not complete messages. Password, email and sensitive fields are excluded. Learning is off by default."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        content.addView(action("Clear learned words") {
            LocalLearning.clear(this)
            Toast.makeText(this, "Learned word counts cleared", Toast.LENGTH_SHORT).show()
        })

        content.addView(section("Current feature status"))
        content.addView(TextView(this).apply {
            text = "Working: basic English QWERTY, shift, symbols, backspace, emoji, clipboard paste and local clipboard history (up to 50 items, captured only while the keyboard is visible with sensitive-pattern filtering), adjustable height, Light/Dark/Ocean themes and optional local word-count learning. Online English/Kashmiri-to-Hinglish translation requires a configured provider, selected text and consent. Kashmiri quality depends on the provider/model. Offline Kashmiri translation, full AI writing studio, voice typing, swipe typing and advanced autocorrect are not yet included."
            textSize = 14f; setTextColor(0xFF687080.toInt()); setPadding(0, dp(4), 0, dp(14))
        })
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun section(title: String) = TextView(this).apply {
        text = title; textSize = 17f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(0xFF202532.toInt()); setPadding(0, dp(20), 0, dp(8))
    }
    private fun fieldLabel(label: String) = TextView(this).apply {
        text = label; textSize = 13f; setTextColor(0xFF596273.toInt()); setPadding(0, dp(8), 0, dp(4))
    }
    private fun editField(label: String, hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 14f; setSingleLine(true)
        setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(0xFFFFFFFF.toInt())
        contentDescription = label
    }
    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f
        setOnClickListener { click() }
    }
}
