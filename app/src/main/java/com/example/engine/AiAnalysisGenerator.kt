package com.example.engine

import com.example.model.AiAnalysisResult
import com.example.model.AiProvider
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.HighlightlyReference
import com.example.model.MatchOdds
import com.example.model.MatchPrediction
import java.util.Locale

/**
 * Generates OMEGA v7 editorial analysis strictly from pre-calculated PredictionEngine data.
 * Percentages and odds ALWAYS come from PredictionEngine; AI providers only redact narrative.
 */
object AiAnalysisGenerator {

    const val SYSTEM_INSTRUCTION =
        "Eres un analista deportivo riguroso de FUTBOL PREDICTS OMEGA v7. " +
            "Redacta en español claro y conciso. " +
            "NO recalcules ni modifiques ningún número recibido. " +
            "NO inventes lesiones, alineaciones, árbitros, xG, rachas ni cuotas. " +
            "NO recomiendes apuestas, montos, boletos ni estrategias."

    fun buildPrompt(
        fixture: FixtureItem,
        prediction: MatchPrediction,
        h2h: List<HeadToHeadMatch>,
        odds: MatchOdds?,
        highlightlyRef: HighlightlyReference?,
        diScore: Int,
        accessLevel: String
    ): String {
        val o25 = prediction.goalLineFor(2.5)
        val c95 = prediction.cornersPrediction?.lineFor(9.5)
        val topScores = prediction.top3ExactScores.joinToString(", ") { "${it.label} (${it.percentage}%)" }

        return buildString {
            appendLine("Redacta un análisis deportivo conciso en español siguiendo la metodología FUTBOL PREDICTS OMEGA v7.")
            appendLine("REGLAS ESTRICTAS:")
            appendLine("- NO recalcules ni modifiques ningún número.")
            appendLine("- NO inventes lesiones, alineaciones, árbitros, xG, rachas ni cuotas.")
            appendLine("- NO recomiendes apuestas, montos, boletos ni estrategias.")
            appendLine("- Incluye obligatoriamente: DI estimado ($diScore/100), nivel de acceso ($accessLevel), λ local/visita, 1X2, BTTS, O/U 2.5, córners (o 'No calculable: sin datos verificables') y top marcador.")
            appendLine("- Incluye las etiquetas: 🔵 verificado, 🟡 probable, 🔴 estimación del modelo, ⚪ no verificado.")
            appendLine("- Cierra con la sección exacta 'El escenario que podría invalidar este pronóstico' y el aviso 'No es consejo de apuestas'.")
            appendLine()
            appendLine("FUENTE PRINCIPAL: ${fixture.sourceLabel} (${fixture.leagueName}, ${fixture.leagueCountry}, temporada ${fixture.season}/${(fixture.season + 1) % 100})")
            appendLine("Partido: ${fixture.homeTeam.name} vs ${fixture.awayTeam.name}")
            appendLine("DI estimado: $diScore/100 | Nivel de acceso: $accessLevel")
            if (prediction.hasVerifiableData) {
                val h = prediction.homeStats
                val a = prediction.awayStats
                appendLine("Local (${h?.teamName}): ${h?.played} PJ, ${h?.goalsFor} GF, ${h?.goalsAgainst} GC")
                appendLine("Visitante (${a?.teamName}): ${a?.played} PJ, ${a?.goalsFor} GF, ${a?.goalsAgainst} GC")
                appendLine("λ Local: ${fmt2(prediction.lambdaHome)} | λ Visitante: ${fmt2(prediction.lambdaAway)}")
                appendLine("1X2: Local ${prediction.pctHome}% | Empate ${prediction.pctDraw}% | Visitante ${prediction.pctAway}%")
                appendLine("Doble oportunidad: 1X ${prediction.doubleChance1X}% | 12 ${prediction.doubleChance12}% | X2 ${prediction.doubleChanceX2}%")
                appendLine("BTTS: Sí ${prediction.bttsYesPct}% | No ${prediction.bttsNoPct}%")
                if (o25 != null) {
                    appendLine("Más de 2.5 goles: Sí ${o25.overPct}% (cuota justa ${o25.overFairOdds}) | No ${o25.underPct}% (cuota justa ${o25.underFairOdds})")
                }
                appendLine("Top 3 marcadores exactos: $topScores")
                if (c95 != null && prediction.cornersPrediction != null) {
                    appendLine("Córners esperados totales: ${fmt2(prediction.cornersPrediction.expectedTotalCorners)} | Más de 9.5: Sí ${c95.overPct}% | No ${c95.underPct}%")
                } else {
                    appendLine("Córners: No calculable: sin datos verificables")
                }
                appendLine("H2H disponibles: ${h2h.size} partidos")
                if (odds != null) {
                    appendLine("Cuotas casa (${odds.bookmakerName ?: odds.sourceLabel}): 1=${odds.homeWin ?: "—"}, X=${odds.draw ?: "—"}, 2=${odds.awayWin ?: "—"}")
                } else {
                    appendLine("Cuotas casa: —")
                }
                if (highlightlyRef?.homeProbPct != null && highlightlyRef.drawProbPct != null && highlightlyRef.awayProbPct != null) {
                    appendLine("Referencia comparativa Highlightly 1X2: ${highlightlyRef.homeProbPct}% / ${highlightlyRef.drawProbPct}% / ${highlightlyRef.awayProbPct}%")
                }
            } else {
                appendLine("Estado: No calculable: sin datos verificables suficientes (mínimo 3 partidos por equipo).")
            }
        }
    }

