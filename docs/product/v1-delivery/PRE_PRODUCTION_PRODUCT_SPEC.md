# D33 — Pre-production product discovery

Status: source audit and proposed product direction, baseline 35fa8ee1883b3a305b6b3f2a88ac70ed86307176. Founder authorized discovery, not new schema or native implementation. D30–D32 source handovers remain uncompiled and unaccepted on device.

## Verified source inventory
- CreatorContentWorkspace.kt: project-level checklist (stable id, title, TODO/DONE/SKIPPED), shared asset records (id, label, location, kind, notes), saved brief, source references, structured main script, stage-owned work, outputs and histories. No separate structured shot, equipment, budget, resource reservation, call sheet, dependency, task date/assignee or preparation session entities. Assets contain references, not media bytes; no claim of portability or availability.
- V19ContentWorkspaceAlpha3Ui.kt: Plan & Produce Tasks tab supports add, reorder, edit, cycle status and remove. ADD STANDARD selects CreatorProjectTemplates.contentTemplates.first(), which is YouTube Long regardless of creator identity. Its current use extracts the merged checklist only (does not add template deliverables in that handler). A3ChecklistCard gives TODO and SKIPPED the same icon/tint; status needs explicit labels. Dense inline row contains title and four icon actions; layout/large-text risk is source inference, not device observation. Assets tab supports document picker, metadata editing, external opening, removal; no dedicated preparation collection.
- CreatorProjectTemplates.kt: existing seven platform/content-oriented templates are additive by normalized checklist title. Preserve existing task records/status/order; do not replace template system globally. New D33 suggestions must be optional and preparation-specific, not full lifecycle defaults.
- CW3StageDesk.kt: reusable actual-stage editor with notes, checklist, evidence, decisions, source/asset/output pointers and explicit reviewedAt receipt. Generic experience groups shot_plan/session_plan with recording/takes, and route/setup/prerequisites with production planning. CW51StageModules.kt (located during this audit): existing domain modules for film, podcast, tech, food, travel, education, news, capture and version review. Several mix preparation and execution prompts; reconcile before adding new guidance. Music/art-specific preparation not explicit in this module. Preserve existing useful stage modules; do not stack redundant competing prompts.
- CreatorStageWorkPolicy.put: actual template/stage key, closed project guard, duplicate checks, existing link preservation, review invalidation after content change. Stage review is not stage completion or verified readiness. Stage draft journal is exact project/template/stage/revision/generation; cleanup and stale draft recovery need acceptance review.
- CreatorContentStabilization.prepareProjectEditorSave: Plan owns shared checklist/assets/brief; preserves canonical script, stage work, derivative scripts, cut logs, publication history, transitions and outcome learning. Existing Plan editor is shared-draft owner. Closed project generic Tasks/Plan route and transaction eligibility require audit; D31 saved-only research route doesn't establish generic Plan read-only safety.
- CreatorWorkflowEngine.templateFor(task): actual V2 identity workflow or legacy platform/contentType fallback; no universal pre-production stage. V19ContentWorkspaceAlpha6Ui.kt existing hub can open Plan Tasks; B hub redesign still pending.

## Product problem
Creators need to translate intention into practical preparation: what is needed, what is already available, what remains to be done, and what they need to check before making the work. Currently the project checklist is generic, domain-specific stage context is scattered and there is no coherent read-first preparation view. This is a source-based assessment, not measured user research.

## Proposed V1 — Preparation Desk (working name)
A lightweight coordination surface, not another workflow stage or parallel record store.
1. Preparation overview: saved objective/constraints, intended deliverables, existing shared tasks (clearly distinguished from actual stage progress), relevant actual preparation stages, and linked materials. Display explicit TODO/DONE/SKIPPED counts; never call a skipped item completed. Keep overall project lifecycle independent.
2. Plan the work: improve existing project-level Tasks editor with clear status, simple add/reorder/edit/remove and optional creator/intent/delivery-aware suggestions. Preview suggestions and insert only selected new items with stable IDs; no automatic template insertion, project progress change, reminder creation or output addition. Existing project-wide tasks stay in their existing scope, even if they concern production/publishing. No automatic recategorization by keywords.
3. Stage preparation: present actual stage-specific work, clear intent, notes, preparation tasks, decisions and linked materials; navigate to canonical Stage Desk owner, not a second editor. Distinguish before-session planning from take/result documentation. Existing script/research/brief owner rules remain. A project lacking a dedicated prep stage can use shared tasks and materials or its actual relevant stage; never invent one.
4. Materials and readiness: read-first saved source/material access, distinct missing/ambiguous pointers, explicit external open. Preparation checks are creator-declared, not proof that equipment works, permits exist or facts are verified. Surface outstanding TODOs and user-authored constraints, not invented blocker inference. Stage review receipts retain their existing meaning.
5. Saved reader: completed/skipped/archived projects revisit saved tasks and preparation-stage context without opening mutable Plan journals. Transaction-level guard needs architecture review. Active Plan/Stage switch must protect unsaved edits and avoid bumping revision over a recoverable independent stage/script draft.

