package com.nexa.keyboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object TranslationClient {
    data class Result(val text: String? = null, val error: String? = null)

    fun translate(context: Context, source: String, sourceLanguage: String, learnedWords: List<String> = emptyList()): Result {
        val prefs = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("online_translation_consent", false)) {
            return Result(error = "Online translation is off. Enable it in NEXA settings first.")
        }
        val key = SecretStore.read(context)?.takeIf { it.isNotBlank() }
            ?: return Result(error = "Add an API key in NEXA settings first.")
        val provider = prefs.getString("ai_provider", "Gemini") ?: "Gemini"
        val model = prefs.getString("ai_model", if (provider == "Gemini") "gemini-2.0-flash" else "gpt-4o-mini")
            ?: "gemini-2.0-flash"
        val endpoint = prefs.getString("ai_endpoint", "")?.trim().orEmpty()
        if (endpoint.isBlank()) return Result(error = "Add the provider endpoint in NEXA settings.")
        if (!endpoint.startsWith("https://", ignoreCase = true))
            return Result(error = "For API-key safety, use an HTTPS provider endpoint.")
        val lang = if (sourceLanguage == "Kashmiri") "Kashmiri" else "English"
        val prompt = "Translate the following $lang text into natural everyday Indian Hinglish. " +
            "Return ONLY the Hinglish translation in Roman script. Do not include the source text, " +
            "English explanation, Urdu script, Kashmiri script, labels, quotes, or notes. " +
            "Preserve names, numbers, emojis, and the speaker's casual tone. " +
            "The user's frequently used words are: " + learnedWords.take(30).joinToString(", ") +
            ". Prefer these familiar words naturally when they fit the meaning; never force them or change meaning. Text: " + source
        return try {
            val isGemini = provider == "Gemini"
            val urlText = if (isGemini) {
                val base = endpoint.replace("{model}", model)
                (if (base.contains("?")) "$base&key=" else "$base?key=") + URLEncoder.encode(key, "UTF-8")
            } else endpoint
            val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (!isGemini) setRequestProperty("Authorization", "Bearer $key")
            }
            val body = if (isGemini) {
                JSONObject().put("contents", JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )).toString()
            } else {
                JSONObject().put("model", model)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                    .put("temperature", 0.2).toString()
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            connection.disconnect()
            if (status !in 200..299) return Result(error = when (status) {
                401, 403 -> "Authentication failed ($status). The key may be invalid, revoked, restricted, or from a different provider than this endpoint. Match the key issuer, endpoint and model."
                429 -> "API quota or rate limit reached (429). Check billing and usage limits in the selected provider dashboard."
                404 -> "Endpoint or model not found (404). Check the provider URL and exact model ID."
                else -> "Provider error ($status). Check endpoint, model and API key."
            })
            val json = JSONObject(response)
            val output = if (isGemini) {
                json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            } else {
                json.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
            }.trim().trim('"', '\u0060')
            if (output.isBlank()) Result(error = "The provider returned an empty translation.")
            else if (output.any { it.isLetter() && it.code > 127 })
                Result(error = "The provider did not return Roman Hinglish. Try another model or provider.")
            else Result(text = output)
        } catch (e: Exception) {
            Result(error = "Translation failed: check internet, endpoint and provider settings.")
        }
    }
}


