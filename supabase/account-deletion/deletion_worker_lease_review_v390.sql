-- REVIEW ONLY, apply after V390 queue draft in disposable PostgreSQL.
-- No role grants, data cleanup, public API, or hosted installation.
begin;

create function backlot_deletion_private.claim_worker_job(
  p_backend text, p_request text, p_lease_ms integer
) returns table (
  request_id text, backend_id text, user_id uuid, phase text,
  failures integer, removed_media integer, lease_token uuid
)
language plpgsql security invoker set search_path = ''
as $fn$
begin
  if p_backend is null or p_backend !~ '^[a-z0-9]{20}$' or
     p_request is null or p_request !~ '^[A-Za-z0-9_-]{12,100}$' or
     p_lease_ms is null or p_lease_ms not between 1000 and 120000 then
    raise exception 'Invalid worker claim';
  end if;

  -- Expired workers consume the same failure budget as explicit failures.
  -- Advancing with an old token remains impossible after reacquisition.
  update backlot_deletion_private.jobs j
     set status='needs_support', failures=5, lease_token=null, lease_expires_at=null
   where j.request_id=p_request and j.backend_id=p_backend and j.status='processing'
     and j.lease_expires_at <= clock_timestamp() and j.failures >= 4;

  return query
  update backlot_deletion_private.jobs j
     set status='processing',
         failures=j.failures + case when j.status='processing' then 1 else 0 end,
         lease_token=gen_random_uuid(),
         lease_expires_at=clock_timestamp() + p_lease_ms * interval '1 millisecond'
   where j.request_id=p_request and j.backend_id=p_backend and j.failures < 5
     and ((j.status in ('requested','retry_wait') and j.next_attempt_at <= clock_timestamp()) or
          (j.status='processing' and j.failures < 4 and j.lease_expires_at <= clock_timestamp()))
   returning j.request_id, j.backend_id, j.user_id, j.phase, j.failures, j.removed_media, j.lease_token;
end;
$fn$;

create function backlot_deletion_private.checkpoint_worker_job(
  p_backend text, p_request text, p_owner uuid, p_lease uuid,
  p_phase text, p_next text, p_removed integer
) returns boolean
language plpgsql security invoker set search_path = ''
as $fn$
begin
  -- Only the existing worker's transitions, never terminal completion.
  if not coalesce(
       (p_phase='fence' and p_next='media') or
       (p_phase='media' and p_next in ('media','rows')) or
       (p_phase='rows' and p_next='auth') or
       (p_phase='auth' and p_next='complete'), false
     ) or p_removed is null or p_removed not between 0 and 10000 then
    raise exception 'Invalid worker checkpoint';
  end if;

  update backlot_deletion_private.jobs j
     set status='requested', phase=p_next, removed_media=p_removed,
         next_attempt_at=clock_timestamp(), lease_token=null, lease_expires_at=null
   where j.request_id=p_request and j.backend_id=p_backend and j.user_id=p_owner
     and j.phase=p_phase and j.lease_token=p_lease and j.status='processing'
     and j.lease_expires_at > clock_timestamp()
     and ((p_phase='media' and p_next='media' and p_removed-j.removed_media between 1 and 100) or
          ((p_phase<>'media' or p_next<>'media') and p_removed=j.removed_media))
     and exists (
       select 1 from backlot_deletion_private.account_fences f
        where f.request_id=j.request_id and f.backend_id=j.backend_id and f.user_id=j.user_id
     );
  return found;
end;
$fn$;

create function backlot_deletion_private.fail_worker_job(
  p_backend text, p_request text, p_owner uuid, p_lease uuid, p_phase text
) returns boolean
language plpgsql security invoker set search_path = ''
as $fn$
begin
  update backlot_deletion_private.jobs j
     set status=case when j.failures >= 4 then 'needs_support' else 'retry_wait' end,
         next_attempt_at=clock_timestamp() + (30000 * (1 << j.failures)) * interval '1 millisecond',
         failures=j.failures+1, lease_token=null, lease_expires_at=null
   where j.request_id=p_request and j.backend_id=p_backend and j.user_id=p_owner
     and j.phase=p_phase and j.lease_token=p_lease and j.status='processing'
     and j.lease_expires_at > clock_timestamp() and j.failures < 5;
  return found;
end;
$fn$;

revoke all on function backlot_deletion_private.claim_worker_job(text,text,integer) from public, anon, authenticated;
revoke all on function backlot_deletion_private.checkpoint_worker_job(text,text,uuid,uuid,text,text,integer) from public, anon, authenticated;
revoke all on function backlot_deletion_private.fail_worker_job(text,text,uuid,uuid,text) from public, anon, authenticated;
rollback;
