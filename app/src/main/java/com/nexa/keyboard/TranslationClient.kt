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
        val config = AiConfigStore.read(context)
        val key = config.apiKey.takeIf { it.isNotBlank() }
            ?: return Result(error = "Add an API key in NEXA settings first.")
        val provider = config.providerPreset
        val model = config.modelName
        val endpoint = config.endpointUrl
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
            val isGemini = endpoint.contains(":generateContent", ignoreCase = true)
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
    val config = AiConfigStore.read(context)
    val key = config.apiKey.takeIf { it.isNotBlank() }
        ?: return TranslationClient.Result(error = "Add an API key in NEXA settings first.")
    val provider = config.providerPreset
    val model = config.modelName
    val endpoint = config.endpointUrl
    if (endpoint.isBlank()) return TranslationClient.Result(error = "Add the provider endpoint in NEXA settings.")
    if (!endpoint.startsWith("https://", ignoreCase = true))
        return TranslationClient.Result(error = "For API-key safety, use an HTTPS provider endpoint.")
    val prompt = "You are NEXA Writing Assistant. Follow this task exactly: $instruction. " +
        "Return only the finished text, with no prefatory explanation or markdown fences unless the task asks for formatting. " +
        "Preserve the user's intended meaning, names and facts. Text:\\n$source"
    return try {
        val isGemini = endpoint.contains(":generateContent", ignoreCase = true)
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

/** Fetches models actually exposed to this API key. */
fun fetchAvailableModels(provider: String, apiKey: String, endpointInput: String = ""): TranslationClient.Result {
    val key = apiKey.trim().ifBlank { return TranslationClient.Result(error = "Paste your API key first.") }
    val endpoint = AiConfigStore.normalizeEndpoint(endpointInput)
    val isGemini = provider == "Gemini" || endpoint.contains(":generateContent", ignoreCase = true)
    val url = when {
        isGemini -> "https://generativelanguage.googleapis.com/v1beta/models?key=" + URLEncoder.encode(key, "UTF-8")
        provider == "OpenAI" -> "https://api.openai.com/v1/models"
        provider == "OpenRouter" -> "https://openrouter.ai/api/v1/models"
        provider == "Groq" -> "https://api.groq.com/openai/v1/models"
        provider == "Grok" -> "https://api.x.ai/v1/models"
        provider == "Custom OpenAI-compatible" -> {
            if (endpoint.isBlank()) return TranslationClient.Result(error = "Enter a custom HTTPS endpoint first.")
            endpoint.replace(Regex("/chat/completions/?$"), "/models")
                .replace(Regex("/completions/?$"), "/models")
                .let { if (it.endsWith("/models")) it else it.trimEnd('/') + "/models" }
        }
        else -> return TranslationClient.Result(error = "Choose a supported provider.")
    }
    return try {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 12000; readTimeout = 20000
            if (!isGemini) setRequestProperty("Authorization", "Bearer $key")
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (status !in 200..299) return TranslationClient.Result(error = when(status) {
            401, 403 -> "API key rejected ($status). Check that the key belongs to the selected provider."
            429 -> "Model list rate limit reached. Wait and try again."
            else -> "Could not load models (HTTP $status). Check provider and API key."
        })
        val json = JSONObject(raw)
        val models = if (isGemini) {
            val list = json.optJSONArray("models") ?: JSONArray()
            (0 until list.length()).mapNotNull { i ->
                val item = list.optJSONObject(i) ?: return@mapNotNull null
                val methods = item.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                val supportsText = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                item.optString("name").removePrefix("models/").takeIf { supportsText && it.isNotBlank() }
            }
        } else {
            val list = json.optJSONArray("data") ?: JSONArray()
            (0 until list.length()).mapNotNull { i ->
                list.optJSONObject(i)?.optString("id")?.takeIf { id ->
                    id.isNotBlank() && when (provider) {
                        "Grok" -> id.startsWith("grok", true)
                        "OpenAI" -> id.startsWith("gpt-", true) || id.startsWith("o1", true) || id.startsWith("o3", true) || id.startsWith("o4", true) || id.startsWith("chatgpt", true)
                        else -> true
                    }
                }
            }
        }.distinct().sorted()
        if (models.isEmpty()) TranslationClient.Result(error = "No text-generation models were returned for this API key.")
        else TranslationClient.Result(text = models.joinToString("\n"))
    } catch (_: Exception) {
        TranslationClient.Result(error = "Could not load models. Check internet and try again.")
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
    val endpoint = AiConfigStore.normalizeEndpoint(endpointInput)
    val key = keyInput.trim().ifBlank { AiConfigStore.read(context).apiKey }
    if (key.isBlank()) return TranslationClient.Result(error = "Enter an API key first.")
    if (endpoint.isBlank()) return TranslationClient.Result(error = "Enter the provider endpoint first.")
    if (!endpoint.startsWith("https://", ignoreCase = true))
        return TranslationClient.Result(error = "For API-key safety, use an HTTPS provider endpoint.")
    return try {
        val isGemini = endpoint.contains(":generateContent", ignoreCase = true)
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
