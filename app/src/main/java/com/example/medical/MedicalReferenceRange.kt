package com.example.medical
import java.math.BigDecimal

data class MedicalReferenceRange(val original: String, val lower: BigDecimal, val upper: BigDecimal) {
    init { require(lower <= upper) }
    fun convert(rule: MedicalLabRule, from: String, to: String): MedicalReferenceRange? {
        val low = rule.convert(lower, from, to) ?: return null
        val high = rule.convert(upper, from, to) ?: return null
        return copy(lower = low, upper = high)
    }
    companion object {
        fun parse(raw: String, convention: DecimalConvention): MedicalReferenceRange? {
            val parts = raw.split(Regex("[-–—]"))
            if (parts.size != 2) return null
            val low = MedicalResultParser.parse(parts[0], convention) ?: return null
            val high = MedicalResultParser.parse(parts[1], convention) ?: return null
            if (low.comparator != ResultComparator.EXACT || high.comparator != ResultComparator.EXACT || low.value > high.value) return null
            return MedicalReferenceRange(raw, low.value, high.value)
        }
    }
}
