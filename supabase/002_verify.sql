-- =====================================================================
-- UniCheck — Post-Migration Verification (run AFTER 001_schema.sql)
-- Paste into Supabase Dashboard → SQL Editor and run as a whole.
-- Every row in the results below should show rowsecurity = true.
-- If any table shows "f" (false), RLS is NOT enabled on it and it is
-- NOT safe to ship — go back and re-run the relevant section of
-- 001_schema.sql before doing anything else.
-- =====================================================================

select
    schemaname,
    tablename,
    rowsecurity as rls_enabled
from pg_tables
where schemaname = 'public'
  and tablename in ('profiles', 'classes', 'students', 'attendance')
order by tablename;

-- Expect exactly 4 rows, all with rls_enabled = true.

-- ── List every policy attached to each table, to eyeball against the
--    14 policies defined in 001_schema.sql (2 profiles, 4 classes,
--    4 students, 4 attendance) ────────────────────────────────────────
select
    schemaname,
    tablename,
    policyname,
    cmd as applies_to_command,
    qual as using_expression,
    with_check as with_check_expression
from pg_policies
where schemaname = 'public'
order by tablename, policyname;

-- Expect 14 rows total.

-- ── Confirm the anon role has NO table privileges left ─────────────
select
    grantee,
    table_name,
    privilege_type
from information_schema.role_table_grants
where table_schema = 'public'
  and grantee = 'anon'
  and table_name in ('profiles', 'classes', 'students', 'attendance');

-- Expect ZERO rows. If anything shows up here, run the "revoke all ...
-- from anon" statements near the end of 001_schema.sql again.

-- ── Confirm the new-user trigger exists and points at the right function
select
    tgname as trigger_name,
    tgrelid::regclass as on_table,
    proname as calls_function
from pg_trigger
join pg_proc on pg_proc.oid = pg_trigger.tgfoid
where tgname = 'on_auth_user_created';

-- Expect 1 row: on_auth_user_created | auth.users | handle_new_user
