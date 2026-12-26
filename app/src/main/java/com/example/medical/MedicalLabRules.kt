package com.example.medical
import java.math.BigDecimal
import java.math.MathContext

/** Source-backed candidate rules; not approved for clinical persistence. */
enum class MedicalLabRule(val from: String, val to: String, val factor: String) {
    GLUCOSE("mg/dL","mmol/L","0.05551"),
    CHOLESTEROL("mg/dL","mmol/L","0.02586"),
    HDL("mg/dL","mmol/L","0.02586"),
    LDL("mg/dL","mmol/L","0.02586"),
    TRIGLYCERIDES("mg/dL","mmol/L","0.01129"),
    CREATININE("mg/dL","umol/L","88.4"),
    URIC_ACID("mg/dL","umol/L","59.48"),
    TOTAL_CALCIUM("mg/dL","mmol/L","0.2495"),
    HEMOGLOBIN("g/dL","g/L","10"),
    ALBUMIN("g/dL","g/L","10"),
    TOTAL_PROTEIN("g/dL","g/L","10");

    fun convert(value: BigDecimal, source: String, target: String): BigDecimal? {
        if (value.signum() < 0 || value.precision() > 34 || value.scale() !in -20..20) return null
        val f = BigDecimal(factor)
        return when {
            source == from && target == to -> value.multiply(f)
            source == to && target == from -> value.divide(f, MathContext.DECIMAL128)
            source == target && source in setOf(from,to) -> value
            else -> null
        }
    }
    companion object { const val VERSION = "kdigo-2009-candidate-1" }
}
