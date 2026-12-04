/**
 * Server-side proof construction, after independent cryptographic verification.
 * NOT a token decoder, verifier, endpoint, or deployed authorization mechanism.
 * The production adapter must verify the Google signature/JWKS and live
 * Supabase session before passing these values; never accept these objects
 * from a request body. Fresh iat alone is NOT recent authentication.
 */
import { DeletionBlocked } from "./deletion_core.ts";
import type { FreshProof, RequestBinding } from "./deletion_request_v391.ts";

export interface ServerChallenge extends RequestBinding {
  readonly challengeId: string;
  readonly nonce: string;
  readonly sessionId: string;
  readonly createdAtMs: number;
  readonly expiresAtMs: number;
  readonly consumed: boolean;
}
export interface VerifiedSession {
  readonly backendId: string;
  readonly userId: string;
  readonly sessionId: string;
  readonly googleSubject: string;
  readonly active: boolean;
}
export interface SignatureVerifiedGoogleClaims {
  readonly iss: string;
  readonly aud: string | readonly string[];
  readonly azp?: string;
  readonly sub: string;
  readonly nonce?: string;
  readonly iat: number;
  readonly exp: number;
  readonly auth_time?: number;
}

export function constructFreshProof(
  challenge: ServerChallenge,
  session: VerifiedSession,
  claims: SignatureVerifiedGoogleClaims,
  expectedAudience: string,
  nowMs: number,
): FreshProof {
  const reject = () => { throw new DeletionBlocked("Recent Google authentication could not be verified"); };
  if (!session.active || challenge.consumed || challenge.backendId !== session.backendId ||
      challenge.userId !== session.userId || challenge.sessionId !== session.sessionId ||
      !session.googleSubject || claims.sub !== session.googleSubject ||
      !["https://accounts.google.com", "accounts.google.com"].includes(claims.iss) ||
      !expectedAudience || claims.nonce !== challenge.nonce ||
      !/^[a-f0-9]{64}$/.test(challenge.nonce)) reject();
  const audiences = typeof claims.aud === "string" ? [claims.aud] : claims.aud;
  if (!audiences.includes(expectedAudience) ||
      (audiences.length > 1 && claims.azp !== expectedAudience) ||
      (claims.azp !== undefined && claims.azp !== expectedAudience)) reject();
  const auth = claims.auth_time;
  if (!Number.isSafeInteger(nowMs) || !Number.isSafeInteger(challenge.createdAtMs) ||
      !Number.isSafeInteger(challenge.expiresAtMs) || !Number.isSafeInteger(claims.iat) ||
      !Number.isSafeInteger(claims.exp) || auth === undefined || !Number.isSafeInteger(auth)) {
    throw new DeletionBlocked("Authentication time missing or invalid");
  }
  const authMs = auth * 1000;
  const issuedMs = claims.iat * 1000;
  const expiryMs = claims.exp * 1000;
  if (challenge.createdAtMs > nowMs || challenge.expiresAtMs <= nowMs ||
      challenge.expiresAtMs - challenge.createdAtMs > 300000 ||
      expiryMs <= nowMs || issuedMs > nowMs || authMs > issuedMs ||
      authMs < Math.floor(challenge.createdAtMs / 1000) * 1000 ||
      nowMs - authMs > 300000) reject();
  return {
    requestId: challenge.requestId, backendId: challenge.backendId, userId: challenge.userId,
    receiptHash: challenge.receiptHash, challengeId: challenge.challengeId, verifiedAtMs: authMs,
  };
}
