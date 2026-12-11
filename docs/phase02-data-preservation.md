# Phase 02 — Data preservation gate
Status: open; no migration or persistence behavior changed.
Baseline: Room v8, legacy Float lab values, destructive fallback previously identified. Reinspect current source before changes.
1. Inventory all entities, DAO queries, migration edges, supported installed versions and backup formats. Verify whether 1→2 is required.
2. Capture synthetic databases for each supported version; verify row counts, primary keys, profile ownership, timestamps, attachments and original values after migration to v8 and future versions.
3. Test export/import round trips, malformed and oversized inputs, duplicate IDs, missing attachments, transaction rollback, and cross-profile isolation.
4. Enable schema export and versioned schema snapshots after checking Room tooling. Add migration tests; do not remove destructive fallback until supported upgrade paths and recovery are verified. Prevent destructive production upgrades in the eventual release gate.
5. Preserve original Float values without claiming lost precision can be recovered. Future decimal model is additive.
6. Test backup recovery and upgrade with existing signing certificate. Generated CI debug key is ephemeral and cannot upgrade an APK signed with another debug key; use an existing matching debug key when required. Never change release key.
7. Review public repository for sensitive fixtures without reproducing their contents.
Acceptance: actual CI debug/release and unit test results, migration and recovery evidence, owner review. No production data or cloud changes.
