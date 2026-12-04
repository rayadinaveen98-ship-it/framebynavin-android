import { V390WorkerLeaseStore, type WorkerLeaseSql } from "./deletion_worker_store_v390.ts";

const backend = "aaaaaaaaaaaaaaaaaaaa";
const request = "synthetic-request-A";
const user = "11111111-1111-4111-8111-111111111111";
const token = "33333333-3333-4333-8333-333333333333";

function assert(value: unknown): asserts value { if (!value) throw new Error("Assertion failed"); }
async function rejects(fn: () => Promise<unknown>) {
  try { await fn(); } catch { return; }
  throw new Error("Expected a closed result");
}

class FakeSql implements WorkerLeaseSql {
  rows: readonly Record<string, unknown>[] = [];
  calls: { sql: string; args: readonly (string | number)[] }[] = [];
  queryRows(sql: string, args: readonly (string | number)[]) {
    this.calls.push({ sql, args });
    return Promise.resolve(this.rows);
  }
}

function fixture(phase = "media", failures = 0) {
  const row = { request_id: request, backend_id: backend, user_id: user, lease_token: token,
    phase, failures, removed_media: 10 };
  const db = new FakeSql();
  const adapter = new V390WorkerLeaseStore(backend, db);
  return { row, db, adapter };
}

Deno.test("worker lease binds backend and exact current claim to fixed SQL", async () => {
  const { row, db, adapter } = fixture();
  assert(await adapter.claim(request, 120000) === null);
  db.rows = [row];
  const claim = await adapter.claim(request, 120000);
  assert(claim && claim.authority.userId === user && claim.removedMedia === 10);
  assert(Object.isFrozen(claim) && Object.isFrozen(claim.authority));
  assert(db.calls[1].args.join("/") === [backend, request, 120000].join("/"));
  db.rows = [{ ok: true }];
  await adapter.assertCurrent(claim);
  const current = db.calls.at(-1)!;
  assert(current.sql.includes("lease_expires_at>clock_timestamp()"));
  assert(current.args.join("/") === [backend, request, user, token, "media", 0, 10].join("/"));
  await adapter.checkpoint(claim, "media", 11);
  assert(db.calls.at(-1)!.args.join("/") === [backend, request, user, token, "media", "media", 11].join("/"));
});

Deno.test("ambiguous and malformed DB lease results fail closed", async () => {
  const { row, db, adapter } = fixture();
  db.rows = [row, row];
  await rejects(() => adapter.claim(request, 120000));
  db.rows = [{ ...row, backend_id: "bbbbbbbbbbbbbbbbbbbb" }];
  await rejects(() => adapter.claim(request, 120000));
  db.rows = [{ ...row, removed_media: "10" }];
  await rejects(() => adapter.claim(request, 120000));
  db.rows = [row];
  const claim = await adapter.claim(request, 120000);
  assert(claim);
  db.rows = [{ ok: false }];
  await rejects(() => adapter.assertCurrent(claim));
  await rejects(() => adapter.checkpoint(claim, "rows", 10));
  db.rows = [{ ok: "true" }];
  await rejects(() => adapter.fail(claim, 30000, false));
});

Deno.test("skipped phases, altered batch size and inconsistent backoff do not call SQL", async () => {
  const { row, db, adapter } = fixture("media", 4);
  db.rows = [row];
  const claim = await adapter.claim(request, 120000);
  assert(claim);
  await rejects(() => adapter.checkpoint(claim, "auth", 10));
  await rejects(() => adapter.checkpoint(claim, "media", 111));
  await rejects(() => adapter.checkpoint(claim, "rows", 11));
  await rejects(() => adapter.fail(claim, 180000, true));
  await rejects(() => adapter.fail(claim, 480000, false));
  assert(db.calls.length === 1);
  db.rows = [{ ok: true }];
  await adapter.fail(claim, 480000, true);
  assert(db.calls.at(-1)!.sql.includes("fail_worker_job"));
  assert(db.calls.at(-1)!.args.length === 5);
});
