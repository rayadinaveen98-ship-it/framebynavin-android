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
