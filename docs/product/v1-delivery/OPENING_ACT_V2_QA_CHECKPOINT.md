# Opening Act V2 Lab QA checkpoint

- Authorized app and backend source: `stage/backlot-v1-dec30-20261205` at `c86d954f5be04c0568a6d6c8683f497f6605b962`; descendant of signed G3 #519, with held G3 unchanged by this QA overlay.
- Founder approved the full 12-stage Opening Act; staged display and routes are not proof of runtime success. Original Director's Cut UI, logo, companion and Home remain the visual baseline.
- This QA overlay adds a runner only. Separate emulator groups use one exact signed Lab pair, with air-gapped runtime, isolated synthetic fixtures, per-case logs and optional post-test screenshots. No APK yet at initial checkpoint.
- Pending in addition to automated evidence: real authorized Google credential flows (not run offline), any unexercised relaunch/route, visual or accessibility scenario, and real founder phone/tablet acceptance. Actual data must not be used and held hosted G3 must not be enabled.
- If a stage fails, inspect the actual first failure, preserve unaffected evidence, fix only the smallest source or runner scope needed, and rerun affected groups. Never call this a stable or public release.


## Verified dispatch
[Draft #521](https://github.com/rayadinaveen98-ship-it/framebynavin-android/pull/521), [run 47556660807](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47556660807), checkout `3db1b326889e500604aa68fdf116c03772f5862c`, build job 145788358243. Exact source-tree/Lab guard passed and Gradle signed-task preflight was active at initial observation. No signed artifact or completed test result yet. Initial suite includes eight Opening Act targeted JVM classes, one retained G3 JVM class, six Opening Act emulator scenarios, six Creator/reminder emulator scenarios, and the previously verified 13 G3 offline emulator scenarios on the new pair. Matrix jobs can fail independently; do not claim full acceptance from partial passes.

## Follow-up evidence to reconcile before handover
Source contains targeted `P4AccountEntryPolicyTest`, `V149LaunchPolicyTest`, `V151LaunchGateTest` for account/launch routing; `V145ProjectPulseDeepLinkTest` and `V2273WidgetMigrationUiTest` for widget/notification route signals. Determine whether evidence already exists or exercise applicable checks on the same signed pair. The initial offline matrix is deliberately not a real Google OAuth test. Explicitly distinguish policy-level reduced motion and account routing from actual device/native UI behavior. For real phone/tablet acceptance use the Lab build with test data; don't alter normal user data, uninstall stable, or activate held G3.


## 19:10 UTC checkpoint
PR #521 still points to the frozen QA commit; authoritative staging still points to `c86d954f5be04c0568a6d6c8683f497f6605b962`. The configured signed-task preflight passed. App/instrumentation Kotlin compilation is running, with no package or test claim. Do not restart or edit the frozen PR for a documentation change.

Reconciled coverage for candidate follow-up: `P4AccountEntryPolicyTest` covers sign-in vs sign-up and completed local/Google profiles without requiring live credentials. `V149LaunchPolicyTest` and `V151LaunchGateTest` cover normal/repeated launches, external launch skips and setup gating at the policy level. Existing `V145ProjectPulseDeepLinkTest` is an exact Project intent route check, while `V2273WidgetMigrationUiTest` is a widget settings preview/disabled state check, not full launcher activation. Use these distinctions instead of grouping all cases under “passed” once the first APK is available. No app changes.


## Compile failure 1 and scoped correction
[Run 47556660807](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47556660807), exact job 145788358243 and failure evidence 15949230272. Preflight passed; :app:compilePersonalStableKotlin failed at `app/src/main/java/com/framebynavin/app/ui/P5LivingStudioContent.kt:159`, unresolved `WELCOME`. JVM, package and emulator were skipped; no APK was produced. Source audit found that `WELCOME` is already an enum case of `P5CompanionPose`, used by the same composable and policy. QA-branch correction `08eab0581f5ad91dc815e01e7aeef17266268c07` changes that one qualifier; expected behavior is still return to the existing welcome pose after the timed thinking preview. No timing, artwork, data, backend or feature changes. Authoritative staging was still `c86d954f5be04c0568a6d6c8683f497f6605b962` and was not written.

The retry QA checkout is `e4f207123a12bb5424169472022ef087759e0e58`, same draft #521. It includes the exact patched app-tree preflight and still pins an unchanged Supabase tree to original staging. Added three existing account/launch policy classes during the now-required recompilation (12 total JVM classes). Emulator groups unchanged. No new pass claimed until exact job logs; do not repeat a job merely because it was queued. Preserve the first failure evidence.

### 20:10 UTC checkpoint

- Run [47560862713](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47560862713) passed source/Lab guard, signing-task preflight, and app and instrumentation Kotlin compilation. Gradle's targeted JVM task returned success, but the workflow failed immediately afterwards while collecting evidence. `V149LaunchPolicyTest.kt` declares `V151LaunchPolicyTest`, so the filter and requested XML used a nonexistent JVM class name; this run does not establish that every intended suite executed. Evidence artifact: `15950447389`; packaging and emulator matrix never ran.
- QA-only workflow retry checkout `8072a9dc12d8789a732dbc89d15543fc604baa4f` corrects both references to the declaration. It retains every JVM suite and XML gate and preserves the already-compiled app tree byte-for-byte. No staging, stable, or backend change. Await the new exact run and confirm complete evidence before delivery.

### 20:40 UTC checkpoint

- [Run 47563996259](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47563996259), build job `145811495396`: source and Lab guards, app and instrumentation compilation, and the targeted JVM task including all 12 required XML files passed. Exact test count awaits the uploaded reports. Packaging/vital lint was still running and there was no uploaded artifact or emulator result yet.
- Cover remaining matrix gaps without disturbing the candidate or calling policy-level assertions runtime coverage. Prioritize clean and returning relaunch, local setup interruption and persistence, reduced-motion behavior, and widget/notification routing on an offline emulator. Tour replay and completion are distinct from the current six-segment/exit assertions. Ideal acceptance evidence includes in-flow captures rather than relying on post-test screenshots. Real account authentication, physical Android layouts and visual review remain separate. Preserve the verified candidate bytes for additional test-only jobs wherever possible.
