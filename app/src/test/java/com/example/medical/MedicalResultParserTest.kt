package com.example.medical

import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class MedicalResultParserTest {
    @Test fun commaAndComparator() {
        val r = MedicalResultParser.parse("≤ 5,6", DecimalConvention.COMMA)!!
        assertEquals(BigDecimal("5.6"), r.value)
        assertEquals(ResultComparator.LE, r.comparator)
        assertEquals("≤ 5,6", r.original)
    }
    @Test fun dot() {
        assertEquals(BigDecimal("1.25"), MedicalResultParser.parse("1.25", DecimalConvention.DOT)?.value)
    }
    @Test fun rejectsWrongLocale() { assertNull(MedicalResultParser.parse("1,25", DecimalConvention.DOT)) }
    @Test fun rejectsGrouping() { assertNull(MedicalResultParser.parse("1,234.56", DecimalConvention.DOT)) }
    @Test fun rejectsQualitative() { assertNull(MedicalResultParser.parse("negative", DecimalConvention.DOT)) }
    @Test fun rejectsMissing() { assertNull(MedicalResultParser.parse("<", DecimalConvention.DOT)) }
    @Test fun rejectsExponent() { assertNull(MedicalResultParser.parse("1e3", DecimalConvention.DOT)) }
}
