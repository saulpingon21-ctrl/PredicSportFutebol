package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.PredictionEngine
import com.example.model.FixtureItem
import com.example.model.LeagueConfig
import com.example.model.MarketFilter
import com.example.model.MatchPrediction
import com.example.ui.MainUiState
import com.example.ui.components.BrandLogoBadge
import com.example.ui.components.DarkCardContainer
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.TeamLogoImage
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.FavoriteGreen
import com.example.ui.theme.FavoriteGreenBg
import com.example.ui.theme.LossRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.util.DateFormatUtil

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onSelectLeague: (Int?) -> Unit,
    onSelectMarket: (MarketFilter) -> Unit,
    onToggleFavoriteLeague: (Int) -> Unit,
    onToggleFavoriteFixture: (Int) -> Unit,
    onOpenDetail: (FixtureItem) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSources: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val groupedFixtures = remember(uiState.fixtures, uiState.selectedLeagueId) {
        val filtered = if (uiState.selectedLeagueId == null) {
            uiState.fixtures
        } else {
            uiState.fixtures.filter { it.leagueId == uiState.selectedLeagueId }
        }
        filtered.groupBy { it.leagueId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        HomeTopBar(
            isLoading = uiState.isLoadingHome,
            onRefresh = onRefresh,
            onOpenSources = onOpenSources,
            onOpenSettings = onOpenSettings
        )

        // League filter pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill(
                label = stringResource(R.string.filter_all_leagues),
                selected = uiState.selectedLeagueId == null,
                onClick = { onSelectLeague(null) },
                testTag = "league_pill_all"
            )
            LeagueConfig.entries.forEach { league ->
                FilterPill(
                    label = "${league.flagEmoji} ${league.shortName}",
                    selected = uiState.selectedLeagueId == league.id,
                    onClick = { onSelectLeague(league.id) },
                    testTag = "league_pill_${league.id}"
                )
            }
        }

        // Market filter pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MarketFilter.entries.forEach { market ->
                FilterPill(
                    label = market.label,
                    selected = uiState.selectedMarket == market,
                    onClick = { onSelectMarket(market) },
                    accentWhenSelected = FavoriteGreen,
                    testTag = "market_pill_${market.name.lowercase()}"
                )
            }
        }

        // Status / error bar
        StatusBannerBar(
            fixturesCount = uiState.fixtures.size,
            seasonLabel = uiState.effectiveSeasonLabel,
            isLoading = uiState.isLoadingHome,
            errorMessage = uiState.homeError,
            onRetry = onRefresh
        )

        // Content
        when {
            uiState.isLoadingHome && uiState.fixtures.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = AccentCyan)
                        Text(
                            text = "Descubriendo CSV de Open Matchday y respaldo OpenFootball...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            }

            groupedFixtures.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyOrErrorCard(
                        title = "Sin partidos cargados",
                        message = uiState.homeError ?: "No se obtuvieron próximos partidos para el filtro seleccionado.",
                        primaryButtonLabel = stringResource(R.string.action_retry),
                        onPrimaryClick = onRefresh,
                        primaryTestTag = "empty_retry_button",
                        secondaryButtonLabel = stringResource(R.string.settings_title),
                        onSecondaryClick = onOpenSettings,
                        secondaryTestTag = "empty_settings_button"
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val orderedLeagueIds = LeagueConfig.entries
                        .map { it.id }
                        .filter { groupedFixtures.containsKey(it) } +
                        groupedFixtures.keys.filter { LeagueConfig.fromId(it) == null }

                    orderedLeagueIds.forEach { leagueId ->
                        val leagueMatches = groupedFixtures[leagueId].orEmpty()
                        val config = LeagueConfig.fromId(leagueId)
                        val flag = config?.flagEmoji ?: leagueMatches.firstOrNull()?.leagueFlag ?: "⚽"
                        val country = config?.country ?: leagueMatches.firstOrNull()?.leagueCountry.orEmpty()
                        val leagueName = config?.displayName ?: leagueMatches.firstOrNull()?.leagueName ?: "Liga"
                        val isFavLeague = leagueId in uiState.favoriteLeagueIds

                        item(key = "header_$leagueId") {
                            LeagueGroupHeader(
                                flag = flag,
                                country = country,
                                leagueName = leagueName,
                                isFavorite = isFavLeague,
                                onToggleFavorite = { onToggleFavoriteLeague(leagueId) }
                            )
                        }

                        items(
                            items = leagueMatches,
                            key = { "fixture_${it.id}" }
                        ) { fixture ->
                            MatchPredictionCard(
                                fixture = fixture,
                                prediction = uiState.predictionsByFixture[fixture.id],
                                activeMarket = uiState.selectedMarket,
                                isFavorite = fixture.id in uiState.favoriteFixtureIds,
                                onToggleFavorite = { onToggleFavoriteFixture(fixture.id) },
                                onClick = { onOpenDetail(fixture) }
                            )
                        }
                    }

                    item(key = "home_footer") {
                        Text(
                            text = stringResource(R.string.msg_model_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeTopBar(
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandLogoBadge(size = 38.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.topbar_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 19.sp),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Open Matchday · Poisson · Dixon-Coles",
                style = MaterialTheme.typography.bodySmall,
                color = AccentCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onOpenSources,
            modifier = Modifier.testTag("topbar_sources_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Hub,
                contentDescription = stringResource(R.string.cd_sources),
                tint = AccentCyan
            )
        }
        IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("topbar_refresh_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = AccentCyan,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh),
                    tint = TextPrimary
                )
            }
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("topbar_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                tint = TextPrimary
            )
        }
    }
}

@Composable
fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentWhenSelected: Color = AccentCyan,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accentWhenSelected.copy(alpha = 0.16f) else BgCardDark,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentWhenSelected else BorderSlate
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accentWhenSelected else TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatusBannerBar(
    fixturesCount: Int,
    seasonLabel: String,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (errorMessage != null) LossRed.copy(alpha = 0.12f) else BgCardDark,
        border = BorderStroke(
            1.dp,
            if (errorMessage != null) LossRed.copy(alpha = 0.45f) else BorderSlate
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (errorMessage != null) {
                        errorMessage
                    } else {
                        "$fixturesCount partidos · Temp. $seasonLabel · Datos reales sin API key"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorMessage != null) TextPrimary else TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isLoading && errorMessage == null) {
                    Text(
                        text = "Actualizando estadísticas y córners reales...",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan
                    )
                }
            }
            if (errorMessage != null) {
                Surface(
                    onClick = onRetry,
                    shape = RoundedCornerShape(10.dp),
                    color = AccentCyan,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("status_retry_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            style = MaterialTheme.typography.labelLarge,
                            color = BgMain
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeagueGroupHeader(
    flag: String,
    country: String,
    leagueName: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = flag, fontSize = 18.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = country.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                letterSpacing = 0.8.sp
            )
            Text(
                text = leagueName,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("league_fav_$leagueName")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) stringResource(R.string.cd_favorite_remove) else stringResource(R.string.cd_favorite_add),
                tint = if (isFavorite) WarningAmber else TextSecondary
            )
        }
    }
}

