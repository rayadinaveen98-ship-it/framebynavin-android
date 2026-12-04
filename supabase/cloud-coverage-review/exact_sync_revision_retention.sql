-- REVIEW ONLY. Disposable fixture or separately approved Lab migration.
-- Requires v123, v279 and personal_sync_format_guard.sql.
-- Cutover deliberately disables old write APIs/direct DML; do NOT deploy
-- before coordinated client rollout, deletion inventory and retention review.
begin;
create schema backlot_sync_private;
revoke all on schema backlot_sync_private from public, anon, authenticated;

create table backlot_sync_private.personal_prior_heads (
    user_id uuid not null references auth.users(id) on delete cascade,
    revision bigint not null check (revision > 0),
    payload text not null check (octet_length(payload) between 1 and 8000000),
    payload_sha256 text not null check (payload_sha256 ~ '^[a-f0-9]{64}$'),
    updated_at timestamptz not null,
    retained_at timestamptz not null default now(),
    primary key(user_id,revision)
);
alter table backlot_sync_private.personal_prior_heads enable row level security;
revoke all on backlot_sync_private.personal_prior_heads from public, anon, authenticated;

-- Serialize initial creation and subsequent mutations by authenticated owner.
-- Session liveness and G3.04 deletion fence are separate activation gates.
create function backlot_sync_private.push_personal_exact(
    p_expected_revision bigint, p_expected_sha256 text, p_payload text, p_payload_sha256 text
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    u uuid := auth.uid();
    prior public.personal_sync_heads%rowtype;
    result jsonb;
    retained_count bigint;
    retained_bytes bigint;
begin
    if u is null then raise exception 'Authentication required' using errcode = '42501'; end if;
    if (p_expected_revision is null) <> (p_expected_sha256 is null)
       or (p_expected_revision is not null and p_expected_revision <= 0)
       or (p_expected_sha256 is not null and p_expected_sha256 !~ '^[0-9a-f]{64}$')
       or p_payload_sha256 is distinct from encode(sha256(convert_to(p_payload,'UTF8')),'hex')
       or public.backlot_personal_payload_generation(p_payload) <> 2 then
       raise exception 'Invalid exact Personal request' using errcode = '22023';
    end if;
    perform 1 from auth.users where id=u for update;
    if not found then raise exception 'Account unavailable' using errcode='42501'; end if;
    select * into prior from public.personal_sync_heads where user_id=u for update;
    if found then
        if prior.revision is distinct from p_expected_revision or
            prior.payload_sha256 is distinct from p_expected_sha256 then
            return jsonb_build_object('status','conflict','revision',prior.revision);
        end if;
        if prior.payload_sha256 = p_payload_sha256 and prior.payload = p_payload then
            return jsonb_build_object('status','unchanged','revision',prior.revision);
        end if;
        if prior.payload_sha256 is distinct from encode(sha256(convert_to(prior.payload,'UTF8')),'hex') then
            raise exception 'Prior head integrity requires review' using errcode='22023';
        end if;
        select count(*),coalesce(sum(octet_length(payload)),0) into retained_count,retained_bytes
            from backlot_sync_private.personal_prior_heads where user_id=u;
        -- PROVISIONAL safety ceiling for review, not a selected product quota.
        -- Never silently evict originals; refuse overwrite if ceiling reached.
        if retained_count >= 32 or retained_bytes + octet_length(prior.payload) > 67108864 then
            return jsonb_build_object('status','retention_review_required','revision',prior.revision);
        end if;
        insert into backlot_sync_private.personal_prior_heads(user_id,revision,payload,payload_sha256,updated_at)
            values(u,prior.revision,prior.payload,prior.payload_sha256,prior.updated_at);
    elsif p_expected_revision is not null then
        return jsonb_build_object('status','conflict','revision',0);
    end if;
    result := public.push_personal_sync_snapshot(p_expected_revision,p_payload,p_payload_sha256);
    if result->>'status' is distinct from 'accepted' then
        raise exception 'Exact Personal write did not commit' using errcode='40001';
    end if;
    return result;
end;
$$;

create function backlot_sync_private.push_creator_exact(
    p_expected_revision bigint, p_expected_content_sha256 text,
    p_content_sha256 text, p_payload_sha256 text, p_schema_version integer,
    p_payload text, p_captured_at timestamptz, p_app_version text,
    p_project_count integer, p_idea_count integer, p_device_id text
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    u uuid := auth.uid();
    prior public.creator_sync_heads%rowtype;
begin
    if u is null then raise exception 'Authentication required' using errcode='42501'; end if;
    if (p_expected_revision is null) <> (p_expected_content_sha256 is null)
        or (p_expected_revision is not null and p_expected_revision <= 0)
        or (p_expected_content_sha256 is not null and p_expected_content_sha256 !~ '^[0-9a-f]{64}$')
        or p_payload_sha256 is distinct from encode(sha256(convert_to(p_payload,'UTF8')),'hex')
        or p_payload_sha256 is null or p_payload is null then
        raise exception 'Invalid exact Creator request' using errcode='22023';
    end if;
    perform 1 from auth.users where id=u for update;
    if not found then raise exception 'Account unavailable' using errcode='42501'; end if;
    select * into prior from public.creator_sync_heads where user_id=u for update;
    if found then
        if prior.revision is distinct from p_expected_revision or
            prior.content_sha256 is distinct from p_expected_content_sha256 then
            return jsonb_build_object('status','conflict','revision',prior.revision,'content_sha256',prior.content_sha256);
        end if;
    elsif p_expected_revision is not null then
        return jsonb_build_object('status','conflict','revision',0,'content_sha256',null);
    end if;
    -- Existing v123 immutable revision table retains prior snapshots.
    return public.push_creator_sync_snapshot(p_expected_content_sha256,p_content_sha256,
        p_payload_sha256,p_schema_version,p_payload,p_captured_at,p_app_version,
        p_project_count,p_idea_count,p_device_id);
end;
$$;

-- Public invoker wrappers; private schema must not be exposed by Data API.
create function public.push_personal_sync_snapshot_exact(
    p_expected_revision bigint, p_expected_sha256 text, p_payload text, p_payload_sha256 text
) returns jsonb language sql security invoker set search_path = '' as $$
    select backlot_sync_private.push_personal_exact($1,$2,$3,$4);
$$;
create function public.push_creator_sync_snapshot_exact(
    p_expected_revision bigint, p_expected_content_sha256 text,
    p_content_sha256 text, p_payload_sha256 text, p_schema_version integer,
    p_payload text, p_captured_at timestamptz, p_app_version text,
    p_project_count integer, p_idea_count integer, p_device_id text
) returns jsonb language sql security invoker set search_path = '' as $$
    select backlot_sync_private.push_creator_exact($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11);
$$;

revoke all on all functions in schema backlot_sync_private from public, anon, authenticated;
grant usage on schema backlot_sync_private to authenticated;
grant execute on function backlot_sync_private.push_personal_exact(bigint,text,text,text) to authenticated;
grant execute on function backlot_sync_private.push_creator_exact(bigint,text,text,text,integer,text,timestamptz,text,integer,integer,text) to authenticated;
revoke all on function public.push_personal_sync_snapshot_exact(bigint,text,text,text) from public,anon,authenticated;
revoke all on function public.push_creator_sync_snapshot_exact(bigint,text,text,text,integer,text,timestamptz,text,integer,integer,text) from public,anon,authenticated;
grant execute on function public.push_personal_sync_snapshot_exact(bigint,text,text,text) to authenticated;
grant execute on function public.push_creator_sync_snapshot_exact(bigint,text,text,text,integer,text,timestamptz,text,integer,integer,text) to authenticated;

revoke all on function public.push_personal_sync_snapshot(bigint,text,text) from public,anon,authenticated;
revoke all on function public.push_creator_sync_snapshot(text,text,text,integer,text,timestamptz,text,integer,integer,text) from public,anon,authenticated;
revoke all on function public.delete_creator_sync_data() from public,anon,authenticated;
revoke insert,update,delete,truncate,references,trigger on public.personal_sync_heads,
    public.creator_sync_heads,public.creator_sync_snapshots from public,anon,authenticated;
-- Existing owner SELECT grants/RLS remain. No user-facing deletion endpoint
-- replacement is provided here: cutover BLOCKED until approved G3.04 route.
-- Prior-history owner retrieval/deletion policy, capacity and active sessions
-- must be certified before rollout. No live mutation.
rollback;
