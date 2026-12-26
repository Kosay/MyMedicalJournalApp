package com.example.medical

import java.math.BigDecimal

enum class DecimalConvention { DOT, COMMA }
enum class ResultComparator { EXACT, LT, LE, GT, GE }
data class ParsedMedicalResult(val original: String, val value: BigDecimal, val comparator: ResultComparator)

object MedicalResultParser {
    fun parse(raw: String, convention: DecimalConvention): ParsedMedicalResult? {
        val text = raw.trim()
        if (text.length > 80) return null
        val prefixes = listOf("<=" to ResultComparator.LE, ">=" to ResultComparator.GE,
            "≤" to ResultComparator.LE, "≥" to ResultComparator.GE,
            "<" to ResultComparator.LT, ">" to ResultComparator.GT)
        val prefix = prefixes.firstOrNull { text.startsWith(it.first) }
        val number = if (prefix == null) text else text.removePrefix(prefix.first).trim()
        val separator = if (convention == DecimalConvention.DOT) '.' else ','
        val parts = number.split(separator)
        if (parts.size !in 1..2 || parts.any { it.isEmpty() || it.any { c -> c !in '0'..'9' } }) return null
        val value = number.replace(separator, '.').toBigDecimalOrNull() ?: return null
        if (value.precision() > 34 || value.scale() > 20) return null
        return ParsedMedicalResult(raw, value, prefix?.second ?: ResultComparator.EXACT)
    }
}
