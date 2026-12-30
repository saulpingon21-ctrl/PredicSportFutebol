package com.example.engine

import com.example.model.CornersPrediction
import com.example.model.DoubleChancePick
import com.example.model.ExactScorePrediction
import com.example.model.MatchPrediction
import com.example.model.OverUnderLine
import com.example.model.TeamCornersData
import com.example.model.TeamGoalStats
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Pure analytical mathematical engine for football match probabilities.
 *
 * Implements:
 * - Shrunk attack/defense strengths (mu_L = 1.50, mu_V = 1.10, k = 6.0)
 * - Bivariate independent Poisson matrix 0..8 x 0..8
 * - Dixon-Coles low-score correlation correction (rho = -0.10) + renormalization to 1.0
 * - Exact largest-remainder integer rounding so each probability group sums strictly to 100%
 * - Independent Poisson convolution for Corners (no derivation from goals)
 */
object PredictionEngine {

    const val MU_HOME = 1.50
    const val MU_AWAY = 1.10
    const val SHRINKAGE_K = 6.0
    const val DIXON_COLES_RHO = -0.10
    const val MAX_GOALS = 8
    const val MAX_CORNERS = 30
    const val MIN_MATCHES_REQUIRED = 3
    const val MSG_NO_VERIFIABLE_DATA = "Sin datos verificables"

    private val GOAL_LINES = listOf(0.5, 1.5, 2.5, 3.5)
    private val CORNER_LINES = listOf(6.5, 7.5, 8.5, 9.5, 10.5)

    fun shrink(rawFactor: Double, matchesPlayed: Int, k: Double = SHRINKAGE_K): Double {
        val n = matchesPlayed.toDouble().coerceAtLeast(0.0)
        return (n * rawFactor + k * 1.0) / (n + k)
    }

    fun poissonProbability(k: Int, lambda: Double): Double {
        if (k < 0) return 0.0
        if (lambda <= 0.0) return if (k == 0) 1.0 else 0.0
        var factorial = 1.0
        for (i in 2..k) factorial *= i.toDouble()
        var power = 1.0
        for (i in 1..k) power *= lambda
        return exp(-lambda) * power / factorial
    }

    /**
     * Builds the normalized (MAX_GOALS+1) x (MAX_GOALS+1) score matrix using Poisson + Dixon-Coles.
     */
    fun buildScoreMatrix(
        lambdaHome: Double,
        lambdaAway: Double,
        rho: Double = DIXON_COLES_RHO
    ): Array<DoubleArray> {
        val size = MAX_GOALS + 1
        val matrix = Array(size) { DoubleArray(size) }
        val homeProbs = DoubleArray(size) { poissonProbability(it, lambdaHome) }
        val awayProbs = DoubleArray(size) { poissonProbability(it, lambdaAway) }

        var sum = 0.0
        for (i in 0..MAX_GOALS) {
            for (j in 0..MAX_GOALS) {
                val tau = when {
                    i == 0 && j == 0 -> (1.0 - lambdaHome * lambdaAway * rho).coerceAtLeast(0.0)
                    i == 0 && j == 1 -> (1.0 + lambdaHome * rho).coerceAtLeast(0.0)
                    i == 1 && j == 0 -> (1.0 + lambdaAway * rho).coerceAtLeast(0.0)
                    i == 1 && j == 1 -> (1.0 - rho).coerceAtLeast(0.0)
                    else -> 1.0
                }
                val value = (homeProbs[i] * awayProbs[j] * tau).coerceAtLeast(0.0)
                matrix[i][j] = value
                sum += value
            }
        }

        if (sum > 0.0) {
            for (i in 0..MAX_GOALS) {
                for (j in 0..MAX_GOALS) {
                    matrix[i][j] /= sum
                }
            }
        }
        return matrix
    }

    /**
     * Calculates fair decimal odds = 1 / probability (2 decimals) or "—" if <= 0.
     */
    fun formatFairOdds(probability: Double): String {
        if (probability <= 0.0 || probability.isNaN() || probability.isInfinite()) return "—"
        return String.format(Locale.US, "%.2f", 1.0 / probability)
    }

    fun formatPct1(value: Double): String = String.format(Locale.US, "%.1f%%", value)

