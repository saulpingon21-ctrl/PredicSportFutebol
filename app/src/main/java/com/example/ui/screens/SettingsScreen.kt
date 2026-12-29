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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.model.AiProvider
import com.example.model.AppSettings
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
    feedbackBanner: String?,
    onBack: () -> Unit,
    onSave: (
        highlightlyKey: String,
        highlightlyBaseUrl: String,
        geminiKey: String,
        groqKey: String,
        openRouterKey: String,
        primaryAiProvider: AiProvider,
        season: Int
    ) -> Unit,
    onClearCache: () -> Unit,
    onRetry: () -> Unit,
    onOpenSources: () -> Unit,
    isTestingAi: Boolean = false,
    aiTestStatus: String? = null,
    aiTestSuccess: Boolean = false,
    onTestAiConnection: (geminiKey: String, groqKey: String, openRouterKey: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var highlightlyKey by remember(currentSettings.highlightlyKey) { mutableStateOf(currentSettings.highlightlyKey) }
    var highlightlyBaseUrl by remember(currentSettings.highlightlyBaseUrl) { mutableStateOf(currentSettings.highlightlyBaseUrl) }
    var geminiKey by remember(currentSettings.geminiKey) { mutableStateOf(currentSettings.geminiKey) }
    var groqKey by remember(currentSettings.groqKey) { mutableStateOf(currentSettings.groqKey) }
    var openRouterKey by remember(currentSettings.openRouterKey) { mutableStateOf(currentSettings.openRouterKey) }
    var primaryAi by remember(currentSettings.primaryAiProvider) { mutableStateOf(currentSettings.primaryAiProvider) }
    var seasonText by remember(currentSettings.season) { mutableStateOf(currentSettings.season.toString()) }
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

            // Data Sources card
            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Fuentes de datos (sin claves obligatorias)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "Open Matchday y OpenFootball funcionan sin clave. Configura Highlightly opcionalmente para box-score, H2H y comparación prematch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = highlightlyKey,
                        onValueChange = { highlightlyKey = it },
                        label = { Text(stringResource(R.string.settings_highlightly_key_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_highlightly_key_input")
                    )

                    OutlinedTextField(
                        value = highlightlyBaseUrl,
                        onValueChange = { highlightlyBaseUrl = it },
                        label = { Text(stringResource(R.string.settings_highlightly_url_label)) },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_highlightly_url_input")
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
                        onClick = onOpenSources,
                        shape = RoundedCornerShape(10.dp),
                        color = BgCardDark,
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_open_sources_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Abrir Centro y Comparador de fuentes",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentCyan
                            )
                        }
                    }
                }
            }

            // AI Analysis Multi-provider chain card
            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Análisis IA (OMEGA v7)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "Cadena automática: proveedor principal → respaldo → resumen local determinista. Las claves se ocultan y solo se guardan en SharedPreferences.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiProvider.entries.forEach { provider ->
                            val selected = primaryAi == provider
                            Surface(
                                onClick = { primaryAi = provider },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) FavoriteGreen.copy(alpha = 0.16f) else BgCardDark,
                                border = BorderStroke(1.dp, if (selected) FavoriteGreen else BorderSlate),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_provider_pill_${provider.id}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = provider.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) FavoriteGreen else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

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
                        value = groqKey,
                        onValueChange = { groqKey = it },
                        label = { Text(stringResource(R.string.settings_groq_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_groq_input")
                    )

                    OutlinedTextField(
                        value = openRouterKey,
                        onValueChange = { openRouterKey = it },
                        label = { Text(stringResource(R.string.settings_openrouter_label)) },
                        singleLine = true,
                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_openrouter_input")
                    )

                    Text(
                        text = "Formatos admitidos: Gemini (AQ. o AIza...), Groq (gsk_...) y OpenRouter (sk-or-...).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { showKeys = !showKeys },
                            shape = RoundedCornerShape(10.dp),
                            color = BgCardDark,
                            border = BorderStroke(1.dp, BorderSlate),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_toggle_visibility")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showKeys) "Ocultar claves" else "Mostrar claves",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AccentCyan,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                if (!isTestingAi) {
                                    onTestAiConnection(geminiKey.trim(), groqKey.trim(), openRouterKey.trim())
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = FavoriteGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, FavoriteGreen.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1.15f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_ai_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isTestingAi) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = FavoriteGreen,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = stringResource(R.string.action_test_ai),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FavoriteGreen,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (aiTestStatus != null) {
                        val statusColor = if (aiTestSuccess) FavoriteGreen else LossRed
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = statusColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiTestStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColor,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Action Buttons: Guardar, Borrar caché, Reintentar
            Button(
                onClick = {
                    val parsedSeason = seasonText.toIntOrNull() ?: currentSettings.season
                    onSave(
                        highlightlyKey,
                        highlightlyBaseUrl,
                        geminiKey,
                        groqKey,
                        openRouterKey,
                        primaryAi,
                        parsedSeason
                    )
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
