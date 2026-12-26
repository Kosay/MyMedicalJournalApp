package com.example.medical
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class MedicalProcessingTest {
    @Test fun triglycerides() { assertEquals(0, MedicalLabRule.TRIGLYCERIDES.convert(BigDecimal("100"),"mg/dL","mmol/L")!!.compareTo(BigDecimal("1.129"))) }
    @Test fun hemoglobin() { assertEquals(0, MedicalLabRule.HEMOGLOBIN.convert(BigDecimal("12"),"g/dL","g/L")!!.compareTo(BigDecimal("120"))) }
    @Test fun wrongUnits() { assertNull(MedicalLabRule.GLUCOSE.convert(BigDecimal.ONE,"g/L","mmol/L")) }
    @Test fun qualitative() { assertEquals(QualitativeKind.NOT_DETECTED, MedicalQualitativeParser.parse("Not detected").kind) }
    @Test fun unknownQualitative() { assertNull(MedicalQualitativeParser.parse("possibly positive").kind) }
    @Test fun range() { val r = MedicalReferenceRange.parse("70–100",DecimalConvention.DOT)!!.convert(MedicalLabRule.GLUCOSE,"mg/dL","mmol/L")!!; assertEquals(0,r.upper.compareTo(BigDecimal("5.551"))); assertEquals("70–100",r.original) }
    @Test fun reversedRange() { assertNull(MedicalReferenceRange.parse("100–70",DecimalConvention.DOT)) }
}
