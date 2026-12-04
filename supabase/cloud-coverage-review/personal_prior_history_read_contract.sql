-- REVIEW ONLY; run in a disposable transaction after exact_sync_revision_retention.sql.
-- Metadata listing and exact retrieval, not restore authority or a deployment.
begin;

create function backlot_sync_private.list_personal_prior_heads(
    p_before_revision bigint, p_limit integer
) returns jsonb language plpgsql security definer set search_path='' as $$
declare
    u uuid := auth.uid();
    result jsonb;
begin
    if u is null then raise exception 'Authentication required' using errcode='42501'; end if;
    if p_limit is null or p_limit not between 1 and 32 or
       (p_before_revision is not null and p_before_revision <= 0) then
        raise exception 'Invalid history page' using errcode='22023';
    end if;
    -- Owner lock matches exact push serialization; prevents read during
    -- account removal if all deletion operations obey same lock protocol.
    perform 1 from auth.users where id=u for share;
    if not found then raise exception 'Account unavailable' using errcode='42501'; end if;
    select coalesce(jsonb_agg(jsonb_build_object(
        'revision', h.revision, 'payload_sha256', h.payload_sha256,
        'bytes', octet_length(h.payload), 'updated_at', h.updated_at,
        'retained_at', h.retained_at) order by h.revision desc),'[]'::jsonb)
    into result from (
        select revision,payload_sha256,payload,updated_at,retained_at
        from backlot_sync_private.personal_prior_heads where user_id=u
        and (p_before_revision is null or revision < p_before_revision)
        order by revision desc limit p_limit
    ) h;
    return result;
end;
$$;

create function backlot_sync_private.get_personal_prior_head(
    p_revision bigint, p_expected_sha256 text
) returns jsonb language plpgsql security definer set search_path='' as $$
declare
    u uuid := auth.uid();
    item backlot_sync_private.personal_prior_heads%rowtype;
begin
    if u is null then raise exception 'Authentication required' using errcode='42501'; end if;
    if p_revision is null or p_revision <= 0 or p_expected_sha256 is null
       or p_expected_sha256 !~ '^[a-f0-9]{64}$' then
        raise exception 'Invalid history selection' using errcode='22023';
    end if;
    perform 1 from auth.users where id=u for share;
    if not found then raise exception 'Account unavailable' using errcode='42501'; end if;
    select * into item from backlot_sync_private.personal_prior_heads
        where user_id=u and revision=p_revision and payload_sha256=p_expected_sha256;
    if not found then return null; end if;
    if item.payload_sha256 is distinct from encode(sha256(convert_to(item.payload,'UTF8')),'hex') then
        raise exception 'Retained copy integrity mismatch' using errcode='22023';
    end if;
    return jsonb_build_object('revision',item.revision,'payload_sha256',item.payload_sha256,
        'payload',item.payload,'updated_at',item.updated_at,'retained_at',item.retained_at);
end;
$$;

create function public.list_personal_sync_prior_heads(
    p_before_revision bigint, p_limit integer
) returns jsonb language sql security invoker set search_path='' as $$
    select backlot_sync_private.list_personal_prior_heads($1,$2);
$$;
create function public.get_personal_sync_prior_head(
    p_revision bigint, p_expected_sha256 text
) returns jsonb language sql security invoker set search_path='' as $$
    select backlot_sync_private.get_personal_prior_head($1,$2);
$$;

revoke all on function backlot_sync_private.list_personal_prior_heads(bigint,integer),
    backlot_sync_private.get_personal_prior_head(bigint,text),
    public.list_personal_sync_prior_heads(bigint,integer),
    public.get_personal_sync_prior_head(bigint,text) from public,anon,authenticated;
grant execute on function backlot_sync_private.list_personal_prior_heads(bigint,integer),
    backlot_sync_private.get_personal_prior_head(bigint,text),
    public.list_personal_sync_prior_heads(bigint,integer),
    public.get_personal_sync_prior_head(bigint,text) to authenticated;

-- No direct table grants; no arbitrary user_id parameter; no mutation/expiry.
-- Historical revisions must never be passed off as current heads, and legacy
-- payloads must never imply challenge coverage. Client must decode/check bytes.
-- BLOCKED for rollout until actual session liveness + persistent deletion fence,
-- history lifecycle/retention decisions, and real authenticated QA are certified.
rollback;
