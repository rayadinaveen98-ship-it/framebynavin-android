-- Disposable PostgreSQL only. Run in the SAME ROLLBACK transaction as review DDL.
do $fixture$
declare
  a constant uuid := '11111111-1111-4111-8111-111111111111';
  b constant uuid := '22222222-2222-4222-8222-222222222222';
  target constant text := 'aaaaaaaaaaaaaaaaaaaa';
  another_backend constant text := 'bbbbbbbbbbbbbbbbbbbb';
  request_a constant text := 'synthetic-request-A';
  request_b constant text := 'synthetic-request-B';
  first uuid;
  current_token uuid;
  attempt integer;
begin
  if current_database() <> 'backlot_g3_deletion_ephemeral' then
    raise exception 'Wrong database for deletion lease fixture';
  end if;
  insert into backlot_deletion_private.jobs (request_id, backend_id, user_id)
  values (request_a,target,a), (request_b,another_backend,b);

  assert not exists (select 1 from backlot_deletion_private.claim_worker_job(another_backend,request_a,120000));
  select w.lease_token into strict first from backlot_deletion_private.claim_worker_job(target,request_a,120000) w;
  assert not exists (select 1 from backlot_deletion_private.claim_worker_job(target,request_a,120000));
  assert not backlot_deletion_private.checkpoint_worker_job(target,request_a,a,first,'fence','media',0);
  insert into backlot_deletion_private.account_fences(backend_id,user_id,request_id) values(target,a,request_a);
  assert not backlot_deletion_private.checkpoint_worker_job(target,request_a,b,first,'fence','media',0);
  assert backlot_deletion_private.checkpoint_worker_job(target,request_a,a,first,'fence','media',0);
  select w.lease_token into strict current_token from backlot_deletion_private.claim_worker_job(target,request_a,120000) w;
  assert current_token <> first;
  assert not backlot_deletion_private.checkpoint_worker_job(target,request_a,a,first,'media','media',1);
  assert not backlot_deletion_private.checkpoint_worker_job(target,request_a,a,current_token,'media','media',101);
  assert backlot_deletion_private.checkpoint_worker_job(target,request_a,a,current_token,'media','media',1);

  -- Advance fixture time only by moving the row's deadline with the test role.
  select w.lease_token into strict first from backlot_deletion_private.claim_worker_job(target,request_a,120000) w;
  update backlot_deletion_private.jobs set lease_expires_at=clock_timestamp()-interval '1 second' where request_id=request_a;
  assert not backlot_deletion_private.fail_worker_job(target,request_a,a,first,'media');
  select w.lease_token, w.failures into strict current_token,attempt
    from backlot_deletion_private.claim_worker_job(target,request_a,120000) w;
  assert current_token <> first and attempt=1;
  assert backlot_deletion_private.fail_worker_job(target,request_a,a,current_token,'media');
  assert not exists (select 1 from backlot_deletion_private.claim_worker_job(target,request_a,120000));
  update backlot_deletion_private.jobs set next_attempt_at=clock_timestamp()-interval '1 second',failures=4 where request_id=request_a;
  perform backlot_deletion_private.claim_worker_job(target,request_a,120000);
  update backlot_deletion_private.jobs set lease_expires_at=clock_timestamp()-interval '1 second' where request_id=request_a;
  assert not exists (select 1 from backlot_deletion_private.claim_worker_job(target,request_a,120000));
  assert (select status='needs_support' and failures=5 and removed_media=1 and lease_token is null
          from backlot_deletion_private.jobs where request_id=request_a);
  assert (select status='requested' and failures=0 and user_id=b
          from backlot_deletion_private.jobs where request_id=request_b);
  assert not has_function_privilege('anon','backlot_deletion_private.claim_worker_job(text,text,integer)','execute');
  assert not has_function_privilege('authenticated','backlot_deletion_private.claim_worker_job(text,text,integer)','execute');
  raise notice 'PASS: lease acquisition, expiry, exact checkpoint, retry budget and independent owner';
end;
$fixture$;
