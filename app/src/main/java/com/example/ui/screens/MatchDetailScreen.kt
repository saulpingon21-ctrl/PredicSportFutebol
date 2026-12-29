package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DetailTab
import com.example.model.MatchDetailBundle
import com.example.ui.components.TeamLogoImage
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.LossRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MatchDetailScreen(
    bundle: MatchDetailBundle?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onConsultCorners: () -> Unit,
    onGenerateAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(DetailTab.PREDICTIONS) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        // Header with back, crests + Local — Visitante, refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }
            if (bundle != null) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    TeamLogoImage(bundle.fixture.homeTeam.logoUrl, bundle.fixture.homeTeam.name, 38.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${bundle.fixture.homeTeam.name} — ${bundle.fixture.awayTeam.name}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    TeamLogoImage(bundle.fixture.awayTeam.logoUrl, bundle.fixture.awayTeam.name, 38.dp)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("detail_refresh_button")
            ) {
                if (bundle?.isLoadingDetails == true) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentCyan, strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh),
                        tint = TextPrimary
                    )
                }
            }
        }

        if (bundle == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentCyan)
            }
            return
        }

        // Horizontal Tabs: General | Pronósticos (default cyan) | Estadísticas | H2H | Análisis IA
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DetailTab.entries.forEach { tab ->
                val isSelected = activeTab == tab
                Surface(
                    onClick = { activeTab = tab },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) AccentCyan.copy(alpha = 0.16f) else BgCardDark,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) AccentCyan else BorderSlate
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("detail_tab_${tab.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) AccentCyan else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (bundle.isLoadingDetails) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = AccentCyan,
                trackColor = BorderSlate
            )
        }

        if (bundle.detailError != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = LossRed.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, LossRed.copy(alpha = 0.45f))
            ) {
                Text(
                    text = bundle.detailError,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Main scrollable tab body
        Box(modifier = Modifier.weight(1f)) {
            when (activeTab) {
                DetailTab.GENERAL -> GeneralTabContent(bundle)
                DetailTab.PREDICTIONS -> PredictionsTabContent(bundle, onConsultCorners)
                DetailTab.STATS -> StatsTabContent(bundle)
                DetailTab.H2H -> H2HTabContent(bundle)
                DetailTab.AI -> AiAnalysisTabContent(bundle, onGenerateAi)
            }
        }

        // Fixed disclaimer footer
        HorizontalDivider(color = BorderSlate)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = BgCardDark
        ) {
            Text(
                text = stringResource(R.string.msg_model_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}
