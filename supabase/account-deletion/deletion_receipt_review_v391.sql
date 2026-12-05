-- REVIEW ONLY; use the V390 jobs draft in disposable PostgreSQL, not a live migration.
-- Challenge issuer, verified-session/Google gateway, approved receipt expiry
-- policy and rate limiting are not provided by these private transactions.
begin;

create table backlot_deletion_private.request_challenges (
  challenge_id text primary key check (challenge_id ~ '^[A-Za-z0-9_-]{12,100}$'),
  backend_id text not null check (backend_id ~ '^[a-z0-9]{20}$'),
  request_id text not null check (request_id ~ '^[A-Za-z0-9_-]{12,100}$'),
  user_id uuid not null,
  session_id uuid not null,
  nonce_sha256 text not null check (nonce_sha256 ~ '^[a-f0-9]{64}$'),
  receipt_hash text not null check (receipt_hash ~ '^[a-f0-9]{64}$'),
  created_at timestamptz not null,
  expires_at timestamptz not null,
  consumed_at timestamptz,
  check (isfinite(created_at) and isfinite(expires_at) and expires_at > created_at
    and expires_at <= created_at + interval '5 minutes'),
  check (consumed_at is null or consumed_at >= created_at and consumed_at < expires_at)
);

create table backlot_deletion_private.receipt_capabilities (
  request_id text primary key,
  backend_id text not null,
  user_id uuid not null,
  receipt_hash text not null check (receipt_hash ~ '^[a-f0-9]{64}$'),
  expires_at timestamptz not null check (isfinite(expires_at)),
  foreign key (request_id, backend_id, user_id)
    references backlot_deletion_private.jobs(request_id, backend_id, user_id)
);
alter table backlot_deletion_private.request_challenges enable row level security;
alter table backlot_deletion_private.receipt_capabilities enable row level security;
revoke all on backlot_deletion_private.request_challenges from public, anon, authenticated;
revoke all on backlot_deletion_private.receipt_capabilities from public, anon, authenticated;

-- Session, challenge and authentication time MUST come from the independently
-- verified server gateway. No public callers, policy defaults or token storage.
create function backlot_deletion_private.accept_verified_request(
  p_backend text, p_request text, p_owner uuid, p_session uuid,
  p_challenge text, p_hash text, p_authenticated_at timestamptz, p_receipt_expires_at timestamptz
) returns boolean
language plpgsql security invoker set search_path = ''
as $fn$
declare
  challenge backlot_deletion_private.request_challenges;
  accepted backlot_deletion_private.jobs;
  now_at timestamptz;
  inserted boolean;
begin
  select c.* into challenge from backlot_deletion_private.request_challenges c
    where c.challenge_id=p_challenge and c.backend_id=p_backend
      and c.request_id=p_request and c.user_id=p_owner and c.session_id=p_session
      and c.receipt_hash=p_hash and c.consumed_at is null for update;
  if not found then return false; end if;

  now_at=clock_timestamp();
  if challenge.expires_at <= now_at or challenge.created_at > now_at or
     p_authenticated_at is null or not isfinite(p_authenticated_at) or
     p_authenticated_at < date_trunc('second',challenge.created_at) or
     p_authenticated_at > now_at or now_at-p_authenticated_at > interval '5 minutes' or
     p_receipt_expires_at is null or not isfinite(p_receipt_expires_at) or
     p_receipt_expires_at <= now_at then return false; end if;

  insert into backlot_deletion_private.jobs (request_id,backend_id,user_id)
    values (p_request,p_backend,p_owner) on conflict do nothing;
  inserted=found;
  select j.* into accepted from backlot_deletion_private.jobs j
    where j.request_id=p_request and j.backend_id=p_backend and j.user_id=p_owner for update;
  if not found then return false; end if;

  -- Recheck DB time after potentially waiting on another request's transaction.
  now_at=clock_timestamp();
  if challenge.expires_at <= now_at or now_at-p_authenticated_at > interval '5 minutes' or
     p_receipt_expires_at <= now_at then raise exception 'Request proof expired during acceptance'; end if;
  if inserted then
    insert into backlot_deletion_private.receipt_capabilities (request_id,backend_id,user_id,receipt_hash,expires_at)
      values (p_request,p_backend,p_owner,p_hash,p_receipt_expires_at);
  elsif not exists (
    select 1 from backlot_deletion_private.receipt_capabilities r
     where r.request_id=p_request and r.backend_id=p_backend and r.user_id=p_owner
       and r.receipt_hash=p_hash and r.expires_at > now_at
  ) then
    -- A new challenge never replaces a different or expired receipt credential.
    return false;
  end if;

  update backlot_deletion_private.request_challenges c set consumed_at=now_at
    where c.challenge_id=challenge.challenge_id and c.consumed_at is null;
  if not found then raise exception 'Request challenge changed during acceptance'; end if;
  return true;
end;
$fn$;

-- Intentionally independent of auth.users; outward response exposes only status
-- and dates, not the private row used by the authenticated gateway.
create function backlot_deletion_private.lookup_verified_receipt(p_backend text, p_request text, p_hash text)
returns table(status text, accepted_at timestamptz, completed_at timestamptz)
language sql security invoker set search_path = ''
as $fn$
  select j.status,j.accepted_at,j.completed_at
    from backlot_deletion_private.jobs j
    join backlot_deletion_private.receipt_capabilities r using(request_id,backend_id,user_id)
   where r.request_id=p_request and r.backend_id=p_backend and r.receipt_hash=p_hash
     and r.expires_at > clock_timestamp();
$fn$;

revoke all on function backlot_deletion_private.accept_verified_request(text,text,uuid,uuid,text,text,timestamptz,timestamptz) from public, anon, authenticated;
revoke all on function backlot_deletion_private.lookup_verified_receipt(text,text,text) from public, anon, authenticated;
rollback;
