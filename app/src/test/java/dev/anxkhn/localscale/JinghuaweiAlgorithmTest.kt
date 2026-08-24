package dev.anxkhn.localscale

import dev.anxkhn.localscale.domain.JinghuaweiAlgorithm
import dev.anxkhn.localscale.domain.Sex
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JinghuaweiAlgorithmTest {
    @Test
    fun adultMaleProducesSaneRanges() {
        val result = JinghuaweiAlgorithm.calculate(
            weightKg = 72.4,
            adc = 520,
            sex = Sex.Male,
            age = 32,
            heightCm = 176,
        )
        assertNotNull(result)
        val body = result!!
        assertTrue(body.bmi in 18.0..30.0)
        assertTrue(body.bodyFatPercent in 5.0..50.0)
        assertTrue(body.waterPercent in 20.0..70.0)
        assertTrue(body.musclePercent in 15.0..75.0)
        assertTrue(body.proteinPercent in 10.0..50.0)
        assertTrue(body.visceralFat in 1..20)
        assertTrue(body.bmrKcal in 800..3000)
    }

    @Test
    fun rejectsBadAdc() {
        val result = JinghuaweiAlgorithm.calculate(70.0, 0, Sex.Female, 28, 165)
        assertTrue(result == null)
    }
}
