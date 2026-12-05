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
