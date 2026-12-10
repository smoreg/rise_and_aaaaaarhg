package dev.smoreg.raa.mission

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test fun similarityOfSameAndOpposite() {
        val a = floatArrayOf(1f, 2f, 3f)
        assertEquals(1f, similarity(a, floatArrayOf(2f, 4f, 6f)), 1e-6f)
        assertEquals(0f, similarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-6f)
        assertEquals(0f, similarity(a, FloatArray(3)), 0f)
    }

    @Test fun likenessIsTheBestShot() {
        val shots = listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        assertEquals(1f, likeness(floatArrayOf(0f, 5f), shots), 1e-6f)
        assertEquals(0f, likeness(floatArrayOf(1f), emptyList()), 0f)
    }

    @Test fun shotsSurviveTheDatabase() {
        val shots = listOf(floatArrayOf(0.5f, -1f, 3f), floatArrayOf(7f, 8f, 9f))
        val back = unpackShots(packShots(shots))
        assertEquals(2, back.size)
        shots.zip(back).forEach { (a, b) -> assertArrayEquals(a, b, 0f) }
    }

    @Test fun lineSitsBelowTheMiddle() {
        assertEquals(0.5f + 0.3f * 0.4f, lineBetween(elsewhere = 0.5f, itself = 0.8f)!!, 1e-6f)
    }

    @Test fun thingLikeEverythingElseIsRefused() {
        assertNull(lineBetween(elsewhere = 0.7f, itself = 0.75f))
    }

    @Test fun aSecondOfSteadyLookingIsNeeded() {
        val d = LookDetector()
        repeat(9) { d.feed(true, 100) }
        assertFalse(d.done)
        d.feed(true, 100)
        assertTrue(d.done)
    }

    @Test fun aGlanceInPassingDrains() {
        val d = LookDetector()
        repeat(6) { d.feed(true, 100) }
        repeat(3) { d.feed(false, 100) }
        assertEquals(0f, d.progress, 1e-6f)
    }
}
