package dev.smoreg.raa.mission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwayTest {
    // Tbilisi, Rustaveli metro; a degree of latitude is ~111.2 km, so 0.001° ≈ 111 m north.
    private val home = Spot(41.7010, 44.7980, accuracyM = 20f)
    private fun north(meters: Double, accuracy: Float = 20f) = Spot(home.lat + meters / 111_195.0, home.lon, accuracy)

    @Test fun distanceMatchesKnownValues() {
        assertEquals(111_195.0, metersBetween(Spot(0.0, 0.0, 0f), Spot(1.0, 0.0, 0f)), 1.0)
        assertEquals(1_000.0, metersBetween(home, north(1_000.0)), 1.0)
    }

    @Test fun bathroomIsNotAway() {
        assertFalse(isAway(north(15.0), listOf(home)))
    }

    @Test fun anotherDistrictIsAway() {
        assertTrue(isAway(north(5_000.0), listOf(home)))
    }

    @Test fun oneNearCodeIsEnough() {
        val office = north(8_000.0)
        assertFalse(isAway(north(7_990.0), listOf(home, office)))
    }

    @Test fun errorCountsAgainstDistance() {
        // 1.1 km is beyond the radius only if both fixes are sharper than 100 m between them.
        assertTrue(isAway(north(1_100.0, accuracy = 30f), listOf(home)))
        assertFalse(isAway(north(1_100.0, accuracy = 150f), listOf(home)))
        // Coarse location (~2 km) cannot tell 1.5 km apart.
        assertFalse(isAway(north(1_500.0, accuracy = 2_000f), listOf(home)))
    }

    @Test fun noKnownPlacesMeansNotAway() {
        assertFalse(isAway(north(50_000.0), emptyList()))
    }
}
