import { type RequestInput, readReceiptStatus, receiptHash, submitVerifiedDeletion } from "./deletion_request_v391.ts";
import { type RequestReceiptSql, V391RequestStore } from "./deletion_request_store_v391.ts";

const backend = "aaaaaaaaaaaaaaaaaaaa";
const owner = "11111111-1111-4111-8111-111111111111";
const sessionId = "33333333-3333-4333-8333-333333333333";
const now = 1_800_000_000_000;
const syntheticCredential = "bc".repeat(32);
const input: RequestInput = {
  requestId: "synthetic-request", challengeId: "synthetic-challenge",
  receiptHash: await receiptHash(syntheticCredential), confirmation: "DELETE BACKLOT",
};

function assert(value: unknown): asserts value { if (!value) throw new Error("Assertion failed"); }
async function rejects(operation: () => Promise<unknown>) {
  try { await operation(); } catch { return; }
  throw new Error("Expected a closed result");
}

function fixture() {
  let current = true, allowReads = true, receiptExists = true;
  const calls: readonly string[][] = [];
  const mutableCalls = calls as string[][];
  const sql: RequestReceiptSql = {
    queryRows(statement, args) {
      mutableCalls.push([...args]);
      if (statement.includes("accept_verified_request")) return Promise.resolve([{ ok: true }]);
      return Promise.resolve(receiptExists ? [{ status: "requested", accepted_ms: now - 20, completed_ms: null }] : []);
    },
  };
  const adapter = new V391RequestStore(backend, sql, {
    verify: (body) => Promise.resolve({
      proof: {
        userId: owner, backendId: backend, requestId: body.requestId, challengeId: body.challengeId,
        receiptHash: body.receiptHash, verifiedAtMs: now - 5000,
      },
      sessionId,
    }),
    sessionStillCurrent: () => Promise.resolve(current),
    permitReceiptRead: () => Promise.resolve(allowReads),
  }, () => now + 60_000, () => now);
  return {
    adapter, calls, endSession: () => current = false, blockReads: () => allowReads = false,
    dropReceiptResult: () => receiptExists = false, restoreReceiptResult: () => receiptExists = true,
  };
}

Deno.test("verified submission passes the exact binding and never sends a plaintext receipt", async () => {
  const { adapter, calls } = fixture();
  const view = await submitVerifiedDeletion(input, backend, true, adapter);
  assert(view.status === "requested" && Object.keys(view).length === 3);
  assert(calls[0].slice(0, 6).join("/") ===
    [backend, input.requestId, owner, sessionId, input.challengeId, input.receiptHash].join("/"));
  assert(calls.every(args => !args.includes(syntheticCredential)));
  const proof = await adapter.verifyFreshProof(input);
  await rejects(() => adapter.acceptOnce({ ...proof }));
  await adapter.acceptOnce(proof);
  await rejects(() => adapter.acceptOnce(proof));
  assert(calls.length === 4);
});

Deno.test("stale session or blocked receipt cannot reach SQL", async () => {
  const f = fixture();
  const proof = await f.adapter.verifyFreshProof(input);
  f.endSession();
  await rejects(() => f.adapter.acceptOnce(proof));
  f.blockReads();
  assert(await readReceiptStatus(input.requestId, syntheticCredential, backend, f.adapter) === null);
  assert(f.calls.length === 0);
});

Deno.test("missing acceptance readback does not replay the write and can recover by receipt", async () => {
  const f = fixture();
  f.dropReceiptResult();
  await rejects(() => submitVerifiedDeletion(input, backend, true, f.adapter));
  assert(f.calls.length === 2);
  f.restoreReceiptResult();
  const view = await readReceiptStatus(input.requestId, syntheticCredential, backend, f.adapter);
  assert(view?.status === "requested" && !("userId" in view));
  assert(f.calls.at(-1)?.length === 3);
});
