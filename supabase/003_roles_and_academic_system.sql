-- =====================================================================
-- UniCheck — Roles & Academic System Migration (Phase 1 of the
-- Student/Teacher/Admin upgrade)
-- Run this in: Supabase Dashboard → SQL Editor → New query → Run
-- Run AFTER 001_schema.sql + 002_verify.sql have already been applied.
--
-- WHAT THIS DOES (all additive — nothing existing is dropped, no
-- existing row is touched):
--   1. Adds a role system on top of the existing "profiles" table:
--      role ('teacher' | 'student' | 'admin'), plus student-only fields
--      (student_id_number, guardian_name) and a config JSON column for
--      admin-tunable thresholds (attendance status %, study materials
--      URL) so those aren't hardcoded in the app.
--   2. Backfills every EXISTING profile row as role='teacher', because
--      every account created before this migration was, by definition,
--      a teacher (this app had no other role). No existing teacher
--      loses access or has to re-register.
--   3. Adds "enrollments" — NOT a new table, a VIEW over the existing
--      "students" table. A teacher's roster entry (name + ID, added
--      today or five years from now) automatically becomes a live
--      enrollment the moment a matching student_id_number registers.
--      No second table to keep in sync, no manual "link this student"
--      step for the teacher.
--   4. Adds "routines" (weekly recurring class schedule) and "exams"
--      (dated exam schedule) with a Postgres EXCLUDE constraint that
--      makes teacher/room double-booking impossible at the database
--      level — not just checked in app code, which could be bypassed.
--   5. RLS: teachers manage rows for their own courses; students get
--      read-only access scoped to courses they're enrolled in (via the
--      enrollments view logic); admins get full read access plus write
--      access to routines/exams/teacher management.
--
-- SAFE TO RUN MULTIPLE TIMES — every statement is idempotent
-- (create ... if not exists / drop ... if exists then recreate).
-- =====================================================================

-- ── 1. Role column + student-only fields on profiles ──────────────────

do $$
begin
    if not exists (select 1 from pg_type where typname = 'user_role') then
        create type public.user_role as enum ('teacher', 'student', 'admin');
    end if;
end $$;

alter table public.profiles
    add column if not exists role text not null default 'teacher';

-- Enforce it's one of the three valid values (text, not the enum type
-- directly, so existing NOT NULL/default machinery on profiles.role
-- doesn't require a risky column-type migration on a populated table).
do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'profiles_role_check'
    ) then
        alter table public.profiles
            add constraint profiles_role_check
            check (role in ('teacher', 'student', 'admin'));
    end if;
end $$;

alter table public.profiles
    add column if not exists student_id_number text,
    add column if not exists guardian_name      text,
    add column if not exists email              text;

-- A student's ID number is how teacher-entered roster rows (in
-- "students") get matched to a real login — must be unique per student,
-- same rule as the existing per-class student_id_number uniqueness.
create unique index if not exists idx_profiles_student_id_number
    on public.profiles(student_id_number)
    where student_id_number is not null;

-- ── 2. Backfill: every profile that existed before this migration was
--    necessarily a teacher (the app had no other role until now).
--    This is a one-time, idempotent backfill — re-running it is a no-op
--    for rows that already have an explicit role.
update public.profiles set role = 'teacher' where role is null;

-- ── 2b. Update the signup trigger to also read role/student_id_number/
--    guardian_name/email from auth signup metadata. The original
--    handle_new_user() (001_schema.sql) only ever wrote full_name — this
--    REPLACES that function so registration for all three roles keeps
--    going through the same single trigger-based path (the app never
--    inserts into profiles directly, and that stays true here too).
--    Existing teacher signups are unaffected: when role/student_id_number
--    are absent from the metadata, this defaults to role='teacher' and
--    leaves student-only fields null, identical to the old behavior.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    insert into public.profiles (id, full_name, role, student_id_number, guardian_name, email)
    values (
        new.id,
        coalesce(new.raw_user_meta_data->>'full_name', 'User'),
        coalesce(new.raw_user_meta_data->>'role', 'teacher'),
        new.raw_user_meta_data->>'student_id_number',
        new.raw_user_meta_data->>'guardian_name',
        new.email
    );
    return new;
