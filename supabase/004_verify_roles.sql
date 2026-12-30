-- =====================================================================
-- UniCheck — Post-Migration Verification for 003_roles_and_academic_system.sql
-- Run AFTER 003 has been applied. Paste into Supabase SQL Editor and
-- run as a whole.
-- =====================================================================

-- ── 1. Every existing profile should now have role='teacher' ──────────
select role, count(*) from public.profiles group by role;
-- Expect: before you register any student/admin, this should show
-- exactly one row: role='teacher', count = however many teachers you
-- had before this migration. If you see any NULL role, something above
-- failed — do not proceed until this is clean.

-- ── 2. RLS enabled on every new/extended table ─────────────────────────
select tablename, rowsecurity as rls_enabled
from pg_tables
where schemaname = 'public'
  and tablename in ('profiles','classes','students','attendance',
                     'routines','exams','system_config')
order by tablename;
-- Expect all 7 rows with rls_enabled = true.

-- ── 3. Conflict constraints exist ──────────────────────────────────────
select conname, contype
from pg_constraint
where conname in ('routines_no_teacher_overlap','routines_no_room_overlap','exams_no_room_overlap');
-- Expect 3 rows, all contype = 'x' (exclusion constraint).

-- ── 4. system_config seeded ────────────────────────────────────────────
select * from public.system_config;
-- Expect exactly 1 row (id=1) with the default thresholds.

-- ── 5. Enrollments view resolves without error ─────────────────────────
select * from public.enrollments limit 5;
-- Expect this to run without error. student_user_id will be NULL for
-- every row until a matching student registers — that's correct.

-- ── 6. Sanity-test the conflict constraint (should FAIL with a unique
--    violation — that failure IS the passing result. Roll back after.)
-- begin;
--   insert into public.routines (course_id, teacher_id, day_of_week, start_time, end_time, created_by)
--   values ('<existing_course_uuid>', '<existing_teacher_uuid>', 1, '10:00', '11:00', '<existing_teacher_uuid>');
--   insert into public.routines (course_id, teacher_id, day_of_week, start_time, end_time, created_by)
--   values ('<existing_course_uuid>', '<existing_teacher_uuid>', 1, '10:30', '11:30', '<existing_teacher_uuid>');
--   -- ^ this second insert should raise: "conflicting key value violates exclusion constraint"
-- rollback;
