# Creator Home — Phase 2 source and baseline review · 2026-12-06

Status: PROPOSED design scope, not approved UI, not implemented. Baseline: founder-accepted signed Opening Act V2 Lab 337, app source 40b9554615ce159011de1bd35a583bf23d12aea4 and final QA runner 2a30a2bf1f8270323e96b160ce40e37a041b1325. Earlier offline audit #519, audit/backlot-v1-phase1-20261205 at bdc1f314baf73fa987bc1910b4d2e4d30893156b, provides prior journey evidence only; no new device or visual capture in this review. Source review V18TodayScreen.kt and FrameByNavinV101BApp.kt. No app changes.

## Purpose
Home is the creator's actionable production starting point, not another analytics dashboard. Preserve Director's Cut, real assets, navigation, current quick resumption, and Personal OS/Reminder Hub. Do not reopen Opening Act or companion art until Phase 4.

## Current structure verified in source
Cinematic greeting/header with original companion and gallery, conditional connected Top 3 performers, Up Next carousel (up to ten active projects) or loading/empty state, queue dots, Next Move, Continue Work/Focus, Reminder Hub (single doorway), Personal Spaces, creator progress strip, weekly focus; bottom navigation and floating Quick Actions. Existing code distinguishes loading from empty and uses live task snapshot, local clock refresh, existing navigation and no hidden status mutation on Continue Work.

## Review priorities
- Preserve existing one-tap resume (prior audit median 3.51s; not newly measured), loading/empty distinction, navigation and current user data.
- Review whether Up Next, Next Move and CTA can read as one cohesive action without losing project switching or Focus; prototype before approving any structural change.
- Genuine empty Home: keep Create Project, consider a secondary Capture Idea link into the existing flow; no invented content or progress.
- Connected analytics: existing Top 3 above Up Next is an intentional earlier choice. Explore a more compact treatment or reorder only with explicit founder approval, especially when actionable work is displaced on small screens.
- Reminder Hub/Personal Spaces remain available and recognizable, no change to Personal default or delivery logic; preserve measured tour targets.
- Align Home/Daily Brief/Calendar deadline language (QA-06) using a canonical local calendar-day policy; review next-move ranking and context navigation (QA-13) as separate scoped fixes, not feature expansion.
- Use actual loading, no-project, active/multiple-project, overdue, all-complete/archived, connected/disconnected, offline and large-text/tablet states. All-complete is a distinct proposal; current source uses an empty active queue, not a guarantee of no saved projects.
- Acceptance: A02 first useful action <=60s, A03 capture <=10s (voice start <=2 interactions), A04 resume <=2 interactions, A06 consistent date boundaries, A09 layout/accessibility, A10 data integrity. These are targets; actual measurements and device evidence pending.

## Next
Compare two small Home experience directions (conservative refinement vs focused production entry), using accepted branding and current layout as baseline. Present representative interactive prototypes after founder confirms direction; no implementation before approval. Keep Ideas Vault and Projects/Content Workspaces next as existing roadmap workstreams. No new master roadmap phase. Companion selection and art polish deferred to Phase 4. Public account scope, Play eligibility, G3 hosted safety gates and physical certification remain open.


## Approved direction · D21
Both earlier A/B designs rejected. Founder approved Continuity prototype: https://chatgpt.com/space/page_7dc21a5721c48191a613a6cb66b7f80c . Staged source after approval; no visual counters or arrows, both carousels remain horizontal, project/next move/action integrated, compact My Spaces, Progress Journey in Insights, existing Top Performers position retained. Acceptance targets unchanged. Actual native tests and physical validation pending. Preserve expanded Next Move details and actual real data/routes.
