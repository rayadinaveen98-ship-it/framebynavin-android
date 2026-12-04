/**
 * A5c source-only inventory and destructive-operation guard.
 * No service credentials, network requests, SQL, or deployment.
 * A production adapter must independently attest the selected backend's complete
 * inventory, verify row/storage fences and enforce the lease at its mutation boundary.
 */
import { DeletionBlocked } from "./deletion_core.ts";

// Required target inventory for coordinated cloud cutover. Missing newly
// proposed tables are blockers, never evidence of zero rows. This remains
// a non-deployed contract; a live adapter must use exact schema-qualified
// allowlisted SQL, never client-supplied table names.
export const ACCOUNT_TABLES = [
  "personal_archive_v2_heads",
  "backlot_sync_private.personal_prior_heads",
  "personal_sync_heads",
  "creator_sync_heads",
  "creator_sync_snapshots",
  "creator_profiles",
] as const;
export type AccountTable = typeof ACCOUNT_TABLES[number];
export type Counts = Readonly<Record<AccountTable, number>>;

export interface InventoryEvidence {
  readonly userId: string;
  readonly backendId: string;
  readonly inventoryReviewed: boolean;
  readonly fenceVerified: boolean;
  readonly rows: Counts;
  /** Count of ALL owned Storage objects, not just a selected voice prefix. */
  readonly ownedStorageObjects: number;
  /** Account-prefix objects including objects uploaded by a privileged service. */
  readonly accountNamespaceObjects: number;
}

export interface DeletionAuthority {
  readonly userId: string;
  readonly backendId: string;
  readonly requestId: string;
  readonly leaseToken: string;
}

export interface InventoryAdapter {
  /** Enforce current immutable job owner, backend, stage and nonexpired lease. */
  requireAuthority(authority: DeletionAuthority, stage: "rows" | "auth" | "complete"): Promise<void>;
  /** Privileged exact-count query; missing table, timeout, or truncated result MUST throw. */
  inspect(authority: DeletionAuthority): Promise<InventoryEvidence>;
  /** All mutations must recheck lease and persistent write fence at execution boundary. */
  removeTableRows(authority: DeletionAuthority, table: AccountTable): Promise<void>;
  deleteAuthIfExists(authority: DeletionAuthority): Promise<void>;
  authExists(authority: DeletionAuthority): Promise<boolean>;
  /** Durable completion receipt independent of Auth; atomically verify lease. */
  completeVerified(authority: DeletionAuthority): Promise<void>;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const OPAQUE = /^[A-Za-z0-9_-]{12,100}$/;

export function requireInventory(
  authority: DeletionAuthority,
  evidence: InventoryEvidence,
  zero: boolean,
): void {
  if (!UUID.test(authority.userId) || !OPAQUE.test(authority.requestId) ||
      !OPAQUE.test(authority.leaseToken) || !/^[a-z0-9]{20}$/.test(authority.backendId) ||
      evidence.userId !== authority.userId || evidence.backendId !== authority.backendId ||
      evidence.inventoryReviewed !== true || evidence.fenceVerified !== true) {
    throw new DeletionBlocked("Unverified owner, backend, inventory or persistent write fence");
  }
  const keys = Object.keys(evidence.rows);
  if (keys.length !== ACCOUNT_TABLES.length ||
      ACCOUNT_TABLES.some((table) => !Object.prototype.hasOwnProperty.call(evidence.rows, table))) {
    throw new DeletionBlocked("Incomplete or changed account table inventory");
  }
  const values = [
    ...ACCOUNT_TABLES.map((table) => evidence.rows[table]),
    evidence.ownedStorageObjects, evidence.accountNamespaceObjects,
  ];
  if (values.some((count) => !Number.isSafeInteger(count) || count < 0 || (zero && count !== 0))) {
    throw new DeletionBlocked("Account data counts are invalid or records remain");
  }
}

/** Call only after the separate bounded Storage API cleanup phase. */
export async function removeReviewedAccountRows(
  authority: DeletionAuthority, adapter: InventoryAdapter,
): Promise<void> {
  for (const table of ACCOUNT_TABLES) {
    await adapter.requireAuthority(authority, "rows");
    const before = await adapter.inspect(authority);
    requireInventory(authority, before, false);
    if (before.ownedStorageObjects !== 0 || before.accountNamespaceObjects !== 0) {
      throw new DeletionBlocked("Storage cleanup must finish before row removal");
    }
    await adapter.removeTableRows(authority, table);
    await adapter.requireAuthority(authority, "rows");
    const after = await adapter.inspect(authority);
    requireInventory(authority, after, false);
    if (after.rows[table] !== 0) throw new DeletionBlocked("Table removal not verified");
  }
  requireInventory(authority, await adapter.inspect(authority), true);
}

/** Auth is last, and zero-data evidence is fresh at this irreversible boundary. */
export async function removeAuthAfterVerifiedData(
  authority: DeletionAuthority, adapter: InventoryAdapter,
): Promise<void> {
  await adapter.requireAuthority(authority, "auth");
  requireInventory(authority, await adapter.inspect(authority), true);
  await adapter.requireAuthority(authority, "auth");
  await adapter.deleteAuthIfExists(authority);
  await adapter.requireAuthority(authority, "auth");
  if (await adapter.authExists(authority)) throw new DeletionBlocked("Auth identity remains");
}

/** Resumable after Auth removal. Never report completion merely because Auth is absent. */
export async function finalizeVerifiedDeletion(
  authority: DeletionAuthority, adapter: InventoryAdapter,
): Promise<void> {
  await adapter.requireAuthority(authority, "complete");
  requireInventory(authority, await adapter.inspect(authority), true);
  if (await adapter.authExists(authority)) throw new DeletionBlocked("Auth identity remains");
  await adapter.requireAuthority(authority, "complete");
  await adapter.completeVerified(authority);
}
