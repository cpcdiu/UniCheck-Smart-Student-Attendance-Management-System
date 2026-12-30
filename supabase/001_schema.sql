-- =====================================================================
-- UniCheck — Production Schema Migration (Phase 2)
-- Run this in: Supabase Dashboard → SQL Editor → New query → Run
--
-- WHAT THIS DOES
--   1. Drops the old "teachers" table (plaintext passwords — see audit).
--   2. Creates "profiles" — one row per Supabase Auth user, holding only
--      the display name. Auth itself (email, password hash, sessions,
--      tokens) is entirely handled by Supabase's built-in auth.users —
--      we never touch passwords again, anywhere.
--   3. Recreates classes / students / attendance with owner_id as a
--      real UUID foreign key into auth.users(id), instead of a
--      client-supplied owner_username string.
--   4. Enables Row Level Security on every table and writes policies so
--      Postgres itself — not the app — enforces "you can only see your
--      own data." This holds even if the anon key is extracted from the
--      APK, because access is gated on auth.uid(), which only exists
--      inside a verified, signed JWT that Supabase issued after a real
--      login. There is no "trust the client" step left anywhere.
--
-- SAFE TO RUN ONCE ON A FRESH PROJECT. If you already have data in the
-- old "teachers" table, see the note above the DROP statement below —
-- back it up first if you need it, it is not recoverable after this runs.
-- =====================================================================

-- ── 0. Extensions ───────────────────────────────────────────────────
-- gen_random_uuid() ships with pgcrypto, already enabled by default on
-- every Supabase project — no action needed, listed here for clarity.
create extension if not exists "pgcrypto";

-- ── 1. Drop the old insecure custom-auth table ─────────────────────
-- WARNING: this permanently deletes every row in "teachers", including
-- every plaintext password stored there. That is the point — those
-- passwords should never have existed and must not be migrated forward
-- in any form. Every existing user will need to register again through
-- Supabase Auth (Phase 3 of the Android app handles this UX).
drop table if exists public.teachers cascade;

-- ── 2. profiles — one row per authenticated user ───────────────────
-- id is the SAME uuid as auth.users.id (not a separate identity), so a
-- profile can never exist without a corresponding real Supabase Auth
-- account, and RLS on every other table can join straight to auth.uid().
create table if not exists public.profiles (
    id          uuid primary key references auth.users(id) on delete cascade,
    full_name   text not null,
    created_at  timestamptz not null default now()
);

alter table public.profiles enable row level security;

-- A user may read and update only their own profile row. No one may
-- read anyone else's profile, and no one may insert a profile directly
-- (that happens automatically via the trigger below, immediately after
-- Supabase Auth creates the underlying auth.users row).
drop policy if exists "profiles_select_own" on public.profiles;
create policy "profiles_select_own"
    on public.profiles for select
    using (id = auth.uid());

drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_update_own"
    on public.profiles for update
    using (id = auth.uid())
    with check (id = auth.uid());

-- ── 3. Auto-create a profile row the moment someone signs up ──────
-- This trigger fires on auth.users insert (i.e. right after
-- supabase.auth.signUp() succeeds) and copies the full_name that was
-- passed in as signup metadata into public.profiles. This is the ONLY
-- way rows ever appear in profiles — never a direct client insert.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    insert into public.profiles (id, full_name)
    values (new.id, coalesce(new.raw_user_meta_data->>'full_name', 'Teacher'));
    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute procedure public.handle_new_user();

-- ── 4. classes ──────────────────────────────────────────────────────
create table if not exists public.classes (
    id           uuid primary key,                 -- client-generated UUID (offline-first, unchanged design)
    class_name   text not null,
    section      text,
    owner_id     uuid not null references auth.users(id) on delete cascade,
    created_at   timestamptz not null default now()
);

create index if not exists idx_classes_owner on public.classes(owner_id);

alter table public.classes enable row level security;

drop policy if exists "classes_select_own" on public.classes;
create policy "classes_select_own"
    on public.classes for select
    using (owner_id = auth.uid());

drop policy if exists "classes_insert_own" on public.classes;
create policy "classes_insert_own"
    on public.classes for insert
    with check (owner_id = auth.uid());

drop policy if exists "classes_update_own" on public.classes;
create policy "classes_update_own"
    on public.classes for update
    using (owner_id = auth.uid())
    with check (owner_id = auth.uid());

drop policy if exists "classes_delete_own" on public.classes;
create policy "classes_delete_own"
    on public.classes for delete
    using (owner_id = auth.uid());

