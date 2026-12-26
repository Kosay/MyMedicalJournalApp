package com.example.medical
import java.util.Locale

enum class QualitativeKind { POSITIVE, NEGATIVE, REACTIVE, NON_REACTIVE, DETECTED, NOT_DETECTED, INDETERMINATE }
data class MedicalQualitativeResult(val original: String, val kind: QualitativeKind?)
object MedicalQualitativeParser {
    fun parse(raw: String): MedicalQualitativeResult {
        val kind = when(raw.trim().lowercase(Locale.ROOT)) {
            "positive", "إيجابي" -> QualitativeKind.POSITIVE
            "negative", "سلبي" -> QualitativeKind.NEGATIVE
            "reactive" -> QualitativeKind.REACTIVE
            "non-reactive", "nonreactive" -> QualitativeKind.NON_REACTIVE
            "detected" -> QualitativeKind.DETECTED
            "not detected" -> QualitativeKind.NOT_DETECTED
            "indeterminate" -> QualitativeKind.INDETERMINATE
            else -> null
        }
        return MedicalQualitativeResult(raw, kind)
    }
}
