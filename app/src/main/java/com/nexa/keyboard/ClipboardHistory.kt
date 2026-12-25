package com.nexa.keyboard

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Local-only clipboard history. Unpinned items expire after seven days. */
object ClipboardHistory {
    data class Entry(val text: String, val pinned: Boolean, val createdAt: Long, val imagePath: String? = null)
    private const val PREFS = "nexa_clipboard_history"
    private const val KEY_ITEMS = "items"
    private const val LIMIT = 500
    private const val MAX_LENGTH = 2000
    private const val EXPIRY_MS = 7L * 24 * 60 * 60 * 1000

    @Synchronized
    fun add(context: Context, raw: String) {
        val value = raw.trim()
        if (value.isBlank() || value.length > MAX_LENGTH || looksSensitive(value)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val next = decode(prefs.getString(KEY_ITEMS, "[]")).filter { it.text != value }.toMutableList()
        next.add(0, Entry(value, false, now))
        save(prefs, next.sortedByDescending { it.createdAt }.take(LIMIT))
    }


    @Synchronized
    fun addImage(context: Context, uri: Uri) {
        try {
            val folder = File(context.filesDir, "clipboard_images").apply { mkdirs() }
            val target = File(folder, "clip_${System.currentTimeMillis()}.png")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = context.contentResolver.openInputStream(uri) ?: return
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return
            target.outputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) }
            bitmap.recycle()
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val entries = decode(prefs.getString(KEY_ITEMS, "[]")).toMutableList()
            entries.add(0, Entry("Screenshot", false, System.currentTimeMillis(), target.absolutePath))
            val kept = entries.sortedByDescending { it.createdAt }.take(LIMIT)
            val keptPaths = kept.mapNotNull { it.imagePath }.toSet()
            entries.mapNotNull { it.imagePath }.filterNot { it in keptPaths }.forEach { File(it).delete() }
            save(prefs, kept)
        } catch (_: Exception) { }
    }

    @Synchronized
    fun all(context: Context): List<Entry> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val entries = decode(prefs.getString(KEY_ITEMS, "[]"))
        val valid = entries.filter { it.pinned || now - it.createdAt < EXPIRY_MS }
        if (valid.size != entries.size) {
            (entries - valid.toSet()).mapNotNull { it.imagePath }.forEach { File(it).delete() }
            save(prefs, valid)
        }
        return valid.sortedWith(compareByDescending<Entry> { it.pinned }.thenByDescending { it.createdAt })
    }

    @Synchronized
    fun togglePinned(context: Context, text: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entries = decode(prefs.getString(KEY_ITEMS, "[]")).map {
            if (it.text == text) it.copy(pinned = !it.pinned) else it
        }
        save(prefs, entries)
        return entries.firstOrNull { it.text == text }?.pinned ?: false
    }

    @Synchronized
    fun clear(context: Context) {
        all(context).mapNotNull { it.imagePath }.forEach { File(it).delete() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply()
    }

    private fun save(prefs: android.content.SharedPreferences, entries: List<Entry>) {
        val json = JSONArray()
        entries.take(LIMIT).forEach { entry ->
            json.put(JSONObject().put("text", entry.text).put("pinned", entry.pinned).put("createdAt", entry.createdAt).put("imagePath", entry.imagePath ?: JSONObject.NULL))
        }
        prefs.edit().putString(KEY_ITEMS, json.toString()).apply()
    }

    private fun decode(raw: String?): List<Entry> {
        return try {
            val json = JSONArray(raw ?: "[]")
            (0 until json.length()).mapNotNull { index ->
                val item = json.opt(index)
                when (item) {
                    is JSONObject -> item.optString("text").takeIf { it.isNotBlank() }?.let {
                        Entry(it, item.optBoolean("pinned", false), item.optLong("createdAt", System.currentTimeMillis()), item.optString("imagePath").takeIf { path -> path.isNotBlank() && path != "null" })
                    }
                    is String -> item.takeIf { it.isNotBlank() }?.let { Entry(it, false, System.currentTimeMillis()) }
                    else -> null
                }
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun looksSensitive(value: String): Boolean {
        val text = value.lowercase()
        val patterns = listOf(
            // Numeric OTPs are filtered when nearby text identifies them as codes.
            Regex("\\b(otp|one[- ]time password|verification code|security code|passcode|cvv|pin)\\b.{0,24}\\b\\d{4,8}\\b", RegexOption.IGNORE_CASE),
            Regex("\\b\\d{4,8}\\b.{0,24}\\b(otp|one[- ]time password|verification code|security code)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(password|passwd|passcode|otp|verification code|cvv|pin)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:\\d[ -]*?){13,19}\\b")
        )
        return patterns.any { it.containsMatchIn(text) }
    }
}
