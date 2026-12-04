-- Contract transaction already open. Synthetic identities only.
set local role authenticated;
select set_config('request.jwt.claim.sub','11111111-1111-4111-8111-111111111111',true);
do $$
declare
 a text := '11111111-1111-4111-8111-111111111111';
 b text := '22222222-2222-4222-8222-222222222222';
 p1 text := a || '/v2-aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.zip';
 p2 text := a || '/v2-bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb.zip';
 p3 text := b || '/v2-cccccccc-cccc-4ccc-8ccc-cccccccccccc.zip';
 missing text := a || '/v2-dddddddd-dddd-4ddd-8ddd-dddddddddddd.zip';
 h1 text := repeat('1',64);
 h2 text := repeat('2',64);
 result jsonb;
 n bigint;
begin
 insert into storage.objects values ('backlot-personal-archive-v2',p1,a),('backlot-personal-archive-v2',p2,a);
 begin
   insert into storage.objects values ('backlot-personal-archive-v2',p3,a);
   raise exception 'cross-account upload allowed';
 exception when insufficient_privilege then null;
 end;
 begin
   insert into storage.objects values ('backlot-personal-archive-v2',p1,a);
   raise exception 'duplicate immutable object allowed';
 exception when unique_violation then null;
 end;
 update storage.objects set owner_id=b where name=p1;
 get diagnostics n=row_count;
 if n<>0 then raise exception 'object mutation accepted'; end if;
 delete from storage.objects where name=p1;
 get diagnostics n=row_count;
 if n<>0 then raise exception 'object deletion accepted'; end if;
 raise notice 'PASS immutable owner-prefixed storage metadata';
 begin
   perform public.claim_personal_archive_v2_head(null,null,missing,h1);
   raise exception 'missing object accepted';
 exception when insufficient_privilege then null;
 end;
 result:=public.claim_personal_archive_v2_head(null,null,p1,h1);
 if result is distinct from '{"status":"accepted","revision":1}'::jsonb then raise exception 'first claim failed'; end if;
 result:=public.claim_personal_archive_v2_head(null,null,p2,h2);
 if result->>'status' is distinct from 'conflict' then raise exception 'duplicate initial claim accepted'; end if;
 begin
   update public.personal_archive_v2_heads set revision=99;
   raise exception 'direct head mutation accepted';
 exception when insufficient_privilege then null;
 end;
 result:=public.claim_personal_archive_v2_head(1,h2,p2,h2);
 if result->>'status' is distinct from 'conflict' then raise exception 'wrong prior hash accepted'; end if;
 result:=public.claim_personal_archive_v2_head(1,h1,p2,h2);
 if result is distinct from '{"status":"accepted","revision":2}'::jsonb then raise exception 'valid revision advance failed'; end if;
 result:=public.claim_personal_archive_v2_head(1,h1,p1,h1);
 if result->>'status' is distinct from 'conflict' then raise exception 'stale revision accepted'; end if;
 if (select count(*) from storage.objects where name in (p1,p2))<>2 then raise exception 'prior copy missing'; end if;
 raise notice 'PASS archive CAS and prior copy preservation';
 perform set_config('request.jwt.claim.sub',b,true);
 if exists(select 1 from public.personal_archive_v2_heads) or exists(select 1 from storage.objects) then
   raise exception 'cross-account read allowed';
 end if;
 begin
   perform public.claim_personal_archive_v2_head(null,null,p1,h1);
   raise exception 'cross-account claim accepted';
 exception when invalid_parameter_value then null;
 end;
 insert into storage.objects values ('backlot-personal-archive-v2',p3,b);
 result:=public.claim_personal_archive_v2_head(null,null,p3,h1);
 if result is distinct from '{"status":"accepted","revision":1}'::jsonb then raise exception 'second account claim failed'; end if;
 perform set_config('request.jwt.claim.sub',a,true);
 if not exists(select 1 from public.personal_archive_v2_heads where user_id=a::uuid and revision=2 and object_path=p2 and payload_sha256=h2) then
   raise exception 'second account affected original head';
 end if;
 raise notice 'PASS isolated second identity';
end;
$$;
reset role;
set local role anon;
do $$
begin
  begin
    perform public.claim_personal_archive_v2_head(null,null,'invalid',repeat('1',64));
    raise exception 'anonymous RPC granted';
  exception when insufficient_privilege then null;
  end;
  begin
    perform 1 from public.personal_archive_v2_heads;
    raise exception 'anonymous head read granted';
  exception when insufficient_privilege then null;
  end;
  raise notice 'PASS anonymous access denied';
end;
$$;
reset role;
rollback;
\echo PASS: disposable PostgreSQL archive contract fixture
