package com.example.data

import android.content.Context
import com.example.domain.AiProvider
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * BYOK (Bring-Your-Own-Key) AI ERP Connector storage & HTTP client for Claude, ChatGPT, and Gemini.
 * Zero API keys are hardcoded; keys stay strictly on-device and are wiped on sign-out.
 */
class AiConnectorPrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSelectedProvider(): AiProvider =
        AiProvider.fromWire(prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.wireValue))

    fun setSelectedProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_PROVIDER, provider.wireValue).apply()
    }

    fun getApiKey(provider: AiProvider): String =
        prefs.getString("${KEY_API_PREFIX}${provider.wireValue}", "").orEmpty()

    fun setApiKey(provider: AiProvider, key: String) {
        prefs.edit().putString("${KEY_API_PREFIX}${provider.wireValue}", key.trim()).apply()
    }

    fun getModel(provider: AiProvider): String =
        prefs.getString("${KEY_MODEL_PREFIX}${provider.wireValue}", provider.defaultModel)
            ?.ifBlank { provider.defaultModel } ?: provider.defaultModel

    fun setModel(provider: AiProvider, model: String) {
        prefs.edit().putString("${KEY_MODEL_PREFIX}${provider.wireValue}", model.trim()).apply()
    }

    fun getCallingProviderWire(): String =
        prefs.getString(KEY_CALLING_PROVIDER, "SARVAM_AI").orEmpty().ifBlank { "SARVAM_AI" }

    fun setCallingProviderWire(wire: String) {
        prefs.edit().putString(KEY_CALLING_PROVIDER, wire.trim()).apply()
    }

    fun getCallingExtraSlabs(): Int =
        prefs.getInt(KEY_CALLING_EXTRA_SLABS, 0).coerceIn(0, 20)

    fun setCallingExtraSlabs(slabs: Int) {
        prefs.edit().putInt(KEY_CALLING_EXTRA_SLABS, slabs.coerceIn(0, 20)).apply()
    }

    fun getCallingApiKey(): String =
        prefs.getString(KEY_CALLING_API_KEY, "").orEmpty()

    fun setCallingApiKey(key: String) {
        prefs.edit().putString(KEY_CALLING_API_KEY, key.trim()).apply()
    }

    fun getCallsUsedToday(dateIso: String): Int {
        val savedDate = prefs.getString(KEY_CALLS_DATE, "")
        return if (savedDate == dateIso) prefs.getInt(KEY_CALLS_COUNT, 0) else 0
    }

    fun incrementCallsToday(dateIso: String) {
        val next = getCallsUsedToday(dateIso) + 1
        prefs.edit()
            .putString(KEY_CALLS_DATE, dateIso)
            .putInt(KEY_CALLS_COUNT, next)
            .apply()
    }

    fun clearSecretsOnSignOut() {
        val editor = prefs.edit()
        AiProvider.entries.forEach { editor.remove("${KEY_API_PREFIX}${it.wireValue}") }
        editor.remove(KEY_CALLING_API_KEY)
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "ai_erp_connector_prefs"
        private const val KEY_PROVIDER = "selected_provider"
        private const val KEY_API_PREFIX = "api_key_"
        private const val KEY_MODEL_PREFIX = "model_"
        private const val KEY_CALLING_PROVIDER = "calling_provider"
        private const val KEY_CALLING_EXTRA_SLABS = "calling_extra_slabs"
        private const val KEY_CALLING_API_KEY = "calling_api_key"
        private const val KEY_CALLS_DATE = "calls_date"
        private const val KEY_CALLS_COUNT = "calls_count"
    }
}

object AiErpConnectorClient {

    fun maskKey(raw: String): String {
        val t = raw.trim()
        return when {
            t.isEmpty() -> "Not configured"
            t.length <= 8 -> "••••"
            else -> "${t.take(4)}••••${t.takeLast(4)}"
        }
    }

    suspend fun generateText(
        provider: AiProvider,
        apiKey: String,
        model: String,
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("API key missing for ${provider.displayName}. Save a key or use Copy Prompt.")
            )
        }
        val cleanModel = model.trim().ifBlank { provider.defaultModel }
        runCatching {
            val (urlStr, headers, bodyJson) = when (provider) {
                AiProvider.CLAUDE -> Triple(
                    provider.endpointUrl,
                    mapOf(
                        "x-api-key" to cleanKey,
                        "anthropic-version" to "2023-06-01",
                        "content-type" to "application/json"
                    ),
                    JSONObject().apply {
                        put("model", cleanModel)
                        put("max_tokens", 2048)
                        put("messages", JSONArray().put(JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        }))
                    }.toString()
                )
                AiProvider.CHATGPT -> Triple(
                    provider.endpointUrl,
                    mapOf(
                        "Authorization" to "Bearer $cleanKey",
                        "Content-Type" to "application/json"
                    ),
                    JSONObject().apply {
                        put("model", cleanModel)
                        put("messages", JSONArray().put(JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        }))
                    }.toString()
                )
                AiProvider.GEMINI -> Triple(
                    "${provider.endpointUrl}/$cleanModel:generateContent?key=$cleanKey",
                    mapOf("Content-Type" to "application/json"),
                    JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().apply {
                                put("text", prompt)
                            }))
                        }))
                    }.toString()
                )
            }
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 35_000
                doOutput = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { s -> BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() } }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("${provider.displayName} returned HTTP $code")
            }
            extractText(provider, raw)
        }
    }

    private fun extractText(provider: AiProvider, jsonStr: String): String {
        val root = JSONObject(jsonStr)
        return when (provider) {
            AiProvider.CLAUDE -> root.optJSONArray("content")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            AiProvider.CHATGPT -> root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            AiProvider.GEMINI -> root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
        }.ifBlank { throw IllegalStateException("Empty response from ${provider.displayName}") }
    }
}