/** Provider-backed writing actions. Requires the same explicit online consent as translation. */
fun write(context: Context, instruction: String, source: String): TranslationClient.Result {
    val prefs = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
    if (!prefs.getBoolean("online_translation_consent", false))
        return TranslationClient.Result(error = "Online AI is off. Enable the consent switch in NEXA settings first.")
    val key = SecretStore.read(context)?.takeIf { it.isNotBlank() }
        ?: return TranslationClient.Result(error = "Add an API key in NEXA settings first.")
    val provider = prefs.getString("ai_provider", "Gemini") ?: "Gemini"
    val model = prefs.getString("ai_model", if (provider == "Gemini") "gemini-2.0-flash" else "gpt-4o-mini") ?: "gemini-2.0-flash"
    val endpoint = prefs.getString("ai_endpoint", "")?.trim().orEmpty()
    if (endpoint.isBlank()) return TranslationClient.Result(error = "Add the provider endpoint in NEXA settings.")
    if (!endpoint.startsWith("https://", ignoreCase = true))
        return TranslationClient.Result(error = "For API-key safety, use an HTTPS provider endpoint.")
    val prompt = "You are NEXA Writing Assistant. Follow this task exactly: $instruction. " +
        "Return only the finished text, with no prefatory explanation or markdown fences unless the task asks for formatting. " +
        "Preserve the user's intended meaning, names and facts. Text:\\n$source"
    return try {
        val isGemini = provider == "Gemini"
        val urlText = if (isGemini) {
            val base = endpoint.replace("{model}", model)
            (if (base.contains("?")) "$base&key=" else "$base?key=") + URLEncoder.encode(key, "UTF-8")
        } else endpoint
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 45000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            if (!isGemini) setRequestProperty("Authorization", "Bearer $key")
        }
        val body = if (isGemini) JSONObject().put("contents", JSONArray().put(
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        )).toString() else JSONObject().put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("temperature", 0.3).toString()
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        connection.disconnect()
        if (status !in 200..299) TranslationClient.Result(error = when (status) {
            401, 403 -> "Authentication failed ($status). The key may be invalid, revoked, restricted, or issued by another provider. Match key issuer, endpoint and model."
            429 -> "AI rate limit reached (429). Check provider usage and billing."
            404 -> "Endpoint or model not found (404). Check the provider URL and model ID."
            else -> "Provider error ($status). Check endpoint, model and API key."
        })
        else {
            val json = JSONObject(response)
            val output = if (isGemini) json.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            else json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            val clean = output.trim()
            when {
                clean.isBlank() -> TranslationClient.Result(error = "The provider returned an empty response.")
                instruction.contains("Hinglish", ignoreCase = true) &&
                    instruction.contains("Roman script", ignoreCase = true) &&
                    clean.any { it.isLetter() && it.code > 127 } ->
                    TranslationClient.Result(error = "The provider did not return Roman Hinglish. Try another model or provider.")
                else -> TranslationClient.Result(text = clean.take(20000))
            }
        }
    } catch (_: Exception) {
        TranslationClient.Result(error = "AI request failed. Check your internet, endpoint, API key and model.")
    }
}

/** Makes a minimal authenticated request using the values currently shown in AI setup. */
fun testProvider(
    context: Context,
    provider: String,
    modelInput: String,
    endpointInput: String,
    keyInput: String
): TranslationClient.Result {
    val model = modelInput.trim().ifBlank { if (provider == "Gemini") "gemini-2.0-flash" else "gpt-4o-mini" }
    val endpoint = endpointInput.trim()
    val key = keyInput.trim().ifBlank { SecretStore.read(context).orEmpty() }
    if (key.isBlank()) return TranslationClient.Result(error = "Enter an API key first.")
    if (endpoint.isBlank()) return TranslationClient.Result(error = "Enter the provider endpoint first.")
    if (!endpoint.startsWith("https://", ignoreCase = true))
        return TranslationClient.Result(error = "For API-key safety, use an HTTPS provider endpoint.")
    return try {
        val isGemini = provider == "Gemini"
        val urlText = if (isGemini) {
            val base = endpoint.replace("{model}", model)
            (if (base.contains("?")) "$base&key=" else "$base?key=") + URLEncoder.encode(key, "UTF-8")
        } else endpoint
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            if (!isGemini) setRequestProperty("Authorization", "Bearer $key")
        }
        val body = if (isGemini) JSONObject().put("contents", JSONArray().put(
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply with exactly: NEXA_OK")))
        )).toString() else JSONObject().put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with exactly: NEXA_OK")))
            .put("max_tokens", 12).toString()
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (status in 200..299) TranslationClient.Result(text = "Connection successful. Provider returned a valid response.")
        else {
            val detail = try {
                val json = JSONObject(response)
                json.optJSONObject("error")?.optString("message")
                    ?: json.optString("message").takeIf { it.isNotBlank() }
            } catch (_: Exception) { null }
            TranslationClient.Result(error = when (status) {
                401, 403 -> "Authentication failed ($status). The key may be invalid, revoked, restricted, or from a different provider than this endpoint. Example: an xAI key must use api.x.ai; an OpenAI key must use api.openai.com. Check the key issuer, endpoint and account permissions."
                404 -> "Endpoint or model not found (404). Check the URL and model name."
                429 -> "Rate limit or quota reached (429). Check provider usage and billing."
                else -> "Provider returned HTTP $status" + (detail?.let { ": " + it.take(220) } ?: ". Check endpoint, model and key.")
            })
        }
    } catch (_: Exception) {
        TranslationClient.Result(error = "Connection test failed. Check internet, endpoint and model.")
    }
}
