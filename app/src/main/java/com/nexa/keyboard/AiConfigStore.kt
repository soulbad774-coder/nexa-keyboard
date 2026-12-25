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
        val provider = prefs.getString("ai_provider", "Gemini")?.trim().orEmpty().ifBlank { "Gemini" }
        return Config(
            providerPreset = provider,
            apiKey = SecretStore.read(context)?.trim().orEmpty(),
            endpointUrl = normalizeEndpoint(prefs.getString("ai_endpoint", "").orEmpty()),
            modelName = prefs.getString("ai_model", defaultModel(provider))?.trim().orEmpty().ifBlank { defaultModel(provider) },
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
        val provider = providerPreset.trim().ifBlank { "Gemini" }
        val endpoint = normalizeEndpoint(endpointUrl)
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
