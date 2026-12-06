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
