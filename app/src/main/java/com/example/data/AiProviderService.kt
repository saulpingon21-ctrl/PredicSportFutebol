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
import java.util.concurrent.TimeUnit

data class AiNarrativeResponse(
    val text: String,
    val providerUsed: AiProvider,
    val fallbackNote: String? = null
)

/**
 * Multi-provider AI narrative client with automatic fallback chain:
 * Primary chosen provider -> remaining configured providers (Gemini -> Groq -> OpenRouter) -> null (caller uses local Kotlin fallback).
 * Never logs API keys or includes keys in error messages.
 */
class AiProviderService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateNarrativeWithFallback(
        settings: AppSettings,
        prompt: String
    ): AiNarrativeResponse? = withContext(Dispatchers.IO) {
        if (settings.primaryAiProvider == AiProvider.LOCAL) {
            return@withContext null
        }

        val orderedChain = buildList {
            add(settings.primaryAiProvider)
            listOf(AiProvider.GEMINI, AiProvider.GROQ, AiProvider.OPEN_ROUTER).forEach {
                if (it !in this) add(it)
            }
        }

        val failures = mutableListOf<String>()
        for (provider in orderedChain) {
            val resultText = when (provider) {
                AiProvider.GEMINI -> {
                    if (settings.geminiKey.isBlank()) continue
                    callGemini(settings.geminiKey, prompt)
                }
                AiProvider.GROQ -> {
                    if (settings.groqKey.isBlank()) continue
                    callOpenAiCompatible(
                        url = "https://api.groq.com/openai/v1/chat/completions",
                        apiKey = settings.groqKey,
                        model = "llama-3.3-70b-versatile",
                        prompt = prompt
                    )
                }
                AiProvider.OPEN_ROUTER -> {
                    if (settings.openRouterKey.isBlank()) continue
                    callOpenAiCompatible(
                        url = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = settings.openRouterKey,
                        model = "meta-llama/llama-3.3-70b-instruct:free",
                        prompt = prompt,
                        extraHeaders = mapOf(
                            "HTTP-Referer" to "https://predicsport.local",
                            "X-Title" to "PredicSport IA"
                        )
                    )
                }
                AiProvider.LOCAL -> continue
            }

            if (resultText != null && resultText.isNotBlank()) {
                val note = if (failures.isNotEmpty()) {
                    "Respaldo automático activado (${failures.joinToString(" → ")} no disponible). Redactado por ${provider.label}."
                } else null
                return@withContext AiNarrativeResponse(
                    text = resultText.trim(),
                    providerUsed = provider,
                    fallbackNote = note
                )
            } else {
                failures.add(provider.label)
            }
        }
        null
    }

    private fun callGemini(apiKey: String, prompt: String): String? {
        val models = listOf("gemini-2.5-flash", "gemini-2.0-flash")
        val payload = JSONObject().put(
            "contents", JSONArray().put(
                JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", prompt))
                )
            )
        ).toString()

        for (model in models) {
            try {
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${apiKey.trim()}")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    val text = JSONObject(body)
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                    if (!text.isNullOrBlank()) return text
                }
            } catch (_: IOException) {
                return null
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    private fun callOpenAiCompatible(
        url: String,
        apiKey: String,
        model: String,
        prompt: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        return try {
            val payload = JSONObject()
                .put("model", model)
                .put("temperature", 0.3)
                .put(
                    "messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", "Eres un analista deportivo riguroso. Nunca inventes números ni recomiendes apuestas."))
                        .put(JSONObject().put("role", "user").put("content", prompt))
                )
                .toString()

            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                JSONObject(body)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }
}
