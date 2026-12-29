package com.example.model

enum class DataProvider(val id: String, val label: String, val shortLabel: String) {
    FOOTBALL_DATA("football_data", "football-data.org v4 (Gratis)", "football-data.org"),
    API_FOOTBALL("api_football", "API-Football v3", "API-Football");

    companion object {
        fun fromId(id: String?): DataProvider =
            entries.find { it.id == id } ?: FOOTBALL_DATA
    }
}

enum class LeagueConfig(
    val id: Int,
    val footballDataCode: String,
    val displayName: String,
    val shortName: String,
    val country: String,
    val flagEmoji: String
) {
    PREMIER_LEAGUE(39, "PL", "Premier League", "Premier", "Inglaterra", "🏴"),
    LALIGA(140, "PD", "LaLiga EA Sports", "LaLiga", "España", "🇪🇸"),
    SERIE_A(135, "SA", "Serie A", "Serie A", "Italia", "🇮🇹"),
    BUNDESLIGA(78, "BL1", "Bundesliga", "Bundesliga", "Alemania", "🇩🇪"),
    LIGUE_1(61, "FL1", "Ligue 1", "Ligue 1", "Francia", "🇫🇷"),
    PRIMEIRA_LIGA(94, "PPL", "Primeira Liga", "Portugal", "Portugal", "🇵🇹"),
    CHAMPIONS_LEAGUE(2, "CL", "UEFA Champions League", "Champions", "Europa", "🏆");

    companion object {
        fun fromId(id: Int): LeagueConfig? = entries.find { it.id == id }
        fun fromFootballDataCode(code: String): LeagueConfig? =
            entries.find { it.footballDataCode.equals(code, ignoreCase = true) }
    }
}

enum class MarketFilter(val label: String) {
    ONE_X_TWO("1X2"),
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
    val sourceProvider: DataProvider = DataProvider.FOOTBALL_DATA
) {
    val isFinished: Boolean
        get() = statusShort in setOf("FT", "AET", "PEN", "FINISHED")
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
    val leagueName: String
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
    val bookmakerName: String? = null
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
    val usedGemini: Boolean,
    val diScore: Int,
    val accessLevel: String,
    val invalidationScenario: String,
    val warningNote: String? = null
)

data class ApiQuotaInfo(
    val remaining: Int? = null,
    val limit: Int? = null
)

data class AppSettings(
    val dataProvider: DataProvider = DataProvider.FOOTBALL_DATA,
    val footballDataKey: String = "",
    val apiFootballKey: String = "",
    val geminiKey: String = "",
    val season: Int = 2026
) {
    val hasActiveProviderKey: Boolean
        get() = when (dataProvider) {
            DataProvider.FOOTBALL_DATA -> footballDataKey.isNotBlank()
            DataProvider.API_FOOTBALL -> apiFootballKey.isNotBlank()
        }
}