    /**
     * Largest-remainder rounding to 1 decimal place (tenths summing strictly to 1000 = 100.0%).
     */
    fun normalizePercentagesTo1Decimal(probabilities: List<Double>): List<Double> {
        if (probabilities.isEmpty()) return emptyList()
        val total = probabilities.sum()
        if (total <= 0.0) return List(probabilities.size) { 0.0 }

        val scaled = probabilities.map { (it / total) * 1000.0 }
        val floors = scaled.map { kotlin.math.floor(it).toInt() }.toMutableList()
        val remainder = 1000 - floors.sum()

        if (remainder > 0) {
            val order = scaled.indices.sortedWith(
                compareByDescending<Int> { scaled[it] - floors[it] }
                    .thenByDescending { scaled[it] }
            )
            for (k in 0 until remainder) {
                floors[order[k % order.size]] += 1
            }
        } else if (remainder < 0) {
            val maxIndex = scaled.indices.maxByOrNull { scaled[it] } ?: 0
            floors[maxIndex] = (floors[maxIndex] + remainder).coerceAtLeast(0)
        }
        return floors.map { it / 10.0 }
    }

    /**
     * Largest-remainder method ensuring integer percentages sum strictly to 100.
     * Ties are broken by adjusting the largest raw probability component.
     */
    fun normalizePercentagesTo100(probabilities: List<Double>): List<Int> {
        if (probabilities.isEmpty()) return emptyList()
        val total = probabilities.sum()
        if (total <= 0.0) return List(probabilities.size) { 0 }

        val scaled = probabilities.map { (it / total) * 100.0 }
        val floors = scaled.map { kotlin.math.floor(it).toInt() }.toMutableList()
        val remainder = 100 - floors.sum()

        if (remainder > 0) {
            // Distribute remaining points to largest fractional remainders (tie-break by highest value)
            val order = scaled.indices.sortedWith(
                compareByDescending<Int> { scaled[it] - floors[it] }
                    .thenByDescending { scaled[it] }
            )
            for (k in 0 until remainder) {
                floors[order[k % order.size]] += 1
            }
        } else if (remainder < 0) {
            val maxIndex = scaled.indices.maxByOrNull { scaled[it] } ?: 0
            floors[maxIndex] = (floors[maxIndex] + remainder).coerceAtLeast(0)
        }

        // Safety final adjustment on largest component to guarantee exact 100
        val finalDiff = 100 - floors.sum()
        if (finalDiff != 0) {
            val maxIdx = scaled.indices.maxByOrNull { scaled[it] } ?: 0
            floors[maxIdx] = (floors[maxIdx] + finalDiff).coerceAtLeast(0)
        }
        return floors
    }

