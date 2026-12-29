package com.example.data

import com.example.model.DataSourceType
import com.example.model.OpenPlayBacktestSummary
import com.example.model.OpenPlayReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Source D: OpenPlay (historical & advanced xG / backtesting).
 * Never downloads Parquet files automatically on mobile; only inspects GitHub releases metadata
 * and parses user-imported local CSV/JSON files for backtesting.
 */
class OpenPlayService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchReleasesMetadata(): ApiResult<List<OpenPlayReleaseInfo>> = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/nlbair/openplay/releases"
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "PredicSportIA/1.0")
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 404) {
                        "Repositorio nlbair/openplay no encontrado o privado en GitHub (HTTP 404). Puedes importar CSV/JSON local."
                    } else {
                        "HTTP ${resp.code} al consultar releases de OpenPlay."
                    }
                    return@withContext ApiResult.Error(hint, httpCode = resp.code)
                }
                val body = resp.body?.string().orEmpty()
                val arr = JSONArray(body)
                val out = mutableListOf<OpenPlayReleaseInfo>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val assets = obj.optJSONArray("assets")
                    val assetNames = if (assets != null) {
                        (0 until assets.length()).mapNotNull { assets.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) }
                    } else emptyList()
                    out.add(
                        OpenPlayReleaseInfo(
                            tagName = obj.optString("tag_name", "—"),
                            name = obj.optString("name").ifBlank { obj.optString("tag_name", "Release") },
                            publishedAt = obj.optString("published_at", "").take(10),
                            assetNames = assetNames
                        )
                    )
                }
                ApiResult.Success(out, sourceLabel = DataSourceType.OPEN_PLAY.label)
            }
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión al consultar OpenPlay: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error al leer metadatos de OpenPlay: ${e.localizedMessage ?: "formato inválido"}")
        }
    }

    /**
     * Parses a user-imported local CSV or JSON file derived from OpenPlay for offline backtesting summary.
     */
    fun parseLocalBacktestFile(fileName: String, content: String): Result<OpenPlayBacktestSummary> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("El archivo está vacío."))
        }
        return runCatching {
            if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                parseJsonBacktest(fileName, trimmed)
            } else {
                parseCsvBacktest(fileName, trimmed)
            }
        }
    }

    private fun parseCsvBacktest(fileName: String, csv: String): OpenPlayBacktestSummary {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) error("El CSV necesita cabecera y al menos 1 fila de datos.")
        val header = OpenMatchdayService.parseCsvLine(lines.first()).mapIndexed { i, h -> h.trim().lowercase() to i }.toMap()
        fun col(row: List<String>, candidates: List<String>): String? {
            for (c in candidates) {
                val idx = header[c] ?: continue
                val v = row.getOrNull(idx)?.trim()
                if (!v.isNullOrEmpty()) return v
            }
            return null
        }

        val hasXg = header.keys.any { it.contains("xg") }
        val leagues = mutableSetOf<String>()
        var totalGoals = 0.0
        var goalRows = 0
        var homeWins = 0
        var draws = 0
        var awayWins = 0
        var validRows = 0

        for (i in 1 until lines.size) {
            val cols = OpenMatchdayService.parseCsvLine(lines[i])
            col(cols, listOf("league", "competition", "comp"))?.let { leagues.add(it) }
            val hg = col(cols, listOf("ft_home", "home_goals", "fthg", "hg"))?.toIntOrNull()
            val ag = col(cols, listOf("ft_away", "away_goals", "ftag", "ag"))?.toIntOrNull()
            if (hg != null && ag != null) {
                totalGoals += (hg + ag)
                goalRows += 1
                when {
                    hg > ag -> homeWins++
                    hg == ag -> draws++
                    else -> awayWins++
                }
            }
            validRows += 1
        }

        return OpenPlayBacktestSummary(
            fileName = fileName,
            rowCount = validRows,
            hasXg = hasXg,
            leaguesDetected = leagues.take(6).toList(),
            avgGoalsPerMatch = if (goalRows > 0) totalGoals / goalRows else null,
            homeWinRatePct = if (goalRows > 0) (homeWins * 100) / goalRows else null,
            drawRatePct = if (goalRows > 0) (draws * 100) / goalRows else null,
            awayWinRatePct = if (goalRows > 0) (awayWins * 100) / goalRows else null
        )
    }

    private fun parseJsonBacktest(fileName: String, json: String): OpenPlayBacktestSummary {
        val arr = if (json.startsWith("[")) {
            JSONArray(json)
        } else {
            val obj = JSONObject(json)
            obj.optJSONArray("matches") ?: obj.optJSONArray("data") ?: JSONArray().put(obj)
        }
        var hasXg = false
        val leagues = mutableSetOf<String>()
        var totalGoals = 0.0
        var goalRows = 0
        var homeWins = 0
        var draws = 0
        var awayWins = 0

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.has("home_xg") || o.has("xg") || o.has("xg_home")) hasXg = true
            o.optString("league").takeIf { it.isNotBlank() }?.let { leagues.add(it) }
            val hg = listOf("ft_home", "home_goals", "fthg").firstNotNullOfOrNull { if (o.has(it) && !o.isNull(it)) o.optInt(it) else null }
            val ag = listOf("ft_away", "away_goals", "ftag").firstNotNullOfOrNull { if (o.has(it) && !o.isNull(it)) o.optInt(it) else null }
            if (hg != null && ag != null) {
                totalGoals += (hg + ag)
                goalRows += 1
                when {
                    hg > ag -> homeWins++
                    hg == ag -> draws++
                    else -> awayWins++
                }
            }
        }

        return OpenPlayBacktestSummary(
            fileName = fileName,
            rowCount = arr.length(),
            hasXg = hasXg,
            leaguesDetected = leagues.take(6).toList(),
            avgGoalsPerMatch = if (goalRows > 0) totalGoals / goalRows else null,
            homeWinRatePct = if (goalRows > 0) (homeWins * 100) / goalRows else null,
            drawRatePct = if (goalRows > 0) (draws * 100) / goalRows else null,
            awayWinRatePct = if (goalRows > 0) (awayWins * 100) / goalRows else null
        )
    }
}