@Composable
fun MatchPredictionCard(
    fixture: FixtureItem,
    prediction: MatchPrediction?,
    activeMarket: MarketFilter,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    DarkCardContainer(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("match_card_${fixture.id}"),
        backgroundColor = BgCard,
        borderColor = BorderSlate
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Match date + star
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = DateFormatUtil.formatMatchDate(fixture.timestampSeconds, fixture.isoDate),
                    style = MaterialTheme.typography.labelMedium,
                    color = AccentCyan
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = fixture.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AccentCyan.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = fixture.statusShort,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(BgCardDark)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("match_fav_${fixture.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFavorite) stringResource(R.string.cd_favorite_remove) else stringResource(R.string.cd_favorite_add),
                            tint = if (isFavorite) WarningAmber else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Teams row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TeamLogoImage(
                        logoUrl = fixture.homeTeam.logoUrl,
                        teamName = fixture.homeTeam.name,
                        size = 30.dp
                    )
                    Text(
                        text = fixture.homeTeam.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "VS",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = fixture.awayTeam.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    TeamLogoImage(
                        logoUrl = fixture.awayTeam.logoUrl,
                        teamName = fixture.awayTeam.name,
                        size = 30.dp
                    )
                }
            }

            HorizontalDivider(color = BorderSlate.copy(alpha = 0.7f))

            // Market probability selector strip (1 · X · 2 or active market)
            if (prediction != null && prediction.hasVerifiableData) {
                when (activeMarket) {
                    MarketFilter.ONE_X_TWO, MarketFilter.DOUBLE_CHANCE -> {
                        val safePick = prediction.safestDoubleChance
                        val safeCode = safePick?.code ?: when {
                            prediction.doubleChance1X >= prediction.doubleChanceX2 &&
                                prediction.doubleChance1X >= prediction.doubleChance12 -> "1X"
                            prediction.doubleChanceX2 >= prediction.doubleChance12 -> "X2"
                            else -> "12"
                        }
                        val green1 = safeCode == "1X" || safeCode == "12"
                        val greenX = safeCode == "1X" || safeCode == "X2"
                        val green2 = safeCode == "12" || safeCode == "X2"
                        val combinedLabel = safePick?.let { PredictionEngine.formatPct1(it.percentage) }
                            ?: "${maxOf(prediction.doubleChance1X, prediction.doubleChance12, prediction.doubleChanceX2)}%"

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutcomeChip("1", "${prediction.pctHome}%", green1, Modifier.weight(1f))
                            OutcomeChip("X", "${prediction.pctDraw}%", greenX, Modifier.weight(1f))
                            OutcomeChip("2", "${prediction.pctAway}%", green2, Modifier.weight(1f))
                        }
                        Text(
                            text = "Probabilidad $combinedLabel · Pick más seguro: $safeCode",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = FavoriteGreen
                        )
                    }
                    MarketFilter.OVER_UNDER -> {
                        val line15 = prediction.goalLineFor(1.5)
                        val line25 = prediction.goalLineFor(2.5)
                        if (line25 != null) {
                            val favOver = line25.overPct >= line25.underPct
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutcomeChip("Más 2.5", "${line25.overPct}%", favOver, Modifier.weight(1f))
                                OutcomeChip("Menos 2.5", "${line25.underPct}%", !favOver, Modifier.weight(1f))
                            }
                            val over15Text = line15?.let { "Más de 1.5: ${it.overPct}%" }
                            val bottomText = when {
                                over15Text != null -> "$over15Text · Más de 2.5: ${line25.overPct}%"
                                else -> "Probabilidad ${maxOf(line25.overPct, line25.underPct)}% · ${if (favOver) "Más de 2.5 goles" else "Menos de 2.5 goles"}"
                            }
                            Text(
                                text = bottomText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = FavoriteGreen
                            )
                        }
                    }
                    MarketFilter.BTTS -> {
                        val favYes = prediction.bttsYesPct >= prediction.bttsNoPct
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutcomeChip("BTTS Sí", "${prediction.bttsYesPct}%", favYes, Modifier.weight(1f))
                            OutcomeChip("BTTS No", "${prediction.bttsNoPct}%", !favYes, Modifier.weight(1f))
                        }
                        Text(
                            text = "Probabilidad ${maxOf(prediction.bttsYesPct, prediction.bttsNoPct)}% · ${if (favYes) "Ambos marcan" else "No marcan ambos"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = FavoriteGreen
                        )
                    }
                    MarketFilter.CORNERS -> {
                        val c95 = prediction.cornersPrediction?.lineFor(9.5)
                        if (c95 != null) {
                            val favOver = c95.overPct >= c95.underPct
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutcomeChip("Más 9.5", "${c95.overPct}%", favOver, Modifier.weight(1f))
                                OutcomeChip("Menos 9.5", "${c95.underPct}%", !favOver, Modifier.weight(1f))
                            }
                            Text(
                                text = "Probabilidad ${maxOf(c95.overPct, c95.underPct)}% · Córners esperados ${DateFormatUtil.fmtDouble(prediction.cornersPrediction.expectedTotalCorners)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = FavoriteGreen
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.msg_corners_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else if (prediction != null && !prediction.hasVerifiableData) {
                Text(
                    text = stringResource(R.string.msg_no_verifiable_data),
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutcomeChip("1", "—", false, Modifier.weight(1f))
                    OutcomeChip("X", "—", false, Modifier.weight(1f))
                    OutcomeChip("2", "—", false, Modifier.weight(1f))
                }
                Text(
                    text = "Toca para consultar estadísticas reales y calcular",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun OutcomeChip(
    label: String,
    value: String,
    isFavorite: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (isFavorite) FavoriteGreen else BgCardDark,
        border = BorderStroke(
            width = 1.dp,
            color = if (isFavorite) FavoriteGreen else BorderSlate
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isFavorite) BgMain else TextSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isFavorite) BgMain else TextPrimary
            )
        }
    }
}
