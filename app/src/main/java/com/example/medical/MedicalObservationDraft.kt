package com.example.medical

/**
 * Unverified extraction candidate, not a clinical record.
 * Raw strings preserve the document evidence, including decimal separators,
 * inequalities and qualitative results. No automatic persistence or conversion.
 */
data class MedicalObservationDraft(
    val originalTestName: String,
    val originalResult: String,
    val originalUnit: String?,
    val originalReferenceRange: String?,
    val sourceDocumentId: String?,
    val sourcePage: Int?,
    val specimen: String? = null,
    val method: String? = null,
    val collectionDateText: String? = null,
    val laboratoryName: String? = null
) {
    init {
        require(sourcePage == null || sourcePage >= 1)
        require(sourcePage == null || !sourceDocumentId.isNullOrBlank())
    }
}
