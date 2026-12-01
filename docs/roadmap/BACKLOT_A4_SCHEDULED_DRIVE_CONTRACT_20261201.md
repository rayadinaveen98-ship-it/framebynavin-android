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
