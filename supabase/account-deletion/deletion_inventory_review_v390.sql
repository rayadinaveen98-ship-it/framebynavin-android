-- REVIEW ONLY. No external Storage API, no deletion, no completion and no deployment.
-- The fence row is a marker, not evidence that every writer is blocked.
begin;

create function backlot_deletion_private.inspect_job_metadata(
  p_backend text, p_request text, p_owner uuid, p_lease uuid, p_phase text
) returns table (
  owner_id uuid, backend_id text, fence_recorded boolean, auth_present boolean,
  archive_heads bigint, personal_prior_heads bigint, personal_heads bigint,
  creator_heads bigint, creator_snapshots bigint, creator_profiles bigint,
  owned_storage_objects bigint, namespaced_storage_objects bigint
)
language plpgsql security invoker set search_path = '' set row_security = off
as $fn$
begin
  -- All counts are from one statement snapshot and an exact current lease.
  -- No caller-controlled identifiers, no rows or object paths returned.
  -- row_security=off does NOT bypass RLS. It errors if the caller would see
  -- filtered inventory, rather than treating hidden rows as zero.
  return query
  select j.user_id, j.backend_id,
    exists(select 1 from backlot_deletion_private.account_fences f
      where f.request_id=j.request_id and f.backend_id=j.backend_id and f.user_id=j.user_id),
    exists(select 1 from auth.users u where u.id=j.user_id),
    (select count(*) from public.personal_archive_v2_heads r where r.user_id=j.user_id),
    (select count(*) from backlot_sync_private.personal_prior_heads r where r.user_id=j.user_id),
    (select count(*) from public.personal_sync_heads r where r.user_id=j.user_id),
    (select count(*) from public.creator_sync_heads r where r.user_id=j.user_id),
    (select count(*) from public.creator_sync_snapshots r where r.user_id=j.user_id),
    (select count(*) from public.creator_profiles r where r.user_id=j.user_id),
    (select count(*) from storage.objects o where o.owner_id=j.user_id::text or o.owner=j.user_id),
    (select count(*) from storage.objects o
      where o.name=j.user_id::text or pg_catalog.starts_with(o.name,j.user_id::text || '/'))
   from backlot_deletion_private.jobs j
  where j.backend_id=p_backend and j.request_id=p_request and j.user_id=p_owner
    and j.status='processing' and j.lease_token=p_lease and j.phase=p_phase
    and j.lease_expires_at > clock_timestamp();
end;
$fn$;

revoke all on function backlot_deletion_private.inspect_job_metadata(text,text,uuid,uuid,text)
  from public, anon, authenticated;
rollback;
