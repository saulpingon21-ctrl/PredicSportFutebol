package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiFootballService
import com.example.data.ApiResult
import com.example.data.AppPreferences
import com.example.engine.AiAnalysisGenerator
import com.example.engine.PredictionEngine
import com.example.model.ApiQuotaInfo
import com.example.model.AppSettings
import com.example.model.FixtureItem
import com.example.model.LeagueConfig
import com.example.model.MarketFilter
import com.example.model.MatchDetailBundle
import com.example.model.MatchOdds
import com.example.model.MatchPrediction
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val settings: AppSettings,
    val selectedLeagueId: Int? = null, // null = Todas
    val selectedMarket: MarketFilter = MarketFilter.ONE_X_TWO,
    val fixtures: List<FixtureItem> = emptyList(),
    val results: List<FixtureItem> = emptyList(),
    val predictionsByFixture: Map<Int, MatchPrediction> = emptyMap(),
    val oddsByFixture: Map<Int, MatchOdds> = emptyMap(),
    val favoriteLeagueIds: Set<Int> = emptySet(),
    val favoriteFixtureIds: Set<Int> = emptySet(),
    val isLoadingHome: Boolean = false,
    val isLoadingResults: Boolean = false,
    val isLoadingStatsBatch: Boolean = false,
    val homeError: String? = null,
    val resultsError: String? = null,
    val usedSeasonMap: Map<Int, Int> = emptyMap(),
    val quotaInfo: ApiQuotaInfo = ApiQuotaInfo(),
    val selectedDetail: MatchDetailBundle? = null,
    val feedbackBanner: String? = null
) {
    val effectiveSeasonLabel: String
        get() {
            val seasons = usedSeasonMap.values.distinct().sorted()
            return when {
                seasons.isEmpty() -> settings.season.toString()
                seasons.size == 1 -> seasons.first().toString()
                else -> seasons.joinToString("/")
            }
        }
}

class PredicSportViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AppPreferences(application)
    private val apiService = ApiFootballService(preferences)

    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = preferences.loadSettings(),
            favoriteLeagueIds = preferences.loadFavoriteLeagues(),
            favoriteFixtureIds = preferences.loadFavoriteFixtures()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        if (_uiState.value.settings.apiFootballKey.isNotBlank()) {
            loadUpcomingFixtures(forceRefresh = false)
        }
    }

    fun selectLeagueFilter(leagueId: Int?) {
        _uiState.update { it.copy(selectedLeagueId = leagueId) }
        val current = _uiState.value
        if (current.settings.apiFootballKey.isNotBlank()) {
            val matchingFixtures = if (leagueId == null) current.fixtures else current.fixtures.filter { it.leagueId == leagueId }
            if (matchingFixtures.isNotEmpty()) {
                loadPredictionsForFixtures(matchingFixtures.take(6))
            }
        }
    }

    fun selectMarketFilter(market: MarketFilter) {
        _uiState.update { it.copy(selectedMarket = market) }
    }

    fun toggleFavoriteLeague(leagueId: Int) {
        val current = _uiState.value.favoriteLeagueIds
        val updated = if (leagueId in current) current - leagueId else current + leagueId
        preferences.saveFavoriteLeagues(updated)
        _uiState.update { it.copy(favoriteLeagueIds = updated) }
    }

    fun toggleFavoriteFixture(fixtureId: Int) {
        val current = _uiState.value.favoriteFixtureIds
        val updated = if (fixtureId in current) current - fixtureId else current + fixtureId
        preferences.saveFavoriteFixtures(updated)
        _uiState.update { it.copy(favoriteFixtureIds = updated) }
    }

    fun saveSettings(apiFootballKey: String, geminiKey: String, season: Int) {
        val cleanSeason = season.coerceIn(2015, 2035)
        preferences.saveSettings(apiFootballKey, geminiKey, cleanSeason)
        val newSettings = preferences.loadSettings()
        apiService.clearCache()
        _uiState.update {
            it.copy(
                settings = newSettings,
                fixtures = emptyList(),
                results = emptyList(),
                predictionsByFixture = emptyMap(),
                oddsByFixture = emptyMap(),
                usedSeasonMap = emptyMap(),
                homeError = null,
                resultsError = null,
                feedbackBanner = "Ajustes guardados"
            )
        }
        if (newSettings.apiFootballKey.isNotBlank()) {
            loadUpcomingFixtures(forceRefresh = true)
        }
    }

    fun clearCache() {
        apiService.clearCache()
        _uiState.update {
            it.copy(
                fixtures = emptyList(),
                results = emptyList(),
                predictionsByFixture = emptyMap(),
                oddsByFixture = emptyMap(),
                usedSeasonMap = emptyMap(),
                selectedDetail = null,
                homeError = null,
                resultsError = null,
                feedbackBanner = "Caché de sesión eliminada"
            )
        }
    }

    fun consumeFeedbackBanner() {
        _uiState.update { it.copy(feedbackBanner = null) }
    }

    fun loadUpcomingFixtures(forceRefresh: Boolean = false) {
        val settings = _uiState.value.settings
        if (settings.apiFootballKey.isBlank()) {
            _uiState.update {
                it.copy(
                    isLoadingHome = false,
                    homeError = "Configura tu clave de API-Football en Ajustes para cargar partidos reales."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHome = true, homeError = null) }
            val loadedFixtures = mutableListOf<FixtureItem>()
            val usedSeasons = mutableMapOf<Int, Int>()
            val errors = mutableListOf<String>()
            var hitQuota = false

            // Load sequentially per league to respect rate limits and fail fast on 401/429
            for (league in LeagueConfig.entries) {
                val res = apiService.fetchUpcomingFixturesForLeague(
                    apiKey = settings.apiFootballKey,
                    league = league,
                    requestedSeason = settings.season,
                    forceRefresh = forceRefresh
                )
                when (res) {
                    is ApiResult.Success -> {
                        loadedFixtures.addAll(res.data)
                        res.usedSeason?.let { usedSeasons[league.id] = it }
                    }
                    is ApiResult.Error -> {
                        errors.add("${league.shortName}: ${res.message}")
                        if (res.isQuotaLimit || res.isAuthError) {
                            hitQuota = true
                            break
                        }
                    }
                }
            }

            val sortedFixtures = loadedFixtures.sortedBy { it.timestampSeconds }
            val finalError = when {
                sortedFixtures.isEmpty() && errors.isNotEmpty() -> errors.first()
                hitQuota && errors.isNotEmpty() -> errors.first()
                sortedFixtures.isEmpty() -> "No se encontraron próximos partidos en las 5 ligas (temporada ${settings.season} / ${settings.season - 1})."
                else -> null
            }

            _uiState.update { state ->
                state.copy(
                    fixtures = sortedFixtures,
                    usedSeasonMap = usedSeasons,
                    isLoadingHome = false,
                    homeError = finalError,
                    quotaInfo = apiService.lastQuotaInfo
                )
            }

            // Pre-compute predictions using cached stats first; fetch limited batch if quota allows
            if (sortedFixtures.isNotEmpty()) {
                val initialPredictions = mutableMapOf<Int, MatchPrediction>()
                for (f in sortedFixtures) {
                    val h = apiService.getCachedTeamStats(f.homeTeam.id, f.leagueId, f.season)
                    val a = apiService.getCachedTeamStats(f.awayTeam.id, f.leagueId, f.season)
                    if (h != null && a != null) {
                        val hc = apiService.getCachedTeamCorners(f.homeTeam.id, f.season)
                        val ac = apiService.getCachedTeamCorners(f.awayTeam.id, f.season)
                        initialPredictions[f.id] = PredictionEngine.predict(h, a, hc, ac)
                    }
                }
                if (initialPredictions.isNotEmpty()) {
                    _uiState.update { it.copy(predictionsByFixture = it.predictionsByFixture + initialPredictions) }
                }

                // Fetch real team stats for up to 5 fixtures across leagues if remaining quota is healthy
                val remaining = apiService.lastQuotaInfo.remaining
                if (remaining == null || remaining > 15) {
                    loadPredictionsForFixtures(sortedFixtures.take(5))
                }
            }
        }
    }

    fun loadRecentResults(forceRefresh: Boolean = false) {
        val settings = _uiState.value.settings
        if (settings.apiFootballKey.isBlank()) {
            _uiState.update {
                it.copy(
                    isLoadingResults = false,
                    resultsError = "Configura tu clave de API-Football en Ajustes."
                )
            }
            return
        }
        if (!forceRefresh && _uiState.value.results.isNotEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingResults = true, resultsError = null) }
            val loaded = mutableListOf<FixtureItem>()
            var lastErr: String? = null
            for (league in LeagueConfig.entries) {
                val res = apiService.fetchRecentResultsForLeague(
                    apiKey = settings.apiFootballKey,
                    league = league,
                    requestedSeason = settings.season,
                    forceRefresh = forceRefresh
                )
                when (res) {
                    is ApiResult.Success -> loaded.addAll(res.data)
                    is ApiResult.Error -> {
                        lastErr = res.message
                        if (res.isAuthError || res.isQuotaLimit) break
                    }
                }
            }
            _uiState.update {
                it.copy(
                    results = loaded.sortedByDescending { f -> f.timestampSeconds },
                    isLoadingResults = false,
                    resultsError = if (loaded.isEmpty()) lastErr ?: "Sin resultados recientes disponibles." else null,
                    quotaInfo = apiService.lastQuotaInfo
                )
            }
        }
    }

    private fun loadPredictionsForFixtures(fixtures: List<FixtureItem>) {
        val settings = _uiState.value.settings
        if (settings.apiFootballKey.isBlank()) return
        val pending = fixtures.filter { !_uiState.value.predictionsByFixture.containsKey(it.id) }
        if (pending.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStatsBatch = true) }
            val newPredictions = mutableMapOf<Int, MatchPrediction>()
            for (fixture in pending) {
                val remaining = apiService.lastQuotaInfo.remaining
                if (remaining != null && remaining <= 6) break

                val homeRes = apiService.fetchTeamStatistics(
                    apiKey = settings.apiFootballKey,
                    teamId = fixture.homeTeam.id,
                    teamName = fixture.homeTeam.name,
                    leagueId = fixture.leagueId,
                    season = fixture.season
                )
                val awayRes = apiService.fetchTeamStatistics(
                    apiKey = settings.apiFootballKey,
                    teamId = fixture.awayTeam.id,
                    teamName = fixture.awayTeam.name,
                    leagueId = fixture.leagueId,
                    season = fixture.season
                )

                val homeStats = (homeRes as? ApiResult.Success)?.data
                val awayStats = (awayRes as? ApiResult.Success)?.data
                val homeCorners = apiService.getCachedTeamCorners(fixture.homeTeam.id, fixture.season)
                val awayCorners = apiService.getCachedTeamCorners(fixture.awayTeam.id, fixture.season)
                val prediction = PredictionEngine.predict(homeStats, awayStats, homeCorners, awayCorners)
                newPredictions[fixture.id] = prediction

                if ((homeRes is ApiResult.Error && homeRes.isQuotaLimit) ||
                    (awayRes is ApiResult.Error && awayRes.isQuotaLimit)
                ) {
                    break
                }
            }
            if (newPredictions.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        predictionsByFixture = state.predictionsByFixture + newPredictions,
                        quotaInfo = apiService.lastQuotaInfo
                    )
                }
            }
            _uiState.update { it.copy(isLoadingStatsBatch = false, quotaInfo = apiService.lastQuotaInfo) }
        }
    }

    fun openMatchDetail(fixture: FixtureItem, forceRefresh: Boolean = false) {
        val existingPred = _uiState.value.predictionsByFixture[fixture.id]
            ?: PredictionEngine.predict(
                homeStats = apiService.getCachedTeamStats(fixture.homeTeam.id, fixture.leagueId, fixture.season),
                awayStats = apiService.getCachedTeamStats(fixture.awayTeam.id, fixture.leagueId, fixture.season),
                homeCorners = apiService.getCachedTeamCorners(fixture.homeTeam.id, fixture.season),
                awayCorners = apiService.getCachedTeamCorners(fixture.awayTeam.id, fixture.season)
            )
        val existingOdds = _uiState.value.oddsByFixture[fixture.id] ?: apiService.getCachedOdds(fixture.id)

        val initialBundle = MatchDetailBundle(
            fixture = fixture,
            prediction = existingPred,
            odds = existingOdds,
            isLoadingDetails = true
        )
        _uiState.update { it.copy(selectedDetail = initialBundle) }

        val settings = _uiState.value.settings
        if (settings.apiFootballKey.isBlank()) {
            _uiState.update { state ->
                state.copy(
                    selectedDetail = state.selectedDetail?.copy(
                        isLoadingDetails = false,
                        detailError = "Configura tu clave de API-Football en Ajustes."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            coroutineScope {
                val homeStatsDef = async {
                    apiService.fetchTeamStatistics(
                        settings.apiFootballKey,
                        fixture.homeTeam.id,
                        fixture.homeTeam.name,
                        fixture.leagueId,
                        fixture.season,
                        forceRefresh = forceRefresh
                    )
                }
                val awayStatsDef = async {
                    apiService.fetchTeamStatistics(
                        settings.apiFootballKey,
                        fixture.awayTeam.id,
                        fixture.awayTeam.name,
                        fixture.leagueId,
                        fixture.season,
                        forceRefresh = forceRefresh
                    )
                }
                val h2hDef = async {
                    apiService.fetchHeadToHead(
                        settings.apiFootballKey,
                        fixture.homeTeam.id,
                        fixture.awayTeam.id,
                        forceRefresh = forceRefresh
                    )
                }
                val oddsDef = async {
                    apiService.fetchFixtureOdds(
                        settings.apiFootballKey,
                        fixture.id,
                        forceRefresh = forceRefresh
                    )
                }

                val results = awaitAll(homeStatsDef, awayStatsDef, h2hDef, oddsDef)
                val homeRes = results[0] as ApiResult<*>
                val awayRes = results[1] as ApiResult<*>
                val h2hRes = results[2] as ApiResult<*>
                val oddsRes = results[3] as ApiResult<*>

                val homeStats = (homeRes as? ApiResult.Success)?.data as? com.example.model.TeamGoalStats
                val awayStats = (awayRes as? ApiResult.Success)?.data as? com.example.model.TeamGoalStats
                @Suppress("UNCHECKED_CAST")
                val h2hList = ((h2hRes as? ApiResult.Success)?.data as? List<com.example.model.HeadToHeadMatch>).orEmpty()
                val oddsData = (oddsRes as? ApiResult.Success)?.data as? MatchOdds

                val homeCorners = apiService.getCachedTeamCorners(fixture.homeTeam.id, fixture.season)
                val awayCorners = apiService.getCachedTeamCorners(fixture.awayTeam.id, fixture.season)
                val prediction = PredictionEngine.predict(homeStats, awayStats, homeCorners, awayCorners)

                val errorMsg = when {
                    homeRes is ApiResult.Error && homeRes.isQuotaLimit -> homeRes.message
                    awayRes is ApiResult.Error && awayRes.isQuotaLimit -> awayRes.message
                    homeRes is ApiResult.Error && awayRes is ApiResult.Error -> homeRes.message
                    else -> null
                }

                val diScore = PredictionEngine.calculateDiScore(prediction, h2hList.size, oddsData != null)
                val accessLevel = if (prediction.hasVerifiableData) "A" else "C"
                val fallbackAi = AiAnalysisGenerator.buildDeterministicFallback(
                    fixture = fixture,
                    prediction = prediction,
                    h2h = h2hList,
                    diScore = diScore,
                    accessLevel = accessLevel
                )

                _uiState.update { state ->
                    val current = state.selectedDetail
                    val updatedDetail = if (current?.fixture?.id == fixture.id) {
                        current.copy(
                            prediction = prediction,
                            odds = oddsData,
                            h2h = h2hList,
                            isLoadingDetails = false,
                            detailError = errorMsg,
                            aiAnalysis = fallbackAi
                        )
                    } else {
                        current
                    }
                    state.copy(
                        predictionsByFixture = state.predictionsByFixture + (fixture.id to prediction),
                        oddsByFixture = if (oddsData != null) state.oddsByFixture + (fixture.id to oddsData) else state.oddsByFixture,
                        selectedDetail = updatedDetail,
                        quotaInfo = apiService.lastQuotaInfo
                    )
                }
            }
        }
    }

    fun consultRealCornersForSelected() {
        val detail = _uiState.value.selectedDetail ?: return
        val fixture = detail.fixture
        val settings = _uiState.value.settings
        if (settings.apiFootballKey.isBlank()) return

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    selectedDetail = state.selectedDetail?.copy(
                        isLoadingCorners = true,
                        cornersError = null
                    )
                )
            }

            val homeRes = apiService.fetchTeamCorners(settings.apiFootballKey, fixture.homeTeam.id, fixture.season)
            val awayRes = apiService.fetchTeamCorners(settings.apiFootballKey, fixture.awayTeam.id, fixture.season)

            val homeCorners = (homeRes as? ApiResult.Success)?.data as? com.example.model.TeamCornersData
            val awayCorners = (awayRes as? ApiResult.Success)?.data as? com.example.model.TeamCornersData

            val errorMsg = when {
                homeRes is ApiResult.Error -> homeRes.message
                awayRes is ApiResult.Error -> awayRes.message
                homeCorners == null || awayCorners == null -> "No calculable: sin datos de córners"
                else -> null
            }

            val updatedPred = PredictionEngine.predict(
                homeStats = detail.prediction.homeStats,
                awayStats = detail.prediction.awayStats,
                homeCorners = homeCorners,
                awayCorners = awayCorners
            )
            val diScore = PredictionEngine.calculateDiScore(updatedPred, detail.h2h.size, detail.odds != null)
            val accessLevel = if (updatedPred.hasVerifiableData) "A" else "C"
            val refreshedAi = AiAnalysisGenerator.buildDeterministicFallback(
                fixture = fixture,
                prediction = updatedPred,
                h2h = detail.h2h,
                diScore = diScore,
                accessLevel = accessLevel
            )

            _uiState.update { state ->
                val updated = state.selectedDetail?.takeIf { it.fixture.id == fixture.id }?.copy(
                    prediction = updatedPred,
                    isLoadingCorners = false,
                    cornersError = errorMsg,
                    aiAnalysis = refreshedAi
                ) ?: state.selectedDetail
                state.copy(
                    predictionsByFixture = state.predictionsByFixture + (fixture.id to updatedPred),
                    selectedDetail = updated,
                    quotaInfo = apiService.lastQuotaInfo
                )
            }
        }
    }

    fun generateAiAnalysisForSelected() {
        val detail = _uiState.value.selectedDetail ?: return
        val fixture = detail.fixture
        val prediction = detail.prediction
        val geminiKey = _uiState.value.settings.geminiKey
        val diScore = PredictionEngine.calculateDiScore(prediction, detail.h2h.size, detail.odds != null)
        val accessLevel = if (prediction.hasVerifiableData) "A" else "C"

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(selectedDetail = state.selectedDetail?.copy(isLoadingAi = true))
            }

            val result = if (geminiKey.isNotBlank()) {
                val prompt = AiAnalysisGenerator.buildPrompt(
                    fixture = fixture,
                    prediction = prediction,
                    h2h = detail.h2h,
                    odds = detail.odds,
                    diScore = diScore,
                    accessLevel = accessLevel
                )
                val geminiText = apiService.fetchGeminiNarrative(geminiKey, prompt)
                if (!geminiText.isNullOrBlank()) {
                    com.example.model.AiAnalysisResult(
                        narrative = geminiText,
                        usedGemini = true,
                        diScore = diScore,
                        accessLevel = accessLevel,
                        invalidationScenario = "Eventos de alta varianza como tarjeta roja temprana, penal fortuito, cambios tácticos extremos o clima severo pueden desviar el resultado respecto a las medias históricas del modelo."
                    )
                } else {
                    AiAnalysisGenerator.buildDeterministicFallback(
                        fixture = fixture,
                        prediction = prediction,
                        h2h = detail.h2h,
                        diScore = diScore,
                        accessLevel = accessLevel,
                        warningNote = "No se pudo conectar con Gemini (clave inválida o cuota). Se muestra el resumen determinista local con los mismos datos reales."
                    )
                }
            } else {
                AiAnalysisGenerator.buildDeterministicFallback(
                    fixture = fixture,
                    prediction = prediction,
                    h2h = detail.h2h,
                    diScore = diScore,
                    accessLevel = accessLevel,
                    warningNote = "Gemini Key no configurada en Ajustes. Se muestra el resumen determinista local."
                )
            }

            _uiState.update { state ->
                val updated = state.selectedDetail?.takeIf { it.fixture.id == fixture.id }?.copy(
                    aiAnalysis = result,
                    isLoadingAi = false
                ) ?: state.selectedDetail
                state.copy(selectedDetail = updated)
            }
        }
    }

    fun getFixtureById(fixtureId: Int): FixtureItem? {
        val state = _uiState.value
        return state.fixtures.find { it.id == fixtureId }
            ?: state.results.find { it.id == fixtureId }
            ?: state.selectedDetail?.fixture?.takeIf { it.id == fixtureId }
    }
}
