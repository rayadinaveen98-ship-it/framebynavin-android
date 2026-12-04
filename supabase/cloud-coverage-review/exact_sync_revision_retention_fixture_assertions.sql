-- Append after exact_sync_revision_retention.sql body, before rollback.
set local role authenticated;
select set_config('request.jwt.claim.sub','11111111-1111-4111-8111-111111111111',true);
do $$
declare
    owner uuid := auth.uid();
    old text;
    old_hash text;
    reminders text;
    personal text;
    habits text;
    bundle text;
    bundle_sha text;
    edited text;
    edited_sha text;
    reply jsonb;
    a text := '{"synthetic":"A"}';
    b text := '{"synthetic":"B"}';
    ah text := encode(sha256(convert_to(a,'UTF8')),'hex');
    bh text := encode(sha256(convert_to(b,'UTF8')),'hex');
    i integer;
    rev bigint := 3;
    prior_sha text;
    next_payload text;
    next_sha text;
begin
    select payload,payload_sha256 into old,old_hash from public.personal_sync_heads where user_id=owner;
    reminders := old;
    personal := jsonb_build_object('format','backlot.personal.reminders-with-history','schemaVersion',2,
      'reminders',reminders,'doneHistory','[]','payloadSha256',encode(sha256(
      convert_to(reminders,'UTF8') || decode('00','hex') || convert_to('[]','UTF8')),'hex'))::text;
    habits := jsonb_build_object('format','backlot.personal.single-activity-21day','version',3,
      'items','[]'::jsonb,'itemsSha256',encode(sha256(convert_to('[]','UTF8')),'hex'))::text;
    bundle := jsonb_build_object('format','backlot.personal.cloud-bundle','version',2,
      'personal',personal,'singleActivityChallenges',habits,'contentsSha256',encode(sha256(
      convert_to(length(personal)::text,'UTF8') || decode('00','hex') || convert_to(personal,'UTF8') ||
      decode('00','hex') || convert_to(length(habits)::text,'UTF8') || decode('00','hex') ||
      convert_to(habits,'UTF8')),'hex'))::text;
    bundle_sha := encode(sha256(convert_to(bundle,'UTF8')),'hex');
    edited := bundle || ' ';
    edited_sha := encode(sha256(convert_to(edited,'UTF8')),'hex');
    reply := public.push_personal_sync_snapshot_exact(1,old_hash,bundle,bundle_sha);
    if reply->>'status' is distinct from 'accepted' then raise exception 'upgrade failed'; end if;
    if public.push_personal_sync_snapshot_exact(1,old_hash,edited,edited_sha)->>'status' is distinct from 'conflict' then raise exception 'stale revision'; end if;
    if public.push_personal_sync_snapshot_exact(2,old_hash,edited,edited_sha)->>'status' is distinct from 'conflict' then raise exception 'wrong expected SHA'; end if;
    if public.push_personal_sync_snapshot_exact(2,bundle_sha,edited,edited_sha)->>'status' is distinct from 'accepted' then raise exception 'overwrite failed'; end if;
    begin
        perform public.push_personal_sync_snapshot(3,bundle,bundle_sha);
        raise exception 'old RPC allowed';
    exception when insufficient_privilege then null; end;
    begin
        update public.personal_sync_heads set revision=4 where user_id=owner;
        raise exception 'direct update allowed';
    exception when insufficient_privilege then null; end;
    begin
        perform 1 from backlot_sync_private.personal_prior_heads;
        raise exception 'history direct read allowed';
    exception when insufficient_privilege then null; end;
    -- Fill the provisional history ceiling without silently pruning.
    prior_sha := edited_sha;
    for i in 2..31 loop
        next_payload := bundle || repeat(' ',i);
        next_sha := encode(sha256(convert_to(next_payload,'UTF8')),'hex');
        if public.push_personal_sync_snapshot_exact(rev,prior_sha,next_payload,next_sha)->>'status' is distinct from 'accepted'
          then raise exception 'retention fill failed at %',rev; end if;
        rev := rev+1; prior_sha := next_sha;
    end loop;
    if public.push_personal_sync_snapshot_exact(rev,prior_sha,bundle,bundle_sha)->>'status' is distinct from 'retention_review_required'
      then raise exception 'retention ceiling not enforced'; end if;
    if not exists(select 1 from public.personal_sync_heads where user_id=owner and revision=rev and payload_sha256=prior_sha)
      then raise exception 'retention refusal altered head'; end if;
    raise notice 'PASS Personal exact CAS, legacy bypass denial, retention ceiling';
    -- Synthetic Creator envelopes exercise revision ABA independently of Android payload codec.
    if public.push_creator_sync_snapshot_exact(null,null,ah,ah,1,a,now(),'fixture',0,0,'A')->>'status' is distinct from 'accepted' then raise exception 'Creator create'; end if;
    if public.push_creator_sync_snapshot_exact(1,ah,bh,bh,1,b,now(),'fixture',0,0,'A')->>'status' is distinct from 'accepted' then raise exception 'Creator B'; end if;
    if public.push_creator_sync_snapshot_exact(2,bh,ah,ah,1,a,now(),'fixture',0,0,'A')->>'status' is distinct from 'accepted' then raise exception 'Creator A again'; end if;
    if public.push_creator_sync_snapshot_exact(1,ah,bh,bh,1,b,now(),'fixture',0,0,'A')->>'status' is distinct from 'conflict' then raise exception 'Creator ABA accepted'; end if;
    begin
        perform public.delete_creator_sync_data();
        raise exception 'old deletion bypass allowed';
    exception when insufficient_privilege then null; end;
    perform set_config('request.jwt.claim.sub','22222222-2222-4222-8222-222222222222',true);
    if exists(select 1 from public.personal_sync_heads where user_id=owner) or
       exists(select 1 from public.creator_sync_heads where user_id=owner) then raise exception 'cross account read'; end if;
    if public.push_personal_sync_snapshot_exact(null,null,bundle,bundle_sha)->>'status' is distinct from 'accepted' then raise exception 'second owner create'; end if;
    raise notice 'PASS Creator exact revision ABA and independent account';
end $$;
reset role;
do $$
begin
    if (select count(*) from backlot_sync_private.personal_prior_heads where user_id='11111111-1111-4111-8111-111111111111') <> 32 then raise exception 'prior revision count'; end if;
    if not exists(select 1 from backlot_sync_private.personal_prior_heads where user_id='11111111-1111-4111-8111-111111111111' and revision=1 and payload::jsonb->>'format'='backlot.personal.reminders') then raise exception 'legacy original lost'; end if;
    if (select count(*) from public.creator_sync_snapshots where user_id='11111111-1111-4111-8111-111111111111') <> 3 then raise exception 'Creator history lost'; end if;
    raise notice 'PASS prior versions retained';
end $$;
set local role anon;
do $$ begin
    begin
        perform public.push_personal_sync_snapshot_exact(null,null,'{}',repeat('0',64));
        raise exception 'anonymous RPC allowed';
    exception when insufficient_privilege then null; end;
end $$;
reset role;
rollback;
\echo PASS: exact revision retention disposable fixture
