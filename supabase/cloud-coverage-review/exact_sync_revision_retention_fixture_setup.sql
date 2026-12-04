-- Disposable PostgreSQL only. Assemble setup + contract (strip its exact
-- begin/rollback lines) + assertions in a single transaction, psql ON_ERROR_STOP.
begin;
create role anon nologin;
create role authenticated nologin;
create schema auth;
create table auth.users(id uuid primary key);
create function auth.uid() returns uuid language sql stable security invoker set search_path=''
as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
grant usage on schema auth to anon,authenticated;
grant execute on function auth.uid() to anon,authenticated;
insert into auth.users values ('11111111-1111-4111-8111-111111111111'),('22222222-2222-4222-8222-222222222222');
\ir ../migrations/20260914174737_creator_snapshot_sync_v123.sql
\ir ../migrations/20261101_personal_cloud_sync_v279.sql
\ir personal_sync_format_guard.sql
-- Seed real-format empty legacy reminder envelope with exact inner checksum.
set local role authenticated;
select set_config('request.jwt.claim.sub','11111111-1111-4111-8111-111111111111',true);
do $$
declare raw text := '{"format":"backlot.personal.reminders","schemaVersion":1,"items":[],"itemsSha256":"' ||
    encode(sha256(convert_to('[]','UTF8')),'hex') || '"}';
begin
    if public.push_personal_sync_snapshot(null,raw,encode(sha256(convert_to(raw,'UTF8')),'hex'))->>'status' <> 'accepted'
        then raise exception 'seed failed'; end if;
end $$;
reset role;
