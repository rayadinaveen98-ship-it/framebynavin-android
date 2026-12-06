# D32 — Script & Narrative Development product discovery

Status: source audit and product proposal. Baseline f6cd0b7439abf08e4d76e4d78dea1e7875538664. D30/D31 source handovers are not native acceptance. Founder authorized D32 discovery, not a new schema or native design implementation.

## Source inventory and ownership
- data/CreatorScriptStudio.kt: canonical project-owned structured script, independent studio revision, hooks and titles with selected flags, ordered stable-ID beats (label, purpose, narration, visualNotes, bRollNotes, onScreenText, DRAFT/READY/LOCKED), creatorNotes, studio status IDEA/DRAFTING/REVIEW/READY_TO_RECORD/RECORDED. Normalization trims, filters blank records and deduplicates IDs. Selected hook/title falls back to first nonblank entry when no selection. Compiled narration joins nonblank beat narration only, not the hook. Word count is whitespace-delimited; progress is non-DRAFT beat count / beat count, not editorial quality or actual recording progress.
- ui/V19ContentWorkspaceAlpha4Ui.kt: current Script Studio is a long scrolling editor with summary, collapsible saved Plan brief, status chips, inline hook/title alternatives, expandable beats, move up/down/remove, six beat text fields, creator notes, compiled preview and Save / Save & Publish. All beat fields exposed together on expansion. No saved observation context per beat, focused writing mode or full draft reading workspace in inspected editor. Existing UI status does not restrict LOCKED beat changes/removal.
- data/CreatorPlanScriptBridge.kt: read-only saved Audience, Viewer need, Promise, Angle, Hook; no mutation. Hook may come from canonical script or legacy field; D30 objective, success criteria, constraints not currently included.
- ui/ContentWorkspaceActivity.kt: open/migrate legacy script; saveScriptStudio checks workspace/studio revision and restore generation, normalizes and writes embedded studio plus legacy hook/compiled narration, increments workspace revision. Save & Publish opens Publish Studio after commit; does not itself publish or advance workflow. Inspected save path lacks explicit closed-project eligibility check. Script editor always loads matching recovered draft and autosaves local draft after 350ms, with no explicit closed-project guard. Historical note recovery stages creatorNotes only. Existing held draft/generation behavior must be preserved.
- data/CreatorContentStabilization.kt: Plan cannot overwrite canonical script, hook, stage records, derivative scripts, cut history or output learning. Preserve ownership.
- data/CreatorOutputCraft.kt and ui/CW4OutputCraftDesk.kt: independent derivative scripts for linked child deliverables, optional explicit copy of parent and source revision, append-only derivative history. Main script remains separate; do not imply main script has equivalent revision history.
- D31 data/ResearchDeskPolicy.kt and data/CreatorStageWork.kt: evidence owned by exact template/stage, may point to a single stable script beat ID. Research Desk and Creative Board expose links; Script Studio does not expose reverse usage in inspected UI. A missing historical link is not a verified fact or editable destination. Preserve existing pointers on deletion; do not cascade observations.
- data/CreatorWorkflowV2.kt: diverse existing stage routes: film thesis/structure/script; gaming commentary; education outline/example; news script; music concept/write/arrange; podcast outline (Run of Show); travel guide script; art create; business draft. Not all content requires a spoken script. The stage-specific tools remain canonical owners of non-script production work.

## Product problem and opportunity
A creator should be able to move from a rough idea to a usable structure, develop only the sections their work actually needs, see the context they collected, and read/review the result. The current editor is feature-rich but exposes every tool in a generic sequence. A focused creative writing workspace should reduce friction, not force a new screenplay system or invent support for recording/editing music and video.

## Findings (source-level, not measured user research)
S1 Long single-scroll layout and expandable forms mix outlining, writing, alternatives and review; separate task-oriented surfaces without duplicate records.
S2 Generic narration/visual/B-roll fields assume video-first use. Adapt terminology carefully to intent and actual delivery format; preserve text/field semantics and explicitly separate spoken/written output from production cues.
S3 Saved Brief exists but misses optional D30 constraints/objective context; show only relevant saved values without copying.
S4 Research observations can point to beats, but reverse context and deletion impact are not visible in the current script editor. Derive usage by stable IDs, include historical links, no automatic claims or citation verification.
S5 LOCKED is currently selectable metadata, not enforcement. Define explicit unlock before editing/removing a locked beat, protect at canonical commit, preserve ordering and assess compatibility for old records.
S6 Closed project script editor/save can allow mutations in inspected code. Dedicated canonical saved reader, no draft journal, plus transactional eligibility are acceptance requirements.
S7 Save & Publish wording may imply publishing; use truthful Save & Open Publish Studio wording. No forced transition from writing.
S8 Ready count/progress is creator-declared status; not quality, correctness or production completion. Review scope and status must stay transparent.
S9 Hook separate from compiled narration; selected title/hook fallback is not explicit selection. Preview must make composition clear, avoid double intro or silently changing compatibility summaries.
S10 Main script is a current revision, derivative script has history. No main-script history or collaboration claims. Blank normalization and duplicate IDs need pre-save validation and linked deletion protection. Existing debounced draft journal and revision guards need native lifecycle review.

