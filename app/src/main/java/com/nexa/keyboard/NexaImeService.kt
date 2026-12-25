package com.nexa.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

class NexaImeService : InputMethodService() {
    private var currentHeight = 290
    private var shifted = false
    private var symbols = false
    private var privateField = false
    private var emojiMode = false
    private var emojiCategory = "Smileys"
    private var emojiQuery = ""
    private var clipboardMode = false
    private var dragStartY = 0f
    private var dragStartHeight = 0
    private val suggestionViews = mutableListOf<TextView>()
    private var spaceDownX = 0f
    private var spaceDownY = 0f
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    private val clipboardManager by lazy { getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private val density get() = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).roundToInt()
    private val theme get() = prefs.getString("keyboard_theme", "Light") ?: "Light"
    private val darkTheme get() = theme == "Dark" || theme == "AMOLED"
    private val keyHeight get() = prefs.getInt("key_height", 38).coerceIn(28, 54)
    private val keyTextScale get() = prefs.getInt("key_text_scale", 100).coerceIn(75, 140) / 100f
    private val keyGap get() = prefs.getInt("key_gap", 1).coerceIn(0, 5)

    override fun onCreate() {
        super.onCreate()
        currentHeight = prefs.getInt("keyboard_height", 290)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        privateField = prefs.getBoolean("incognito_mode", false) || (inputClass == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
             variation == InputType.TYPE_TEXT_VARIATION_URI)) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
             variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) ||
            ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        shifted = (inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0
        emojiMode = false
        clipboardMode = false
        symbols = false
        clipboardManager.addPrimaryClipChangedListener(clipboardListener)
        captureClipboard()
        // Insert an AI result only back into the same app that launched Writing Studio.
        val returned = getSharedPreferences("nexa_ai_return", MODE_PRIVATE)
        val returnText = returned.getString("text", null)
        val returnPackage = returned.getString("package", null)
        val returnTime = returned.getLong("created_at", 0L)
        val expectedPackage = info?.packageName
        if (!privateField && !returnText.isNullOrBlank() &&
            returnPackage == expectedPackage &&
            System.currentTimeMillis() - returnTime in 0..120_000L) {
            returned.edit().clear().apply()
            currentInputConnection?.commitText(returnText, 1)
            Toast.makeText(this, "AI result inserted", Toast.LENGTH_SHORT).show()
        } else if (returnText != null &&
            (privateField || System.currentTimeMillis() - returnTime > 120_000L || returnPackage != expectedPackage)) {
            returned.edit().clear().apply()
        }
        currentHeight = prefs.getInt("keyboard_height", 290)
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        super.onFinishInputView(finishingInput)
    }

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        main.post { updateSuggestions() }
    }

    private fun buildKeyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(5))
            setBackgroundColor(when (theme) { "AMOLED" -> Color.BLACK; "Dark" -> Color.rgb(28, 31, 39); "Ocean" -> Color.rgb(205, 225, 235); "iOS" -> Color.rgb(218, 222, 232); else -> Color.rgb(218, 222, 230) })
            val width = (resources.displayMetrics.widthPixels * (prefs.getInt("keyboard_width_percent", 100).coerceIn(70, 100) / 100f)).toInt()
            val alignment = when (prefs.getString("one_handed_mode", "Center")) { "Left" -> Gravity.LEFT or Gravity.CENTER_VERTICAL; "Right" -> Gravity.RIGHT or Gravity.CENTER_VERTICAL; else -> Gravity.CENTER }
            layoutParams = FrameLayout.LayoutParams(width, dp(currentHeight), alignment)
        }
        val handle = TextView(this).apply {
            text = "━  Resize"; gravity = Gravity.CENTER; textSize = 11f
            contentDescription = "Drag up or down to resize keyboard"
            setTextColor(if (darkTheme) Color.rgb(195, 201, 214) else Color.rgb(90, 99, 114))
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { dragStartY = event.rawY; dragStartHeight = currentHeight; true }
                    MotionEvent.ACTION_MOVE -> {
                        val delta = ((dragStartY - event.rawY) / density).roundToInt()
                        currentHeight = (dragStartHeight + delta).coerceIn(180, 420)
                        prefs.edit().putInt("keyboard_height", currentHeight).apply()
                        root.layoutParams = root.layoutParams.apply { height = dp(currentHeight) }
                        true
                    }
                    else -> true
                }
            }
        }
        root.addView(handle, LinearLayout.LayoutParams(-1, dp(18)))
        val toolbar = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        listOf("☺", "▤", "⇄", "AI", "⚙").forEach { label ->
            toolbar.addView(key(label, 15f, false) {
                when (label) {
                    "☺" -> { emojiMode = !emojiMode; symbols = false; refreshKeyboard() }
                    "▤" -> { clipboardMode = !clipboardMode; emojiMode = false; refreshKeyboard() }
                    "⇄" -> translateSelection()
                    "AI" -> showAiInfo()
                    "⚙" -> openSettings()
                }
            }, LinearLayout.LayoutParams(0, dp(prefs.getInt("toolbar_height", 32).coerceIn(24, 48)), 1f).apply { setMargins(dp(keyGap), 0, dp(keyGap), 0) })
        }
        root.addView(toolbar)
        if (emojiMode) { addEmojiPanel(root); return root }
        if (clipboardMode) { addClipboardPanel(root); return root }

        root.addView(TextView(this).apply {
            text = if (prefs.getBoolean("incognito_mode", false)) "Incognito mode • history and learning off" else if (privateField) "Private field • learning disabled" else "NEXA • " + (prefs.getString("typing_layout", "English QWERTY") ?: "English QWERTY")
            textSize = 11f; gravity = Gravity.CENTER; setTextColor(if (darkTheme) Color.rgb(195, 201, 214) else Color.rgb(90, 99, 114))
        }, LinearLayout.LayoutParams(-1, dp(21)))
        addSuggestionRow(root)

        val inputClass = currentInputEditorInfo?.inputType?.and(InputType.TYPE_MASK_CLASS) ?: InputType.TYPE_CLASS_TEXT
        when {
            inputClass == InputType.TYPE_CLASS_NUMBER -> addRows(root, listOf("123", "456", "789"), true)
            inputClass == InputType.TYPE_CLASS_PHONE -> addRows(root, listOf("123", "456", "789"), true)
            else -> {
                if (symbols) addRows(root, listOf("1234567890", "@#$%&*-+()", "!\"':;/?"))
                else {
                    if (prefs.getBoolean("number_row", false)) addRows(root, listOf("1234567890"))
                    addRows(root, listOf("qwertyuiop", "asdfghjkl"))
                    addLetterRow(root, "zxcvbnm")
                }
            }
        }
        if (prefs.getBoolean("cursor_controls", true) && !privateField) addCursorRow(root)
        addBottomRow(root)
        return root
    }

    private fun addSuggestionRow(root: LinearLayout) {
        if (privateField) return
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        suggestionViews.clear()
        repeat(3) { index ->
            val item = key("", 13f, true) {
                val word = suggestionViews.getOrNull(index)?.text?.toString().orEmpty()
                if (word.isNotBlank()) {
                    val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                    val prefix = Regex("[A-Za-z']+$").find(before)?.value
                    if (prefix != null) currentInputConnection?.deleteSurroundingText(prefix.length, 0)
                    commit("$word ")
                }
            }
            suggestionViews.add(item)
            row.addView(item, LinearLayout.LayoutParams(0, dp(29), 1f).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        }
        root.addView(row)
        updateSuggestions()
    }

    private fun addRows(root: LinearLayout, rows: List<String>, numeric: Boolean = false) {
        rows.forEach { chars ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            chars.forEach { char ->
                val mapped = mapLetter(char)
                val value = if (!numeric && shifted && mapped.length == 1) mapped.uppercase() else mapped
                row.addView(key(value, if (numeric) 20f else 17f) {
                    commit(value)
                    if (shifted && char.isLetter()) { shifted = false; refreshKeyboard() }
                }, LinearLayout.LayoutParams(0, dp(keyHeight), 1f).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
            }
            root.addView(row)
        }
    }

    private fun addLetterRow(root: LinearLayout, letters: String) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        row.addView(key("⇧", 17f, true) { shifted = !shifted; refreshKeyboard() },
            LinearLayout.LayoutParams(dp(43), dp(keyHeight)).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        letters.forEach { char ->
            val mapped = mapLetter(char)
            val value = if (shifted && mapped.length == 1) mapped.uppercase() else mapped
            row.addView(key(value, 18f) {
                commit(value)
                if (shifted) { shifted = false; refreshKeyboard() }
            }, LinearLayout.LayoutParams(0, dp(keyHeight), 1f).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        }
        row.addView(key("⌫", 18f, true) { deleteOne() },
            LinearLayout.LayoutParams(dp(43), dp(keyHeight)).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        root.addView(row)
    }

    private fun addCursorRow(root: LinearLayout) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        fun moveCursor(delta: Int, select: Boolean) {
            val connection = currentInputConnection ?: return
            val extracted = connection.getExtractedText(ExtractedTextRequest(), 0) ?: return
            val current = extracted.startOffset + extracted.selectionEnd
            val lower = extracted.startOffset
            val upper = extracted.startOffset + extracted.text.length
            val target = (current + delta).coerceIn(lower, upper)
            connection.setSelection(if (select) current else target, target)
        }
        row.addView(key("◀", 16f, true) { moveCursor(-1, false) },
            LinearLayout.LayoutParams(0, dp(27), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
        row.addView(key("Select ◀", 10f) { moveCursor(-1, true) },
            LinearLayout.LayoutParams(0, dp(27), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
        row.addView(key("Select ▶", 10f) { moveCursor(1, true) },
            LinearLayout.LayoutParams(0, dp(27), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
        row.addView(key("▶", 16f, true) { moveCursor(1, false) },
            LinearLayout.LayoutParams(0, dp(27), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
        root.addView(row)
    }

    private fun addBottomRow(root: LinearLayout) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        row.addView(key(if (symbols) "ABC" else "?123", 13f, true) {
            symbols = !symbols; emojiMode = false; refreshKeyboard()
        }, LinearLayout.LayoutParams(dp(56), dp(keyHeight + 4)).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        row.addView(key(",", 18f) { commit(",") },
            LinearLayout.LayoutParams(dp(38), dp(keyHeight + 4)).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        val space = key("Space", 12f) {}
        space.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { spaceDownX = event.x; spaceDownY = event.y; true }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.x - spaceDownX) > dp(35) || abs(event.y - spaceDownY) > dp(30))
                        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
                    else {
                        val before = currentInputConnection?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                        if (prefs.getBoolean("double_space_period", true) && before.length == 2 && before[1] == ' ' && !before[0].isWhitespace()) {
                            currentInputConnection?.deleteSurroundingText(1, 0)
                            commit(". ")
                            shifted = true
                            refreshKeyboard()
                        } else commit(" ")
                    }
                    v.performClick(); true
                }
                else -> true
            }
        }
        row.addView(space, LinearLayout.LayoutParams(0, dp(keyHeight + 4), 1f).apply { setMargins(dp(keyGap), dp(1), dp(keyGap), dp(1)) })
        row.addView(key(".", 18f) { commit(".") },
            LinearLayout.LayoutParams(dp(38), dp(45)).apply { setMargins(dp(1), dp(2), dp(1), dp(2)) })
        row.addView(key(actionLabel(), 15f, true) { performEnter() },
            LinearLayout.LayoutParams(dp(56), dp(45)).apply { setMargins(dp(1), dp(2), dp(1), dp(2)) })
        root.addView(row)
    }

    private fun actionLabel(): String = when (currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)) {
        EditorInfo.IME_ACTION_GO -> "Go"
        EditorInfo.IME_ACTION_SEARCH -> "⌕"
        EditorInfo.IME_ACTION_SEND -> "➤"
        EditorInfo.IME_ACTION_NEXT -> "Next"
        EditorInfo.IME_ACTION_DONE -> "Done"
        else -> "↵"
    }

    private fun addEmojiPanel(root: LinearLayout) {
        val groups = linkedMapOf(
            "Smileys" to listOf("😀","😃","😄","😁","😆","😅","😂","🤣","🥹","😊","😇","🙂","🙃","😉","😍","🥰","😘","😗","😙","😚","😋","😛","😜","🤪","😎","🥳","😭","😢","😡","🤔","🫡","🤗","🤫","😴","🤒","🤧"),
            "People" to listOf("👋","🤚","🖐️","✋","🖖","👌","🤌","🤏","✌️","🤞","🫰","🤟","🤘","🤙","👈","👉","👆","👇","☝️","👍","👎","✊","👊","👏","🙌","👐","🤲","🙏","💪","🫶","🧑","👶"),
            "Animals" to listOf("🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🙈","🐔","🐧","🐦","🦋","🐢","🐍","🐬","🐳","🦄","🐝","🦖","🐙"),
            "Food" to listOf("🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍒","🍑","🥭","🍍","🥥","🥑","🍕","🍔","🍟","🌭","🍿","🍩","🍪","🎂","🍫","☕","🧋"),
            "Travel" to listOf("🚗","🚕","🚌","🚎","🏎️","🚓","🚑","🚒","🚲","🛵","✈️","🚀","🚁","🚢","⛵","🚆","🚉","🏠","🏡","🏖️","⛰️","🌋","🌍","🌙","⭐","☀️"),
            "Symbols" to listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","💕","💞","💓","💗","💖","💘","💝","💟","🔥","✨","💯","💢","💤","🎉","🎊","✅","❌","⚡")
        )
        val search = EditText(this).apply {
            hint = "Search emoji"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            setText(emojiQuery)
            setBackgroundColor(if (darkTheme) Color.rgb(55, 60, 72) else Color.WHITE)
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(38)).apply { setMargins(dp(3), dp(2), dp(3), dp(3)) })
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        groups.keys.forEach { category ->
            tabs.addView(key(category.take(3), 11f, category == emojiCategory) {
                emojiCategory = category
                renderEmojiGrid(root, groups[category].orEmpty(), search.text.toString())
                for (i in 0 until tabs.childCount) tabs.getChildAt(i).alpha = if (groups.keys.elementAt(i) == category) 1f else 0.65f
            }, LinearLayout.LayoutParams(0, dp(30), 1f).apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        root.addView(tabs)
        val recent = prefs.getString("recent_emojis", "").orEmpty().split("¦").filter { it.isNotBlank() }.take(8)
        if (recent.isNotEmpty() && emojiQuery.isBlank()) {
            val recentRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            recent.forEach { emoji ->
                recentRow.addView(key(emoji, 21f) { rememberEmoji(emoji); commit(emoji); emojiMode = false; refreshKeyboard() },
                    LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) })
            }
            root.addView(recentRow)
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "emoji_grid" }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        renderEmojiGrid(root, groups[emojiCategory].orEmpty(), emojiQuery)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                emojiQuery = s?.toString().orEmpty()
                val source = if (emojiQuery.isBlank()) groups[emojiCategory].orEmpty() else groups.values.flatten().distinct()
                renderEmojiGrid(root, source, emojiQuery)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        root.addView(key("ABC  •  Back to keyboard", 13f, true) { emojiMode = false; emojiQuery = ""; refreshKeyboard() },
            LinearLayout.LayoutParams(-1, dp(36)))
    }

    private fun rememberEmoji(emoji: String) {
        val old = prefs.getString("recent_emojis", "").orEmpty().split("¦").filter { it.isNotBlank() }
        val updated = (listOf(emoji) + old.filterNot { it == emoji }).take(8)
        prefs.edit().putString("recent_emojis", updated.joinToString("¦")).apply()
    }

    private fun renderEmojiGrid(root: LinearLayout, source: List<String>, query: String) {
        val grid = root.findViewWithTag<LinearLayout>("emoji_grid") ?: return
        grid.removeAllViews()
        val emojiNames = mapOf(
            "😀" to "grinning happy smile", "😂" to "laugh tears funny", "🥹" to "touched emotional", "😍" to "love heart eyes",
            "🥰" to "love hearts", "😭" to "cry sad tears", "😎" to "cool sunglasses", "🤔" to "think thinking",
            "🙏" to "pray thanks please", "👍" to "like good yes", "👎" to "dislike no", "👏" to "clap applause",
            "🔥" to "fire hot", "✨" to "sparkle shine", "🎉" to "party celebration", "❤️" to "red heart love",
            "🐶" to "dog puppy", "🐱" to "cat kitten", "🦊" to "fox", "🐼" to "panda",
            "🍕" to "pizza food", "🍔" to "burger food", "☕" to "coffee", "✈️" to "airplane travel",
            "🚗" to "car vehicle", "🌙" to "moon night", "⭐" to "star", "☀️" to "sun sunny"
        )
        val q = query.trim().lowercase()
        val matches = if (q.isBlank()) source else source.filter { it.contains(q) || emojiNames[it]?.contains(q) == true }
        if (matches.isEmpty()) {
            grid.addView(TextView(this).apply { text = "No matching emoji"; gravity = Gravity.CENTER; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) },
                LinearLayout.LayoutParams(-1, dp(48)))
            return
        }
        matches.chunked(8).take(5).forEach { group ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            group.forEach { emoji ->
                row.addView(key(emoji, 22f) { rememberEmoji(emoji); commit(emoji); emojiMode = false; refreshKeyboard() },
                    LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) })
            }
            grid.addView(row)
        }
    }

    private fun key(label: String, size: Float, special: Boolean = false, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = size * keyTextScale; gravity = Gravity.CENTER; setTextColor(if (darkTheme) Color.rgb(242, 244, 248) else Color.rgb(32, 37, 48))
        typeface = if (special) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        contentDescription = when (label) {
            "⌫" -> "Backspace"; "⇧" -> "Shift"; "?123" -> "Symbols"; "↵" -> "Enter"; else -> label
        }
        background = GradientDrawable().apply {
            setColor(when (theme) { "AMOLED" -> if (special) Color.rgb(35, 35, 35) else Color.BLACK; "Dark" -> if (special) Color.rgb(63, 69, 82) else Color.rgb(43, 47, 58); "Ocean" -> if (special) Color.rgb(150, 185, 202) else Color.rgb(239, 248, 252); "iOS" -> if (special) Color.rgb(183, 194, 211) else Color.rgb(250, 251, 255); else -> if (special) Color.rgb(190, 199, 213) else Color.rgb(250, 251, 253) })
            cornerRadius = dp(7).toFloat()
        }
        isHapticFeedbackEnabled = true
        setOnClickListener {
            if (prefs.getBoolean("key_haptics", true)) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            if (prefs.getBoolean("key_sounds", false)) playSoundEffect(android.view.SoundEffectConstants.CLICK)
            action()
        }
    }

    private fun mapLetter(letter: Char): String {
        val index = "abcdefghijklmnopqrstuvwxyz".indexOf(letter.lowercaseChar())
        if (index < 0) return letter.toString()
        val layout = prefs.getString("typing_layout", "English QWERTY") ?: "English QWERTY"
        val maps = mapOf(
            "Hindi Devanagari" to "अ ब च द ए फ ग ह इ ज क ल म न ओ प क़ र स त उ व व क्ष य ज",
            "Kashmiri Devanagari" to "अ ब च द ए फ ग ह इ ज क ल म न ओ प क़ र स त उ व व क्ष य ज",
            "Punjabi Gurmukhi" to "ਅ ਬ ਚ ਦ ਏ ਫ ਗ ਹ ਇ ਜ ਕ ਲ ਮ ਨ ਓ ਪ ਕ਼ ਰ ਸ ਤ ਉ ਵ ਵ ਖ਼ ਯ ਜ",
            "Urdu Arabic" to "ا ب چ د ے ف گ ھ ی ج ک ل م ن و پ ق ر س ت و و خ ی ز ژ",
            "Kashmiri Arabic" to "ا ب چ د ے ف گ ہ ی ج ک ل م ن و پ ق ر س ت و و ژ ی ز ۆ"
        )
        val glyphs = maps[layout]?.split(" ") ?: return letter.toString()
        return glyphs.getOrNull(index) ?: letter.toString()
    }

    private fun refreshKeyboard() { setInputView(buildKeyboard()) }
    private fun updateSuggestions() {
        if (privateField || suggestionViews.isEmpty()) return
        val before = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString().orEmpty()
        val prefix = Regex("[A-Za-z']+$").find(before)?.value.orEmpty()
        val remainder = if (prefix.isNotEmpty()) before.dropLast(prefix.length) else before
        val previousMatches = Regex("[A-Za-z']+").findAll(remainder).map { it.value }.toList()
        val previous = previousMatches.lastOrNull().orEmpty()
        val previousTwo = previousMatches.takeLast(2)
        val words = LocalLearning.suggestions(this, prefix, previous, 3, previousTwo)
        suggestionViews.forEachIndexed { i, view ->
            view.text = words.getOrNull(i) ?: ""
            view.visibility = if (view.text.isNullOrBlank()) View.INVISIBLE else View.VISIBLE
        }
    }
    private fun openSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("open_section", "languages"))
    }
    private fun commit(value: String) {
        if (!privateField && value == " " && prefs.getBoolean("offline_autocorrect", true)) {
            val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            val lastWord = Regex("[A-Za-z']+$").find(before)?.value
            val correction = lastWord?.let { LocalLearning.correctWord(it) }
            if (correction != null && correction != lastWord) {
                currentInputConnection?.deleteSurroundingText(lastWord.length, 0)
                currentInputConnection?.commitText(correction, 1)
            }
        }
        if (!privateField && value.any { it.isWhitespace() || it in ".,!?;:" }) {
            val before = currentInputConnection?.getTextBeforeCursor(120, 0)?.toString().orEmpty()
            val words = Regex("[A-Za-z']+").findAll(before).map { it.value }.toList()
            val word = words.lastOrNull()
            val previous = words.getOrNull(words.lastIndex - 1)
            val contextPair = words.takeLast(3).let { recent ->
                if (recent.size == 3) recent.take(2) else emptyList()
            }
            if (word != null) {
                LocalLearning.record(this, word, currentInputEditorInfo)
                if (previous != null) LocalLearning.recordNextWord(this, previous, word, currentInputEditorInfo)
                if (contextPair.size == 2) LocalLearning.recordNextPair(this, contextPair, word, currentInputEditorInfo)
            }
        }
        currentInputConnection?.commitText(value, 1)
        main.post { updateSuggestions() }
    }
    private fun deleteOne() {
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) connection.commitText("", 1) else connection.deleteSurroundingText(1, 0)
    }

    private fun pasteClipboard() {
        val clipboard = clipboardManager
        val clip = clipboard.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val text = clip.getItemAt(0).coerceToText(this)
            if (text != null) currentInputConnection?.commitText(text, 1)
        } else Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
    }

    private fun captureClipboard() {
        if (privateField || !isInputViewShown) return
        val clip = clipboardManager.primaryClip ?: return
        if (clip.itemCount == 0) return
        val value = clip.getItemAt(0).coerceToText(this)?.toString()?.trim().orEmpty()
        if (value.isNotBlank()) ClipboardHistory.add(this, value)
    }

    private fun addClipboardPanel(root: LinearLayout) {
        root.addView(TextView(this).apply {
            text = "Clipboard history • saved on this device"
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(Color.rgb(75, 84, 99))
        }, LinearLayout.LayoutParams(-1, dp(26)))
        val search = EditText(this).apply {
            hint = "Search clipboard history"
            textSize = 13f
            setSingleLine(true)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setBackgroundColor(if (darkTheme) Color.rgb(55, 60, 72) else Color.WHITE)
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(38)).apply {
            setMargins(dp(3), dp(2), dp(3), dp(3))
        })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        fun render(query: String) {
            list.removeAllViews()
            val entries = ClipboardHistory.all(this).filter { it.text.contains(query.trim(), ignoreCase = true) }
            if (entries.isEmpty()) {
                list.addView(TextView(this).apply {
                    text = if (query.isBlank()) "No clipboard items yet. Copy text while NEXA is open." else "No matching clipboard items"
                    gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.DKGRAY)
                }, LinearLayout.LayoutParams(-1, dp(54)))
                return
            }
            entries.take(6).forEach { entry ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                val preview = if (entry.text.length > 36) entry.text.take(36) + "…" else entry.text
                row.addView(key(preview, 11f) {
                    currentInputConnection?.commitText(entry.text, 1)
                    clipboardMode = false
                    refreshKeyboard()
                }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) })
                row.addView(key(if (entry.pinned) "★" else "☆", 16f, true) {
                    ClipboardHistory.togglePinned(this, entry.text)
                    render(search.text.toString())
                }, LinearLayout.LayoutParams(dp(42), dp(34)).apply { setMargins(dp(1), dp(1), dp(2), dp(1)) })
                list.addView(row)
            }
            list.addView(TextView(this).apply {
                text = "Unpinned items expire after 7 days • ★ pinned items stay until cleared"
                textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.GRAY)
            }, LinearLayout.LayoutParams(-1, dp(22)))
        }
        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        root.addView(key("Clear history", 12f, true) {
            ClipboardHistory.clear(this)
            render(search.text.toString())
        }, LinearLayout.LayoutParams(-1, dp(30)))
        root.addView(key("ABC • Back to keyboard", 12f, true) {
            clipboardMode = false
            refreshKeyboard()
        }, LinearLayout.LayoutParams(-1, dp(30)))
    }

    private fun translateSelection() {
        if (privateField) {
            Toast.makeText(this, "Translation is disabled in private fields.", Toast.LENGTH_SHORT).show()
            return
        }
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)?.toString()?.trim().orEmpty()
        if (selected.isBlank()) {
            Toast.makeText(this, "Select the English or Kashmiri text first, then tap Translate.", Toast.LENGTH_LONG).show()
            return
        }
        val sourceLanguage = prefs.getString("translation_source_language", "English") ?: "English"
        Toast.makeText(this, "Translating selected text…", Toast.LENGTH_SHORT).show()
        worker.execute {
            val result = TranslationClient.translate(this, selected, sourceLanguage, LocalLearning.topWords(this, 30))
            main.post {
                if (!isInputViewShown) return@post
                if (result.text != null) {
                    connection.commitText(result.text, 1)
                    Toast.makeText(this, "Hinglish translation inserted", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, result.error ?: "Translation failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun performEnter() {
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            currentInputConnection?.performEditorAction(action)
        else commit("\n")
    }
    private fun showAiInfo() {
        if (privateField) {
            Toast.makeText(this, "AI Writing Studio is disabled in private fields.", Toast.LENGTH_SHORT).show()
            return
        }
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty().take(12000)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("open_section", "ai")
                .putExtra("selected_text", selected)
                .putExtra("return_package", currentInputEditorInfo?.packageName.orEmpty())
        )
    }

    override fun onDestroy() {
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        worker.shutdown()
        super.onDestroy()
    }
}
