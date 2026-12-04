-- Disposable PostgreSQL fixture only. This models Storage metadata/RLS, NOT
-- actual Supabase Storage bytes, JWT validation, upload limits or REST exposure.
-- Runner concatenates setup, exact contract (without terminal ROLLBACK),
-- and assertions in one isolated psql session; never use on a hosted DB.
create role anon nologin;
create role authenticated nologin;
create schema auth;
create table auth.users(id uuid primary key);
create function auth.uid() returns uuid language sql stable security invoker set search_path=''
as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
grant usage on schema auth to authenticated, anon;
grant execute on function auth.uid() to authenticated, anon;
insert into auth.users values ('11111111-1111-4111-8111-111111111111'),('22222222-2222-4222-8222-222222222222');
create schema storage;
create table storage.buckets(id text primary key, public boolean, file_size_limit bigint, allowed_mime_types text[]);
create table storage.objects(bucket_id text references storage.buckets(id),name text,owner_id text,primary key(bucket_id,name));
alter table storage.objects enable row level security;
grant usage on schema storage to authenticated, anon;
grant select,insert,update,delete on storage.objects to authenticated;
insert into storage.buckets values ('backlot-personal-archive-v2',false,26214400,array['application/zip']);
