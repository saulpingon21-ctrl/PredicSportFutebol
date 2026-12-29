package com.example.data

import com.example.model.DataSourceType
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.HighlightlyReference
import com.example.model.LeagueConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Source B: Highlightly Football API (detailed stats, H2H, box-score, prematch probabilities).
 * Auth header: x-rapidapi-key strictly from SharedPreferences (never hardcoded or logged).
 */
class HighlightlyService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val responseCache = ConcurrentHashMap<String, String>()
    private val matchByDateCache = ConcurrentHashMap<String, List<JSONObject>>()

    @Volatile
    var quotaExhausted: Boolean = false
        private set

    fun clearCache() {
        responseCache.clear()
        matchByDateCache.clear()
        quotaExhausted = false
    }

    suspend fun fetchMatchesByDate(
        baseUrl: String,
        apiKey: String,
        dateIso: String
    ): ApiResult<List<JSONObject>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ApiResult.Error("Clave de Highlightly no configurada.", isAuthError = true)
        }
        val cleanDate = dateIso.take(10)
        val cacheKey = "${cleanUrl(baseUrl)}/matches?date=$cleanDate"
        matchByDateCache[cacheKey]?.let {
            return@withContext ApiResult.Success(it, sourceLabel = DataSourceType.HIGHLIGHTLY.label)
        }
        val res = executeGet(cacheKey, apiKey)
        when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val list = extractArray(res.data)
                list.forEach { registerMatchLogos(it) }
                matchByDateCache[cacheKey] = list
                ApiResult.Success(list, sourceLabel = DataSourceType.HIGHLIGHTLY.label)
            }
        }
    }

    suspend fun fetchMatchDetail(
        baseUrl: String,
        apiKey: String,
        matchId: String
    ): ApiResult<JSONObject> = fetchJsonObject("${cleanUrl(baseUrl)}/matches/$matchId", apiKey)

    suspend fun fetchMatchStatistics(
        baseUrl: String,
        apiKey: String,
        matchId: String
    ): ApiResult<JSONObject> = fetchJsonObject("${cleanUrl(baseUrl)}/statistics/$matchId", apiKey)

    suspend fun fetchBoxScore(
        baseUrl: String,
        apiKey: String,
        matchId: String
    ): ApiResult<JSONObject> = fetchJsonObject("${cleanUrl(baseUrl)}/box-score/$matchId", apiKey)

    suspend fun fetchLastFiveGames(
        baseUrl: String,
        apiKey: String,
        teamId: String
    ): ApiResult<JSONObject> = fetchJsonObject("${cleanUrl(baseUrl)}/last-five-games?teamId=$teamId", apiKey)

    suspend fun fetchHeadToHead(
        baseUrl: String,
        apiKey: String,
        teamIdOne: String,
        teamIdTwo: String
    ): ApiResult<List<HeadToHeadMatch>> = withContext(Dispatchers.IO) {
        val url = "${cleanUrl(baseUrl)}/head-2-head?teamIdOne=$teamIdOne&teamIdTwo=$teamIdTwo"
        val res = executeGet(url, apiKey)
        when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val items = extractArray(res.data)
                val out = mutableListOf<HeadToHeadMatch>()
                for (obj in items.take(5)) {
                    val homeObj = obj.optJSONObject("homeTeam") ?: continue
                    val awayObj = obj.optJSONObject("awayTeam") ?: continue
                    val stateObj = obj.optJSONObject("state")
                    val scoreStr = stateObj?.optJSONObject("score")?.optString("current").orEmpty()
                    val scoreParts = scoreStr.split("-").map { it.trim().toIntOrNull() }
                    val hg = scoreParts.getOrNull(0) ?: continue
                    val ag = scoreParts.getOrNull(1) ?: continue
                    val dt = obj.optString("date", "")
                    out.add(
                        HeadToHeadMatch(
                            fixtureId = abs(obj.optString("id", "$dt$homeObj").hashCode()),
                            isoDate = dt,
                            timestampSeconds = 0L,
                            homeTeamName = homeObj.optString("name", "Local"),
                            awayTeamName = awayObj.optString("name", "Visitante"),
                            homeTeamId = abs(homeObj.optString("id", "1").hashCode()),
                            awayTeamId = abs(awayObj.optString("id", "2").hashCode()),
                            homeGoals = hg,
                            awayGoals = ag,
                            leagueName = obj.optJSONObject("league")?.optString("name").orEmpty(),
                            sourceLabel = DataSourceType.HIGHLIGHTLY.label
                        )
                    )
                }
                ApiResult.Success(out, sourceLabel = DataSourceType.HIGHLIGHTLY.label)
            }
        }
    }

    /**
     * Tries to locate a matching fixture on Highlightly by date and team names,
     * then retrieves any prematch probabilities/statistics for comparative display.
     */
    suspend fun enrichFixtureComparison(
        baseUrl: String,
        apiKey: String,
        fixture: FixtureItem
    ): ApiResult<HighlightlyReference> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ApiResult.Error("Highlightly API Key no configurada.", isAuthError = true)
        }
        val dateIso = fixture.isoDate.take(10).ifBlank {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        }
        val listRes = fetchMatchesByDate(baseUrl, apiKey, dateIso)
        if (listRes is ApiResult.Error) return@withContext listRes

        val matches = (listRes as ApiResult.Success).data
        val matched = matches.firstOrNull { obj ->
            val h = obj.optJSONObject("homeTeam")?.optString("name").orEmpty()
            val a = obj.optJSONObject("awayTeam")?.optString("name").orEmpty()
            OpenMatchdayService.namesRoughlyMatch(h, fixture.homeTeam.name) &&
                OpenMatchdayService.namesRoughlyMatch(a, fixture.awayTeam.name)
        } ?: return@withContext ApiResult.Error("Partido no localizado en Highlightly para $dateIso.")

        val matchId = matched.optString("id", "").ifBlank { matched.optInt("id", 0).toString() }
        if (matchId.isBlank() || matchId == "0") {
            return@withContext ApiResult.Error("ID inválido en respuesta de Highlightly.")
        }

        // Extract optional prematch probabilities if the API returned them
        val predObj = matched.optJSONObject("predictions") ?: matched.optJSONObject("prematchOdds")
        var pHome: Int? = null
        var pDraw: Int? = null
        var pAway: Int? = null
        if (predObj != null) {
            pHome = predObj.optInt("home", -1).takeIf { it in 0..100 }
            pDraw = predObj.optInt("draw", -1).takeIf { it in 0..100 }
            pAway = predObj.optInt("away", -1).takeIf { it in 0..100 }
        }

        // Try /box-score/{id} and /statistics/{id} for extra verified stats
        val statPairs = mutableListOf<Pair<String, String>>()
        val statsRes = fetchMatchStatistics(baseUrl, apiKey, matchId)
        if (statsRes is ApiResult.Success) {
            val arr = statsRes.data.optJSONArray("data") ?: statsRes.data.optJSONArray("statistics")
            if (arr != null && arr.length() >= 2) {
                val homeStats = arr.optJSONObject(0)?.optJSONArray("statistics")
                val awayStats = arr.optJSONObject(1)?.optJSONArray("statistics")
                if (homeStats != null && awayStats != null) {
                    for (i in 0 until minOf(homeStats.length(), awayStats.length(), 8)) {
                        val name = homeStats.optJSONObject(i)?.optString("displayName").orEmpty()
                        val hv = homeStats.optJSONObject(i)?.optString("value").orEmpty()
                        val av = awayStats.optJSONObject(i)?.optString("value").orEmpty()
                        if (name.isNotBlank() && (hv.isNotBlank() || av.isNotBlank())) {
                            statPairs.add(name to "$hv — $av")
                        }
                    }
                }
            }
        }

        val hlHomeLogo = extractTeamLogoUrl(matched.optJSONObject("homeTeam"))
        val hlAwayLogo = extractTeamLogoUrl(matched.optJSONObject("awayTeam"))
        hlHomeLogo?.let { TeamLogoResolver.registerHighlightlyLogo(fixture.homeTeam.name, it) }
        hlAwayLogo?.let { TeamLogoResolver.registerHighlightlyLogo(fixture.awayTeam.name, it) }

        ApiResult.Success(
            HighlightlyReference(
                matchId = matchId,
                homeProbPct = pHome,
                drawProbPct = pDraw,
                awayProbPct = pAway,
                summaryNote = if (statPairs.isNotEmpty()) {
                    "Estadísticas de Highlightly sincronizadas (ID $matchId)."
                } else {
                    "Partido vinculado en Highlightly (ID $matchId)."
                },
                statsPairs = statPairs,
                homeLogoUrl = hlHomeLogo,
                awayLogoUrl = hlAwayLogo
            ),
            sourceLabel = DataSourceType.HIGHLIGHTLY.label
        )
    }

    suspend fun pingStatus(baseUrl: String, apiKey: String): ApiResult<Int> = withContext(Dispatchers.IO) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        when (val res = fetchMatchesByDate(baseUrl, apiKey, today)) {
            is ApiResult.Success -> ApiResult.Success(res.data.size, sourceLabel = DataSourceType.HIGHLIGHTLY.label)
            is ApiResult.Error -> res
        }
    }

    private suspend fun fetchJsonObject(url: String, apiKey: String): ApiResult<JSONObject> =
        withContext(Dispatchers.IO) {
            when (val res = executeGet(url, apiKey)) {
                is ApiResult.Error -> res
                is ApiResult.Success -> {
                    try {
                        val trimmed = res.data.trim()
                        val obj = if (trimmed.startsWith("[")) {
                            JSONObject().put("data", JSONArray(trimmed))
                        } else {
                            JSONObject(trimmed)
                        }
                        ApiResult.Success(obj, sourceLabel = DataSourceType.HIGHLIGHTLY.label)
                    } catch (e: Exception) {
                        ApiResult.Error("Respuesta JSON inválida de Highlightly.")
                    }
                }
            }
        }

    private fun executeGet(url: String, apiKey: String): ApiResult<String> {
        if (apiKey.isBlank()) {
            return ApiResult.Error("Clave de Highlightly no configurada.", isAuthError = true)
        }
        responseCache[url]?.let { return ApiResult.Success(it) }
        return try {
            val req = Request.Builder()
                .url(url)
                .header("x-rapidapi-key", apiKey.trim())
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    401, 403 -> ApiResult.Error(
                        "Clave Highlightly inválida o sin permiso (HTTP ${resp.code}).",
                        httpCode = resp.code,
                        isAuthError = true
                    )
                    429 -> {
                        quotaExhausted = true
                        ApiResult.Error(
                            "Cuota diaria de Highlightly agotada (HTTP 429).",
                            httpCode = 429,
                            isQuotaLimit = true
                        )
                    }
                    in 200..299 -> {
                        val body = resp.body?.string().orEmpty()
                        if (body.isBlank()) {
                            ApiResult.Error("Respuesta vacía de Highlightly.")
                        } else {
                            responseCache[url] = body
                            quotaExhausted = false
                            ApiResult.Success(body)
                        }
                    }
                    else -> ApiResult.Error("HTTP ${resp.code} al consultar Highlightly.", httpCode = resp.code)
                }
            }
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión con Highlightly: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error en Highlightly: ${e.localizedMessage ?: "desconocido"}")
        }
    }

    private fun extractArray(json: String): List<JSONObject> {
        return try {
            val trimmed = json.trim()
            val arr = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("data") ?: obj.optJSONArray("matches") ?: JSONArray()
                }
            }
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun registerMatchLogos(matchObj: JSONObject) {
        val homeObj = matchObj.optJSONObject("homeTeam")
        val awayObj = matchObj.optJSONObject("awayTeam")
        val hName = homeObj?.optString("name").orEmpty()
        val aName = awayObj?.optString("name").orEmpty()
        val hLogo = extractTeamLogoUrl(homeObj)
        val aLogo = extractTeamLogoUrl(awayObj)
        if (hName.isNotBlank() && hLogo != null) {
            TeamLogoResolver.registerHighlightlyLogo(hName, hLogo)
        }
        if (aName.isNotBlank() && aLogo != null) {
            TeamLogoResolver.registerHighlightlyLogo(aName, aLogo)
        }
    }

    private fun extractTeamLogoUrl(teamObj: JSONObject?): String? {
        if (teamObj == null) return null
        val candidates = listOf("logo", "crest", "image", "badge", "logoUrl")
        for (key in candidates) {
            val v = teamObj.optString(key, "").trim()
            if (v.startsWith("https://", true) || v.startsWith("http://", true)) return v
        }
        return null
    }

    private fun cleanUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/').ifBlank { "https://soccer.highlightly.net" }
}
