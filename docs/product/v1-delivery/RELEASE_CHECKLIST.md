# V1 release checklist — open
Deadline Dec 30 2026 for launch-ready Lab, actual publication conditional.
Verified source: compileSdk/targetSdk 36, minSdk 26, version code 337, Lab com.framebynavin.app.lab vs standard com.framebynavin.app. Production signing/Play package not approved. Manifest requests internet, notifications, audio, calendar read/write, exact alarm, reboot, full-screen intents, vibration, wake lock and media foreground service. Review actual merged release manifest and current Play policies.
- [ ] Founder Play Console screenshot/status: existing account? personal/organization, creation date or production-access eligibility, app registration/package, test track status. Do not share credentials.
- [ ] If applicable recruit >=12 continuously opted-in closed testers for >=14 days before production access request. No assumption of approval by Dec 30.
- [ ] Decide local-first public flavor in principle vs connected; inspect all account creation/OAuth/API/SDK/deep link/worker surfaces, including existing remote behavior; preserve separate Lab installation; no backend switch without approval.
- [ ] If app accounts offered, compliant in-app and external deletion path before release. If none, confirm actually no app account creation and data collection accurately declared. No hiding controls to circumvent policy.
- [ ] Official privacy policy, support contact, Data safety, permissions declarations, target API/SDK requirements and full-screen eligibility reviewed at submission.
- [ ] Signed AAB with private upload key/Play signing, distinct package and version strategy, no secrets in repo; real Play-installed testing when applicable.
- [ ] Real screenshots, feature graphic, icon, truthful descriptions, release notes; accessibility/device support checked.
- [ ] External tester feedback, defect resolution, final acceptance matrix, rollback and monitoring plan; founder authorization.
- [ ] If external eligibility incomplete, deliver signed Lab RC with public launch BLOCKED and exact remaining prerequisites.
Official refs checked 2026-12-05: https://support.google.com/googleplay/android-developer/answer/14151465 ; https://support.google.com/googleplay/android-developer/answer/13327111 ; https://developer.android.com/docs/quality-guidelines/core-app-quality .
