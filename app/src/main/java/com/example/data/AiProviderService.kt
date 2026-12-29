package com.example.data

import com.example.model.AiProvider
import com.example.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AiNarrativeResponse(
    val text: String,
    val providerUsed: AiProvider,
    val modelUsed: String,
    val diagnosticLine: String? = null
)

data class AiProviderAttemptResult(
    val text: String? = null,
    val modelUsed: String? = null,
    val errorDetail: String? = null
)

data class AiFallbackResult(
    val response: AiNarrativeResponse?,
    val diagnosticLine: String?
)

data class AiConnectionTestResult(
    val isSuccess: Boolean,
    val summary: String
)

/**
 * Multi-provider AI client with full HTTP diagnostics and automatic model/provider cascade.
 * Supports:
 * - Gemini new "AQ." keys AND classic "AIza" keys (sent in both x-goog-api-key header and ?key= query param)
 * - Groq "gsk_" keys (llama-3.3-70b-versatile -> openai/gpt-oss-120b -> llama-3.1-8b-instant)
 * - OpenRouter "sk-or-..." keys (openrouter/free -> meta-llama/llama-3.3-70b-instruct:free)
 *
 * All calls run on Dispatchers.IO with 20s timeouts. API keys are never echoed in logs or error messages.
 */
class AiProviderService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastWinningModel: String? = null

    fun clearCache() {
        lastWinningModel = null
    }

    suspend fun generateNarrativeWithDiagnostics(
        settings: AppSettings,
        systemInstruction: String,
        userPrompt: String
    ): AiFallbackResult = withContext(Dispatchers.IO) {
        if (settings.primaryAiProvider == AiProvider.LOCAL) {
            return@withContext AiFallbackResult(response = null, diagnosticLine = null)
        }

        // Default order: Gemini -> Groq -> OpenRouter, honoring explicit primary selection first.
        val chain = buildList {
            add(settings.primaryAiProvider)
            listOf(AiProvider.GEMINI, AiProvider.GROQ, AiProvider.OPEN_ROUTER).forEach {
                if (it !in this) add(it)
            }
        }

        val diagnostics = mutableListOf<String>()
        var triedAny = false

        for (provider in chain) {
            val attempt = when (provider) {
                AiProvider.GEMINI -> {
                    val key = settings.geminiKey.trim()
                    if (key.isEmpty()) continue
                    triedAny = true
                    callGeminiCascade(key, systemInstruction, userPrompt)
                }
                AiProvider.GROQ -> {
                    val key = settings.groqKey.trim()
                    if (key.isEmpty()) continue
                    triedAny = true
                    callGroqCascade(key, systemInstruction, userPrompt)
                }
                AiProvider.OPEN_ROUTER -> {
                    val key = settings.openRouterKey.trim()
                    if (key.isEmpty()) continue
                    triedAny = true
                    callOpenRouterCascade(key, systemInstruction, userPrompt)
                }
                AiProvider.LOCAL -> continue
            }

            if (!attempt.text.isNullOrBlank()) {
                lastWinningModel = attempt.modelUsed
                val fallbackNote = if (diagnostics.isNotEmpty()) {
                    diagnostics.joinToString(" · ")
                } else null
                return@withContext AiFallbackResult(
                    response = AiNarrativeResponse(
                        text = attempt.text.trim(),
                        providerUsed = provider,
                        modelUsed = attempt.modelUsed.orEmpty(),
                        diagnosticLine = fallbackNote
                    ),
                    diagnosticLine = fallbackNote
                )
            } else {
                diagnostics.add("${provider.label}: ${attempt.errorDetail ?: "sin respuesta"}")
            }
        }

        val finalDiagnostic = when {
            !triedAny -> "Sin claves IA configuradas en Ajustes."
            diagnostics.isNotEmpty() -> diagnostics.joinToString(" · ")
            else -> "Ningún proveedor IA devolvió respuesta."
        }
        AiFallbackResult(response = null, diagnosticLine = finalDiagnostic)
    }

    suspend fun testConnection(
        geminiKey: String,
        groqKey: String,
        openRouterKey: String
    ): AiConnectionTestResult = withContext(Dispatchers.IO) {
        val sys = "Responde únicamente con la palabra: OK"
        val user = "Prueba de conexión"
        val lines = mutableListOf<String>()
        var anyOk = false

        val gKey = geminiKey.trim()
        if (gKey.isNotEmpty()) {
            val res = callGeminiCascade(gKey, sys, user)
            if (!res.text.isNullOrBlank()) {
                anyOk = true
                lines.add("✓ Gemini OK (${res.modelUsed})")
            } else {
                lines.add("✗ Gemini: ${res.errorDetail ?: "error desconocido"}")
            }
        }

        val grKey = groqKey.trim()
        if (grKey.isNotEmpty()) {
            val res = callGroqCascade(grKey, sys, user)
            if (!res.text.isNullOrBlank()) {
                anyOk = true
                lines.add("✓ Groq OK (${res.modelUsed})")
            } else {
                lines.add("✗ Groq: ${res.errorDetail ?: "error desconocido"}")
            }
        }

        val orKey = openRouterKey.trim()
        if (orKey.isNotEmpty()) {
            val res = callOpenRouterCascade(orKey, sys, user)
            if (!res.text.isNullOrBlank()) {
                anyOk = true
                lines.add("✓ OpenRouter OK (${res.modelUsed})")
            } else {
                lines.add("✗ OpenRouter: ${res.errorDetail ?: "error desconocido"}")
            }
        }

        if (lines.isEmpty()) {
            return@withContext AiConnectionTestResult(
                isSuccess = false,
                summary = "Introduce al menos una clave (Gemini AQ./AIza, Groq gsk_ o OpenRouter sk-or-) para probar."
            )
        }
        AiConnectionTestResult(isSuccess = anyOk, summary = lines.joinToString("\n"))
    }

    private fun callGeminiCascade(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String
    ): AiProviderAttemptResult {
        val models = listOf(
            "gemini-2.5-flash",
            "gemini-2.0-flash",
            "gemini-1.5-flash",
            "gemini-flash-latest"
        )
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            .put(
                "generationConfig",
                JSONObject().put("temperature", 0.3)
            )
            .toString()

        var lastError = "sin respuesta"
        for (model in models) {
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey"
                val req = Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(JSON_MEDIA))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val text = parseGeminiText(rawBody)
                        if (!text.isNullOrBlank()) {
                            return AiProviderAttemptResult(text = text, modelUsed = model)
                        }
                        lastError = "HTTP ${resp.code} (respuesta vacía en $model)"
                    } else {
                        val detail = extractErrorMessage(rawBody, apiKey)
                        lastError = "HTTP ${resp.code} ($detail)"
                        // Stop cascading immediately on auth/key rejection except 400/404 model issues
                        if (resp.code == 401 || resp.code == 403) {
                            return AiProviderAttemptResult(errorDetail = lastError)
                        }
                        if (resp.code == 429) {
                            return AiProviderAttemptResult(errorDetail = lastError)
                        }
                    }
                }
            } catch (e: IOException) {
                return AiProviderAttemptResult(errorDetail = "Red/timeout (${sanitize(e.localizedMessage ?: "sin conexión", apiKey)})")
            } catch (e: Exception) {
                lastError = sanitize(e.localizedMessage ?: "error inesperado", apiKey)
            }
        }
        return AiProviderAttemptResult(errorDetail = lastError)
    }

    private fun callGroqCascade(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String
    ): AiProviderAttemptResult {
        val models = listOf(
            "llama-3.3-70b-versatile",
            "openai/gpt-oss-120b",
            "llama-3.1-8b-instant"
        )
        return callOpenAiCompatibleCascade(
            url = "https://api.groq.com/openai/v1/chat/completions",
            apiKey = apiKey,
            models = models,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            extraHeaders = emptyMap()
        )
    }

    private fun callOpenRouterCascade(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String
    ): AiProviderAttemptResult {
        val models = listOf(
            "openrouter/free",
            "meta-llama/llama-3.3-70b-instruct:free"
        )
        return callOpenAiCompatibleCascade(
            url = "https://openrouter.ai/api/v1/chat/completions",
            apiKey = apiKey,
            models = models,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            extraHeaders = mapOf(
                "HTTP-Referer" to "https://predicsport.local",
                "X-Title" to "PredicSport IA"
            )
        )
    }

    private fun callOpenAiCompatibleCascade(
        url: String,
        apiKey: String,
        models: List<String>,
        systemInstruction: String,
        userPrompt: String,
        extraHeaders: Map<String, String>
    ): AiProviderAttemptResult {
        var lastError = "sin respuesta"
        for (model in models) {
            try {
                val payload = JSONObject()
                    .put("model", model)
                    .put("temperature", 0.3)
                    .put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", systemInstruction))
                            .put(JSONObject().put("role", "user").put("content", userPrompt))
                    )
                    .toString()

                val builder = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $apiKey")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(JSON_MEDIA))
                extraHeaders.forEach { (k, v) -> builder.header(k, v) }

                client.newCall(builder.build()).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val text = JSONObject(rawBody)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                        if (!text.isNullOrBlank()) {
                            return AiProviderAttemptResult(text = text, modelUsed = model)
                        }
                        lastError = "HTTP ${resp.code} (respuesta vacía en $model)"
                    } else {
                        val detail = extractErrorMessage(rawBody, apiKey)
                        lastError = "HTTP ${resp.code} ($detail)"
                        if (resp.code == 401 || resp.code == 403 || resp.code == 429) {
                            return AiProviderAttemptResult(errorDetail = lastError)
                        }
                    }
                }
            } catch (e: IOException) {
                return AiProviderAttemptResult(errorDetail = "Red/timeout (${sanitize(e.localizedMessage ?: "sin conexión", apiKey)})")
            } catch (e: Exception) {
                lastError = sanitize(e.localizedMessage ?: "error inesperado", apiKey)
            }
        }
        return AiProviderAttemptResult(errorDetail = lastError)
    }

    private fun parseGeminiText(rawJson: String): String? {
        return try {
            val candidates = JSONObject(rawJson).optJSONArray("candidates") ?: return null
            val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (t.isNotBlank()) {
                    if (sb.isNotEmpty()) sb.append('\n')
                    sb.append(t)
                }
            }
            sb.toString().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorMessage(rawBody: String, secretKey: String): String {
        val raw = try {
            val obj = JSONObject(rawBody)
            when {
                obj.has("error") -> {
                    val err = obj.opt("error")
                    if (err is JSONObject) err.optString("message").ifBlank { err.optString("status") }
                    else err?.toString().orEmpty()
                }
                obj.has("message") -> obj.optString("message")
                else -> rawBody.take(140)
            }
        } catch (_: Exception) {
            rawBody.take(140)
        }
        return sanitize(raw.ifBlank { "sin detalle" }, secretKey).take(140)
    }

    private fun sanitize(text: String, secretKey: String): String {
        val clean = if (secretKey.length >= 6) text.replace(secretKey, "***") else text
        return clean.replace(Regex("\\s+"), " ").trim()
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
