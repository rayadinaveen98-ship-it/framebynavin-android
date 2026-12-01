-- REVIEW DRAFT ONLY. Not a migration; do not execute against any live project.
-- Backend-specific inventory, roles, write-fence enforcement and reauth adapter
-- must be certified before generating an approved migration.
begin;
create schema if not exists backlot_deletion_private;
revoke all on schema backlot_deletion_private from public, anon, authenticated;

create table backlot_deletion_private.jobs (
    request_id text primary key check (request_id ~ '^[A-Za-z0-9_-]{12,100}$'),
    backend_id text not null check (backend_id ~ '^[a-z0-9]{20}$'),
    user_id uuid not null, -- intentionally no FK to auth.users
    phase text not null default 'fence' check (phase in ('fence','media','rows','auth','complete')),
    status text not null default 'requested' check (status in ('requested','processing','retry_wait','needs_support','completed')),
    failures integer not null default 0 check (failures between 0 and 5),
    removed_media integer not null default 0 check (removed_media between 0 and 10000),
    lease_token uuid,
    lease_expires_at timestamptz,
    next_attempt_at timestamptz not null default clock_timestamp(),
    accepted_at timestamptz not null default clock_timestamp(),
    completed_at timestamptz,
    unique (backend_id, user_id),
    unique (request_id, backend_id, user_id),
    check ((status = 'processing') = (lease_token is not null and lease_expires_at is not null)),
    check ((lease_token is null) = (lease_expires_at is null)),
    check ((status = 'completed') = (completed_at is not null)),
    check (status <> 'completed' or phase = 'complete')
);
alter table backlot_deletion_private.jobs enable row level security;
revoke all on backlot_deletion_private.jobs from public, anon, authenticated;
create index jobs_due_idx on backlot_deletion_private.jobs (next_attempt_at)
    where status in ('requested','retry_wait','processing');

-- Independent fence survives Auth removal. Merely creating this table DOES NOT
-- block writes. Every actual app/RPC/Storage and privileged write path must
-- participate in an independently reviewed fence protocol, including in-flight writes.
create table backlot_deletion_private.account_fences (
    backend_id text not null check (backend_id ~ '^[a-z0-9]{20}$'),
    user_id uuid not null,
    request_id text not null unique,
    established_at timestamptz not null default clock_timestamp(),
    primary key (backend_id, user_id),
    foreign key (request_id, backend_id, user_id)
        references backlot_deletion_private.jobs(request_id, backend_id, user_id)
);
alter table backlot_deletion_private.account_fences enable row level security;
revoke all on backlot_deletion_private.account_fences from public, anon, authenticated;

-- No public RPC, no grants to service_role, no policy permitting client access,
-- no destructive triggers and no direct deletion of storage.objects in this draft.
-- A future server-only adapter must use parameterized transactional operations.
-- Required CAS predicate for every transition: immutable backend/user/request,
-- phase, status='processing', exact lease token, lease_expires_at > clock_timestamp().
-- Claims use DB clock, row locking, and new server-generated token.
-- Job identity must be immutable via adapter and database permissions/constraint
-- review. Status after Auth deletion needs a separate scoped receipt credential.
-- Retention/pruning policy and receipt capability hash are intentionally pending.
rollback; -- draft cannot persist objects even if accidentally run as a whole.
