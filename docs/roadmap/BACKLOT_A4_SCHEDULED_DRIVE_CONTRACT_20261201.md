# A4 — Cloud sync and scheduled encrypted Drive: staged safety + proposed contract
Date: 2026-12-01. Branch: stage/backlot-first-launch-a1-privacy-20261201. No live deployment, API changes or schema migrations.

## A4a staged
- Preserve existing six-hour connected periodic worker, no guarantee of exact execution.
- Bind Creator-to-Personal automatic sync handoff to initiating user ID and validate inside fresh Personal session before local preparation/remote access.
- Check known Creator workspace ownership before voice preparation; wrong owner gets explicit conflict, no automatic voice protection/upload.
- Pause ordinary Creator sync/keep/restore entry points when combined recovery evidence exists.
- Disclose that legacy Drive copies are Creator JSON and not passphrase-encrypted unified archives. Existing manual routes remain; explicit conflict and legacy Drive paths require separate account-switch and recovery review.

## A4b proposed, not implemented
- Reuse canonical V341 unified archive; do not repurpose legacy plaintext JSON Drive format.
- Separate opt-in daily/weekly approximate WorkManager cadence with network and storage constraints; disabled by default. No exact clock promise, no background restore.
- Obtain least-scope Google authorization interactively, then attempt renewal via AuthorizationClient without UI in worker. Stop with reauthorization-required status if resolution needed. Verify authorized Google identity matches opted-in Backlot identity before transfer (token alone does not prove identity). Never put access tokens/passphrase in WorkManager input or logs.
- Proposed credential model: explicit consent for device-local Android Keystore-wrapped passphrase, recovery passphrase retained separately by user; no cloud escrow, no server refresh-token service. Explain device-lock/security tradeoff. No implementation before product/security approval.
- Encrypt locally, stream upload with bounded size, verify downloaded encrypted bytes/hash and archive authentication before recording success. Use unique immutable backups, per-account receipts, no automatic deletion until retention policy approved. Do not list/restore/delete another account's backup. Keep old Drive copies separate and clearly labeled.
- Sign-out/account change disables scheduled work and clears account-bound scheduling authorization; revoked permission, lost key, no space, offline, interruption and pending restore all fail closed. Existing UI may show only actual verified copy timestamps.
- Personal cloud coverage remains deliberately blocked for single-activity challenge records. Do not remove guard until versioned complete payload/restore tests. No full cloud protection claims.

## QA gates
Two physical devices, two disposable accounts, identity switch during consent/sync/upload, revoked OAuth, process restart, reboot, locked/unlocked device, storage limits, corrupted/truncated downloads, duplicate worker, sign-out and recovery journal. Verify no cross-account upload; no success before durable readback; no data loss. Compilation and tests deferred until founder-approved integration stage. No extra paid services proposed.
Google Identity docs: https://developer.android.com/identity/authorization

## A4b partial source staging — 2026-12-01
V383EncryptedDriveTransfer creates and authenticates a canonical encrypted archive locally, requires an independently account-bound transport, uploads a unique immutable copy, downloads with exact length/SHA-256 checks, authenticates the downloaded archive and returns an in-memory verified receipt only after the last identity check. V383DriveBinaryApi stages create-only resumable initiation and a single streamed PUT, fixed Google HTTPS upload location and disabled redirect following; no automatic continuation, retry ledger or live calls. V383DriveSchedulePolicy defines OFF/24h/168h cadence and fail-closed readiness. Fixtures cover cadence, blocked readiness and trusted upload locations. No production transport adapter, Keystore enrollment, persistent receipt/history, worker or settings activation exists yet. Legacy Drive flow is unchanged apart from coverage disclosure. Unit tests staged, not run. Require independent Google identity proof and generation fencing around network operations, explicit credential model approval and two-account QA before wiring.
Official API references: https://developers.google.com/workspace/drive/api/guides/manage-uploads ; https://developers.google.com/workspace/drive/api/guides/appdata ; https://developers.google.com/workspace/drive/api/reference/rest/v3/files/get

## A4c partial source staging — 2026-12-01
V384DriveBackupState stores account-hashed, device-local metadata under noBackupFilesDir using AtomicFile, bounded history (30), validated metadata and readback. Draft cadence is tied to the login generation and defaults to OFF after a transition; historical verification receipts are account-specific and are not claims of current remote availability. V383 transfer and receipt now require the initiating generation as well as user ID. V384DriveBackupPreferences is wired into Data & Privacy, clearly reports automatic uploads OFF and allows only draft frequency selection; the store's verified receipt writer has no production transfer caller yet. No credentials, key enrollment, actual schedule, OAuth request, background worker, remote backup list or deletion were added. Secure passphrase storage/locked-device tradeoff remains a founder decision. Existing app signing/backend unchanged. Runtime tests deferred; source review only. Before activation require generation-fenced authorization, explicit device-local key consent, cancel-on-transition worker, verified receipt wiring, and two-account device certification.
