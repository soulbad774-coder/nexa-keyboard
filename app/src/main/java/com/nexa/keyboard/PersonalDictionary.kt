package com.nexa.keyboard

import android.content.Context
import java.util.Locale

/** Small user-managed local dictionary. Words never leave the device. */
object PersonalDictionary {
    private const val PREFS = "nexa_personal_dictionary"

    fun add(context: Context, raw: String): Boolean {
        val word = raw.trim().take(40)
        if (word.length !in 2..40 || word.any { !it.isLetter() && it != '\'' && it != '-' }) return false
        val normalized = word.lowercase(Locale.ROOT)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val words = prefs.getStringSet("words", emptySet()).orEmpty().toMutableSet()
        words.add(normalized)
        prefs.edit().putStringSet("words", words).apply()
        return true
    }

    fun all(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet("words", emptySet()).orEmpty().toList().sorted()

    fun remove(context: Context, word: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val words = prefs.getStringSet("words", emptySet()).orEmpty().toMutableSet()
        words.remove(word.lowercase(Locale.ROOT))
        prefs.edit().putStringSet("words", words).apply()
    }
}
