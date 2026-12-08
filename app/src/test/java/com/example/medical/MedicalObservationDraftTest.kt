package com.example.medical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedicalObservationDraftTest {
    @Test fun preservesOriginalEvidence() {
        val draft = MedicalObservationDraft("GLU", "< 5,6", "mmol/L", "3,9–5,5", "doc-1", 2)
        assertEquals("< 5,6", draft.originalResult)
        assertEquals("3,9–5,5", draft.originalReferenceRange)
        assertEquals("GLU", draft.originalTestName)
    }

    @Test fun missingUnitRemainsUnknown() {
        val draft = MedicalObservationDraft("Vitamin D", "24", null, null, "doc-1", 1)
        assertNull(draft.originalUnit)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidPage() {
        MedicalObservationDraft("GLU", "100", "mg/dL", null, "doc-1", 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPageWithoutDocument() {
        MedicalObservationDraft("GLU", "100", "mg/dL", null, null, 1)
    }
}
