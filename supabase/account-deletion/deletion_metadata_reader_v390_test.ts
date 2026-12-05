import { V390DeletionMetadataReader } from "./deletion_metadata_reader_v390.ts";
import type { Claim } from "./deletion_worker_v390.ts";

const claim: Claim = {
  authority: {
    requestId: "synthetic-request-A",
    backendId: "aaaaaaaaaaaaaaaaaaaa",
    userId: "11111111-1111-4111-8111-111111111111",
    leaseToken: "33333333-3333-4333-8333-333333333333",
  },
  phase: "complete", failures: 0, removedMedia: 0,
};
const fields = {
  owner_id: claim.authority.userId, backend_id: claim.authority.backendId,
  fence_recorded: true, auth_present: false, archive_heads: "1", personal_prior_heads: 2n,
  personal_heads: 3, creator_heads: 4, creator_snapshots: 5, creator_profiles: 6,
  owned_storage_objects: 7, namespaced_storage_objects: 8,
};
function assert(value: unknown): asserts value { if (!value) throw Error("Assertion failed"); }
async function rejects(fn: () => Promise<unknown>) {
  try { await fn(); } catch { return; }
  throw Error("Expected rejection");
}
function fixture() {
  const calls: { sql: string; args: readonly (string | number)[] }[] = [];
  let rows: readonly Record<string, unknown>[] = [fields];
  const reader = new V390DeletionMetadataReader(claim.authority.backendId, {
    queryRows(sql, args) { calls.push({ sql, args }); return Promise.resolve(rows); },
  });
  return { reader, calls, replace(value: readonly Record<string, unknown>[]) { rows = value; } };
}

Deno.test("reads one exact lease and keeps every count and the marker distinct", async () => {
  const { reader, calls } = fixture();
  const result = await reader.observe(claim);
  assert(result.observedFenceMarker && !result.authPresent);
  assert(Object.isFrozen(result) && Object.isFrozen(result.counts));
  assert(Object.values(result.counts).join(",") === "1,2,3,4,5,6,7,8");
  const { backendId, requestId, userId, leaseToken } = claim.authority;
  assert(calls.length === 1);
  assert(calls[0].sql === "select * from backlot_deletion_private.inspect_job_metadata($1,$2,$3,$4,$5)");
  assert(calls[0].args.join("/") === [backendId, requestId, userId, leaseToken, "complete"].join("/"));
});

Deno.test("missing or ambiguous lease, foreign row and invalid booleans fail closed", async () => {
  const { reader, replace } = fixture();
  for (const rows of [[], [fields, fields],
    [{ ...fields, owner_id: "22222222-2222-4222-8222-222222222222" }],
    [{ ...fields, backend_id: "bbbbbbbbbbbbbbbbbbbb" }],
    [{ ...fields, fence_recorded: "false" }], [{ ...fields, auth_present: null }]]) {
    replace(rows);
    await rejects(() => reader.observe(claim));
  }
  replace([{ ...fields, fence_recorded: false, auth_present: true }]);
  const present = await reader.observe(claim);
  assert(!present.observedFenceMarker && present.authPresent);
});

Deno.test("missing, noncanonical, unsafe and negative counts never become zero", async () => {
  const { reader, replace } = fixture();
  const { archive_heads: _omitted, ...missing } = fields;
  replace([missing]);
  await rejects(() => reader.observe(claim));
  for (const bad of [null, "", "00", "0\n", "0 ", "0.0", -1n, 0.5, 9007199254740992n]) {
    replace([{ ...fields, archive_heads: bad }]);
    await rejects(() => reader.observe(claim));
  }
  replace([{ ...fields, archive_heads: "0" }]);
  assert((await reader.observe(claim)).counts.archive_heads === 0);
});

Deno.test("invalid claim bindings never call the gateway", async () => {
  const { reader, calls } = fixture();
  for (const altered of [
    { backendId: "bbbbbbbbbbbbbbbbbbbb" }, { leaseToken: "invalid" },
    { userId: "not-a-uuid" }, { requestId: "short" },
  ]) await rejects(() => reader.observe({ ...claim, authority: { ...claim.authority, ...altered } }));
  assert(calls.length === 0);
});
