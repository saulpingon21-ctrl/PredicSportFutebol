package com.example.data

import com.example.model.ApiQuotaInfo
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.LeagueConfig
import com.example.model.MatchOdds
import com.example.model.TeamCornersData
import com.example.model.TeamGoalStats
import com.example.model.TeamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface ApiFootballRetrofitApi {
    @GET("fixtures")
    suspend fun getNextFixtures(
        @Header("x-apisports-key") apiKey: String,
        @Query("league") leagueId: Int,
        @Query("season") season: Int,
        @Query("next") next: Int = 5
    ): Response<ResponseBody>

    @GET("fixtures")
    suspend fun getLastLeagueFixtures(
        @Header("x-apisports-key") apiKey: String,
        @Query("league") leagueId: Int,
        @Query("season") season: Int,
        @Query("last") last: Int = 5
    ): Response<ResponseBody>

    @GET("fixtures")
    suspend fun getLastTeamFixtures(
        @Header("x-apisports-key") apiKey: String,
        @Query("team") teamId: Int,
        @Query("season") season: Int,
        @Query("last") last: Int = 3
    ): Response<ResponseBody>

    @GET("teams/statistics")
    suspend fun getTeamStatistics(
        @Header("x-apisports-key") apiKey: String,
        @Query("team") teamId: Int,
        @Query("league") leagueId: Int,
        @Query("season") season: Int
    ): Response<ResponseBody>

    @GET("fixtures/headtohead")
    suspend fun getHeadToHead(
        @Header("x-apisports-key") apiKey: String,
        @Query("h2h") h2h: String,
        @Query("last") last: Int = 5
    ): Response<ResponseBody>

    @GET("fixtures/statistics")
    suspend fun getFixtureStatistics(
        @Header("x-apisports-key") apiKey: String,
        @Query("fixture") fixtureId: Int
    ): Response<ResponseBody>

    @GET("odds")
    suspend fun getFixtureOdds(
        @Header("x-apisports-key") apiKey: String,
        @Query("fixture") fixtureId: Int
    ): Response<ResponseBody>
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T, val usedSeason: Int? = null) : ApiResult<T>()
    data class Error(val message: String, val isQuotaLimit: Boolean = false, val isAuthError: Boolean = false) : ApiResult<Nothing>()
}

