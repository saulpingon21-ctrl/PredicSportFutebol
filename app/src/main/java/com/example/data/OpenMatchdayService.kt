package com.example.data

import com.example.model.DataSourceType
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.LeagueConfig
import com.example.model.MatchOdds
import com.example.model.TeamCornersData
import com.example.model.TeamExtendedStats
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
 * Source A: Open Matchday (https://github.com/oladeeayo/open-matchday, branch master).
 *
 * Discovers real CSV files via GitHub Git Trees API, downloads fixtures/results/odds CSVs
 * from raw.githubusercontent.com, caches per session, and derives verified team stats
 * (goals, corners, shots, shots on target, fouls, cards, possession, xG) and H2H matches.
 * Empty CSV fields are ALWAYS parsed as null (never 0).
 */
class OpenMatchdayService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var discoveredPaths: Set<String> = emptySet()

    private val resultsCache = ConcurrentHashMap<String, List<ParsedResultRow>>()
    private val fixturesCache = ConcurrentHashMap<String, List<FixtureItem>>()
    private val oddsCache = ConcurrentHashMap<String, Map<String, MatchOdds>>()
    private val teamGoalStatsCache = ConcurrentHashMap<String, TeamGoalStats>()
    private val teamCornersCache = ConcurrentHashMap<String, TeamCornersData>()
    private val teamExtendedCache = ConcurrentHashMap<String, TeamExtendedStats>()

    @Volatile
    var lastTreeStatus: String? = null
        private set

    fun clearCache() {
        discoveredPaths = emptySet()
        resultsCache.clear()
        fixturesCache.clear()
        oddsCache.clear()
        teamGoalStatsCache.clear()
        teamCornersCache.clear()
        teamExtendedCache.clear()
        lastTreeStatus = null
    }

    suspend fun discoverCsvPaths(forceRefresh: Boolean = false): ApiResult<Set<String>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh && discoveredPaths.isNotEmpty()) {
                return@withContext ApiResult.Success(discoveredPaths, sourceLabel = DataSourceType.OPEN_MATCHDAY.label)
            }
            val url = "https://api.github.com/repos/oladeeayo/open-matchday/git/trees/master?recursive=1"
            val bodyRes = executeGet(url, acceptJson = true)
            when (bodyRes) {
                is ApiResult.Error -> {
                    lastTreeStatus = bodyRes.message
                    bodyRes
                }
                is ApiResult.Success -> {
                    try {
                        val root = JSONObject(bodyRes.data)
                        val tree = root.optJSONArray("tree")
                            ?: return@withContext ApiResult.Error("Árbol CSV vacío en Open Matchday.")
                        val targetFolders = LeagueConfig.entries.map { "data/${it.openMatchdayFolder}/" }
                        val csvs = mutableSetOf<String>()
                        for (i in 0 until tree.length()) {
                            val obj = tree.optJSONObject(i) ?: continue
                            val path = obj.optString("path", "")
                            if (path.endsWith(".csv") && targetFolders.any { path.startsWith(it) }) {
                                csvs.add(path)
                            }
                        }
                        discoveredPaths = csvs
                        lastTreeStatus = "${csvs.size} archivos CSV descubiertos"
                        ApiResult.Success(csvs, sourceLabel = DataSourceType.OPEN_MATCHDAY.label)
                    } catch (e: Exception) {
                        ApiResult.Error("Error al leer índice de Open Matchday: ${e.localizedMessage ?: "formato inválido"}")
                    }
                }
            }
        }

    suspend fun fetchLeagueBundle(
        league: LeagueConfig,
        seasonYear: Int,
        seasonCode: String,
        forceRefresh: Boolean = false
    ): ApiResult<Pair<List<FixtureItem>, List<FixtureItem>>> = withContext(Dispatchers.IO) {
        val key = "${league.openMatchdayFolder}_$seasonCode"
        if (!forceRefresh && fixturesCache.containsKey(key) && resultsCache.containsKey(key)) {
            val up = fixturesCache[key].orEmpty()
            val fin = resultsCache[key].orEmpty().map { it.toFixtureItem() }.sortedByDescending { it.timestampSeconds }
            return@withContext ApiResult.Success(up to fin, usedSeason = seasonYear, sourceLabel = DataSourceType.OPEN_MATCHDAY.label)
        }

        val paths = discoveredPaths
        val resultsPath = resolvePath(paths, league.openMatchdayFolder, "results", seasonCode)
        val fixturesPath = resolvePath(paths, league.openMatchdayFolder, "fixtures", seasonCode)
        val oddsPath = resolvePath(paths, league.openMatchdayFolder, "odds_fixtures", seasonCode)

        val resultsRes = executeGet(RAW_BASE + resultsPath)
        val fixturesRes = executeGet(RAW_BASE + fixturesPath)

        if (resultsRes is ApiResult.Error && fixturesRes is ApiResult.Error) {
            return@withContext resultsRes
        }

        val parsedResults = if (resultsRes is ApiResult.Success) {
            parseResultsCsv(resultsRes.data, league, seasonYear)
        } else {
            emptyList()
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val parsedFixtures = if (fixturesRes is ApiResult.Success) {
            parseFixturesCsv(fixturesRes.data, league, seasonYear)
                .filter { it.timestampSeconds >= nowSec - 7200L }
                .sortedBy { it.timestampSeconds }
        } else {
            emptyList()
        }

        // Optional real prematch odds CSV (never fabricated if absent)
        if (oddsPath != null && (forceRefresh || !oddsCache.containsKey(key))) {
            val oddsRes = executeGet(RAW_BASE + oddsPath)
            if (oddsRes is ApiResult.Success) {
                oddsCache[key] = parseOddsFixturesCsv(oddsRes.data)
            }
        }

        if (parsedResults.isNotEmpty()) {
            resultsCache[key] = parsedResults
            computeAndCacheTeamStats(parsedResults, league.id, seasonYear)
        }
        if (parsedFixtures.isNotEmpty()) {
            fixturesCache[key] = parsedFixtures
        }

        val finishedFixtures = parsedResults
            .map { it.toFixtureItem() }
            .sortedByDescending { it.timestampSeconds }

        ApiResult.Success(
            data = parsedFixtures.take(10) to finishedFixtures.take(10),
            usedSeason = seasonYear,
            sourceLabel = DataSourceType.OPEN_MATCHDAY.label
        )
    }

    fun getCachedTeamGoalStats(teamName: String, leagueId: Int, seasonYear: Int): TeamGoalStats? =
        teamGoalStatsCache[teamKey(teamName, leagueId, seasonYear)]
            ?: teamGoalStatsCache.entries.firstOrNull { (k, _) ->
                k.endsWith("_${leagueId}_$seasonYear") && namesRoughlyMatch(k.substringBefore("_${leagueId}_"), teamName)
            }?.value

    fun getCachedTeamCorners(teamName: String, leagueId: Int, seasonYear: Int): TeamCornersData? =
        teamCornersCache[teamKey(teamName, leagueId, seasonYear)]
            ?: teamCornersCache.entries.firstOrNull { (k, _) ->
                k.endsWith("_${leagueId}_$seasonYear") && namesRoughlyMatch(k.substringBefore("_${leagueId}_"), teamName)
            }?.value

    fun getCachedExtendedStats(teamName: String, leagueId: Int, seasonYear: Int): TeamExtendedStats? =
        teamExtendedCache[teamKey(teamName, leagueId, seasonYear)]
            ?: teamExtendedCache.entries.firstOrNull { (k, _) ->
                k.endsWith("_${leagueId}_$seasonYear") && namesRoughlyMatch(k.substringBefore("_${leagueId}_"), teamName)
            }?.value

    fun getCachedOddsForFixture(fixture: FixtureItem, seasonCode: String): MatchOdds? {
        val league = LeagueConfig.fromId(fixture.leagueId) ?: return null
        val map = oddsCache["${league.openMatchdayFolder}_$seasonCode"] ?: return null
        val exactKey = "${norm(fixture.homeTeam.name)}|${norm(fixture.awayTeam.name)}"
        return map[exactKey]
            ?: map.entries.firstOrNull { (k, _) ->
                val parts = k.split("|")
                parts.size == 2 && namesRoughlyMatch(parts[0], fixture.homeTeam.name) && namesRoughlyMatch(parts[1], fixture.awayTeam.name)
            }?.value
    }

    fun getCachedH2H(leagueId: Int, homeName: String, awayName: String): List<HeadToHeadMatch> {
        val matching = resultsCache.values.flatten()
            .filter { row ->
                row.league.id == leagueId &&
                    ((namesRoughlyMatch(row.home, homeName) && namesRoughlyMatch(row.away, awayName)) ||
                        (namesRoughlyMatch(row.home, awayName) && namesRoughlyMatch(row.away, homeName)))
            }
            .sortedByDescending { it.timestampSeconds }
            .take(5)

        return matching.map { row ->
            HeadToHeadMatch(
                fixtureId = row.fixtureId,
                isoDate = row.isoDate,
                timestampSeconds = row.timestampSeconds,
                homeTeamName = row.home,
                awayTeamName = row.away,
                homeTeamId = stableId(row.home),
                awayTeamId = stableId(row.away),
                homeGoals = row.ftHome ?: 0,
                awayGoals = row.ftAway ?: 0,
                leagueName = row.league.displayName,
                sourceLabel = DataSourceType.OPEN_MATCHDAY.label
            )
        }
    }

    private fun resolvePath(paths: Set<String>, folder: String, prefix: String, seasonCode: String): String? {
        val exact = "data/$folder/${prefix}_$seasonCode.csv"
        if (paths.isEmpty() || exact in paths) {
            return if (prefix == "odds_fixtures" && paths.isNotEmpty() && exact !in paths) null else exact
        }
        return paths.filter { it.startsWith("data/$folder/${prefix}_") }.maxOrNull()
            ?: if (prefix == "odds_fixtures") null else exact
    }

    private fun computeAndCacheTeamStats(rows: List<ParsedResultRow>, leagueId: Int, seasonYear: Int) {
        class Acc(val name: String) {
            var played = 0
            var gf = 0
            var ga = 0
            val corners = mutableListOf<Int>()
            val shots = mutableListOf<Int>()
            val onTarget = mutableListOf<Int>()
            val fouls = mutableListOf<Int>()
            val yellow = mutableListOf<Int>()
            val red = mutableListOf<Int>()
            val possession = mutableListOf<Double>()
            val xg = mutableListOf<Double>()
        }

        val map = mutableMapOf<String, Acc>()
        fun addSide(
            team: String,
            gf: Int,
            ga: Int,
            c: Int?,
            s: Int?,
            sot: Int?,
            f: Int?,
            y: Int?,
            r: Int?,
            poss: Double?,
            x: Double?
        ) {
            val acc = map.getOrPut(norm(team)) { Acc(team) }
            acc.played += 1
            acc.gf += gf
            acc.ga += ga
            if (c != null) acc.corners.add(c)
            if (s != null) acc.shots.add(s)
            if (sot != null) acc.onTarget.add(sot)
            if (f != null) acc.fouls.add(f)
            if (y != null) acc.yellow.add(y)
            if (r != null) acc.red.add(r)
            if (poss != null) acc.possession.add(poss)
            if (x != null) acc.xg.add(x)
        }

        for (row in rows) {
            val fh = row.ftHome ?: continue
            val fa = row.ftAway ?: continue
            addSide(
                row.home, fh, fa,
                row.homeCorners, row.homeShots, row.homeTarget, row.homeFouls,
                row.homeYellow, row.homeRed, row.homePossession, row.homeXg
            )
            addSide(
                row.away, fa, fh,
                row.awayCorners, row.awayShots, row.awayTarget, row.awayFouls,
                row.awayYellow, row.awayRed, row.awayPossession, row.awayXg
            )
        }

        for ((normName, acc) in map) {
            val key = "${normName}_${leagueId}_$seasonYear"
            teamGoalStatsCache[key] = TeamGoalStats(
                teamId = stableId(acc.name),
                teamName = acc.name,
                leagueId = leagueId,
                season = seasonYear,
                played = acc.played,
                goalsFor = acc.gf,
                goalsAgainst = acc.ga
            )
            if (acc.corners.size >= 3) {
                teamCornersCache[key] = TeamCornersData(
                    teamId = stableId(acc.name),
                    averageCorners = acc.corners.average(),
                    sampleMatches = acc.corners.size,
                    matchCornerCounts = acc.corners.toList()
                )
            }
            teamExtendedCache[key] = TeamExtendedStats(
                teamName = acc.name,
                sampleMatches = acc.played,
                avgShots = acc.shots.takeIf { it.isNotEmpty() }?.average(),
                avgShotsOnTarget = acc.onTarget.takeIf { it.isNotEmpty() }?.average(),
                avgCorners = acc.corners.takeIf { it.isNotEmpty() }?.average(),
                avgFouls = acc.fouls.takeIf { it.isNotEmpty() }?.average(),
                avgYellowCards = acc.yellow.takeIf { it.isNotEmpty() }?.average(),
                avgRedCards = acc.red.takeIf { it.isNotEmpty() }?.average(),
                avgPossession = acc.possession.takeIf { it.isNotEmpty() }?.average(),
                avgXg = acc.xg.takeIf { it.isNotEmpty() }?.average(),
                sourceLabel = DataSourceType.OPEN_MATCHDAY.label
            )
        }
    }

    private fun parseResultsCsv(csv: String, league: LeagueConfig, seasonYear: Int): List<ParsedResultRow> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return emptyList()
        val header = parseCsvLine(lines.first()).mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()

        fun col(row: List<String>, name: String): String? =
            header[name]?.let { idx -> row.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } }

        val out = mutableListOf<ParsedResultRow>()
        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            val date = col(cols, "date") ?: continue
            val time = col(cols, "time") ?: "15:00"
            val home = col(cols, "home") ?: continue
            val away = col(cols, "away") ?: continue
            val ftHome = col(cols, "ft_home")?.toIntOrNull()
            val ftAway = col(cols, "ft_away")?.toIntOrNull()
            if (ftHome == null || ftAway == null) continue
            val iso = "${date}T${time.take(5)}:00Z"
            val ts = parseIsoUtc(date, time)
            out.add(
                ParsedResultRow(
                    fixtureId = stableId("om_${league.id}_${date}_${home}_${away}"),
                    league = league,
                    season = seasonYear,
                    round = col(cols, "gw")?.let { "Jornada $it" },
                    isoDate = iso,
                    timestampSeconds = ts,
                    home = home,
                    away = away,
                    ftHome = ftHome,
                    ftAway = ftAway,
                    homeCorners = col(cols, "home_corners")?.toIntOrNull(),
                    awayCorners = col(cols, "away_corners")?.toIntOrNull(),
                    homeShots = col(cols, "home_shots")?.toIntOrNull(),
                    awayShots = col(cols, "away_shots")?.toIntOrNull(),
                    homeTarget = col(cols, "home_target")?.toIntOrNull(),
                    awayTarget = col(cols, "away_target")?.toIntOrNull(),
                    homeFouls = col(cols, "home_fouls")?.toIntOrNull(),
                    awayFouls = col(cols, "away_fouls")?.toIntOrNull(),
                    homeYellow = col(cols, "home_yellow")?.toIntOrNull(),
                    awayYellow = col(cols, "away_yellow")?.toIntOrNull(),
                    homeRed = col(cols, "home_red")?.toIntOrNull(),
                    awayRed = col(cols, "away_red")?.toIntOrNull(),
                    homePossession = col(cols, "home_possession")?.toDoubleOrNull(),
                    awayPossession = col(cols, "away_possession")?.toDoubleOrNull(),
                    homeXg = col(cols, "home_xg")?.toDoubleOrNull(),
                    awayXg = col(cols, "away_xg")?.toDoubleOrNull(),
                    homeLogoUrl = firstCol(cols, header, HOME_LOGO_COLS),
                    awayLogoUrl = firstCol(cols, header, AWAY_LOGO_COLS),
                    homeTeamIdRaw = firstCol(cols, header, HOME_ID_COLS),
                    awayTeamIdRaw = firstCol(cols, header, AWAY_ID_COLS)
                )
            )
        }
        return out
    }

    private fun parseFixturesCsv(csv: String, league: LeagueConfig, seasonYear: Int): List<FixtureItem> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return emptyList()
        val header = parseCsvLine(lines.first()).mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()

        fun col(row: List<String>, name: String): String? =
            header[name]?.let { idx -> row.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } }

        val out = mutableListOf<FixtureItem>()
        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            val date = col(cols, "date") ?: continue
            val time = col(cols, "time") ?: "15:00"
            val home = col(cols, "home") ?: continue
            val away = col(cols, "away") ?: continue
            val iso = "${date}T${time.take(5)}:00Z"
            out.add(
                FixtureItem(
                    id = stableId("om_${league.id}_${date}_${home}_${away}"),
                    leagueId = league.id,
                    leagueName = league.displayName,
                    leagueCountry = league.country,
                    leagueFlag = league.flagEmoji,
                    season = seasonYear,
                    timestampSeconds = parseIsoUtc(date, time),
                    isoDate = iso,
                    statusShort = "NS",
                    statusLong = "Programado",
                    venueName = null,
                    round = col(cols, "gw")?.let { "Jornada $it" },
                    homeTeam = TeamInfo(
                        id = stableId(home),
                        name = home,
                        logoUrl = TeamLogoResolver.resolveLogoUrl(
                            teamName = home,
                            csvLogoUrl = firstCol(cols, header, HOME_LOGO_COLS),
                            csvTeamId = firstCol(cols, header, HOME_ID_COLS)
                        )
                    ),
                    awayTeam = TeamInfo(
                        id = stableId(away),
                        name = away,
                        logoUrl = TeamLogoResolver.resolveLogoUrl(
                            teamName = away,
                            csvLogoUrl = firstCol(cols, header, AWAY_LOGO_COLS),
                            csvTeamId = firstCol(cols, header, AWAY_ID_COLS)
                        )
                    ),
                    sourceType = DataSourceType.OPEN_MATCHDAY,
                    sourceLabel = DataSourceType.OPEN_MATCHDAY.label
                )
            )
        }
        return out
    }

    private fun parseOddsFixturesCsv(csv: String): Map<String, MatchOdds> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return emptyMap()
        val header = parseCsvLine(lines.first()).mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()
        fun col(row: List<String>, name: String): String? =
            header[name]?.let { idx -> row.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } }

        val map = mutableMapOf<String, MatchOdds>()
        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            val home = col(cols, "home") ?: continue
            val away = col(cols, "away") ?: continue
            val homeOdds = col(cols, "home_odds")?.toDoubleOrNull()
            val drawOdds = col(cols, "draw_odds")?.toDoubleOrNull()
            val awayOdds = col(cols, "away_odds")?.toDoubleOrNull()
            val bttsYes = col(cols, "btts_yes")?.toDoubleOrNull()
            val over25 = col(cols, "over25")?.toDoubleOrNull()
            val book = col(cols, "over25_book")
            if (homeOdds == null && drawOdds == null && awayOdds == null && bttsYes == null && over25 == null) continue
            map["${norm(home)}|${norm(away)}"] = MatchOdds(
                homeWin = homeOdds,
                draw = drawOdds,
                awayWin = awayOdds,
                over25 = over25,
                under25 = null,
                bttsYes = bttsYes,
                bttsNo = null,
                bookmakerName = book,
                sourceLabel = DataSourceType.OPEN_MATCHDAY.label
            )
        }
        return map
    }

    private fun executeGet(url: String, acceptJson: Boolean = false): ApiResult<String> {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "PredicSportIA/1.0")
            if (acceptJson) reqBuilder.header("Accept", "application/vnd.github+json")
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return ApiResult.Error(
                        "HTTP ${resp.code} al consultar Open Matchday.",
                        httpCode = resp.code,
                        isQuotaLimit = resp.code == 429 || resp.code == 403
                    )
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return ApiResult.Error("Respuesta vacía de Open Matchday.")
                }
                ApiResult.Success(body)
            }
        } catch (e: IOException) {
            ApiResult.Error("Sin conexión con Open Matchday: ${e.localizedMessage ?: "error de red"}")
        } catch (e: Exception) {
            ApiResult.Error("Error en Open Matchday: ${e.localizedMessage ?: "desconocido"}")
        }
    }

    private fun parseIsoUtc(date: String, time: String): Long {
        return try {
            val hhmm = if (time.length >= 5) time.take(5) else "15:00"
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("Europe/Madrid")
            (sdf.parse("$date $hhmm")?.time ?: 0L) / 1000L
        } catch (_: Exception) {
            0L
        }
    }

    private data class ParsedResultRow(
        val fixtureId: Int,
        val league: LeagueConfig,
        val season: Int,
        val round: String?,
        val isoDate: String,
        val timestampSeconds: Long,
        val home: String,
        val away: String,
        val ftHome: Int?,
        val ftAway: Int?,
        val homeCorners: Int?,
        val awayCorners: Int?,
        val homeShots: Int?,
        val awayShots: Int?,
        val homeTarget: Int?,
        val awayTarget: Int?,
        val homeFouls: Int?,
        val awayFouls: Int?,
        val homeYellow: Int?,
        val awayYellow: Int?,
        val homeRed: Int?,
        val awayRed: Int?,
        val homePossession: Double?,
        val awayPossession: Double?,
        val homeXg: Double?,
        val awayXg: Double?,
        val homeLogoUrl: String? = null,
        val awayLogoUrl: String? = null,
        val homeTeamIdRaw: String? = null,
        val awayTeamIdRaw: String? = null
    ) {
        fun toFixtureItem(): FixtureItem = FixtureItem(
            id = fixtureId,
            leagueId = league.id,
            leagueName = league.displayName,
            leagueCountry = league.country,
            leagueFlag = league.flagEmoji,
            season = season,
            timestampSeconds = timestampSeconds,
            isoDate = isoDate,
            statusShort = "FT",
            statusLong = "Finalizado",
            venueName = null,
            round = round,
            homeTeam = TeamInfo(
                id = stableId(home),
                name = home,
                logoUrl = TeamLogoResolver.resolveLogoUrl(home, homeLogoUrl, homeTeamIdRaw)
            ),
            awayTeam = TeamInfo(
                id = stableId(away),
                name = away,
                logoUrl = TeamLogoResolver.resolveLogoUrl(away, awayLogoUrl, awayTeamIdRaw)
            ),
            homeGoals = ftHome,
            awayGoals = ftAway,
            sourceType = DataSourceType.OPEN_MATCHDAY,
            sourceLabel = DataSourceType.OPEN_MATCHDAY.label
        )
    }

    companion object {
        const val RAW_BASE = "https://raw.githubusercontent.com/oladeeayo/open-matchday/master/"

        private val HOME_LOGO_COLS = listOf("home_logo", "home_crest", "home_image", "home_badge", "home_team_logo", "logo_home")
        private val AWAY_LOGO_COLS = listOf("away_logo", "away_crest", "away_image", "away_badge", "away_team_logo", "logo_away")
        private val HOME_ID_COLS = listOf("home_team_id", "home_id", "home_api_id")
        private val AWAY_ID_COLS = listOf("away_team_id", "away_id", "away_api_id")

        private fun firstCol(row: List<String>, header: Map<String, Int>, names: List<String>): String? {
            for (name in names) {
                val value = header[name]?.let { idx -> row.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() } }
                if (value != null) return value
            }
            return null
        }

        fun parseCsvLine(line: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    c == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    c == ',' && !inQuotes -> {
                        result.add(current.toString())
                        current.clear()
                    }
                    c != '\r' -> current.append(c)
                }
                i++
            }
            result.add(current.toString())
            return result
        }

        private fun teamKey(name: String, leagueId: Int, season: Int): String =
            "${norm(name)}_${leagueId}_$season"

        fun norm(name: String): String = name.lowercase(Locale.US)
            .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
            .replace("ü", "u").replace("ö", "o").replace("ä", "a").replace("ñ", "n").replace("ç", "c")
            .replace(Regex("[^a-z0-9]"), "")

        fun namesRoughlyMatch(a: String, b: String): Boolean {
            val na = norm(a)
            val nb = norm(b)
            if (na.isEmpty() || nb.isEmpty()) return false
            return na == nb || na.contains(nb) || nb.contains(na)
        }

        fun stableId(seed: String): Int = abs(seed.hashCode()).let { if (it == 0) 1 else it }
    }
}
