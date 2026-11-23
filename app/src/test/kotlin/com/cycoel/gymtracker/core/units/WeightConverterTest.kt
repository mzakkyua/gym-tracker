package com.cycoel.gymtracker.core.units

import com.cycoel.gymtracker.domain.model.WeightUnit
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightConverterTest {

    @Test
    fun kgToMg_andDisplay_preservesExactTwoDecimals() {
        val mg = WeightConverter.kgToMg(BigDecimal("82.75"))
        assertEquals(82_750_000L, mg)
        assertEquals(BigDecimal("82.75"), WeightConverter.mgToDisplay(mg, WeightUnit.KG))
    }

    @Test
    fun zeroWeight_convertsCleanly() {
        val mg = WeightConverter.toCanonicalMg(BigDecimal.ZERO, WeightUnit.KG)
        assertEquals(0L, mg)
        assertEquals(BigDecimal("0.00"), WeightConverter.mgToDisplay(mg, WeightUnit.KG))
        assertEquals(BigDecimal("0.00"), WeightConverter.mgToDisplay(mg, WeightUnit.LB))
    }

    @Test
    fun lbToMg_andBack_avoidsConversionDriftToTwoDecimals() {
        val input = BigDecimal("225.50")
        val mg = WeightConverter.lbToMg(input)
        assertEquals(input, WeightConverter.mgToDisplay(mg, WeightUnit.LB))
    }

    @Test
    fun largeWeight_doesNotOverflowLong() {
        val mg = WeightConverter.kgToMg(BigDecimal("5000.00"))
        assertEquals(5_000_000_000L, mg)
        assertEquals(BigDecimal("5000.00"), WeightConverter.mgToDisplay(mg, WeightUnit.KG))
    }
}
