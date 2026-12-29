package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ApiQuotaInfo
import com.example.model.AppSettings
import com.example.model.DataProvider
import com.example.ui.components.DarkCardContainer
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgMain
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.FavoriteGreen
import com.example.ui.theme.LossRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    currentSettings: AppSettings,
    quotaInfo: ApiQuotaInfo,
    feedbackBanner: String?,
    onBack: () -> Unit,
    onSave: (
        dataProvider: DataProvider,
        footballDataKey: String,
        apiFootballKey: String,
        geminiKey: String,
        season: Int
    ) -> Unit,
    onClearCache: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProvider by remember(currentSettings.dataProvider) {
        mutableStateOf(currentSettings.dataProvider)
    }
    var footballDataKey by remember(currentSettings.footballDataKey) {
        mutableStateOf(currentSettings.footballDataKey)
    }
    var apiFootballKey by remember(currentSettings.apiFootballKey) {
        mutableStateOf(currentSettings.apiFootballKey)
    }
    var geminiKey by remember(currentSettings.geminiKey) {
        mutableStateOf(currentSettings.geminiKey)
    }
    var seasonText by remember(currentSettings.season) {
        mutableStateOf(currentSettings.season.toString())
    }
    var showKeys by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AccentCyan,
        unfocusedBorderColor = BorderSlate,
        focusedLabelColor = AccentCyan,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = AccentCyan,
        focusedContainerColor = BgCardDark,
        unfocusedContainerColor = BgCardDark
    )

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
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (feedbackBanner != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FavoriteGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FavoriteGreen)
                ) {
                    Text(
                        text = feedbackBanner,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = FavoriteGreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            // Provider selection card
            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Fuente de datos deportivos",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "football-data.org v4 (Gratis) cubre las 7 competiciones en 2026/27: Premier, LaLiga, Serie A, Bundesliga, Ligue 1, Portugal y Champions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DataProvider.entries.forEach { provider ->
                            val isSelected = selectedProvider == provider
                            Surface(
                                onClick = { selectedProvider = provider },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) FavoriteGreen.copy(alpha = 0.16f) else BgCardDark,
                                border = BorderStroke(1.dp, if (isSelected) FavoriteGreen else BorderSlate),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("provider_pill_${provider.id}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (provider == DataProvider.FOOTBALL_DATA) "football-data\n(Gratis)" else "API-Football\nv3",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) FavoriteGreen else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Credenciales API y Temporada",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Las claves se guardan únicamente en este dispositivo (SharedPreferences). Obtén tu token gratis en football-data.org/client/register.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = footballDataKey,
                        onValueChange = { footballDataKey = it },
                        label = { Text(stringResource(R.string.settings_football_data_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_footballdata_input")
                    )

                    OutlinedTextField(
                        value = apiFootballKey,
                        onValueChange = { apiFootballKey = it },
                        label = { Text(stringResource(R.string.settings_api_football_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_apifootball_input")
                    )

                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        label = { Text(stringResource(R.string.settings_gemini_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_input")
                    )

                    OutlinedTextField(
                        value = seasonText,
                        onValueChange = { input -> seasonText = input.filter { it.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.settings_season_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_season_input")
                    )

                    Surface(
                        onClick = { showKeys = !showKeys },
                        shape = RoundedCornerShape(10.dp),
                        color = BgCardDark,
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_toggle_visibility")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showKeys) "Ocultar claves" else "Mostrar claves",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentCyan
                            )
                        }
                    }
                }
            }

            // Quota & Cache status
            DarkCardContainer(backgroundColor = BgCardDark) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Estado de cuota · ${selectedProvider.shortLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = if (selectedProvider == DataProvider.FOOTBALL_DATA) {
                            if (quotaInfo.remaining != null) {
                                "Peticiones restantes este minuto: ${quotaInfo.remaining} / ${quotaInfo.limit ?: 10}"
                            } else {
                                "Plan gratis: 10 peticiones/min (7 competiciones cargan en 7 peticiones con partidos, resultados, tablas y H2H)."
                            }
                        } else {
                            if (quotaInfo.remaining != null) {
                                "Peticiones restantes hoy: ${quotaInfo.remaining} / ${quotaInfo.limit ?: 100}"
                            } else {
                                "Sin datos de cuota todavía. Plan free típico: 100 peticiones/día (temporada actual limitada en ligas top)."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = if (selectedProvider == DataProvider.FOOTBALL_DATA) {
                            "football-data.org Free no incluye córners, tiros, posesión, alineaciones ni cuotas; la app lo muestra sin inventar datos."
                        } else {
                            "Si la temporada ${seasonText.ifBlank { "2026" }} no devuelve partidos, la app intenta automáticamente la temporada anterior."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Action Buttons: Guardar, Borrar caché, Reintentar
            Button(
                onClick = {
                    val parsedSeason = seasonText.toIntOrNull() ?: currentSettings.season
                    onSave(selectedProvider, footballDataKey, apiFootballKey, geminiKey, parsedSeason)
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgMain),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_save_button")
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onClearCache,
                    shape = RoundedCornerShape(12.dp),
                    color = LossRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LossRed.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_clear_cache_button")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear_cache),
                            style = MaterialTheme.typography.labelLarge,
                            color = LossRed
                        )
                    }
                }
                Surface(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    color = BgCardDark,
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_retry_button")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentCyan
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
