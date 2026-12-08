package com.example.medical

import java.util.Locale

enum class MedicalAnalyte(val molarMass: String, val aliases: Set<String>) {
    GLUCOSE("180.156", setOf("glucose", "glu", "blood glucose")),
    TOTAL_CHOLESTEROL("386.65", setOf("total cholesterol", "cholesterol", "chol")),
    HDL_CHOLESTEROL("386.65", setOf("hdl cholesterol", "hdl-c", "hdl")),
    LDL_CHOLESTEROL("386.65", setOf("ldl cholesterol", "ldl-c", "ldl")),
    CREATININE("113.12", setOf("creatinine", "crea")),
    URIC_ACID("168.11", setOf("uric acid", "urate")),
    TOTAL_CALCIUM("40.078", setOf("total calcium"));

    companion object {
        fun resolve(name: String): MedicalAnalyte? {
            val normalized = name.trim().lowercase(Locale.ROOT)
            return entries.singleOrNull { normalized in it.aliases }
        }
    }
}
