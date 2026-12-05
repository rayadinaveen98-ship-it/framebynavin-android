-- Disposable shape-only fixtures. No FK cascade or actual hosted Auth/Storage service.
do $guard$
begin
  if current_database() <> 'backlot_g3_inventory_ephemeral' then raise exception 'Wrong inventory fixture database'; end if;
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
  target constant text := 'aaaaaaaaaaaaaaaaaaaa';
  req constant text := 'synthetic-request-A';
  l uuid;
  ev record;
begin
  insert into backlot_deletion_private.jobs(request_id,backend_id,user_id) values(req,target,a);
  select lease_token into strict l from backlot_deletion_private.claim_worker_job(target,req,120000);
  insert into auth.users values(a),(b);
  insert into public.personal_archive_v2_heads values(a),(b);
  insert into backlot_sync_private.personal_prior_heads values(a),(a),(b);
  insert into public.personal_sync_heads values(a),(b);
  insert into public.creator_sync_heads values(a),(b);
  insert into public.creator_sync_snapshots values(a),(a),(b);
  insert into public.creator_profiles values(a),(b);
  insert into storage.objects values
    (a::text || '/created-by-service',null,null),
    ('elsewhere/created-by-user',null,a::text),
    ('elsewhere/legacy-owner',a,null),
    (a::text || '/different-owner',b,b::text),
    (b::text || '/other-copy',null,b::text),
    (a::text || '-another/unrelated',null,null);
  select * into strict ev from backlot_deletion_private.inspect_job_metadata(target,req,a,l,'fence');
  assert ev.owner_id=a and ev.backend_id=target and not ev.fence_recorded and ev.auth_present;
  assert ev.archive_heads=1 and ev.personal_prior_heads=2 and ev.personal_heads=1;
  assert ev.creator_heads=1 and ev.creator_snapshots=2 and ev.creator_profiles=1;
  assert ev.owned_storage_objects=2 and ev.namespaced_storage_objects=2;
  assert not exists(select from backlot_deletion_private.inspect_job_metadata(target,req,b,l,'fence'));
  assert not exists(select from backlot_deletion_private.inspect_job_metadata(target,req,a,l,'auth'));
  assert not exists(select from backlot_deletion_private.inspect_job_metadata(target,req,a,b,'fence'));
  insert into backlot_deletion_private.account_fences(backend_id,user_id,request_id) values(target,a,req);
  assert (select fence_recorded from backlot_deletion_private.inspect_job_metadata(target,req,a,l,'fence'));
  update backlot_deletion_private.jobs set lease_expires_at=clock_timestamp()-interval '1 second' where request_id=req;
  assert not exists(select from backlot_deletion_private.inspect_job_metadata(target,req,a,l,'fence'));
  assert (select count(*)=2 from auth.users);
  assert (select count(*)=6 from storage.objects);
  assert not has_function_privilege('authenticated','backlot_deletion_private.inspect_job_metadata(text,text,uuid,uuid,text)','execute');
  raise notice 'PASS: exact private lease, six account tables, complete storage categories and Auth metadata';
end;
$fixture$;
