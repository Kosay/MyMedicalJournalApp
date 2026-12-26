# V4.0 Implementation roadmap and gates
Status 2026-12-27: documentation review only. No source implementation or runtime tests executed by this package. Phases are dependency gates, not fixed dates. Native C# and native doctor Android foundations begin immediately after scoped owner approval of preservation and foundation tasks, not after completing cloud migration. Parallel work only on isolated modules with agreed contracts; production cutovers separately approved.

| Phase | Scope/owners | Exit evidence |
|---|---|---|
| 00 | Both: freeze legacy feature matrix, dependency and security audit, PR reconciliation, safety/backup gates | pinned main refs, review of candidate PRs, synthetic baseline tests, confirmed no deployment paths; owner signs exceptions |
| 01 | Both: contract specifications, ADRs, API/data dictionary, UI/function registry, synthetic fixtures | common versioned schemas/IDs, decimal and role invariants, test matrix, cross-platform contract tests |
| 02 | Doctor: extend existing WPF + new Kotlin/Room native client; patient: preservation and refactor seams | offline CRUD with synthetic fixtures, rollback, Arabic/English, no overwrite of Capacitor or existing WPF; patient upgrade/restore evidence |
| 03 | Both: portable PG + Supabase Auth staging, legacy Firestore bridge | synthetic migration identity/attachment parity, tenant/consent RLS tests; production cutover plan only |
| 04 | Clinical + patient journal, terminology/conversion, PDF text, legacy import/export | feature parity per specialty/entity; independent conversion review and scanned notice; no OCR |
| 05 | Local outbox, cloud sync, clinic Wi-Fi hub; later direct peer feasibility | loss/replay/revocation/clock/partition/epoch/conflict tests across devices; no silent overwrite |
| 06 | Staff-only booking and optional Google Calendar | overlap, staff permissions, patient denial at direct API/DB, released appointment read, offline tentative states |
| 07 | Double-entry accounting/expenses | independent accountant review, balanced journal, payment/refund, period close, multi-currency/replay and reports |
| 08 | Clinic inventory | batch/expiry, transfers, counts, stock+ledger atomicity and negative balances; reconciliation |
| 09 | Patient free linked sync, consent, received results and sharing | guest unaffected, family/guardian verification, revoke, FHIR/legacy export round trip, no paywall basic sync |
| 10 | Offline verified medical reference library | source/rights and clinician review, signed update/rollback, offline search/locale |
| 11 | Annual offline doctor licensing + prepaid KMH subscriptions | signed offline verifier, redemption replay, renewal/recovery, no data lockout; payment/legal review |
| 12 | KMH managed AI gateway | entitlement/budget, clinical safety review, no automated decisions, fail-safe and provider portability, no direct keys |
| 13 | Pilot, security/privacy and operational readiness | synthetic then specifically approved pilot, documented risk remediation, restore drills, clinical and finance validation |
| 14 | Release | signed build/distribution, provider/legal approvals, production migration rehearsal, separate explicit approval for merge/migrate/deploy/rollout |
| 15–16 (future) | Laboratory and pharmacy interoperability | fresh scope/authorization; no work in initial package |

## Cross-phase checkpoints
A: feature inventory + baseline builds; B: storage upgrade/recovery; C: identity and role/consent gates; D: offline and concurrent workflow; E: money, stock and booking integrity; F: clinical/reference safety and licensing; G: controlled release. A failed gate blocks dependent changes, not preservation work. Owner can approve temporary exceptions only in a recorded ADR with remediation and expiry; no safety bypass. No estimates treated as commitment; prior high-level estimates 2–3 months internal prototype, 4–6 core MVP, 7–9 integrated candidate, 9–12+ validation depend on staffing and testing; re-estimate after Phase 00.

## Existing candidate work
Doctor PR #63 is a separate security/architecture branch, not main; review and reuse its tested remediation candidates in small approved packages (not wholesale merge). Preserve P1 ordering: CI gates, legacy endpoint freeze, approved inventory, tenant authorization, storage, verification. Inventory production run is not authorized by this plan. PR #61 Ads Insights not approved ecosystem scope; keep untouched. Patient PR #13 is draft conversion/parser engine; evaluate duplicate rules and PDF interface, independent expected values, no OCR; do not claim merged or clinical release-ready. Earlier v3 phases are carried into V4 gates 00/04/09/10; not reset or deleted.

## Agent handoff
At start of each package: read both repos’ pinned docs, current branch, open PRs, existing call sites and tests; log current SHA, task ID and status. At finish: evidence of actual commands/exit codes, changed paths, feature parity, data migration/recovery, security/privacy, unresolved decisions and next task. Commit no PHI/secrets. No automatic merge or deployments including previews. No production database/access/credentials changes. Branch push only after checking automation and using an approved no-deployment configuration. Keep shared docs synchronized by paired review.
