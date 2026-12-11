package com.example.medical
import java.io.InputStream

data class MedicalPdfPage(val pageNumber: Int, val text: String)
/** Adapter contract: implementation must enforce PDF byte/page/text limits, reject encrypted
 * or malformed files, and never execute embedded content. Caller owns input stream.
 * Blank pages require OCR; no clinical extraction or persistence occurs here. */
interface MedicalPdfReader {
    fun read(input: InputStream): List<MedicalPdfPage>
}
