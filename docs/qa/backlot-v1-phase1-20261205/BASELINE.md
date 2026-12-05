# Backlot V1 Phase 1 Android baseline

**Audit date** December 5, 2026 (IST)

**Delivery target** December 30, 2026

**Scope** Signed Lab baseline, using synthetic local guest data. Product management review precedes Phase 2.

The signed #519 Lab APK completed the offline Creator journey through all nine workflow stages, a local publication record, and a saved Learning reflection. I reopened the project after relaunch and verified its linked idea, completion state, publication, and reflection. All thirteen screen-register groups have runtime evidence or route-specific limits in the inventory. The highest-priority product findings concern invisible publication validation and contradictory restore instructions. Public release still needs a decision on account and backend scope, and founder confirmation of Play eligibility.

- [Screen inventory and verified navigation](SCREEN_INVENTORY.md)
- [Prioritized findings and reproductions](DEFECT_REGISTER.md)
- [Release dependencies, permissions and network review](RELEASE_DEPENDENCIES.md)
- [Screenshot index and checksums](SCREEN_EVIDENCE.md)

## Evidence labels

| Label | Meaning |
| --- | --- |
| **OBSERVED** | Seen in the running APK or captured from its accessibility hierarchy on this audit’s emulator. |
| **TESTED** | A defined interaction or check was executed and an outcome recorded. |
| **SOURCE-VERIFIED** | Confirmed in files at the pinned source revision or in GitHub Actions metadata. |
| **PROPOSED** | A follow-up or acceptance criterion for approval. |
| **UNKNOWN** | The environment, credentials or approved scope did not support a conclusion. |

## Repository and APK provenance

**SOURCE-VERIFIED** Read all 11 documents in `docs/product/v1-delivery/` at V1 branch head `24c57bb1f6f4430800679a79341033b3cf3558e7`. The signed #519 source was `22c1d889e9d392d2c3edc782270605ff0bc4ff60`. Both commits resolve to the same Android `app` tree, `dd341a15df0ca6d80e74d8c6ed55727dcdd21212`, and the Android Gradle inputs and workflow definitions are unchanged between those pins. The delivery document and backend-only delta is recorded in the release review. [V1 delivery documents](https://github.com/rayadinaveen98-ship-it/framebynavin-android/tree/24c57bb1f6f4430800679a79341033b3cf3558e7/docs/product/v1-delivery) · [#519 Actions run](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47459700847)

| Item | Verified value |
| --- | --- |
| Repository and branch | `rayadinaveen98-ship-it/framebynavin-android` · `stage/backlot-v1-dec30-20261205` |
| Actions artifact | Run `47459700847`, artifact `15908672789`, `G3-signed-inventory-offline-Lab-APK-pair` |
| Archive SHA-256 | `ffad1115dd6f98135d06ae50e8da150e0729414f90a73fab3b8e309c7303d67a` |
| Installed file | `app.apk`, 23,087,907 bytes. APK SHA-256 `35baca26bbbfc2e891043effdba1f914ea41fee0b1f637ff1c412a42bae7258c` matched before install and on the installed APK. |
| Package and version | `com.framebynavin.app.lab` · code `337` · name `2.28.7-premiere-cinematic-enhanced-02-lab` · min SDK 26 · target SDK 36 |
| Signature | `apksigner` verified v2 with one 2048-bit RSA signer. Certificate SHA-256 `f0ddec789172ec9f83a037a95b14e90293126f61936d8bab056d3a57e0d472a0` |

**TESTED** The starting folder was projectless. No usable SDK, ADB or emulator was found in the checked host paths. I staged official Android Platform Tools 37.0.3, Build Tools 36.0.0, Emulator 37.3.10.0 and the AOSP Android 16 x86_64 image in the audit workspace and verified WHPX acceleration. The SDK and emulated guest were isolated from the existing installation. Only the app APK from the artifact pair was installed. Gradle and GitHub Actions were not rerun.

