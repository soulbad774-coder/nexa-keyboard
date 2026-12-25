package com.nexa.keyboard

import android.app.Activity
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import java.util.concurrent.Executors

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

        content.addView(section("App appearance"))
        content.addView(fieldLabel("Settings screen theme"))
        val appThemeOptions = listOf("Light", "Dark", "System")
        val appTheme = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, appThemeOptions)
            setSelection(appThemeOptions.indexOf(prefs.getString("app_theme", "Light")).coerceAtLeast(0))
        }
        appTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("app_theme", appThemeOptions[position]).apply()
                val dark = appThemeOptions[position] == "Dark" || (appThemeOptions[position] == "System" && (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES)
                content.setBackgroundColor(if (dark) 0xFF171A21.toInt() else 0xFFF4F5F8.toInt())
                for (index in 0 until content.childCount) {
                    val child = content.getChildAt(index)
                    if (child is TextView) child.setTextColor(if (dark) 0xFFE7EAF0.toInt() else 0xFF343946.toInt())
                }
            }
        }
        content.addView(appTheme)

        content.addView(section("Keyboard appearance"))
        content.addView(fieldLabel("Keyboard width"))
        content.addView(sizeSeek("keyboard_width_percent", 70, 100, 100))
        content.addView(fieldLabel("One-handed keyboard position"))
        val handOptions = listOf("Center", "Left", "Right")
        val hand = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, handOptions)
            setSelection(handOptions.indexOf(prefs.getString("one_handed_mode", "Center")).coerceAtLeast(0))
        }
        hand.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("one_handed_mode", handOptions[position]).apply()
            }
        }
        content.addView(hand)
        val heightLabel = TextView(this).apply { setTextColor(0xFF596273.toInt()) }
        val seek = SeekBar(this).apply {
            max = 150
            progress = (prefs.getInt("keyboard_height", 330) - 330).coerceIn(0, 150)
        }
        fun updateLabel() { heightLabel.text = "${seek.progress + 330} dp • Drag the keyboard handle to resize quickly" }
        updateLabel()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                updateLabel()
                if (fromUser) prefs.edit().putInt("keyboard_height", p + 330).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        content.addView(heightLabel); content.addView(seek)
        content.addView(fieldLabel("Keyboard theme"))
        val themeNames = KeyboardThemeCatalog.names
        val theme = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, themeNames)
            setSelection(themeNames.indexOf(prefs.getString("keyboard_theme", "Light")).coerceAtLeast(0))
        }
        theme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("keyboard_theme", themeNames[position]).apply()
            }
        }
        content.addView(theme)
        content.addView(action("Add theme background from gallery") {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(picker, 9021)
        })
        content.addView(fieldLabel("Key height"))
        content.addView(sizeSeek("key_height", 28, 54, 38))
        content.addView(fieldLabel("Key text size"))
        content.addView(sizeSeek("key_text_scale", 75, 140, 100))
        content.addView(fieldLabel("Key spacing"))
        content.addView(sizeSeek("key_gap", 0, 5, 1))
        content.addView(fieldLabel("Toolbar button height"))
        content.addView(sizeSeek("toolbar_height", 24, 48, 32))
        content.addView(section("Languages & layouts"))
        content.addView(TextView(this).apply {
            text = "Select a typing layout. Hinglish (Roman) and Kashmiri (Roman) use Latin QWERTY with language-aware word suggestions. Script-mapped layouts are basic phonetic mappings, not full transliteration engines."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        content.addView(fieldLabel("Typing layout"))
        val layouts = listOf("English (India)", "English QWERTY", "Hinglish (Roman)", "Kashmiri (Roman)", "Hindi Devanagari", "Kashmiri Devanagari", "Kashmiri Arabic", "Urdu Arabic", "Punjabi Gurmukhi")
        val layoutSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, layouts)
            setSelection(layouts.indexOf(prefs.getString("typing_layout", "English (India)")).coerceAtLeast(0))
        }
        layoutSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString("typing_layout", layouts[position]).apply()
            }
        }
        content.addView(layoutSpinner)
        content.addView(action("Add selected language to keyboard") {
            prefs.edit().putString("typing_layout", layouts[layoutSpinner.selectedItemPosition]).apply()
            Toast.makeText(this, "Selected: " + layouts[layoutSpinner.selectedItemPosition], Toast.LENGTH_SHORT).show()
        })
        content.addView(section("Offline starter language packs"))
        content.addView(TextView(this).apply {
            text = "These small dictionaries are bundled in the APK and work without internet. Install or remove them here. They improve word suggestions only; they are not translation models or complete language packs."
            textSize = 12f; setTextColor(0xFF687080.toInt())
        })
        LanguagePackManager.all().forEach { pack ->
            content.addView(Switch(this).apply {
                text = pack.title
                setTextColor(0xFF343946.toInt())
                isChecked = LanguagePackManager.isInstalled(this@MainActivity, pack.id)
                setOnCheckedChangeListener { _, checked ->
                    LanguagePackManager.setInstalled(this@MainActivity, pack.id, checked)
                    Toast.makeText(this@MainActivity,
                        if (checked) "${pack.title} installed for offline suggestions" else "${pack.title} removed",
                        Toast.LENGTH_SHORT).show()
                }
            })
            content.addView(TextView(this).apply {
                text = pack.description
                textSize = 12f; setTextColor(0xFF687080.toInt())
            })
        }
        content.addView(Switch(this).apply {
            text = "Basic offline autocorrect"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("offline_autocorrect", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("offline_autocorrect", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Double-space inserts period"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("double_space_period", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("double_space_period", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Keyboard vibration on key press"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("key_haptics", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("key_haptics", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Keyboard click sound"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("key_sounds", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("key_sounds", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Show number row"; setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("number_row", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("number_row", checked).apply() }
        })
        content.addView(Switch(this).apply {
            text = "Show cursor movement and text selection row"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("cursor_controls", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("cursor_controls", checked).apply() }
        })

        content.addView(section("AI Writing Studio"))
        content.addView(TextView(this).apply {
            text = "Use your configured AI provider for grammar fixes, rewriting, tone changes, summaries, smart replies and custom prompts. Requires internet, an API key and explicit online consent."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        content.addView(action("Open AI Writing Studio") { showAiWritingStudio() })

        content.addView(section("AI Assistant & API key"))
        content.addView(action("Open AI setup / paste API key") { showAiSetupDialog() })
        content.addView(action("Clear saved API key") {
            SecretStore.save(this, "")
            Toast.makeText(this, "API key cleared. Paste a replacement whenever needed.", Toast.LENGTH_LONG).show()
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

        content.addView(section("Personal dictionary"))
        content.addView(TextView(this).apply {
            text = "Add names, slang and custom words. These stay on this device and can appear in offline suggestions."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        val personalWord = editField("Personal word", "Type a word to add")
        content.addView(personalWord)
        content.addView(action("Add word to personal dictionary") {
            val word = personalWord.text.toString()
            if (PersonalDictionary.add(this, word)) {
                personalWord.text.clear()
                Toast.makeText(this, "Word added to your local dictionary", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this, "Enter a valid word (2–40 letters)", Toast.LENGTH_SHORT).show()
        })
        content.addView(action("Clear personal dictionary") {
            getSharedPreferences("nexa_personal_dictionary", Context.MODE_PRIVATE).edit().clear().apply()
            Toast.makeText(this, "Personal dictionary cleared", Toast.LENGTH_SHORT).show()
        })

        content.addView(section("Privacy & incognito"))
        content.addView(Switch(this).apply {
            text = "Incognito keyboard mode"
            setTextColor(0xFF343946.toInt())
            isChecked = prefs.getBoolean("incognito_mode", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("incognito_mode", checked).apply()
                Toast.makeText(this@MainActivity,
                    if (checked) "Incognito enabled. Suggestions, learning, clipboard history and AI are disabled while typing." else "Incognito disabled.",
                    Toast.LENGTH_LONG).show()
            }
        })
        content.addView(TextView(this).apply {
            text = "When enabled, NEXA treats every editor as private: no personalized suggestions, local learning, clipboard capture, translation or AI handoff. Existing clipboard items remain until you clear them."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        content.addView(action("Clear clipboard history now") {
            ClipboardHistory.clear(this)
            Toast.makeText(this, "Clipboard history cleared", Toast.LENGTH_SHORT).show()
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
            text = "Learning stores individual word counts and short two-word context patterns only, never complete messages. This powers context-aware next-word suggestions on this device. Password, email and sensitive fields are excluded. Learning is off by default."
            textSize = 13f; setTextColor(0xFF687080.toInt())
        })
        content.addView(action("Clear learned words") {
            LocalLearning.clear(this)
            Toast.makeText(this, "All local typing patterns cleared", Toast.LENGTH_SHORT).show()
        })

        content.addView(section("Current feature status"))
        content.addView(TextView(this).apply {
            text = "Working in source: offline basic typing, local suggestions and basic autocorrect, personal dictionary, emoji search, searchable/pinnable clipboard history with expiry, adjustable keyboard/key dimensions, one-handed left/center/right alignment, cursor controls, themes, encrypted provider key storage and AI Writing Studio actions. Still in development: bundled offline English/Kashmiri translation, downloadable language packs, standards-compliant multilingual layouts, advanced swipe prediction, voice typing and floating keyboard."
            textSize = 14f; setTextColor(0xFF687080.toInt()); setPadding(0, dp(4), 0, dp(14))
        })
        setContentView(ScrollView(this).apply { addView(content) })
        if (intent.getStringExtra("open_section") == "ai") showAiWritingStudio()
    }

    private fun sizeSeek(key: String, min: Int, max: Int, fallback: Int): SeekBar = SeekBar(this).apply {
        this.max = max - min
        progress = (prefs.getInt(key, fallback) - min).coerceIn(0, this.max)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) prefs.edit().putInt(key, p + min).apply() }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    private fun showAiWritingStudio() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(4)) }
        val actions = listOf("Fix grammar", "Rewrite naturally", "Make concise", "Professional tone", "Friendly tone", "Smart reply", "Summarize", "Translate to Hinglish", "Custom prompt")
        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, actions)
        }
        val prompt = EditText(this).apply {
            hint = "Custom instruction (used for Custom prompt)"
            minLines = 2; gravity = Gravity.TOP
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val source = EditText(this).apply {
            hint = "Paste or type text here"
            minLines = 4; maxLines = 8; gravity = Gravity.TOP
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setText(intent.getStringExtra("selected_text").orEmpty())
        }
        val output = EditText(this).apply {
            hint = "AI result will appear here"
            minLines = 4; maxLines = 8; gravity = Gravity.TOP
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val status = TextView(this).apply { text = "Online AI requires enabled consent and a saved API key."; textSize = 12f }
        panel.addView(TextView(this).apply { text = "Action" }); panel.addView(mode)
        panel.addView(prompt); panel.addView(TextView(this).apply { text = "Input text" }); panel.addView(source)
        panel.addView(TextView(this).apply { text = "Result" }); panel.addView(output); panel.addView(status)
        panel.addView(Button(this).apply {
            text = "Copy result"
            isAllCaps = false
            setOnClickListener {
                val value = output.text.toString()
                if (value.isNotBlank()) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("NEXA AI result", value))
                    Toast.makeText(this@MainActivity, "AI result copied", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this@MainActivity, "Generate a result first", Toast.LENGTH_SHORT).show()
            }
        })
        panel.addView(Button(this).apply {
            text = "Insert into previous app"
            isAllCaps = false
            setOnClickListener {
                val value = output.text.toString()
                val targetPackage = intent.getStringExtra("return_package").orEmpty()
                if (value.isBlank()) {
                    Toast.makeText(this@MainActivity, "Generate a result first", Toast.LENGTH_SHORT).show()
                } else if (targetPackage.isBlank()) {
                    Toast.makeText(this@MainActivity, "No previous text field is available. Use Copy Result instead.", Toast.LENGTH_LONG).show()
                } else {
                    getSharedPreferences("nexa_ai_return", Context.MODE_PRIVATE).edit()
                        .putString("text", value)
                        .putString("package", targetPackage)
                        .putLong("created_at", System.currentTimeMillis())
                        .apply()
                    Toast.makeText(this@MainActivity, "Returning result to the original app…", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        })
        val scroll = ScrollView(this).apply { addView(panel) }
        val dialog = android.app.AlertDialog.Builder(this).setTitle("NEXA AI Writing Studio")
            .setView(scroll).setNegativeButton("Close", null)
            .setNeutralButton("Copy & return", null).setPositiveButton("Generate", null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val value = output.text.toString()
                if (value.isNotBlank()) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("NEXA AI result", value))
                    Toast.makeText(this, "Result copied. Return to the previous app and paste it.", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = source.text.toString().trim()
                if (text.isBlank()) { status.text = "Enter some text first."; return@setOnClickListener }
                if (!prefs.getBoolean("online_translation_consent", false)) {
                    status.text = "Online AI consent is off. Enable it in Translation & AI settings."
                    return@setOnClickListener
                }
                val instruction = when (mode.selectedItemPosition) {
                    0 -> "Correct grammar and spelling while preserving meaning and tone"
                    1 -> "Rewrite naturally and clearly while preserving meaning"
                    2 -> "Make the text concise without losing important information"
                    3 -> "Rewrite in a professional, respectful tone"
                    4 -> "Rewrite in a warm, friendly, conversational tone"
                    5 -> "Write a relevant, concise smart reply to this message"
                    6 -> "Summarize the text into its key points"
                    7 -> "Translate into natural everyday Indian Hinglish in Roman script only"
                    else -> prompt.text.toString().trim().ifBlank { "Improve this text while preserving its meaning" }
                }
                status.text = "Generating…"
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).isEnabled = false
                Thread {
                    val result: TranslationClient.Result = com.nexa.keyboard.write(this@MainActivity, instruction, text)
                    Handler(Looper.getMainLooper()).post {
                        if (isFinishing || isDestroyed) return@post
                        output.setText(result.text ?: "")
                        status.text = result.error ?: "Done. Review the result before using it."
                        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).isEnabled = true
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun showAiSetupDialog() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(4)) }
        val providerOptions = listOf("Gemini (Google AI)", "OpenAI (GPT)", "OpenRouter", "Groq", "Custom OpenAI-compatible", "Grok (xAI)")
        val savedProvider = prefs.getString("ai_provider", "Gemini") ?: "Gemini"
        val initialProvider = when(savedProvider) { "OpenAI" -> 1; "OpenRouter" -> 2; "Groq" -> 3; "Custom OpenAI-compatible" -> 4; "Grok" -> 5; else -> 0 }
        val provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, providerOptions)
            setSelection(initialProvider)
        }
        val key = EditText(this).apply {
            hint = "Paste API key"; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val reveal = Switch(this).apply {
            text = "Show API key"
            setOnCheckedChangeListener { _, show ->
                key.inputType = android.text.InputType.TYPE_CLASS_TEXT or if (show) android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                key.setSelection(key.text.length)
            }
        }
        val endpoint = EditText(this).apply {
            hint = "HTTPS API endpoint"
            setSingleLine(true)
            setText(prefs.getString("ai_endpoint", "").orEmpty())
            textSize = 13f
        }
        val model = Spinner(this)
        val modelNames = mutableListOf<String>()
        fun refreshModelSpinner(preferred: String? = null) {
            val adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, modelNames.toList())
            model.adapter = adapter
            val wanted = preferred ?: prefs.getString("ai_model", null)
            val index = modelNames.indexOf(wanted)
            if (index >= 0) model.setSelection(index)
        }
        val savedModel = prefs.getString("ai_model", "").orEmpty()
        if (savedModel.isNotBlank()) modelNames.add(savedModel)
        refreshModelSpinner(savedModel)
        val status = TextView(this).apply {
            text = if (SecretStore.read(this@MainActivity).isNullOrBlank()) "Paste your provider API key, then load the models available to that key." else "Load models to refresh the list available to your saved API key."
            textSize = 12f; setTextColor(0xFF687080.toInt())
        }
        fun selectedProvider(): String = when (provider.selectedItemPosition) {
            1 -> "OpenAI"; 2 -> "OpenRouter"; 3 -> "Groq"; 4 -> "Custom OpenAI-compatible"; 5 -> "Grok"; else -> "Gemini"
        }
        fun defaultEndpointFor(providerName: String): String = when (providerName) {
            "Gemini" -> "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
            "OpenAI" -> "https://api.openai.com/v1/chat/completions"
            "OpenRouter" -> "https://openrouter.ai/api/v1/chat/completions"
            "Groq" -> "https://api.groq.com/openai/v1/chat/completions"
            "Grok" -> "https://api.x.ai/v1/chat/completions"
            else -> ""
        }
        val test = Button(this).apply {
            text = "Test API Key"; isAllCaps = false
            setOnClickListener {
                val providerName = selectedProvider()
                val apiKey = key.text.toString().trim().ifBlank { AiConfigStore.read(this@MainActivity).apiKey }
                val endpointValue = AiConfigStore.normalizeEndpoint(endpoint.text.toString().ifBlank { defaultEndpointFor(providerName) })
                val modelValue = model.selectedItem?.toString().orEmpty().ifBlank {
                    when (providerName) { "Gemini" -> "gemini-2.0-flash"; "Groq" -> "llama-3.3-70b-versatile"; "OpenRouter" -> "openai/gpt-4o-mini"; "Grok" -> "grok-2-latest"; else -> "gpt-4o-mini" }
                }
                isEnabled = false
                status.text = "Testing API key…"
                Thread {
                    val result = testProvider(this@MainActivity, providerName, modelValue, endpointValue, apiKey)
                    Handler(Looper.getMainLooper()).post {
                        status.text = result.error ?: "✓ API key valid • $providerName / $modelValue"
                        status.setTextColor(if (result.error == null) 0xFF168447.toInt() else 0xFFCF3434.toInt())
                        AiConfigStore.setLastVerifiedStatus(this@MainActivity, result.error ?: "valid")
                        isEnabled = true
                    }
                }.start()
            }
        }
        val load = Button(this).apply {
            text = "Load available models"; isAllCaps = false
            setOnClickListener {
                val providerName = selectedProvider()
                val apiKey = key.text.toString().trim().ifBlank { SecretStore.read(this@MainActivity).orEmpty() }
                isEnabled = false; status.text = "Loading models from $providerName…"
                Thread {
                    val result = fetchAvailableModels(providerName, apiKey, endpoint.text.toString().ifBlank { defaultEndpointFor(providerName) })
                    Handler(Looper.getMainLooper()).post {
                        if (result.error == null) {
                            val previous = model.selectedItem?.toString() ?: savedModel
                            modelNames.clear()
                            modelNames.addAll(result.text.orEmpty().lines().filter { it.isNotBlank() })
                            refreshModelSpinner(previous)
                            status.text = "Loaded ${modelNames.size} models available to this API key."
                        } else status.text = result.error
                        isEnabled = true
                    }
                }.start()
            }
        }
        panel.addView(TextView(this).apply { text = "Provider" }); panel.addView(provider)
        panel.addView(key); panel.addView(reveal)
        panel.addView(fieldLabel("Provider endpoint")); panel.addView(endpoint)
        panel.addView(test)
        panel.addView(fieldLabel("Available model")); panel.addView(model)
        panel.addView(load); panel.addView(status)
        android.app.AlertDialog.Builder(this).setTitle("NEXA AI setup").setView(panel)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Clear key") { _, _ ->
                AiConfigStore.clearKey(this)
                Toast.makeText(this, "API key cleared from this device", Toast.LENGTH_LONG).show()
            }
            .setPositiveButton("Save securely") { _, _ ->
                val providerName = when(provider.selectedItemPosition) { 1 -> "OpenAI"; 2 -> "Grok"; else -> "Gemini" }
                val selectedModel = model.selectedItem?.toString().orEmpty()
                if (selectedModel.isBlank()) {
                    Toast.makeText(this, "Load and select an available model first", Toast.LENGTH_LONG).show()
                } else {
                    val defaultEndpoint = when(providerName) {
                        "Gemini" -> "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
                        "OpenAI" -> "https://api.openai.com/v1/chat/completions"
                        "OpenRouter" -> "https://openrouter.ai/api/v1/chat/completions"
                        "Groq" -> "https://api.groq.com/openai/v1/chat/completions"
                        "Grok" -> "https://api.x.ai/v1/chat/completions"
                        else -> ""
                    }
                    val endpointValue = endpoint.text.toString().trim().ifBlank { defaultEndpoint }
                    AiConfigStore.save(this, providerName, key.text.toString(), endpointValue, selectedModel)
                    Toast.makeText(this, "Provider and model saved; API key stored encrypted", Toast.LENGTH_LONG).show()
                }
            }.show()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9021 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                prefs.edit().putString("keyboard_theme_image_uri", uri.toString())
                    .putString("keyboard_theme", "Gallery").apply()
                Toast.makeText(this, "Gallery theme saved. Reopen NEXA Keyboard to apply it.", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not save gallery image permission.", Toast.LENGTH_LONG).show()
            }
        }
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
