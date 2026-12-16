# V1 acceptance matrix
All untested unless explicitly referenced. Targets are proposed engineering/product criteria, not passing results.
| Gate | Evidence required |
|---|---|
| A01 baseline | exact signed APK identity; screen inventory; screenshots and journey logs; defect register; measured current task times |
| A02 first run | clean guest/local and returning user; no loop; first useful action <=60s; relevant permissions only |
| A03 capture | text <=10s, voice start <=2 interactions; no loss on cancellation, process interruption or invalid media |
| A04 project | routine create <=30s; resume <=2 interactions; durable linked idea, archive/edit/delete with confirmations |
| A05 workspace | one synthetic real-world project across brief, references, script, stages, outputs, recorded publication, learning; correct draft and canonical state; no false publication |
| A06 plan | calendar/weekly/Today source consistency, date/time boundaries, offline data, no duplicate projects |
| A07 reminders | Creator/Personal/challenge supported Voice/Alarm, Done/Snooze/Dismiss/follow-up, permission denial/revocation, reboot, keyguard, idle; actual device audio and notifications |
| A08 Personal | existing reminders, routines/groups/spaces/photos/challenges/progress retained and consistent |
| A09 design | approved representative layouts; actual UI comparison; phone/tablet, 1x/2x fonts, TalkBack, touch targets, insets, contrast, reduced motion, empty/loading/error |
| A10 data | upgrade existing stable -> candidate in disposable fixture, local integrity/draft persistence, backup disclosure accurate; no destructive production/owner test |
| A11 performance | record cold/warm startup, long-list/workspace responsiveness, memory, jank/crashes/ANRs on target hardware; thresholds set from baseline before design freeze |
| A12 security | manifest/SDK/dependency/network review, permission purpose, no exposed secrets, local-only public route audit including deep links/workers and account creation, accurate data safety |
| A13 build | frozen source, signed APK and applicable production AAB, package/version/hash/cert, targeted then regression results, device acceptance |
| A14 launch | Play eligibility, policy and listing verified; no P0/P1, documented P2/P3, rollback, founder go/no-go |
Previous #519 build/offline 13 methods PASS and #520 isolated SQL PASS; owner smoke normal. Not replacement for V1 full acceptance. Test affected paths after staged batches; full regression at frozen RC, no unnecessary identical rebuilds. Android core quality: https://developer.android.com/docs/quality-guidelines/core-app-quality .

## Dec 7 · D30–D32 fixed signed Lab evidence
- Exact app SHA-256 `89fcd04c6c6ee78dbd3779e7c3316ce74449e3bcaa08c41a5991752ffa2d00f7`: [signed full run](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47686895212), [real save/recovery](https://github.com/rayadinaveen98-ship-it/framebynavin-android/actions/runs/47692785671). 109 JVM and 41 Android instrumentation methods passed (includes all 77 originally staged). See ledger and founder handover for direct-route checks and environment limits.
- Physical phone/tablet, OEM alarms/lock screen, live G3 cloud/Drive/deletion and Play eligibility are not certified by this gate.

## Dec 16 · Phase 4 exact-pair plan staged, not passed
[Phase 4 acceptance ledger](PHASE4_ACCEPTANCE_LEDGER_20261216.md) records the approved refinements, baseline proof and planned exact-pair evidence for A01–A05 and A07–A13. Earlier verified baseline 49713980378 on 71738b91 is not a Phase 4 pass. Keep full-display and physical checks distinct from Compose-root emulator screenshots and audio behavior distinct from timing/mix policy tests. No release authorization or device acceptance recorded.

Source selection: Spark/Mira 480 px assets reviewed on dark and light fields. Original poses preserved; native alpha/decode and live routes must pass on the exact signed Lab pair.
