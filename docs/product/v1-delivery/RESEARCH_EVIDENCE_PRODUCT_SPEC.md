# D31 — Research & Evidence product discovery · 2026-12-06

Status: source audit and product proposal; no app implementation or executed tests. Baseline 25b99d7da43d27c6d81b2de575288e111f2ef894. Working Studio B and D30 adaptive brief direction approved; new research experience requires founder review. Existing V1 scope, offline operation and release gates unchanged.

## Existing architecture (verified source)
- CreatorContentWorkspace.kt: one project reference library (ID, label, URL), one asset library (ID, label, location, kind, notes), stage records, canonical Script Studio, output scripts, edit versions and learning records.
- V19ContentWorkspaceAlpha3Ui.kt Sources tab: add blank reference, inline label/URL edit, safe external open when valid, immediate removal from draft, empty message, shared Plan save/draft flow. Assets tab uses device picker and stores reference, not file bytes.
- CreatorWorkspaceLinkRules.kt: HTTP(S) with host and no user info, content URI for assets; raw file paths and unsupported schemes excluded from external open. Link validity is not evidence verification.
- CreatorStageWork.kt: evidence ID, claim, timecode, notes, optional single reference/asset/script beat pointers. Stage ownership keyed by actual template ID + stage ID. Decisions and stage notes/checklists separate. Stage writes reject archived/completed/skipped tasks, ambiguous record IDs and unknown new links; preserve previous missing links rather than erase historical evidence. Review receipt is not completion or factual verification.
- CW3StageDesk.kt: shared stage UI with stage-dependent labels/prompts/tasks; evidence/observation add/edit/reorder/remove, optional source/asset/beat links, timecode/version, shared material selection. Notes field exists on evidence model, but the inspected add/edit action only exposes claim/timecode/link selections; existing notes preserved by copy. Research/evidence/test/verification/reference IDs largely share a generic evidence prompt. Not all stages should be classified as research.
- CW51CreativeBoard.kt: derived read-only cards from shared sources/assets, current-template evidence, beats, outputs and versions. Filter categories; missing links visible; explicitly not independently verified. Cards route to owning tool, not a second editable record. No general search or reverse source-to-evidence view in inspected UI.
- Existing saving, revision/generation gating, backup and deletion must be preserved. Direct saved Brief reader added in D30; broader Plan read-only handling remains open. Native compile/device checks still pending.

## Problem and hypothesis
A source is a place or material from which information or inspiration is obtained; an observation records what the creator actually noticed, learned or tested; a decision is how they will use it. A reference may be useful without supporting a factual claim. The product should make those distinctions intuitive without imposing an academic citation workflow. The value is the path from captured material to creative use, not the quantity of collected links.

## Findings
R1: Links and observations are split across Sources, Assets, Stage Desk and Creative Board; currently users need to know which tool owns what. R2: Source cards are always editable, blank rows and URL fields compete with browsing; source removal has no linked-use warning in inspected branch. Preserve existing IDs and show impact before removing; never cascade evidence deletion. R3: Research-stage guidance groups film evidence, benchmarks, facts and creative references together; use explicit project intent plus actual stage context to adapt language, not duplicate data or require proof for art. R4: Current evidence records allow one source and one asset; do not claim multiple supporting citations or fact-checking capability. R5: Script links exist but reverse discovery is limited. Derived usage counts and links can be calculated from existing IDs, not stored as progress or copied data. R6: Stage evidence UI lacks a separate notes input despite model support; evaluate exposing it without changing persistence. R7: Board is a project-wide browsing surface, not a replacement for research or stage writers. Avoid building a second parallel library. R8: Archived read access, external link errors, empty/invalid input, restoration of unavailable device files, stage draft handoff and existing orphan records need explicit review. These are source findings, not measured user frustration or reproduced runtime bugs.

## Proposed V1 direction — Research Desk
A project-level research landing inside existing Plan/Sources, with read-first source cards, optional search/filter and focused add/edit; linked assets remain in their owning Assets view, stage observations remain stage-owned. Distinguish shared library from stage-specific working notes; a read-only project-wide evidence index can route to the exact owning stage (with explicit save/discard when switching from dirty editor). Derived source usage shows linked evidence and stages; show unlinked/linked/unavailable only when grounded. Open original link via existing validation; invalid URLs remain visible with correction, not silently erased. Source removal confirms actual impact and retains historical missing pointers. No automatic stage advancement, no mandatory source/timecode, no artificial research-completion percentages. A useful quick observation can be saved without URL or asset via actual stage desk. Whether a direct capture from library is needed, and how dirty cross-editor navigation works, must be validated before native implementation. Existing canonical records are sufficient for this initial proposal; richer typed provenance/verification requires a separate approval and backup/schema review.

