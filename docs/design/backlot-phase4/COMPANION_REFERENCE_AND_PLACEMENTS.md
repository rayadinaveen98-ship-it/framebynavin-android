# Backlot Phase 4 companion reference and placement audit

These contact sheets show the actual previously approved transparent app sources, not new artwork or native app screenshots. Spark (internal `FUNNY`) and Mira (`MIRA`) remain the two live choices; preference keys and historical identities stay intact.

- [Spark approved identity and original poses](spark-source-reference.webp): five poses, swept dark curls, glasses, charcoal hoodie and joggers, muted-gold details and dark sneakers. Four originals are 192 × 192; celebration is 256 × 256.
- [Mira approved identity and original poses](mira-source-reference.webp): six 256 × 256 poses, side-parted dark bob, copper clip and trim, burgundy jacket, charcoal pants and cream sneakers.
- Do not smooth out facial identity, add magic props, change wardrobe, or pass enlargement for new detail. Reference quality target: clearer dark-fabric separation and hair, skin and fabric detail, coherent warm studio lighting, credible face/hands with stable proportions and usable true alpha. Preserve original pose contracts and don't substitute one pose for another. Preserve the original files; candidate art uses versioned resource names only after inspection.

| Placement | Source ownership | Exact-pair proof to collect |
|---|---|---|
| Selection full portrait, small selector sprite | P5LivingStudioContent | Both guides at normal/compact; full framing, recognizable poses, dark-surface grounding, no overlap with Continue; no new persisted write on preview |
| Five Creator Setup pages | P6CreatorSetupSurface, P6OpeningActHost | Same selected identity on entry and exit; pose variation; large-font/keyboard fit |
| Settings companion preview | V144GuideSystem | Both identities, intent preview vs explicit save, rotation/reopen, 48 dp actions |
| Creator Home drawer/suggestions | V2214HomeCompanion, V221CompanionSuggestionCard | Retain accessible compact header glyph and badges; actual portrait uses selected identity in existing sheet/cards |
| Personal My Day | P7PersonalHomeIntro | Same guide in restrained Listen; verify challenges and text at 2× font |
| Active reminder, optional moments | V199ReminderSpark, V407ReminderCompanionExperience | Existing alert routing, identity, opt-in, airplane/lock screen, no delay/overlap of actions, first playback unaffected |
| Reward celebration | UX08CCompanionCelebrationUi | Decorative only; same persisted identity, policy/once-only receipt, static under reduced motion |
| Cold-start notification art | V390CompanionNotificationArt | Stored identity before app initialization, sharp icon weight, no foreground behavior change |

Record native screenshots at large portrait, small and compact sizes. Check footprint, opaque silhouette, edges against dark and light surfaces and power/animation behavior. Original art references below are Git object identities for regression tracking.

- `guide_funny_celebrate.webp` — `4504a832337ae1e28780de8018dfc60efdcc41dc`
- `guide_funny_point.webp` — `afa28b77a653d85e218cff23d175d82f615ba708`
- `guide_funny_present.webp` — `f13283b4b0c72e15ffe9e3220da38da1c09c16da`
- `guide_funny_thinking.webp` — `327871f41cbbd3d4c5100bc973e7f1f35bef3832`
- `guide_funny_welcome.webp` — `413866c546bd70b38d0a47861270492ad8187bc3`
- `guide_mira_celebrate.webp` — `e46e15dd69c0d32c5462479248f3077bd614b086`
- `guide_mira_listen.webp` — `a8d8e1a8ad5f067b0885ea1bba854947828da90e`
- `guide_mira_point.webp` — `7fa03e4528b632e32bb60b5509ea3403a2154413`
- `guide_mira_present.webp` — `d9c83266c369fb2fef9a6ad6a0eb834015188593`
- `guide_mira_think.webp` — `fbfa84cce21c4778b8dfc8c6143e5af1d96ce553`
- `guide_mira_welcome.webp` — `e8617565e59e60c30617508d573ff8736d584050`

## Phase 4 display set — 16 Dec 2026

The [cutout proof on dark and pale surfaces](phase4-cutout-review.webp) is a source asset review, not Android evidence. Row pairs are Spark then Mira. Spark pose order: welcome, present, point, think, celebrate, listen. Mira: welcome, present, point, think, listen, celebrate. All 12 were reviewed after export for established faces, signature garments, pose, full shoes/hands, alpha edges, relative scale and warm light. The loose background pixel at the edge of the Mira source sheet is outside the exported listening pose.

The versioned 480×480 display poses are separate from the eleven original resources, which are byte-identical. The original legacy/reference lookup is unchanged. Active raster images, first-run thumbnails, overflow and celebration use the same identity/pose map, and cold-start private notification art selects a 240 px decode of the current identity while retaining the existing preference and system small icon. No new preference or app feature. Android decode and actual phone/tablet-sized surfaces remain pending the exact signed gate.
