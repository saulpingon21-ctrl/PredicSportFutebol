package com.example.model

enum class DataSourceType(val id: String, val label: String, val shortLabel: String) {
    OPEN_MATCHDAY("open_matchday", "Open Matchday", "Open Matchday"),
    HIGHLIGHTLY("highlightly", "Highlightly", "Highlightly"),
    OPEN_FOOTBALL("open_football", "OpenFootball", "OpenFootball"),
    OPEN_PLAY("open_play", "OpenPlay (histórico)", "OpenPlay (histórico)")
}

enum class SourceState(val label: String) {
    CONNECTED("Conectada"),
    BACKUP("Respaldo"),
    HISTORICAL("Histórico"),
    NOT_CONFIGURED("No configurada"),
    ERROR("Error"),
    QUOTA_EXCEEDED("Cuota agotada")
}

data class SourceHealth(
    val source: DataSourceType,
    val state: SourceState,
    val detail: String,
    val itemCount: Int = 0,
    val updatedAtLabel: String? = null
)

enum class AiProvider(val id: String, val label: String) {
    GROQ("groq", "Groq"),
    OPEN_ROUTER("openrouter", "OpenRouter"),
    GEMINI("gemini", "Gemini"),
    LOCAL("local", "Resumen local determinista");

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.find { it.id == id } ?: GROQ
    }
}

enum class LeagueConfig(
    val id: Int,
    val openMatchdayFolder: String,
    val openFootballFile: String,
    val displayName: String,
    val shortName: String,
    val country: String,
    val flagEmoji: String
) {
    PREMIER_LEAGUE(39, "ENG_1_premier-league", "en.1.json", "Premier League", "Premier", "Inglaterra", "🏴"),
    LALIGA(140, "ESP_1_la-liga", "es.1.json", "LaLiga EA Sports", "LaLiga", "España", "🇪🇸"),
    SERIE_A(135, "ITA_1_serie-a", "it.1.json", "Serie A", "Serie A", "Italia", "🇮🇹"),
    BUNDESLIGA(78, "GER_1_bundesliga", "de.1.json", "Bundesliga", "Bundesliga", "Alemania", "🇩🇪"),
    LIGUE_1(61, "FRA_1_ligue-1", "fr.1.json", "Ligue 1", "Ligue 1", "Francia", "🇫🇷"),
    PRIMEIRA_LIGA(94, "POR_1_primeira-liga", "pt.1.json", "Primeira Liga", "Portugal", "Portugal", "🇵🇹"),
    CHAMPIONS_LEAGUE(2, "UEFA_1_champions-league", "", "UEFA Champions League", "Champions", "Europa", "🏆");

    companion object {
        fun fromId(id: Int): LeagueConfig? = entries.find { it.id == id }
        fun fromOpenMatchdayFolder(folder: String): LeagueConfig? =
            entries.find { it.openMatchdayFolder.equals(folder, ignoreCase = true) }
    }
}

enum class MarketFilter(val label: String) {
    ONE_X_TWO("1X2"),
    DOUBLE_CHANCE("Doble oport."),
    OVER_UNDER("Más/Menos"),
    BTTS("Ambos marcan"),
    CORNERS("Córners")
}

enum class DetailTab(val label: String) {
    GENERAL("General"),
    PREDICTIONS("Pronósticos"),
    STATS("Estadísticas"),
    H2H("H2H"),
    AI("Análisis IA")
}

enum class BottomNavDestination(val route: String, val label: String) {
    PREDICTIONS("home", "Pronósticos"),
    ANALYSIS("analysis", "Análisis"),
    FAVORITES("favorites", "Favoritos"),
    RESULTS("results", "Resultados")
}

data class TeamInfo(
    val id: Int,
    val name: String,
    val logoUrl: String
)

