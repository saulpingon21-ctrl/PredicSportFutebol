package com.example.data

import com.example.model.ApiQuotaInfo
import com.example.model.DataProvider
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.LeagueConfig
import com.example.model.TeamGoalStats
import com.example.model.TeamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface FootballDataRetrofitApi {
    @GET("competitions/{code}/matches")
    suspend fun getCompetitionMatches(
        @Header("X-Auth-Token") token: String,
        @Path("code") code: String,
        @Query("season") season: Int? = null
    ): Response<ResponseBody>

    @GET("matches/{id}/head2head")
    suspend fun getHeadToHead(
        @Header("X-Auth-Token") token: String,
        @Path("id") matchId: Int,
        @Query("limit") limit: Int = 5
    ): Response<ResponseBody>
}

/**
 * Authorized football-data.org v4 client (Free tier: 10 req/min, current season 2026/27).
 *
 * Designed specifically around the 10 req/min free limit:
 * - Fetches all matches for a competition in a single HTTP request (7 calls total for all 7 leagues).
 * - Derives upcoming fixtures, recent finished results, real season team goals stats (PJ/GF/GC),
 *   and same-competition H2H history directly from that single cached response (0 extra quota!).
 * - Never fabricates corners, shots, possession, fouls, cards, lineups, xG, or odds.
 */
