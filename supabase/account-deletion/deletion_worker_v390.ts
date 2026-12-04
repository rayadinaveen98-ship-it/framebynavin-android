/**
 * A5d: bounded, dependency-injected worker. Not an endpoint or a deployed worker.
 * One claim processes ONE phase or ONE media batch. The persistent adapter is
 * responsible for database CAS, lease expiry, backend pinning and write fencing.
 */
import { DeletionBlocked } from "./deletion_core.ts";
import {
  type DeletionAuthority, type InventoryAdapter, requireInventory,
  removeReviewedAccountRows, removeAuthAfterVerifiedData, finalizeVerifiedDeletion,
} from "./deletion_inventory_v389.ts";

export const PHASES = ["fence", "media", "rows", "auth", "complete"] as const;
export type Phase = typeof PHASES[number];
export interface Claim {
  readonly authority: DeletionAuthority;
  readonly phase: Phase;
  readonly failures: number;
  readonly removedMedia: number;
}
export interface ObjectRef {
  readonly bucket: string;
  readonly path: string;
  /** From privileged Storage inventory, NOT from client metadata. */
  readonly ownerId: string | null;
}
export interface WorkerStore {
  /** Claim atomically, using database clock; return null if leased/not due/terminal. */
  claim(requestId: string, leaseMs: number): Promise<Claim | null>;
  /** Atomically validate owner, backend, stage, token and DB-clock expiration. */
  assertCurrent(claim: Claim): Promise<void>;
  /** CAS commits progress and releases lease in one transaction. */
  checkpoint(claim: Claim, next: Phase, removedMedia: number): Promise<void>;
  /** CAS increments failure count, releases lease, schedules backoff or support. */
  fail(claim: Claim, delayMs: number, needsSupport: boolean): Promise<void>;
}
export interface WorkerActions extends InventoryAdapter {
  /** Must serialize with in-flight writes and cover DB/RPC, Storage and privileged writers. */
  establishFence(claim: Claim): Promise<void>;
  /** All owned + namespace objects from approved inventory; no shifting offsets. */
  listMedia(claim: Claim, limit: number): Promise<ObjectRef[]>;
  /** Exact reviewed objects only. Adapter verifies lease and ownership at mutation. */
  removeMedia(claim: Claim, objects: readonly ObjectRef[]): Promise<void>;
}

const ID = /^[A-Za-z0-9_-]{12,100}$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const BATCH = 100;
const MAX_MEDIA = 10000;
const MAX_FAILURES = 5;

function validateClaim(claim: Claim, requestId: string, backendId: string) {
  const a = claim.authority;
  if (a.requestId !== requestId || a.backendId !== backendId || !UUID.test(a.userId) ||
      !ID.test(a.leaseToken) || !PHASES.includes(claim.phase) ||
      !Number.isSafeInteger(claim.failures) || claim.failures < 0 || claim.failures >= MAX_FAILURES ||
      !Number.isSafeInteger(claim.removedMedia) || claim.removedMedia < 0 ||
      claim.removedMedia > MAX_MEDIA) throw new DeletionBlocked("Invalid claim");
}

function validateMedia(claim: Claim, objects: readonly ObjectRef[], buckets: ReadonlySet<string>) {
  if (objects.length > BATCH || claim.removedMedia + objects.length > MAX_MEDIA ||
      new Set(objects.map(o => JSON.stringify([o.bucket, o.path]))).size !== objects.length) {
    throw new DeletionBlocked("Unsafe media batch");
  }
  for (const o of objects) {
    const parts = o.path.split("/");
    // Require namespace ownership AND no conflicting Storage owner. Unknown
    // namespaces, including owned objects outside this prefix, need support.
    if (!buckets.has(o.bucket) || parts.length < 2 || parts[0] !== claim.authority.userId ||
        (o.ownerId !== null && o.ownerId !== claim.authority.userId) ||
        parts.some(p => !/^[A-Za-z0-9._-]{1,160}$/.test(p) || p === "." || p === "..")) {
      throw new DeletionBlocked("Unreviewed or conflicting media ownership");
    }
  }
}

/** No production call site. Backend ID and bucket allowlist come from server configuration. */
export async function processOnePhase(
  requestId: string, backendId: string, approvedBuckets: ReadonlySet<string>,
  store: WorkerStore, actions: WorkerActions,
): Promise<"not_claimed" | "progress" | "completed" | "retry_wait" | "needs_support"> {
  if (!ID.test(requestId) || !/^[a-z0-9]{20}$/.test(backendId)) throw new DeletionBlocked("Invalid target");
  const claim = await store.claim(requestId, 120000);
  if (!claim) return "not_claimed";
  validateClaim(claim, requestId, backendId);
  await store.assertCurrent(claim);
  const a = claim.authority;
  try {
    switch (claim.phase) {
      case "fence":
        await actions.establishFence(claim);
        requireInventory(a, await actions.inspect(a), false);
        await store.checkpoint(claim, "media", claim.removedMedia);
        return "progress";
      case "media": {
        const before = await actions.inspect(a);
        requireInventory(a, before, false);
        const batch = await actions.listMedia(claim, BATCH);
        validateMedia(claim, batch, approvedBuckets);
        if (batch.length === 0) {
          if (before.ownedStorageObjects !== 0 || before.accountNamespaceObjects !== 0) {
            throw new DeletionBlocked("Media inventory and list disagree");
          }
          await store.checkpoint(claim, "rows", claim.removedMedia);
        } else {
          await store.assertCurrent(claim);
          await actions.removeMedia(claim, batch);
          // Removal is idempotent. If checkpoint fails, next claim must enumerate
          // again; never reuse the previous batch or report success.
          await store.checkpoint(claim, "media", claim.removedMedia + batch.length);
        }
        return "progress";
      }
      case "rows":
        await removeReviewedAccountRows(a, actions);
        await store.checkpoint(claim, "auth", claim.removedMedia);
        return "progress";
      case "auth":
        await removeAuthAfterVerifiedData(a, actions);
        await store.checkpoint(claim, "complete", claim.removedMedia);
        return "progress";
      case "complete":
        // completeVerified MUST perform terminal CAS atomically in its adapter.
        await finalizeVerifiedDeletion(a, actions);
        return "completed";
    }
  } catch {
    // A stale lease must not alter state owned by the next worker. If the
    // adapter rejects this assertion/CAS, propagate instead of reporting retry.
    await store.assertCurrent(claim);
    const needsSupport = claim.failures + 1 >= MAX_FAILURES;
    await store.fail(claim, Math.min(3600000, 30000 * 2 ** claim.failures), needsSupport);
    return needsSupport ? "needs_support" : "retry_wait";
  }
}
