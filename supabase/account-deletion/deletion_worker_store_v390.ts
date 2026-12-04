/**
 * Review-only adapter from the bounded worker to private V390 SQL lease functions.
 * No connection, credentials, service role grants, runtime wiring or deletion actions.
 */
import { DeletionBlocked } from "./deletion_core.ts";
import { type Claim, PHASES, type Phase, type WorkerStore } from "./deletion_worker_v390.ts";

export interface WorkerLeaseSql {
  /** Driver must bind these values as parameters using a server-only connection. */
  queryRows(sql: string, parameters: readonly (string | number)[]): Promise<readonly Record<string, unknown>[]>;
}

const ID = /^[A-Za-z0-9_-]{12,100}$/;
const BACKEND = /^[a-z0-9]{20}$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const CLAIM = "select * from backlot_deletion_private.claim_worker_job($1, $2, $3)";
const CHECKPOINT = "select backlot_deletion_private.checkpoint_worker_job($1,$2,$3,$4,$5,$6,$7) as ok";
const FAIL = "select backlot_deletion_private.fail_worker_job($1,$2,$3,$4,$5) as ok";
// Pure observation. Mutation adapters must separately enforce the lease and
// actual data write fence at their own boundary; this read is not authority.
const CURRENT = `select true as ok from backlot_deletion_private.jobs
  where backend_id=$1 and request_id=$2 and user_id=$3 and lease_token=$4 and phase=$5
    and status='processing' and lease_expires_at>clock_timestamp()
    and failures=$6 and removed_media=$7`;

function integer(value: unknown, min: number, max: number): value is number {
  return typeof value === "number" && Number.isSafeInteger(value) && value >= min && value <= max;
}

function phase(value: unknown): value is Phase {
  return typeof value === "string" && PHASES.some((allowed) => allowed === value);
}

export class V390WorkerLeaseStore implements WorkerStore {
  constructor(private readonly backendId: string, private readonly sql: WorkerLeaseSql) {
    if (!BACKEND.test(backendId)) throw new DeletionBlocked("Invalid worker backend");
  }

  async claim(requestId: string, leaseMs: number): Promise<Claim | null> {
    if (!ID.test(requestId) || !integer(leaseMs, 1000, 120000)) {
      throw new DeletionBlocked("Invalid worker lease request");
    }
    const rows = await this.sql.queryRows(CLAIM, [this.backendId, requestId, leaseMs]);
    if (rows.length === 0) return null;
    const r = rows[0];
    if (rows.length !== 1 || r.request_id !== requestId || r.backend_id !== this.backendId ||
        typeof r.user_id !== "string" || !UUID.test(r.user_id) ||
        typeof r.lease_token !== "string" || !UUID.test(r.lease_token) ||
        !phase(r.phase) || !integer(r.failures, 0, 4) || !integer(r.removed_media, 0, 10000)) {
      throw new DeletionBlocked("Unexpected worker lease result");
    }
    return Object.freeze({
      authority: Object.freeze({
        requestId, backendId: this.backendId, userId: r.user_id, leaseToken: r.lease_token,
      }),
      phase: r.phase, failures: r.failures, removedMedia: r.removed_media,
    });
  }

  async assertCurrent(claim: Claim): Promise<void> {
    await this.requireOk(CURRENT, [...this.binding(claim), claim.failures, claim.removedMedia]);
  }

  async checkpoint(claim: Claim, next: Phase, removedMedia: number): Promise<void> {
    const binding = this.binding(claim);
    const nextInOrder = PHASES[PHASES.indexOf(claim.phase) + 1];
    const mediaBatch = claim.phase === "media" && next === "media";
    if (!phase(next) || (!mediaBatch && next !== nextInOrder) ||
        !integer(removedMedia, 0, 10000) ||
        (mediaBatch ? !integer(removedMedia - claim.removedMedia, 1, 100) : removedMedia !== claim.removedMedia)) {
      throw new DeletionBlocked("Invalid worker checkpoint");
    }
    await this.requireOk(CHECKPOINT, [...binding, next, removedMedia]);
  }

  async fail(claim: Claim, delayMs: number, needsSupport: boolean): Promise<void> {
    const binding = this.binding(claim);
    if (delayMs !== Math.min(3600000, 30000 * 2 ** claim.failures) || needsSupport !== (claim.failures >= 4)) {
      throw new DeletionBlocked("Invalid deletion retry decision");
    }
    // DB computes the retry date from its own time and persisted failure count.
    await this.requireOk(FAIL, binding);
  }

  private binding(claim: Claim): [string, string, string, string, Phase] {
    const a = claim.authority;
    if (a.backendId !== this.backendId || !ID.test(a.requestId) || !UUID.test(a.userId) ||
        !UUID.test(a.leaseToken) || !phase(claim.phase) || !integer(claim.failures, 0, 4) ||
        !integer(claim.removedMedia, 0, 10000)) throw new DeletionBlocked("Unexpected worker lease binding");
    return [this.backendId, a.requestId, a.userId, a.leaseToken, claim.phase];
  }

  private async requireOk(sql: string, params: readonly (string | number)[]): Promise<void> {
    const rows = await this.sql.queryRows(sql, params);
    if (rows.length !== 1 || rows[0].ok !== true) throw new DeletionBlocked("Worker lease no longer current");
  }
}
