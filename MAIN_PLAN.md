# KMH Health — Main Development Plan v2.0

## Mission
Offline-first personal and family health journal, prioritizing reliable medical document ingestion, comparable laboratory results, and future consent-based DoctorData exchange. No autonomous diagnosis or medication changes.

## Delivery packages and gates
P0 — Build and preservation: resolve debug and release CI, run unit tests explicitly, audit backup/import/export and Room migration paths from supported versions. Preserve legacy records; test restore and migration before removing destructive fallback. Release signing must retain existing key.
P1 — Medical semantics: versioned analyte dictionary, UCUM units, specimen/method and LOINC mappings; exact decimal parsing with explicit locale, comparators and qualitative values; deterministic conversions, reference bounds and provenance. Candidate rules remain unavailable to clinical persistence until independent source verification and clinical review. Unknown or ambiguous data requires review.
P2 — Document ingestion: local text PDF first; scanned PDF/camera OCR next; optional external AI with explicit consent. Bounded file sizes/pages, content validation, cancellation, encrypted document storage, page evidence, extraction drafts, duplicate detection and review UI. Treat document text as untrusted data, not agent instructions. Never infer missing results.
P3 — Persistence and comparison: additive Room migration, verified observation records, original and normalized values, versioned rules, laboratory-specific reference intervals, longitudinal charts only for compatible analyte/specimen/method. No inferred reference ranges. Transactional save and profile isolation.
P4 — Health records: conditions, allergies, procedures, medication history, vaccines, imaging, visits, family history, child and women's health; attachments and provenance.
P5 — DoctorData: FHIR R4 Patient, Observation, DiagnosticReport, DocumentReference, Condition, AllergyIntolerance, MedicationStatement, Consent and Provenance. Validate export, identity matching, selective consent, encrypted offline package, idempotent import and conflict review. Later authenticated API; no shared database.
P6 — Automation: Health Connect and supported BLE devices with permissions; WorkManager for deferrable tasks, reminders and reports, bounded agent with explicit approval for external sharing. No guarantee of continuous background monitoring. No autonomous treatment changes.
P7 — Release: synthetic/de-identified fixtures, migration and backup recovery, clinical review, privacy/security assessment, accessibility and Arabic/English UX, signed build and rollback rehearsal.

## Cross-cutting acceptance
- Never commit real patient records or secrets to public repository; review existing fixtures for exposure.
- Every package has implementation, tests, documentation and a reviewed PR; no automatic merge.
- Separate raw evidence, unverified drafts and verified observations. Preserve original text, units, comparator, reference range, page, source, timestamps, profile and conversion version.
- Conversion tests include independent expected values, reverse conversions, unknown units, precision limits, locale ambiguity and boundaries. No rounding before display; document rounding policy.
- OCR tests include multi-page tables, Arabic/English, missing units, conflicting patient identity and low confidence.
- Local-first and replaceable providers; no external processing by default.
- Clinical and privacy review before production; no medical certification claim.

## Current baseline
Room v8 baseline; destructive fallback and legacy Float values need migration audit. PR 10 merged initial draft model. PR 12 release signing check passed but debug failed at latest inspection. PR 13 candidate conversion engine is draft; build checks failed and tests not independently confirmed. Do not claim completion from file creation alone.
