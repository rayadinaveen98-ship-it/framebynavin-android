import { ACCOUNT_TABLES, type AccountTable, type InventoryEvidence } from "./deletion_inventory_v389.ts";
import { type Claim, type ObjectRef, type WorkerStore, type WorkerActions, processOnePhase } from "./deletion_worker_v390.ts";

const id = "synthetic_request_390";
const backend = "abcdefghijklmnopqrst";
const user = "11111111-1111-4111-8111-111111111111";
const buckets = new Set(["test-private-voice"]);
function assert(value: unknown): asserts value { if (!value) throw Error("Assertion failed"); }

class Fixture implements WorkerStore, WorkerActions {
  phase: Claim["phase"] = "fence";
  rows = Object.fromEntries(ACCOUNT_TABLES.map(t => [t, 1])) as Record<AccountTable, number>;
  media: ObjectRef[] = [{ bucket: "test-private-voice", path: user + "/idea/voice.m4a", ownerId: user }];
  failures = 0;
  removedMedia = 0;
  fence = false;
  valid = true;
  auth = true;
  done = false;
  calls: string[] = [];
  async claim(): Promise<Claim | null> {
    if (this.done) return null;
    return { authority: { userId: user, backendId: backend, requestId: id, leaseToken: "synthetic_lease_390" },
      phase: this.phase, failures: this.failures, removedMedia: this.removedMedia };
  }
  async assertCurrent() { if (!this.valid) throw Error("Expired lease"); }
  async checkpoint(_claim: Claim, next: Claim["phase"], removed: number) {
    await this.assertCurrent(); this.phase = next; this.removedMedia = removed;
  }
  async fail(_claim: Claim, _delay: number, _support: boolean) { await this.assertCurrent(); this.failures++; }
  async requireAuthority() { await this.assertCurrent(); }
  async establishFence() { this.fence = true; this.calls.push("fence"); }
  async inspect(): Promise<InventoryEvidence> {
    return { userId: user, backendId: backend, inventoryReviewed: true, fenceVerified: this.fence,
      rows: {...this.rows}, ownedStorageObjects: this.media.length, accountNamespaceObjects: this.media.length };
  }
  async listMedia() { return this.media.slice(); }
  async removeMedia() { await this.assertCurrent(); this.calls.push("media"); this.media = []; }
  async removeTableRows(_authority: unknown, table: AccountTable) {
    await this.assertCurrent(); this.calls.push(table); this.rows[table] = 0;
  }
  async deleteAuthIfExists() { await this.assertCurrent(); this.calls.push("auth"); this.auth = false; }
  async authExists() { return this.auth; }
  async completeVerified() { await this.assertCurrent(); this.calls.push("complete"); this.done = true; }
  run() { return processOnePhase(id, backend, buckets, this, this); }
}
Deno.test("bounded workflow checkpoints each phase and verifies Auth last", async () => {
  const f = new Fixture();
  for (let i = 0; i < 5; i++) assert(await f.run() === "progress");
  assert(await f.run() === "completed");
  assert(f.calls.join(",") === ["fence", "media", ...ACCOUNT_TABLES, "auth", "complete"].join(","));
  assert(await f.run() === "not_claimed");
});
Deno.test("foreign media cannot be removed", async () => {
  const f = new Fixture();
  await f.run();
  f.media[0] = { ...f.media[0], ownerId: "22222222-2222-4222-8222-222222222222" };
  assert(await f.run() === "retry_wait");
  assert(f.auth && f.media.length === 1 && !f.calls.includes("media"));
});
Deno.test("expired lease prevents mutation", async () => {
  const f = new Fixture(); f.valid = false;
  let rejected = false;
  try { await f.run(); } catch { rejected = true; }
  assert(rejected && f.calls.length === 0);
});
Deno.test("Personal data reappearance before Auth blocks removal", async () => {
  const f = new Fixture();
  for (let i = 0; i < 4; i++) await f.run();
  f.rows.personal_sync_heads = 1;
  assert(await f.run() === "retry_wait");
  assert(f.auth && !f.calls.includes("auth"));
});

Deno.test("a transient media error resumes the same phase and never repeats completed cleanup", async () => {
  class TransientMedia extends Fixture {
    attempts = 0;
    override async removeMedia() {
      this.attempts++;
      if (this.attempts === 1) throw Error("Synthetic storage outage");
      await super.removeMedia();
    }
  }
  const f = new TransientMedia();
  assert(await f.run() === "progress");
  assert(await f.run() === "retry_wait");
  assert(f.phase === "media" && f.auth && f.media.length === 1);
  assert(f.failures === 1 && f.removedMedia === 0);
  assert(await f.run() === "progress");
  assert(await f.run() === "progress");
  assert(await f.run() === "progress");
  assert(await f.run() === "progress");
  assert(await f.run() === "completed");
  assert(await f.run() === "not_claimed");
  assert(f.attempts === 2 && Number(f.removedMedia) === 1);
  assert(f.calls.join(",") === ["fence", "media", ...ACCOUNT_TABLES, "auth", "complete"].join(","));
});
