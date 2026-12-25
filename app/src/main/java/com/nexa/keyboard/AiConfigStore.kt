package com.nexa.keyboard

import android.content.Context

/**
 * Single read/write facade for provider configuration.
 * API credentials remain encrypted by SecretStore and are never copied into preferences.
 */
object AiConfigStore {
    data class Config(
        val providerPreset: String,
        val apiKey: String,
        val endpointUrl: String,
        val modelName: String,
        val lastVerifiedStatus: String
    )

    private const val PREFS = "nexa_settings"

    fun read(context: Context): Config {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedProvider = prefs.getString("ai_provider", "Gemini")?.trim().orEmpty().ifBlank { "Gemini" }
        val key = SecretStore.read(context)?.trim().orEmpty()
        val provider = detectProvider(key).ifBlank { storedProvider }
        val storedModel = prefs.getString("ai_model", "").orEmpty().trim()
        val model = if (provider != storedProvider || storedModel.isBlank()) defaultModel(provider) else storedModel
        return Config(
            providerPreset = provider,
            apiKey = key,
            endpointUrl = resolveEndpoint(provider, key, prefs.getString("ai_endpoint", "").orEmpty()),
            modelName = model,
            lastVerifiedStatus = prefs.getString("ai_last_verified_status", "").orEmpty()
        )
    }

    fun save(
        context: Context,
        providerPreset: String,
        apiKey: String,
        endpointUrl: String,
        modelName: String,
        lastVerifiedStatus: String? = null
    ) {
        val detected = detectProvider(apiKey).ifBlank { providerPreset.trim().ifBlank { "Gemini" } }
        val provider = detected
        val endpoint = resolveEndpoint(provider, apiKey.trim(), endpointUrl)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("ai_provider", provider)
            .putString("ai_endpoint", endpoint)
            .putString("ai_model", modelName.trim().ifBlank { defaultModel(provider) })
            .apply()
        if (apiKey.isNotBlank()) SecretStore.save(context, apiKey.trim())
        if (lastVerifiedStatus != null) prefs.edit().putString("ai_last_verified_status", lastVerifiedStatus).apply()
    }

    fun setLastVerifiedStatus(context: Context, status: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("ai_last_verified_status", status.take(240)).apply()
    }

    fun clearKey(context: Context) {
        SecretStore.save(context, "")
        setLastVerifiedStatus(context, "API key removed")
    }

    fun detectProvider(key: String): String = when {
        key.startsWith("AIza") -> "Gemini"
        key.startsWith("sk-or-") -> "OpenRouter"
        key.startsWith("gsk_") -> "Groq"
        key.startsWith("xai-") -> "Grok"
        key.startsWith("sk-") -> "OpenAI"
        else -> ""
    }

    fun resolveEndpoint(provider: String, key: String, manual: String = ""): String {
        val detected = detectProvider(key).ifBlank { provider }
        val explicit = normalizeEndpoint(manual)
        if (explicit.isNotBlank()) return explicit
        return when (detected) {
            "Gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
            "OpenRouter" -> "https://openrouter.ai/api/v1/chat/completions"
            "Groq" -> "https://api.groq.com/openai/v1/chat/completions"
            "Grok" -> "https://api.x.ai/v1/chat/completions"
            "OpenAI" -> "https://api.openai.com/v1/chat/completions"
            else -> ""
        }
    }

    fun normalizeEndpoint(raw: String): String {
        val value = raw.trim()
        if (value.isBlank()) return ""
        val withScheme = if (value.startsWith("https://", true) || value.startsWith("http://", true)) value else "https://$value"
        return withScheme.trimEnd('/')
    }

    private fun defaultModel(provider: String): String = when (provider) {
        "Gemini" -> "gemini-2.0-flash"
        "Groq" -> "llama-3.3-70b-versatile"
        "OpenRouter" -> "openai/gpt-4o-mini"
        "Grok" -> "grok-2-latest"
        else -> "gpt-4o-mini"
    }
}