class ApiFootballService(private val preferences: AppPreferences? = null) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val api: ApiFootballRetrofitApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .build()
        .create(ApiFootballRetrofitApi::class.java)

    // Session in-memory caches to protect the 100 requests/day free tier quota
    private val fixturesCache = ConcurrentHashMap<String, Pair<Int, List<FixtureItem>>>()
    private val resultsCache = ConcurrentHashMap<String, Pair<Int, List<FixtureItem>>>()
    private val teamStatsCache = ConcurrentHashMap<String, TeamGoalStats>()
    private val h2hCache = ConcurrentHashMap<String, List<HeadToHeadMatch>>()
    private val oddsCache = ConcurrentHashMap<Int, MatchOdds>()
    private val cornersCache = ConcurrentHashMap<String, TeamCornersData>()

    @Volatile
    var lastQuotaInfo: ApiQuotaInfo = ApiQuotaInfo()
        private set

    fun clearCache() {
        fixturesCache.clear()
        resultsCache.clear()
        teamStatsCache.clear()
        h2hCache.clear()
        oddsCache.clear()
        cornersCache.clear()
        preferences?.clearSessionCache()
    }

    suspend fun fetchUpcomingFixturesForLeague(
        apiKey: String,
        league: LeagueConfig,
        requestedSeason: Int,
        forceRefresh: Boolean = false
    ): ApiResult<List<FixtureItem>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ApiResult.Error(
                "Falta la clave de API-Football. Configúrala en Ajustes.",
                isAuthError = true
            )
        }
        val cacheKey = "next_${league.id}_$requestedSeason"
        if (!forceRefresh) {
            fixturesCache[cacheKey]?.let { (usedSeason, list) ->
                return@withContext ApiResult.Success(list, usedSeason)
            }
        }

        // First attempt requested season, then automatic fallback to season - 1 if empty
        val primary = executeJsonCall {
            api.getNextFixtures(apiKey, league.id, requestedSeason, next = 5)
        }
        when (primary) {
            is ApiResult.Error -> return@withContext primary
            is ApiResult.Success -> {
                val parsed = parseFixturesList(primary.data, league, requestedSeason)
                if (parsed.isNotEmpty()) {
                    fixturesCache[cacheKey] = requestedSeason to parsed
                    return@withContext ApiResult.Success(parsed, requestedSeason)
                }
            }
        }

        val fallbackSeason = requestedSeason - 1
        val fallback = executeJsonCall {
            api.getNextFixtures(apiKey, league.id, fallbackSeason, next = 5)
        }
        return@withContext when (fallback) {
            is ApiResult.Error -> fallback
            is ApiResult.Success -> {
                val parsed = parseFixturesList(fallback.data, league, fallbackSeason)
                if (parsed.isNotEmpty()) {
                    fixturesCache[cacheKey] = fallbackSeason to parsed
                }
                ApiResult.Success(parsed, fallbackSeason)
            }
        }
    }

    suspend fun fetchRecentResultsForLeague(
        apiKey: String,
        league: LeagueConfig,
        requestedSeason: Int,
        forceRefresh: Boolean = false
    ): ApiResult<List<FixtureItem>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ApiResult.Error(
                "Falta la clave de API-Football. Configúrala en Ajustes.",
                isAuthError = true
            )
        }
        val cacheKey = "last_${league.id}_$requestedSeason"
        if (!forceRefresh) {
            resultsCache[cacheKey]?.let { (usedSeason, list) ->
                return@withContext ApiResult.Success(list, usedSeason)
            }
        }

        val primary = executeJsonCall {
            api.getLastLeagueFixtures(apiKey, league.id, requestedSeason, last = 5)
        }
        when (primary) {
            is ApiResult.Error -> return@withContext primary
            is ApiResult.Success -> {
                val parsed = parseFixturesList(primary.data, league, requestedSeason)
                if (parsed.isNotEmpty()) {
                    resultsCache[cacheKey] = requestedSeason to parsed
                    return@withContext ApiResult.Success(parsed, requestedSeason)
                }
            }
        }

        val fallbackSeason = requestedSeason - 1
        val fallback = executeJsonCall {
            api.getLastLeagueFixtures(apiKey, league.id, fallbackSeason, last = 5)
        }
        return@withContext when (fallback) {
            is ApiResult.Error -> fallback
            is ApiResult.Success -> {
                val parsed = parseFixturesList(fallback.data, league, fallbackSeason)
                if (parsed.isNotEmpty()) {
                    resultsCache[cacheKey] = fallbackSeason to parsed
                }
                ApiResult.Success(parsed, fallbackSeason)
            }
        }
    }

    suspend fun fetchTeamStatistics(
        apiKey: String,
        teamId: Int,
        teamName: String,
        leagueId: Int,
        season: Int,
        forceRefresh: Boolean = false
    ): ApiResult<TeamGoalStats> = withContext(Dispatchers.IO) {
        val cacheKey = "${teamId}_${leagueId}_$season"
        if (!forceRefresh) {
            teamStatsCache[cacheKey]?.let { return@withContext ApiResult.Success(it, season) }
        }

        val result = executeJsonCall {
            api.getTeamStatistics(apiKey, teamId, leagueId, season)
        }
        return@withContext when (result) {
            is ApiResult.Error -> result
            is ApiResult.Success -> {
                val stats = parseTeamStats(result.data, teamId, teamName, leagueId, season)
                if (stats != null) {
                    teamStatsCache[cacheKey] = stats
                    ApiResult.Success(stats, season)
                } else {
                    ApiResult.Error("Sin datos verificables para $teamName")
                }
            }
        }
    }

    suspend fun fetchHeadToHead(
        apiKey: String,
        homeId: Int,
        awayId: Int,
        forceRefresh: Boolean = false
    ): ApiResult<List<HeadToHeadMatch>> = withContext(Dispatchers.IO) {
        val key = "$homeId-$awayId"
        val reverseKey = "$awayId-$homeId"
        if (!forceRefresh) {
            (h2hCache[key] ?: h2hCache[reverseKey])?.let {
                return@withContext ApiResult.Success(it)
            }
        }

        val result = executeJsonCall {
            api.getHeadToHead(apiKey, key, last = 5)
        }
        return@withContext when (result) {
            is ApiResult.Error -> result
            is ApiResult.Success -> {
                val list = parseHeadToHead(result.data)
                h2hCache[key] = list
                ApiResult.Success(list)
            }
        }
    }

    suspend fun fetchFixtureOdds(
        apiKey: String,
        fixtureId: Int,
        forceRefresh: Boolean = false
    ): ApiResult<MatchOdds?> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            oddsCache[fixtureId]?.let { return@withContext ApiResult.Success(it) }
        }

        val result = executeJsonCall {
            api.getFixtureOdds(apiKey, fixtureId)
        }
        return@withContext when (result) {
            is ApiResult.Error -> result
            is ApiResult.Success -> {
                val odds = parseOdds(result.data)
                if (odds != null) {
                    oddsCache[fixtureId] = odds
                }
                ApiResult.Success(odds)
            }
        }
    }

    /**
     * Fetches real average Corner Kicks for a team over its last 3 finished matches.
     * Cached in memory per team+season to conserve API-Football quota.
     */
    suspend fun fetchTeamCorners(
        apiKey: String,
        teamId: Int,
        season: Int,
        forceRefresh: Boolean = false
    ): ApiResult<TeamCornersData?> = withContext(Dispatchers.IO) {
        val cacheKey = "corners_${teamId}_$season"
        if (!forceRefresh) {
            cornersCache[cacheKey]?.let { return@withContext ApiResult.Success(it, season) }
        }

        val recentResult = executeJsonCall {
            api.getLastTeamFixtures(apiKey, teamId, season, last = 3)
        }
        val fixturesJson = when (recentResult) {
            is ApiResult.Error -> return@withContext recentResult
            is ApiResult.Success -> recentResult.data
        }
        val responseArr = fixturesJson.optJSONArray("response") ?: JSONArray()
        val fixtureIds = mutableListOf<Int>()
        for (i in 0 until responseArr.length()) {
            val item = responseArr.optJSONObject(i) ?: continue
            val statusShort = item.optJSONObject("fixture")?.optJSONObject("status")?.optString("short").orEmpty()
            val id = item.optJSONObject("fixture")?.optInt("id", 0) ?: 0
            if (id > 0 && statusShort in setOf("FT", "AET", "PEN")) {
                fixtureIds.add(id)
            }
        }

        if (fixtureIds.isEmpty()) {
            return@withContext ApiResult.Success(null, season)
        }

        val cornerCounts = mutableListOf<Int>()
        for (fId in fixtureIds.take(3)) {
            val statsRes = executeJsonCall { api.getFixtureStatistics(apiKey, fId) }
            if (statsRes is ApiResult.Success) {
                extractCornerKicksForTeam(statsRes.data, teamId)?.let { cornerCounts.add(it) }
            } else if (statsRes is ApiResult.Error && statsRes.isQuotaLimit) {
                return@withContext statsRes
            }
        }

        if (cornerCounts.isEmpty()) {
            return@withContext ApiResult.Success(null, season)
        }

        val data = TeamCornersData(
            teamId = teamId,
            averageCorners = cornerCounts.average(),
            sampleMatches = cornerCounts.size,
            matchCornerCounts = cornerCounts
        )
        cornersCache[cacheKey] = data
        ApiResult.Success(data, season)
    }

    fun getCachedTeamStats(teamId: Int, leagueId: Int, season: Int): TeamGoalStats? =
        teamStatsCache["${teamId}_${leagueId}_$season"]

    fun getCachedTeamCorners(teamId: Int, season: Int): TeamCornersData? =
        cornersCache["corners_${teamId}_$season"]

    fun getCachedOdds(fixtureId: Int): MatchOdds? = oddsCache[fixtureId]

    private suspend fun executeJsonCall(block: suspend () -> Response<ResponseBody>): ApiResult<JSONObject> {
        return try {
            val response = block()
            val remainingHeader = response.headers()["x-ratelimit-requests-remaining"]?.toIntOrNull()
            val limitHeader = response.headers()["x-ratelimit-requests-limit"]?.toIntOrNull()
            if (remainingHeader != null || limitHeader != null) {
                lastQuotaInfo = ApiQuotaInfo(
                    remaining = remainingHeader ?: lastQuotaInfo.remaining,
                    limit = limitHeader ?: lastQuotaInfo.limit
                )
            }

            if (!response.isSuccessful) {
                val code = response.code()
                return when (code) {
                    401, 403 -> ApiResult.Error(
                        "Clave API-Football inválida o sin permiso (HTTP $code).",
                        isAuthError = true
                    )
                    429 -> ApiResult.Error(
                        "Límite diario de peticiones alcanzado (HTTP 429). Usa caché o reintenta mañana.",
                        isQuotaLimit = true
                    )
                    else -> ApiResult.Error("Error HTTP $code al consultar API-Football.")
                }
            }

            val bodyString = response.body()?.string().orEmpty()
            if (bodyString.isBlank()) {
                return ApiResult.Error("Respuesta vacía de API-Football.")
            }

            val root = JSONObject(bodyString)
            val errorMsg = extractApiErrors(root)
            if (errorMsg != null) {
                val lower = errorMsg.lowercase()
                return ApiResult.Error(
                    message = errorMsg,
                    isQuotaLimit = "limit" in lower || "requests" in lower || "quota" in lower,
                    isAuthError = "token" in lower || "key" in lower || "auth" in lower
                )
            }

            ApiResult.Success(root)
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión o tiempo de espera agotado: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error al procesar datos de la API: ${e.localizedMessage ?: "desconocido"}")
        }
    }

    private fun extractApiErrors(root: JSONObject): String? {
        val errorsObj = root.opt("errors") ?: return null
        return when (errorsObj) {
            is JSONObject -> {
                if (errorsObj.length() == 0) return null
                val parts = mutableListOf<String>()
                val keys = errorsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = errorsObj.optString(k)
                    if (v.isNotBlank()) parts.add("$k: $v")
                }
                if (parts.isEmpty()) null else parts.joinToString(" · ")
            }
            is JSONArray -> {
                if (errorsObj.length() == 0) return null
                val parts = (0 until errorsObj.length()).mapNotNull {
                    errorsObj.optString(it).takeIf(String::isNotBlank)
                }
                if (parts.isEmpty()) null else parts.joinToString(" · ")
            }
            else -> null
        }
    }

    private fun parseFixturesList(root: JSONObject, league: LeagueConfig, season: Int): List<FixtureItem> {
        val arr = root.optJSONArray("response") ?: return emptyList()
        val result = mutableListOf<FixtureItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val fixtureObj = obj.optJSONObject("fixture") ?: continue
            val teamsObj = obj.optJSONObject("teams") ?: continue
            val homeObj = teamsObj.optJSONObject("home") ?: continue
            val awayObj = teamsObj.optJSONObject("away") ?: continue
            val goalsObj = obj.optJSONObject("goals")
            val leagueObj = obj.optJSONObject("league")
            val statusObj = fixtureObj.optJSONObject("status")

            val fixtureId = fixtureObj.optInt("id", 0)
            if (fixtureId <= 0) continue

            result.add(
                FixtureItem(
                    id = fixtureId,
                    leagueId = leagueObj?.optInt("id", league.id) ?: league.id,
                    leagueName = leagueObj?.optString("name")?.takeIf { it.isNotBlank() } ?: league.displayName,
                    leagueCountry = league.country,
                    leagueFlag = league.flagEmoji,
                    season = leagueObj?.optInt("season", season) ?: season,
                    timestampSeconds = fixtureObj.optLong("timestamp", 0L),
                    isoDate = fixtureObj.optString("date", ""),
                    statusShort = statusObj?.optString("short", "NS") ?: "NS",
                    statusLong = statusObj?.optString("long", "Programado") ?: "Programado",
                    venueName = fixtureObj.optJSONObject("venue")?.optString("name")?.takeIf { it.isNotBlank() && it != "null" },
                    round = leagueObj?.optString("round")?.takeIf { it.isNotBlank() && it != "null" },
                    homeTeam = TeamInfo(
                        id = homeObj.optInt("id", 0),
                        name = homeObj.optString("name", "Local"),
                        logoUrl = homeObj.optString("logo", "")
                    ),
                    awayTeam = TeamInfo(
                        id = awayObj.optInt("id", 0),
                        name = awayObj.optString("name", "Visitante"),
                        logoUrl = awayObj.optString("logo", "")
                    ),
                    homeGoals = if (goalsObj != null && !goalsObj.isNull("home")) goalsObj.optInt("home") else null,
                    awayGoals = if (goalsObj != null && !goalsObj.isNull("away")) goalsObj.optInt("away") else null
                )
            )
        }
        return result
    }

    private fun parseTeamStats(
        root: JSONObject,
        teamId: Int,
        fallbackName: String,
        leagueId: Int,
        season: Int
    ): TeamGoalStats? {
        val resp = root.optJSONObject("response") ?: return null
        val fixtures = resp.optJSONObject("fixtures") ?: return null
        val played = fixtures.optJSONObject("played")?.optInt("total", 0) ?: 0
        val goals = resp.optJSONObject("goals") ?: return null
        val gf = goals.optJSONObject("for")?.optJSONObject("total")?.optInt("total", 0) ?: 0
        val ga = goals.optJSONObject("against")?.optJSONObject("total")?.optInt("total", 0) ?: 0
        val name = resp.optJSONObject("team")?.optString("name")?.takeIf { it.isNotBlank() } ?: fallbackName
        return TeamGoalStats(
            teamId = teamId,
            teamName = name,
            leagueId = leagueId,
            season = season,
            played = played,
            goalsFor = gf,
            goalsAgainst = ga
        )
    }

    private fun parseHeadToHead(root: JSONObject): List<HeadToHeadMatch> {
        val arr = root.optJSONArray("response") ?: return emptyList()
        val result = mutableListOf<HeadToHeadMatch>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val fixtureObj = obj.optJSONObject("fixture") ?: continue
            val teamsObj = obj.optJSONObject("teams") ?: continue
            val goalsObj = obj.optJSONObject("goals") ?: continue
            if (goalsObj.isNull("home") || goalsObj.isNull("away")) continue
            val homeObj = teamsObj.optJSONObject("home") ?: continue
            val awayObj = teamsObj.optJSONObject("away") ?: continue
            result.add(
                HeadToHeadMatch(
                    fixtureId = fixtureObj.optInt("id", 0),
                    isoDate = fixtureObj.optString("date", ""),
                    timestampSeconds = fixtureObj.optLong("timestamp", 0L),
                    homeTeamName = homeObj.optString("name", ""),
                    awayTeamName = awayObj.optString("name", ""),
                    homeTeamId = homeObj.optInt("id", 0),
                    awayTeamId = awayObj.optInt("id", 0),
                    homeGoals = goalsObj.optInt("home", 0),
                    awayGoals = goalsObj.optInt("away", 0),
                    leagueName = obj.optJSONObject("league")?.optString("name").orEmpty()
                )
            )
        }
        return result
    }

    private fun parseOdds(root: JSONObject): MatchOdds? {
        val arr = root.optJSONArray("response") ?: return null
        if (arr.length() == 0) return null
        val first = arr.optJSONObject(0) ?: return null
        val bookmakers = first.optJSONArray("bookmakers") ?: return null
        if (bookmakers.length() == 0) return null

        val bookmaker = bookmakers.optJSONObject(0) ?: return null
        val bookmakerName = bookmaker.optString("name").takeIf { it.isNotBlank() }
        val bets = bookmaker.optJSONArray("bets") ?: return null

        var homeWin: Double? = null
        var draw: Double? = null
        var awayWin: Double? = null
        var over25: Double? = null
        var under25: Double? = null
        var bttsYes: Double? = null
        var bttsNo: Double? = null
        var over95Corners: Double? = null
        var under95Corners: Double? = null

        for (i in 0 until bets.length()) {
            val bet = bets.optJSONObject(i) ?: continue
            val betId = bet.optInt("id", -1)
            val betName = bet.optString("name", "").lowercase()
            val values = bet.optJSONArray("values") ?: continue

            when {
                betId == 1 || betName == "match winner" -> {
                    for (j in 0 until values.length()) {
                        val v = values.optJSONObject(j) ?: continue
                        val odd = v.optString("odd").toDoubleOrNull()
                        when (v.optString("value").lowercase()) {
                            "home" -> homeWin = odd
                            "draw" -> draw = odd
                            "away" -> awayWin = odd
                        }
                    }
                }
                betId == 5 || betName.contains("goals over/under") -> {
                    for (j in 0 until values.length()) {
                        val v = values.optJSONObject(j) ?: continue
                        val label = v.optString("value").lowercase()
                        val odd = v.optString("odd").toDoubleOrNull()
                        if (label == "over 2.5") over25 = odd
                        if (label == "under 2.5") under25 = odd
                    }
                }
                betId == 8 || betName.contains("both teams score") -> {
                    for (j in 0 until values.length()) {
                        val v = values.optJSONObject(j) ?: continue
                        val label = v.optString("value").lowercase()
                        val odd = v.optString("odd").toDoubleOrNull()
                        if (label == "yes") bttsYes = odd
                        if (label == "no") bttsNo = odd
                    }
                }
                betName.contains("corners over under") || betName.contains("corners over/under") -> {
                    for (j in 0 until values.length()) {
                        val v = values.optJSONObject(j) ?: continue
                        val label = v.optString("value").lowercase()
                        val odd = v.optString("odd").toDoubleOrNull()
                        if (label == "over 9.5") over95Corners = odd
                        if (label == "under 9.5") under95Corners = odd
                    }
                }
            }
        }

        if (listOf(homeWin, draw, awayWin, over25, under25, bttsYes, bttsNo, over95Corners, under95Corners).all { it == null }) {
            return null
        }

        return MatchOdds(
            homeWin = homeWin,
            draw = draw,
            awayWin = awayWin,
            over25 = over25,
            under25 = under25,
            bttsYes = bttsYes,
            bttsNo = bttsNo,
            over95Corners = over95Corners,
            under95Corners = under95Corners,
            bookmakerName = bookmakerName
        )
    }

    private fun extractCornerKicksForTeam(root: JSONObject, teamId: Int): Int? {
        val arr = root.optJSONArray("response") ?: return null
        for (i in 0 until arr.length()) {
            val teamEntry = arr.optJSONObject(i) ?: continue
            val tId = teamEntry.optJSONObject("team")?.optInt("id", 0) ?: 0
            if (tId != teamId) continue
            val stats = teamEntry.optJSONArray("statistics") ?: continue
            for (j in 0 until stats.length()) {
                val s = stats.optJSONObject(j) ?: continue
                if (s.optString("type").equals("Corner Kicks", ignoreCase = true)) {
                    val valueAny = s.opt("value")
                    return when (valueAny) {
                        is Number -> valueAny.toInt()
                        is String -> valueAny.trim().toIntOrNull()
                        else -> null
                    }
                }
            }
        }
        return null
    }

    /**
     * Checks connectivity to Gemini REST API when user configured a valid key in Settings.
     * Sends ONLY pre-calculated values and asks for Spanish editorial prose without recalculation.
     */
    suspend fun fetchGeminiNarrative(
        geminiKey: String,
        promptText: String
    ): String? = withContext(Dispatchers.IO) {
        if (geminiKey.isBlank()) return@withContext null
        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", promptText))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.35)
                        .put("maxOutputTokens", 900)
                )
            }
            val requestBody = payload.toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", geminiKey.trim())
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val candidates = root.optJSONArray("candidates") ?: return@withContext null
                val first = candidates.optJSONObject(0) ?: return@withContext null
                val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return@withContext null
                val text = parts.optJSONObject(0)?.optString("text")?.trim()
                text?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val BASE_URL = "https://v3.football.api-sports.io/"
    }
}
