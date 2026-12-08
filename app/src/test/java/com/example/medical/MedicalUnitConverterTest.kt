package com.example.medical

import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class MedicalUnitConverterTest {
    private fun check(a: MedicalAnalyte, raw: String, target: MedicalUnit, expected: String, tolerance: String) {
        val value = BigDecimal(raw)
        val result = MedicalUnitConverter.convert(a, value, MedicalUnit.MG_DL, target)
        assertTrue(result.convertedValue.subtract(BigDecimal(expected)).abs() <= BigDecimal(tolerance))
        assertEquals(value, result.originalValue)
        val reverse = MedicalUnitConverter.convert(a, result.convertedValue.round(java.math.MathContext(16)), target, MedicalUnit.MG_DL)
        assertTrue(reverse.convertedValue.subtract(value).abs() < BigDecimal("0.000000001"))
    }

    @Test fun glucose() = check(MedicalAnalyte.GLUCOSE, "100", MedicalUnit.MMOL_L, "5.55", "0.002")
    @Test fun cholesterol() = check(MedicalAnalyte.TOTAL_CHOLESTEROL, "200", MedicalUnit.MMOL_L, "5.17", "0.003")
    @Test fun creatinine() = check(MedicalAnalyte.CREATININE, "1", MedicalUnit.UMOL_L, "88.4", "0.01")
    @Test fun urate() = check(MedicalAnalyte.URIC_ACID, "6", MedicalUnit.UMOL_L, "356.9", "0.1")
    @Test fun calcium() = check(MedicalAnalyte.TOTAL_CALCIUM, "10", MedicalUnit.MMOL_L, "2.495", "0.001")
    @Test fun unknownAnalyte() { assertNull(MedicalAnalyte.resolve("unknown")); assertNull(MedicalAnalyte.resolve("calcium")) }
    @Test fun aliases() { assertEquals(MedicalAnalyte.GLUCOSE, MedicalAnalyte.resolve(" GLU ")) }
    @Test fun unitCaseMatters() { assertNull(MedicalUnit.resolve("MMOL/L")); assertNull(MedicalUnit.resolve("mg/L")) }
    @Test fun microAliases() { assertEquals(MedicalUnit.UMOL_L, MedicalUnit.resolve("µmol/L")) }
    @Test(expected = IllegalArgumentException::class)
    fun negativeRejected() { MedicalUnitConverter.convert(MedicalAnalyte.GLUCOSE, BigDecimal("-1"), MedicalUnit.MG_DL, MedicalUnit.MMOL_L) }
}