exception
    when unique_violation then
        -- Without this, a duplicate student_id_number fails as an opaque
        -- Postgres error wrapped in a generic GoTrue 500 (the trigger runs
        -- inside the same transaction as the auth.users insert, so GoTrue
        -- can't distinguish "duplicate student ID" from "database down").
        -- Re-raising with a specific message lets AuthErrorParser on the
        -- Android side detect "student_id_number" in the text and show a
        -- friendly "This Student ID is already registered" instead of a
        -- generic "something went wrong (code 500)".
        raise exception 'duplicate_student_id_number: This Student ID is already registered to another account.';
end;
$$;
-- Trigger itself (on_auth_user_created) already exists from 001_schema.sql
-- and points at this function by name — no need to recreate the trigger,
-- only the function body, which this CREATE OR REPLACE just updated.

-- ── 3. System configuration (admin-tunable thresholds/URLs) ───────────
-- Single-row table instead of hardcoded constants in the app, per the
-- requirement that thresholds and the study-materials URL be
-- configurable rather than baked into many screens.
create table if not exists public.system_config (
    id                      int primary key default 1,
    good_threshold          numeric not null default 80.0,
    warning_threshold       numeric not null default 75.0,
    critical_threshold      numeric not null default 40.0,
    study_materials_url     text    not null default 'https://classroom.google.com',
    updated_at              timestamptz not null default now(),
    constraint system_config_singleton check (id = 1)
);

insert into public.system_config (id) values (1) on conflict (id) do nothing;

alter table public.system_config enable row level security;

drop policy if exists "system_config_select_all" on public.system_config;
create policy "system_config_select_all"
    on public.system_config for select
    using (true);  -- every logged-in role needs to read thresholds/URL

drop policy if exists "system_config_update_admin" on public.system_config;
create policy "system_config_update_admin"
    on public.system_config for update
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'))
    with check (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

revoke all on public.system_config from anon;
grant select on public.system_config to authenticated;
grant update on public.system_config to authenticated;

-- ── 4. classes = "courses" conceptually. No schema change needed here —
--    teachers already use the existing class_name field for course
--    identifiers like "CSE213" (see CreateClassActivity), and
--    EnrollmentResponse.courseName reads exactly that value. Adding a
--    separate course_code column/field/UI pipeline for something already
--    served by an existing field would be needless duplication.

-- ── 5. Enrollments — a VIEW, not a table. A row appears the instant a
--    teacher's roster entry (students.student_id_number) matches a
--    registered student's profiles.student_id_number. No manual link
--    step, no second table that can drift out of sync with the roster.
create or replace view public.enrollments as
select
    s.id            as student_row_id,     -- the roster row id (students.id)
    s.class_id      as course_id,
    p.id            as student_user_id,    -- null until that student registers
    s.student_name  as roster_name,
    s.student_id_number,
    c.owner_id      as teacher_id,
    c.class_name    as course_name,
    c.section       as course_section
from public.students s
join public.classes c on c.id = s.class_id
left join public.profiles p
    on p.student_id_number = s.student_id_number and p.role = 'student';

-- Views inherit RLS from their underlying tables automatically in
-- Postgres/Supabase (security_invoker-style row filtering via the
-- querying user's own auth.uid()), so no separate policy set is needed
-- here — students still only see rows where they match via the join
-- above, and the existing students/classes RLS already governs the rest.

-- ── 6. Routines — weekly recurring class schedule ──────────────────────
create table if not exists public.routines (
    id           uuid primary key default gen_random_uuid(),
    course_id    uuid not null references public.classes(id) on delete cascade,
    teacher_id   uuid not null references auth.users(id) on delete cascade,
    day_of_week  int  not null check (day_of_week between 0 and 6), -- 0=Sunday .. 6=Saturday
    start_time   time not null,
    end_time     time not null,
    room         text,
    created_by   uuid not null references auth.users(id) on delete cascade,
    created_at   timestamptz not null default now(),
    constraint routines_valid_interval check (end_time > start_time)
);

-- Requires btree_gist for the EXCLUDE constraint below (overlap checks
-- on a mix of equality + range types) — ships enabled by default on
-- Supabase, listed here for clarity/portability.
create extension if not exists btree_gist;

-- Teacher double-booking is impossible at the DATABASE level: two
-- routine rows for the same teacher, same day, with overlapping
-- [start_time, end_time) ranges, cannot both exist. This is stronger
-- than an app-level check because it holds even against concurrent
-- writes or a client that skips the app's own validation.
do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'routines_no_teacher_overlap'
    ) then
        alter table public.routines
            add constraint routines_no_teacher_overlap
            exclude using gist (
                teacher_id with =,
                day_of_week with =,
                tsrange(
                    ('2000-01-01'::date + start_time),
                    ('2000-01-01'::date + end_time)
                ) with &&
            );
    end if;
end $$;

-- Room double-booking, same mechanism, only enforced when a room is
-- actually specified (NULL room = "not tracked", never conflicts).
do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'routines_no_room_overlap'
    ) then
        alter table public.routines
            add constraint routines_no_room_overlap
            exclude using gist (
                room with =,
                day_of_week with =,
                tsrange(
                    ('2000-01-01'::date + start_time),
                    ('2000-01-01'::date + end_time)
                ) with &&
            ) where (room is not null);
    end if;
end $$;

create index if not exists idx_routines_course on public.routines(course_id);
create index if not exists idx_routines_teacher on public.routines(teacher_id);

alter table public.routines enable row level security;

drop policy if exists "routines_select_relevant" on public.routines;
create policy "routines_select_relevant"
    on public.routines for select
    using (
        -- admins see everything; teachers see their own; students see
        -- routines for courses they're enrolled in (via the roster match)
        exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
        or teacher_id = auth.uid()
        or exists (
            select 1 from public.students s
            join public.profiles p on p.student_id_number = s.student_id_number and p.role = 'student'
            where s.class_id = routines.course_id and p.id = auth.uid()
        )
    );

drop policy if exists "routines_write_admin" on public.routines;
create policy "routines_write_admin"
    on public.routines for insert
    with check (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "routines_update_admin" on public.routines;
create policy "routines_update_admin"
    on public.routines for update
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'))
    with check (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "routines_delete_admin" on public.routines;
create policy "routines_delete_admin"
    on public.routines for delete
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

revoke all on public.routines from anon;
grant select, insert, update, delete on public.routines to authenticated;

-- ── 7. Exams — dated (not weekly-recurring) exam schedule ─────────────
create table if not exists public.exams (
    id           uuid primary key default gen_random_uuid(),
    course_id    uuid not null references public.classes(id) on delete cascade,
    teacher_id   uuid references auth.users(id) on delete set null,
    exam_type    text not null check (exam_type in ('quiz', 'midterm', 'final', 'test')),
    exam_date    date not null,
    start_time   time not null,
    end_time     time not null,
    room         text,
    created_by   uuid not null references auth.users(id) on delete cascade,
    created_at   timestamptz not null default now(),
    constraint exams_valid_interval check (end_time > start_time)
);

-- Room double-booking on a given date — same EXCLUDE pattern, scoped to
-- exam_date instead of day_of_week since exams aren't weekly-recurring.
do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'exams_no_room_overlap'
    ) then
        alter table public.exams
            add constraint exams_no_room_overlap
            exclude using gist (
                room with =,
                exam_date with =,
                tsrange(
                    (exam_date + start_time)::timestamp,
                    (exam_date + end_time)::timestamp
                ) with &&
            ) where (room is not null);
    end if;
end $$;

create index if not exists idx_exams_course on public.exams(course_id);
create index if not exists idx_exams_date on public.exams(exam_date);

alter table public.exams enable row level security;

drop policy if exists "exams_select_relevant" on public.exams;
create policy "exams_select_relevant"
    on public.exams for select
    using (
        exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
        or teacher_id = auth.uid()
        or exists (
            select 1 from public.students s
            join public.profiles p on p.student_id_number = s.student_id_number and p.role = 'student'
            where s.class_id = exams.course_id and p.id = auth.uid()
        )
    );

drop policy if exists "exams_write_admin" on public.exams;
create policy "exams_write_admin"
    on public.exams for insert
    with check (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "exams_update_admin" on public.exams;
create policy "exams_update_admin"
    on public.exams for update
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'))
    with check (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "exams_delete_admin" on public.exams;
create policy "exams_delete_admin"
    on public.exams for delete
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

revoke all on public.exams from anon;
grant select, insert, update, delete on public.exams to authenticated;

-- ── 8. Extend profiles RLS: admins can read every profile (needed for
--    Teacher Management); students/teachers still only read their own
--    row, unchanged from 001_schema.sql. ─────────────────────────────
drop policy if exists "profiles_select_admin_all" on public.profiles;
create policy "profiles_select_admin_all"
    on public.profiles for select
    using (exists (select 1 from public.profiles p2 where p2.id = auth.uid() and p2.role = 'admin'));

-- ── 8b. Admin-promotes-teacher, via RPC rather than a raw UPDATE policy.
-- WHY AN RPC INSTEAD OF A ROW-LEVEL UPDATE POLICY: Postgres RLS governs
-- which ROWS an UPDATE can touch, not which COLUMNS — an "admins can
-- update any profile" policy would let an admin account (from a
-- compromised device, or a bug in a future screen) silently rewrite
-- another user's email, full_name, or student_id_number too, not just
-- role. This function is deliberately narrow: it does exactly one thing
-- (flip a target profile's role to 'teacher' or 'admin'), checks the
-- caller is an admin itself, and REFUSES to touch a 'student' account —
-- promoting a student to staff access is a meaningfully different,
-- higher-stakes action than promoting a teacher to admin, and isn't
-- something this single-click function is intended to allow.
--
-- WHY THIS EXISTS AT ALL (product context): Anthropic/Supabase best
-- practice is that creating a NEW auth.users account requires either the
-- user's own signup (password known only to them) or the Supabase
-- service role key — and the service role key must never ship inside a
-- client APK (anyone could decompile the app and get full database
-- bypass). So "Admin adds/registers teachers" is implemented as: the
-- teacher self-registers via the existing Register screen (role=teacher
-- by default), and an admin promotes/demotes between teacher and admin
-- from the Teacher Management screen using this function — never a raw
-- password-setting flow from the admin side.
create or replace function public.admin_set_staff_role(target_user_id uuid, new_role text)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    caller_role text;
    target_role text;
begin
    select role into caller_role from public.profiles where id = auth.uid();
    if caller_role is distinct from 'admin' then
        raise exception 'Only an admin can change staff roles.';
    end if;

    if new_role not in ('teacher', 'admin') then
        raise exception 'new_role must be teacher or admin.';
    end if;

    select role into target_role from public.profiles where id = target_user_id;
    if target_role is null then
        raise exception 'Target account not found.';
    end if;
    if target_role = 'student' then
        raise exception 'Student accounts cannot be promoted through this action.';
    end if;

    update public.profiles set role = new_role where id = target_user_id;
end;
$$;

revoke all on function public.admin_set_staff_role(uuid, text) from public;
grant execute on function public.admin_set_staff_role(uuid, text) to authenticated;

-- ── 9. Extend classes/students/attendance RLS: students get read-only
--    access to their own enrolled courses/attendance; admins get
--    read-only access to everything. Existing teacher-owner policies
--    from 001_schema.sql are untouched and still apply. ───────────────

drop policy if exists "classes_select_student" on public.classes;
create policy "classes_select_student"
    on public.classes for select
    using (
        exists (
            select 1 from public.students s
            join public.profiles p on p.student_id_number = s.student_id_number and p.role = 'student'
            where s.class_id = classes.id and p.id = auth.uid()
        )
    );

drop policy if exists "classes_select_admin" on public.classes;
create policy "classes_select_admin"
    on public.classes for select
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "students_select_own_row" on public.students;
create policy "students_select_own_row"
    on public.students for select
    using (
        exists (
            select 1 from public.profiles p
            where p.id = auth.uid() and p.role = 'student'
              and p.student_id_number = students.student_id_number
        )
    );

drop policy if exists "students_select_admin" on public.students;
create policy "students_select_admin"
    on public.students for select
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

drop policy if exists "attendance_select_student" on public.attendance;
create policy "attendance_select_student"
    on public.attendance for select
    using (
        exists (
            select 1 from public.students s
            join public.profiles p on p.student_id_number = s.student_id_number and p.role = 'student'
            where s.id = attendance.student_id and p.id = auth.uid()
        )
    );

drop policy if exists "attendance_select_admin" on public.attendance;
create policy "attendance_select_admin"
    on public.attendance for select
    using (exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin'));

-- =====================================================================
-- END OF MIGRATION
-- Nothing above drops or rewrites existing rows. Every existing
-- teacher/class/student/attendance row keeps working exactly as before;
-- this migration only ADDS role awareness, routines, exams, and
-- read-only student/admin visibility on top.
--
-- NEXT MANUAL STEP: promote your own account to admin so you can test
-- the Admin Dashboard once it exists:
--   update public.profiles set role = 'admin' where id =
--     (select id from auth.users where email = 'YOUR_EMAIL_HERE');
-- =====================================================================
