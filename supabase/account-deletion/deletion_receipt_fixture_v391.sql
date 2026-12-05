-- Synthetic request bindings in disposable PostgreSQL; never use account data.
do $fixture$
declare
  a constant uuid := '11111111-1111-4111-8111-111111111111';
  b constant uuid := '22222222-2222-4222-8222-222222222222';
  session_a constant uuid := '33333333-3333-4333-8333-333333333333';
  backend constant text := 'aaaaaaaaaaaaaaaaaaaa';
  request_a constant text := 'synthetic-request-A';
  request_alt constant text := 'synthetic-request-alt';
  receipt_a constant text := repeat('a',64);
  receipt_alt constant text := repeat('b',64);
  created constant timestamptz := clock_timestamp()-interval '1 second';
  proof_at constant timestamptz := clock_timestamp();
  receipt_until constant timestamptz := clock_timestamp()+interval '1 day'; -- fixture only; not policy
  nonce_hash constant text := repeat('c',64);
begin
  if current_database() <> 'backlot_g3_receipt_ephemeral' then raise exception 'Wrong fixture DB'; end if;
  insert into backlot_deletion_private.request_challenges
    (challenge_id,backend_id,request_id,user_id,session_id,nonce_sha256,receipt_hash,created_at,expires_at)
  values
    ('challenge-start',backend,request_a,a,session_a,nonce_hash,receipt_a,created,created+interval '4 minutes'),
    ('challenge-exact-retry',backend,request_a,a,session_a,nonce_hash,receipt_a,created,created+interval '4 minutes'),
    ('challenge-other-key',backend,request_a,a,session_a,nonce_hash,receipt_alt,created,created+interval '4 minutes'),
    ('challenge-other-job',backend,request_alt,a,session_a,nonce_hash,receipt_a,created,created+interval '4 minutes'),
    ('challenge-expired',backend,request_a,a,session_a,nonce_hash,receipt_a,created-interval '2 minutes',created);
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,b,session_a,'challenge-start',receipt_a,proof_at,receipt_until);
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,a,b,'challenge-start',receipt_a,proof_at,receipt_until);
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-expired',receipt_a,proof_at,receipt_until);
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-start',receipt_a,proof_at,created);
  assert not exists (select from backlot_deletion_private.jobs);
  assert backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-start',receipt_a,proof_at,receipt_until);
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-start',receipt_a,proof_at,receipt_until);
  assert backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-exact-retry',receipt_a,proof_at,receipt_until+interval '1 day');
  assert not backlot_deletion_private.accept_verified_request(backend,request_a,a,session_a,'challenge-other-key',receipt_alt,proof_at,receipt_until);
  assert not backlot_deletion_private.accept_verified_request(backend,request_alt,a,session_a,'challenge-other-job',receipt_a,proof_at,receipt_until);
  assert (select count(*)=1 from backlot_deletion_private.jobs);
  assert (select r.expires_at=receipt_until from backlot_deletion_private.receipt_capabilities r where r.request_id=request_a);
  assert (select count(*)=1 from backlot_deletion_private.lookup_verified_receipt(backend,request_a,receipt_a) s
    where s.status='requested' and s.completed_at is null);
  assert not exists (select from backlot_deletion_private.lookup_verified_receipt(backend,request_a,receipt_alt));
  assert not exists (select from backlot_deletion_private.lookup_verified_receipt(repeat('b',20),request_a,receipt_a));
  -- This fixture contains no auth schema. The receipt continues to expose
  -- only the terminal status and dates from an independently completed job.
  update backlot_deletion_private.jobs j set phase='complete',status='completed',completed_at=clock_timestamp() where j.request_id=request_a;
  assert (select count(*)=1 from backlot_deletion_private.lookup_verified_receipt(backend,request_a,receipt_a) s where s.status='completed' and s.completed_at is not null);
  update backlot_deletion_private.receipt_capabilities r set expires_at=created where r.request_id=request_a;
  assert not exists (select from backlot_deletion_private.lookup_verified_receipt(backend,request_a,receipt_a));
  assert not has_function_privilege('anon','backlot_deletion_private.lookup_verified_receipt(text,text,text)','execute');
  assert not has_function_privilege('authenticated','backlot_deletion_private.accept_verified_request(text,text,uuid,uuid,text,text,timestamptz,timestamptz)','execute');
  raise notice 'PASS: one-use proof, exact request binding, immutable receipt, expiry and private access';
end;
$fixture$;
