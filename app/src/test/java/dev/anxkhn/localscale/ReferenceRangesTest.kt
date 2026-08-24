package dev.anxkhn.localscale

import dev.anxkhn.localscale.domain.MetricTone
import dev.anxkhn.localscale.domain.ReferenceRanges
import dev.anxkhn.localscale.domain.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ReferenceRangesTest {
    @Test
    fun idealWeightIsBmi22() {
        val ideal = ReferenceRanges.idealWeightKg(176)
        assertTrue(abs(ideal - 68.1472) < 0.05)
    }

    @Test
    fun asianBmiCutoffAt23IsOverweight() {
        assertEquals("Overweight", ReferenceRanges.bmi(23.0).label)
        assertEquals(MetricTone.Warn, ReferenceRanges.bmi(23.0).tone)
        assertEquals("Standard", ReferenceRanges.bmi(22.4).label)
    }

    @Test
    fun aceMaleFat25IsHigh() {
        assertEquals("High", ReferenceRanges.bodyFat(27.2, Sex.Male).label)
        assertEquals(MetricTone.Bad, ReferenceRanges.bodyFat(27.2, Sex.Male).tone)
    }
}
