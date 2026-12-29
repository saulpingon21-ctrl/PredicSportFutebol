package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FixtureItem
import com.example.model.LeagueConfig
import com.example.ui.MainUiState
import com.example.ui.components.DarkCardContainer
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.MetricPill
import com.example.ui.components.TeamLogoImage
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCard
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.FavoriteGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateFormatUtil

@Composable
fun AnalysisSummaryScreen(
    uiState: MainUiState,
    onOpenDetail: (FixtureItem) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val analyzed = uiState.fixtures.mapNotNull { fixture ->
        val pred = uiState.predictionsByFixture[fixture.id]
        if (pred != null && pred.hasVerifiableData) fixture to pred else null
    }.sortedByDescending { (_, pred) -> maxOf(pred.pctHome, pred.pctDraw, pred.pctAway) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        SimpleSectionTopBar(
            title = "Análisis IA · OMEGA v7",
            subtitle = "Modelos calculados con datos reales de esta sesión",
            onOpenSettings = onOpenSettings
        )

        if (analyzed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyOrErrorCard(
                    title = "Aún sin partidos analizados",
                    message = "Abre cualquier partido en Pronósticos para calcular Poisson + Dixon-Coles, H2H y generar el informe OMEGA v7.",
                    primaryButtonLabel = stringResource(R.string.action_open_settings),
                    onPrimaryClick = onOpenSettings,
                    primaryTestTag = "analysis_settings_button"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(analyzed, key = { "analysis_${it.first.id}" }) { (fixture, pred) ->
                    val top1 = pred.top3ExactScores.firstOrNull()?.label ?: "—"
                    DarkCardContainer(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenDetail(fixture) }
                            .testTag("analysis_card_${fixture.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${fixture.leagueFlag} ${fixture.leagueName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentCyan
                                )
                                Icon(
                                    imageVector = Icons.Rounded.AutoGraph,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TeamLogoImage(fixture.homeTeam.logoUrl, fixture.homeTeam.name, 28.dp)
                                Text(
                                    text = fixture.homeTeam.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "VS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = fixture.awayTeam.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                TeamLogoImage(fixture.awayTeam.logoUrl, fixture.awayTeam.name, 28.dp)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricPill("1X2", "${pred.pctHome}/${pred.pctDraw}/${pred.pctAway}", FavoriteGreen, Modifier.weight(1f))
                                MetricPill("λ L/V", "${DateFormatUtil.fmtDouble(pred.lambdaHome)}/${DateFormatUtil.fmtDouble(pred.lambdaAway)}", AccentCyan, Modifier.weight(1f))
                                MetricPill("Top", top1, TextPrimary, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    uiState: MainUiState,
    onToggleFavoriteFixture: (Int) -> Unit,
    onOpenDetail: (FixtureItem) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val favFixtures = uiState.fixtures.filter { it.id in uiState.favoriteFixtureIds }
    val favLeagues = LeagueConfig.entries.filter { it.id in uiState.favoriteLeagueIds }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        SimpleSectionTopBar(
            title = stringResource(R.string.nav_favorites),
            subtitle = "Ligas y partidos guardados en este dispositivo",
            onOpenSettings = onOpenSettings
        )

        if (favFixtures.isEmpty() && favLeagues.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyOrErrorCard(
                    title = "Sin favoritos guardados",
                    message = "Pulsa la estrella ⭐ en cualquier liga o partido de Pronósticos para seguirlo aquí.",
                    primaryButtonLabel = stringResource(R.string.settings_title),
                    onPrimaryClick = onOpenSettings,
                    primaryTestTag = "favorites_settings_button"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (favLeagues.isNotEmpty()) {
                    item(key = "fav_leagues_title") {
                        Text(
                            text = "LIGAS FAVORITAS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    item(key = "fav_leagues_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            favLeagues.forEach { league ->
                                DarkCardContainer {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(league.flagEmoji, style = MaterialTheme.typography.titleMedium)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(league.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                            Text(league.country, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (favFixtures.isNotEmpty()) {
                    item(key = "fav_fixtures_title") {
                        Text(
                            text = "PARTIDOS FAVORITOS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(favFixtures, key = { "fav_fix_${it.id}" }) { fixture ->
                        MatchPredictionCard(
                            fixture = fixture,
                            prediction = uiState.predictionsByFixture[fixture.id],
                            activeMarket = uiState.selectedMarket,
                            isFavorite = true,
                            onToggleFavorite = { onToggleFavoriteFixture(fixture.id) },
                            onClick = { onOpenDetail(fixture) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ResultsScreen(
    uiState: MainUiState,
    onRefreshResults: () -> Unit,
    onOpenDetail: (FixtureItem) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nav_results),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Últimos marcadores oficiales · Open Matchday / OpenFootball",
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentCyan
                )
            }
            IconButton(
                onClick = onRefreshResults,
                modifier = Modifier.testTag("results_refresh_button")
            ) {
                if (uiState.isLoadingResults) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AccentCyan, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_refresh), tint = TextPrimary)
                }
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("results_settings_button")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_settings), tint = TextPrimary)
            }
        }

        when {
            uiState.isLoadingResults && uiState.results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentCyan)
                }
            }
            uiState.results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyOrErrorCard(
                        title = "Sin resultados recientes",
                        message = uiState.resultsError ?: "Pulsa Reintentar para consultar los últimos partidos finalizados.",
                        primaryButtonLabel = stringResource(R.string.action_retry),
                        onPrimaryClick = onRefreshResults
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.results, key = { "res_${it.id}" }) { match ->
                        DarkCardContainer(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenDetail(match) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${match.leagueFlag} ${match.leagueName} · ${match.sourceLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentCyan
                                    )
                                    Text(
                                        text = DateFormatUtil.formatShortDate(match.timestampSeconds, match.isoDate),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TeamLogoImage(match.homeTeam.logoUrl, match.homeTeam.name, 28.dp)
                                        Text(
                                            text = match.homeTeam.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = BgCardDark,
                                        border = BorderStroke(1.dp, BorderSlate),
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = "${match.homeGoals ?: "—"} - ${match.awayGoals ?: "—"}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = match.awayTeam.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        TeamLogoImage(match.awayTeam.logoUrl, match.awayTeam.name, 28.dp)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SimpleSectionTopBar(
    title: String,
    subtitle: String,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                tint = TextPrimary
            )
        }
    }
}
