# KMH Health — Main Plan v1.0

Goal: offline-first personal and family health records, reliable report extraction and deterministic unit conversion, with future DoctorData interoperability and bounded automation.

## Ordered delivery
1. Audit existing persistence, imports, exports and migrations; preserve existing records. Remove destructive fallback only with tested migration paths and recovery guidance.
2. Build versioned analyte dictionary and deterministic unit conversion engine (UCUM, analyte-specific rules, decimal arithmetic). Preserve original value/unit, comparator, specimen, method, source and conversion provenance. Unknown or ambiguous units must not be guessed.
3. Read text PDFs first, then scanned PDFs/images with OCR; use optional AI structured extraction only with explicit consent for external processing. Preserve original documents and page evidence; require review before committing extracted clinical values.
4. Preserve laboratory reference ranges and convert bounds with the same validated rule. Never infer missing ranges or diagnoses.
5. Expand medical history, surgery, allergies, immunizations, medications, imaging, visits, family history, women's and child health.
6. Implement validated FHIR R4 export for DoctorData, with patient identity matching, provenance, consent, deduplication and encrypted offline exchange. No shared database required.
7. Add Health Connect/device collection, WorkManager scheduling, reminders, reports and bounded health agent. No autonomous diagnosis or medication changes.
8. Test migration, conversion, extraction, privacy, interoperability and automation before release.

## Phase 1 baseline
- Room schema version 8; README version is stale.
- LabResultRecord currently stores Float, free-text unit/name/reference range, timestamp and profile ID.
- Destructive migration fallback risks data loss when no migration exists.
- No production schema change until migration and backup/restore compatibility are verified.
- Start with an isolated domain model; retain raw values, qualifiers and provenance. Do not silently normalize legacy data.

## Acceptance gates
- Synthetic/de-identified test reports only; no patient records committed to this public repository.
- Verified conversion rules with documented sources, precision and round-trip tests; unsupported conversions fail closed.
- Review ambiguous OCR, decimal separators, inequalities, missing units, multi-page tables and mismatched patient identity.
- Migration tests demonstrate preservation of existing records; backup and restore round trips.
- Clinical and privacy review before production release; no claim of medical certification.
- Each phase delivered through reviewed PRs; no automatic merge.
