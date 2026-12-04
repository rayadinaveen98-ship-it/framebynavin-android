-- Run with psql -X -v ON_ERROR_STOP=1 against a NEW disposable PostgreSQL DB.
-- Synthetic auth.uid and users, actual repository v279 table/RPC and RLS.
-- Never run against a hosted Supabase database. All changes rolled back.
begin;
create role anon nologin;
create role authenticated nologin;
create schema auth;
create table auth.users(id uuid primary key);
create function auth.uid() returns uuid
language sql stable security invoker set search_path = ''
as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
grant usage on schema auth to authenticated, anon;
grant execute on function auth.uid() to authenticated, anon;
insert into auth.users values
 ('11111111-1111-4111-8111-111111111111'),
 ('22222222-2222-4222-8222-222222222222');

\ir ../migrations/20261101_personal_cloud_sync_v279.sql
\ir personal_sync_format_guard.sql

set local role authenticated;
select set_config('request.jwt.claim.sub','11111111-1111-4111-8111-111111111111',true);
do $$
declare
  -- Minimal envelope fixtures; inner record-level verification is Android's
  -- responsibility. These are NOT restorable real Personal backup fixtures.
  legacy text := jsonb_build_object(
    'format','backlot.personal.reminders-with-history','schemaVersion',2,
    'reminders','{}','doneHistory','{}','payloadSha256',repeat('0',64)
  )::text;
  habits text := jsonb_build_object(
    'format','backlot.personal.single-activity-21day','version',3,
    'items',jsonb_build_array(jsonb_build_object('id','synthetic-challenge')),
    'itemsSha256',repeat('0',64)
  )::text;
  v2 text := jsonb_build_object(
    'format','backlot.personal.cloud-bundle','version',2,
    'personal',legacy,'singleActivityChallenges',habits,'contentsSha256',repeat('0',64)
  )::text;
  legacy_sha text := encode(sha256(convert_to(legacy,'UTF8')),'hex');
  v2_sha text := encode(sha256(convert_to(v2,'UTF8')),'hex');
  owner_id uuid := '11111111-1111-4111-8111-111111111111';
  other_id uuid := '22222222-2222-4222-8222-222222222222';
  answer jsonb;
  bad text;
  n bigint;
begin
  answer := public.push_personal_sync_snapshot(null,legacy,legacy_sha);
  if answer->>'status' is distinct from 'accepted' then raise exception 'legacy create failed'; end if;
  answer := public.push_personal_sync_snapshot(1,legacy,legacy_sha);
  if answer->>'status' is distinct from 'accepted' then raise exception 'legacy update failed'; end if;
  answer := public.push_personal_sync_snapshot(2,v2,v2_sha);
  if answer->>'status' is distinct from 'accepted' then raise exception 'version upgrade failed'; end if;
  raise notice 'PASS legacy create/update and upgrade';

  begin
    perform public.push_personal_sync_snapshot(3,legacy,legacy_sha);
    raise exception 'old-client RPC downgrade accepted';
  exception when sqlstate '22023' then null;
  end;
  begin
    update public.personal_sync_heads set payload=legacy,payload_sha256=legacy_sha,revision=4
      where user_id=owner_id;
    raise exception 'direct update downgrade accepted';
  exception when sqlstate '22023' then null;
  end;
  raise notice 'PASS RPC and direct table downgrade blocked';

  answer := public.push_personal_sync_snapshot(2,v2,v2_sha);
  if answer->>'status' is distinct from 'conflict' then raise exception 'stale CAS accepted'; end if;
  begin
    perform public.push_personal_sync_snapshot(3,v2,repeat('f',64));
    raise exception 'incorrect SHA accepted';
  exception when sqlstate '22023' then null;
  end;
  foreach bad in array array[
    (v2::jsonb - 'singleActivityChallenges')::text,
    jsonb_set(v2::jsonb,'{version}','99'::jsonb)::text,
    jsonb_set(v2::jsonb,'{singleActivityChallenges}','null'::jsonb)::text,
    jsonb_set(v2::jsonb,'{singleActivityChallenges}',to_jsonb('{}'::text))::text,
    (v2::jsonb || '{"unknown":true}'::jsonb)::text
  ] loop
    begin
      perform public.push_personal_sync_snapshot(3,bad,encode(sha256(convert_to(bad,'UTF8')),'hex'));
      raise exception 'malformed/future v2 accepted';
    exception when sqlstate '22023' then null;
    end;
  end loop;
  if not exists(select 1 from public.personal_sync_heads where user_id=owner_id
      and revision=3 and payload=v2 and payload_sha256=v2_sha) then
    raise exception 'rejected requests altered current cloud head';
  end if;
  raise notice 'PASS stale CAS, checksum and malformed payload rejection';

  perform set_config('request.jwt.claim.sub',other_id::text,true);
  if exists(select 1 from public.personal_sync_heads where user_id=owner_id) then
    raise exception 'cross-account read accepted';
  end if;
  update public.personal_sync_heads set revision=4,payload=v2,payload_sha256=v2_sha where user_id=owner_id;
  get diagnostics n = row_count;
  if n <> 0 then raise exception 'cross-account update accepted'; end if;
  answer := public.push_personal_sync_snapshot(null,legacy,legacy_sha);
  if answer->>'status' is distinct from 'accepted' then raise exception 'other account legacy create failed'; end if;
  perform set_config('request.jwt.claim.sub',owner_id::text,true);
  if not exists(select 1 from public.personal_sync_heads where user_id=owner_id
      and revision=3 and payload=v2 and payload_sha256=v2_sha) then
    raise exception 'other account affected original head';
  end if;
  raise notice 'PASS isolated second account';
end;
$$;
reset role;
rollback;
\echo PASS: disposable PostgreSQL format guard fixture
