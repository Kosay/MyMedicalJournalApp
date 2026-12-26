package com.example.medical

import java.math.BigDecimal
import java.math.MathContext

/**
 * Candidate conversion rules for mass-to-amount concentration.
 * Not wired into clinical persistence. Requires clinical review before release.
 */
object MedicalUnitConverter {
    const val RULE_VERSION = "candidate-1"
    private val precision = MathContext.DECIMAL128

    data class Result(
        val analyte: MedicalAnalyte,
        val originalValue: BigDecimal,
        val originalUnit: MedicalUnit,
        val convertedValue: BigDecimal,
        val convertedUnit: MedicalUnit,
        val ruleVersion: String
    )

    fun convert(analyte: MedicalAnalyte, value: BigDecimal,
                from: MedicalUnit, to: MedicalUnit): Result {
        require(value.signum() >= 0) { "Negative concentration" }
        require(value.precision() <= 34 && value.scale() in -20..20) { "Unsupported numeric precision" }
        val mass = BigDecimal(analyte.molarMass)
        val converted = if (from == to) value else {
            val mmol = when (from) {
                MedicalUnit.MG_DL -> value.multiply(BigDecimal.TEN).divide(mass, precision)
                MedicalUnit.MMOL_L -> value
                MedicalUnit.UMOL_L -> value.movePointLeft(3)
            }
            when (to) {
                MedicalUnit.MG_DL -> mmol.multiply(mass, precision).divide(BigDecimal.TEN, precision)
                MedicalUnit.MMOL_L -> mmol
                MedicalUnit.UMOL_L -> mmol.movePointRight(3)
            }
        }
        return Result(analyte, value, from, converted, to, RULE_VERSION)
    }
}
