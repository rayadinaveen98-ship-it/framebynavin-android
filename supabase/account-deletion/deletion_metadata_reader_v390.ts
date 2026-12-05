/**
 * Review-only reader for one exact leased job's deletion metadata.
 * A recorded fence is not proof of a live writer fence. This reader cannot
 * authorize cleanup, remove an Auth identity, or issue a completion receipt.
 */
import { DeletionBlocked } from "./deletion_core.ts";
import { PHASES, type Claim } from "./deletion_worker_v390.ts";
import type { WorkerLeaseSql } from "./deletion_worker_store_v390.ts";

const INSPECT = "select * from backlot_deletion_private.inspect_job_metadata($1,$2,$3,$4,$5)";
const BACKEND = /^[a-z0-9]{20}$/;
const REQUEST = /^[A-Za-z0-9_-]{12,100}$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const COUNTS = [
  "archive_heads", "personal_prior_heads", "personal_heads", "creator_heads",
  "creator_snapshots", "creator_profiles", "owned_storage_objects", "namespaced_storage_objects",
] as const;
type CountField = typeof COUNTS[number];
export interface ReviewedDeletionMetadata {
  readonly observedFenceMarker: boolean;
  readonly authPresent: boolean;
  readonly counts: Readonly<Record<CountField, number>>;
}

function invalid(): never {
  throw new DeletionBlocked("Deletion metadata unavailable or invalid");
}

function count(raw: unknown): number {
  // PostgreSQL int8 often arrives as canonical decimal text or a bigint.
  // Never coerce null, a malformed string, or an unsafe integer to zero.
  const n = typeof raw === "bigint" ||
      (typeof raw === "string" && /^(?:0|[1-9][0-9]{0,15})$/.test(raw) && raw.trim() === raw)
    ? Number(raw)
    : raw;
  if (typeof n !== "number" || !Number.isSafeInteger(n) || n < 0) invalid();
  return n;
}

export class V390DeletionMetadataReader {
  constructor(private readonly backendId: string, private readonly sql: WorkerLeaseSql) {
    if (!BACKEND.test(backendId)) invalid();
  }

  async observe(claim: Claim): Promise<ReviewedDeletionMetadata> {
    const { requestId, backendId, userId, leaseToken } = claim.authority;
    const phase = claim.phase;
    if (backendId !== this.backendId || !REQUEST.test(requestId) || !UUID.test(userId) ||
        !UUID.test(leaseToken) || !PHASES.includes(phase)) invalid();
    const rows = await this.sql.queryRows(INSPECT, [backendId, requestId, userId, leaseToken, phase]);
    if (rows.length !== 1) invalid();
    const row = rows[0];
    if (!row || row.owner_id !== userId || row.backend_id !== backendId ||
        typeof row.fence_recorded !== "boolean" || typeof row.auth_present !== "boolean") invalid();
    const counts = {} as Record<CountField, number>;
    for (const field of COUNTS) {
      if (!Object.hasOwn(row, field)) invalid();
      counts[field] = count(row[field]);
    }
    return Object.freeze({
      observedFenceMarker: row.fence_recorded,
      authPresent: row.auth_present,
      counts: Object.freeze(counts),
    });
  }
}
