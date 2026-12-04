/** Review-only binding to private V391 storage. No network, credentials, route or grants. */
import { DeletionBlocked } from "./deletion_core.ts";
import type {
  Accepted, FreshProof, ReceiptRecord, RequestAdapter, RequestInput, RequestStatus,
} from "./deletion_request_v391.ts";

export interface RequestReceiptSql {
  queryRows(sql: string, args: readonly string[]): Promise<readonly Record<string, unknown>[]>;
}

/** An independently authenticated server gateway, never backed by parsed client assertions. */
export interface VerifiedRequestGateway {
  verify(input: RequestInput): Promise<{ proof: FreshProof; sessionId: string }>;
  sessionStillCurrent(proof: FreshProof, sessionId: string): Promise<boolean>;
  permitReceiptRead(backendId: string, requestId: string): Promise<boolean>;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const BACKEND = /^[a-z0-9]{20}$/;
const ID = /^[A-Za-z0-9_-]{12,100}$/;
const HEX = /^[0-9a-f]{64}$/;
const STATES: readonly RequestStatus[] = ["requested", "processing", "retry_wait", "needs_support", "completed"];
const ACCEPT = "select backlot_deletion_private.accept_verified_request($1,$2,$3,$4,$5,$6,$7,$8) as ok";
const RECEIPT = `select status,
  floor(extract(epoch from accepted_at) * 1000)::double precision as accepted_ms,
  floor(extract(epoch from completed_at) * 1000)::double precision as completed_ms
  from backlot_deletion_private.lookup_verified_receipt($1,$2,$3)`;

function supportedStatus(value: unknown): value is RequestStatus {
  return typeof value === "string" && STATES.some(s => s === value);
}
function asMillis(v: unknown): v is number {
  return typeof v === "number" && Number.isSafeInteger(v) && v > 0 && v <= 8_640_000_000_000_000;
}

export class V391RequestStore implements RequestAdapter {
  private readonly pending = new WeakMap<FreshProof, string>();

  constructor(
    private readonly backendId: string,
    private readonly sql: RequestReceiptSql,
    private readonly gateway: VerifiedRequestGateway,
    /** Supplied only by separately approved server policy; no built-in expiry setting. */
    private readonly receiptExpiryAtMs: () => number,
    readonly nowMs: () => number = Date.now,
  ) {
    if (!BACKEND.test(backendId)) throw new DeletionBlocked("Invalid deletion backend");
  }

  async verifyFreshProof(input: RequestInput): Promise<FreshProof> {
    if (!ID.test(input.requestId) || !ID.test(input.challengeId) || !HEX.test(input.receiptHash) ||
        input.confirmation !== "DELETE BACKLOT") throw new DeletionBlocked("Invalid deletion confirmation");
    const { proof, sessionId } = await this.gateway.verify(input);
    if (proof.backendId !== this.backendId || !UUID.test(proof.userId) || !UUID.test(sessionId) ||
        proof.requestId !== input.requestId || proof.receiptHash !== input.receiptHash ||
        proof.challengeId !== input.challengeId || !asMillis(proof.verifiedAtMs)) {
      throw new DeletionBlocked("Invalid independently verified request binding");
    }
    const exact = Object.freeze({ ...proof });
    this.pending.set(exact, sessionId);
    return exact;
  }

  async acceptOnce(proof: FreshProof): Promise<Accepted> {
    const sessionId = this.pending.get(proof);
    if (!sessionId) throw new DeletionBlocked("Proof was not issued for this request");
    // Consume the request-scoped handle before awaiting anything. DB consumes
    // the durable challenge independently. An uncertain response is reconciled
    // through the existing receipt, never by replaying this authorization.
    this.pending.delete(proof);
    const expiry = this.receiptExpiryAtMs();
    if (!asMillis(expiry) || expiry <= this.nowMs() || !await this.gateway.sessionStillCurrent(proof, sessionId)) {
      throw new DeletionBlocked("Deletion request cannot be accepted");
    }
    const rows = await this.sql.queryRows(ACCEPT, [
      proof.backendId, proof.requestId, proof.userId, sessionId, proof.challengeId, proof.receiptHash,
      new Date(proof.verifiedAtMs).toISOString(), new Date(expiry).toISOString(),
    ]);
    if (rows.length !== 1 || rows[0].ok !== true) throw new DeletionBlocked("Deletion request could not be accepted");
    const accepted = await this.readStoredReceipt(proof.requestId, proof.receiptHash);
    if (!accepted) throw new DeletionBlocked("Deletion acceptance not confirmed; use the existing receipt");
    return { ...accepted, userId: proof.userId };
  }

  async lookupReceipt(backendId: string, requestId: string, hash: string): Promise<ReceiptRecord | null> {
    if (backendId !== this.backendId || !ID.test(requestId) || !HEX.test(hash) ||
        !await this.gateway.permitReceiptRead(backendId, requestId)) return null;
    return await this.readStoredReceipt(requestId, hash);
  }

  private async readStoredReceipt(requestId: string, hash: string): Promise<ReceiptRecord | null> {
    const rows = await this.sql.queryRows(RECEIPT, [this.backendId, requestId, hash]);
    if (rows.length === 0) return null;
    const row = rows[0];
    const completed = row.completed_ms;
    if (rows.length !== 1 || !supportedStatus(row.status) || !asMillis(row.accepted_ms) ||
        (row.status === "completed" ? !asMillis(completed) || completed < row.accepted_ms : completed !== null)) {
      throw new DeletionBlocked("Invalid stored receipt");
    }
    return {
      backendId: this.backendId, requestId, receiptHash: hash,
      status: row.status, acceptedAtMs: row.accepted_ms, completedAtMs: completed as number | null,
    };
  }
}