## Actual workflow coverage (examples, not new stages)
| Creator mode / intent | Existing relevant stages | Proposed preparation focus |
|---|---|---|
| Film analysis | Thesis, Research, Scene Evidence, Structure, Script, Voice | Essential examples, narration setup, footage/reference availability and permissions; no fictitious shot-plan stage |
| Film review | Watch Notes, Verdict + Angle, Evidence, Spoiler Plan, Script | Spoiler boundaries, evidence and recording needs |
| Gaming gameplay | Session Plan, Capture | Session objective, game/setup, audio and capture priorities |
| Gaming guide | Problem, Reproduce + Test, Steps, Capture Proof | Reproduction environment, steps and proof needed |
| Tech review | Test Plan, Setup | Baseline, repeatable test conditions, required equipment |
| Education | Prerequisites, Outline, Example + Demo | Learner prerequisites, teaching materials and demonstrable examples |
| News/report | Source Collection, Verify, Known / Unknown, Context, Script | Attribution and outstanding verification; no forced capture checklist |
| Music original | Concept, Writing, Arrangement, Record | Musical direction, arrangement cues and recording setup if needed; no notation/DAW claim |
| Music performance | Select Piece, Rehearse, Audio + Camera Setup | Rehearsal, sound/monitoring, framing if relevant |
| Podcast | Episode Promise, Research, Run of Show, Record | Guest context, consent, run of show and audio setup |
| Art/design | Creative Brief, References, Create | Materials, technique, workspace and optional process capture; no mandatory narration |
| Food | Ingredients, Method, Shot Plan | Quantities, tools, cooking sequence and essential visual steps |
| Travel | Trip Plan, Locations, Shot List; guide Route + Priorities | Route/access, logistics, permissions and essential capture; external details need creator verification |
| Lifestyle | Story Intent, Plan | Key moments, availability and privacy choices |
| Health/fitness | Outcome, Safety + Context, Routine Plan | Suitability, demonstration setup, limitations; no medical clearance claim |
| Business/career | Business Question, Evidence, Framework, Draft, Proof | Case evidence, data and editorial preparation |
| Other/hybrid/legacy | Actual template stages | Neutral preparation tasks; optional written or non-video work |
Explicit intent and delivery format take precedence over assumed creator niche. Different tasks may overlap by meaning; do not deduplicate across owners by text alone. Stage selection must use exact template identity and reviewed mapping, never a generic stage index.

## Boundaries and decisions for founder review
- Reuse existing canonical project checklist, assets and stage records. No new schema in proposed baseline. The simple checklist cannot represent structured task dependencies, resource inventory/booking, budgets, assignees, multi-session scheduling, shot-specific lenses/durations or structured locations. Such facilities require separate product/value and migration review; do not simulate them with invisible pseudo-fields or claim they exist. Optional text-based shot/ingredient/equipment/guest planning belongs in existing notes/tasks.
- No new calendar, automatic reminders, equipment purchase, bookings, map routing, external lookup, AI, cloud or paid dependency. No forced preparation gate, readiness score, auto-complete, stage or publishing changes.
- Preserve original Director's Cut native components and approved D30-D32 prototype stylesheet. Exact native theme parity still unverified. Do not propose new branding or colors.
- First architecture checkpoint: inspect canonical task normalization, project-level save guard, stage routing and draft journals, exact stage mapping and source/asset linkage, propose safe edit/navigation ownership and closed reader. Then integrated interactive prototype using earlier visual reference, founder approval before native implementation.
- D30–D32 native compile/test acceptance (77 test methods staged, none executed) and B hub native redesign remain open. Avoid accumulating further native code before resolving compile baseline; product discovery can continue independently.
