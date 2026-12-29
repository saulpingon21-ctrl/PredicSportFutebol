package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SourceHealth
import com.example.model.SourceState
import com.example.ui.MainUiState
import com.example.ui.components.DarkCardContainer
import com.example.ui.components.MetricPill
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.FavoriteGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.util.DateFormatUtil

@Composable
fun SourcesScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportOpenPlay: (fileName: String, content: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        var displayName = "openplay_local.csv"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
            }
        }
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        onImportOpenPlay(displayName, text)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgMain)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("sources_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sources_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Estado real y comparador · Temp. ${uiState.effectiveSeasonLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentCyan
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("sources_refresh_button")
            ) {
                if (uiState.isCheckingSources) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentCyan, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_refresh), tint = TextPrimary)
                }
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("sources_settings_button")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_settings), tint = TextPrimary)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "ESTADO DE CONECTORES REALES",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            items(uiState.sourceHealth, key = { it.source.id }) { health ->
                SourceHealthCard(health)
            }

            // OpenPlay historical releases + zero-permission local CSV/JSON import
            item {
                DarkCardContainer(backgroundColor = BgCardDark) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "OpenPlay · Histórico y Backtesting local",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "No descarga archivos Parquet automáticamente en el móvil. Consulta metadatos de GitHub o importa un CSV/JSON local derivado de OpenPlay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        if (uiState.openPlayReleases.isNotEmpty()) {
                            uiState.openPlayReleases.take(3).forEach { rel ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${rel.tagName} · ${rel.name}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = rel.publishedAt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else if (uiState.openPlayError != null) {
                            Text(
                                text = uiState.openPlayError,
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber
                            )
                        }

                        uiState.openPlayBacktest?.let { bt ->
                            HorizontalDivider(color = BorderSlate)
                            Text(
                                text = "Archivo cargado: ${bt.fileName} (${bt.rowCount} filas${if (bt.hasXg) " · con xG" else ""})",
                                style = MaterialTheme.typography.labelMedium,
                                color = FavoriteGreen
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricPill(
                                    "Goles/PJ",
                                    bt.avgGoalsPerMatch?.let { DateFormatUtil.fmtDouble(it) } ?: "—",
                                    AccentCyan,
                                    Modifier.weight(1f)
                                )
                                MetricPill(
                                    "1/X/2 real",
                                    if (bt.homeWinRatePct != null) "${bt.homeWinRatePct}/${bt.drawRatePct}/${bt.awayWinRatePct}%" else "—",
                                    FavoriteGreen,
                                    Modifier.weight(1f)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                documentPicker.launch(arrayOf("text/*", "application/json", "text/comma-separated-values", "*/*"))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgMain),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("import_openplay_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_import_openplay), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Comparador de fuentes table
            item {
                Text(
                    text = "COMPARADOR DE FUENTES",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            item {
                DarkCardContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComparatorRow("Fuente", "Clave", "Córners/Tiros", "xG", "Cuotas", isHeader = true)
                        HorizontalDivider(color = BorderSlate)
                        ComparatorRow("Open Matchday", "No", "Sí (CSV real)", "Sí*", "Parcial*")
                        HorizontalDivider(color = BorderSlate.copy(alpha = 0.5f))
                        ComparatorRow("Highlightly", "Sí", "Sí (box-score)", "Depende", "Prematch")
                        HorizontalDivider(color = BorderSlate.copy(alpha = 0.5f))
                        ComparatorRow("OpenFootball", "No", "No", "No", "No")
                        HorizontalDivider(color = BorderSlate.copy(alpha = 0.5f))
                        ComparatorRow("OpenPlay", "No", "Histórico", "Sí (local)", "No")
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "*Open Matchday incluye xG y cuotas únicamente cuando el CSV oficial de la liga los trae; campo vacío = NULL (nunca 0).",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SourceHealthCard(health: SourceHealth) {
    val badgeColor = when (health.state) {
        SourceState.CONNECTED -> FavoriteGreen
        SourceState.BACKUP -> AccentCyan
        SourceState.HISTORICAL -> Color(0xFFA78BFA)
        SourceState.NOT_CONFIGURED -> TextSecondary
        SourceState.QUOTA_EXCEEDED -> WarningAmber
        SourceState.ERROR -> LossRed
    }
    DarkCardContainer {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = health.source.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = health.state.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = health.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            if (health.updatedAtLabel != null) {
                Text(
                    text = "Actualizado ${health.updatedAtLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentCyan
                )
            }
        }
    }
}

@Composable
private fun ComparatorRow(
    col1: String,
    col2: String,
    col3: String,
    col4: String,
    col5: String,
    isHeader: Boolean = false
) {
    val style = if (isHeader) {
        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    } else {
        MaterialTheme.typography.bodySmall
    }
    val color = if (isHeader) AccentCyan else TextPrimary
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(col1, style = style, color = color, modifier = Modifier.width(120.dp), maxLines = 1)
        Text(col2, style = style, color = color, modifier = Modifier.width(50.dp), textAlign = TextAlign.Center, maxLines = 1)
        Text(col3, style = style, color = color, modifier = Modifier.width(105.dp), textAlign = TextAlign.Center, maxLines = 1)
        Text(col4, style = style, color = color, modifier = Modifier.width(75.dp), textAlign = TextAlign.Center, maxLines = 1)
        Text(col5, style = style, color = color, modifier = Modifier.width(75.dp), textAlign = TextAlign.Center, maxLines = 1)
    }
}