## Proposed V1 direction — Writing Studio
Retain Script Studio as canonical tool. Proposed working views (not approved labels):
1. Structure: ordered sections/beats with purpose, ready state, add/reorder/rename and optional creator-specific starting structure. Suggestions are explicit, never auto-inserted or required. Existing and imported work remains unchanged.
2. Write: focused selected section editor, primary content first, supporting notes/visual/audio cues progressively disclosed; optional alternatives for hook/title in separate drawer/section. User can write unstructured content in one beat. No mandatory script.
3. Review: compiled primary text, separately labelled opening hook and title, creator-declared section readiness, read-only supporting context. No AI rewrite, runtime prediction or auto-approval. Review mode must not silently modify the script.
4. Context: saved D30 Brief and D31 observations associated with the selected beat; show original source/material and missing-link state. Use derived read-only views, exact owning stage routing with dirty-switch safety, not a second research database. Linking or editing evidence remains in its canonical stage writer.
5. Saved reader: completed/skipped/archived projects show canonical script without draft recovery writes; commit guards reject closed-project mutation. Preserve recovered work for appropriate explicit recovery rather than delete it on view.

## 13-mode representative cases (not replacement workflow templates)
| Mode | Representative content | Useful writing structure |
|---|---|---|
| Film & entertainment | Analysis | Thesis, scene argument, interpretation, conclusion |
| Gaming | Gameplay/guide | Session goal, moments, commentary, tips |
| Education | Lesson | Outcome, explanation, example, practice |
| Tech | Review/benchmark | Criteria, tests, findings, verdict |
| Lifestyle | Vlog/story | Opening moment, experience, reflection |
| Business & career | Case study | Context, decision, outcome, takeaway |
| Music & audio | Original song/podcast | Lyric sections or episode topics, arrangement/transition notes; stage tools retain music work |
| Art & design | Process/showcase | Intention, process steps, visual cues, presentation |
| News & commentary | Update | Lead, attributed facts, context, uncertainty |
| Food | Recipe | Ingredients context, steps, result, tips |
| Travel & outdoors | Guide | Place, route/context, experience, practical advice |
| Health & fitness | Guide | Audience scope, instructions, modifications, limitations |
| Other/hybrid | General | Flexible sections and optional primary text |
Intent and format outrank creator profile: news about games is a report; an audio podcast differs from an original track; written article differs from video. No false requirement for narration, hook, visuals or script readiness. For music, existing notes may describe arrangement but cannot represent actual notation, audio tracks, MIDI or music production. For pure visual work, use stage notes/visual cues rather than forcing prose.

## Boundaries and founder decisions
- Proposed reuse of existing hook/title/beat/creatorNotes schema; no new database, editor SDK, rich text format, AI or paid service. Do not repurpose canonical fields silently; distinguish optional content from genuine primary output. If preserving written vs spoken content semantics cannot be done safely, defer that extension for separate approval.
- No screenplay formatting engine, teleprompter, real-time collaboration, full version history, automatic fact-checking, audio/video/music authoring or automated writing. These may be researched separately only if founder approves.
- Keep primary/derivative script ownership, publication and workflow transitions unchanged. Never copy evidence or imply that notes prove a claim. Optional links and status must remain optional.
- Proposed lock contract and source-link impact must be reviewed before implementation. Explicit unlock and stable IDs, no silent data deletion or auto-rewrite. Current legacy locks may need a migration-free interpretation; test before enforcing.

## Next checkpoint
Functional architecture and navigation review: inspect script draft codec/recovery, save/revision ownership, stage routes, script-to-output/publish handoff, beat references and normalization. Define lock/selection/delete semantics, closed reader and conflict handling; choose a representative set of existing creator workflows. Then build integrated interactive prototype and request founder approval before native source staging. No app code, native tests or builds in this discovery step. D31 native acceptance and full Working Studio B hub layout remain pending.