    fun predict(
        homeStats: TeamGoalStats?,
        awayStats: TeamGoalStats?,
        homeCorners: TeamCornersData? = null,
        awayCorners: TeamCornersData? = null
    ): MatchPrediction {
        val cornersPred = predictCorners(homeCorners, awayCorners)

        if (homeStats == null || awayStats == null ||
            homeStats.played < MIN_MATCHES_REQUIRED ||
            awayStats.played < MIN_MATCHES_REQUIRED
        ) {
            return MatchPrediction(
                hasVerifiableData = false,
                statusMessage = MSG_NO_VERIFIABLE_DATA,
                homeStats = homeStats,
                awayStats = awayStats,
                cornersPrediction = cornersPred
            )
        }

        val nH = homeStats.played
        val nA = awayStats.played

        val rawAttH = (homeStats.goalsFor.toDouble() / nH) / MU_HOME
        val rawDefH = (homeStats.goalsAgainst.toDouble() / nH) / MU_AWAY
        val rawAttA = (awayStats.goalsFor.toDouble() / nA) / MU_AWAY
        val rawDefA = (awayStats.goalsAgainst.toDouble() / nA) / MU_HOME

        val attH = shrink(rawAttH, nH, SHRINKAGE_K).coerceAtLeast(0.15)
        val defH = shrink(rawDefH, nH, SHRINKAGE_K).coerceAtLeast(0.15)
        val attA = shrink(rawAttA, nA, SHRINKAGE_K).coerceAtLeast(0.15)
        val defA = shrink(rawDefA, nA, SHRINKAGE_K).coerceAtLeast(0.15)

        val lambdaHome = (MU_HOME * attH * defA).coerceAtLeast(0.05)
        val lambdaAway = (MU_AWAY * attA * defH).coerceAtLeast(0.05)

        val matrix = buildScoreMatrix(lambdaHome, lambdaAway, DIXON_COLES_RHO)

        var pHome = 0.0
        var pDraw = 0.0
        var pAway = 0.0
        var pBttsYes = 0.0
        var matrixSum = 0.0
        val scoreEntries = mutableListOf<Triple<Int, Int, Double>>()

        for (i in 0..MAX_GOALS) {
            for (j in 0..MAX_GOALS) {
                val p = matrix[i][j]
                matrixSum += p
                when {
                    i > j -> pHome += p
                    i == j -> pDraw += p
                    else -> pAway += p
                }
                if (i >= 1 && j >= 1) {
                    pBttsYes += p
                }
                scoreEntries.add(Triple(i, j, p))
            }
        }

        val pBttsNo = (1.0 - pBttsYes).coerceAtLeast(0.0)

        val oneXTwoPcts = normalizePercentagesTo100(listOf(pHome, pDraw, pAway))
        val pctHome = oneXTwoPcts[0]
        val pctDraw = oneXTwoPcts[1]
        val pctAway = oneXTwoPcts[2]

        val bttsPcts = normalizePercentagesTo100(listOf(pBttsYes, pBttsNo))

        val goalLines = GOAL_LINES.map { line ->
            var pOver = 0.0
            for (i in 0..MAX_GOALS) {
                for (j in 0..MAX_GOALS) {
                    if (i + j > line) {
                        pOver += matrix[i][j]
                    }
                }
            }
            val pUnder = (1.0 - pOver).coerceAtLeast(0.0)
            val pairPcts = normalizePercentagesTo100(listOf(pOver, pUnder))
            OverUnderLine(
                line = line,
                overProbability = pOver,
                underProbability = pUnder,
                overPct = pairPcts[0],
                underPct = pairPcts[1],
                overFairOdds = formatFairOdds(pOver),
                underFairOdds = formatFairOdds(pUnder)
            )
        }

        val oneXTwoPcts1 = normalizePercentagesTo1Decimal(listOf(pHome, pDraw, pAway))
        val dc1XDec = ((oneXTwoPcts1[0] + oneXTwoPcts1[1]) * 10.0).roundToInt() / 10.0
        val dc12Dec = ((oneXTwoPcts1[0] + oneXTwoPcts1[2]) * 10.0).roundToInt() / 10.0
        val dcX2Dec = ((oneXTwoPcts1[1] + oneXTwoPcts1[2]) * 10.0).roundToInt() / 10.0

        val dcOptions = listOf(
            DoubleChancePick("1X", dc1XDec, "Local o empate", formatFairOdds(pHome + pDraw)),
            DoubleChancePick("12", dc12Dec, "Local o visitante", formatFairOdds(pHome + pAway)),
            DoubleChancePick("X2", dcX2Dec, "Empate o visitante", formatFairOdds(pDraw + pAway))
        )
        val safestDc = dcOptions.maxByOrNull { it.percentage }

        val line15 = goalLines.find { abs(it.line - 1.5) < 0.01 }

        val top3Scores = scoreEntries
            .sortedByDescending { it.third }
            .take(3)
            .map { (h, a, p) ->
                ExactScorePrediction(
                    homeGoals = h,
                    awayGoals = a,
                    rawProbability = p,
                    percentage = (p * 100.0).roundToInt()
                )
            }

        return MatchPrediction(
            hasVerifiableData = true,
            statusMessage = null,
            homeStats = homeStats,
            awayStats = awayStats,
            muHome = MU_HOME,
            muAway = MU_AWAY,
            shrinkageK = SHRINKAGE_K,
            rho = DIXON_COLES_RHO,
            attHome = attH,
            defHome = defH,
            attAway = attA,
            defAway = defA,
            lambdaHome = lambdaHome,
            lambdaAway = lambdaAway,
            matrixNormalizedSum = matrixSum,
            probHome = pHome,
            probDraw = pDraw,
            probAway = pAway,
            pctHome = pctHome,
            pctDraw = pctDraw,
            pctAway = pctAway,
            doubleChance1X = pctHome + pctDraw,
            doubleChance12 = pctHome + pctAway,
            doubleChanceX2 = pctDraw + pctAway,
            doubleChance1XPct = dc1XDec,
            doubleChance12Pct = dc12Dec,
            doubleChanceX2Pct = dcX2Dec,
            safestDoubleChance = safestDc,
            over15Pct = line15?.overPct ?: 0,
            under15Pct = line15?.underPct ?: 0,
            over15FairOdds = line15?.overFairOdds ?: "—",
            under15FairOdds = line15?.underFairOdds ?: "—",
            bttsYesProb = pBttsYes,
            bttsNoProb = pBttsNo,
            bttsYesPct = bttsPcts[0],
            bttsNoPct = bttsPcts[1],
            goalLines = goalLines,
            top3ExactScores = top3Scores,
            fairOddsHome = formatFairOdds(pHome),
            fairOddsDraw = formatFairOdds(pDraw),
            fairOddsAway = formatFairOdds(pAway),
            fairOddsBttsYes = formatFairOdds(pBttsYes),
            fairOddsBttsNo = formatFairOdds(pBttsNo),
            cornersPrediction = cornersPred
        )
    }

