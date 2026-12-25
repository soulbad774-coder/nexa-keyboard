package com.nexa.keyboard

import android.inputmethodservice.InputMethodService
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

class NexaImeService : InputMethodService() {
    private var keyboardRoot: LinearLayout? = null
    private var currentHeight = 270
    private var dragStartY = 0f
    private var dragStartHeight = 0
    private val prefs by lazy { getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate() {
        super.onCreate()
        currentHeight = prefs.getInt("keyboard_height", 270)
    }

    override fun onCreateInputView(): View {
        currentHeight = prefs.getInt("keyboard_height", 270)
        return buildKeyboard()
    }

    private fun buildKeyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(5))
            setBackgroundColor(Color.rgb(218, 222, 230))
            layoutParams = LinearLayout.LayoutParams(-1, dp(currentHeight))
        }
        keyboardRoot = root
        val handle = TextView(this).apply {
            text = "━━"; gravity = Gravity.CENTER; textSize = 14f
            setTextColor(Color.rgb(100, 108, 122))
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { dragStartY = event.rawY; dragStartHeight = currentHeight; true }
                    MotionEvent.ACTION_MOVE -> {
                        val delta = ((dragStartY - event.rawY) / resources.displayMetrics.density).roundToInt()
                        currentHeight = (dragStartHeight + delta).coerceIn(180, 420)
                        prefs.edit().putInt("keyboard_height", currentHeight).apply()
                        root.layoutParams = root.layoutParams.apply { height = dp(currentHeight) }
                        true
                    }
                    else -> true
                }
            }
        }
        root.addView(handle, LinearLayout.LayoutParams(-1, dp(20)))
        val toolbar = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        listOf("☺", "▤", "⇄", "AI", "⋯").forEach { label ->
            toolbar.addView(key(label, 13f) {
                when(label) {
                    "☺" -> showEmojiKeys(root)
                    "▤" -> showClipboardInfo()
                    "⇄" -> showLanguageKeys(root)
                    "AI" -> showAiInfo()
                    else -> showLanguageKeys(root)
                }
            }, LinearLayout.LayoutParams(0, dp(36), 1f))
        }
        root.addView(toolbar)
        val suggestions = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        listOf("NEXA", "Hello", "Thanks").forEach { word ->
            suggestions.addView(key(word, 13f) { commit(word) }, LinearLayout.LayoutParams(0, dp(34), 1f))
        }
        root.addView(suggestions)
        val rows = listOf("qwertyuiop", "asdfghjkl", "⇧zxcvbnm⌫")
        rows.forEachIndexed { index, chars ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            chars.forEach { ch ->
                val label = ch.toString()
                row.addView(key(label, 19f) {
                    when(label) {
                        "⌫" -> currentInputConnection?.deleteSurroundingText(1, 0)
                        "⇧" -> showCapsInfo()
                        else -> commit(label)
                    }
                }, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                    setMargins(dp(2), dp(3), dp(2), dp(3))
                })
            }
            root.addView(row)
        }
        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        bottom.addView(key("?123", 14f) { showLanguageKeys(root) }, LinearLayout.LayoutParams(dp(58), dp(46)))
        bottom.addView(key(",", 18f) { commit(",") }, LinearLayout.LayoutParams(dp(42), dp(46)))
        bottom.addView(key("English ⌄", 13f) { showLanguageKeys(root) }, LinearLayout.LayoutParams(0, dp(46), 1f))
        bottom.addView(key(".", 18f) { commit(".") }, LinearLayout.LayoutParams(dp(42), dp(46)))
        bottom.addView(key("↵", 20f) { performEnter() }, LinearLayout.LayoutParams(dp(58), dp(46)))
        root.addView(bottom)
        return root
    }

    private fun key(label: String, size: Float, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = size; gravity = Gravity.CENTER; setTextColor(Color.rgb(32, 37, 48))
        typeface = if (label == "AI") Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        background = GradientDrawable().apply {
            setColor(Color.rgb(250, 251, 253)); cornerRadius = dp(7).toFloat()
        }
        setOnClickListener { action() }
    }

    private fun commit(value: String) { currentInputConnection?.commitText(value, 1) }
    private fun performEnter() {
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) currentInputConnection?.performEditorAction(action)
        else commit("\n")
    }
    private fun showEmojiKeys(root: LinearLayout) {
        android.widget.Toast.makeText(this, "Emoji panel is planned for the next feature stage.", android.widget.Toast.LENGTH_SHORT).show()
    }
    private fun showClipboardInfo() {
        android.widget.Toast.makeText(this, "Clipboard history is not enabled in this foundation build.", android.widget.Toast.LENGTH_SHORT).show()
    }
    private fun showAiInfo() {
        android.widget.Toast.makeText(this, "AI features will be added after the offline keyboard foundation.", android.widget.Toast.LENGTH_SHORT).show()
    }
    private fun showCapsInfo() {
        android.widget.Toast.makeText(this, "Use your device's Shift key in the next typing-engine update.", android.widget.Toast.LENGTH_SHORT).show()
    }
    private fun showLanguageKeys(root: LinearLayout) {
        android.widget.Toast.makeText(this, "Language packs are being added in the next development stage.", android.widget.Toast.LENGTH_SHORT).show()
    }
}
