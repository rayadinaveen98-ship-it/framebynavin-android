# D30 — Creative Brief product discovery and decision proposal · 2026-12-06

Status: product discovery completed in source; proposal for founder review, no native implementation. Founder selected B — Working Studio as hub design direction, not approval of all stage editors. Founder explicitly prioritizes thoughtful product decisions and creator-type adaptability over speed. This does not change the December 30 launch target or authorize scope expansion, new services, paid dependencies or a rewrite. Native screenshots and external customer validation not available in this review.

## Verified baseline
Source at d9124c32efb879889d12939b4ee4029fe582d396: CreatorProfile.kt, CreatorModeRegistry.kt (13 modes), ProductionStyleRegistry.kt (10 methods), CreatorPlatformRegistry.kt (8 delivery platforms), ContentArchetypeRegistry.kt (12 intent families), CreatorContentDna.kt (5 separate dimensions), CreatorWorkflow.kt and CreatorWorkflowV2.kt, CreatorContentBlueprint.kt, CreatorContentWorkspace.kt, V19ContentWorkspaceAlpha3Ui.kt. Content DNA explicit project values take precedence in effective guidance; missing dimensions may be inferred from profile and legacy fields. WorkflowV2 uses explicitly stored DNA and returns null for unsupported combinations, falling back to platform/format templates. Blueprint guidance is deterministic, advisory and does not mutate a project. Do not conflate a suggested blueprint workflow with the actual saved stage template. Existing Brief fields: audience, viewerProblem, promise, angle, objective, successCriteria, constraints. Existing Plan editor shows four standard inputs and three optional fields; labels are currently predominantly viewer/problem oriented. Hook/script already belong to shared workspace and Script Studio. Hub readiness currently means audience + promise present, not completion or quality. Revision-gated saving, held draft recovery, existing field identifiers and backup compatibility are protected.

## Product hypothesis
A brief is a revisitable creative compass, not onboarding, a compulsory form or a replacement for the original idea. It should help a creator decide what to make, for whom, why it matters, what success means and which boundaries to respect. Users can begin research or production without a completed brief; no automatic stage approval or completion. A movie review may start with viewing notes, a benchmark with tests and a musician with creative experimentation. The brief is a project-wide resource accessible whenever useful, not a new mandatory first workflow stage.

## Proposed core design
One canonical brief, adaptive presentation. Reuse current seven fields with stable identifiers; adapt visible copy and examples to the project intent/mode, not merely the account's primary category. Use existing deterministic Blueprint prompts for applicable fields, with careful mapping of audience/viewerProblem/promise/angle. Keep hook in Script Studio; avoid duplicate data. Objective, success criteria and constraints remain optional. Proposed quick start: show creative intention/promise and intended audience (both can be left blank), reveal context and angle as useful, expose optional planning through progressive disclosure. No forced audience or performance target for personal art. Preserve original idea/linked project reference; any suggestion is a prompt, not fabricated saved content. Blank, partially saved, fully filled, historical held draft, read-only and unavailable states distinguishable; no misleading readiness scores.

### Coverage matrix — examples, not new templates or automatic content
| Existing mode | Representative project | Brief emphasis |
|---|---|---|
| Film & Entertainment | Analysis | Thesis, audience insight, interpretation, spoiler/rights boundaries |
| Gaming | Gameplay challenge | Session goal, audience experience, rules and fair constraints |
| Education | Lesson | Learning outcome, prior knowledge, practice and testable result |
| Tech | Benchmark | Audience decision, test criteria and conditions, impartiality |
| Lifestyle | Personal story | Feeling, authenticity, privacy and limits |
| Business & Career | Case study | Decision, evidence, useful takeaway, disclosure |
| Music & Audio | Original song | Artistic intention, mood/listener experience, creative boundaries |
| Art & Design | Original work | Intended expression, composition/direction, medium constraints |
| News & Commentary | News update | Public relevance, confirmed vs unknown, verification/attribution boundaries |
| Food | Recipe | Result, skill/equipment, ingredient constraints and safety |
| Travel & Outdoors | Guide | Traveler needs, experience, practical limits and safety |
| Health & Fitness | Workout | Intended audience, realistic outcome, prerequisites and limitations |
| Other / Hybrid | Newsletter or mixed work | Creator-defined intent, audience optional, flexible guidance |

## Important tradeoffs / proposals
- Do not create 13 distinct persistence models or clone entire editors. Intent determines prompts; mode supplies vocabulary; production style affects later working tools; delivery format affects packaging and appropriate limits. Reuse existing registry; generic/legacy fallback is meaningful and non-destructive. No new archetype inferred merely from title.
- A new project from an idea may have only generic format/legacy metadata. Verify actual project DNA propagation in creation/conversion before claiming every converted project gets specialized workflow. Do not silently write DNA or alter template IDs/stages. Present neutral guidance when intent is unknown; explicit creator correction is a separate proposal if not already supported.
- Changing profile, platform or archetype must not silently erase text, reclassify older projects or invalidate saved stage data. A project-level identity change that affects workflow needs an explicit separate decision and migration review.
- Cross-platform project keeps one shared creative intention; independent output scripts and packaging belong to their current deliverables, not duplicate briefs.
- User can work lightly or deeply without mandatory extra choices. No AI, audience growth prediction, forced SEO, automatic brief generation or mandatory KPIs. Qualitative success is valid. Existing publication/safety checks remain separate.
- Existing source suggests reuse can be UI/presentation only, but exact save, historical recovery field mapping and backup regression must be verified before claiming no data changes. Do not expand V1 scope without approval.

