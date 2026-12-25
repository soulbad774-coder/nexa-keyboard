package com.nexa.keyboard

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.util.Locale

/** Stores word counts only; never stores complete messages or surrounding text. */
object LocalLearning {
    private const val PREFS = "nexa_learning"
    fun record(context: Context, word: String, editor: EditorInfo?) {
        val settings = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("local_learning_enabled", false)) return
        val type = editor?.inputType ?: InputType.TYPE_CLASS_TEXT
        val klass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val privateEditor = (klass == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
             variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
             variation == InputType.TYPE_TEXT_VARIATION_URI)) ||
            (editor?.imeOptions?.and(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0)
        if (privateEditor) return
        val clean = word.lowercase(Locale.ROOT).trim().take(32)
        if (clean.length < 2 || clean.any { !it.isLetter() }) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val count = prefs.getInt(clean, 0)
        prefs.edit().putInt(clean, (count + 1).coerceAtMost(10000)).apply()
    }

    fun topWords(context: Context, limit: Int = 3): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterValues { it is Int }
            .entries.sortedByDescending { it.value as Int }
            .take(limit).map { it.key }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
