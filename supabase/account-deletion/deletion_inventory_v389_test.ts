import {
  ACCOUNT_TABLES, type AccountTable, type DeletionAuthority, type InventoryAdapter,
  type InventoryEvidence, finalizeVerifiedDeletion, removeAuthAfterVerifiedData,
  removeReviewedAccountRows,
} from "./deletion_inventory_v389.ts";

function assert(value: unknown): asserts value {
  if (!value) throw new Error("Assertion failed");
}
async function rejects(fn: () => Promise<unknown>) {
  let rejected = false;
  try { await fn(); } catch { rejected = true; }
  assert(rejected);
}
const owner: DeletionAuthority = {
  userId: "11111111-1111-4111-8111-111111111111",
  backendId: "abcdefghijklmnopqrst",
  requestId: "synthetic_request_01",
  leaseToken: "synthetic_lease_01",
};

class FakeAdapter implements InventoryAdapter {
  rows = Object.fromEntries(ACCOUNT_TABLES.map((table) => [table, 1])) as Record<AccountTable, number>;
  calls: string[] = [];
  owned = 0;
  namespace = 0;
  fence = true;
  validLease = true;
  hasAuth = true;
  otherOwner = false;
  reviewed = true;
  async requireAuthority() { if (!this.validLease) throw new Error("Lease expired"); }
  async inspect(): Promise<InventoryEvidence> {
    return {
      userId: this.otherOwner ? "22222222-2222-4222-8222-222222222222" : owner.userId,
      backendId: owner.backendId, inventoryReviewed: this.reviewed,
      fenceVerified: this.fence, rows: { ...this.rows },
      ownedStorageObjects: this.owned, accountNamespaceObjects: this.namespace,
    };
  }
  async removeTableRows(_authority: DeletionAuthority, table: AccountTable) {
    this.calls.push(table); this.rows[table] = 0;
  }
  async deleteAuthIfExists() { this.calls.push("auth"); this.hasAuth = false; }
  async authExists() { return this.hasAuth; }
  async completeVerified() { this.calls.push("complete"); }
}

Deno.test("all explicit tables removed before Auth; receipt after independent check", async () => {
  const a = new FakeAdapter();
  await removeReviewedAccountRows(owner, a);
  await removeAuthAfterVerifiedData(owner, a);
  await finalizeVerifiedDeletion(owner, a);
  assert(a.calls.join(",") === [...ACCOUNT_TABLES, "auth", "complete"].join(","));
});
Deno.test("remaining Personal head blocks Auth even after Creator cleanup", async () => {
  const a = new FakeAdapter();
  await removeReviewedAccountRows(owner, a);
  a.rows.personal_sync_heads = 1;
  await rejects(() => removeAuthAfterVerifiedData(owner, a));
  assert(a.hasAuth && !a.calls.includes("auth"));
});
Deno.test("owned and namespace Storage both must be empty", async () => {
  for (const kind of ["owned", "namespace"] as const) {
    const a = new FakeAdapter();
    a[kind] = 1;
    await rejects(() => removeReviewedAccountRows(owner, a));
    assert(a.calls.length === 0);
  }
});
Deno.test("wrong owner, expired lease or absent fence cannot reach mutations", async () => {
  for (const kind of ["otherOwner", "validLease", "fence", "reviewed"] as const) {
    const a = new FakeAdapter();
    a[kind] = kind === "otherOwner";
    await rejects(() => removeReviewedAccountRows(owner, a));
    assert(a.calls.length === 0);
  }
});
Deno.test("absence of Auth alone does not mean completed", async () => {
  const a = new FakeAdapter();
  a.hasAuth = false;
  await rejects(() => finalizeVerifiedDeletion(owner, a));
  assert(!a.calls.includes("complete"));
});

Deno.test("retained Personal history and archive head are independently required before Auth", async () => {
  for (const table of ["backlot_sync_private.personal_prior_heads", "personal_archive_v2_heads"] as const) {
    const a = new FakeAdapter();
    await removeReviewedAccountRows(owner, a);
    a.rows[table] = 1;
    await rejects(() => removeAuthAfterVerifiedData(owner, a));
    assert(a.hasAuth && !a.calls.includes("auth"));
  }
});
Deno.test("missing retained history inventory is not evidence of zero", async () => {
  const a = new FakeAdapter();
  delete (a.rows as Partial<Record<AccountTable, number>>)["backlot_sync_private.personal_prior_heads"];
  await rejects(() => removeReviewedAccountRows(owner, a));
  assert(a.calls.length === 0);
});