## Proposed validation before design lock
Evaluate contrasting real-world scenarios: short casual story, long analytical piece, educational lesson, original music/art, verified news update, recipe, health/fitness demonstration, newsletter and hybrid/legacy project. For each inspect real template, prompts, appropriate field optionality, no invented data, safe context, and available tools. Verify mixed account/project modes, same archetype across film/tech/gaming, output variants, original idea handoff and legacy fallback. Proposed usability targets (not measured): start a useful brief with no compulsory questionnaire; reach a saved brief in <=2 taps from hub; user identifies next creative action, no content loss on save/reopen, keyboard/back/large font/tablet fit. Existing actual device/screenshots and user testing still pending.

## Next gate
Founder product decisions on shared adaptive brief / optional depth / no forced workflow changes. Then prepare representative interactive Creative Brief prototype, with contrasting modes, blank/resumed and read-only states, preserving approved B hub and Director's Cut. Do not stage Android changes before prototype approval. Later stage reviews Research, Script, Production, Post-production, Publishing and Reflection follow the same product-first approach; these are experience families, not a new universal eight-stage workflow.

## D30 continuation — Content DNA handoff and stage identity review
Source review at b04eb7749d3dc31716a6efdd7f6aa073c315863b; no runtime verification. Manual project creation root PProjectComposer callback passes draft.contentDna to CreatorViewModel.saveTaskConfiguration, which normalizes and stores it. Full composer selector implementation not retrieved; exact quick/full selection UX remains unverified. IdeaProjectConversionRequest currently carries idea ID, platform, contentType, deadline, attention plan, generation only. V09ConvertIdeaDialog offers platform/format/deadline/reminders; no archetype or project-level mode selection. IdeaProjectConversion.buildTask does not set contentDna, so the default empty DNA is stored; WorkflowV2 returns null and platform/format legacy workflow is used. Blueprint can infer advisory effective DNA from current profile/legacy fields; this must not be represented as a specialized canonical workflow. IdeaProjectBridge retains topic, notes, transcript and source link; original audio remains with source idea. TaskStore already serializes DNA and recovery marker uses TaskStore encoding. This supports a narrow future change without inventing a new persistence model, subject to verification.
 
Second source finding: saveTaskConfiguration edit path calculates newTemplate from platform/format overload (legacy), even when actual task uses explicit specialized DNA. Unchanged platform/format can clamp actual stage index to legacy last index; archetype-only edits can change resolved template without stage migration. This is a concrete source-level risk, not a reproduced runtime defect. Fix proposal: preserve actual template/stage identity on nonstructural edits; block or explicitly review template-changing edits with existing stage work/transition receipts; no silent progress remapping. Audit reminder impact separately. Do not implement until approved and reviewed with existing editing policies.

## Proposed project-intent contract
Use shared creation identity selector with current profile suggestions (not restrictions), project-specific mode and archetype, optional production style, existing platform/format. Preserve fast capture: no classification required at idea capture; offer compact optional intent during conversion, with neutral generic fallback if omitted. Existing full composer controls should be reused after retrieval; no separate new onboarding. Explicit selection must persist in durable conversion request and task recovery marker, with generation/idempotency protection. Existing projects remain unchanged; no title-based classification, no silent migration, no repeated setup. If user wants to refine an existing project's identity, show current identity and evaluate template change before any write; defer migration UI until safe scope is approved.

## Creative Brief functional contract — proposal
Read canonical saved brief fields only. Use actual task DNA for specialization; when intent is ambiguous use neutral copy, optional profile suggestions clearly marked. Use same seven stored fields: promise (creative intention/result), audience (optional), viewerProblem (context/need), angle (approach), objective, successCriteria, constraints (optional deeper planning). Label/prompt variations must never change stored field keys or historical held-draft recovery mapping. Original idea reference is read-only context; do not auto-copy it into brief or create duplicate records. Opening a future/earlier stage or saving a brief never advances project. Empty brief has clear start, partial brief can save and resume; preserve actual revision protection, errors, read-only states. Existing save flow and draft recovery are source of truth. No scores, mandatory audience, AI, or automatic KPIs. Keep project brief accessible even if its workflow starts with testing, capture, viewing or composition.

## Contrasting source-based acceptance scenarios (planned, not executed)
1. Education/tutorial created with explicit DNA -> teaching workflow, learner outcome/prerequisites guidance.
2. Gaming creator chooses tech review -> explicit project mode/archetype outrank profile suggestions; appropriate existing resolver branch.
3. Idea conversion without intent -> generic platform workflow, original source linked, optional date behavior unchanged.
4. Idea conversion with explicit intent (proposed) -> persisted DNA and correct resolver output, same task on retry, no duplicate link/reward, recovery retains chosen identity.
5. Music original work -> artistic intention, optional audience; no mandatory audience/KPI.
6. Newsletter legacy -> existing platform template; no forced visual/video tasks.
7. Profile changes after project saved -> existing explicit task identity, notes and stage work stay intact.
8. Nonstructural edits in a specialized template longer than legacy -> same stage and progress; template-changing edit with saved stage work -> explicit review, no silent loss.
9. Restore old task without DNA -> neutral fallback, unchanged legacy workflow; new DNA-bearing task round-trips existing serialization.
10. Save/reopen incomplete or blank brief; held draft conflict and read-only archived/completed project -> no false success or mutation.

Next gate: review/approve this product contract and the narrow identity handoff correction as prerequisite to adaptive workspaces. Then design Creative Brief interactive prototype; native changes and QA are separate. No build, test, backend, schema or source implementation in this review.
