-- REVIEW ONLY. Not an executable deployment migration.
-- Prerequisite: provision private backlot-personal-archive-v2 through the
-- supported Storage API, 26214400-byte limit, application/zip only.
-- Validate in isolated Supabase before approval; do not touch live Lab.
-- This adds no automatic sync, backup retention, or account deletion worker.
begin;

do $$
begin
  if not exists (
    select 1 from storage.buckets
    where id = 'backlot-personal-archive-v2'
      and public is false
      and file_size_limit = 26214400
      and allowed_mime_types = array['application/zip']::text[]
  ) then
    raise exception 'Private bounded Personal archive bucket prerequisite missing';
  end if;
end;
$$;

create schema backlot_archive_private;
revoke all on schema backlot_archive_private from public, anon;
grant usage on schema backlot_archive_private to authenticated;

create table public.personal_archive_v2_heads (
  user_id uuid primary key references auth.users(id) on delete cascade,
  revision bigint not null check (revision > 0),
  object_path text not null check (
    object_path ~ ('^' || user_id::text || '/v2-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]zip$')
  ),
  payload_sha256 text not null check (payload_sha256 ~ '^[0-9a-f]{64}$'),
  updated_at timestamptz not null default now()
);
alter table public.personal_archive_v2_heads enable row level security;
revoke all on public.personal_archive_v2_heads from public, anon, authenticated;
grant select on public.personal_archive_v2_heads to authenticated;
create policy personal_archive_v2_read_own on public.personal_archive_v2_heads
  for select to authenticated using ((select auth.uid()) = user_id);

-- Only owner-prefixed immutable object creation and reads. No client UPDATE,
-- DELETE or public access in this draft. Existing policies must be audited
-- for overlap before applying; permissive policies combine with OR.
create policy personal_archive_v2_upload_own on storage.objects
  for insert to authenticated with check (
    bucket_id = 'backlot-personal-archive-v2'
    and owner_id = (select auth.uid())::text
    and name ~ ('^' || (select auth.uid())::text ||
      '/v2-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]zip$')
  );
create policy personal_archive_v2_read_own on storage.objects
  for select to authenticated using (
    bucket_id = 'backlot-personal-archive-v2'
    and owner_id = (select auth.uid())::text
    and name ~ ('^' || (select auth.uid())::text ||
      '/v2-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]zip$')
  );

-- Private privileged implementation; the exposed RPC remains invoker.
-- Direct owner DML on heads is intentionally denied. All claims use one CAS.
-- Verify actual schema exposure and function ownership/grants in isolated QA.
create function backlot_archive_private.claim_head(
  p_expected_revision bigint, p_expected_sha256 text,
  p_new_object_path text, p_new_sha256 text
) returns jsonb language plpgsql security definer set search_path = ''
as $$
declare
  v_owner uuid := (select auth.uid());
  v_revision bigint;
begin
  if v_owner is null then
    raise exception 'Authentication required' using errcode = '28000';
  end if;
  if (p_expected_revision is null) <> (p_expected_sha256 is null)
    or (p_expected_revision is not null and p_expected_revision <= 0)
    or (p_expected_sha256 is not null and p_expected_sha256 !~ '^[0-9a-f]{64}$')
    or p_new_sha256 is null or p_new_sha256 !~ '^[0-9a-f]{64}$'
    or p_new_object_path is null or p_new_object_path !~
      ('^' || v_owner::text || '/v2-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]zip$') then
    raise exception 'Invalid Personal archive claim' using errcode = '22023';
  end if;
  if not exists (
    select 1 from storage.objects
    where bucket_id = 'backlot-personal-archive-v2'
      and name = p_new_object_path and owner_id = v_owner::text
  ) then
    raise exception 'Owned uploaded archive not found' using errcode = '42501';
  end if;
  if p_expected_revision is null then
    insert into public.personal_archive_v2_heads(user_id,revision,object_path,payload_sha256)
      values(v_owner,1,p_new_object_path,p_new_sha256)
      on conflict(user_id) do nothing returning revision into v_revision;
  else
    update public.personal_archive_v2_heads
      set revision = revision + 1, object_path = p_new_object_path,
          payload_sha256 = p_new_sha256, updated_at = now()
      where user_id = v_owner and revision = p_expected_revision
        and payload_sha256 = p_expected_sha256 and object_path <> p_new_object_path
      returning revision into v_revision;
  end if;
  if v_revision is null then return jsonb_build_object('status','conflict'); end if;
  return jsonb_build_object('status','accepted','revision',v_revision);
end;
$$;
revoke all on function backlot_archive_private.claim_head(bigint,text,text,text) from public, anon, authenticated;
grant execute on function backlot_archive_private.claim_head(bigint,text,text,text) to authenticated;

create function public.claim_personal_archive_v2_head(
  p_expected_revision bigint, p_expected_sha256 text,
  p_new_object_path text, p_new_sha256 text
) returns jsonb language sql security invoker set search_path = ''
as $$
  select backlot_archive_private.claim_head(
    p_expected_revision, p_expected_sha256, p_new_object_path, p_new_sha256)
$$;
revoke all on function public.claim_personal_archive_v2_head(bigint,text,text,text) from public, anon, authenticated;
grant execute on function public.claim_personal_archive_v2_head(bigint,text,text,text) to authenticated;

-- Rollback is deliberate. Before deployment: test actual JWT/Storage API
-- owner semantics, private schema exposure, two-account RLS, stale CAS,
-- immutable upload, readback integrity, account deletion fence/inventory.
-- Storage metadata existence is NOT cryptographic proof of archive bytes:
-- Android still verifies exact downloaded SHA and decrypted archive.
-- Failed claims may retain immutable uploaded objects. No auto cleanup.
rollback;
