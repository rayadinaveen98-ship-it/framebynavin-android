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