class FootballDataService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val api: FootballDataRetrofitApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .build()
        .create(FootballDataRetrofitApi::class.java)

    private val allMatchesCache = ConcurrentHashMap<String, List<FixtureItem>>()
    private val teamStatsCache = ConcurrentHashMap<String, TeamGoalStats>()
    private val h2hCache = ConcurrentHashMap<Int, List<HeadToHeadMatch>>()

    @Volatile
    var lastQuotaInfo: ApiQuotaInfo = ApiQuotaInfo()
        private set

    fun clearCache() {
        allMatchesCache.clear()
        teamStatsCache.clear()
        h2hCache.clear()
    }

    suspend fun fetchCompetitionBundle(
        token: String,
        league: LeagueConfig,
        requestedSeason: Int,
        forceRefresh: Boolean = false
    ): ApiResult<Pair<List<FixtureItem>, List<FixtureItem>>> = withContext(Dispatchers.IO) {
        if (token.isBlank()) {
            return@withContext ApiResult.Error(
                "Falta la clave de football-data.org. Configúrala en Ajustes.",
                isAuthError = true
            )
        }
        val cacheKey = "${league.footballDataCode}_$requestedSeason"
        val allMatches = if (!forceRefresh && allMatchesCache.containsKey(cacheKey)) {
            allMatchesCache[cacheKey].orEmpty()
        } else {
            val res = executeJsonCall {
                // Omitting season lets football-data.org return the active 2026/27 season automatically,
                // avoiding tier errors if the user leaves another season number selected.
                api.getCompetitionMatches(token.trim(), league.footballDataCode, season = null)
            }
            when (res) {
                is ApiResult.Error -> return@withContext res
                is ApiResult.Success -> {
                    val parsed = parseMatches(res.data, league, requestedSeason)
                    if (parsed.isNotEmpty()) {
                        allMatchesCache[cacheKey] = parsed
                        computeAndCacheTeamStats(parsed, league.id)
                    }
                    parsed
                }
            }
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val upcoming = allMatches
            .filter { !it.isFinished && it.timestampSeconds >= nowSec - 7200L }
            .sortedBy { it.timestampSeconds }
            .take(5)
        val finished = allMatches
            .filter { it.isFinished && it.homeGoals != null && it.awayGoals != null }
            .sortedByDescending { it.timestampSeconds }
            .take(5)

        ApiResult.Success(upcoming to finished, upcoming.firstOrNull()?.season ?: finished.firstOrNull()?.season ?: requestedSeason)
    }

    fun getCachedTeamStats(teamId: Int, leagueId: Int, season: Int): TeamGoalStats? =
        teamStatsCache["${teamId}_${leagueId}_$season"]
            ?: teamStatsCache.entries.firstOrNull { (k, _) -> k.startsWith("${teamId}_${leagueId}_") }?.value

    fun getCachedCompetitionH2H(leagueId: Int, homeId: Int, awayId: Int): List<HeadToHeadMatch> {
        val matches = allMatchesCache.values.flatten()
            .filter { it.leagueId == leagueId && it.isFinished && it.homeGoals != null && it.awayGoals != null }
            .filter {
                (it.homeTeam.id == homeId && it.awayTeam.id == awayId) ||
                    (it.homeTeam.id == awayId && it.awayTeam.id == homeId)
            }
            .sortedByDescending { it.timestampSeconds }
            .take(5)

        return matches.map {
            HeadToHeadMatch(
                fixtureId = it.id,
                isoDate = it.isoDate,
                timestampSeconds = it.timestampSeconds,
                homeTeamName = it.homeTeam.name,
                awayTeamName = it.awayTeam.name,
                homeTeamId = it.homeTeam.id,
                awayTeamId = it.awayTeam.id,
                homeGoals = it.homeGoals ?: 0,
                awayGoals = it.awayGoals ?: 0,
                leagueName = it.leagueName
            )
        }
    }

    suspend fun fetchHeadToHead(
        token: String,
        matchId: Int,
        leagueId: Int,
        homeId: Int,
        awayId: Int,
        forceRefresh: Boolean = false
    ): ApiResult<List<HeadToHeadMatch>> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            h2hCache[matchId]?.let { return@withContext ApiResult.Success(it) }
        }
        val res = executeJsonCall {
            api.getHeadToHead(token.trim(), matchId, limit = 5)
        }
        return@withContext when (res) {
            is ApiResult.Success -> {
                val parsed = parseHeadToHead(res.data)
                val finalList = parsed.ifEmpty { getCachedCompetitionH2H(leagueId, homeId, awayId) }
                h2hCache[matchId] = finalList
                ApiResult.Success(finalList)
            }
            is ApiResult.Error -> {
                // Gracefully use already-downloaded competition history without inventing data
                val localH2H = getCachedCompetitionH2H(leagueId, homeId, awayId)
                ApiResult.Success(localH2H)
            }
        }
    }

    private fun computeAndCacheTeamStats(matches: List<FixtureItem>, leagueId: Int) {
        data class Acc(var played: Int = 0, var gf: Int = 0, var ga: Int = 0, var name: String = "", var season: Int = 2026)

        val stats = mutableMapOf<Int, Acc>()
        for (m in matches) {
            if (!m.isFinished || m.homeGoals == null || m.awayGoals == null) continue
            val h = stats.getOrPut(m.homeTeam.id) { Acc(name = m.homeTeam.name, season = m.season) }
            h.played += 1
            h.gf += m.homeGoals
            h.ga += m.awayGoals

            val a = stats.getOrPut(m.awayTeam.id) { Acc(name = m.awayTeam.name, season = m.season) }
            a.played += 1
            a.gf += m.awayGoals
            a.ga += m.homeGoals
        }
        for ((teamId, acc) in stats) {
            teamStatsCache["${teamId}_${leagueId}_${acc.season}"] = TeamGoalStats(
                teamId = teamId,
                teamName = acc.name,
                leagueId = leagueId,
                season = acc.season,
                played = acc.played,
                goalsFor = acc.gf,
                goalsAgainst = acc.ga
            )
        }
    }

    private suspend fun executeJsonCall(block: suspend () -> Response<ResponseBody>): ApiResult<JSONObject> {
        return try {
            val response = block()
            val remaining = response.headers()["X-Requests-Available-Minute"]?.toIntOrNull()
            if (remaining != null) {
                lastQuotaInfo = ApiQuotaInfo(remaining = remaining, limit = 10)
            }
            if (!response.isSuccessful) {
                val code = response.code()
                return when (code) {
                    401, 403 -> ApiResult.Error(
                        "Clave football-data.org inválida o sin permiso (HTTP $code).",
                        isAuthError = true
                    )
                    429 -> ApiResult.Error(
                        "Límite gratuito alcanzado (10 peticiones/min). Espera unos segundos y reintenta.",
                        isQuotaLimit = true
                    )
                    else -> ApiResult.Error("Error HTTP $code al consultar football-data.org.")
                }
            }
            val bodyString = response.body()?.string().orEmpty()
            if (bodyString.isBlank()) {
                return ApiResult.Error("Respuesta vacía de football-data.org.")
            }
            ApiResult.Success(JSONObject(bodyString))
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión o tiempo de espera agotado: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error al procesar datos de football-data.org: ${e.localizedMessage ?: "desconocido"}")
        }
    }

    private fun parseMatches(root: JSONObject, league: LeagueConfig, fallbackSeason: Int): List<FixtureItem> {
        val arr = root.optJSONArray("matches") ?: return emptyList()
        val result = mutableListOf<FixtureItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optInt("id", 0)
            if (id <= 0) continue

            val homeObj = obj.optJSONObject("homeTeam") ?: continue
            val awayObj = obj.optJSONObject("awayTeam") ?: continue
            val homeId = homeObj.optInt("id", 0)
            val awayId = awayObj.optInt("id", 0)
            if (homeId <= 0 || awayId <= 0) continue

            val utcDate = obj.optString("utcDate", "")
            val status = obj.optString("status", "SCHEDULED")
            val scoreObj = obj.optJSONObject("score")?.optJSONObject("fullTime")
            val homeGoals = if (scoreObj != null && !scoreObj.isNull("home")) scoreObj.optInt("home") else null
            val awayGoals = if (scoreObj != null && !scoreObj.isNull("away")) scoreObj.optInt("away") else null

            val seasonStart = obj.optJSONObject("season")?.optString("startDate", "").orEmpty()
            val seasonYear = seasonStart.take(4).toIntOrNull() ?: fallbackSeason

            val matchday = if (!obj.isNull("matchday")) "Jornada ${obj.optInt("matchday")}" else obj.optString("stage").takeIf { it.isNotBlank() && it != "null" }

            result.add(
                FixtureItem(
                    id = id,
                    leagueId = league.id,
                    leagueName = league.displayName,
                    leagueCountry = league.country,
                    leagueFlag = league.flagEmoji,
                    season = seasonYear,
                    timestampSeconds = parseIsoToEpochSeconds(utcDate),
                    isoDate = utcDate,
                    statusShort = mapStatusShort(status),
                    statusLong = mapStatusLong(status),
                    venueName = null,
                    round = matchday,
                    homeTeam = TeamInfo(
                        id = homeId,
                        name = homeObj.optString("shortName").takeIf { it.isNotBlank() && it != "null" }
                            ?: homeObj.optString("name", "Local"),
                        logoUrl = homeObj.optString("crest", "").takeUnless { it == "null" }.orEmpty()
                    ),
                    awayTeam = TeamInfo(
                        id = awayId,
                        name = awayObj.optString("shortName").takeIf { it.isNotBlank() && it != "null" }
                            ?: awayObj.optString("name", "Visitante"),
                        logoUrl = awayObj.optString("crest", "").takeUnless { it == "null" }.orEmpty()
                    ),
                    homeGoals = homeGoals,
                    awayGoals = awayGoals,
                    sourceProvider = DataProvider.FOOTBALL_DATA
                )
            )
        }
        return result
    }

    private fun parseHeadToHead(root: JSONObject): List<HeadToHeadMatch> {
        val arr = root.optJSONArray("matches") ?: return emptyList()
        val result = mutableListOf<HeadToHeadMatch>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val status = obj.optString("status", "")
            if (status != "FINISHED") continue
            val scoreObj = obj.optJSONObject("score")?.optJSONObject("fullTime") ?: continue
            if (scoreObj.isNull("home") || scoreObj.isNull("away")) continue
            val homeObj = obj.optJSONObject("homeTeam") ?: continue
            val awayObj = obj.optJSONObject("awayTeam") ?: continue
            val utcDate = obj.optString("utcDate", "")
            result.add(
                HeadToHeadMatch(
                    fixtureId = obj.optInt("id", 0),
                    isoDate = utcDate,
                    timestampSeconds = parseIsoToEpochSeconds(utcDate),
                    homeTeamName = homeObj.optString("shortName").ifBlank { homeObj.optString("name", "") },
                    awayTeamName = awayObj.optString("shortName").ifBlank { awayObj.optString("name", "") },
                    homeTeamId = homeObj.optInt("id", 0),
                    awayTeamId = awayObj.optInt("id", 0),
                    homeGoals = scoreObj.optInt("home", 0),
                    awayGoals = scoreObj.optInt("away", 0),
                    leagueName = obj.optJSONObject("competition")?.optString("name").orEmpty()
                )
            )
        }
        return result
    }

    private fun parseIsoToEpochSeconds(iso: String): Long {
        if (iso.isBlank()) return 0L
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            (sdf.parse(iso)?.time ?: 0L) / 1000L
        } catch (_: Exception) {
            0L
        }
    }

    private fun mapStatusShort(status: String): String = when (status) {
        "FINISHED" -> "FT"
        "IN_PLAY" -> "LIVE"
        "PAUSED" -> "HT"
        "POSTPONED" -> "PST"
        "CANCELLED" -> "CANC"
        "TIMED", "SCHEDULED" -> "NS"
        else -> status.take(4)
    }

    private fun mapStatusLong(status: String): String = when (status) {
        "FINISHED" -> "Finalizado"
        "IN_PLAY" -> "En juego"
        "PAUSED" -> "Descanso"
        "POSTPONED" -> "Aplazado"
        "CANCELLED" -> "Cancelado"
        "TIMED", "SCHEDULED" -> "Programado"
        else -> status
    }

    companion object {
        const val BASE_URL = "https://api.football-data.org/v4/"
    }
}
