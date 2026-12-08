package com.example.medical

enum class MedicalUnit(val ucum: String) {
    MG_DL("mg/dL"), MMOL_L("mmol/L"), UMOL_L("umol/L");

    companion object {
        fun resolve(raw: String): MedicalUnit? = when (raw.trim()) {
            "mg/dL" -> MG_DL
            "mmol/L" -> MMOL_L
            "umol/L", "µmol/L", "μmol/L" -> UMOL_L
            else -> null
        }
    }
}
