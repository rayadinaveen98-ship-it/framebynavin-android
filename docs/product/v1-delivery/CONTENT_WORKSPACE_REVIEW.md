# Content Workspace — D28 source baseline and design brief · 2026-12-06

Status: SOURCE REVIEW, proposed experience direction only. Baseline V1 staging 533479a0bf010a6122fd1fc9a77ea909df19edc6. No native screen captures, build, execution, or new device validation in this review; visual hypotheses must be checked against the actual app before design approval. The founder's accepted Opening Act, Creator Home and Ideas Vault source stages remain untouched. Existing launch deadline and scope, G3 hold, Personal OS/reminders, stable main, and companion polish deferral remain unchanged.

## Product purpose
The Content Workspace is the working desk for a single real creator project, from a creative promise to production, publication and reflection. It must be useful to a first-time creator without limiting an experienced creator. Preserve template-specific stages and real canonical project state; never replace these with a universal filmmaking checklist or invented completion score.

## Source inventory
Reviewed production ContentWorkspaceActivity.kt (actual entry modes, back behavior, editor routing, revision-gated writes, held draft recovery and publication callback wiring), V19ContentWorkspaceAlpha6Ui.kt (actual hub), V19ContentWorkspaceAlpha3Ui.kt (Plan), CW3StageDesk.kt, CW4OutputCraftDesk.kt, CW51CreativeBoard.kt and CW52OutputLearningDesk.kt. Script and Publish are verified as activity destinations, but their full editor implementation was not retrieved in this review. This is not a complete runtime or data-integrity audit.

| Existing capability | Evidence | Product assessment |
|---|---|---|
| Current project stage, progress, next action | Alpha6 hub: CreatorWorkflowEngine and V405 overview | Strong foundation; preserve canonical distinction between workflow position and publication |
| Creative brief and Plan | Alpha6 hub / Alpha3 Plan | Strong; audience, promise, references, device asset links, checklist, outputs, templates |
| Stage Desk | CW3 | Strong differentiated value; context-specific prompts, evidence/timecodes, tasks, linked materials, creative decisions |
| Script Studio | Activity routes, legacy migration and save callbacks | Existing dedicated editor; detailed usability review outstanding |
| Creative Board | CW51 | Strong connected library of actual project content; not a duplicate editor |
| Output Craft | CW4 | Strong; separate derivative scripts, independent revision history and cut references, no video-file editing claim |
| Publish Studio | Activity route and publication recovery | Critical; detailed validation/error visibility review outstanding (QA-01) |
| Output Learning | CW52 | Strong foundation; output-specific reflections, optional manually observed metrics, history |
| Workflow history and stage access | Alpha6 hub | Existing; no automatic advancement when tasks completed or notes reviewed |

## Source-grounded findings and priorities
CW-R1: Hub renders current-stage glance plus primary continuation, separate stage notes button, expandable brief, four equal tool cards, three additional desk cards, output facts, next useful moves, stage approval history and collapsed project steps in one scroll. Source establishes competing groups and repeated entry points, not measured clutter. Prioritize action hierarchy and progressive disclosure; retain all routes.
CW-R2: When primary continuation routes to the stage desk, the adjacent notes/evidence button repeats that destination. For script/publish stages it is distinct. Prototype conditional secondary action without removing stage navigation.
CW-R3: All-stage map is collapsed near the end of the hub, while current stage and position appear several times above it. Explore a compact expandable real template timeline near the project header, with separate approval history. Opening a stage must not advance it.
CW-R4: Existing brief and plan share one canonical record; board and stage materials reference that record. Keep single ownership and avoid creating new research/production databases or copying references.
CW-R5: Output Craft and Output Learning have substantial specialized flows; make discoverability contextual, while maintaining access even when there are no derivatives or outputs. Explain empty states with genuine actions. Do not hide tools by creator type.
CW-R6: Activity supports saved-mode restoration, revision gates, held draft review and stage tool-switch confirmation. Preserve all these behaviors and verify process recreation, Back, interrupted saves and read-only archived/completed states. Do not redesign save semantics through a prototype.
CW-R7: Check small-screen/high-font layout (including dense 10–11sp metadata and full-width rows), tablet, keyboard, accessibility and loading/error recovery. These are source observations, not failed device tests.
CW-R8: Publication validation/error disclosure (QA-01) and state consistency must be examined in the actual Publish editor before implementation. No automatic external publishing, upload, analytics integration, new media editor, or AI dependency proposed.

## Recommended prototype direction — Working Studio (proposed, not approved)
One calm project header using the existing Director's Cut palette and app typography; current stage and useful next action as the first focal point. Compact real-template stage navigator; a clear working-tool area grouped by actual activity (Plan/Script, Stage Desk/Board, Output Craft/Publish/Learning), with Guide available as secondary support. Use existing data, no fake counters, no decorative analytics. Contextual recommendation is advice only, not a gate. Keep independent outputs, publication facts and stage approval history explicit. Compare to conservative existing-hub refinement; no visual replacement of current logo, companion or navigation. Prototype normal active, new/empty, script/publish, read-only finished/archived, and compact/large text states. No native source stage until founder approves representative interactive prototype.

## Acceptance gates
A single tap from hub to current real working destination; every existing tool reachable without hidden state changes; future/earlier stage viewing cannot advance workflow; same stable project ID and template stage ID after Home, Idea conversion and workspace navigation; visible save/recovery errors; no duplicate output or project on retry; independent scripts and cut history; accurate published-vs-workflow state; valid read-only behavior; actual keyboard and accessibility fit; source-level tests staged and consolidated native validation when authorized. Detailed runtime verification still pending for Ideas Vault and workspace. No new roadmap phase.
