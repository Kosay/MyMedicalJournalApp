# V4.0 Function and class registry
Status: initial, not generated API; implement only under task approval. E = observed existing symbol (not necessarily safe or complete), P = proposed canonical contract, no claim of implementation. Reuse existing functions by adapter where semantics match; audit call sites/signatures before changing. IDs immutable; one logical function per ID, platform naming conventional (C# PascalCase Async, Kotlin camelCase suspend, TS camelCase Promise). Update this registry and tests in same PR; do not introduce synonyms for an existing operation. See [reconciliation](RECONCILIATION.md) for evidence and [tasks](INITIAL_TASKS.md).

## Existing anchor functions
| ID | Symbol and location | Inputs → output | Preservation/adaptation |
|---|---|---|---|
| E-D01 | FirestoreService.GetStaffProfileAsync, windows-app/.../Services/FirestoreService.cs | string idToken, string uid → Task<StaffProfile?> | provider adapter, no UI dependency on Firestore |
| E-D02 | FirestoreService.GetPatientsForClinicsAsync | string idToken, IEnumerable<string> clinicIds → Task<List<Patient>> | roster adapter; authorized server membership |
| E-D03 | FirestoreService.GetVisitsAsync / GetDiagnosesAsync / GetLabsAsync | token, patientId → Task<List<Visit/Diagnosis/LabResult>> | preserve typed clinical views, add local readers |
| E-D04 | FirestoreService.GetRecentVisitsAsync | token, limit int=50 → Task<List<VisitWithPatient>> | offline dashboard equivalent |
| E-D05 | src/lib/data-transformers.ts parseBPData, parseLipidData | VitalSource[] → BPPoint[] / LipidPoint[] | reuse chart transformations, no value changes |
| E-D06 | src/components/patient/import-journal-dialog.tsx parseCSV / mapRow / journalSignature / labSignature | text:string → string[][]; headers,values:string[] → ParsedRow|null; category,date,clinicalData → string; testName,date,value → string | adapt draft import; signature currently misses lab unit/time; no silent dedupe |
| E-D07 | src/app/api/patient/request-access/route.ts POST | NextRequest → HTTP response | legacy access security remediation candidate, replace only via reviewed cutover |
| E-D08 | src/ai/flows documented summarizePatientHistory, generateDifferentialDiagnosis, checkDrugInteractions | typed clinical history/request/medication list → structured results | retain intent; gateway/authorization/review, examine exact schemas before implementation |
| E-P01 | AppDatabase.getDatabase(context,scope) in app/src/main/java/com/example/data/AppDatabase.kt | Context, CoroutineScope → AppDatabase | upgrade and recovery; Room v8 |
| E-P02 | HealthDao.getAllLabResults / insertLabResult / deleteLabResult in data/Dao.kt | none → Flow<List<LabResultRecord>>; record → Unit | preserve Float original, additive decimal fields |
| E-P03 | HealthDao getAll*/insert*/delete*, updateAppointment | typed records → Flow/List or suspend Unit | characterization for all 16 entity types; enforce profile scope at repository boundary |
| E-P04 | HealthViewModel.setActiveProfile | FamilyMemberProfile? → Unit | main profile 0; map stable UUID |
| E-P05 | HealthViewModel.addLabResult | testName:String,value:Float,unit:String,referenceRange:String,timestamp:Long → Unit | preserve raw; delegate to reviewed future draft/save |
| E-P06 | HealthViewModel.exportFullZip / importZipBackup | Context, Int?; Context,Uri,(Boolean,String)->Unit → Unit | preserve ZIP and attachment manifest; validate staged import |
| E-P07 | HealthViewModel.exportData / generateDoctorJSON | Context,String → Unit; Int? → String | compatible existing formats; selected scope and source |
| E-P08 | HealthViewModel.importLocalBackup / writeLocalBackupToUri | Context,Uri,callback → Unit | no destructive restore without transactional validation |
| E-P09 | HealthViewModel.syncToGoogleDrive / restoreFromGoogleDrive | Context → Unit | preserve backup capability and review token storage/consent; not clinic sync |
| E-P10 | HealthViewModel.updateAppointment / deleteAppointment / toggleAppointmentComplete | AppointmentRecord → Unit | personal appointments only; never accept clinic appointment IDs |
| E-P11 | HealthViewModel.callChatCompletionsAPI (private suspend) | provider,apiKey,model,prompt:String → String | legacy BYOK transition to KMH assistant; do not silently upload |

## Proposed canonical types
`Uuid, DecimalString, Instant, LocalDate, CurrencyCode, Revision, ActorContext, Result<T, DomainError>`; ActorContext derived from authenticated session and local enrollment, not claimed client role. DomainError {code, retryable, safeMessage, conflictId?}. Result success never means pending; use explicit Pending status. Inputs carry schema version and bounds; outputs are typed DTOs without provider SDK types. Cross-platform fixtures test exact encodings. Methods below are semantic signatures; names/locations resolved in Phase 01 ADR, not a mandate to duplicate existing methods.

| ID / module owner | Class.method (input types) → result | Critical contract and test |
|---|---|---|
| HC-F001 shared identity | IdentityService.resolveIdentity(VerifiedIdentity) → Result<AccountId> | existing issuer/subject mapping; never merge by email alone; collision test |
| HC-F002 server/hub auth | AuthorizationService.authorize(ActorContext, Action, ResourceRef) → Result<Decision> | deny default; membership/clinical role/scope/revocation; negative matrix |
| HC-F003 doctor admin | PractitionerService.verify(PractitionerId, CredentialReview) → Result<Verification> | authorized reviewer, evidence expiry and audit |
| HC-F004 shared link | ConsentService.issueInvitation(ActorContext, SubjectId, Scope[]) → Result<Invitation> | hashed single-use short TTL; no PII in code |
| HC-F005 shared link | ConsentService.redeemInvitation(ActorContext, Code, ConsentConfirmation) → Result<Link> | verified identities, explicit grant, transaction/replay test |
| HC-F006 shared link | ConsentService.revoke(ActorContext, ConsentId, Revision) → Result<Revocation> | ongoing access denied after revocation; preserve lawful record |
| HC-F007 clinical | PatientRepository.listAuthorized(ActorContext, ClinicId, PageCursor?) → Result<Page<PatientSummary>> | local and remote adapters; no cross-clinic leakage |
| HC-F008 clinical | EncounterService.saveDraft(ActorContext, EncounterDraft, Revision?) → Result<Encounter> | atomic local save+outbox, specialty unknown fields |
| HC-F009 clinical | EncounterService.finalize(ActorContext, EncounterId, Revision) → Result<EncounterRevision> | authorized clinician and immutable clinical revision |
| HC-F010 clinical | EncounterService.amend(ActorContext, EncounterId, Revision, Amendment) → Result<EncounterRevision> | explicit reason, stale revision conflict, original retained |
| HC-F011 patient | JournalService.save(ActorContext, ProfileId, JournalDraft) → Result<JournalRecord> | guest owner/profile boundary, preserve raw data |
| HC-F012 shared import | ImportService.prepare(SourceStream, ImportFormat, ProfileId) → Result<ImportDraft> | bounded parsing, no write, candidate duplicates + provenance |
| HC-F013 shared import | ImportService.commit(ActorContext, ReviewedImport, MutationId) → Result<ImportReceipt> | transactional, reviewed identity/unit, distinct identical readings not discarded |
| HC-F014 shared export | ExportService.export(ActorContext, ProfileId, ExportSelection, Format) → Result<ExportArtifact> | compatible JSON/CSV/TXT/PDF/ZIP/FHIR as supported; no auto share |
| HC-F015 shared documents | PdfTextService.extract(SourceStream, Limits) → Result<PageTextReport> | embedded text only; scanned status; no OCR/vision/upload |
| HC-F016 knowledge | LabResultParser.parse(PlainText, Locale, CatalogVersion) → Result<LabDraft[]> | raw text, unknown/qualitative/inequality and manual review |
| HC-F017 knowledge | UnitConversionService.convert(AnalyteRef, DecimalString, UnitCode, UnitCode, Context, RuleVersion) → Result<Conversion> | verified rule only, exact decimal, preserve original/source; unsupported typed error |
| HC-F018 knowledge | KnowledgeLibrary.search(SearchQuery, Locale, CatalogVersion) → Result<Page<ReferenceEntry>> | licensed signed package with provenance |
| HC-F019 knowledge | KnowledgeLibrary.install(SignedManifest, PackageStream) → Result<Version> | signature/hash/version/rollback; fail closed |
| HC-F020 sync | LocalMutationStore.enqueue(Transaction, MutationEnvelope) → Result<MutationId> | same transaction as local clinical draft |
| HC-F021 sync | SyncService.push(ActorContext, MutationEnvelope[]) → Result<Ack[]> | idempotency, revision, authority, consent; mismatch rejected |
| HC-F022 sync | SyncService.pull(ActorContext, ScopedCursor?, Limit) → Result<ChangePage> | token partitions, tombstone, transactional apply |
| HC-F023 sync | ConflictService.resolve(ActorContext, ConflictId, ReviewedResolution, Revision) → Result<MutationReceipt> | audited, no silent overwrite |
| HC-F024 backups | BackupService.create(BackupScope, Destination) → Result<BackupManifest> | encrypted, hashes, protected keys |
| HC-F025 backups | BackupService.restore(BackupStream, ReviewedRestore) → Result<RestoreReceipt> | staged validation, rollback, no profile overwrite |
| HC-F026 staff booking | AppointmentService.create(ActorContext, AppointmentDraft, MutationId) → Result<Appointment> | staff-only; overlap/tentative; patient denied |
| HC-F027 staff booking | AppointmentService.transition(ActorContext, AppointmentId, State, Revision) → Result<AppointmentEvent> | approved lifecycle; check-in/cancel/reschedule audited |
| HC-F028 patient booking | AppointmentQuery.listReleased(ActorContext, SubjectId, Cursor?) → Result<Page<AppointmentView>> | only own released appointments, read-only |
| HC-F029 calendar | CalendarAdapter.publish(ActorContext, AppointmentEvent, ConnectionId) → Result<ExternalEventRef> | opaque IDs, minimal metadata, idempotent, no external authority |
| HC-F030 finance | InvoiceService.issue(ActorContext, InvoiceDraft, MutationId) → Result<Invoice> | exact amounts, atomic ledger post if issued |
| HC-F031 finance | PaymentService.allocate(ActorContext, PaymentDraft, Allocation[], MutationId) → Result<Receipt> | partial/multiple, over-allocation disallowed, balanced journal |
| HC-F032 finance | LedgerService.post(ActorContext, JournalDraft, MutationId) → Result<JournalEntry> | balanced, open period, immutable, one source event |
| HC-F033 finance | LedgerService.reverse(ActorContext, JournalId, Reason, MutationId) → Result<JournalEntry> | compensating journal; no editing/deletion |
| HC-F034 finance | LedgerQuery.report(ActorContext, ClinicId, ReportFilter) → Result<FinancialReport> | trial balance, income, cash, AR/AP; accountant no clinical notes |
| HC-F035 inventory | StockService.move(ActorContext, StockMovementDraft, MutationId) → Result<StockMovement> | lot/qty, prevent negatives, atomic ledger integration |
| HC-F036 inventory | StockService.reconcileCount(ActorContext, CountDraft, Revision) → Result<StockAdjustment> | reviewed deltas, authority epoch, audited |
| HC-F037 licensing | EntitlementService.redeem(ActorContext, PrepaidCode, DeviceId) → Result<SignedEntitlement> | single-use hashed code; no raw log |
| HC-F038 licensing | EntitlementVerifier.verify(SignedEntitlement, DeviceContext, ClockEvidence) → Result<EntitlementStatus> | signed/offline, bounded clock rollback and grace policy; preserve record/export |
| HC-F039 AI | AiGateway.request(ActorContext, AiTask, ApprovedContext, ConsentRef, MutationId) → Result<AiResponse> | subscribed, scoped minimum data, cost/rate, no implicit actions; safety and citations |
| HC-F040 shared transport | ClinicHub.pair(ActorContext, PairingProof, DevicePublicKey) → Result<DeviceEnrollment> | mutual authentication, no discovery disclosure, revoked device denied |
| HC-F041 migration | MigrationService.plan(SourceManifest, MappingVersion) → Result<MigrationReport> | read-only synthetic dry-run, no live access |
| HC-F042 migration | MigrationService.reconcile(SourceManifest, TargetManifest) → Result<ParityReport> | counts, field/attachment hashes, relationships, exceptions, no production writes |

### UI-to-function mapping
Patient log HC-F011, labs HC-F015–017, imports/export HC-F012–014, backup HC-F024–025, linked doctor HC-F004–006, doctor appointment view HC-F028, reference HC-F018, AI HC-F039. Doctor roster HC-F007, visits HC-F008–010, internal booking HC-F026–027, Calendar HC-F029, billing/finance HC-F030–034, inventory HC-F035–036, reference HC-F018–019, license HC-F037–038, sync HC-F020–023 and hub HC-F040. Implementations must map actual UI callers and unit/integration cases before feature completion.
