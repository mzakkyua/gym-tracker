package com.cycoel.gymtracker.core.units

import com.cycoel.gymtracker.domain.model.WeightUnit
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Canonical integer-milligram weight conversion utilities (PRD §5.5; TA §6).
 *
 * Weights are stored as Long milligrams (1 kg = 1,000,000 mg) to avoid floating-point drift.
 * UI inputs accept at most 2 decimal places in kg or lb; display converts from canonical mg.
 */
object WeightConverter {
    const val MG_PER_KG: Long = 1_000_000L

    // Exact international avoirdupois pound = 0.45359237 kg = 453,592.37 mg.
    private val MG_PER_KG_BD = BigDecimal(MG_PER_KG)
    private val MG_PER_LB_BD = BigDecimal("453592.37")

    fun kgToMg(kg: BigDecimal): Long =
        kg.multiply(MG_PER_KG_BD).setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun kgToMg(kg: Double): Long = kgToMg(BigDecimal.valueOf(kg))

    fun lbToMg(lb: BigDecimal): Long =
        lb.multiply(MG_PER_LB_BD).setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun lbToMg(lb: Double): Long = lbToMg(BigDecimal.valueOf(lb))

    fun toCanonicalMg(value: BigDecimal, unit: WeightUnit): Long = when (unit) {
        WeightUnit.KG -> kgToMg(value)
        WeightUnit.LB -> lbToMg(value)
    }

    fun mgToKg(weightMg: Long): BigDecimal =
        BigDecimal(weightMg).divide(MG_PER_KG_BD, 6, RoundingMode.HALF_UP)

    fun mgToLb(weightMg: Long): BigDecimal =
        BigDecimal(weightMg).divide(MG_PER_LB_BD, 6, RoundingMode.HALF_UP)

    fun mgToDisplay(weightMg: Long, unit: WeightUnit): BigDecimal = when (unit) {
        WeightUnit.KG -> BigDecimal(weightMg).divide(MG_PER_KG_BD, 2, RoundingMode.HALF_UP)
        WeightUnit.LB -> BigDecimal(weightMg).divide(MG_PER_LB_BD, 2, RoundingMode.HALF_UP)
    }
}