data class FixtureItem(
    val id: Int,
    val leagueId: Int,
    val leagueName: String,
    val leagueCountry: String,
    val leagueFlag: String,
    val season: Int,
    val timestampSeconds: Long,
    val isoDate: String,
    val statusShort: String,
    val statusLong: String,
    val venueName: String?,
    val round: String?,
    val homeTeam: TeamInfo,
    val awayTeam: TeamInfo,
    val homeGoals: Int? = null,
    val awayGoals: Int? = null,
    val sourceType: DataSourceType = DataSourceType.OPEN_MATCHDAY,
    val sourceLabel: String = DataSourceType.OPEN_MATCHDAY.label
) {
    val isFinished: Boolean
        get() = statusShort in setOf("FT", "AET", "PEN", "FINISHED") && homeGoals != null && awayGoals != null
}

data class TeamGoalStats(
    val teamId: Int,
    val teamName: String,
    val leagueId: Int,
    val season: Int,
    val played: Int,
    val goalsFor: Int,
    val goalsAgainst: Int
)

/**
 * Extended verified match averages from Open Matchday CSV or Highlightly box-score.
 * Any missing value MUST remain null (never 0).
 */
data class TeamExtendedStats(
    val teamName: String,
    val sampleMatches: Int,
    val avgShots: Double? = null,
    val avgShotsOnTarget: Double? = null,
    val avgCorners: Double? = null,
    val avgFouls: Double? = null,
    val avgYellowCards: Double? = null,
    val avgRedCards: Double? = null,
    val avgPossession: Double? = null,
    val avgXg: Double? = null,
    val sourceLabel: String = DataSourceType.OPEN_MATCHDAY.label
)

data class HeadToHeadMatch(
    val fixtureId: Int,
    val isoDate: String,
    val timestampSeconds: Long,
    val homeTeamName: String,
    val awayTeamName: String,
    val homeTeamId: Int,
    val awayTeamId: Int,
    val homeGoals: Int,
    val awayGoals: Int,
    val leagueName: String,
    val sourceLabel: String = DataSourceType.OPEN_MATCHDAY.label
)

data class TeamCornersData(
    val teamId: Int,
    val averageCorners: Double,
    val sampleMatches: Int,
    val matchCornerCounts: List<Int>
)

data class MatchOdds(
    val homeWin: Double? = null,
    val draw: Double? = null,
    val awayWin: Double? = null,
    val over25: Double? = null,
    val under25: Double? = null,
    val bttsYes: Double? = null,
    val bttsNo: Double? = null,
    val over95Corners: Double? = null,
    val under95Corners: Double? = null,
    val bookmakerName: String? = null,
    val sourceLabel: String = DataSourceType.OPEN_MATCHDAY.label
)

data class HighlightlyReference(
    val matchId: String,
    val homeProbPct: Int? = null,
    val drawProbPct: Int? = null,
    val awayProbPct: Int? = null,
    val summaryNote: String? = null,
    val statsPairs: List<Pair<String, String>> = emptyList(),
    val homeLogoUrl: String? = null,
    val awayLogoUrl: String? = null
)

data class OpenPlayReleaseInfo(
    val tagName: String,
    val name: String,
    val publishedAt: String,
    val assetNames: List<String>
)

data class OpenPlayBacktestSummary(
    val fileName: String,
    val rowCount: Int,
    val hasXg: Boolean,
    val leaguesDetected: List<String>,
    val avgGoalsPerMatch: Double?,
    val homeWinRatePct: Int?,
    val drawRatePct: Int?,
    val awayWinRatePct: Int?
)

data class ExactScorePrediction(
    val homeGoals: Int,
    val awayGoals: Int,
    val rawProbability: Double,
    val percentage: Int
) {
    val label: String get() = "$homeGoals - $awayGoals"
}

data class OverUnderLine(
    val line: Double,
    val overProbability: Double,
    val underProbability: Double,
    val overPct: Int,
    val underPct: Int,
    val overFairOdds: String,
    val underFairOdds: String
)

data class DoubleChancePick(
    val code: String,
    val percentage: Double,
    val label: String,
    val fairOdds: String = "—"
)

data class CornersPrediction(
    val homeAvgCorners: Double,
    val awayAvgCorners: Double,
    val homeSampleSize: Int,
    val awaySampleSize: Int,
    val expectedTotalCorners: Double,
    val lines: List<OverUnderLine>
) {
    fun lineFor(target: Double): OverUnderLine? = lines.find { kotlin.math.abs(it.line - target) < 0.01 }
}

