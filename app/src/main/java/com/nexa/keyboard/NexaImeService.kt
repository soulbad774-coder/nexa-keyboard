package com.nexa.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ClipDescription
import android.net.Uri
import android.os.Build
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.BitmapFactory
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
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
import android.text.style.ForegroundColorSpan
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class NexaImeService : InputMethodService() {
    private var currentHeight = 330
    private var lastClipboardCaptureAt = 0L
    private var shifted = false
    private var capsLock = false
    private var lastShiftTapAt = 0L
    private var backspaceSwipeStartX = 0f
    private var backspaceWordSwipe = false
    private var symbols = false
    private var privateField = false
    private var emojiMode = false
    private var emojiCategory = "Smileys"
    private var emojiSubTab = "Emoji"
    private var themeCategory = "Pink & Girly"
    private var customizerTab = "Background"
    private var themeAnimator: ValueAnimator? = null
    private var emojiQuery = ""
    private var clipboardMode = false
    private var panelMode = "keyboard"
    private enum class InputTarget { EXTERNAL_HOST, EMOJI_SEARCH, AI_PROMPT, TRANSLATE_INPUT }
    private var targetInput = InputTarget.EXTERNAL_HOST
    private var emojiSearchView: EditText? = null
    private var toolbarBreakState = true
    private var aiInputDraft = ""
    private var aiResultDraft = ""
    private var aiSourceView: EditText? = null
    private var translateSourceView: EditText? = null
    private var translateDraft = ""
    private var translateResultDraft = ""
    private var dragStartY = 0f
    private var dragStartHeight = 0
    private val suggestionViews = mutableListOf<TextView>()
    private var spaceDownX = 0f
    private var spaceDownY = 0f
    private var spaceLastRawX = 0f
    private var spaceMoved = false
    private var backspaceRepeating = false
    private var deleteRepeatCount = 0
    private val swipePath = StringBuilder()
    private val swipeKeyViews = mutableListOf<Pair<Char, View>>()
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeMoved = false
    private var swipeLastLetter = '\u0000'
    private val repeatDelete = object : Runnable { override fun run() { if (backspaceRepeating) { deleteOne(); deleteRepeatCount++; main.postDelayed(this, (48 - (deleteRepeatCount / 5) * 4).coerceAtLeast(24).toLong()) } } }
    private val renderedKeyHeight get() = 48
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val backspaceLongPress = Runnable { backspaceRepeating = true; deleteOne(); main.post(repeatDelete) }
    private val prefs by lazy { getSharedPreferences("nexa_settings", Context.MODE_PRIVATE) }
    private val clipboardManager by lazy { getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private val density get() = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).roundToInt()
    private fun maxKeyboardHeight(): Int = ((resources.displayMetrics.heightPixels / density) * 0.50f).roundToInt().coerceAtLeast(220)
    private val theme get() = prefs.getString("keyboard_theme", "Light") ?: "Light"
    private val palette get() = KeyboardThemeCatalog.palette(theme)
    private val darkTheme get() = palette.dark
    private val keyHeight get() = prefs.getInt("key_height", 38).coerceIn(28, 54)
    private val keyTextScale get() = prefs.getInt("key_text_scale", 100).coerceIn(75, 140) / 100f
    private val keyGap get() = prefs.getInt("key_gap", 1).coerceIn(0, 5)

    override fun onCreate() {
        super.onCreate()
        currentHeight = prefs.getInt("keyboard_height", 330).coerceIn(220, maxKeyboardHeight())
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        main.removeCallbacks(backspaceLongPress)
        main.removeCallbacks(repeatDelete)
        backspaceRepeating = false
        aiSourceView = null
        translateSourceView = null
        translateDraft = ""
        translateResultDraft = ""
        aiInputDraft = ""
        aiResultDraft = ""
        panelMode = "keyboard"
        toolbarBreakState = true
        targetInput = InputTarget.EXTERNAL_HOST
        emojiSearchView = null
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        main.removeCallbacks(backspaceLongPress)
        main.removeCallbacks(repeatDelete)
        backspaceRepeating = false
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
        capsLock = false
        emojiMode = false
        clipboardMode = false
        symbols = false
        panelMode = "keyboard"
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
        currentHeight = prefs.getInt("keyboard_height", 330).coerceIn(220, maxKeyboardHeight())
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        themeAnimator?.cancel()
        main.removeCallbacks(backspaceLongPress)
        main.removeCallbacks(repeatDelete)
        backspaceRepeating = false
        aiSourceView = null
        translateSourceView = null
        targetInput = InputTarget.EXTERNAL_HOST
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        super.onFinishInputView(finishingInput)
    }

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!backspaceRepeating) {
            main.removeCallbacks(backspaceLongPress)
            main.removeCallbacks(repeatDelete)
        }
        if (panelMode == "keyboard") main.post {
            val before = currentInputConnection?.getTextBeforeCursor(120, 0)?.toString().orEmpty()
            val breakState = before.isBlank() || before.endsWith("\n") || before.trimEnd().endsWith(".")
            if (breakState != toolbarBreakState) {
                toolbarBreakState = breakState
                refreshKeyboard()
            } else updateSuggestions()
        }
    }

    /**
     * Routes each pointer independently to the nearest key. This is used only on the
     * plain typing surface; tool panels keep native EditText and scrolling gestures.
     */
    private inner class NearestKeyLayout(context: Context) : LinearLayout(context) {
        private val pointerTargets = mutableMapOf<Int, View>()

        private fun nearestKey(x: Float, y: Float): View? {
            val rootPos = IntArray(2)
            getLocationOnScreen(rootPos)
            val sx = rootPos[0] + x
            val sy = rootPos[1] + y
            val candidates = mutableListOf<View>()
            fun collect(view: View) {
                if (view is TextView && view.isClickable && view.visibility == View.VISIBLE &&
                    view.alpha > 0.01f && view.width > 0 && view.height > 0) candidates.add(view)
                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) collect(view.getChildAt(i))
                }
            }
            collect(this)
            return candidates.minByOrNull { view ->
                val p = IntArray(2)
                view.getLocationOnScreen(p)
                val dx = when {
                    sx < p[0] -> p[0] - sx
                    sx > p[0] + view.width -> sx - (p[0] + view.width)
                    else -> 0f
                }
                val dy = when {
                    sy < p[1] -> p[1] - sy
                    sy > p[1] + view.height -> sy - (p[1] + view.height)
                    else -> 0f
                }
                dx * dx + dy * dy
            }
        }

        private fun sendTo(target: View, source: MotionEvent, action: Int, x: Float, y: Float) {
            val p = IntArray(2)
            target.getLocationOnScreen(p)
            val rootPos = IntArray(2)
            getLocationOnScreen(rootPos)
            val routed = MotionEvent.obtain(source.downTime, source.eventTime, action,
                rootPos[0] + x - p[0], rootPos[1] + y - p[1], source.metaState)
            try { target.dispatchTouchEvent(routed) } finally { routed.recycle() }
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val index = event.actionIndex
                    val id = event.getPointerId(index)
                    val target = nearestKey(event.getX(index), event.getY(index))
                    if (target != null) {
                        pointerTargets[id] = target
                        sendTo(target, event, MotionEvent.ACTION_DOWN, event.getX(index), event.getY(index))
                        return true
                    }
                    return pointerTargets.isNotEmpty()
                }
                MotionEvent.ACTION_MOVE -> {
                    for (i in 0 until event.pointerCount) {
                        val target = pointerTargets[event.getPointerId(i)] ?: continue
                        sendTo(target, event, MotionEvent.ACTION_MOVE, event.getX(i), event.getY(i))
                    }
                    return pointerTargets.isNotEmpty()
                }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                    val index = event.actionIndex
                    val id = event.getPointerId(index)
                    pointerTargets.remove(id)?.let {
                        sendTo(it, event, MotionEvent.ACTION_UP, event.getX(index), event.getY(index))
                    }
                    if (event.actionMasked == MotionEvent.ACTION_UP) pointerTargets.clear()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pointerTargets.toMap().forEach { (id, target) ->
                        val index = event.findPointerIndex(id)
                        if (index >= 0) sendTo(target, event, MotionEvent.ACTION_CANCEL, event.getX(index), event.getY(index))
                    }
                    pointerTargets.clear()
                    return true
                }
            }
            return pointerTargets.isNotEmpty()
        }
    }

    private fun buildKeyboard(): View {
        swipeKeyViews.clear()
        themeAnimator?.cancel()
        val root = (if (panelMode == "keyboard" && !emojiMode && !clipboardMode)
            NearestKeyLayout(this) else LinearLayout(this)).apply {
            isMotionEventSplittingEnabled = true
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(2), dp(9), dp(7))
            setBackgroundColor(prefs.getInt("custom_background_color", palette.background))
            val width = (resources.displayMetrics.widthPixels * (prefs.getInt("keyboard_width_percent", 100).coerceIn(70, 100) / 100f)).toInt()
            val alignment = when (prefs.getString("one_handed_mode", "Center")) { "Left" -> Gravity.LEFT or Gravity.CENTER_VERTICAL; "Right" -> Gravity.RIGHT or Gravity.CENTER_VERTICAL; else -> Gravity.CENTER }
            val desiredHeight = if (panelMode == "ai" || panelMode == "translate" || emojiMode)
                maxOf(currentHeight, if (panelMode == "translate") 580 else 500) else currentHeight
            layoutParams = FrameLayout.LayoutParams(width, dp(desiredHeight.coerceAtMost(maxKeyboardHeight())), alignment)
        }
        applyThemeEffect(root)
        if (theme == "Gallery") {
            val uriText = prefs.getString("keyboard_theme_image_uri", null)
            if (!uriText.isNullOrBlank()) {
                try {
                    contentResolver.openInputStream(android.net.Uri.parse(uriText))?.use { stream ->
                        val bitmap = BitmapFactory.decodeStream(stream)
                        if (bitmap != null) root.background = android.graphics.drawable.BitmapDrawable(resources, bitmap)
                    }
                } catch (_: Exception) { }
            }
        }
        val handle = TextView(this).apply {
            text = "⠿"; gravity = Gravity.CENTER; textSize = 12f
            contentDescription = "Drag to resize keyboard"
            isClickable = true
            setTextColor(if (darkTheme) Color.rgb(150, 158, 174) else Color.rgb(125, 132, 145))
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { dragStartY = event.rawY; dragStartHeight = currentHeight; true }
                    MotionEvent.ACTION_MOVE -> {
                        val delta = ((dragStartY - event.rawY) / density).roundToInt()
                        currentHeight = (dragStartHeight + delta).coerceIn(220, maxKeyboardHeight())
                        root.layoutParams = root.layoutParams.apply { height = dp(currentHeight) }
                        true
                    }
                    MotionEvent.ACTION_UP -> { prefs.edit().putInt("keyboard_height", currentHeight).apply(); refreshKeyboard(); true }
                    else -> true
                }
            }
        }
        root.addView(handle, LinearLayout.LayoutParams(-1, dp(12)))
        addUnifiedTopStrip(root)
        if (panelMode == "hub") { addInlineHubPanel(root); return root }
        if (panelMode == "settings") { addInlineSettingsPanel(root); return root }
        if (panelMode == "theme_studio") { addThemeStudioPanel(root); return root }
        if (panelMode == "ai") { addInlineAiPanel(root); return root }
        if (panelMode == "translate") { addInlineTranslatePanel(root); return root }
        if (panelMode == "ai_setup") { addInlineAiSetupPanel(root); return root }
        if (emojiMode) { addEmojiPanel(root); return root }
        if (clipboardMode) { addClipboardPanel(root); return root }

        val inputClass = currentInputEditorInfo?.inputType?.and(InputType.TYPE_MASK_CLASS) ?: InputType.TYPE_CLASS_TEXT
        when {
            inputClass == InputType.TYPE_CLASS_NUMBER -> addRows(root, listOf("123", "456", "789"), true)
            inputClass == InputType.TYPE_CLASS_PHONE -> addRows(root, listOf("123", "456", "789"), true)
            else -> {
                if (symbols) addRows(root, listOf("1234567890", "@#$%&*-+()", "!\"':;/?"))
                else {
                    addRows(root, listOf("1234567890"), true)
                    addRows(root, listOf("qwertyuiop"))
                    addMiddleLetterRow(root, "asdfghjkl")
                    addLetterRow(root, "zxcvbnm")
                }
            }
        }
        addBottomRow(root)
        installNearestKeyFallback(root)
        return root
    }

    private fun addUnifiedTopStrip(root: LinearLayout) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val hub = key("▦", 20f, true) { panelMode = "hub"; refreshKeyboard() }
        hub.contentDescription = "NEXA tools"
        hub.setOnLongClickListener { startToolDrag(hub, "hub"); true }
        hub.setOnDragListener { _, event ->
            if (event.action == android.view.DragEvent.ACTION_DRAG_STARTED) event.clipDescription?.hasMimeType("text/plain") == true
            else if (event.action == android.view.DragEvent.ACTION_DROP) {
                val id = event.clipData.getItemAt(0).text?.toString().orEmpty()
                val current = pinnedTools()
                current.remove(id)
                savePinnedTools(current)
                refreshKeyboard()
                true
            } else true
        }
        row.addView(hub, LinearLayout.LayoutParams(dp(40), dp(40)).apply { setMargins(dp(2), dp(1), dp(4), dp(1)) })

        val center = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        val before = currentInputConnection?.getTextBeforeCursor(100, 0)?.toString().orEmpty()
        val hasText = before.isNotBlank() && !before.endsWith("\n") && !toolbarBreakState
        val clipAge = System.currentTimeMillis() - prefs.getLong("clipboard_last_capture_at", 0L)
        val clip = clipboardManager.primaryClip
        val recentText = if (!privateField && clipAge in 0..10_000L && clip != null && clip.itemCount > 0)
            clip.getItemAt(0).coerceToText(this)?.toString()?.trim().orEmpty() else ""
        if (recentText.isNotBlank()) {
            suggestionViews.clear()
            val paste = key("Paste", 14f, true) { commit(recentText); refreshKeyboard() }
            paste.contentDescription = "Paste recently copied text"
            center.addView(paste, LinearLayout.LayoutParams(-1, dp(36)).apply { setMargins(dp(3), 0, dp(3), 0) })
        } else if (hasText && !privateField) {
            suggestionViews.clear()
            repeat(3) { index ->
                val item = key("", 13f, true) {
                    val word = suggestionViews.getOrNull(index)?.text?.toString().orEmpty()
                    if (word.isNotBlank()) {
                        val prefix = Regex("[A-Za-z']+$").find(currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty())?.value
                        if (!prefix.isNullOrBlank()) currentInputConnection?.deleteSurroundingText(prefix.length, 0)
                        commit("$word ")
                    }
                }
                suggestionViews.add(item)
                center.addView(item, LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
            }
            updateSuggestions()
        } else {
            suggestionViews.clear()
            val pinned = pinnedTools()
            pinned.forEachIndexed { index, id ->
                val item = key(toolGlyph(id), 17f, true) { openTool(id) }
                item.contentDescription = id
                item.setOnLongClickListener { startToolDrag(item, id) }
                item.setOnDragListener { _, event -> handleShortcutDrop(event, index) }
                center.addView(item, LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(1), 0, dp(1), 0) })
            }
        }
        center.setOnDragListener { _, event -> handleShortcutDrop(event, pinnedTools().size) }
        row.addView(center, LinearLayout.LayoutParams(0, dp(46), 1f))
        val mic = key(if (privateField) "⊘" else "🎙", 15f, true) {
            if (privateField) Toast.makeText(this, "Voice input is disabled in restricted fields.", Toast.LENGTH_SHORT).show()
            else Toast.makeText(this, "Voice typing is not enabled yet.", Toast.LENGTH_SHORT).show()
        }
        mic.contentDescription = if (privateField) "Voice input disabled in restricted field" else "Voice typing"
        row.addView(mic, LinearLayout.LayoutParams(dp(40), dp(40)).apply { setMargins(dp(3), dp(1), dp(1), dp(1)) })
        root.addView(row)
    }

    private fun pinnedTools(): MutableList<String> {
        val allowed = setOf("emoji", "clipboard", "translate", "ai", "settings")
        return (prefs.getString("toolbar_actions", "emoji,clipboard,translate,ai,settings") ?: "")
            .split(",").filter { it in allowed }.distinct().toMutableList()
    }

    private fun savePinnedTools(items: List<String>) {
        prefs.edit().putString("toolbar_actions", items.distinct().joinToString(",")).apply()
    }

    private fun toolGlyph(id: String): String = when (id) {
        "emoji" -> "☺"
        "clipboard" -> "▤"
        "translate" -> "文"
        "ai" -> "AI"
        "settings" -> "⚙"
        else -> "•"
    }

    private fun openTool(id: String) {
        when (id) {
            "emoji" -> { emojiMode = true; clipboardMode = false; panelMode = "keyboard"; refreshKeyboard() }
            "clipboard" -> { clipboardMode = true; emojiMode = false; panelMode = "keyboard"; refreshKeyboard() }
            "translate" -> showTranslatePanel()
            "ai" -> showAiPanel()
            "settings" -> showQuickSettings()
        }
    }

    private fun startToolDrag(view: View, id: String): Boolean {
        val clip = android.content.ClipData.newPlainText("nexa_tool", id)
        return view.startDragAndDrop(clip, View.DragShadowBuilder(view), id, 0)
    }

    private fun handleShortcutDrop(event: android.view.DragEvent, targetIndex: Int): Boolean {
        when (event.action) {
            android.view.DragEvent.ACTION_DRAG_STARTED ->
                return event.clipDescription?.hasMimeType("text/plain") == true
            android.view.DragEvent.ACTION_DROP -> {
                val id = event.clipData.getItemAt(0).text?.toString().orEmpty()
                if (id !in setOf("emoji", "clipboard", "translate", "ai", "settings")) return false
                val items = pinnedTools()
                items.remove(id)
                items.add(targetIndex.coerceIn(0, items.size), id)
                savePinnedTools(items)
                refreshKeyboard()
                return true
            }
        }
        return true
    }

    private fun addRows(root: LinearLayout, rows: List<String>, numeric: Boolean = false) {
        rows.forEach { chars ->
            val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            chars.forEachIndexed { index, char ->
                val mapped = mapLetter(char)
                val value = if (!numeric && shifted && mapped.length == 1) mapped.uppercase() else mapped
                val keyView = if (!numeric && !symbols) letterKey(char, value, 22f) {
                    commit(value)
                    if (shifted && !capsLock && char.isLetter()) { shifted = false; refreshKeyboard() }
                } else key(value, if (numeric) 19f else 19f) { commit(value) }
                row.addView(keyView, LinearLayout.LayoutParams(0, dp(if (numeric) 40 else 48), 1f).apply {
                    setMargins(0, dp(2), 0, dp(2))
                })
            }
            root.addView(row)
        }
    }

    /** Nine-key home row with the exact five-percent inset on each side. */
    private fun addMiddleLetterRow(root: LinearLayout, letters: String) {
        val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 0.5f))
        letters.forEachIndexed { index, char ->
            val mapped = mapLetter(char)
            val value = if (shifted && mapped.length == 1) mapped.uppercase() else mapped
            row.addView(letterKey(char, value, 22f) {
                commit(value)
                if (shifted && !capsLock) { shifted = false; refreshKeyboard() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(0, dp(2), 0, dp(2))
            })
        }
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 0.5f))
        root.addView(row)
    }

    /** Bottom letter row: 15/10/10/10/10/10/10/10/15 percent. */
    private fun addLetterRow(root: LinearLayout, letters: String) {
        val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        row.addView(key("⇧", 19f, true) { toggleShift() },
            LinearLayout.LayoutParams(0, dp(48), 1.5f).apply { setMargins(0, dp(2), 0, dp(2)) })
        letters.forEachIndexed { index, char ->
            val mapped = mapLetter(char)
            val value = if (shifted && mapped.length == 1) mapped.uppercase() else mapped
            row.addView(letterKey(char, value, 22f) {
                commit(value)
                if (shifted) { shifted = false; refreshKeyboard() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(0, dp(2), 0, dp(2))
            })
        }
        row.addView(backspaceKey(),
            LinearLayout.LayoutParams(0, dp(48), 1.5f).apply { setMargins(0, dp(2), 0, dp(2)) })
        root.addView(row)
    }

    private fun moveCursorBy(delta: Int, select: Boolean) {
        val connection = currentInputConnection ?: return
        val extracted = connection.getExtractedText(ExtractedTextRequest(), 0) ?: return
        val current = extracted.startOffset + extracted.selectionEnd
        val lower = extracted.startOffset
        val upper = extracted.startOffset + (extracted.text?.length ?: 0)
        val target = (current + delta).coerceIn(lower, upper)
        connection.setSelection(if (select) current else target, target)
    }

    private fun backspaceKey(): TextView = key("⌫", 18f, true) { deleteOne() }.apply {
        setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    backspaceSwipeStartX = event.rawX
                    backspaceWordSwipe = false
                    main.removeCallbacks(backspaceLongPress)
                    main.removeCallbacks(repeatDelete)
                    backspaceRepeating = false
                    deleteRepeatCount = 0
                    main.postDelayed(backspaceLongPress, 380)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (backspaceSwipeStartX - event.rawX > dp(34)) {
                        backspaceWordSwipe = true
                        main.removeCallbacks(backspaceLongPress)
                        main.removeCallbacks(repeatDelete)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(backspaceLongPress)
                    main.removeCallbacks(repeatDelete)
                    if (event.action == MotionEvent.ACTION_UP && backspaceWordSwipe) deleteWord()
                    else if (!backspaceRepeating) deleteOne()
                    backspaceRepeating = false
                    backspaceWordSwipe = false
                    true
                }
                else -> true
            }
        }
    }

    private fun letterKey(letter: Char, label: String, size: Float, action: () -> Unit): View {
        val keyView = key(label, size, false, action)
        val hint = when (letter.lowercaseChar()) {
            'q' -> "%"; 'w' -> "\\"; 'e' -> "|"; 'r' -> "="; 't' -> "["; 'y' -> "]"; 'u' -> "<"; 'i' -> ">"; 'o' -> "{"; 'p' -> "}"
            'a' -> "@"; 's' -> "#"; 'd' -> "₹"; 'f' -> "_"; 'g' -> "&"; 'h' -> "-"; 'j' -> "+"; 'k' -> "("; 'l' -> ")"
            'z' -> "*"; 'x' -> "\""; 'c' -> "'"; 'v' -> ":"; 'b' -> ";"; 'n' -> "!"; 'm' -> "?"
            else -> ""
        }
        val frame = FrameLayout(this)
        var longPressTriggered = false
        val alternatePress = Runnable {
            if (hint.isNotEmpty()) {
                longPressTriggered = true
                commit(hint)
            }
        }
        frame.addView(keyView, FrameLayout.LayoutParams(-1, -1))
        if (hint.isNotEmpty()) frame.addView(TextView(this).apply {
            text = hint
            textSize = 9.5f
            alpha = 0.49f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            gravity = Gravity.TOP or Gravity.END
            setTextColor(if (darkTheme) Color.rgb(220, 224, 232) else Color.rgb(92, 99, 110))
            setPadding(0, dp(3), dp(4), 0)
            isClickable = false
            isFocusable = false
        }, FrameLayout.LayoutParams(-1, -1))
        swipeKeyViews.add(letter.lowercaseChar() to frame)
        frame.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    longPressTriggered = false
                    main.removeCallbacks(alternatePress)
                    main.postDelayed(alternatePress, prefs.getInt("symbol_long_press_ms", 240).coerceIn(10, 400).toLong())
                    swipePath.clear(); swipePath.append(letter.lowercaseChar())
                    swipeStartX = event.rawX; swipeStartY = event.rawY
                    swipeMoved = false; swipeLastLetter = letter.lowercaseChar(); true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.rawX - swipeStartX) + abs(event.rawY - swipeStartY) > dp(12)) {
                        swipeMoved = true
                        main.removeCallbacks(alternatePress)
                    }
                    if (swipeMoved) {
                        val nearest = swipeKeyViews.minByOrNull { (_, item) ->
                            val loc = IntArray(2); item.getLocationOnScreen(loc)
                            val dx = loc[0] + item.width / 2f - event.rawX
                            val dy = loc[1] + item.height / 2f - event.rawY
                            dx * dx + dy * dy
                        }
                        if (nearest != null) {
                            val loc = IntArray(2); nearest.second.getLocationOnScreen(loc)
                            val distance = kotlin.math.hypot(loc[0] + nearest.second.width / 2f - event.rawX, loc[1] + nearest.second.height / 2f - event.rawY)
                            if (distance < dp(46) && nearest.first != swipeLastLetter) {
                                swipePath.append(nearest.first); swipeLastLetter = nearest.first
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(alternatePress)
                    if (longPressTriggered) {
                        swipePath.clear()
                    } else if (prefs.getBoolean("glide_typing", true) && swipeMoved && swipePath.length >= 3) {
                        val word = decodeGlide(swipePath.toString())
                        if (word != null) { commit(word); commit(" ") }
                        else Toast.makeText(this, "No matching glide word. Try again.", Toast.LENGTH_SHORT).show()
                    } else if (!swipeMoved) keyView.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> { main.removeCallbacks(alternatePress); swipePath.clear(); true }
                else -> true
            }
        }
        return frame
    }

    private fun decodeGlide(path: String): String? {
        val words = LanguagePackManager.installedWords(this) + listOf("the","there","their","then","that","this","these","those","hello","help","world","good","great","going","home","school","keyboard","typing","thanks","thank","you","your","are","about","after","again","always","because","before","beautiful","better","come","could","doing","every","friend","have","here","how","know","like","love","make","many","more","morning","much","need","never","people","please","right","really","should","something","still","sure","take","tell","today","tomorrow","want","what","when","where","which","with","would","yes","abhi","acha","aap","agar","aur","bas","batao","bhai","chahiye","dekho","hai","hain","haan","ho","hona","hoga","hoon","iska","iske","kar","karo","kaise","kahan","kyun","kya","lekin","main","mera","mujhe","nahi","nahin","pata","phir","raha","rahe","rahi","sahi","sab","sirf","theek","thik","tum","tumhe","wala","yaar","ye","yahan","zyada")
        val route = path.lowercase().replace(Regex("(.)\\\\1+"), "$1")
        return words.distinct().mapNotNull { word ->
            var at = 0; var matched = 0
            route.forEach { ch -> val found = word.lowercase().indexOf(ch, at); if (found >= 0) { matched++; at = found + 1 } }
            if (matched < minOf(3, route.length)) null else {
                val score = matched.toDouble() / route.length * 0.68 + matched.toDouble() / word.length * 0.32 - abs(word.length - route.length) * 0.012
                word to score
            }
        }.maxByOrNull { it.second }?.takeIf { it.second > 0.54 }?.first
    }

    private fun addCursorRow(root: LinearLayout) {
        val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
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

    private fun installNearestKeyFallback(container: LinearLayout) {
        val pending = mutableMapOf<Int, View>()
        fun nearest(x: Float, y: Float): View? {
            val rootLocation = IntArray(2)
            container.getLocationOnScreen(rootLocation)
            val screenX = rootLocation[0] + x
            val screenY = rootLocation[1] + y
            val candidates = mutableListOf<View>()
            fun collect(view: View) {
                if (view is TextView && view.isClickable && view.visibility == View.VISIBLE && view.width > 0 && view.height > 0) candidates.add(view)
                if (view is android.view.ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i))
            }
            collect(container)
            return candidates.minByOrNull { view ->
                val loc = IntArray(2); view.getLocationOnScreen(loc)
                val dx = loc[0] + view.width / 2f - screenX
                val dy = loc[1] + view.height / 2f - screenY
                dx * dx + dy * dy
            }
        }
        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val index = event.actionIndex
                    val target = nearest(event.getX(index), event.getY(index))
                    if (target == null) false else { pending[event.getPointerId(index)] = target; true }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val index = event.actionIndex
                    pending.remove(event.getPointerId(index))?.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> { pending.clear(); true }
                else -> pending.isNotEmpty()
            }
        }
    }

    private fun addBottomRow(root: LinearLayout) {
        val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        row.addView(key(if (symbols) "ABC" else "?123", 14f, true) {
            if (symbols) {
                targetInput = InputTarget.EXTERNAL_HOST
                panelMode = "keyboard"
                aiSourceView = null
                translateSourceView = null
            }
            symbols = !symbols
            emojiMode = false
            refreshKeyboard()
        }, LinearLayout.LayoutParams(0, dp(48), 1.5f).apply { setMargins(0, dp(2), 0, dp(2)) })
        val comma = key(",", 19f) { commit(",") }
        comma.setOnLongClickListener { showPunctuationPopup(comma); true }
        row.addView(comma, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(0, dp(2), 0, dp(2)) })
        val space = key("", 12f) {}
        space.contentDescription = "Space"
        space.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { spaceDownX = event.rawX; spaceDownY = event.rawY; spaceLastRawX = event.rawX; spaceMoved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val delta = event.rawX - spaceLastRawX
                    if (abs(event.rawX - spaceDownX) > dp(12)) spaceMoved = true
                    if (spaceMoved && abs(delta) >= dp(8)) { moveCursorBy(if (delta > 0) 1 else -1, false); spaceLastRawX = event.rawX }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!spaceMoved) {
                        val before = currentInputConnection?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                        if (prefs.getBoolean("double_space_period", true) && before.length == 2 && before[1] == ' ' && !before[0].isWhitespace()) {
                            currentInputConnection?.deleteSurroundingText(1, 0)
                            commit(". ")
                            shifted = true
                            refreshKeyboard()
                        } else commit(" ")
                    }
                    true
                }
                else -> true
            }
        }
        row.addView(space, LinearLayout.LayoutParams(0, dp(48), 5f).apply { setMargins(0, dp(2), 0, dp(2)) })
        val period = key(".", 19f) { commit(".") }
        period.setOnLongClickListener { showPunctuationPopup(period); true }
        row.addView(period, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(0, dp(2), 0, dp(2)) })
        row.addView(key(actionLabel(), 15f, true) { performEnter() },
            LinearLayout.LayoutParams(0, dp(48), 1.5f).apply { setMargins(0, dp(2), 0, dp(2)) })
        root.addView(row)
    }

    private fun showPunctuationPopup(anchor: View) {
        val symbols = listOf(".", ",", "?", "!", "'", "\"", "-", "@", "/", ":")
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundColor(if (darkTheme) Color.rgb(35, 39, 48) else Color.rgb(235, 239, 246))
        }
        val popup = android.widget.PopupWindow(row, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(52), true)
        symbols.forEach { symbol ->
            row.addView(key(symbol, 18f) { commit(symbol); popup.dismiss() },
                LinearLayout.LayoutParams(dp(38), dp(42)).apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        popup.elevation = dp(8).toFloat()
        popup.showAtLocation(anchor, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(58))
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
        val subTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("Emoji", "Kaomoji", "Stickers", "Fonts").forEach { tab ->
            subTabs.addView(key(tab, 11f, emojiSubTab == tab) {
                emojiSubTab = tab
                refreshKeyboard()
            }, LinearLayout.LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(2)) })
        }
        root.addView(subTabs)
        if (emojiSubTab == "Kaomoji") {
            addExpressionGrid(root)
            root.addView(key("ABC • Back to keyboard", 12f, true) { emojiMode = false; refreshKeyboard() }, LinearLayout.LayoutParams(-1, dp(30)))
            addInternalKeyboard(root)
            return
        }
        if (emojiSubTab == "Stickers") {
            addStickerPanel(root)
            root.addView(key("ABC • Back to keyboard", 12f, true) { emojiMode = false; refreshKeyboard() }, LinearLayout.LayoutParams(-1, dp(30)))
            addInternalKeyboard(root)
            return
        }
        if (emojiSubTab == "Fonts") {
            addFontPanel(root)
            root.addView(key("ABC • Back to keyboard", 12f, true) { emojiMode = false; refreshKeyboard() }, LinearLayout.LayoutParams(-1, dp(30)))
            addInternalKeyboard(root)
            return
        }
        val search = EditText(this).apply {
            hint = "Search emoji"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            setText(emojiQuery)
            setBackgroundColor(if (darkTheme) Color.rgb(55, 60, 72) else Color.WHITE)
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            showSoftInputOnFocus = false
            isFocusableInTouchMode = true
            setOnFocusChangeListener { _, focused -> if (focused) targetInput = InputTarget.EMOJI_SEARCH }
        }
        emojiSearchView = search
        targetInput = InputTarget.EMOJI_SEARCH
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
                recentRow.addView(key(emoji, 21f) { targetInput = InputTarget.EXTERNAL_HOST; rememberEmoji(emoji); commit(emoji); emojiMode = false; refreshKeyboard() },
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
        root.addView(key("ABC  •  Back to keyboard", 13f, true) {
            emojiMode = false; emojiQuery = ""; targetInput = InputTarget.EXTERNAL_HOST; emojiSearchView = null; refreshKeyboard()
        }, LinearLayout.LayoutParams(-1, dp(28)))
        addInternalKeyboard(root)
    }

    private fun addExpressionGrid(root: LinearLayout) {
        val groups = listOf(
            "Happy" to listOf("(*^ω^)","٩(◕‿◕)۶","(o^▽^o)","(⌒▽⌒)☆"),
            "Love" to listOf("(づ￣ ³￣)づ","(♡˙︶˙♡)","(灬♥ω♥灬)"),
            "Cute" to listOf("ʕ•ᴥ•ʔ","(｡♥‿♥｡)","(≧◡≦)","(◕‿◕✿)"),
            "Shrug" to listOf("¯" + "_" + "(ツ)" + "_/¯","┐(￣ヘ￣)┌"),
            "Sad" to listOf("(╥﹏╥)","(ಥ﹏ಥ)","(；＿；)"),
            "Angry" to listOf("(╯°□°）╯︵ ┻━┻","ಠ_ಠ")
        )
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        groups.forEach { (name, faces) ->
            body.addView(TextView(this).apply { text = name; textSize = 12f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
            faces.chunked(3).forEach { group ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isMotionEventSplittingEnabled = true }
                group.forEach { face -> row.addView(key(face, 14f) { commit(face) }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { setMargins(dp(2), dp(1), dp(2), dp(1)) }) }
                body.addView(row)
            }
        }
        root.addView(android.widget.ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, dp(170)))
    }

    private fun addStickerPanel(root: LinearLayout) {
        val categories = listOf("Recent", "Cute Pink", "Neon", "Love", "Funny", "Butterfly", "Import")
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        categories.forEach { name ->
            tabs.addView(key(name, 9f, name == (prefs.getString("sticker_category", "Cute Pink"))) {
                prefs.edit().putString("sticker_category", name).apply(); refreshKeyboard()
            }, LinearLayout.LayoutParams(0, dp(32), 1f))
        }
        root.addView(tabs)
        val category = prefs.getString("sticker_category", "Cute Pink") ?: "Cute Pink"
        val stickers = when (category) {
            "Neon" -> listOf("⚡","🔥","💥","👾","💜","✨")
            "Love" -> listOf("💗","💖","💘","💕","💞","💝")
            "Funny" -> listOf("😂","😹","🤡","🙃","😎","🤪")
            "Butterfly" -> listOf("🦋","🌸","🌷","🌙","⭐","🪷")
            "Recent" -> listOf("🎀","💗","🦋","✨")
            else -> listOf("🎀","🐻","🐰","🌷","💗","🍓")
        }
        if (category == "Import") {
            root.addView(key("Import sticker images from Gallery", 12f, true) {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }, LinearLayout.LayoutParams(-1, dp(40)))
            val packFiles = File(filesDir, "sticker_packs").listFiles()
                ?.filter { it.isFile && it.extension.equals("png", true) }.orEmpty()
            if (packFiles.isNotEmpty()) {
                packFiles.chunked(3).forEach { group ->
                    val imageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    group.forEach { file ->
                        val image = ImageView(this).apply {
                            contentDescription = "Send sticker ${file.nameWithoutExtension}"
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setPadding(dp(5), dp(5), dp(5), dp(5))
                            setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                            isClickable = true
                            setOnClickListener { insertStickerFile(file) }
                        }
                        imageRow.addView(image, LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                            setMargins(dp(3), dp(2), dp(3), dp(2))
                        })
                    }
                    root.addView(imageRow)
                }
            } else {
                root.addView(TextView(this).apply {
                    text = "No imported sticker images yet."
                    textSize = 11f
                    setTextColor(if (darkTheme) Color.LTGRAY else Color.DKGRAY)
                })
            }
        }
        stickers.chunked(3).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isMotionEventSplittingEnabled = true }
            group.forEach { sticker -> row.addView(key(sticker, 28f, true) { insertSticker(sticker) }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(dp(3), dp(2), dp(3), dp(2)) }) }
            root.addView(row)
        }
        root.addView(TextView(this).apply { text = "PNG stickers are sent where image input is supported; otherwise emoji fallback is used."; textSize = 10f; setTextColor(if (darkTheme) Color.LTGRAY else Color.DKGRAY) })
    }

    private fun insertSticker(sticker: String) {
        if (Build.VERSION.SDK_INT >= 25) {
            try {
                val uri = Uri.parse("content://com.nexa.keyboard.stickers/sticker/" + Uri.encode(sticker))
                val pkg = currentInputEditorInfo?.packageName
                if (!pkg.isNullOrBlank()) grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val info = InputContentInfo(uri, ClipDescription("NEXA sticker", arrayOf("image/png")), null)
                if (currentInputConnection?.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null) == true) return
            } catch (_: Exception) { }
        }
        commit(sticker)
        Toast.makeText(this, "Image sticker unsupported here; emoji fallback used.", Toast.LENGTH_SHORT).show()
    }

    private fun addFontPanel(root: LinearLayout) {
        val current = prefs.getString("unicode_font_style", "Normal") ?: "Normal"
        UnicodeFontMapper.styles.chunked(3).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isMotionEventSplittingEnabled = true }
            group.forEach { style ->
                row.addView(key(style, 11f, style == current) {
                    prefs.edit().putString("unicode_font_style", style).apply()
                    Toast.makeText(this, "$style font enabled for new typing", Toast.LENGTH_SHORT).show()
                    refreshKeyboard()
                }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            root.addView(row)
        }
        root.addView(TextView(this).apply { text = "Preview: " + UnicodeFontMapper.convert("Nexa Keyboard Love", current); textSize = 14f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
    }

    private fun insertStickerFile(file: File) {
        if (!file.isFile || file.parentFile?.canonicalFile != File(filesDir, "sticker_packs").canonicalFile) return
        if (Build.VERSION.SDK_INT >= 25) {
            try {
                val uri = Uri.parse("content://com.nexa.keyboard.stickers/sticker/custom?file=" + Uri.encode(file.name))
                val pkg = currentInputEditorInfo?.packageName
                if (!pkg.isNullOrBlank()) grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val info = InputContentInfo(uri, ClipDescription("NEXA sticker", arrayOf("image/png")), null)
                if (currentInputConnection?.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null) == true) return
            } catch (_: Exception) { }
        }
        Toast.makeText(this, "This app does not accept image stickers in this field.", Toast.LENGTH_SHORT).show()
    }

    private fun insertCustomSticker() {
        insertStickerFile(File(filesDir, "sticker_packs/custom.png"))
    }

    private fun insertScreenshot(path: String) {
        if (Build.VERSION.SDK_INT >= 25) {
            try {
                val name = File(path).name
                val uri = Uri.parse("content://com.nexa.keyboard.stickers/screenshot?file=" + Uri.encode(name))
                val pkg = currentInputEditorInfo?.packageName
                if (!pkg.isNullOrBlank()) grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val info = InputContentInfo(uri, ClipDescription("NEXA screenshot", arrayOf("image/png")), null)
                if (currentInputConnection?.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null) == true) return
            } catch (_: Exception) { }
        }
        Toast.makeText(this, "Image paste is unsupported in this field; screenshot stays saved in Clipboard.", Toast.LENGTH_LONG).show()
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
            "😀" to "grinning happy smile hansna khush", "😂" to "laugh tears funny hansna lol",
            "🥹" to "touched emotional grateful shukriya", "😍" to "love heart eyes pyar dil",
            "🥰" to "love hearts pyar dil", "😭" to "cry sad tears rona dukhi",
            "😎" to "cool sunglasses swag", "🤔" to "think thinking soch",
            "🙏" to "pray thanks please namaste shukriya dhanyavaad", "👍" to "like good yes ok sahi",
            "👎" to "dislike no galat", "👏" to "clap applause wah",
            "🔥" to "fire hot aag lit", "✨" to "sparkle shine chamak",
            "🎉" to "party celebration mubarak", "❤️" to "red heart love dil pyar mohabbat",
            "🐶" to "dog puppy kutta", "🐱" to "cat kitten billi", "🦊" to "fox", "🐼" to "panda",
            "🍕" to "pizza food", "🍔" to "burger food", "☕" to "coffee chai", "✈️" to "airplane travel",
            "🚗" to "car vehicle gaadi", "🌙" to "moon night chand", "⭐" to "star sitara", "☀️" to "sun sunny",
            "😡" to "angry gussa mad", "😤" to "angry gussa", "😢" to "sad cry rona",
            "🙌" to "celebrate hands yay", "👌" to "ok perfect sahi", "🤝" to "deal handshake",
            "💔" to "broken heart sad dil", "💯" to "hundred perfect sahi"
        )
        val q = query.trim().lowercase()
        val matches = if (q.isBlank()) source.distinct() else source.distinct().mapNotNull { emoji ->
            val terms = emojiNames[emoji].orEmpty().lowercase().split(Regex("\\s+"))
            val score = when {
                terms.any { it == q } -> 100
                terms.any { it.startsWith(q) } -> 80
                emojiNames[emoji].orEmpty().contains(q) -> 60
                else -> 0
            }
            if (score > 0) emoji to score else null
        }.sortedByDescending { it.second }.map { it.first }
        if (matches.isEmpty()) {
            grid.addView(TextView(this).apply { text = "No matching emoji"; gravity = Gravity.CENTER; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) },
                LinearLayout.LayoutParams(-1, dp(48)))
            return
        }
        matches.chunked(8).take(5).forEach { group ->
            val row = LinearLayout(this).apply { isMotionEventSplittingEnabled = true; gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            group.forEach { emoji ->
                row.addView(key(emoji, 22f) { targetInput = InputTarget.EXTERNAL_HOST; rememberEmoji(emoji); commit(emoji); emojiMode = false; refreshKeyboard() },
                    LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) })
            }
            grid.addView(row)
        }
    }

    private fun key(label: String, size: Float, special: Boolean = false, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = size * keyTextScale; gravity = Gravity.CENTER; setTextColor(palette.text)
        typeface = if (special) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        contentDescription = when (label) {
            "⌫" -> "Backspace"; "⇧" -> "Shift"; "?123" -> "Symbols"; "↵" -> "Enter"; else -> label
        }
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(if (darkTheme) Color.argb(55, 255, 255, 255) else Color.argb(45, 25, 35, 55)),
            GradientDrawable().apply {
            val actionKey = label == "?123" || label == "ABC" || label in listOf("Go", "Next", "Done", "↵", "➤", "⌕")
            val base = if (actionKey) prefs.getInt("custom_accent_color", palette.accent) else if (special) prefs.getInt("custom_accent_color", palette.specialKey) else prefs.getInt("custom_key_color", palette.key)
            val opacity = prefs.getInt("key_opacity", if (theme.contains("Transparent") || theme.contains("Glass")) 55 else 100).coerceIn(0, 100)
            setColor(Color.argb((Color.alpha(base) * opacity / 100f).toInt(), Color.red(base), Color.green(base), Color.blue(base)))
            cornerRadius = dp(if (actionKey || label.isBlank() || prefs.getString("key_shape", "Rounded") == "Pill") 25 else 10).toFloat()
            if (prefs.getString("key_shape", "Rounded") in listOf("Glass", "Bordered") || theme.contains("Transparent") || theme.contains("Glass")) {
                setStroke(dp(1), if (darkTheme) Color.argb(145, 230, 238, 255) else Color.argb(165, 255, 255, 255))
            }
            }, null
        )
        if (label == "?123" || label == "ABC" || label in listOf("Go", "Next", "Done", "↵", "➤", "⌕")) setTextColor(Color.WHITE)
        elevation = dp(if (special) 1 else 2).toFloat()
        translationZ = dp(1).toFloat()
        isClickable = true
        isFocusable = false
        isLongClickable = false
        isHapticFeedbackEnabled = true
        isSoundEffectsEnabled = prefs.getBoolean("key_sounds", false)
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
    private fun openSettings() = showQuickSettings()
    private fun commit(value: String) {
        main.removeCallbacks(backspaceLongPress)
        main.removeCallbacks(repeatDelete)
        backspaceRepeating = false
        if (targetInput == InputTarget.EMOJI_SEARCH) {
            val field = emojiSearchView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            val from = minOf(start, end)
            field.text.replace(from, maxOf(start, end), value)
            field.setSelection((from + value.length).coerceAtMost(field.text.length))
            emojiQuery = field.text.toString()
            return
        }
        if (targetInput == InputTarget.TRANSLATE_INPUT) {
            val field = translateSourceView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            val from = minOf(start, end)
            field.text.replace(from, maxOf(start, end), value)
            field.setSelection((from + value.length).coerceAtMost(field.text.length))
            translateDraft = field.text.toString()
            return
        }
        if (targetInput == InputTarget.TRANSLATE_INPUT) {
            val field = translateSourceView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            if (start != end) field.text.delete(minOf(start, end), maxOf(start, end))
            else if (start > 0) field.text.delete(start - 1, start)
            field.setSelection((minOf(start, end) - if (start == end && start > 0) 1 else 0).coerceAtLeast(0))
            translateDraft = field.text.toString()
            return
        }
        if (panelMode == "ai") {
            val field = aiSourceView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            val from = minOf(start, end)
            field.text.replace(from, maxOf(start, end), value)
            field.setSelection((from + value.length).coerceAtMost(field.text.length))
            aiInputDraft = field.text.toString()
            return
        }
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
        val wasBreakState = toolbarBreakState
        val fontStyle = prefs.getString("unicode_font_style", "Normal") ?: "Normal"
        val outgoing = if (value.any { it.isLetterOrDigit() } && !value.contains("\n")) UnicodeFontMapper.convert(value, fontStyle) else value
        currentInputConnection?.commitText(outgoing, 1)
        if (value.contains("\n") || value.trimEnd().endsWith(".")) toolbarBreakState = true
        else if (value.any { it.isLetterOrDigit() }) toolbarBreakState = false
        main.post {
            if (panelMode == "keyboard" && !emojiMode && !clipboardMode && wasBreakState != toolbarBreakState) refreshKeyboard()
            else updateSuggestions()
        }
    }
    private fun deleteOne() {
        if (targetInput == InputTarget.EMOJI_SEARCH) {
            val field = emojiSearchView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            if (start != end) field.text.delete(minOf(start,end), maxOf(start,end))
            else if (start > 0) field.text.delete(start - 1, start)
            field.setSelection((minOf(start,end) - if (start == end && start > 0) 1 else 0).coerceAtLeast(0))
            emojiQuery = field.text.toString()
            return
        }
        if (panelMode == "ai") {
            val field = aiSourceView ?: return
            val start = field.selectionStart.coerceIn(0, field.text.length)
            val end = field.selectionEnd.coerceIn(0, field.text.length)
            if (start != end) field.text.delete(minOf(start, end), maxOf(start, end))
            else if (start > 0) field.text.delete(start - 1, start)
            field.setSelection((minOf(start, end) - if (start == end && start > 0) 1 else 0).coerceAtLeast(0))
            aiInputDraft = field.text.toString()
            return
        }
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) connection.commitText("", 1) else connection.deleteSurroundingText(1, 0)
    }

    private fun deleteWord() {
        if (targetInput != InputTarget.EXTERNAL_HOST) {
            repeat(12) { deleteOne() }
            return
        }
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(120, 0)?.toString().orEmpty()
        val count = Regex("\\s*[^\\s]+\\s*$").find(before)?.value?.length ?: 0
        if (count > 0) connection.deleteSurroundingText(count, 0) else deleteOne()
    }

    private fun toggleShift() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastShiftTapAt in 0L..350L) {
            capsLock = !capsLock
            shifted = capsLock
        } else {
            shifted = !shifted
            if (!shifted) capsLock = false
        }
        lastShiftTapAt = now
        refreshKeyboard()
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
        lastClipboardCaptureAt = System.currentTimeMillis()
        prefs.edit().putLong("clipboard_last_capture_at", lastClipboardCaptureAt).apply()
        val clip = clipboardManager.primaryClip ?: return
        if (clip.itemCount == 0) return
        val item = clip.getItemAt(0)
        val imageUri = item.uri
        if (imageUri != null) {
            ClipboardHistory.addImage(this, imageUri)
            return
        }
        val value = item.coerceToText(this)?.toString()?.trim().orEmpty()
        if (value.isNotBlank()) ClipboardHistory.add(this, value)
        if (isInputViewShown && panelMode == "keyboard" && !privateField) main.post { refreshKeyboard() }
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
                row.addView(key(if (entry.imagePath != null) "▧ Screenshot" else preview, 11f) {
                    if (entry.imagePath != null && File(entry.imagePath).exists()) showClipboardImage(entry.imagePath)
                    else {
                        currentInputConnection?.commitText(entry.text, 1)
                        clipboardMode = false
                        refreshKeyboard()
                    }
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

    private fun showClipboardImage(path: String) {
        val bitmap = BitmapFactory.decodeFile(path) ?: run {
            Toast.makeText(this, "Saved screenshot could not be opened", Toast.LENGTH_SHORT).show()
            return
        }
        val image = ImageView(this).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        android.app.AlertDialog.Builder(this).setTitle("Saved screenshot")
            .setView(image).setPositiveButton("Close", null)
            .setNeutralButton("Send image") { _, _ -> insertScreenshot(path) }
            .setNegativeButton("Delete") { _, _ ->
                File(path).delete()
                val prefs = getSharedPreferences("nexa_clipboard_history", MODE_PRIVATE)
                val raw = prefs.getString("items", "[]")
                try {
                    val json = org.json.JSONArray(raw)
                    val kept = org.json.JSONArray()
                    for (i in 0 until json.length()) {
                        val item = json.optJSONObject(i)
                        if (item?.optString("imagePath") != path) kept.put(item)
                    }
                    prefs.edit().putString("items", kept.toString()).apply()
                } catch (_: Exception) { }
                refreshKeyboard()
            }.show()
    }

    private fun translateSelection() = showTranslatePanel()

    private fun showTranslatePanel() {
        if (privateField) {
            Toast.makeText(this, "Translation is disabled in private fields.", Toast.LENGTH_SHORT).show()
            return
        }
        translateDraft = currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
        translateResultDraft = ""
        panelMode = "translate"
        targetInput = InputTarget.TRANSLATE_INPUT
        refreshKeyboard()
    }

    private fun addInternalKeyboard(root: LinearLayout) {
        if (symbols) {
            addRows(root, listOf("1234567890", "@#$%&*-+()", "!\"':;/?"))
        } else {
            addRows(root, listOf("1234567890"), true)
            addRows(root, listOf("qwertyuiop"))
            addMiddleLetterRow(root, "asdfghjkl")
            addLetterRow(root, "zxcvbnm")
        }
        addBottomRow(root)
        installNearestKeyFallback(root)
    }

    private fun addInlineTranslatePanel(root: LinearLayout) {
        addPanelHeader(root, "NEXA Translate")
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(3), dp(8), dp(3)) }
        val languages = listOf("Auto", "English", "Hindi", "Hinglish", "Urdu", "Kashmiri", "Arabic", "Punjabi")
        val sourceLanguage = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@NexaImeService, android.R.layout.simple_spinner_dropdown_item, languages)
            setSelection(languages.indexOf(prefs.getString("translation_source_language", "Auto")).coerceAtLeast(0))
        }
        val targetLanguage = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@NexaImeService, android.R.layout.simple_spinner_dropdown_item, languages.filter { it != "Auto" })
            setSelection(2)
        }
        val languageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        languageRow.addView(sourceLanguage, LinearLayout.LayoutParams(0, dp(36), 1f))
        languageRow.addView(targetLanguage, LinearLayout.LayoutParams(0, dp(36), 1f))
        val source = EditText(this).apply {
            hint = "Type text or use selected host text"
            setText(translateDraft)
            minLines = 2; maxLines = 3
            showSoftInputOnFocus = false
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            setBackgroundColor(if (darkTheme) Color.rgb(55, 60, 72) else Color.WHITE)
            setOnFocusChangeListener { _, focused -> if (focused) targetInput = InputTarget.TRANSLATE_INPUT }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { translateDraft = s?.toString().orEmpty() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        translateSourceView = source
        source.requestFocus()
        val result = TextView(this).apply {
            text = translateResultDraft.ifBlank { "Translation preview appears here." }
            textSize = 13f
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            setPadding(dp(5), dp(4), dp(5), dp(4))
        }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val translate = key("Translate", 13f, true) {}
        val insert = key("Insert / Replace", 12f, true) {
            if (translateResultDraft.isNotBlank()) {
                currentInputConnection?.commitText(translateResultDraft, 1)
                panelMode = "keyboard"; targetInput = InputTarget.EXTERNAL_HOST; translateSourceView = null; refreshKeyboard()
            }
        }
        val copy = key("Copy", 13f, true) {
            if (translateResultDraft.isNotBlank()) {
                clipboardManager.setPrimaryClip(android.content.ClipData.newPlainText("NEXA translation", translateResultDraft))
                Toast.makeText(this, "Translation copied", Toast.LENGTH_SHORT).show()
            }
        }
        buttons.addView(translate, LinearLayout.LayoutParams(0, dp(36), 1f))
        buttons.addView(insert, LinearLayout.LayoutParams(0, dp(36), 1.3f))
        buttons.addView(copy, LinearLayout.LayoutParams(0, dp(36), 0.8f))
        translate.setOnClickListener {
            val text = source.text.toString().trim()
            if (text.isBlank()) { result.text = "Enter text to translate."; return@setOnClickListener }
            if (!prefs.getBoolean("online_translation_consent", false)) { result.text = "Enable online AI consent in NEXA Settings first."; return@setOnClickListener }
            val from = sourceLanguage.selectedItem.toString()
            val to = targetLanguage.selectedItem.toString()
            translate.isEnabled = false; result.text = "Translating…"
            worker.execute {
                val prompt = "Translate from $from to $to. Return only the translation. For Hinglish use Roman script."
                val response = write(this, prompt, text)
                main.post {
                    translateResultDraft = response.text ?: response.error.orEmpty()
                    if (isInputViewShown) result.text = translateResultDraft
                    translate.isEnabled = true
                }
            }
        }
        body.addView(languageRow)
        body.addView(source, LinearLayout.LayoutParams(-1, dp(64)))
        body.addView(buttons)
        body.addView(result, LinearLayout.LayoutParams(-1, dp(42)))
        panelButton(body, "Done  •  Back to keyboard") {
            panelMode = "keyboard"; targetInput = InputTarget.EXTERNAL_HOST; translateSourceView = null; refreshKeyboard()
        }
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        addInternalKeyboard(root)
    }

    private fun performEnter() {
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            currentInputConnection?.performEditorAction(action)
        else commit("\n")
    }
    private fun showAiInfo() = showAiPanel()
    private fun showAiPanel() {
        if (privateField) { Toast.makeText(this, "AI is disabled in private fields.", Toast.LENGTH_SHORT).show(); return }
        panelMode = "ai"; emojiMode = false; clipboardMode = false; refreshKeyboard()
    }
    private fun showQuickSettings() {
        panelMode = "settings"; emojiMode = false; clipboardMode = false; refreshKeyboard()
    }
    private fun showAiSetupPanel() {
        panelMode = "ai_setup"; refreshKeyboard()
    }

    private fun addPanelHeader(root: LinearLayout, title: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(key("‹", 25f, true) { panelMode = "keyboard"; targetInput = InputTarget.EXTERNAL_HOST; emojiSearchView = null; aiSourceView = null; refreshKeyboard() },
            LinearLayout.LayoutParams(dp(44), dp(42)))
        row.addView(TextView(this).apply { text = title; textSize = 16f; gravity = Gravity.CENTER_VERTICAL; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(row)
    }
    private fun panelButton(parent: LinearLayout, label: String, action: () -> Unit) {
        val button = key(label, 14f, true, action)
        parent.addView(button, LinearLayout.LayoutParams(-1, dp(42)).apply { setMargins(dp(4), dp(3), dp(4), dp(3)) })
    }
    private fun addInlineHubPanel(root: LinearLayout) {
        addPanelHeader(root, "NEXA tools")
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnDragListener { _, event ->
                if (event.action == android.view.DragEvent.ACTION_DRAG_STARTED) event.clipDescription?.hasMimeType("text/plain") == true
                else if (event.action == android.view.DragEvent.ACTION_DROP) {
                    val id = event.clipData.getItemAt(0).text?.toString().orEmpty()
                    val current = pinnedTools()
                    current.remove(id)
                    savePinnedTools(current)
                    refreshKeyboard()
                    true
                } else true
            }
        }
        val items = listOf(
            listOf("☺  Emoji" to "emoji", "▤  Clipboard" to "clipboard"),
            listOf("文  Translate" to "translate", "AI  Assistant" to "ai"),
            listOf("⚙  Settings" to "settings", "◉  AI setup" to "ai_setup")
        )
        items.forEach { line ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            line.forEach { (label, target) ->
                val button = key(label, 13f, true) {
                    when (target) {
                        "emoji" -> { emojiMode = true; clipboardMode = false; panelMode = "keyboard" }
                        "clipboard" -> { clipboardMode = true; emojiMode = false; panelMode = "keyboard" }
                        "translate" -> { panelMode = "keyboard"; refreshKeyboard(); translateSelection(); return@key }
                        else -> panelMode = target
                    }
                    refreshKeyboard()
                }
                button.setOnLongClickListener { startToolDrag(button, target); true }
                row.addView(button, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(0, dp(2), 0, dp(2)) })
            }
            grid.addView(row)
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    private fun applyThemeEffect(root: LinearLayout) {
        val effect = prefs.getString("rgb_effect", "Off") ?: "Off"
        if (effect == "Off") return
        val speed = prefs.getInt("rgb_speed", 50).coerceIn(10, 100)
        val brightness = prefs.getInt("rgb_brightness", 65).coerceIn(10, 100) / 100f
        themeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (3600 - speed * 30).toLong().coerceAtLeast(500)
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animator ->
                val phase = animator.animatedValue as Float
                val keys = mutableListOf<TextView>()
                fun collect(view: View) {
                    if (view is TextView && view.isClickable && view.width > 0) keys.add(view)
                    if (view is android.view.ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i))
                }
                collect(root)
                val pulse = (0.68f + 0.32f * kotlin.math.sin(phase * Math.PI * 2).toFloat())
                val baseHue = (phase * 360f) % 360f
                val bgValue = if (darkTheme) 0.10f + 0.035f * pulse else 0.94f
                root.setBackgroundColor(Color.HSVToColor(floatArrayOf(baseHue, 0.28f, bgValue)))
                keys.forEachIndexed { index, keyView ->
                    val offset = when (effect) {
                        "Wave" -> 42f * kotlin.math.sin(phase * Math.PI * 2 + index * 0.48).toFloat()
                        "Sparkle" -> if ((index + (phase * 18).toInt()) % 7 == 0) 0f else 24f
                        "Pulse" -> 0f
                        "Reactive" -> index * 7f
                        else -> index * 13f
                    }
                    val hue = (baseHue + offset + 360f) % 360f
                    val value = when (effect) {
                        "Pulse", "Reactive", "Sparkle" -> (brightness * pulse).coerceIn(0.12f, 1f)
                        else -> brightness
                    }
                    keyView.backgroundTintList = android.content.res.ColorStateList.valueOf(
                        Color.HSVToColor(floatArrayOf(hue, 0.68f, value)))
                }
            }
            start()
        }
    }

    private fun addThemeStudioPanel(root: LinearLayout) {
        addPanelHeader(root, "NEXA Theme Studio")
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(7), dp(2), dp(7), dp(6)) }
        val preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)); setBackgroundColor(palette.background) }
        listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm").forEach { letters ->
            val previewRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isMotionEventSplittingEnabled = true }
            letters.forEach { letter ->
                previewRow.addView(key(letter.toString(), 10f) {}, LinearLayout.LayoutParams(0, dp(24), 1f).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) })
            }
            preview.addView(previewRow)
        }
        body.addView(TextView(this).apply { text = "LIVE KEYBOARD PREVIEW  •  $theme"; textSize = 10f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
        body.addView(preview)
        val categories = listOf("Transparent", "RGB LED", "Pink & Girly", "Aesthetic Cute", "Dark Neon", "Classic")
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        categories.forEach { category ->
            tabs.addView(key(category, 9f, themeCategory == category) {
                themeCategory = category
                refreshKeyboard()
            }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        body.addView(tabs)
        val customTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Background", "Key", "Effect", "Color", "Sound", "Font").forEach { tab ->
            customTabs.addView(key(tab, 9f, customizerTab == tab) {
                customizerTab = tab
                refreshKeyboard()
            }, LinearLayout.LayoutParams(0, dp(30), 1f))
        }
        body.addView(customTabs)
        val choices = when (themeCategory) {
            "Transparent" -> listOf("Crystal Clear Transparent", "Frosted Smoke Glass", "Pastel Glass Mist")
            "RGB LED" -> listOf("RGB Flow Cyber", "LED Matrix Reactive", "Neon Pulse & Rainbow Wave")
            "Pink & Girly" -> listOf("Pink Aura Love", "Cherry Milk Pastel", "Pastel Lavender Dream", "Soft White Cloud")
            "Aesthetic Cute" -> listOf("Cozy Latte Bear", "Blue Crystal Butterfly", "Cherry Milk Pastel", "Pastel Lavender Dream")
            "Dark Neon" -> listOf("Red Lightning", "Neon Pink Star", "Neon Red Heart Pulse", "Black & Gold Luxury", "True AMOLED")
            else -> listOf("Clean Light", "Light", "Dark", "Ocean", "Mint", "Gallery")
        }
        choices.chunked(2).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { name ->
                row.addView(key(if (theme == name) "✓ $name" else name, 10f, theme == name) {
                    if (name == "Gallery") {
                        val launch = packageManager.getLaunchIntentForPackage(packageName)
                        if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else {
                        prefs.edit().putString("keyboard_theme", name).apply()
                        refreshKeyboard()
                    }
                }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            }
            body.addView(row)
        }
        fun colorEditor(label: String, prefKey: String, defaultColor: Int) {
            var red = Color.red(prefs.getInt(prefKey, defaultColor))
            var green = Color.green(prefs.getInt(prefKey, defaultColor))
            var blue = Color.blue(prefs.getInt(prefKey, defaultColor))
            val swatch = TextView(this).apply {
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(5), dp(4), dp(5))
            }
            fun saveColor() {
                val color = Color.rgb(red, green, blue)
                prefs.edit().putInt(prefKey, color).apply()
                swatch.text = "$label  •  #%02X%02X%02X".format(red, green, blue)
                swatch.setBackgroundColor(color)
            }
            saveColor()
            body.addView(swatch, LinearLayout.LayoutParams(-1, dp(30)))
            listOf("Red", "Green", "Blue").forEachIndexed { index, channel ->
                val initial = when (index) { 0 -> red; 1 -> green; else -> blue }
                body.addView(TextView(this).apply {
                    text = "$label $channel"
                    textSize = 10f
                    setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
                })
                body.addView(android.widget.SeekBar(this).apply {
                    max = 255
                    progress = initial
                    setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(bar: android.widget.SeekBar?, value: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            when (index) { 0 -> red = value; 1 -> green = value; else -> blue = value }
                            saveColor()
                        }
                        override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}
                        override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {}
                    })
                }, LinearLayout.LayoutParams(-1, dp(28)))
            }
        }
        when (customizerTab) {
            "Background" -> panelButton(body, "Choose background image in NEXA app") {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "Key" -> panelButton(body, "Key shape: " + (prefs.getString("key_shape", "Rounded") ?: "Rounded")) {
                val shapes = listOf("Rounded", "Pill", "Glass", "Bordered", "Frameless")
                val current = prefs.getString("key_shape", "Rounded") ?: "Rounded"
                prefs.edit().putString("key_shape", shapes[(shapes.indexOf(current).coerceAtLeast(0) + 1) % shapes.size]).apply()
                refreshKeyboard()
            }
            "Color" -> {
                colorEditor("Keyboard background", "custom_background_color", palette.background)
                colorEditor("Normal keys", "custom_key_color", palette.key)
                colorEditor("Accent keys", "custom_accent_color", palette.accent)
                panelButton(body, "Apply custom colors") { refreshKeyboard() }
                panelButton(body, "Reset custom colors") {
                    prefs.edit().remove("custom_background_color").remove("custom_key_color")
                        .remove("custom_accent_color").apply()
                    refreshKeyboard()
                }
            }
            "Sound" -> {
                val sound = android.widget.CheckBox(this).apply { text = "Key click sound"; isChecked = prefs.getBoolean("key_sounds", false); setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY); setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("key_sounds", checked).apply() } }
                val haptic = android.widget.CheckBox(this).apply { text = "Haptic feedback"; isChecked = prefs.getBoolean("key_haptics", true); setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY); setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("key_haptics", checked).apply() } }
                body.addView(sound); body.addView(haptic)
            }
            "Font" -> addFontPanel(body)
        }
        body.addView(TextView(this).apply { text = "RGB / LED Effects"; textSize = 13f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
        val effectRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Off", "Flow", "Pulse", "Wave", "Sparkle", "Rainbow", "Reactive").forEach { effect ->
            effectRow.addView(key(effect, 9f, prefs.getString("rgb_effect", "Off") == effect) {
                prefs.edit().putString("rgb_effect", effect).apply(); refreshKeyboard()
            }, LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(1), 0, dp(1), 0) })
        }
        body.addView(effectRow)
        fun slider(label: String, keyName: String, min: Int, max: Int, default: Int) {
            body.addView(TextView(this).apply { text = label; textSize = 11f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
            val seek = android.widget.SeekBar(this).apply { this.max = max - min; progress = (prefs.getInt(keyName, default) - min).coerceIn(0, this.max) }
            seek.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar?, value: Int, fromUser: Boolean) { if (fromUser) prefs.edit().putInt(keyName, value + min).apply() }
                override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(bar: android.widget.SeekBar?) { refreshKeyboard() }
            })
            body.addView(seek, LinearLayout.LayoutParams(-1, dp(30)))
        }
        slider("Effect speed", "rgb_speed", 10, 100, 50)
        slider("Brightness", "rgb_brightness", 10, 100, 65)
        slider("Key transparency / opacity", "key_opacity", 10, 100, 55)
        panelButton(body, "Gallery background • Open NEXA app to import") {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
            if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        panelButton(body, "Back to keyboard") { panelMode = "keyboard"; refreshKeyboard() }
        root.addView(android.widget.ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun addInlineSettingsPanel(root: LinearLayout) {
        addPanelHeader(root, "Keyboard settings")
        val scroll = android.widget.ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(2), dp(8), dp(8)) }
        fun toggle(label: String, keyName: String, default: Boolean) {
            val check = android.widget.CheckBox(this).apply {
                text = label; isChecked = prefs.getBoolean(keyName, default); setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(keyName, checked).apply() }
            }
            body.addView(check, LinearLayout.LayoutParams(-1, dp(38)))
        }
        fun action(label: String, onClick: () -> Unit) = panelButton(body, label, onClick)
        action("AI provider / model / API key") { showAiSetupPanel() }
        action("🎨 Theme Studio • RGB / Pink / Transparent") { panelMode = "theme_studio"; refreshKeyboard() }
        action("Stylish Fonts: " + (prefs.getString("unicode_font_style", "Normal") ?: "Normal")) {
            val styles = UnicodeFontMapper.styles
            val current = prefs.getString("unicode_font_style", "Normal") ?: "Normal"
            val next = styles[(styles.indexOf(current).coerceAtLeast(0) + 1) % styles.size]
            prefs.edit().putString("unicode_font_style", next).apply()
            Toast.makeText(this, "Unicode font: $next", Toast.LENGTH_SHORT).show()
            refreshKeyboard()
        }
        action("Typing language: " + (prefs.getString("typing_layout", "English QWERTY") ?: "English QWERTY")) {
            val choices = arrayOf("English QWERTY","Hinglish (Roman)","Kashmiri (Roman)","Hindi Devanagari","Kashmiri Arabic","Kashmiri Devanagari","Urdu Arabic","Punjabi Gurmukhi")
            val current = prefs.getString("typing_layout","English QWERTY") ?: "English QWERTY"
            val next = choices[(choices.indexOf(current).coerceAtLeast(0)+1)%choices.size]
            prefs.edit().putString("typing_layout",next).apply(); refreshKeyboard()
        }
        val longPressLabel = TextView(this).apply {
            text = "Long press for symbols: ${prefs.getInt("symbol_long_press_ms", 240).coerceIn(10, 400)} ms"
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            textSize = 13f
        }
        body.addView(longPressLabel)
        val longPress = android.widget.SeekBar(this).apply {
            max = 390
            progress = prefs.getInt("symbol_long_press_ms", 240).coerceIn(10, 400) - 10
        }
        longPress.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: android.widget.SeekBar?, value: Int, fromUser: Boolean) {
                if (fromUser) {
                    val ms = value + 10
                    prefs.edit().putInt("symbol_long_press_ms", ms).apply()
                    longPressLabel.text = "Long press for symbols: ${ms} ms"
                }
            }
            override fun onStartTrackingTouch(seek: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seek: android.widget.SeekBar?) {}
        })
        body.addView(longPress, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(TextView(this).apply {
            text = "10 ms (fast)  •  240 ms (default)  •  400 ms (slow)"
            textSize = 10f
            setTextColor(if (darkTheme) Color.LTGRAY else Color.DKGRAY)
        })
        action("Theme: " + theme + "  (tap to cycle)") {
            val choices = KeyboardThemeCatalog.names; val next = choices[(choices.indexOf(theme).coerceAtLeast(0)+1)%choices.size]
            prefs.edit().putString("keyboard_theme",next).apply(); refreshKeyboard()
        }
        val height = android.widget.SeekBar(this).apply { max = (maxKeyboardHeight() - 220).coerceAtLeast(0); progress = (currentHeight-220).coerceIn(0, max) }
        body.addView(TextView(this).apply { text = "Keyboard height"; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY) })
        body.addView(height, LinearLayout.LayoutParams(-1, dp(38)))
        height.setOnSeekBarChangeListener(object: android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: android.widget.SeekBar?, value: Int, user: Boolean) { if(user) { currentHeight=(220+value).coerceAtMost(maxKeyboardHeight()); prefs.edit().putInt("keyboard_height",currentHeight).apply() } }
            override fun onStartTrackingTouch(seek: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seek: android.widget.SeekBar?) { refreshKeyboard() }
        })
        toggle("Glide / swipe typing", "glide_typing", true)
        action("Dedicated number row is always enabled") { Toast.makeText(this, "Gboard-style number row is enabled.", Toast.LENGTH_SHORT).show() }
        toggle("Offline autocorrect", "offline_autocorrect", true)
        toggle("Key vibration", "key_haptics", true)
        toggle("Key click sound", "key_sounds", false)
        toggle("Double-space full stop", "double_space_period", true)
        toggle("Learn typing locally", "local_learning_enabled", false)
        toggle("Private typing mode", "incognito_mode", false)
        toggle("Allow online AI (selected text is sent to chosen provider)", "online_translation_consent", false)
        body.addView(TextView(this).apply {
            text = "Toolbar buttons — select exactly what you want shown above the keys."
            textSize = 12f; setTextColor(if (darkTheme) Color.LTGRAY else Color.DKGRAY); setPadding(dp(4),dp(8),dp(4),dp(4))
        })
        val toolbarItems = listOf("emoji" to "Emoji", "clipboard" to "Clipboard", "translate" to "Translate", "ai" to "AI", "settings" to "Settings")
        val selected = (prefs.getString("toolbar_actions","emoji,clipboard,translate,ai,settings") ?: "").split(",").toMutableSet()
        toolbarItems.forEach { (id,label) ->
            val check = android.widget.CheckBox(this).apply {
                text = label; isChecked = id in selected; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(id) else selected.remove(id)
                    val order = toolbarItems.map { it.first }.filter { it in selected }
                    prefs.edit().putString("toolbar_actions",order.joinToString(",")).apply()
                }
            }
            body.addView(check, LinearLayout.LayoutParams(-1, dp(36)))
        }
        action("Done") { panelMode = "keyboard"; refreshKeyboard() }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    private fun addInlineAiPanel(root: LinearLayout) {
        addPanelHeader(root, "NEXA AI assistant")
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8),dp(4),dp(8),dp(4)) }
        val tasks = listOf("Fix grammar","Rewrite naturally","Make concise","Professional tone","Friendly tone","Smart reply","Summarize","Translate to Hinglish")
        val task = android.widget.Spinner(this).apply { adapter = android.widget.ArrayAdapter(this@NexaImeService,android.R.layout.simple_spinner_dropdown_item,tasks) }
        val source = EditText(this).apply {
            hint = "Type or select text"; minLines = 2; maxLines = 3
            setText(aiInputDraft.ifBlank { currentInputConnection?.getSelectedText(0)?.toString().orEmpty() })
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            setBackgroundColor(if (darkTheme) Color.rgb(55,60,72) else Color.WHITE)
            showSoftInputOnFocus = false
            setOnFocusChangeListener { _, hasFocus -> if (hasFocus) aiSourceView = this }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { aiInputDraft = s?.toString().orEmpty() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        aiSourceView = source
        targetInput = InputTarget.AI_PROMPT
        source.requestFocus()
        val result = TextView(this).apply { text = aiResultDraft; textSize = 13f; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY); setPadding(dp(4),dp(5),dp(4),dp(5)) }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val generate = key("Generate",13f,true) {}
        val insert = key("Insert",13f,true) { if (aiResultDraft.isNotBlank()) { currentInputConnection?.commitText(aiResultDraft,1); panelMode="keyboard"; refreshKeyboard() } }
        row.addView(generate,LinearLayout.LayoutParams(0,dp(40),1f)); row.addView(insert,LinearLayout.LayoutParams(0,dp(40),1f))
        generate.setOnClickListener {
            aiInputDraft=source.text.toString().trim()
            if(aiInputDraft.isBlank()) { result.text="Select text or type a prompt first."; return@setOnClickListener }
            if(!prefs.getBoolean("online_translation_consent",false)) { result.text="Open Settings and enable online AI consent first."; return@setOnClickListener }
            val prompts=listOf("Correct grammar and spelling while preserving meaning and tone","Rewrite naturally and clearly","Make concise without losing key information","Rewrite professionally","Rewrite in a warm friendly tone","Write a concise relevant reply","Summarize key points","Translate into everyday Indian Hinglish in Roman script only")
            generate.isEnabled=false; result.text="Generating…"
            worker.execute { val response=write(this,prompts[task.selectedItemPosition],aiInputDraft); main.post {
                aiResultDraft=response.text ?: response.error ?: "Request failed"
                if(isInputViewShown) result.text=aiResultDraft
                generate.isEnabled=true
            } }
        }
        body.addView(task); body.addView(source,LinearLayout.LayoutParams(-1,0,1f)); body.addView(row); body.addView(result,LinearLayout.LayoutParams(-1,0,1f))
        panelButton(body,"Back to keyboard") { panelMode="keyboard"; targetInput = InputTarget.EXTERNAL_HOST; aiSourceView = null; refreshKeyboard() }
        root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        addInternalKeyboard(root)
    }
    private fun addInlineAiSetupPanel(root: LinearLayout) {
        addPanelHeader(root, "NEXA AI setup")
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
        val keyInput = EditText(this).apply {
            hint = "Paste API key here"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            setText(AiConfigStore.read(this@NexaImeService).apiKey)
        }
        val reveal = android.widget.CheckBox(this).apply {
            text = "Show / hide API key"; setTextColor(if (darkTheme) Color.WHITE else Color.DKGRAY)
            setOnCheckedChangeListener { _, show ->
                keyInput.inputType = InputType.TYPE_CLASS_TEXT or if (show) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
                keyInput.setSelection(keyInput.text.length)
            }
        }
        val status = TextView(this).apply { text = "Provider and HTTPS endpoint are detected automatically."; textSize = 12f; setTextColor(if (darkTheme) Color.LTGRAY else Color.DKGRAY) }
        val paste = key("Paste", 13f, true) {
            val clip = clipboardManager.primaryClip
            if (clip != null && clip.itemCount > 0) keyInput.setText(clip.getItemAt(0).coerceToText(this))
            else status.text = "Clipboard is empty."
        }
        val test = key("Test / Check API", 13f, true) {}
        val save = key("Save API", 13f, true) {}
        val clear = key("Clear Key", 13f) { AiConfigStore.clearKey(this); keyInput.setText(""); status.text = "API key cleared." }
        test.setOnClickListener {
            val enteredKey = keyInput.text.toString().trim()
            if (enteredKey.isBlank()) { status.text = "Paste an API key first."; return@setOnClickListener }
            val providerName = AiConfigStore.detectProvider(enteredKey).ifBlank { AiConfigStore.read(this).providerPreset }
            val model = when (providerName) { "Gemini" -> "gemini-2.0-flash"; "Groq" -> "llama-3.3-70b-versatile"; "OpenRouter" -> "openai/gpt-4o-mini"; "Grok" -> "grok-2-latest"; else -> "gpt-4o-mini" }
            val endpoint = AiConfigStore.resolveEndpoint(providerName, enteredKey)
            test.isEnabled = false; status.text = "Testing..."
            worker.execute {
                val result = testProvider(this, providerName, model, endpoint, enteredKey)
                main.post {
                    status.text = result.error ?: "✓ API Key Valid ($providerName • $model)"
                    status.setTextColor(if (result.error == null) Color.rgb(35,160,90) else Color.rgb(210,55,55))
                    AiConfigStore.setLastVerifiedStatus(this, result.error ?: "valid")
                    test.isEnabled = true
                }
            }
        }
        save.setOnClickListener {
            val enteredKey = keyInput.text.toString().trim()
            if (enteredKey.isBlank()) { status.text = "Paste an API key first."; return@setOnClickListener }
            val providerName = AiConfigStore.detectProvider(enteredKey).ifBlank { AiConfigStore.read(this).providerPreset }
            val model = when (providerName) { "Gemini" -> "gemini-2.0-flash"; "Groq" -> "llama-3.3-70b-versatile"; "OpenRouter" -> "openai/gpt-4o-mini"; "Grok" -> "grok-2-latest"; else -> "gpt-4o-mini" }
            AiConfigStore.save(this, providerName, enteredKey, "", model)
            status.text = "Saved securely • $providerName"
        }
        body.addView(keyInput, LinearLayout.LayoutParams(-1, dp(42)))
        body.addView(reveal)
        body.addView(paste, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(test, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(save, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(clear, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(status)
        panelButton(body, "Back to settings") { panelMode = "settings"; refreshKeyboard() }
        root.addView(android.widget.ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    override fun onDestroy() {
        themeAnimator?.cancel()
        clipboardManager.removePrimaryClipChangedListener(clipboardListener)
        worker.shutdown()
        super.onDestroy()
    }
}