    /**
     * Independent Corners Poisson convolution model (§8).
     * Never derives corners from goals.
     */
    fun predictCorners(
        homeCorners: TeamCornersData?,
        awayCorners: TeamCornersData?
    ): CornersPrediction? {
        if (homeCorners == null || awayCorners == null ||
            homeCorners.sampleMatches <= 0 || awayCorners.sampleMatches <= 0
        ) {
            return null
        }
        val expectedTotal = (homeCorners.averageCorners + awayCorners.averageCorners).coerceAtLeast(0.0)
        if (expectedTotal <= 0.0) return null

        // Exact analytical Poisson convolution: sum of two independent Poisson(λH) + Poisson(λA)
        // equals Poisson(λH + λA); we verify via explicit convolution over 0..MAX_CORNERS.
        val distHome = DoubleArray(MAX_CORNERS + 1) { poissonProbability(it, homeCorners.averageCorners) }
        val distAway = DoubleArray(MAX_CORNERS + 1) { poissonProbability(it, awayCorners.averageCorners) }
        val totalDist = DoubleArray(MAX_CORNERS + 1)
        var totalMass = 0.0
        for (h in 0..MAX_CORNERS) {
            for (a in 0..(MAX_CORNERS - h)) {
                val p = distHome[h] * distAway[a]
                totalDist[h + a] += p
                totalMass += p
            }
        }
        if (totalMass > 0.0) {
            for (t in 0..MAX_CORNERS) {
                totalDist[t] /= totalMass
            }
        }

        val lines = CORNER_LINES.map { line ->
            var pOver = 0.0
            for (total in 0..MAX_CORNERS) {
                if (total > line) {
                    pOver += totalDist[total]
                }
            }
            val pUnder = (1.0 - pOver).coerceAtLeast(0.0)
            val pairPcts = normalizePercentagesTo100(listOf(pOver, pUnder))
            OverUnderLine(
                line = line,
                overProbability = pOver,
                underProbability = pUnder,
                overPct = pairPcts[0],
                underPct = pairPcts[1],
                overFairOdds = formatFairOdds(pOver),
                underFairOdds = formatFairOdds(pUnder)
            )
        }

        return CornersPrediction(
            homeAvgCorners = homeCorners.averageCorners,
            awayAvgCorners = awayCorners.averageCorners,
            homeSampleSize = homeCorners.sampleMatches,
            awaySampleSize = awayCorners.sampleMatches,
            expectedTotalCorners = expectedTotal,
            lines = lines
        )
    }

    /**
     * Calculates estimated Data Integrity (DI) score (0-100) for OMEGA v7 AI analysis.
     */
    fun calculateDiScore(
        prediction: MatchPrediction,
        h2hCount: Int,
        hasOdds: Boolean
    ): Int {
        if (!prediction.hasVerifiableData) return 15
        var score = 35
        val homePlayed = prediction.homeStats?.played ?: 0
        val awayPlayed = prediction.awayStats?.played ?: 0
        val minPlayed = minOf(homePlayed, awayPlayed)
        score += (minPlayed.coerceAtMost(20) * 1.5).roundToInt() // up to +30
        if (h2hCount > 0) score += (h2hCount.coerceAtMost(5) * 3) // up to +15
        if (prediction.cornersPrediction != null) score += 12
        if (hasOdds) score += 8
        return score.coerceIn(0, 100)
    }

    fun isAlmostEqual(a: Double, b: Double, eps: Double = 1e-6): Boolean = abs(a - b) < eps
}