## Adaptive coverage (illustrative, not new workflow templates)
| Creator mode | Primary research material | Useful observation / action |
|---|---|---|
| Film & entertainment | Scene reference, interview, craft article | Timecode and interpretation, connect to thesis/script beat |
| Gaming | Gameplay clip, patch notes, guide | Session observation, test mechanic or select moment |
| Education | Textbook, example, demonstration | Explain concept, distinguish reference from teaching example |
| Tech | Product docs, benchmark result, test notes | Conditions and comparison observation; separate specs from measured result |
| Lifestyle | Personal notes, inspiration, reference | Story moments, privacy constraints, creative direction |
| Business & career | Report, case material, firsthand experience | Evidence behind a decision, limits and disclosure |
| Music & audio | Track reference, recording, instrument note | Mood, arrangement or listening observation; no forced claim verification |
| Art & design | Image reference, material sample | Composition, palette, technique or inspiration |
| News & commentary | Primary statement, report, interview | Attribute claim, note uncertainty or conflict; no automatic verification |
| Food | Recipe reference, ingredient note, trial | Test result, substitutions, technique and safety limits |
| Travel & outdoors | Location reference, itinerary, firsthand note | Access, practical constraints and dated observations |
| Health & fitness | Guidance, exercise demonstration, personal trial | Audience limitations, evidence context and safety; no medical certification |
| Other/hybrid | Creator-selected materials | Neutral observations and flexible use |

## Product boundary and decisions for founder
1. Preserve one library plus stage-owned evidence; Research Desk is a navigation/presentation layer, not a new database.
2. Provide optional depth: collect link first, then add a useful observation and connect it when needed; no compulsory forms or forced verification.
3. Research guidance follows explicit intent and real stage IDs; general/legacy projects remain neutral. Music/art inspiration is equally valid as evidence-oriented research.
4. V1 keeps manual collection, existing attachments and user-authored notes. No AI search/summarization, crawling, automatic fact-checking, offline media import, citations export, multi-source claim graph, global reusable library or new cloud services unless separately approved.
5. New UI must not silently replace current stage, duplicate source IDs or lose historical links. Deletion requires impact review, but no new automatic cascade.

## Next acceptance checkpoint
Validate source and stage save/revision ownership, external URL behavior, source removal and missing links, evidence notes round-trip, stable script beat links, archived read-only and navigation from dirty Plan/Stage drafts. Review actual workflow templates to choose representative film analysis, tech benchmark, education, original art/music, news and general legacy scenarios. Then prepare an integrated interactive prototype showing list/read/add/edit/remove-impact, observation, optional link, and cross-tool navigation. Prototype simulated, no APK/build until authorized. Native stage review and implementation only after founder approval. No schedule expansion.

## D31 continuation — Functional architecture and navigation contract
Source reviewed at 47252a79b477fa31d38baa8a035cdbd401c99a00: ContentWorkspaceActivity, TaskStore.saveStageWork, CreatorStageWorkPolicy, CreatorStageDraftStore, CreatorContentStabilization, CW3StageDesk, CreatorWorkflowV2. Founder agreed to continue the proposed Research Desk direction; detailed interaction design remains for approval.

### Canonical ownership and write boundaries
Sources and assets are project-level Plan records. Observations and decisions are owned by actual (project, workflow template ID, stage ID) records. Script beats remain Script Studio records. Research Desk/Creative Board are derived views and navigation; no new persisted research collection, duplicate observation or invented stage. Stage writes require current generation and expected workspace revision, validate existing stage/links and increment workspace revision without stage advance. Plan saves reattach canonical stage work, script, output histories and learning records. Stage draft recovery is restricted to exact project/template/stage/revision/restore generation; no automatic merge. Opening material via a read-only view need not create a draft. Current stage tool switch has Save & Open / Discard & Open / Keep Editing logic; Plan currently has no general cross-tool dirty navigation contract and saveProject routes only to Script or Hub. Prototype must demonstrate an explicit shared navigation decision; native extension requires review, not assume existing callbacks already cover it.

### Additional source risks
- normalizeWorkspace filters references with blank URL and distinctBy ID. New URL-only source input must be validated before commit; a labelled non-web item is not a saved source under existing semantics. Use standalone stage observation or existing material reference instead. Historical nonblank invalid URL remains a record but cannot externally open; show correction and no verification claim. Do not silently clear a linked source by blanking URL; deliberate removal with impact confirmation.
- Previous missing-link allowance in CreatorStageWorkPolicy is stage-wide, not per evidence ID. Preserve a missing pointer only on its originating evidence when editing; review guard tightening and compatibility tests before native changes. No new link to a missing or other-project record.
- Source removal currently preserves stage evidence and pointers, but no impact confirmation. Count saved observations and distinct linked stages from stable IDs across all retained records, including historical template records; label historical records separately, never route an orphan to current stage as though it were its original. Existing openStage falls back to current stage if ID is invalid, so Research Desk must validate exact template/stage before using it.
- Stage draft snapshot contains added evidence but not the unfinished inline composer (claim/timecode/link input); those fields are rememberSaveable, not durable journal content until added. Navigation must not silently drop pending input. Show explicit Add/Update observation vs Save Stage Work, or consolidate interaction only with validated persistence.
- Plan's broader archived/completed editor path remains an existing limitation; new research read path should render canonical saved records without draft autosave, and new research writes must recheck editability on commit. Do not redesign unrelated Plan tabs.
- The evidence notes field is already in stage model and codec; expose and preserve it on create/edit without new schema. Full backup/restore and codec round-trip not executed in this review.

