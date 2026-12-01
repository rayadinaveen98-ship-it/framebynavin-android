import {
  type Accepted, type FreshProof, type RequestInput, type RequestAdapter,
  receiptHash, submitVerifiedDeletion, readReceiptStatus,
} from "./deletion_request_v391.ts";

const backend = "abcdefghijklmnopqrst";
const owner = "11111111-1111-4111-8111-111111111111";
const now = 1800000000000;
function assert(value: unknown): asserts value { if (!value) throw Error("Assertion failed"); }
async function rejects(fn: () => Promise<unknown>) {
  let rejected = false;
  try { await fn(); } catch { rejected = true; }
  assert(rejected);
}
class Fixture implements RequestAdapter {
  proof!: FreshProof;
  row: Accepted | null = null;
  verifyCalls = 0;
  accepts = 0;
  async verifyFreshProof(_input: RequestInput) { this.verifyCalls++; return this.proof; }
  nowMs() { return now; }
  async acceptOnce(p: FreshProof): Promise<Accepted> {
    this.accepts++;
    if (this.row) return this.row;
    return this.row = {requestId: p.requestId, backendId: p.backendId, userId: p.userId,
      receiptHash: p.receiptHash, status: "requested", acceptedAtMs: now, completedAtMs: null};
  }
  async lookupReceipt(_backend: string, _request: string, _hash: string) { return this.row; }
}
async function setup() {
  const f = new Fixture();
  // Deterministic synthetic credential only. Production client needs CSPRNG.
  const secret = "a7".repeat(32);
  const input: RequestInput = {requestId: "synthetic_request_391", receiptHash: await receiptHash(secret),
    challengeId: "synthetic_challenge_391", confirmation: "DELETE BACKLOT"};
  f.proof = {...input, userId: owner, backendId: backend, verifiedAtMs: now - 1000};
  return {f, input, secret};
}
Deno.test("uncertified requests stop before authentication or acceptance", async () => {
  const {f, input} = await setup();
  await rejects(() => submitVerifiedDeletion(input, backend, false, f));
  assert(f.verifyCalls === 0 && f.accepts === 0);
});
Deno.test("stale, future, or mismatched challenge proofs fail closed", async () => {
  for (const field of ["stale", "future", "request", "receipt", "challenge", "backend"]) {
    const {f, input} = await setup();
    if (field === "stale") f.proof = {...f.proof, verifiedAtMs: now - 300001};
    if (field === "future") f.proof = {...f.proof, verifiedAtMs: now + 1};
    if (field === "request") f.proof = {...f.proof, requestId: "other_request_391"};
    if (field === "receipt") f.proof = {...f.proof, receiptHash: "b".repeat(64)};
    if (field === "challenge") f.proof = {...f.proof, challengeId: "other_challenge_391"};
    if (field === "backend") f.proof = {...f.proof, backendId: "zyxwvutsrqponmlkjihg"};
    await rejects(() => submitVerifiedDeletion(input, backend, true, f));
    assert(f.accepts === 0);
  }
});
Deno.test("receipt returns minimal status without a surviving login", async () => {
  const {f, input, secret} = await setup();
  const accepted = await submitVerifiedDeletion(input, backend, true, f);
  assert(accepted.status === "requested" && Object.keys(accepted).length === 3);
  f.row = {...f.row!, status: "completed", completedAtMs: now};
  const status = await readReceiptStatus(input.requestId, secret, backend, f);
  assert(status?.status === "completed" && !("userId" in status) && !("receiptHash" in status));
  assert(await readReceiptStatus(input.requestId, "b".repeat(64), backend, f) === null);
  assert(await readReceiptStatus("different_request_391", secret, backend, f) === null);
});
Deno.test("adapter cannot substitute an existing request of another owner", async () => {
  const {f, input} = await setup();
  await submitVerifiedDeletion(input, backend, true, f);
  f.row = {...f.row!, userId: "22222222-2222-4222-8222-222222222222"};
  await rejects(() => submitVerifiedDeletion(input, backend, true, f));
});
Deno.test("invalid completion state is never disclosed as success", async () => {
  const {f, input, secret} = await setup();
  await submitVerifiedDeletion(input, backend, true, f);
  f.row = {...f.row!, status: "completed", completedAtMs: null};
  await rejects(() => readReceiptStatus(input.requestId, secret, backend, f));
});
