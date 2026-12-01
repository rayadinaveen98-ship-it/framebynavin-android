import { constructFreshProof, type ServerChallenge, type VerifiedSession, type SignatureVerifiedGoogleClaims } from "./deletion_reauth_v391.ts";
const now = 1800000000000;
const backendId = "abcdefghijklmnopqrst";
const userId = "11111111-1111-4111-8111-111111111111";
const challenge: ServerChallenge = {
  backendId, userId, requestId: "synthetic_request_391", receiptHash: "a".repeat(64),
  challengeId: "synthetic_challenge_391", nonce: "b".repeat(64), sessionId: "synthetic_session",
  createdAtMs: now - 10000, expiresAtMs: now + 100000, consumed: false,
};
const session: VerifiedSession = {backendId, userId, sessionId: challenge.sessionId, googleSubject: "1234567890", active: true};
const claims: SignatureVerifiedGoogleClaims = {
  iss: "https://accounts.google.com", aud: "synthetic-audience", sub: session.googleSubject,
  nonce: challenge.nonce, iat: now / 1000 - 1, exp: now / 1000 + 1000, auth_time: now / 1000 - 5,
};
function assert(value: unknown): asserts value { if (!value) throw Error("Assertion failed"); }
function rejects(fn: () => unknown) {
  let rejected = false;
  try { fn(); } catch { rejected = true; }
  assert(rejected);
}
Deno.test("fresh signed claims bind the exact challenge, owner and receipt", () => {
  const proof = constructFreshProof(challenge, session, claims, "synthetic-audience", now);
  assert(proof.verifiedAtMs === now - 5000 && proof.receiptHash === challenge.receiptHash && proof.userId === userId);
});
Deno.test("fresh token issue alone cannot prove recent authentication", () => {
  for (const auth_time of [undefined, now / 1000 - 500, now / 1000 - 20]) {
    rejects(() => constructFreshProof(challenge, session, {...claims, auth_time}, "synthetic-audience", now));
  }
});
Deno.test("mismatched Google subject or nonce and inactive session fail closed", () => {
  rejects(() => constructFreshProof(challenge, session, {...claims, sub: "999"}, "synthetic-audience", now));
  rejects(() => constructFreshProof(challenge, session, {...claims, nonce: "c".repeat(64)}, "synthetic-audience", now));
  rejects(() => constructFreshProof(challenge, {...session, active: false}, claims, "synthetic-audience", now));
});
Deno.test("consumed, expired or different-session challenge fails closed", () => {
  for (const changed of [{consumed: true}, {expiresAtMs: now}, {sessionId: "other_session"}]) {
    rejects(() => constructFreshProof({...challenge, ...changed}, session, claims, "synthetic-audience", now));
  }
});
