-- Disposable integration only. Synthetic rows, no actual Auth or Storage calls.
do $guard$
begin
  if current_database() <> 'backlot_g3_deletion_composition_ephemeral' then
    raise exception 'Wrong deletion composition fixture database';
  end if;
end;
$guard$;
create schema auth;
create schema storage;
create schema backlot_sync_private;
create table auth.users(id uuid primary key);
create table storage.objects(name text not null, owner uuid, owner_id text);
create table public.personal_archive_v2_heads(user_id uuid not null);
create table backlot_sync_private.personal_prior_heads(user_id uuid not null);
create table public.personal_sync_heads(user_id uuid not null);
create table public.creator_sync_heads(user_id uuid not null);
create table public.creator_sync_snapshots(user_id uuid not null);
create table public.creator_profiles(user_id uuid not null);

do $fixture$
declare
  a constant uuid := '11111111-1111-4111-8111-111111111111';
  b constant uuid := '22222222-2222-4222-8222-222222222222';
  s constant uuid := '33333333-3333-4333-8333-333333333333';
  backend constant text := repeat('a',20);
  req constant text := 'synthetic-composition-A';
  receipt constant text := repeat('b',64);
  proof_at constant timestamptz := clock_timestamp();
  first_token uuid;
  media_token uuid;
  after_retry uuid;
  found_metadata record;
  assertions_enabled boolean := false;
begin
  begin
    assert false, 'composition assertion probe';
  exception when assert_failure then
    assertions_enabled := true;
  end;
  if not assertions_enabled then
    raise exception 'Deletion composition fixture requires PL/pgSQL assertions';
  end if;
  insert into auth.users values(a),(b);
  insert into public.personal_sync_heads values(a),(b);
  insert into storage.objects values(a::text || '/a',a,a::text),(b::text || '/b',b,b::text);

  insert into backlot_deletion_private.request_challenges
    (challenge_id,backend_id,request_id,user_id,session_id,nonce_sha256,receipt_hash,created_at,expires_at)
  values ('challenge-composition',backend,req,a,s,repeat('c',64),receipt,
    proof_at-interval '1 second',proof_at+interval '1 minute');
  assert backlot_deletion_private.accept_verified_request(backend,req,a,s,'challenge-composition',
    receipt,proof_at,proof_at+interval '1 hour');
  assert not backlot_deletion_private.accept_verified_request(backend,req,a,s,'challenge-composition',
    receipt,proof_at,proof_at+interval '1 hour');
  assert (select count(*)=1 from backlot_deletion_private.lookup_verified_receipt(backend,req,receipt)
    where status='requested' and completed_at is null);

  select c.lease_token into strict first_token
    from backlot_deletion_private.claim_worker_job(backend,req,120000) c
    where c.user_id=a and c.phase='fence';
  select * into strict found_metadata
    from backlot_deletion_private.inspect_job_metadata(backend,req,a,first_token,'fence');
  assert found_metadata.auth_present and not found_metadata.fence_recorded;
  assert found_metadata.personal_heads=1 and found_metadata.owned_storage_objects=1
    and found_metadata.namespaced_storage_objects=1;
  assert not exists (select from backlot_deletion_private.inspect_job_metadata(backend,req,b,first_token,'fence'));
  assert not backlot_deletion_private.checkpoint_worker_job(backend,req,a,first_token,'fence','media',0);

  -- Record the synthetic marker to exercise state transitions; this does not block real writers.
  insert into backlot_deletion_private.account_fences(backend_id,user_id,request_id) values(backend,a,req);
  assert backlot_deletion_private.checkpoint_worker_job(backend,req,a,first_token,'fence','media',0);
  select c.lease_token into strict media_token
    from backlot_deletion_private.claim_worker_job(backend,req,120000) c where c.phase='media';
  assert media_token<>first_token;
  assert not exists (select from backlot_deletion_private.inspect_job_metadata(backend,req,a,first_token,'fence'));
  assert backlot_deletion_private.fail_worker_job(backend,req,a,media_token,'media');
  assert (select count(*)=1 from backlot_deletion_private.lookup_verified_receipt(backend,req,receipt)
    where status='retry_wait' and completed_at is null);
  assert not exists (select from backlot_deletion_private.claim_worker_job(backend,req,120000));
  -- Move only the synthetic fixture's due date instead of sleeping or softening the worker.
  update backlot_deletion_private.jobs set next_attempt_at=clock_timestamp()-interval '1 second'
    where request_id=req and backend_id=backend and user_id=a;
  select c.lease_token into strict after_retry
    from backlot_deletion_private.claim_worker_job(backend,req,120000) c
    where c.phase='media' and c.failures=1 and c.removed_media=0;
  assert after_retry<>media_token;
  assert not exists (select from backlot_deletion_private.inspect_job_metadata(backend,req,a,media_token,'media'));
  select * into strict found_metadata
    from backlot_deletion_private.inspect_job_metadata(backend,req,a,after_retry,'media');
  assert found_metadata.fence_recorded and found_metadata.auth_present
    and found_metadata.owned_storage_objects=1 and found_metadata.namespaced_storage_objects=1;
  assert not exists (select from backlot_deletion_private.lookup_verified_receipt(backend,req,repeat('d',64)));
  assert (select count(*)=1 from backlot_deletion_private.lookup_verified_receipt(backend,req,receipt)
    where status='processing' and completed_at is null);
  assert (select count(*)=2 from auth.users);
  assert (select count(*)=2 from storage.objects);
  assert (select count(*)=2 from public.personal_sync_heads);
  raise notice 'PASS: request, exact lease inventory, recording and bounded retry compose without completion';
end;
$fixture$;
