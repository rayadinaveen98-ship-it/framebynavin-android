# Native Creator visual audit — December 14, 2026

Status: PARTIAL. Source of truth D17 in DECISION_LOG.md; A09 remains open. This is a visual review of actual Android content, not prototype approval or physical-device certification.

## Evidence

Accepted functional app SHA-256 82d31b2f96e1a80bac06386e7108988f022900169a2510c0b56a47910677e97b; visual collection run 49214406716, artifact 16719288624. Both continuous native journeys passed. Thirteen usable captures; publication-confirmation.png shows underlying Publish Studio instead of dialog and is excluded from visual acceptance. Most captures 1080×2400; saved learning 1080×2146, incorrect confirmation 840×1068. These are native Compose content captures, not complete device screenshots.

## B09 / palette drift — measured baseline

Exact RGB pixel counts from original PNGs (not the resized contact sheet). Lavender background #4A4458, lavender text #E8DEF8.

| Capture | Background pixels | Text pixels |
|---|---:|---:|
| creative-brief | 25390 | 581 |
| research-sources | 47274 | 1618 |
| research-observations | 55212 | 2211 |
| script-write | 17614 | 629 |
| output-craft | 43936 | 2034 |
| output-saved-cut | 43936 | 2034 |
| publish-studio | 40086 | 2034 |

Other six usable captures have zero exact pixels of both colors. Small other purple-toned pixels in Preparation tabs may be separate Material defaults; inspect visually rather than claim global absence from these two colors alone. The large contiguous selected-chip fills are the confirmed defect. Correction d6e7e4dac41168c3f0cd889f8126f0b0b9b225c3 scopes Material3 secondary container/on-container to semantic warm tokens. Pending build 49219817761. Compare exact-color counts and visually confirm selected states remain clearly distinct on all seven captures; do not require arbitrary exact matches from antialiasing or resized frames. No claim of full palette correction until new evidence inspected.

## Contrast observations

Using WCAG relative luminance formula on exact screenshot RGB colors, rounded to 2 decimals (pair calculations, not a comprehensive UI accessibility test):
- White #FFFFFF on action red #E94A45: 3.80:1; ivory #F4F0E8 on red: 3.34:1. Both below 4.5:1 for ordinary small text. Several captured red CTAs show small light labels (Brief, Research, Script, Preparation, Publish, Hub). Verify actual label foreground and component states before choosing correction.
- Existing canvas #070707 on red: 5.30:1. Potential remedy preserving existing red background: dark semantic action label. Alternative: darker red for light text, but that alters the approved visible accent. Proposed only; evaluate native readability and visual character before staging.
- Muted text #938E86 on elevated #171717: 5.51:1. Numeric contrast is adequate for ordinary text for this pair; very small 10–11sp text and density still merit reading/scaling review.
- Gold #D2AE67 on illustrative warm composite #2F291E: 6.86:1. Actual composited theme color pending new capture.

## Screen findings and next decisions

| Screen group | Finding | Required review |
|---|---|---|
| Hub | clear current-step hierarchy, red continuation | secondary copy size, discoverability below fold |
| Brief / Research | clear editor and pinned save, visible purple chips | selection correction, compact horizontal tabs, readable helper copy |
| Script | clear Write/Structure/Review, paired footer | long primary label at large font/compact width |
| Preparation | coherent title, cards and tabs | preserve saved vs editable distinction; tab contrast; stage save reachability |
| Output Craft | separate output and cut history, purple chip | long form primary action reachability; earlier-draft action prominence |
| Publish | explicit details save and output identity | selected-chip correction, confirm-dialog capture, accessible required checks |
| Learning | persistent Record Learning footer, saved entry visible | keyboard/large text, reflection density and contrast |

Do not redraw approved layouts or replace semantic tokens wholesale. After palette gate, prioritize confirmed contrast/readability, then measured action accessibility, then screen-specific density. Native full-display status/nav bars, keyboard, 1x/2x fonts, TalkBack, physical phone/tablet, motion, companion artwork and complete idea-entry acceptance remain open. No approval or release inferred from this review.

## Reproduce exact-color measurements