### Actual workflow scenario mapping (not proposed universal stages)
| Scenario | Existing stage targets | Contextual observation |
|---|---|---|
| Film analysis | research, scene_evidence | Scene/craft observation, timecode and argument |
| Tech benchmark | test_plan, evidence (Benchmarks) | Conditions, measurement, interpretation |
| Education tutorial | prerequisites, example | Prior knowledge and concrete teaching examples |
| News update | sources, verify, known_unknown | Attribution, uncertainty and conflicting reports |
| Original music | concept, write, arrange | Listening reference, mood, arrangement note |
| Art process | references, create | Composition, technique, material exploration |
| Gaming guide | test, proof | Reproduction notes and gameplay demonstration |
| Food recipe | ingredients, method | Trial, quantities, substitutions and limitations |
| Legacy/general | actual saved platform template stage | Neutral observation, no invented research stage |
Research can happen anywhere: choose an existing stage explicitly when adding an observation from a project-wide view, suggest appropriate real stages but never auto-advance or create one. Evidence index spans saved current-template records; retained historical records are visible as unavailable/read-only with no false editable destination.

### Proposed prototype contract
1. B hub -> Research Desk -> sources/materials/observations. Search locally by actual saved label, URL or observation text; no network search. Source list is read-first, with Add, detail, Edit and Remove. Blank project allows quick entry without classification.
2. Source detail shows original URL and derived saved usage (distinct stages and evidence records counted separately). User can open valid link or correct invalid one. Exact link destinations use IDs; historical/unavailable references explained. No automatic fact verification or source-type badge inferred as fact.
3. Add observation selects an existing real stage, then enters creator-specific primary text, optional notes/timecode/version and optional saved source/asset/beat links. Use existing stage writer with revision and generation, not a separate research writer. Prototype may simulate commit but must label it. One source/asset/beat maximum under current schema.
4. Dirty switch or unfinished composer requires explicit save/add, discard or keep editing; failure stays in editor. Back, read-only and archive flows have no implicit mutation. Source removal shows use counts, keeps evidence and historical pointers, and allows cancel. Changing source content does not certify dependent claims.
5. Keep user-authored uncertainty in observation text/notes for V1. Structured fact-status fields, multi-source claim graphs, citation export, AI search/verification and rich media import remain outside this approved scope.

### Acceptance plan (not executed)
Test general/film/education/tech/news/art/music contexts, no dedicated research stage, empty and partial input, invalid and historical links, same source linked by multiple observations, duplicate IDs, removal with linked use and retained missing pointers, cross-project/old-template link rejection, notes and beat-link roundtrip, dirty switch save/discard/cancel/failure, interrupted save/recreation, archived read-only, backup/restore generation conflict, narrow/tablet/large text and unchanged workflow stage/progress. No native implementation until representative interactive prototype reviewed. Scope stays within D31.

## D31 source handover — consolidated native acceptance checklist (all unexecuted)
- Compile staged branch and resolve any source/API errors before calling feature native-ready. Run D30/D31 regression suite plus existing project, stage, script, publication, backup and reminder regressions.
- Verify active, completed, skipped and archived direct Research/Assets entry, Back/Close and activity recreation; no draft reads/writes/clears from saved-only reader, no change to canonical project or workflow position.
- Verify empty collection and malformed historical links, add/edit/cancel, local search, source usage with direct and evidence links, removal impact and retained orphan pointers, no new cross-project link, duplicate identity rejection.
- Verify saved material opens valid web/content URI only on explicit tap; missing permissions and restore give understandable errors. No assertion of media portability or independent source verification.
- Exercise representative film, tech, education, news, music, art, gaming, food and legacy templates; inspect relevant stage prompts, exact duplicate suggestions and older contextual module for conflicting language. Research never creates or advances stages.
- Add and edit exact observation target (including no dedicated research stage), optional notes/timecode/source/asset/beat, historical record read-only, duplicate identity and missing destination. Verify composer scroll and return to Observations after save/discard; no silent substitution of another stage.
- Dirty Plan -> observation: Save & Open, Discard & Open, Keep Editing, failure/retry, restore epoch conflict, rapid repeated taps and rotation/process recreation. Recheck debounce vs explicit discard/save, journal serialization and saved stage conflict guard.
- Stage -> Research: pending observation/task/decision input, explicit discard, add/update, save and retry, keep editing, stale revision and existing held draft. Verify a failed save retains editor state and no late journal write recreates discarded work. Test cross-activity/process race separately; local mutex alone does not certify it.
- Preserve D30 creative brief, idea conversion, established no-deadline behavior, script beats, deliverable and learning records; check existing backup/restore/deletion paths. Narrow phone/tablet, large text, TalkBack, external link errors, empty/loading states and native performance. Full B hub layout remains separate pending work.
- Release gate: verified native compile, test results, representative on-device scenarios, regression triage and founder acceptance. No promotion or release from this source handover alone.