    fun buildDeterministicFallback(
        fixture: FixtureItem,
        prediction: MatchPrediction,
        h2h: List<HeadToHeadMatch>,
        highlightlyRef: HighlightlyReference? = null,
        diScore: Int,
        accessLevel: String,
        warningNote: String? = null
    ): AiAnalysisResult {
        if (!prediction.hasVerifiableData) {
            return AiAnalysisResult(
                narrative = buildString {
                    appendLine("FUTBOL PREDICTS OMEGA v7 · DI estimado: $diScore/100 · Nivel de acceso: $accessLevel")
                    appendLine("🔵 Verificado (${fixture.sourceLabel}): ${fixture.homeTeam.name} vs ${fixture.awayTeam.name} (${fixture.leagueName}).")
                    appendLine("⚪ No verificado: No calculable: sin datos verificables (se requieren al menos 3 partidos jugados por equipo).")
                    appendLine("⚪ Córners: No calculable: sin datos verificables.")
                    append("No es consejo de apuestas.")
                },
                providerUsed = AiProvider.LOCAL,
                diScore = diScore,
                accessLevel = accessLevel,
                invalidationScenario = "Al no existir datos verificables suficientes, cualquier lectura previa carece de base estadística hasta completar una muestra mínima de 3 partidos por club.",
                warningNote = warningNote
            )
        }

        val h = prediction.homeStats
        val a = prediction.awayStats
        val o25 = prediction.goalLineFor(2.5)
        val c95 = prediction.cornersPrediction?.lineFor(9.5)
        val top1 = prediction.top3ExactScores.firstOrNull()?.label ?: "—"
        val favLabel = when {
            prediction.pctHome >= prediction.pctDraw && prediction.pctHome >= prediction.pctAway ->
                "${fixture.homeTeam.name} (${prediction.pctHome}%)"
            prediction.pctAway >= prediction.pctHome && prediction.pctAway >= prediction.pctDraw ->
                "${fixture.awayTeam.name} (${prediction.pctAway}%)"
            else -> "Empate (${prediction.pctDraw}%)"
        }

        val narrative = buildString {
            appendLine("DI estimado: $diScore/100 · Nivel de acceso: $accessLevel · Fuente: ${fixture.sourceLabel}")
            appendLine("🔵 Verificado: ${h?.played ?: 0} PJ ${fixture.homeTeam.name} (${h?.goalsFor ?: 0} GF / ${h?.goalsAgainst ?: 0} GC) vs ${a?.played ?: 0} PJ ${fixture.awayTeam.name} (${a?.goalsFor ?: 0} GF / ${a?.goalsAgainst ?: 0} GC).")
            appendLine("🔴 Estimación del modelo (Poisson + Dixon-Coles ρ = -0.10, k = 6): λ local ${fmt2(prediction.lambdaHome)} vs λ visita ${fmt2(prediction.lambdaAway)}.")
            appendLine("🟡 Probable: tendencia hacia $favLabel. 1X2: ${prediction.pctHome}% / ${prediction.pctDraw}% / ${prediction.pctAway}%. Top marcador: $top1.")
            if (o25 != null) {
                appendLine("🔴 O/U 2.5: Más ${o25.overPct}% (${o25.overFairOdds}) · Menos ${o25.underPct}% (${o25.underFairOdds}). BTTS: Sí ${prediction.bttsYesPct}% · No ${prediction.bttsNoPct}%.")
            }
            if (c95 != null && prediction.cornersPrediction != null) {
                appendLine("🔵 Córners (${prediction.cornersPrediction.homeSampleSize}/${prediction.cornersPrediction.awaySampleSize} PJ): total esperado ${fmt2(prediction.cornersPrediction.expectedTotalCorners)} · O/U 9.5: Sí ${c95.overPct}% / No ${c95.underPct}%.")
            } else {
                appendLine("⚪ Córners: No calculable: sin datos verificables.")
            }
            if (highlightlyRef?.homeProbPct != null && highlightlyRef.drawProbPct != null && highlightlyRef.awayProbPct != null) {
                appendLine("🟡 Referencia Highlightly 1X2: ${highlightlyRef.homeProbPct}% / ${highlightlyRef.drawProbPct}% / ${highlightlyRef.awayProbPct}%.")
            }
            if (h2h.isNotEmpty()) {
                appendLine("🔵 H2H: ${h2h.size} enfrentamientos verificados.")
            } else {
                appendLine("⚪ H2H: sin enfrentamientos recientes en la fuente actual.")
            }
            append("No es consejo de apuestas.")
        }

        val invalidation =
            "Una expulsión temprana, penal en el inicio, rotaciones importantes no reflejadas en la temporada o clima extremo desviarían los goles reales respecto a λ local (${fmt2(prediction.lambdaHome)}) y λ visita (${fmt2(prediction.lambdaAway)})."

        return AiAnalysisResult(
            narrative = narrative,
            providerUsed = AiProvider.LOCAL,
            diScore = diScore,
            accessLevel = accessLevel,
            invalidationScenario = invalidation,
            warningNote = warningNote
        )
    }

    private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)
}
