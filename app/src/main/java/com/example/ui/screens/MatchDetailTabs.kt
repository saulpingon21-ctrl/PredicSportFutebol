package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.model.EvidenceTag
import com.example.model.MatchDetailBundle
import com.example.ui.components.DarkCardContainer
import com.example.ui.components.MetricPill
import com.example.ui.components.ProbabilityBar
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgCard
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
fun PredictionsTabContent(
    bundle: MatchDetailBundle,
    onConsultCorners: () -> Unit
) {
    val pred = bundle.prediction
    val odds = bundle.odds

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!pred.hasVerifiableData) {
            item {
                DarkCardContainer(borderColor = WarningAmber.copy(alpha = 0.5f)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.msg_no_verifiable_data),
                            style = MaterialTheme.typography.titleMedium,
                            color = WarningAmber
                        )
                        Text(
                            text = "Uno o ambos equipos tienen menos de 3 partidos jugados en ${bundle.fixture.sourceLabel}. Por rigor matemático no se generan porcentajes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            // 0. Más de 1.5 goles
            pred.goalLineFor(1.5)?.let { o15 ->
                item {
                    BinaryMarketCard(
                        title = "Más de 1.5 goles",
                        yesPct = o15.overPct,
                        noPct = o15.underPct,
                        yesFairOdds = o15.overFairOdds,
                        noFairOdds = o15.underFairOdds,
                        yesBookOdds = "—",
                        noBookOdds = "—"
                    )
                }
            }

            // 1. Más de 2.5 goles
            pred.goalLineFor(2.5)?.let { o25 ->
                item {
                    BinaryMarketCard(
                        title = "Más de 2.5 goles",
                        yesPct = o25.overPct,
                        noPct = o25.underPct,
                        yesFairOdds = o25.overFairOdds,
                        noFairOdds = o25.underFairOdds,
                        yesBookOdds = DateFormatUtil.fmtOdds(odds?.over25),
                        noBookOdds = DateFormatUtil.fmtOdds(odds?.under25)
                    )
                }
            }

            // 1b. Doble oportunidad (Pick más seguro)
            item {
                val safePick = pred.safestDoubleChance
                DarkCardContainer {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Doble oportunidad (Pick más seguro)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DoubleChanceTile(
                                code = "1X",
                                pct = pred.doubleChance1XPct,
                                fairOdds = PredictionEngine.formatFairOdds(pred.probHome + pred.probDraw),
                                isSafest = safePick?.code == "1X",
                                modifier = Modifier.weight(1f)
                            )
                            DoubleChanceTile(
                                code = "12",
                                pct = pred.doubleChance12Pct,
                                fairOdds = PredictionEngine.formatFairOdds(pred.probHome + pred.probAway),
                                isSafest = safePick?.code == "12",
                                modifier = Modifier.weight(1f)
                            )
                            DoubleChanceTile(
                                code = "X2",
                                pct = pred.doubleChanceX2Pct,
                                fairOdds = PredictionEngine.formatFairOdds(pred.probDraw + pred.probAway),
                                isSafest = safePick?.code == "X2",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (safePick != null) {
                            Text(
                                text = "Pick más seguro: ${safePick.code} (${PredictionEngine.formatPct1(safePick.percentage)}) · ${safePick.label}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = FavoriteGreen
                            )
                        }
                    }
                }
            }

            // 2. Córners (6.5, 7.5, 8.5, 9.5)
            item {
                val cp = pred.cornersPrediction
                val targetLines = listOf(6.5, 7.5, 8.5, 9.5).mapNotNull { cp?.lineFor(it) }
                if (cp != null && targetLines.isNotEmpty()) {
                    DarkCardContainer {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Córners (Over / Under)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Promedio real últimos partidos · Total esp. ${DateFormatUtil.fmtDouble(cp.expectedTotalCorners)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            targetLines.forEach { line ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BgCardDark,
                                    border = BorderStroke(1.dp, BorderSlate),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Más de ${line.line}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Sí ${line.overPct}% · No ${line.underPct}%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (line.overPct >= line.underPct) AccentCyan else TextSecondary
                                        )
                                        Text(
                                            text = "Justa ${line.overFairOdds}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                            if (odds?.over95Corners != null || odds?.under95Corners != null) {
                                Text(
                                    text = "Cuota casa 9.5: Sí ${DateFormatUtil.fmtOdds(odds.over95Corners)} · No ${DateFormatUtil.fmtOdds(odds.under95Corners)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    DarkCardContainer {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Córners (6.5 · 7.5 · 8.5 · 9.5)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = bundle.cornersError ?: stringResource(R.string.msg_corners_unavailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onConsultCorners,
                                enabled = !bundle.isLoadingCorners,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentCyan,
                                    contentColor = BgMain
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("consult_corners_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_consult_corners),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // 3. Saques de banda (API sin datos)
            item {
                DarkCardContainer(backgroundColor = BgCardDark) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Más de 34.5 saques de banda",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.msg_throwins_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 4. Ambos equipos marcan (BTTS)
            item {
                BinaryMarketCard(
                    title = "Ambos equipos marcan (BTTS)",
                    yesPct = pred.bttsYesPct,
                    noPct = pred.bttsNoPct,
                    yesFairOdds = pred.fairOddsBttsYes,
                    noFairOdds = pred.fairOddsBttsNo,
                    yesBookOdds = DateFormatUtil.fmtOdds(odds?.bttsYes),
                    noBookOdds = DateFormatUtil.fmtOdds(odds?.bttsNo)
                )
            }

            // 5. Local gana (1X2) + Desglose 1X2 & Doble Oportunidad
            item {
                DarkCardContainer {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Local gana (1X2) · ${bundle.fixture.homeTeam.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThreeWayColumn(
                                label = "1 · Local",
                                pct = pred.pctHome,
                                fairOdds = pred.fairOddsHome,
                                bookOdds = DateFormatUtil.fmtOdds(odds?.homeWin),
                                isFavorite = pred.pctHome >= pred.pctDraw && pred.pctHome >= pred.pctAway,
                                modifier = Modifier.weight(1f)
                            )
                            ThreeWayColumn(
                                label = "X · Empate",
                                pct = pred.pctDraw,
                                fairOdds = pred.fairOddsDraw,
                                bookOdds = DateFormatUtil.fmtOdds(odds?.draw),
                                isFavorite = pred.pctDraw > pred.pctHome && pred.pctDraw >= pred.pctAway,
                                modifier = Modifier.weight(1f)
                            )
                            ThreeWayColumn(
                                label = "2 · Visita",
                                pct = pred.pctAway,
                                fairOdds = pred.fairOddsAway,
                                bookOdds = DateFormatUtil.fmtOdds(odds?.awayWin),
                                isFavorite = pred.pctAway > pred.pctHome && pred.pctAway > pred.pctDraw,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = BorderSlate)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricPill("Doble 1X", "${pred.doubleChance1X}%", TextPrimary, Modifier.weight(1f))
                            MetricPill("Doble 12", "${pred.doubleChance12}%", TextPrimary, Modifier.weight(1f))
                            MetricPill("Doble X2", "${pred.doubleChanceX2}%", TextPrimary, Modifier.weight(1f))
                        }
                        bundle.highlightlyRef?.takeIf {
                            it.homeProbPct != null && it.drawProbPct != null && it.awayProbPct != null
                        }?.let { hl ->
                            HorizontalDivider(color = BorderSlate)
                            Text(
                                text = "Referencia comparativa Highlightly 1X2: ${hl.homeProbPct}% / ${hl.drawProbPct}% / ${hl.awayProbPct}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentCyan
                            )
                        }
                    }
                }
            }

            // 6. Top 3 exact scores
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Resultado más probable",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.msg_most_likely_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pred.top3ExactScores.forEachIndexed { index, exact ->
                            val isTop = index == 0
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isTop) AccentCyan.copy(alpha = 0.12f) else BgCard,
                                border = BorderStroke(
                                    width = if (isTop) 1.5.dp else 1.dp,
                                    color = if (isTop) AccentCyan else BorderSlate
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = exact.label,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isTop) AccentCyan else TextPrimary
                                    )
                                    Text(
                                        text = "${exact.percentage}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isTop) AccentCyan else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BinaryMarketCard(
    title: String,
    subtitle: String? = null,
    yesPct: Int,
    noPct: Int,
    yesFairOdds: String,
    noFairOdds: String,
    yesBookOdds: String,
    noBookOdds: String
) {
    val favYes = yesPct >= noPct
    DarkCardContainer {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BinarySideColumn("Sí", yesPct, favYes, yesFairOdds, yesBookOdds, Modifier.weight(1f))
                BinarySideColumn("No", noPct, !favYes, noFairOdds, noBookOdds, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BinarySideColumn(
    label: String,
    pct: Int,
    isFavorite: Boolean,
    fairOdds: String,
    bookOdds: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isFavorite) AccentCyan else TextSecondary
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp),
                color = if (isFavorite) TextPrimary else TextSecondary
            )
        }
        ProbabilityBar(percentage = pct, isFavorite = isFavorite)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Cuota justa", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(fairOdds, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Cuota casa", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(bookOdds, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun ThreeWayColumn(
    label: String,
    pct: Int,
    fairOdds: String,
    bookOdds: String,
    isFavorite: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isFavorite) FavoriteGreen.copy(alpha = 0.14f) else BgCardDark,
        border = BorderStroke(1.dp, if (isFavorite) FavoriteGreen else BorderSlate)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isFavorite) FavoriteGreen else TextPrimary
            )
            Text("Justa $fairOdds", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("Casa $bookOdds", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        }
    }
}

@Composable
private fun DoubleChanceTile(
    code: String,
    pct: Double,
    fairOdds: String,
    isSafest: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isSafest) FavoriteGreen.copy(alpha = 0.16f) else BgCardDark,
        border = BorderStroke(
            width = if (isSafest) 1.5.dp else 1.dp,
            color = if (isSafest) FavoriteGreen else BorderSlate
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = code,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isSafest) FavoriteGreen else TextSecondary
            )
            Text(
                text = PredictionEngine.formatPct1(pct),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isSafest) FavoriteGreen else TextPrimary
            )
            Text(
                text = "Justa $fairOdds",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun GeneralTabContent(bundle: MatchDetailBundle) {
    val f = bundle.fixture
    val p = bundle.prediction
    val accessLevel = if (p.hasVerifiableData) "A" else "C"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Información del encuentro", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    InfoRow("Competición", "${f.leagueFlag} ${f.leagueName}")
                    InfoRow("País", f.leagueCountry)
                    InfoRow("Partido", "${f.homeTeam.name} vs ${f.awayTeam.name}")
                    InfoRow("Fecha", DateFormatUtil.formatMatchDate(f.timestampSeconds, f.isoDate))
                    InfoRow("Estado", "${f.statusLong} (${f.statusShort})")
                    InfoRow("Estadio", f.venueName ?: "—")
                    InfoRow("Fuente", f.sourceLabel)
                    InfoRow("Nivel de acceso", "Nivel $accessLevel ${if (accessLevel == "A") "(Datos reales)" else "(Sin datos suficientes)"}")
                }
            }
        }
        item {
            DarkCardContainer {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Resumen rápido del modelo", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    if (p.hasVerifiableData) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("1 / X / 2", "${p.pctHome}/${p.pctDraw}/${p.pctAway}", FavoriteGreen, Modifier.weight(1f))
                            MetricPill("Top marcador", p.top3ExactScores.firstOrNull()?.label ?: "—", AccentCyan, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("λ Local", DateFormatUtil.fmtDouble(p.lambdaHome), AccentCyan, Modifier.weight(1f))
                            MetricPill("λ Visitante", DateFormatUtil.fmtDouble(p.lambdaAway), AccentCyan, Modifier.weight(1f))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.msg_no_verifiable_data),
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarningAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsTabContent(bundle: MatchDetailBundle) {
    val p = bundle.prediction
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCardContainer {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Registros reales (${bundle.fixture.sourceLabel})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    val h = p.homeStats
                    val a = p.awayStats
                    InfoRow(bundle.fixture.homeTeam.name, if (h != null) "${h.played} PJ · ${h.goalsFor} GF · ${h.goalsAgainst} GC" else "—")
                    InfoRow(bundle.fixture.awayTeam.name, if (a != null) "${a.played} PJ · ${a.goalsFor} GF · ${a.goalsAgainst} GC" else "—")
                    if (p.hasVerifiableData) {
                        HorizontalDivider(color = BorderSlate, modifier = Modifier.padding(vertical = 4.dp))
                        InfoRow("λ Local (esperado)", DateFormatUtil.fmtDouble(p.lambdaHome))
                        InfoRow("λ Visitante (esperado)", DateFormatUtil.fmtDouble(p.lambdaAway))
                        InfoRow("Suma matriz normalizada", DateFormatUtil.fmtDouble(p.matrixNormalizedSum))
                    }
                }
            }
        }
        val hx = bundle.homeExtendedStats
        val ax = bundle.awayExtendedStats
        if (hx != null || ax != null) {
            item {
                DarkCardContainer {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Promedios avanzados (${hx?.sourceLabel ?: ax?.sourceLabel})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        InfoRow("Tiros / PJ", "${hx?.avgShots?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgShots?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("Tiros a puerta", "${hx?.avgShotsOnTarget?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgShotsOnTarget?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("Córners / PJ", "${hx?.avgCorners?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgCorners?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("Posesión %", "${hx?.avgPossession?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgPossession?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("Faltas / PJ", "${hx?.avgFouls?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgFouls?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("Amarillas / PJ", "${hx?.avgYellowCards?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgYellowCards?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                        InfoRow("xG / PJ", "${hx?.avgXg?.let { DateFormatUtil.fmtDouble(it) } ?: "—"} — ${ax?.avgXg?.let { DateFormatUtil.fmtDouble(it) } ?: "—"}")
                    }
                }
            }
        }
        bundle.highlightlyRef?.takeIf { it.statsPairs.isNotEmpty() }?.let { hl ->
            item {
                DarkCardContainer {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Highlightly box-score / estadísticas", style = MaterialTheme.typography.titleMedium, color = AccentCyan)
                        hl.statsPairs.forEach { (k, v) -> InfoRow(k, v) }
                    }
                }
            }
        }
        item {
            DarkCardContainer(backgroundColor = BgCardDark) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Supuestos del modelo (Convolución analítica)", style = MaterialTheme.typography.titleSmall, color = AccentCyan)
                    Text(
                        text = "mu_L = 1.50 · mu_V = 1.10 · shrinkage k = 6 · rho = -0.10 🔴",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Matriz de marcadores 0..8 x 0..8 con Poisson + corrección Dixon-Coles renormalizada a 1.0 (sin simulación Monte Carlo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
        if (p.hasVerifiableData) {
            item {
                DarkCardContainer {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Líneas Más / Menos goles", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        p.goalLines.forEach { line ->
                            InfoRow(
                                "O/U ${line.line}",
                                "Más ${line.overPct}% (${line.overFairOdds}) · Menos ${line.underPct}% (${line.underFairOdds})"
                            )
                        }
                    }
                }
            }
            p.cornersPrediction?.let { cp ->
                item {
                    DarkCardContainer {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Córners reales (modelo independiente §8)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            InfoRow(
                                bundle.fixture.homeTeam.name,
                                "${DateFormatUtil.fmtDouble(cp.homeAvgCorners)} / partido (${cp.homeSampleSize} PJ)"
                            )
                            InfoRow(
                                bundle.fixture.awayTeam.name,
                                "${DateFormatUtil.fmtDouble(cp.awayAvgCorners)} / partido (${cp.awaySampleSize} PJ)"
                            )
                            InfoRow("Total esperado", DateFormatUtil.fmtDouble(cp.expectedTotalCorners))
                            HorizontalDivider(color = BorderSlate)
                            cp.lines.forEach { line ->
                                InfoRow(
                                    "Córners ${line.line}",
                                    "Más ${line.overPct}% · Menos ${line.underPct}%"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun H2HTabContent(bundle: MatchDetailBundle) {
    val homeId = bundle.fixture.homeTeam.id
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bundle.h2h.isEmpty()) {
            item {
                DarkCardContainer {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Sin historial H2H disponible",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${bundle.fixture.sourceLabel} no devolvió enfrentamientos previos para estos dos equipos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(bundle.h2h, key = { "h2h_${it.fixtureId}" }) { match ->
                val badge = when {
                    match.homeGoals == match.awayGoals -> Triple("D", Color(0xFF475569), Color.White)
                    (match.homeTeamId == homeId && match.homeGoals > match.awayGoals) ||
                        (match.awayTeamId == homeId && match.awayGoals > match.homeGoals) ->
                        Triple("W", FavoriteGreen, BgMain)
                    else -> Triple("L", LossRed, Color.White)
                }
                DarkCardContainer {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(badge.second),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badge.first,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = badge.third
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${match.homeTeamName} vs ${match.awayTeamName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${DateFormatUtil.formatShortDate(match.timestampSeconds, match.isoDate)} · ${match.leagueName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "${match.homeGoals} - ${match.awayGoals}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AiAnalysisTabContent(
    bundle: MatchDetailBundle,
    onGenerateAi: () -> Unit
) {
    val pred = bundle.prediction
    val diScore = PredictionEngine.calculateDiScore(pred, bundle.h2h.size, bundle.odds != null)
    val accessLevel = if (pred.hasVerifiableData) "A" else "C"
    val ai = bundle.aiAnalysis

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkCardContainer(borderColor = AccentCyan.copy(alpha = 0.5f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "FUTBOL PREDICTS OMEGA v7",
                        style = MaterialTheme.typography.titleMedium,
                        color = AccentCyan
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricPill("DI estimado", "$diScore/100", AccentCyan, Modifier.weight(1f))
                        MetricPill("Acceso", "Nivel $accessLevel", if (accessLevel == "A") FavoriteGreen else WarningAmber, Modifier.weight(1f))
                        MetricPill("Top", pred.top3ExactScores.firstOrNull()?.label ?: "—", TextPrimary, Modifier.weight(1f))
                    }
                    if (pred.hasVerifiableData) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("λ Local", DateFormatUtil.fmtDouble(pred.lambdaHome), TextPrimary, Modifier.weight(1f))
                            MetricPill("λ Visita", DateFormatUtil.fmtDouble(pred.lambdaAway), TextPrimary, Modifier.weight(1f))
                            MetricPill("1X2", "${pred.pctHome}/${pred.pctDraw}/${pred.pctAway}", FavoriteGreen, Modifier.weight(1f))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onGenerateAi,
                            enabled = !bundle.isLoadingAi,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgMain),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("generate_ai_button")
                        ) {
                            if (bundle.isLoadingAi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = BgMain, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = stringResource(R.string.action_generate_ai),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                        Surface(
                            onClick = { if (!bundle.isLoadingAi) onGenerateAi() },
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardDark,
                            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("retry_ai_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.action_retry_ai),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AccentCyan,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Evidence tags legend
        item {
            DarkCardContainer(backgroundColor = BgCardDark) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EvidenceTag.entries.forEach { tag ->
                        Text(
                            text = "${tag.emoji} ${tag.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (ai != null) {
            item {
                DarkCardContainer {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Informe redactado por: ${ai.providerUsed.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (ai.providerUsed != com.example.model.AiProvider.LOCAL) FavoriteGreen else AccentCyan
                        )
                        if (ai.warningNote != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = WarningAmber.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ai.warningNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarningAmber,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Text(
                            text = ai.narrative,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
            item {
                DarkCardContainer(borderColor = WarningAmber.copy(alpha = 0.5f)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.msg_invalidation_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = WarningAmber
                        )
                        Text(
                            text = ai.invalidationScenario,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.msg_ai_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}
