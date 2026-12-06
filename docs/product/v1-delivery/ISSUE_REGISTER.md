# V1 issue and risk register
Severity: P0 data loss/security/unusable; P1 major workflow; P2 moderate UX; P3 cosmetic. Priorities below are provisional pending runtime reproduction, not all confirmed bugs.
| ID | Severity | Finding | Evidence/status |
|---|---|---|---|
| B01 | P1 | Data & Privacy status-bar overlap on scroll | observed owner screenshots; fix only if retained release route |
| B02 | P2 | Content behind bottom nav | observed; inspect scroll clearance |
| B03 | P1 | Combined restore unavailable copy alongside restore choice | observed disclosure inconsistency; preserve gates |
| B04 | P2 | Passphrase removal displayed despite no ready passphrase | observed appearance; actual enabled state unverified |
| B05 | P3 | Removed 1 projects grammar | observed |
| B06 | P1 | Automatic new-user app tour absent | historical owner report; reproduce fresh install |
| B07 | P1 | Reminder delivery across lockscreen, idle, reboot and permissions | historical reliability issues; current smoke normal, full matrix unverified |
| B08 | P2 | Workspace tool cohesion and discoverability | source-based UX hypothesis; test complete journey |
| B09 | P2 | Small 8–11sp labels and dense layouts | source-based risk; measure text scaling and contrast |
| B10 | P1 | Public account deletion unavailable if account creation offered | verified closed feature; public local-only configuration or complete compliance required |
| B11 | P1 | Production flavor points to original backend, Lab to separate backend | source; public flavor selection and no unintended calls required |
| B12 | P1 | Play eligibility/test track unknown | external dependency |
| B13 | P1 | Local restore activation/coverage not complete | staged G3 hold; no false backup safety claims |
| B14 | P2 | Overlapping Today/Brief/Weekly/Quick Actions; Calendar secondary | source hypothesis, compare runtime task times |
| B15 | P1 | Full Creator workflow, accessibility, startup/performance evidence missing | baseline blocker, not proof of failure |
| B16 | P1 | Potential concurrent Dot work | activity unknown; reconcile before source edits |
No known P0 proven from current smoke evidence; this does NOT certify absence. G3 live tests and record-level sync remain deferred, not fixed. Reclassify after measured reproduction.


## Dec 6 founder feedback
- B06: Opening Act optional tour delivered; founder reports accepted APK, signed emulator first-run/tour/replay evidence in OPENING_ACT_V2_QA_CHECKPOINT.md. Full native/physical coverage still open.
- B17 (P3, provisional): Companion selection screen and companion visual quality — founder complaint; defer explicitly to Phase 4 final polish, not a blocker for Creator core. Preserve existing identity/behavior and obtain approval before revising artwork.
- B16: Original staging ancestry reconciled with exact app and final QA runner; verify no concurrent edits before each new change.

## Dec 6 · D30–D32 compiler recovery
- App Debug Kotlin heap blocker recovered on standard CI with a separate 8 GiB Kotlin daemon, 2 GiB for Gradle and clean dependency resolution. The previous fetch failure did not recur; its cause is not proven. This does not close B15 or certify signed/runtime/physical data-safety. See [native QA ledger](D30_D32_NATIVE_QA_LEDGER.md).

- Signed Android test compile failed at five obsolete fixture callsites (Home and four Script/Publish/Recovery suites). Test fixtures updated; Android compile and display/navigation behavior not yet certified. Preserved 109 passing JVM results; no new app, backend or stable edits.

- Entry matrix 146166431694 stalled only in the widget/reminder ActivityScenario test's cleanup; real warm/cold Android-intent check on same APK is underway. Independent same-base editor journals can potentially overwrite active data; test launched before repair. Keep safety acceptance open pending exact evidence.

- Confirmed (P1 data safety on overlapping unsaved script editors): second independent same-base writer could overwrite first editor's draft. Reproduced on original signed app using synthetic data; source fix stages claimed journal and recovery preservation. [Exact fixed-byte evidence pending](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47686895212). No observed production or owner record change.

- Script conflict fix verified on exact signed APK: both independent-writer and delayed-after-clear Android methods passed, including exact recovery of the contender. Real Activity recreation/save and stale-canonical-save containment also passed. Remain explicit about physical/power-loss/OEM/process boundaries and no live backend coverage.
