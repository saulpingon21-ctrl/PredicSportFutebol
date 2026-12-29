package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiProviderService
import com.example.data.ApiResult
import com.example.data.AppPreferences
import com.example.data.HighlightlyService
import com.example.data.OpenFootballService
import com.example.data.OpenMatchdayService
import com.example.data.OpenPlayService
import com.example.data.TeamLogoResolver
import com.example.engine.AiAnalysisGenerator
import com.example.engine.PredictionEngine
import com.example.model.AiAnalysisResult
import com.example.model.AiProvider
import com.example.model.AppSettings
import com.example.model.DataSourceType
import com.example.model.FixtureItem
import com.example.model.LeagueConfig
import com.example.model.MarketFilter
import com.example.model.MatchDetailBundle
import com.example.model.MatchOdds
import com.example.model.MatchPrediction
import com.example.model.OpenPlayBacktestSummary
import com.example.model.OpenPlayReleaseInfo
import com.example.model.SourceHealth
import com.example.model.SourceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MainUiState(
    val settings: AppSettings,
    val selectedLeagueId: Int? = null,
    val selectedMarket: MarketFilter = MarketFilter.ONE_X_TWO,
    val fixtures: List<FixtureItem> = emptyList(),
    val results: List<FixtureItem> = emptyList(),
    val predictionsByFixture: Map<Int, MatchPrediction> = emptyMap(),
    val oddsByFixture: Map<Int, MatchOdds> = emptyMap(),
    val favoriteLeagueIds: Set<Int> = emptySet(),
    val favoriteFixtureIds: Set<Int> = emptySet(),
    val isLoadingHome: Boolean = false,
    val isLoadingResults: Boolean = false,
    val homeError: String? = null,
    val resultsError: String? = null,
    val sourceHealth: List<SourceHealth> = emptyList(),
    val openPlayReleases: List<OpenPlayReleaseInfo> = emptyList(),
    val openPlayBacktest: OpenPlayBacktestSummary? = null,
    val openPlayError: String? = null,
    val isCheckingSources: Boolean = false,
    val selectedDetail: MatchDetailBundle? = null,
    val isTestingAi: Boolean = false,
    val aiTestStatus: String? = null,
    val aiTestSuccess: Boolean = false,
    val feedbackBanner: String? = null
) {
    val effectiveSeasonLabel: String
        get() = "${settings.season}/${(settings.season + 1) % 100}"
}

class PredicSportViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AppPreferences(application)
    private val openMatchday = OpenMatchdayService()
    private val highlightly = HighlightlyService()
    private val openFootball = OpenFootballService()
    private val openPlay = OpenPlayService()
    private val aiProviderService = AiProviderService()

    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = preferences.loadSettings(),
            favoriteLeagueIds = preferences.loadFavoriteLeagues(),
            favoriteFixtureIds = preferences.loadFavoriteFixtures()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        TeamLogoResolver.init(application)
        refreshAllData(forceRefresh = false)
    }

    fun selectLeagueFilter(leagueId: Int?) {
        _uiState.update { it.copy(selectedLeagueId = leagueId) }
    }

    fun selectMarketFilter(market: MarketFilter) {
        _uiState.update { it.copy(selectedMarket = market) }
    }

    fun toggleFavoriteLeague(leagueId: Int) {
        val updated = _uiState.value.favoriteLeagueIds.let { if (leagueId in it) it - leagueId else it + leagueId }
        preferences.saveFavoriteLeagues(updated)
        _uiState.update { it.copy(favoriteLeagueIds = updated) }
    }

    fun toggleFavoriteFixture(fixtureId: Int) {
        val updated = _uiState.value.favoriteFixtureIds.let { if (fixtureId in it) it - fixtureId else it + fixtureId }
        preferences.saveFavoriteFixtures(updated)
        _uiState.update { it.copy(favoriteFixtureIds = updated) }
    }

    fun saveSettings(
        highlightlyKey: String,
        highlightlyBaseUrl: String,
        geminiKey: String,
        groqKey: String,
        openRouterKey: String,
        primaryAiProvider: AiProvider,
        season: Int
    ) {
        val cleanSeason = season.coerceIn(2015, 2035)
        preferences.saveSettings(
            highlightlyKey = highlightlyKey,
            highlightlyBaseUrl = highlightlyBaseUrl,
            geminiKey = geminiKey,
            groqKey = groqKey,
            openRouterKey = openRouterKey,
            primaryAiProvider = primaryAiProvider,
            season = cleanSeason
        )
        val newSettings = preferences.loadSettings()
        clearAllServiceCaches()
        _uiState.update {
            it.copy(
                settings = newSettings,
                fixtures = emptyList(),
                results = emptyList(),
                predictionsByFixture = emptyMap(),
                oddsByFixture = emptyMap(),
                homeError = null,
                resultsError = null,
                feedbackBanner = "Ajustes guardados"
            )
        }
        refreshAllData(forceRefresh = true)
    }

    fun clearCache() {
        clearAllServiceCaches()
        preferences.clearSessionCache()
        _uiState.update {
            it.copy(
                fixtures = emptyList(),
                results = emptyList(),
                predictionsByFixture = emptyMap(),
                oddsByFixture = emptyMap(),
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

    private fun clearAllServiceCaches() {
        openMatchday.clearCache()
        highlightly.clearCache()
        openFootball.clearCache()
        aiProviderService.clearCache()
        TeamLogoResolver.clearHighlightlyLogos()
    }

    fun testAiConnection(
        geminiKey: String,
        groqKey: String,
        openRouterKey: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingAi = true, aiTestStatus = null) }
            val result = aiProviderService.testConnection(geminiKey, groqKey, openRouterKey)
            _uiState.update {
                it.copy(
                    isTestingAi = false,
                    aiTestStatus = result.summary,
                    aiTestSuccess = result.isSuccess
                )
            }
        }
    }

    /**
     * Loads real data from Open Matchday (primary), falls back per-league to OpenFootball (backup),
     * checks Highlightly status (if configured), and checks OpenPlay release metadata.
     */
    fun refreshAllData(forceRefresh: Boolean = false) {
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingHome = true,
                    isLoadingResults = true,
                    isCheckingSources = true,
                    homeError = null,
                    resultsError = null
                )
            }

            // 1. Discover Open Matchday CSV tree
            val treeRes = openMatchday.discoverCsvPaths(forceRefresh = forceRefresh)
            val omUpcoming = mutableListOf<FixtureItem>()
            val omFinished = mutableListOf<FixtureItem>()
            val omMissingLeagues = mutableListOf<LeagueConfig>()
            var omErrorMsg: String? = null

            for (league in LeagueConfig.entries) {
                val res = openMatchday.fetchLeagueBundle(
                    league = league,
                    seasonYear = settings.season,
                    seasonCode = settings.seasonCode,
                    forceRefresh = forceRefresh
                )
                when (res) {
                    is ApiResult.Success -> {
                        val (up, fin) = res.data
                        if (up.isEmpty() && fin.isEmpty()) {
                            omMissingLeagues.add(league)
                        } else {
                            omUpcoming.addAll(up)
                            omFinished.addAll(fin)
                            if (up.isEmpty()) omMissingLeagues.add(league)
                        }
                    }
                    is ApiResult.Error -> {
                        omErrorMsg = res.message
                        omMissingLeagues.add(league)
                    }
                }
            }

            // 2. OpenFootball backup for any league that failed or lacked upcoming fixtures
            val ofUpcoming = mutableListOf<FixtureItem>()
            val ofFinished = mutableListOf<FixtureItem>()
            var ofUsedForBackup = false
            var ofErrorMsg: String? = null
            for (league in omMissingLeagues) {
                if (league.openFootballFile.isBlank()) continue
                val backupRes = openFootball.fetchLeagueBackup(
                    league = league,
                    seasonYear = settings.season,
                    seasonFolder = settings.seasonFolder,
                    forceRefresh = forceRefresh
                )
                when (backupRes) {
                    is ApiResult.Success -> {
                        ofUsedForBackup = true
                        ofUpcoming.addAll(backupRes.data.first)
                        ofFinished.addAll(backupRes.data.second)
                    }
                    is ApiResult.Error -> ofErrorMsg = backupRes.message
                }
            }

            val allUpcoming = (omUpcoming + ofUpcoming).sortedBy { it.timestampSeconds }
            val allFinished = (omFinished + ofFinished).sortedByDescending { it.timestampSeconds }

            // 3. Calculate real predictions using PredictionEngine (NO hardcoded percentages)
            val predictions = mutableMapOf<Int, MatchPrediction>()
            val oddsMap = mutableMapOf<Int, MatchOdds>()
            for (f in allUpcoming + allFinished) {
                val isOm = f.sourceType == DataSourceType.OPEN_MATCHDAY
                val hStats = if (isOm) {
                    openMatchday.getCachedTeamGoalStats(f.homeTeam.name, f.leagueId, f.season)
                } else {
                    openFootball.getCachedTeamGoalStats(f.homeTeam.name, f.leagueId, f.season)
                }
                val aStats = if (isOm) {
                    openMatchday.getCachedTeamGoalStats(f.awayTeam.name, f.leagueId, f.season)
                } else {
                    openFootball.getCachedTeamGoalStats(f.awayTeam.name, f.leagueId, f.season)
                }
                val hCorners = if (isOm) openMatchday.getCachedTeamCorners(f.homeTeam.name, f.leagueId, f.season) else null
                val aCorners = if (isOm) openMatchday.getCachedTeamCorners(f.awayTeam.name, f.leagueId, f.season) else null
                predictions[f.id] = PredictionEngine.predict(hStats, aStats, hCorners, aCorners)

                if (isOm) {
                    openMatchday.getCachedOddsForFixture(f, settings.seasonCode)?.let { oddsMap[f.id] = it }
                }
            }

            // 4. Build live source health status
            val nowLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val omHealth = when {
                omUpcoming.isNotEmpty() || omFinished.isNotEmpty() -> SourceHealth(
                    source = DataSourceType.OPEN_MATCHDAY,
                    state = SourceState.CONNECTED,
                    detail = openMatchday.lastTreeStatus ?: "${omUpcoming.size} próximos · ${omFinished.size} resultados con córners/tiros/xG",
                    itemCount = omUpcoming.size + omFinished.size,
                    updatedAtLabel = nowLabel
                )
                treeRes is ApiResult.Error && treeRes.isQuotaLimit -> SourceHealth(
                    source = DataSourceType.OPEN_MATCHDAY,
                    state = SourceState.QUOTA_EXCEEDED,
                    detail = treeRes.message,
                    updatedAtLabel = nowLabel
                )
                else -> SourceHealth(
                    source = DataSourceType.OPEN_MATCHDAY,
                    state = SourceState.ERROR,
                    detail = omErrorMsg ?: (treeRes as? ApiResult.Error)?.message ?: "Sin CSV disponibles para ${settings.seasonCode}.",
                    updatedAtLabel = nowLabel
                )
            }

            val ofHealth = when {
                ofUsedForBackup && (ofUpcoming.isNotEmpty() || ofFinished.isNotEmpty()) -> SourceHealth(
                    source = DataSourceType.OPEN_FOOTBALL,
                    state = SourceState.BACKUP,
                    detail = "Activo como respaldo (${ofUpcoming.size} próximos · ${ofFinished.size} resultados, openfootball/football.json).",
                    itemCount = ofUpcoming.size + ofFinished.size,
                    updatedAtLabel = nowLabel
                )
                ofErrorMsg != null -> SourceHealth(
                    source = DataSourceType.OPEN_FOOTBALL,
                    state = SourceState.ERROR,
                    detail = ofErrorMsg,
                    updatedAtLabel = nowLabel
                )
                else -> SourceHealth(
                    source = DataSourceType.OPEN_FOOTBALL,
                    state = SourceState.BACKUP,
                    detail = "En espera (openfootball/football.json ${settings.seasonFolder} disponible si falta alguna liga).",
                    updatedAtLabel = nowLabel
                )
            }

            val hlHealth = checkHighlightlyHealth(settings, nowLabel)
            val opStateTuple = checkOpenPlayHealth(nowLabel)

            _uiState.update { state ->
                state.copy(
                    fixtures = allUpcoming,
                    results = allFinished,
                    predictionsByFixture = predictions,
                    oddsByFixture = oddsMap,
                    isLoadingHome = false,
                    isLoadingResults = false,
                    isCheckingSources = false,
                    homeError = if (allUpcoming.isEmpty()) omErrorMsg ?: ofErrorMsg ?: "No se encontraron partidos próximos para ${state.effectiveSeasonLabel}." else null,
                    resultsError = if (allFinished.isEmpty()) "Sin resultados recientes disponibles." else null,
                    sourceHealth = listOf(omHealth, hlHealth, ofHealth, opStateTuple.first),
                    openPlayReleases = opStateTuple.second,
                    openPlayError = opStateTuple.third
                )
            }
        }
    }

    private suspend fun checkHighlightlyHealth(settings: AppSettings, nowLabel: String): SourceHealth {
        if (settings.highlightlyKey.isBlank()) {
            return SourceHealth(
                source = DataSourceType.HIGHLIGHTLY,
                state = SourceState.NOT_CONFIGURED,
                detail = "Introduce Highlightly API Key en Ajustes para H2H, box-score y comparación prematch."
            )
        }
        return when (val res = highlightly.pingStatus(settings.highlightlyBaseUrl, settings.highlightlyKey)) {
            is ApiResult.Success -> SourceHealth(
                source = DataSourceType.HIGHLIGHTLY,
                state = SourceState.CONNECTED,
                detail = "${res.data} partidos hoy vía ${settings.highlightlyBaseUrl}.",
                itemCount = res.data,
                updatedAtLabel = nowLabel
            )
            is ApiResult.Error -> SourceHealth(
                source = DataSourceType.HIGHLIGHTLY,
                state = if (res.isQuotaLimit) SourceState.QUOTA_EXCEEDED else SourceState.ERROR,
                detail = res.message,
                updatedAtLabel = nowLabel
            )
        }
    }

    private suspend fun checkOpenPlayHealth(nowLabel: String): Triple<SourceHealth, List<OpenPlayReleaseInfo>, String?> {
        val currentBacktest = _uiState.value.openPlayBacktest
        return when (val res = openPlay.fetchReleasesMetadata()) {
            is ApiResult.Success -> {
                val count = res.data.size
                val health = SourceHealth(
                    source = DataSourceType.OPEN_PLAY,
                    state = SourceState.HISTORICAL,
                    detail = if (currentBacktest != null) {
                        "Local importado: ${currentBacktest.fileName} (${currentBacktest.rowCount} filas) · $count releases GitHub."
                    } else {
                        "$count releases detectados en GitHub (sin descarga automática de Parquet)."
                    },
                    itemCount = currentBacktest?.rowCount ?: count,
                    updatedAtLabel = nowLabel
                )
                Triple(health, res.data, null)
            }
            is ApiResult.Error -> {
                val health = SourceHealth(
                    source = DataSourceType.OPEN_PLAY,
                    state = if (currentBacktest != null) SourceState.HISTORICAL else SourceState.ERROR,
                    detail = if (currentBacktest != null) {
                        "Backtest local activo: ${currentBacktest.fileName} (${currentBacktest.rowCount} filas)."
                    } else res.message,
                    itemCount = currentBacktest?.rowCount ?: 0,
                    updatedAtLabel = nowLabel
                )
                Triple(health, emptyList(), res.message)
            }
        }
    }

    fun importOpenPlayLocalFile(fileName: String, content: String) {
        val parsed = openPlay.parseLocalBacktestFile(fileName, content)
        parsed.onSuccess { summary ->
            val nowLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            _uiState.update { state ->
                val updatedHealth = state.sourceHealth.map { h ->
                    if (h.source == DataSourceType.OPEN_PLAY) {
                        h.copy(
                            state = SourceState.HISTORICAL,
                            detail = "Backtest local: ${summary.fileName} (${summary.rowCount} filas${if (summary.hasXg) ", con xG" else ""}).",
                            itemCount = summary.rowCount,
                            updatedAtLabel = nowLabel
                        )
                    } else h
                }
                state.copy(
                    openPlayBacktest = summary,
                    openPlayError = null,
                    sourceHealth = updatedHealth,
                    feedbackBanner = "Importado ${summary.fileName} (${summary.rowCount} filas)"
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    openPlayError = "No se pudo leer el archivo: ${err.localizedMessage ?: "formato inválido"}",
                    feedbackBanner = "Error al importar CSV/JSON"
                )
            }
        }
    }

    fun openMatchDetail(fixture: FixtureItem, forceRefresh: Boolean = false) {
        val isOm = fixture.sourceType == DataSourceType.OPEN_MATCHDAY
        val settings = _uiState.value.settings
        val hStats = if (isOm) {
            openMatchday.getCachedTeamGoalStats(fixture.homeTeam.name, fixture.leagueId, fixture.season)
        } else {
            openFootball.getCachedTeamGoalStats(fixture.homeTeam.name, fixture.leagueId, fixture.season)
        }
        val aStats = if (isOm) {
            openMatchday.getCachedTeamGoalStats(fixture.awayTeam.name, fixture.leagueId, fixture.season)
        } else {
            openFootball.getCachedTeamGoalStats(fixture.awayTeam.name, fixture.leagueId, fixture.season)
        }
        val hCorners = if (isOm) openMatchday.getCachedTeamCorners(fixture.homeTeam.name, fixture.leagueId, fixture.season) else null
        val aCorners = if (isOm) openMatchday.getCachedTeamCorners(fixture.awayTeam.name, fixture.leagueId, fixture.season) else null
        val hExt = if (isOm) openMatchday.getCachedExtendedStats(fixture.homeTeam.name, fixture.leagueId, fixture.season) else null
        val aExt = if (isOm) openMatchday.getCachedExtendedStats(fixture.awayTeam.name, fixture.leagueId, fixture.season) else null
        val odds = _uiState.value.oddsByFixture[fixture.id]
            ?: if (isOm) openMatchday.getCachedOddsForFixture(fixture, settings.seasonCode) else null
        val h2hLocal = if (isOm) openMatchday.getCachedH2H(fixture.leagueId, fixture.homeTeam.name, fixture.awayTeam.name) else emptyList()

        val prediction = _uiState.value.predictionsByFixture[fixture.id]
            ?: PredictionEngine.predict(hStats, aStats, hCorners, aCorners)

        val diScore = PredictionEngine.calculateDiScore(prediction, h2hLocal.size, odds != null)
        val accessLevel = if (prediction.hasVerifiableData) "A" else "C"
        val localAi = AiAnalysisGenerator.buildDeterministicFallback(
            fixture = fixture,
            prediction = prediction,
            h2h = h2hLocal,
            diScore = diScore,
            accessLevel = accessLevel
        )

        val initialBundle = MatchDetailBundle(
            fixture = fixture,
            prediction = prediction,
            odds = odds,
            homeExtendedStats = hExt,
            awayExtendedStats = aExt,
            h2h = h2hLocal,
            isLoadingDetails = settings.highlightlyKey.isNotBlank(),
            cornersError = if (prediction.cornersPrediction == null) "No calculable: sin datos verificables" else null,
            aiAnalysis = localAi
        )
        _uiState.update { it.copy(selectedDetail = initialBundle) }

        // Optional Highlightly enrichment (never blocks local PredictionEngine calculations)
        if (settings.highlightlyKey.isNotBlank()) {
            viewModelScope.launch {
                val hlRes = highlightly.enrichFixtureComparison(
                    baseUrl = settings.highlightlyBaseUrl,
                    apiKey = settings.highlightlyKey,
                    fixture = fixture
                )
                val hlRef = (hlRes as? ApiResult.Success)?.data
                val hlErr = (hlRes as? ApiResult.Error)?.takeIf { it.isQuotaLimit || it.isAuthError }?.message
                val updatedDi = PredictionEngine.calculateDiScore(prediction, h2hLocal.size, odds != null)
                val refreshedAi = AiAnalysisGenerator.buildDeterministicFallback(
                    fixture = fixture,
                    prediction = prediction,
                    h2h = h2hLocal,
                    highlightlyRef = hlRef,
                    diScore = updatedDi,
                    accessLevel = accessLevel
                )
                _uiState.update { state ->
                    val current = state.selectedDetail?.takeIf { it.fixture.id == fixture.id } ?: return@update state
                    val updatedFixture = if (hlRef?.homeLogoUrl != null || hlRef?.awayLogoUrl != null) {
                        current.fixture.copy(
                            homeTeam = current.fixture.homeTeam.copy(
                                logoUrl = hlRef.homeLogoUrl ?: current.fixture.homeTeam.logoUrl
                            ),
                            awayTeam = current.fixture.awayTeam.copy(
                                logoUrl = hlRef.awayLogoUrl ?: current.fixture.awayTeam.logoUrl
                            )
                        )
                    } else current.fixture
                    state.copy(
                        fixtures = if (updatedFixture !== current.fixture) {
                            state.fixtures.map { if (it.id == updatedFixture.id) updatedFixture else it }
                        } else state.fixtures,
                        results = if (updatedFixture !== current.fixture) {
                            state.results.map { if (it.id == updatedFixture.id) updatedFixture else it }
                        } else state.results,
                        selectedDetail = current.copy(
                            fixture = updatedFixture,
                            highlightlyRef = hlRef,
                            isLoadingDetails = false,
                            detailError = hlErr,
                            aiAnalysis = refreshedAi
                        )
                    )
                }
            }
        }
    }

    fun consultRealCornersForSelected() {
        val detail = _uiState.value.selectedDetail ?: return
        val fixture = detail.fixture
        val settings = _uiState.value.settings
        val hCorners = openMatchday.getCachedTeamCorners(fixture.homeTeam.name, fixture.leagueId, fixture.season)
        val aCorners = openMatchday.getCachedTeamCorners(fixture.awayTeam.name, fixture.leagueId, fixture.season)
        val updatedPred = PredictionEngine.predict(detail.prediction.homeStats, detail.prediction.awayStats, hCorners, aCorners)
        _uiState.update { state ->
            val current = state.selectedDetail?.takeIf { it.fixture.id == fixture.id } ?: return@update state
            state.copy(
                predictionsByFixture = state.predictionsByFixture + (fixture.id to updatedPred),
                selectedDetail = current.copy(
                    prediction = updatedPred,
                    isLoadingCorners = false,
                    cornersError = if (updatedPred.cornersPrediction == null) {
                        if (settings.highlightlyKey.isBlank()) {
                            "No calculable: sin datos verificables de córners para estos clubes."
                        } else {
                            "No calculable: sin muestra suficiente de córners reales."
                        }
                    } else null
                )
            )
        }
    }

    fun generateAiAnalysisForSelected() {
        val detail = _uiState.value.selectedDetail ?: return
        val fixture = detail.fixture
        val prediction = detail.prediction
        val settings = _uiState.value.settings
        val diScore = PredictionEngine.calculateDiScore(prediction, detail.h2h.size, detail.odds != null)
        val accessLevel = if (prediction.hasVerifiableData) "A" else "C"

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(selectedDetail = state.selectedDetail?.copy(isLoadingAi = true))
            }

            val prompt = AiAnalysisGenerator.buildPrompt(
                fixture = fixture,
                prediction = prediction,
                h2h = detail.h2h,
                odds = detail.odds,
                highlightlyRef = detail.highlightlyRef,
                diScore = diScore,
                accessLevel = accessLevel
            )

            val outcome = aiProviderService.generateNarrativeWithDiagnostics(
                settings = settings,
                systemInstruction = AiAnalysisGenerator.SYSTEM_INSTRUCTION,
                userPrompt = prompt
            )
            val aiResp = outcome.response
            val result = if (aiResp != null) {
                AiAnalysisResult(
                    narrative = aiResp.text,
                    providerUsed = aiResp.providerUsed,
                    diScore = diScore,
                    accessLevel = accessLevel,
                    invalidationScenario = "Eventos de alta varianza como tarjeta roja temprana, penal fortuito, rotaciones masivas o clima severo pueden desviar el resultado respecto a las tasas históricas del modelo.",
                    warningNote = aiResp.diagnosticLine?.let { "Respaldo automático (${aiResp.modelUsed}) · $it" }
                )
            } else {
                AiAnalysisGenerator.buildDeterministicFallback(
                    fixture = fixture,
                    prediction = prediction,
                    h2h = detail.h2h,
                    highlightlyRef = detail.highlightlyRef,
                    diScore = diScore,
                    accessLevel = accessLevel,
                    warningNote = outcome.diagnosticLine
                )
            }

            _uiState.update { state ->
                val current = state.selectedDetail?.takeIf { it.fixture.id == fixture.id } ?: return@update state
                state.copy(
                    selectedDetail = current.copy(
                        aiAnalysis = result,
                        isLoadingAi = false
                    )
                )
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
