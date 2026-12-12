# D33 native acceptance checkpoint — December 12, 2026

Status: ORIGINAL REGRESSION PASS / NATIVE CORE PASS / REMAINING NATIVE ACCEPTANCE OPEN. This checklist does not add a product phase or a new feature. It closes the original D33 milestone 11 and carries device-wide items to the existing Phase 4/5 acceptance gates.

## Exact candidate and current evidence
- Application source signed at 7619dde057f5626efa1575574797349112db0213; app SHA-256 a6fc7124cb324b22525ec2abd20506e3719efd0d35c4b33f884f276b53b08f6c. Lab package com.framebynavin.app.lab, version code 337.
- Run 48934846016: app Kotlin, 144/144 JVM tests over 25 suites. Run 48937746858: Android Kotlin, lint, signed pair, 12/13 offline shards, all 35 dedicated D33 instrumentation methods passed. Original pair artifact 16603289247. Handoffs 8/10, two fixture launch failures before assertions.
- Recovery 48944502981: source and exact prior APK-pair verification passed; corrected test Kotlin compiling at checkpoint. Do not mark its assertions passed without actual job logs.
- D33 policy tests cover actual template mapping, suggestions and deduplication, task-only patch, material pointer integrity and stage work. Dedicated Android tests are data/session/journal tests, not full native D33 route journeys.

## Remaining acceptance (original scope, evidence required)
| ID | Scenario | Expected evidence | Gate |
|---|---|---|---|
| N01 | Open Preparation Desk from actual hub with synthetic film, gaming, written and closed project fixtures | Correct actual workflow/stage cards, no synthetic stages or journal writes on viewing; closed routes have no writable actions | D33 native |
| N02 | Open Tasks, select suggestions, change status/order, Save & Return; repeat discard and no-op | Exact checklist patch, no unrelated fields or workflow change; revision unchanged on no-op; correct return tab | D33 native |
| N03 | Open exact preparation focus stage, edit tasks/notes, save/return and cancel | Canonical owner only; no stage advance; related/closed/historical cards read-only | D33 native |
| N04 | Activity recreation on Overview, Tasks, Materials and dirty Plan/Stage | Correct route, saved section, exact owner and recovered bytes; no silent loss | D33 native |
| N05 | Independent dirty draft conflict and explicit hold/review/export | User-visible explanation; originals retained, no silent rebase; cancellation/failure leaves evidence | D33 native |
| N06 | Materials search, ambiguous/missing pointers, safe and unsafe opening | Correct labels, no inferred access or unsafe intent; actual persisted URI access separately verified on device | D33 native |
| N07 | Account reset/delete and restore, interrupted export/replay | Scoped cleanup, retained unrelated data and documented recovery boundaries; no actual owner data used | Existing data safety gate |
| N08 | Phone/tablet, font scaling, TalkBack, theme, insets and keyboard | Actual native screenshot comparison with approved design, usable controls, no clipping | Phase 4/5 |

## Source anchors and specific review risks
D33PreparationDesk.kt: d33-preparation-desk, d33-edit-tasks, d33-edit-stage-<stageId>, d33-material-search. ContentWorkspaceActivity owns PREPARATION mode and task/stage origins. It saves task/stage origin and restores mode; selected reader tab/query is Compose rememberSaveable state, not an explicit Activity bundle field, and section changes reset scroll. Verify configuration recreation through asynchronous load and return; do not assume selection/scroll retention from source alone. Existing test logs do not prove these journeys. Cross-file and cross-process coordination limits, other canonical writers, account reset and physical storage permissions remain risks.

## Decision
Do not promote stable or claim D33 complete yet. Finish the two-test recovery on the exact signed app, then use the existing native acceptance scope; prefer test-only probes on the same binary if no production defect is confirmed. If a product defect is reproduced, fix only its owner and rerun affected tests. No new feature, cloud service, payment, deadline or production change.

## Dec 12 IST — Native core pass; remaining recreation evidence active
Run 48952395713 fully passed; job 150570211073 explicitly passed preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow, actualPreparationTaskSaveReturnsAndChangesOnlyChecklist, closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation on original app SHA a6fc7124cb324b22525ec2abd20506e3719efd0d35c4b33f884f276b53b08f6c, corrected test SHA 07cdef76092fecbd3c4d74bb00db22cbca60db4f8267da30cc6dbde55869145e; runtime artifact 16608836940. Original 13 groups reconciled; 144 JVM and 38 dedicated D33 Android methods now passed (35 earlier plus 3 actual native). N01/N02/N03 core film/closed navigation and owner-scoped saves passed; closed mode recreation passed, not selected tab restoration. N04/N06 further three native probes staged in 4699f2ae26ff5dd4f876c11fa71db3cde3474f33: dirty Task and Stage journal recovery across Activity recreation and exact single save, Materials search/unsafe link filtering and section/query continuity across recreation. Selector b867f1336bb6b6805e45b4baaffac202914736d6, CI 567eb5ef45fa7989fb4f19810f4d776bc4d953c2, run 48956056430 in progress; only these three methods, same app bytes. D33 inventory 70 methods (29 JVM additions + 41 Android; 67 passed, 3 unexecuted). N01 variant breadth, N02/N03 discard/no-op and N05 native conflict/export remain incomplete; underlying policy/journal evidence is not complete native proof. N07/N08 remain existing release/stabilization gates. No production source, stable, backend or paid changes. Milestone 11 still active, no new scope.
