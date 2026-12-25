package com.nexa.keyboard

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.util.Locale

/** Stores only local word counters, never complete messages or surrounding text. */
object LocalLearning {
    private const val PREFS = "nexa_learning"
    fun record(context: Context, word: String, editor: EditorInfo?) {
        val settings = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("local_learning_enabled", false)) return
        val type = editor?.inputType ?: InputType.TYPE_CLASS_TEXT
        val klass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val noLearning = ((editor?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val privateEditor = noLearning ||
            (klass == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                 variation == InputType.TYPE_TEXT_VARIATION_URI)) ||
            (klass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (privateEditor) return
        val clean = word.lowercase(Locale.ROOT).trim().take(32)
        if (clean.length !in 2..32 || clean.any { !it.isLetter() }) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(clean, (prefs.getInt(clean, 0) + 1).coerceAtMost(10000)).apply()
    }
    fun topWords(context: Context, limit: Int = 3): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterValues { it is Int }
            .entries.sortedByDescending { it.value as Int }
            .take(limit).map { it.key }
    fun suggestions(context: Context, prefix: String, previousWord: String, limit: Int = 3): List<String> {
        val common = mapOf(
            "i" to listOf("am", "will", "think", "know", "have"),
            "you" to listOf("are", "can", "will", "have", "know"),
            "are" to listOf("you", "we", "they", "coming", "there"),
            "how" to listOf("are", "is", "was", "about"),
            "what" to listOf("is", "are", "do", "about"),
            "thank" to listOf("you", "you so much"),
            "good" to listOf("morning", "night", "luck", "work"),
            "see" to listOf("you", "this", "that"),
            "will" to listOf("be", "do", "come", "try"),
            "to" to listOf("the", "be", "do", "go"),
            "the" to listOf("best", "same", "first", "next")
        )
        val p = prefix.lowercase(Locale.ROOT)
        val contextWords = common[previousWord.lowercase(Locale.ROOT)].orEmpty()
        val learned = if (context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE).getBoolean("local_learning_enabled", false)) topWords(context, 50) else emptyList()
        return (contextWords + learned + listOf("the", "you", "and", "is", "to", "for", "that", "with"))
            .distinct().filter { it.startsWith(p) && it != p }.take(limit)
    }
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
