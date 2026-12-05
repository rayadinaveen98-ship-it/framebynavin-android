# V1 decision log
| ID | Date | Decision | Status |
|---|---|---|---|
| D01 | Dec 5 | Deadline Dec 30 for launch-ready Lab; Creator-first focus | APPROVED |
| D02 | Dec 5 | Pause unfinished backup, restore, autosync, Drive and full deletion engineering; retain source and existing behavior | APPROVED; no activation |
| D03 | Dec 5 | Six phases, no scope drift, evidence-based QA, no unnecessary repeated builds | APPROVED |
| D04 | Dec 5 | Preserve stable and G3; isolated V1 integration branch from 8b8d1aa65ecca6eaf70ef1839d73af69c1426aa1 | IMPLEMENTED |
| D05 | Dec 5 | Local-first public V1 preferred over unfinished connected release | Approved direction in principle; exact flavor/package/account reachability/compliance decision OPEN before implementation |
| D06 | Dec 5 | Preserve existing cinematic identity and companion/Personal features; refine working surfaces | APPROVED direction; actual design lock OPEN |
| D07 | Dec 5 | Proposed navigation Today / Ideas / Capture / Studio / Plan | PROPOSED; test against existing flow, no code approval yet |
| D08 | Dec 5 | Record-level sync as future architecture candidate | DEFERRED; no migration approved |
| D09 | Dec 5 | Additional spending, production backend, signing and final release require founder approval | APPROVED |
| D10 | Dec 5 | Screen-by-screen founder approval; preserve all existing capabilities unless explicitly approved for change. Prior Package A simplified onboarding is exploration only. | APPROVED |
| D11 | Dec 5 | Screen 01: Living Signature / Living mode (refinement 04.2), four-second welcome animation. | DESIGN LOCKED; SOURCE STAGED; native acceptance pending |

## D11 — Screen 01 motion contract
- Preserve the exact backlot_v198_brand_mark vector geometry, original three gradients, Backlot wordmark and BUILT FOR CREATORS tagline. Midnight #0C0D11 base. Retain existing opt-in sound behavior, reduced-motion static 350 ms behavior and normal-launch versus widget/deep-link routing. Audio and handoff were not demonstrated in the browser preview; no redesign of either approved.
- Approved reference: inline Living Signature 04.2, Living intensity (distance/rotation/atmosphere/curve = 1). Four seconds total. Single persistent set of three panel paths and spine; no duplicate assembled mark crossfade, flash, snap or bounce. Quintic smoothstep p^3(10-15p+6p^2); panel entrances 100–1690, 300–1840, 510–2050 ms. Initial translations (-34,-31),(40,-6),(-30,36) in 108-unit vector coordinates; rotations -12,+10,-9 degrees; initial scales .77,.76,.80; curved paths with sinusoidal bend coefficients 11,-9,12. Panel opacity reaches 1 over 620 ms from respective start. Spine fades in 900–2210 ms. Composition and mark settle continuously, transient soft edge highlights, ambient blue/warm lighting follows motion, fades toward final hold. Wordmark 1680–2670 ms; tagline 2240–3100 ms; hold through 4000 ms. Exact final logo geometry/colors. Preview approximates font/rasterization; implementation must compare actual capture to approved design. No new asset or paid dependency.
- Acceptance: no visible alignment blink or frame discontinuity; readable settled brand; four-second normal sequence; reduced motion; optional sound failure cannot block startup; existing returning/first-launch and shortcut routing preserved; phone/tablet and performance checks on Android. Native timing, audio and frame pacing not yet tested. Founder subsequently explicitly authorized source staging for Screen 01 before moving to Screen 02. No build, release, stable promotion or unrelated changes authorized.
- Next screen: Account Choice, preserve existing three entry choices pending public configuration decision D05. Review current screen and propose refinements before approval. No proceeding past individual screen lock without founder agreement.

## D12 — Screen-by-screen staging
Founder approved design → scope-limited native source staging → verify commit and record remaining QA → next screen. Existing policy: consolidate build and test execution after approved staging, not every screen. Screen 01 uses exact existing vector panels and extracted spine, continuous graphics transforms, transient highlights and radial atmosphere, original typography, launch policy and audio preparation. Existing optional three-second sonic signature is intentionally unchanged; timing/audio perception remains an Android acceptance item. Browser reference was 360x780; native layout retains existing centered Compose typography and adapts ambient lighting to device size. Source-stage only; no Android compile, instrumentation, APK, live backend, or stable release.

No paid plans, live migrations, stable promotion or account deletion activation authorized.