**TESTED** The main run used a fresh Windows-hosted AVD, Android 16 API 36, AOSP build `BE2A.250530.026.D1`, 1080 × 2400 px at 420 dpi, gesture navigation and software graphics. Wi‑Fi and mobile data were disabled with airplane mode enabled before installation. A second fresh AVD on the same image, at the same phone geometry, reproduced clean permission prompts and captured empty Home before and after relaunch. I verified the installed APK hash on both. Compact and tablet-sized views used display overrides on the main AVD. The founder’s device, hosted databases and source code were outside the runtime test.

## First launch and returning use

**TESTED** Cold install showed the branded splash and a choice to create an account, sign in or continue locally. I opened both account entry screens and returned without supplying credentials. The local path selected Spark, then completed creator type, platform, production style, goal and optional reminder permissions. Android notification denial allowed the flow to proceed into Home. A cold relaunch returned to Home with the profile retained and without an onboarding loop.

**OBSERVED** The automatic tour did not start. **SOURCE-VERIFIED** Current code treats the tour as manual replay. **TESTED** Settings → Help & about → Show app tour advanced through Home, Ideas, Projects, Reminder Hub, Insights and Quick Actions, and Finish Tour returned to Home. The organized captures include the initially empty Home and returning Home. The first-use ≤60 s target remains **UNKNOWN** from this run because inspection pauses and account-screen branches interrupted a realistic onboarding timing.

## Creator journey and persistence

1. **TESTED** Ideas → New Idea → save `QA01 Paper Lantern` offline. Reopened its editor to add notes. Make a Project → Create Project opened the expanded Projects entry and kept the originating idea. After conversion, Ideas → Open Project reached the linked workspace.
2. **TESTED** Filled the creative brief, saved a research link at a reserved `example.invalid` address, linked a synthetic PNG from Android Downloads and added a production checklist item. Plan → Save & Script carried the project into Script Studio.
3. **TESTED** Wrote and selected a hook and title, entered narration and shot notes for a beat, marked it Ready, and saved. In Stage Desk I saved a task, note, decision, evidence at `00:03` and three links to shared material. Creative Board reopened the saved research, PNG link, beat, and evidence.
4. **TESTED** Advance through Idea, Research, Script, Record, Edit, Thumbnail and Upload while acknowledging stage warnings where shown. In Publish I used the selected script title, entered metadata, and completed the six review checks on the synthetic output. In Output Craft I logged a mock cut and moved it through Draft → Review → Approved.
5. **TESTED** Confirm Publication rejected an HTTP URL without visible feedback in the modal. A corrected HTTPS placeholder and synthetic note created one local history event. Save Publish Details persisted the record. The emulator stayed offline throughout.
6. **TESTED** Output Learning captured a manual reflection about the synthetic run. I approved Publish separately from the earlier publication record, and completed Promote, ending at 9/9. On a later relaunch the Ideas link reopened the completed workspace. The reopened state contained one recorded publication, one cut and one Learning reflection.
7. **TESTED** Idea search returned the exact synthetic title and an empty state for an unmatched query. I moved one disposable idea to Recently Deleted and restored it. An unsaved Idea capture disappeared after a deliberate force-stop and immediate reopen. Saved ideas and the linked project remained available. Android low-memory activity restoration was outside that interruption check.

## Planning, Personal OS and reminders

