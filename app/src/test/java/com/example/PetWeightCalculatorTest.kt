package com.example

import com.example.domain.PetSizeTier
import com.example.domain.PetWeightCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PetWeightCalculatorTest {

    @Test
    fun calculatesGlacierTurtleFromAttachedPhotoAccurately() {
        val result = PetWeightCalculator.calculate(
            currentWeightKg = 18.36,
            currentAge = 50,
            targetAge = 100
        )

        assertEquals(3.366, result.hatchWeightAge1Kg, 0.001)
        assertEquals(3.06, result.baseWeightAge0Kg, 0.001)
        assertEquals(33.66, result.weightAtAge100Kg, 0.01)
        assertEquals(41.31, result.weightAtAge125Kg, 0.01)
        assertEquals(PetSizeTier.SEMI_HUGE, result.tier)
    }

    @Test
    fun parsesIndonesianDecimalCommaAndKgSuffix() {
        val weight = PetWeightCalculator.parseDecimal("18,36 KG")
        assertNotNull(weight)
        assertEquals(18.36, weight!!, 0.0001)
        assertNull(PetWeightCalculator.parseDecimal("abc"))
        assertNull(PetWeightCalculator.parseDecimal("-5"))
    }

    @Test
    fun classifiesAllSizeTiersCorrectly() {
        assertEquals(PetSizeTier.SMALL, PetSizeTier.fromHatchWeightAge1(0.85))
        assertEquals(PetSizeTier.NORMAL, PetSizeTier.fromHatchWeightAge1(1.50))
        assertEquals(PetSizeTier.LARGE, PetSizeTier.fromHatchWeightAge1(2.40))
        assertEquals(PetSizeTier.SEMI_HUGE, PetSizeTier.fromHatchWeightAge1(3.37))
        assertEquals(PetSizeTier.HUGE, PetSizeTier.fromHatchWeightAge1(6.20))
        assertEquals(PetSizeTier.SEMI_TITANIC, PetSizeTier.fromHatchWeightAge1(7.50))
        assertEquals(PetSizeTier.TITANIC, PetSizeTier.fromHatchWeightAge1(8.40))
        assertEquals(PetSizeTier.GODLY, PetSizeTier.fromHatchWeightAge1(9.60))
        assertEquals(PetSizeTier.COLOSSAL, PetSizeTier.fromHatchWeightAge1(11.20))
    }
}
