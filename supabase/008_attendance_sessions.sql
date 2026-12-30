-- 008_attendance_sessions.sql — Phase 5: attendance sessions and NFC scan logs.
-- Additive and idempotent. Does not modify existing tables.
-- Attendance rows themselves stay in public.attendance (the authoritative record),
-- which already enforces UNIQUE(student_id, class_id, date) and its own RLS.
-- SECURITY: a scan is attendance evidence, not identity proof (see
-- UidCardAuthenticator.java). Scan logs are append-only for audit.

-- ── attendance_sessions ───────────────────────────────────────────
create table if not exists public.attendance_sessions (
    id            uuid primary key,                          -- client-generated UUID
    class_id      uuid not null references public.classes(id) on delete cascade,
    owner_id      uuid not null references auth.users(id) on delete cascade,
    session_date  date not null,
    status        text not null default 'open' check (status in ('open', 'closed')),
    created_at    timestamptz not null default now(),
    closed_at     timestamptz,
    check ((status = 'open' and closed_at is null) or (status = 'closed' and closed_at is not null))
);

-- At most one OPEN session per class at a time.
create unique index if not exists idx_one_open_session_per_class
    on public.attendance_sessions (class_id) where status = 'open';
create index if not exists idx_attendance_sessions_owner on public.attendance_sessions (owner_id);

alter table public.attendance_sessions enable row level security;

drop policy if exists "sessions_select_own" on public.attendance_sessions;
create policy "sessions_select_own" on public.attendance_sessions for select
    using (owner_id = auth.uid());

drop policy if exists "sessions_insert_via_class" on public.attendance_sessions;
create policy "sessions_insert_via_class" on public.attendance_sessions for insert
    with check (owner_id = auth.uid() and exists (
        select 1 from public.classes c
        where c.id = attendance_sessions.class_id and c.owner_id = auth.uid()));

drop policy if exists "sessions_update_own" on public.attendance_sessions;
create policy "sessions_update_own" on public.attendance_sessions for update
    using (owner_id = auth.uid()) with check (owner_id = auth.uid());

drop policy if exists "sessions_delete_own" on public.attendance_sessions;
create policy "sessions_delete_own" on public.attendance_sessions for delete
    using (owner_id = auth.uid());

-- ── nfc_scan_logs (append-only) ───────────────────────────────────
create table if not exists public.nfc_scan_logs (
    id                 uuid primary key,
    session_id         uuid not null references public.attendance_sessions(id) on delete cascade,
    student_id         uuid references public.students(id) on delete set null,
    card_identifier    text not null check (length(card_identifier) between 4 and 64),
    scanned_at         timestamptz not null,
    scan_status        text not null check (scan_status in (
                           'RECORDED', 'ALREADY_RECORDED', 'UNKNOWN_CARD',
                           'STUDENT_NOT_IN_CLASS', 'SESSION_CLOSED')),
    device_identifier  text,
    created_at         timestamptz not null default now()
);

create index if not exists idx_nfc_scan_logs_session on public.nfc_scan_logs (session_id);

alter table public.nfc_scan_logs enable row level security;

-- Visible and writable only through a session the caller owns.
drop policy if exists "scan_logs_select_via_session" on public.nfc_scan_logs;
create policy "scan_logs_select_via_session" on public.nfc_scan_logs for select
    using (exists (select 1 from public.attendance_sessions s
                   where s.id = nfc_scan_logs.session_id and s.owner_id = auth.uid()));

drop policy if exists "scan_logs_insert_via_session" on public.nfc_scan_logs;
create policy "scan_logs_insert_via_session" on public.nfc_scan_logs for insert
    with check (exists (select 1 from public.attendance_sessions s
                        where s.id = nfc_scan_logs.session_id and s.owner_id = auth.uid())
      -- Phase 7 review fix: a logged student must be enrolled in the session's class (NULL = unknown card).
      and (nfc_scan_logs.student_id is null or exists (
            select 1 from public.attendance_sessions s2
            join public.students st on st.class_id = s2.class_id
            where s2.id = nfc_scan_logs.session_id
              and st.id = nfc_scan_logs.student_id)));

-- No update or delete policies: the audit trail cannot be edited through the API.

-- No anon access. Grants match the existing tables.
revoke all on public.attendance_sessions from anon;
revoke all on public.nfc_scan_logs       from anon;
grant select, insert, update, delete on public.attendance_sessions to authenticated;
grant select, insert                 on public.nfc_scan_logs       to authenticated;