- **TESTED** Weekly Focus, Daily Brief and Calendar rendered the synthetic projects. Calendar exposed Agenda, Week and Month. A recurring weekly slot was saved with Auto Plan off. Focus started, paused and finished a local session without moving the project stage. An existing explicit widget action opened the Release Day / Quick Response form for inspection.
- **TESTED** Insights kept local creator progress visible offline. Connect YouTube displayed retry copy without establishing a connection. Activity Center exposed Needs Action, All and History. Spark returned an offline suggestion. The launcher advertised three Backlot widgets. I added Today Hub to the isolated launcher and its body opened Backlot Home.
- **TESTED** Personal My Day → New reminder saved daily `QA05 Desk Light Check`. I inspected Notification, Voice and Alarm choices, and captured the transition from denied notifications to granted notification and exact-alarm access. The daily notification was visible in Android’s shade and tapping Done produced a Personal history receipt. A real recovered Creator voice reminder appeared as a notification. Tapping Remind 10m produced a Creator Snoozed receipt and the hub’s Delayed count updated. The emulator ran headless with audio disabled.
- **TESTED** A synthetic group linked the daily reminder. In a Space I saved one progress log, one note and the synthetic PNG. I linked the same reminder there. The challenge editor created a strict, alerts-off 21-day fixture. A day note remained separate from completion until I explicitly marked today done.
- **TESTED** Settings, account and profile, notifications, planning, appearance, voice, companion, about and privacy were inspected. Backup & Recovery’s read-only coverage check verified the fixture photo and local records but reported zero challenges while My Day showed one saved challenge.
- **TESTED** A PNG selected in the encrypted-backup picker was rejected. The app temporarily entered an unwritten staging state. Its explicit discard-staging dialogue cleared that state, restored access to Recovery Copies, and the installed app’s synthetic records were visible afterward. The audit opened the local deletion and reset review screens and left the live record selections untouched.

## Measured performance and usability

| Test on the 411 dp phone profile | Samples | Median or result |
| --- | --- | --- |
| First installed launch, Android `am start -W` TotalTime | 1,027 ms | 1.03 s, n=1 |
| First installed launch on the second clean AVD | 1,972 ms | 1.97 s, n=1 on that AVD |
| Returning cold startup with populated fixtures, `am start -S -W` TotalTime | 1,177 · 1,435 · 1,337 ms | **1.34 s**, n=3 |
| Hot resume from launcher, `am start -W` TotalTime | 221 · 1,238 · 429 ms | **0.43 s**, n=3 |
| Text idea capture from Ideas with a short synthetic title | 7,898 · 8,107 ms | **8.00 s**, n=2 valid visible-row samples · 3 taps plus typing |
| Quick project creation with default deadline and reminder settings | 8,905 · 8,755 · 8,973 ms | **8.91 s**, n=3 · 4 actions including dismissing the keyboard, plus typing |
| Active project resume from Home’s Continue Work, directly into Publish | 3,156 · 3,620 · 3,511 ms | **3.51 s**, n=3 · 1 tap |
| Three scroll gestures on the 4-project list, one `gfxinfo` sample | 44 rendered frames, 42 janky, p50 113 ms, p95 150 ms | Software-rendered AVD sample. `meminfo` snapshot 77,043 KiB PSS and 218,928 KiB RSS. |

