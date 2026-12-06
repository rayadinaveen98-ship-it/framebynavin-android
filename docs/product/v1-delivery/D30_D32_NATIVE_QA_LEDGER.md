# Backlot D30–D32 native engineering ledger

## 2026-12-06 · Stage A / B
- Scope: [founder mission](https://chatgpt.com/dots?message_id=Sentinel_4a0311422a348191b51d503c0c8ce279), consolidated native Creator OS baseline and signed isolated Lab candidate. D33 prototype approved; no D33 native work. No stable/main promotion, schema/hosted or G3 change, customer data, or paid capacity.
- Starting active source `b91a35997a984b7866fec810b02d659bfa9b3ec7`; stable observed `28a7000159554f254ab1ecc1aecc7792a1385ac2`. Read the delivery roadmap/status/decisions, acceptance, issue and design docs, plus the D30–D33 specifications.
- [Failed job](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47650699965/job/146085826049): `:app:compileDebugKotlin` stopped after 52m28s with Java heap exhaustion at 5 GiB in-process. This is not a source diagnostic or a pass. Earlier successful signed Lab build on standard runner showed ~15 GiB and 8 GiB dedicated Kotlin daemon, 2 GiB Gradle, one worker.
- [Retry run 47656237761](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47656237761), exact workflow checkout `41916683405c65690fa4a33c2f9184d79a31c89c`. Compile-only Debug Kotlin Lab, same Gradle/JDK, standard ubuntu-24.04. Logs actual host and cgroup capacity; separates 2 GiB Gradle/8 GiB Kotlin and single worker, no Gradle parallel. Guards unchanged app/build config/backend and Lab package. Retry in progress; no APK, no new compile pass or test result. When complete, read full first failure or genuine diagnostics before fixing. Do not repeat the in-process retry.
- Test discovery started: nine new targeted JVM classes and D32ScriptJournalTest are in source, alongside existing changed JVM/UI and capture/idea fixtures. Reconcile delivery record of 77 with exact method identities before reporting coverage; preserve older verified Opening Act evidence separately. After compile, run scoped JVM then instrumentation gates; compile and package the exact signed Lab variant for the integrated runtime suite. No actor should call source-staged tests executed.

## Exact planned D30–D32 test inventory
Source declarations and the delivery history corroborate **77 staged methods: 70 JVM and 7 instrumentation**, not results.

| Scope | JVM | Instrumentation |
|---|---|---|
| D30 Creative Brief | AdaptiveCreativeBriefTest (5), ProjectWorkflowEditPolicyTest (6), 2 newly added deadline/reminder cases in V171ProjectEditSafetyTest | 3 V185IdeaProjectConversionTest cases: explicit intent survives interruption/retry, omitted intent keeps legacy workflow, mismatched explicit identity cannot create a project |
| D31 Research | AdaptiveResearchGuidanceTest (5), ResearchDeskPolicyTest (17) | None in the recorded D31 inventory; add or report integrated Android scenarios separately |
| D32 Script | WritingStudioPolicyTest (14), WritingFocusPolicyTest (6), WritingReviewPolicyTest (5), WritingContextPolicyTest (6), ScriptEditorSessionTest (4) | D32ScriptJournalTest (4) |

Running full V171/V185 classes will also include earlier methods. Report staged scope separately from additional regressions; do not double-count. Additional affected Android coverage in V184QuickCaptureDraftTest, P6HomeContinuityUiTest, P10JRealFirstRunNavigationUiTest and existing integrated workspace/recovery fixtures is outside the 77. Review actual sources and exact runtime method selectors; list missing new full journey/creator-mode coverage explicitly.

## Stage A: artifact-resolution diagnostic
- Run 47656237761 confirmed 15 GiB host memory and passed source/Lab/memory checks. Gradle stopped before Kotlin in 21 seconds: could not resolve KSP plugin marker 2.1.20-2.0.1 in configured repositories, despite previous completed KSP processing on exact app/build source. Build action reported a restored cache. Do not treat the cache as a proven cause yet, or the run as a new memory verdict.
- Workflow-only retry `421038fa10de48fed754d2a9364a7e60bd854485` bypasses restored Gradle caches, refreshes unchanged dependency coordinates, probes the exact official marker endpoints, and requests Gradle resolution diagnostics. Retains the dedicated compiler strategy, source guard, same standard runner and compile-only scope; no plugin version/repository/app/backend change.

## 2026-12-06 14:10 UTC · Lab Kotlin compile passed
- [Run 47656448743, job 146103859969](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47656448743/job/146103859969): clean-cache Debug Lab application Kotlin compiled successfully in 23m10s (checkout `421038fa10de48fed754d2a9364a7e60bd854485`; app/build/backend guarded byte-identical to starting source). Kotlin daemon 8 GiB / Gradle 2 GiB on the existing standard runner. No app or dependency change was needed. Prior plugin fetch failure did not recur; its underlying cause was not proven.
- [Run 47659243115](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47659243115), checkout `bec9a28b937b9b0e6e324ec496544989f033b3a4`: same source, signed PersonalStable Lab compile and scoped JVM regression, then Android test Kotlin and signing/packaging only if prior gates pass. The workflow records XML, test selectors, and matching app/test certificate and artifact SHA-256. As of this checkpoint it was running; new tests, exact signed pair and runtime were not yet verified.
