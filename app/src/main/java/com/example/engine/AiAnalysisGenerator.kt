package com.example.engine

import com.example.model.AiAnalysisResult
import com.example.model.FixtureItem
import com.example.model.HeadToHeadMatch
import com.example.model.MatchOdds
import com.example.model.MatchPrediction
import java.util.Locale

/**
 * Generates OMEGA v7 editorial analysis strictly from pre-calculated real data.
 * Uses Gemini API if configured and reachable; otherwise falls back deterministically
 * to a structured Spanish report built from the exact same calculated values.
 */
object AiAnalysisGenerator {

    fun buildPrompt(
        fixture: FixtureItem,
        prediction: MatchPrediction,
        h2h: List<HeadToHeadMatch>,
        odds: MatchOdds?,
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
            appendLine("- Incluye las etiquetas: 🔵 verificado, 🟡 probable, 🔴 estimación del modelo, ⚪ no verificado.")
            appendLine("- Cierra con una breve explicación de qué escenario podría invalidar el pronóstico.")
            appendLine()
            appendLine("DATOS VERIFICADOS (${fixture.leagueName}, ${fixture.leagueCountry}, temporada ${fixture.season}):")
            appendLine("Partido: ${fixture.homeTeam.name} vs ${fixture.awayTeam.name}")
            appendLine("Nivel de acceso: $accessLevel | DI estimado: $diScore/100")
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
                    appendLine("Córners: No calculable: sin datos de córners")
                }
                appendLine("Saques de banda: No calculable: API sin datos de saques de banda")
                appendLine("H2H disponibles: ${h2h.size} partidos")
                if (odds != null) {
                    appendLine("Cuotas casa (${odds.bookmakerName ?: "API"}): 1=${odds.homeWin ?: "—"}, X=${odds.draw ?: "—"}, 2=${odds.awayWin ?: "—"}")
                } else {
                    appendLine("Cuotas casa: —")
                }
            } else {
                appendLine("Estado: Sin datos verificables suficientes (menos de 3 partidos jugados o API sin estadísticas).")
            }
        }
    }

    fun buildDeterministicFallback(
        fixture: FixtureItem,
        prediction: MatchPrediction,
        h2h: List<HeadToHeadMatch>,
        diScore: Int,
        accessLevel: String,
        warningNote: String? = null
    ): AiAnalysisResult {
        if (!prediction.hasVerifiableData) {
            return AiAnalysisResult(
                narrative = buildString {
                    appendLine("FUTBOL PREDICTS OMEGA v7 — Resumen determinista local")
                    appendLine("⚪ No verificado: no existen suficientes partidos jugados (mínimo 3 por equipo) ni estadísticas completas en ${fixture.sourceProvider.shortLabel} para calcular probabilidades.")
                    appendLine("🔵 Verificado: partido ${fixture.homeTeam.name} vs ${fixture.awayTeam.name} (${fixture.leagueName}, temporada ${fixture.season}).")
                    appendLine("⚪ Saques de banda: No calculable: API sin datos de saques de banda.")
                }.trim(),
                usedGemini = false,
                diScore = diScore,
                accessLevel = accessLevel,
                invalidationScenario = "Al no haber datos verificables suficientes, cualquier lectura previa carece de base estadística hasta que ambos clubes alcancen al menos 3 partidos registrados.",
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
            appendLine("🔵 Verificado: registros reales de ${fixture.sourceProvider.shortLabel} (${h?.played ?: 0} PJ ${fixture.homeTeam.name}: ${h?.goalsFor ?: 0} GF / ${h?.goalsAgainst ?: 0} GC; ${a?.played ?: 0} PJ ${fixture.awayTeam.name}: ${a?.goalsFor ?: 0} GF / ${a?.goalsAgainst ?: 0} GC).")
            appendLine("🔴 Estimación del modelo (Poisson + Dixon-Coles ρ = -0.10, k = 6.0): λ local ${fmt2(prediction.lambdaHome)} vs λ visitante ${fmt2(prediction.lambdaAway)}.")
            appendLine("🟡 Probable: tendencia principal hacia $favLabel. Distribución 1X2: ${prediction.pctHome}% / ${prediction.pctDraw}% / ${prediction.pctAway}%. Marcador exacto más probable: $top1.")
            if (o25 != null) {
                appendLine("🔴 Línea de 2.5 goles: Sí ${o25.overPct}% (cuota justa ${o25.overFairOdds}) · No ${o25.underPct}% (cuota justa ${o25.underFairOdds}). BTTS: Sí ${prediction.bttsYesPct}% · No ${prediction.bttsNoPct}%.")
            }
            if (c95 != null && prediction.cornersPrediction != null) {
                appendLine("🔵 Córners reales (últimos partidos): total esperado ${fmt2(prediction.cornersPrediction.expectedTotalCorners)}. Más de 9.5: Sí ${c95.overPct}% · No ${c95.underPct}%.")
            } else {
                appendLine("⚪ No verificado: No calculable: sin datos de córners.")
            }
            if (h2h.isNotEmpty()) {
                appendLine("🔵 H2H: ${h2h.size} enfrentamientos directos recientes verificados en ${fixture.sourceProvider.shortLabel}.")
            } else {
                appendLine("⚪ No verificado: sin enfrentamientos H2H recientes en el registro.")
            }
            append("⚪ Saques de banda: No calculable: API sin datos de saques de banda.")
        }

        val invalidation = buildString {
            append("Un evento de alta varianza —como expulsión temprana, penal en el arranque, rotación masiva no reflejada en los promedios de temporada o clima extremo— alteraría las tasas reales frente a λ local (${fmt2(prediction.lambdaHome)}) y λ visitante (${fmt2(prediction.lambdaAway)}).")
        }

        return AiAnalysisResult(
            narrative = narrative,
            usedGemini = false,
            diScore = diScore,
            accessLevel = accessLevel,
            invalidationScenario = invalidation,
            warningNote = warningNote
        )
    }

    private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)
}