**TESTED** Launch times use Android’s reported activity timing. Interaction samples span the first tap through detection of the rendered destination or fixture label. The timing harness includes ADB transport, injected typing, settling waits on capture/create, and UIAutomator idle detection. A third idea saved successfully but scrolled outside the sampled viewport and was later found by search. Its 8,373 ms marker miss was excluded from time statistics. Valid automated samples fell within the provisional A03 ≤10 s capture and A04 ≤30 s project creation thresholds. The A04 ≤2-interaction resume target held on this path. Representative human timing, production frame performance and sustained long-list latency remain **UNKNOWN**. [V1 acceptance matrix](https://github.com/rayadinaveen98-ship-it/framebynavin-android/blob/24c57bb1f6f4430800679a79341033b3cf3558e7/docs/product/v1-delivery/ACCEPTANCE_MATRIX.md)

## Readability, accessibility, keyboard and layouts

| Configuration | Result |
| --- | --- |
| 411 dp phone, font 1.0, portrait | **TESTED** Dark and Light themes. Plan kept its footer above the visible keyboard. Edit Idea placed Cancel and Save in the system gesture area. Data & Privacy scrolled content under the status bar. The starting AVD required enabling the soft keyboard alongside host input before IME conclusions. |
| 320 dp compact phone, font 2.0, portrait | **TESTED** The Idea editor accepted two lines of synthetic text and saved after hiding the keyboard. With the IME open the field showed only a narrow strip above Save. Home and Ideas retained accessibility names for nav actions while visible text labels were suppressed. |
| 1,067 dp tablet-sized window, font 1.0, portrait | **TESTED** Home, Ideas, linked Workspace and Learning rendered. The completed project's canonical state and reflection reopened from the saved idea. |
| 1,200 × 800 dp tablet-sized window, font 1.0, landscape | **TESTED** Home, Plan, workspace hub, Personal and Settings could be entered. Wide views expanded content across the available space. Launcher3 displayed and pinned Today Hub at this geometry. |
| Semantics and navigation | **OBSERVED** Accessible names on sampled icon controls, day tiles and widget content. The phone Quick Actions parent measured 126 × 126 px, about 48 × 48 dp. Back key paths and one system-edge Back gesture were checked. **UNKNOWN** TalkBack reading order, full keyboard-only traversal, comprehensive contrast, reduced-motion behavior and physical tablet behavior. The AOSP image provided no TalkBack package or enabled accessibility service. |

## Evidence gaps and blocked areas

| Area | Status and reason |
| --- | --- |
| Live account entry, returning signed-in profile, Google OAuth, connected Insights catalog/detail/revenue and remote Calendar export | **UNKNOWN** Offline AOSP guest with no real account. First-run account screens, connection error, Calendar controls and source were inspected. |
| G1–G3 live cloud behavior, Drive authorization/schedules, remote deletion, connected passphrase removal, authenticated restore and rollback | **UNKNOWN** Hosted work remains on hold. The Lab’s local restore intake and invalid-input escape path were exercised. No valid restore, account deletion, wipe or upgrade was run. |
| Reminder certification | **UNKNOWN** Full-screen and audio playback, actual sound, physical lock screen, reboot, idle/Doze, exact timing, Dismiss reaction and permission revocation matrix. Notification delivery and selected receipt paths have emulator evidence. |
| Creator variants | **UNKNOWN** Actual recording/rendering, platform publishing, derivatives’ independent scripts, every template, full wizard final submission, permanent project deletion and archive execution. Quick creation, edit entry, selection, archive eligibility and cancelable confirmation were exercised. |
| Planning and widgets | **UNKNOWN** Enabled Auto Plan generation, release-burst creation, Google Calendar export, alternate widget activation and launcher compatibility outside this AOSP image. The Release Day entry was checked through its existing intent contract. |
| Accessibility, performance and installation | **UNKNOWN** TalkBack, switch access, all text-scale/orientation combinations, physical low-end performance, long-duration ANR/memory behavior, owner acceptance, and in-place signed stable upgrade with representative data. |
| Public release | **UNKNOWN** Signed standard AAB/Play-installed behavior, production package and signing, Play Console eligibility/testing tracks, release policies, Data safety declarations and founder go/no-go. [Release dependency audit](RELEASE_DEPENDENCIES.md) |

## Phase 2 recommendations

1. **PROPOSED** Make publication validation visible inside the active dialog and test invalid URL, invalid time, retry, save and reopen. Preserve the distinction between a publication record and stage approval.
2. **PROPOSED** Fix system-bar and IME insets on Edit Idea and Data & Privacy, and keep the active text caret visible at 320 dp and 200% font size. Use the existing captures as acceptance fixtures before broad layout changes.
3. **PROPOSED** Reconcile backup, restore and readiness copy against the selected configuration. Check archive format before creating a staged recovery state. Keep G1–G3 gates in place.
4. **PROPOSED** Prioritize the new Creator’s local entry, idea conversion handoff, and one-tap resume. Agree on the intended behavior of Back from Activity Center, and align “today” with the same calendar-day boundary across Home, Brief and Calendar.
5. **PROPOSED** Choose the public account and backend scope before any Phase 2 implementation. Finish the release gate on an actual signed candidate with physical reminder playback, upgrade, performance and accessibility checks.

The Phase 1 audit package is ready for product review. Public-release eligibility, founder decisions and device certification remain open.