data class MatchPrediction(
    val hasVerifiableData: Boolean,
    val statusMessage: String? = null,
    val homeStats: TeamGoalStats? = null,
    val awayStats: TeamGoalStats? = null,
    val muHome: Double = 1.50,
    val muAway: Double = 1.10,
    val shrinkageK: Double = 6.0,
    val rho: Double = -0.10,
    val attHome: Double = 0.0,
    val defHome: Double = 0.0,
    val attAway: Double = 0.0,
    val defAway: Double = 0.0,
    val lambdaHome: Double = 0.0,
    val lambdaAway: Double = 0.0,
    val matrixNormalizedSum: Double = 0.0,
    val probHome: Double = 0.0,
    val probDraw: Double = 0.0,
    val probAway: Double = 0.0,
    val pctHome: Int = 0,
    val pctDraw: Int = 0,
    val pctAway: Int = 0,
    val doubleChance1X: Int = 0,
    val doubleChance12: Int = 0,
    val doubleChanceX2: Int = 0,
    val doubleChance1XPct: Double = 0.0,
    val doubleChance12Pct: Double = 0.0,
    val doubleChanceX2Pct: Double = 0.0,
    val safestDoubleChance: DoubleChancePick? = null,
    val over15Pct: Int = 0,
    val under15Pct: Int = 0,
    val over15FairOdds: String = "—",
    val under15FairOdds: String = "—",
    val bttsYesProb: Double = 0.0,
    val bttsNoProb: Double = 0.0,
    val bttsYesPct: Int = 0,
    val bttsNoPct: Int = 0,
    val goalLines: List<OverUnderLine> = emptyList(),
    val top3ExactScores: List<ExactScorePrediction> = emptyList(),
    val fairOddsHome: String = "—",
    val fairOddsDraw: String = "—",
    val fairOddsAway: String = "—",
    val fairOddsBttsYes: String = "—",
    val fairOddsBttsNo: String = "—",
    val cornersPrediction: CornersPrediction? = null
) {
    fun goalLineFor(target: Double): OverUnderLine? = goalLines.find { kotlin.math.abs(it.line - target) < 0.01 }
}

data class MatchDetailBundle(
    val fixture: FixtureItem,
    val prediction: MatchPrediction,
    val odds: MatchOdds? = null,
    val homeExtendedStats: TeamExtendedStats? = null,
    val awayExtendedStats: TeamExtendedStats? = null,
    val highlightlyRef: HighlightlyReference? = null,
    val h2h: List<HeadToHeadMatch> = emptyList(),
    val isLoadingCorners: Boolean = false,
    val cornersError: String? = null,
    val isLoadingDetails: Boolean = false,
    val detailError: String? = null,
    val aiAnalysis: AiAnalysisResult? = null,
    val isLoadingAi: Boolean = false
)

enum class EvidenceTag(val emoji: String, val label: String) {
    VERIFIED("🔵", "verificado"),
    PROBABLE("🟡", "probable"),
    MODEL_ESTIMATE("🔴", "estimación del modelo"),
    UNVERIFIED("⚪", "no verificado")
}

data class AiAnalysisResult(
    val narrative: String,
    val providerUsed: AiProvider,
    val diScore: Int,
    val accessLevel: String,
    val invalidationScenario: String,
    val warningNote: String? = null
)

data class AppSettings(
    val highlightlyKey: String = "",
    val highlightlyBaseUrl: String = DEFAULT_HIGHLIGHTLY_BASE_URL,
    val geminiKey: String = "",
    val groqKey: String = "",
    val openRouterKey: String = "",
    val primaryAiProvider: AiProvider = AiProvider.GROQ,
    val season: Int = 2026
) {
    val seasonCode: String
        get() = "${season % 100}${(season + 1) % 100}"

    val seasonFolder: String
        get() = "$season-${(season + 1) % 100}"

    companion object {
        const val DEFAULT_HIGHLIGHTLY_BASE_URL = "https://soccer.highlightly.net"
    }
}
