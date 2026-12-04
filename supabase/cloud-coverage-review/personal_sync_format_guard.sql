-- REVIEW-ONLY candidate, not a migration. Apply only to disposable SQL fixtures.
-- Preserve existing v279 SECURITY INVOKER RPC and owner RLS; guard every
-- INSERT/UPDATE, including direct authenticated table writes and RPC writes.
-- No row backfill, destructive operation, or production enablement.
create or replace function public.backlot_personal_payload_generation(p_payload text)
returns integer
language plpgsql immutable security invoker set search_path = ''
as $$
declare
  v_root jsonb;
  v_personal jsonb;
  v_habits jsonb;
begin
  if p_payload is null or octet_length(p_payload) not between 1 and 8000000 then
    raise exception 'Unsupported Personal payload size' using errcode = '22023';
  end if;
  v_root := p_payload::jsonb;
  if jsonb_typeof(v_root) is distinct from 'object' then
    raise exception 'Unsupported Personal payload envelope' using errcode = '22023';
  end if;
  if v_root->>'format' = 'backlot.personal.reminders' and
      v_root->'schemaVersion' = '1'::jsonb and
      jsonb_typeof(v_root->'items') = 'array' and
      (v_root->>'itemsSha256') ~ '^[a-f0-9]{64}$' then
    return 1;
  elsif v_root->>'format' = 'backlot.personal.reminders-with-history' and
      v_root->'schemaVersion' = '2'::jsonb and
      jsonb_typeof(v_root->'reminders') = 'string' and
      jsonb_typeof(v_root->'doneHistory') = 'string' and
      (v_root->>'payloadSha256') ~ '^[a-f0-9]{64}$' then
    return 1;
  elsif v_root->>'format' = 'backlot.personal.cloud-bundle' and
      v_root->'version' = '2'::jsonb and
      v_root ?& array['format','version','personal','singleActivityChallenges','contentsSha256'] and
      (select count(*) from jsonb_object_keys(v_root)) = 5 and
      jsonb_typeof(v_root->'personal') = 'string' and
      jsonb_typeof(v_root->'singleActivityChallenges') = 'string' and
      (v_root->>'contentsSha256') ~ '^[a-f0-9]{64}$' then
    v_personal := (v_root->>'personal')::jsonb;
    v_habits := (v_root->>'singleActivityChallenges')::jsonb;
    if (v_personal->>'format' = 'backlot.personal.reminders-with-history' and
        v_personal->'schemaVersion' = '2'::jsonb and
        jsonb_typeof(v_personal->'reminders') = 'string' and
        jsonb_typeof(v_personal->'doneHistory') = 'string' and
        (v_personal->>'payloadSha256') ~ '^[a-f0-9]{64}$' and
        v_habits->>'format' = 'backlot.personal.single-activity-21day' and
        v_habits->'version' in ('1'::jsonb,'2'::jsonb,'3'::jsonb) and
        jsonb_typeof(v_habits->'items') = 'array' and
        (v_habits->>'itemsSha256') ~ '^[a-f0-9]{64}$') is true then
      return 2;
    end if;
  end if;
  raise exception 'Unsupported or incomplete Personal payload format' using errcode = '22023';
end;
$$;

create or replace function public.backlot_personal_sync_format_guard()
returns trigger
language plpgsql security invoker set search_path = ''
as $$
declare
  v_new integer;
  v_old integer;
begin
  v_new := public.backlot_personal_payload_generation(new.payload);
  if new.payload_sha256 is distinct from
      encode(sha256(convert_to(new.payload, 'UTF8')), 'hex') then
    raise exception 'Personal snapshot outer checksum mismatch' using errcode = '22023';
  end if;
  if tg_op = 'UPDATE' then
    if new.user_id is distinct from old.user_id then
      raise exception 'Personal snapshot ownership is immutable' using errcode = '42501';
    end if;
    v_old := public.backlot_personal_payload_generation(old.payload);
    if v_new < v_old then
      raise exception 'Personal snapshot format downgrade rejected' using errcode = '22023';
    end if;
    if new.revision is distinct from old.revision + 1 then
      raise exception 'Personal snapshot revision must advance exactly once' using errcode = '22023';
    end if;
  elsif new.revision is distinct from 1::bigint then
    raise exception 'Initial Personal snapshot revision must be one' using errcode = '22023';
  end if;
  return new;
end;
$$;

revoke all on function public.backlot_personal_payload_generation(text) from public, anon;
revoke all on function public.backlot_personal_sync_format_guard() from public, anon;
grant execute on function public.backlot_personal_payload_generation(text) to authenticated;
grant execute on function public.backlot_personal_sync_format_guard() to authenticated;
create trigger backlot_personal_sync_format_guard
before insert or update on public.personal_sync_heads
for each row execute function public.backlot_personal_sync_format_guard();

-- Deliberately narrow guarantee: prevents generation downgrade, malformed
-- envelope and wrong outer SHA; not a complete Android inner codec validator,
-- nor a replacement for RLS/CAS. Direct same-generation owner writes remain
-- possible under old grants; G3.02 must audit that boundary before activation.
-- Never disable the legacy app guard until the backend fence is certified.