-- ── 5. students ─────────────────────────────────────────────────────
create table if not exists public.students (
    id                 uuid primary key,             -- client-generated UUID
    student_name       text not null,
    student_id_number  text not null,
    class_id           uuid not null references public.classes(id) on delete cascade,
    created_at         timestamptz not null default now(),
    unique (class_id, student_id_number)              -- unique per class, matches app design
);

create index if not exists idx_students_class on public.students(class_id);

alter table public.students enable row level security;

-- Students don't carry owner_id directly — ownership is proven by
-- joining to the parent class, which itself is owner-scoped. A teacher
-- can only ever see/modify students inside a class they own.
drop policy if exists "students_select_via_class" on public.students;
create policy "students_select_via_class"
    on public.students for select
    using (exists (
        select 1 from public.classes c
        where c.id = students.class_id and c.owner_id = auth.uid()
    ));

drop policy if exists "students_insert_via_class" on public.students;
create policy "students_insert_via_class"
    on public.students for insert
    with check (exists (
        select 1 from public.classes c
        where c.id = students.class_id and c.owner_id = auth.uid()
    ));

drop policy if exists "students_update_via_class" on public.students;
create policy "students_update_via_class"
    on public.students for update
    using (exists (
        select 1 from public.classes c
        where c.id = students.class_id and c.owner_id = auth.uid()
    ))
    with check (exists (
        select 1 from public.classes c
        where c.id = students.class_id and c.owner_id = auth.uid()
    ));

drop policy if exists "students_delete_via_class" on public.students;
create policy "students_delete_via_class"
    on public.students for delete
    using (exists (
        select 1 from public.classes c
        where c.id = students.class_id and c.owner_id = auth.uid()
    ));

-- ── 6. attendance ───────────────────────────────────────────────────
create table if not exists public.attendance (
    id           bigint generated always as identity primary key,
    student_id   uuid not null references public.students(id) on delete cascade,
    class_id     uuid not null references public.classes(id) on delete cascade,
    date         date not null,
    status       text not null check (status in ('present','absent')),
    owner_id     uuid not null references auth.users(id) on delete cascade,
    created_at   timestamptz not null default now(),
    unique (student_id, class_id, date)
);

create index if not exists idx_attendance_owner on public.attendance(owner_id);
create index if not exists idx_attendance_class_date on public.attendance(class_id, date);

alter table public.attendance enable row level security;

drop policy if exists "attendance_select_own" on public.attendance;
create policy "attendance_select_own"
    on public.attendance for select
    using (owner_id = auth.uid());

drop policy if exists "attendance_insert_own" on public.attendance;
create policy "attendance_insert_own"
    on public.attendance for insert
    with check (
        owner_id = auth.uid()
        and exists (select 1 from public.classes c where c.id = attendance.class_id and c.owner_id = auth.uid())
        and exists (select 1 from public.students s where s.id = attendance.student_id and s.class_id = attendance.class_id)
    );

drop policy if exists "attendance_update_own" on public.attendance;
create policy "attendance_update_own"
    on public.attendance for update
    using (owner_id = auth.uid())
    with check (owner_id = auth.uid());

drop policy if exists "attendance_delete_own" on public.attendance;
create policy "attendance_delete_own"
    on public.attendance for delete
    using (owner_id = auth.uid());

-- ── 7. No anonymous access anywhere ─────────────────────────────────
-- Belt-and-suspenders: explicitly revoke the default PostgREST anon
-- role's implicit table privileges. RLS already blocks row access, but
-- this also blocks schema-level access for anyone whose request has no
-- valid auth.uid() at all (i.e. a request using only the anon key with
-- no logged-in user's JWT attached).
revoke all on public.profiles   from anon;
revoke all on public.classes    from anon;
revoke all on public.students   from anon;
revoke all on public.attendance from anon;

-- authenticated = "has a valid Supabase Auth session" — this is the
-- role PostgREST assigns once a real user JWT is presented. Grants here
-- are still filtered per-row by every policy above.
grant select, insert, update, delete on public.profiles   to authenticated;
grant select, insert, update, delete on public.classes    to authenticated;
grant select, insert, update, delete on public.students   to authenticated;
grant select, insert, update, delete on public.attendance to authenticated;

-- =====================================================================
-- END OF MIGRATION
-- After running this, verify in Dashboard → Authentication → Policies
-- that every table shows RLS "Enabled" with the policies listed above.
-- =====================================================================
