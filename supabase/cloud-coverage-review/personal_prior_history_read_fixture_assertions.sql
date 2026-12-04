-- Append after the exact-CAS fixture's assertions but BEFORE its final
-- rollback, after loading the read contract without its begin/rollback.
-- Uses the same synthetic accounts; never run on hosted data.
set local role authenticated;
select set_config('request.jwt.claim.sub','11111111-1111-4111-8111-111111111111',true);
do $$
declare
    page jsonb;
    second_page jsonb;
    selected jsonb;
    original_hash text;
    original_rev bigint;
    owner_id uuid := auth.uid();
begin
    page := public.list_personal_sync_prior_heads(null,2);
    if jsonb_array_length(page) <> 2 or (page->0->>'revision')::bigint <= (page->1->>'revision')::bigint then
        raise exception 'History page missing or out of order';
    end if;
    if (page->0) ? 'payload' then raise exception 'Metadata listing leaked payload'; end if;
    original_rev := (page->0->>'revision')::bigint;
    original_hash := page->0->>'payload_sha256';
    selected := public.get_personal_sync_prior_head(original_rev,original_hash);
    if selected is null or selected->>'payload_sha256' is distinct from
        encode(sha256(convert_to(selected->>'payload','UTF8')),'hex') then
        raise exception 'Exact prior bytes not returned';
    end if;
    if public.get_personal_sync_prior_head(original_rev,repeat('f',64)) is not null then
        raise exception 'Wrong expected SHA returned bytes';
    end if;
    second_page := public.list_personal_sync_prior_heads((page->1->>'revision')::bigint,2);
    if jsonb_array_length(second_page) <> 2 or
       (second_page->0->>'revision')::bigint >= (page->1->>'revision')::bigint then
        raise exception 'History pagination overlaps';
    end if;
    begin
        perform public.list_personal_sync_prior_heads(null,33);
        raise exception 'Oversized page allowed';
    exception when sqlstate '22023' then null;
    end;
    perform set_config('request.jwt.claim.sub','22222222-2222-4222-8222-222222222222',true);
    if public.list_personal_sync_prior_heads(null,32) <> '[]'::jsonb or
        public.get_personal_sync_prior_head(original_rev,original_hash) is not null then
        raise exception 'Another owner accessed retained history';
    end if;
    perform set_config('request.jwt.claim.sub',owner_id::text,true);
    if not exists(select 1 from public.personal_sync_heads where user_id=owner_id and revision=33) then
        raise exception 'History retrieval altered current head';
    end if;
    raise notice 'PASS bounded metadata paging, exact prior bytes, wrong SHA and foreign owner rejection';
end $$;
reset role;
set local role anon;
do $$ begin
    begin
        perform public.list_personal_sync_prior_heads(null,1);
        raise exception 'Anonymous history listing allowed';
    exception when insufficient_privilege then null;
    end;
    begin
        perform public.get_personal_sync_prior_head(1,repeat('a',64));
        raise exception 'Anonymous history retrieval allowed';
    exception when insufficient_privilege then null;
    end;
end $$;
reset role;
\echo PASS: owner-only prior history retrieval fixture
