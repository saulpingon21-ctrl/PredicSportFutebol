package com.example

import com.example.engine.PredictionEngine
import com.example.model.TeamCornersData
import com.example.model.TeamGoalStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PredictionEngineTest {

    @Test
    fun `score matrix with dixon coles is normalized to 1`() {
        val matrix = PredictionEngine.buildScoreMatrix(lambdaHome = 1.65, lambdaAway = 1.12, rho = -0.10)
        var sum = 0.0
        for (i in 0..PredictionEngine.MAX_GOALS) {
            for (j in 0..PredictionEngine.MAX_GOALS) {
                assertTrue("Cell ($i,$j) should be non-negative", matrix[i][j] >= 0.0)
                sum += matrix[i][j]
            }
        }
        assertTrue("Expected normalized sum 1.0 but got $sum", abs(sum - 1.0) < 1e-9)
    }

    @Test
    fun `one x two and binary groups sum strictly to 100 percent`() {
        val home = TeamGoalStats(1, "Local FC", 39, 2026, played = 12, goalsFor = 22, goalsAgainst = 11)
        val away = TeamGoalStats(2, "Visita FC", 39, 2026, played = 12, goalsFor = 14, goalsAgainst = 18)

        val pred = PredictionEngine.predict(home, away)

        assertTrue(pred.hasVerifiableData)
        assertTrue(abs(pred.matrixNormalizedSum - 1.0) < 1e-9)
        assertEquals(100, pred.pctHome + pred.pctDraw + pred.pctAway)
        assertEquals(100, pred.bttsYesPct + pred.bttsNoPct)
        assertEquals(pred.pctHome + pred.pctDraw, pred.doubleChance1X)
        assertEquals(pred.pctHome + pred.pctAway, pred.doubleChance12)
        assertEquals(pred.pctDraw + pred.pctAway, pred.doubleChanceX2)

        assertEquals(4, pred.goalLines.size)
        pred.goalLines.forEach { line ->
            assertEquals("Line ${line.line} must sum 100%", 100, line.overPct + line.underPct)
        }
        assertEquals(3, pred.top3ExactScores.size)
        assertNull("Corners must stay null when no corner data provided", pred.cornersPrediction)
    }

    @Test
    fun `teams with fewer than 3 played matches return no verifiable data`() {
        val home = TeamGoalStats(1, "Local FC", 140, 2026, played = 2, goalsFor = 3, goalsAgainst = 1)
        val away = TeamGoalStats(2, "Visita FC", 140, 2026, played = 10, goalsFor = 15, goalsAgainst = 10)

        val pred = PredictionEngine.predict(home, away)

        assertFalse(pred.hasVerifiableData)
        assertEquals(PredictionEngine.MSG_NO_VERIFIABLE_DATA, pred.statusMessage)
    }

    @Test
    fun `independent corners model computes all required lines summing to 100 percent`() {
        val home = TeamGoalStats(1, "Local FC", 135, 2026, played = 10, goalsFor = 16, goalsAgainst = 10)
        val away = TeamGoalStats(2, "Visita FC", 135, 2026, played = 10, goalsFor = 12, goalsAgainst = 13)
        val hc = TeamCornersData(1, averageCorners = 5.67, sampleMatches = 3, matchCornerCounts = listOf(5, 6, 6))
        val ac = TeamCornersData(2, averageCorners = 4.33, sampleMatches = 3, matchCornerCounts = listOf(4, 4, 5))

        val pred = PredictionEngine.predict(home, away, hc, ac)
        val cp = pred.cornersPrediction
        assertNotNull(cp)
        assertTrue(abs(cp!!.expectedTotalCorners - 10.0) < 1e-6)
        assertEquals(5, cp.lines.size)
        cp.lines.forEach { line ->
            assertEquals("Corners line ${line.line} must sum 100%", 100, line.overPct + line.underPct)
        }
    }

    @Test
    fun `fair odds handles zero and positive probabilities`() {
        assertEquals("—", PredictionEngine.formatFairOdds(0.0))
        assertEquals("—", PredictionEngine.formatFairOdds(-0.2))
        assertEquals("2.00", PredictionEngine.formatFairOdds(0.5))
        assertEquals("4.00", PredictionEngine.formatFairOdds(0.25))
    }

    @Test
    fun `rounding largest remainder preserves sum of 100 across tricky splits`() {
        val split = PredictionEngine.normalizePercentagesTo100(listOf(1.0 / 3.0, 1.0 / 3.0, 1.0 / 3.0))
        assertEquals(100, split.sum())
        assertEquals(3, split.size)
    }
}
