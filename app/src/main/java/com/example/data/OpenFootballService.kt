package com.example.data

import com.example.model.DataSourceType
import com.example.model.FixtureItem
import com.example.model.LeagueConfig
import com.example.model.TeamGoalStats
import com.example.model.TeamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Source C: OpenFootball backup calendar connector.
 * Note: openfootball/football.db redirects to openfootball/clubs; live 2026-27 JSON calendars
 * are served from openfootball/football.json on raw.githubusercontent.com.
 */
class OpenFootballService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val teamStatsCache = ConcurrentHashMap<String, TeamGoalStats>()
    private val bundleCache = ConcurrentHashMap<String, Pair<List<FixtureItem>, List<FixtureItem>>>()

    fun clearCache() {
        teamStatsCache.clear()
        bundleCache.clear()
    }

    suspend fun fetchLeagueBackup(
        league: LeagueConfig,
        seasonYear: Int,
        seasonFolder: String,
        forceRefresh: Boolean = false
    ): ApiResult<Pair<List<FixtureItem>, List<FixtureItem>>> = withContext(Dispatchers.IO) {
        if (league.openFootballFile.isBlank()) {
            return@withContext ApiResult.Error("OpenFootball no publica ${league.displayName} en football.json.")
        }
        val key = "${seasonFolder}_${league.openFootballFile}"
        if (!forceRefresh && bundleCache.containsKey(key)) {
            return@withContext ApiResult.Success(bundleCache[key]!!, usedSeason = seasonYear, sourceLabel = DataSourceType.OPEN_FOOTBALL.label)
        }
        val url = "https://raw.githubusercontent.com/openfootball/football.json/master/$seasonFolder/${league.openFootballFile}"
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "PredicSportIA/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ApiResult.Error("HTTP ${resp.code} en OpenFootball (${league.shortName}).", httpCode = resp.code)
                }
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val matches = root.optJSONArray("matches")
                    ?: return@withContext ApiResult.Error("Calendario vacío en OpenFootball (${league.shortName}).")

                val nowSec = System.currentTimeMillis() / 1000L
                val upcoming = mutableListOf<FixtureItem>()
                val finished = mutableListOf<FixtureItem>()
                val accMap = mutableMapOf<String, IntArray>() // [played, gf, ga]
                val rawNames = mutableMapOf<String, String>()

                for (i in 0 until matches.length()) {
                    val m = matches.optJSONObject(i) ?: continue
                    val date = m.optString("date", "").takeIf { it.isNotBlank() } ?: continue
                    val time = m.optString("time", "15:00").ifBlank { "15:00" }
                    val home = m.optString("team1", "").takeIf { it.isNotBlank() } ?: continue
                    val away = m.optString("team2", "").takeIf { it.isNotBlank() } ?: continue
                    val round = m.optString("round", "").takeIf { it.isNotBlank() && it != "null" }
                    val ft = m.optJSONObject("score")?.optJSONArray("ft")
                    val hg = if (ft != null && ft.length() >= 2 && !ft.isNull(0)) ft.optInt(0) else null
                    val ag = if (ft != null && ft.length() >= 2 && !ft.isNull(1)) ft.optInt(1) else null
                    val ts = parseIsoUtc(date, time)
                    val iso = "${date}T${time.take(5)}:00Z"

                    val item = FixtureItem(
                        id = abs("of_${league.id}_${date}_${home}_${away}".hashCode()).let { if (it == 0) 1 else it },
                        leagueId = league.id,
                        leagueName = league.displayName,
                        leagueCountry = league.country,
                        leagueFlag = league.flagEmoji,
                        season = seasonYear,
                        timestampSeconds = ts,
                        isoDate = iso,
                        statusShort = if (hg != null && ag != null) "FT" else "NS",
                        statusLong = if (hg != null && ag != null) "Finalizado" else "Programado",
                        venueName = null,
                        round = round,
                        homeTeam = TeamInfo(OpenMatchdayService.stableId(home), home, TeamLogoResolver.resolveLogoUrl(home)),
                        awayTeam = TeamInfo(OpenMatchdayService.stableId(away), away, TeamLogoResolver.resolveLogoUrl(away)),
                        homeGoals = hg,
                        awayGoals = ag,
                        sourceType = DataSourceType.OPEN_FOOTBALL,
                        sourceLabel = DataSourceType.OPEN_FOOTBALL.label
                    )

                    if (hg != null && ag != null) {
                        finished.add(item)
                        val nh = OpenMatchdayService.norm(home)
                        val na = OpenMatchdayService.norm(away)
                        rawNames.putIfAbsent(nh, home)
                        rawNames.putIfAbsent(na, away)
                        val ah = accMap.getOrPut(nh) { IntArray(3) }
                        ah[0] += 1; ah[1] += hg; ah[2] += ag
                        val aa = accMap.getOrPut(na) { IntArray(3) }
                        aa[0] += 1; aa[1] += ag; aa[2] += hg
                    } else if (ts >= nowSec - 7200L) {
                        upcoming.add(item)
                    }
                }

                for ((normName, arr) in accMap) {
                    val realName = rawNames[normName] ?: normName
                    teamStatsCache["${normName}_${league.id}_$seasonYear"] = TeamGoalStats(
                        teamId = OpenMatchdayService.stableId(realName),
                        teamName = realName,
                        leagueId = league.id,
                        season = seasonYear,
                        played = arr[0],
                        goalsFor = arr[1],
                        goalsAgainst = arr[2]
                    )
                }

                val pair = upcoming.sortedBy { it.timestampSeconds }.take(10) to
                    finished.sortedByDescending { it.timestampSeconds }.take(10)
                bundleCache[key] = pair
                ApiResult.Success(pair, usedSeason = seasonYear, sourceLabel = DataSourceType.OPEN_FOOTBALL.label)
            }
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión con OpenFootball: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error en OpenFootball: ${e.localizedMessage ?: "formato inválido"}")
        }
    }

    fun getCachedTeamGoalStats(teamName: String, leagueId: Int, seasonYear: Int): TeamGoalStats? =
        teamStatsCache["${OpenMatchdayService.norm(teamName)}_${leagueId}_$seasonYear"]

    private fun parseIsoUtc(date: String, time: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            (sdf.parse("$date ${time.take(5)}")?.time ?: 0L) / 1000L
        } catch (_: Exception) {
            0L
        }
    }
}
