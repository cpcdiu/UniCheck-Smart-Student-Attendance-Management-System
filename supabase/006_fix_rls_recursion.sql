-- =====================================================================
-- UniCheck — Fix RLS Recursion (Phase 5)
-- Run this in: Supabase Dashboard → SQL Editor → New query → Run
--
-- WHY THIS EXISTS:
-- The policy "profiles_select_admin_all" on public.profiles was
--   using (exists (select 1 from public.profiles p2 where p2.id = auth.uid() and p2.role = 'admin'))
-- This is self-recursive: to select from profiles, it checks profiles,
-- which triggers RLS, which checks profiles, etc. This causes a 500
-- error or a "recursive policy" error when an admin tries to fetch
-- their own profile or any other profile.
--
-- THE FIX:
-- Use a "security definer" function to check the user's role. A
-- security definer function executes with the privileges of the
-- creator (bypass RLS) and can therefore read the profiles table
-- without triggering a recursive RLS loop.
-- =====================================================================

-- 1. Create a security-definer helper to read the current user's role.
-- It is marked 'security definer' and 'set search_path = public' to
-- ensure it can see the profiles table regardless of the caller's RLS
-- state.
create or replace function public.get_my_role()
returns text
language sql
security definer
set search_path = public
stable
as $$
  select role
  from public.profiles
  where id = auth.uid();
$$;

-- 2. Update the recursive profiles policy to use the helper.
drop policy if exists "profiles_select_admin_all" on public.profiles;
create policy "profiles_select_admin_all"
    on public.profiles for select
    using (get_my_role() = 'admin');

-- 3. Update all other "admin" policies to use the helper. This isn't
-- strictly required for correctness (since those tables aren't
-- recursive with profiles), but it makes every role-check faster by
-- avoiding the overhead of a full subquery that triggers its own RLS
-- logic.

-- System Config
drop policy if exists "system_config_update_admin" on public.system_config;
create policy "system_config_update_admin"
    on public.system_config for update
    using (get_my_role() = 'admin')
    with check (get_my_role() = 'admin');

-- Routines
drop policy if exists "routines_select_relevant" on public.routines;
create policy "routines_select_relevant"
    on public.routines for select
    using (
        get_my_role() = 'admin'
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
    with check (get_my_role() = 'admin');

drop policy if exists "routines_update_admin" on public.routines;
create policy "routines_update_admin"
    on public.routines for update
    using (get_my_role() = 'admin')
    with check (get_my_role() = 'admin');

drop policy if exists "routines_delete_admin" on public.routines;
create policy "routines_delete_admin"
    on public.routines for delete
    using (get_my_role() = 'admin');

-- Exams
drop policy if exists "exams_select_relevant" on public.exams;
create policy "exams_select_relevant"
    on public.exams for select
    using (
        get_my_role() = 'admin'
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
    with check (get_my_role() = 'admin');

drop policy if exists "exams_update_admin" on public.exams;
create policy "exams_update_admin"
    on public.exams for update
    using (get_my_role() = 'admin')
    with check (get_my_role() = 'admin');

drop policy if exists "exams_delete_admin" on public.exams;
create policy "exams_delete_admin"
    on public.exams for delete
    using (get_my_role() = 'admin');

-- Classes
drop policy if exists "classes_select_admin" on public.classes;
create policy "classes_select_admin"
    on public.classes for select
    using (get_my_role() = 'admin');

-- Students
drop policy if exists "students_select_admin" on public.students;
create policy "students_select_admin"
    on public.students for select
    using (get_my_role() = 'admin');

-- Attendance
drop policy if exists "attendance_select_admin" on public.attendance;
create policy "attendance_select_admin"
    on public.attendance for select
    using (get_my_role() = 'admin');

-- =====================================================================
-- END OF MIGRATION
-- After running this, the "Server Error (500)" when logging in as an
-- admin or drilling into Teacher Management should be resolved.
-- =====================================================================