Read runtime zip using Python Pillow and NumPy. For each original screens/**.png convert RGB, count `np.all(np.asarray(image) == (74,68,88), axis=2).sum()` and repeat with (232,222,248). Compare same scene and dimensions across signed builds. Retain image inspection as the authority; pixel presence alone cannot establish UI correctness.

## Dec 14 — Verified palette refinement and next scoped increment
Signed gate 49219817761: build 151418644476 and all three targeted runtime groups (151438912441, 151438912483, 151438912523) passed. Signed pair 16723495937; visual artifact 16722049542. Retrieved original PNGs and compared RGB counts: both legacy lavender colors #4A4458/#E8DEF8 are zero across all fourteen files. Warm #2F291E replaces the selected fills in all seven previously affected captures (25390,47277,55212,17614,43936,43936,40092 exact pixels in Brief, Sources, Observations, Script, Craft, saved cut, Publish respectively). Visually confirmed warm gold selections on those seven. Other usable frames remain coherent. Publication confirmation still captures underlying content, excluded from dialog visual acceptance. Selection drift accepted within observed scope, not full A09 certification.
Next increment staged: 8662ddf49b26f37269b36cee10296d74f6b5db47 sets local workspace primary/onPrimary to semantic RecRed/CinemaBlack (preserves approved red fill; theoretical contrast 5.30:1 on observed colors vs 3.80:1 white). This intentionally changes enabled primary action foreground, other local primary consumers may also be affected; inspect native render and retain disabled/read-only distinction. 351819782eeec88675f426127f48352190c8f4cf enlarges meaningful Learning input/saved labels to 12sp, recorded value 14sp/20sp line height, historical retention note 12sp. No other typography, screen geometry, workflow or storage changes. The new contrast and type changes are implementation choices within approved palette, not verified fixes until signed runtime and images. Gate c912769cafe587ffbb13846398374a0bf63d0261 run 49229352666 in_progress. Remaining action reachability, other typography, dialog, full-display and physical-device acceptance open.

## Dec 14 — Contrast/readability gate infrastructure recovery
Run 49229352666 attempt 1 build job 151449356738 stopped during dependency resolution before compiling the new source or running JVM tests; Maven Central HTTP 429 on existing Kotlin/KSP plugin artifacts across all three bounded attempts. Runtime skipped. Build diagnostics artifact 16724825831. GitHub accepted rerun of failed jobs on the same pinned source, with no source/dependency/version modifications. Prior palette-verified signed app (run 49219817761, artifact 16723495937, SHA-256 6a0beeec4eb1a01c0f7b35b813eb810bf1b8500798c91a5666250da7731c3c75) remains latest verified candidate. Contrast and Learning typography changes remain unverified; do not count earlier passes as evidence for these changes. No parallel build or further production changes. If repeated infrastructure failure persists, review trusted repository/cache recovery rather than introducing unrelated app changes.

## Dec 14 IST — Repeated dependency rate limit; cache-first CI recovery
Run 49229352666 attempt 2 build 151504955311 again failed before compilation, runtime skipped. All three bounded online attempts hit Maven Central HTTP 429 for Kotlin/KSP artifacts despite Gradle successfully restoring an existing cache. Diagnostics artifact 16732086460. Do not change the approved UI or dependency versions to work around infrastructure. CI-only correction 6eeb7042254da676cb0a0f5b379f6af8e0df67bc: try the trusted Gradle cache in offline mode first for JVM, instrumentation compilation, and packaging; only fall back to bounded online retries on dependency-resolution failures, preserve compiler/test failure gating; enable ordinary Gradle Actions cache writes on staging for future runs. No unofficial mirrors, repository URL changes, TLS bypass, new services, or application/test source changes. New workflow run 49315145998 in_progress. Cache completeness and recovery unverified until run completes. Previous palette-verified candidate remains latest accepted; contrast/type changes not certified. All acceptance thresholds, signer/hash checks, runtime suites, Phase 3 target and release gates unchanged. If offline cache lacks dependencies and online resolution remains rate-limited, classify infrastructure blocked and consider an existing authorized local build environment with trusted cache; no repeated blind reruns.

## Dec 15 — Contrast/readability accepted in observed scope; Stage Work action placement
Cache-first recovery gate 49315145998 passed build 151742995791, 144 JVM across 25 suites, Android compile/package and all three targeted runtime groups (151772325956, 151772325976, 151772326249). Signed pair artifact 16771742901, app SHA-256 4a58083a7898bc50fa17a6df9400b999dec9dcb8b61de276c13c6280c7fcf799; test SHA 851a2763e7bcd9b9fff7606169fb226dafaa1e73c28a2cdecceed830c3315e3f. Build evidence 16771987598, native runtime 16772488147, Learning recovery 16771782916, visual runtime 16774262735. Cache-first workflow succeeded overall; offline-only success is not asserted. Downloaded and inspected fourteen native images; thirteen usable content captures. Dark foreground on unchanged red actions visibly present in Brief, Sources, Observations, Script, Preparation Tasks, Hub, Publish. Gold selections retained, old #4A4458 pixel count zero across fourteen files. Learning larger labels and recorded reflection visible; enabled Learning action not captured, no blanket contrast or accessibility certification. Publication confirmation image still shows underlying Publish content and is rejected for dialog appearance. This is latest verified candidate, not promoted stable or release RC.
Stage Work screenshot shows no save action in the initial viewport; source confirms it was at end of long scroll. Staged scoped layout correction 4793482ebece8306bfff3ce2c07f2842c7e2b2b6: move existing save and draft status to an adaptive persistent footer, scroll content independently. Keep callback, snapshot dispatch, guards (unsaved, pending input, research navigation, dispatch), review checkbox, draft journal, closed-reader behavior and navigation unchanged. No new feature. Updated existing test click placement b97b896236b30b2096d8f3ec21fff130a4be0bb4 and 684c699bbd19ec77b1757638ad44b5e7cd77d4f5; harness 354e36dd51ebbc274cf8b1333977a9302a29a624 adds four targeted methods for stage save, recreation recovery, conflict retention, closed reader. Signed gate f3be081490944e73afc40107e246c549cffa0366 run 49538209715 in_progress. Existing three runtime groups and 144 JVM retained. Footer implementation pending compile/runtime/image acceptance, keyboard/large font and actual phone/tablet still required. Other existing tests using scroll-to-save may need adapting if found; do not weaken data-safety assertions. Output Craft action reachability and complete idea-entry acceptance remain open. Dec 18 Phase 3 and Dec 30 release targets unchanged, conditional on remaining gates; no backend, dependency, paid service, stable branch or scope changes.
