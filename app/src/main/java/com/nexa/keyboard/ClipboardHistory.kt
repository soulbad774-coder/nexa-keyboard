package com.nexa.keyboard

import android.content.Context
import org.json.JSONArray

/** Local-only clipboard history, captured only while the IME is visible. */
object ClipboardHistory {
    private const val PREFS = "nexa_clipboard_history"
    private const val KEY_ITEMS = "items"
    private const val LIMIT = 500
    private const val MAX_LENGTH = 2000

    @Synchronized
    fun add(context: Context, raw: String) {
        val value = raw.trim()
        if (value.isBlank() || value.length > MAX_LENGTH || looksSensitive(value)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = ArrayList<String>()
        next.add(value)
        decode(prefs.getString(KEY_ITEMS, "[]")).filterTo(next) { it != value }
        val json = JSONArray()
        next.take(LIMIT).forEach { json.put(it) }
        prefs.edit().putString(KEY_ITEMS, json.toString()).apply()
    }

    @Synchronized
    fun all(context: Context): List<String> =
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, "[]"))

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply()
    }

    private fun decode(raw: String?): List<String> {
        return try {
            val json = JSONArray(raw ?: "[]")
            (0 until json.length()).mapNotNull { index ->
                json.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun looksSensitive(value: String): Boolean {
        val text = value.lowercase()
        val patterns = listOf(
            Regex("\\b\\d{4,8}\\b"),
            Regex("\\b(password|passwd|passcode|otp|verification code|cvv|pin)\\b"),
            Regex("\\b[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}\\b"),
            Regex("\\b(?:\\d[ -]*?){13,19}\\b")
        )
        return patterns.any { it.containsMatchIn(text) }
    }
}
