-- =====================================================================
-- UniCheck — Repair & Hardening Migration (Phase 4)
-- Run this in: Supabase Dashboard → SQL Editor → New query → Run
-- Run AFTER 001–004 have already been applied.
--
-- WHY THIS EXISTS
-- A teacher account was promoted to admin using a hand-written
--   UPDATE public.profiles SET role = 'admin' WHERE ...
-- instead of the app's admin_set_staff_role() RPC. That bypassed:
--   1. The role-format guarantee the RPC gives you (lowercase, exactly
--      'teacher'/'student'/'admin', no stray whitespace).
--   2. profiles_role_check, which — if the WHERE clause matched zero
--      rows, or matched auth.users.id instead of profiles.id, or the
--      value had e.g. trailing whitespace typed by hand — can leave the
--      row looking "changed" in the SQL editor's result grid but not
--      actually satisfying what the app's RLS policies expect when they
--      compare role = 'admin' with a strict text equality check.
-- That mismatch is what produced BOTH symptoms:
--   - Login kept landing on the teacher dashboard (RoleRouter asks
--     public.profiles fresh every login and got back a role that didn't
--     string-match 'admin').
--   - "Could not restore classes (server error 500)" — several RLS
--     policies (classes_select_admin, students_select_admin, etc.) run
--     a subquery against profiles.role; a row in an inconsistent state
--     can make that evaluation error out as a 500 instead of cleanly
--     returning zero rows.
--
-- STEP 1 — DIAGNOSE: run this first and look at the output.
-- =====================================================================

select
    id,
    email,
    full_name,
    role,
    length(role)              as role_char_length,   -- should equal length of 'teacher'/'admin'/'student' — a mismatch means hidden whitespace
    role = 'admin'             as strict_match_admin,
    role ilike 'admin'         as loose_match_admin    -- if this is true but strict_match_admin is false, that's your bug
from public.profiles
order by created_at desc;

-- =====================================================================
-- STEP 2 — REPAIR: normalizes every role value (trims whitespace,
-- lowercases it) so it satisfies exact equality the way every RLS
-- policy and the RoleRouter comparison expects. Safe to run even if
-- nothing is actually wrong — it's a no-op for already-clean rows.
-- =====================================================================

update public.profiles
set role = lower(trim(role))
where role is distinct from lower(trim(role));

-- If STEP 1 showed your intended admin account still isn't 'admin'
-- after the normalize above, uncomment and run this with your real
-- email — this is the same effect the RPC has, run directly as the
-- Supabase project owner (which is allowed to bypass RLS in the SQL
-- editor, unlike the app):
--
-- update public.profiles
-- set role = 'admin'
-- where id = (select id from auth.users where email = 'YOUR_EMAIL_HERE');

-- =====================================================================
-- STEP 3 — HARDEN: going forward, prevent this class of bug from being
-- possible again, whether the next hand-edit is deliberate or a typo.
-- =====================================================================

-- 3a. Tighten the CHECK constraint so it can never again be satisfied
-- by a value that differs only by case or whitespace from the three
-- valid roles — this makes a future manual UPDATE with e.g. 'Admin' or
-- 'admin ' fail LOUDLY at the database level instead of silently
-- creating a row that looks right but isn't.
do $$
begin
    if exists (select 1 from pg_constraint where conname = 'profiles_role_check') then
        alter table public.profiles drop constraint profiles_role_check;
    end if;
end $$;

alter table public.profiles
    add constraint profiles_role_check
    check (role = lower(trim(role)) and role in ('teacher', 'student', 'admin'));

-- 3b. Belt-and-suspenders: normalize on every future write too, so even
-- an RPC caller or a future screen that forgets to lower/trim first
-- can't reintroduce the same inconsistency.
create or replace function public.normalize_profile_role()
returns trigger
language plpgsql
as $$
begin
    new.role := lower(trim(new.role));
    return new;
end;
$$;

drop trigger if exists trg_normalize_profile_role on public.profiles;
create trigger trg_normalize_profile_role
    before insert or update of role on public.profiles
    for each row execute function public.normalize_profile_role();

-- 3c. Make the admin_set_staff_role RPC itself the ONLY sanctioned path
-- for a role change on a live account by revoking direct UPDATE on the
-- role column from the authenticated role (the app's normal client
-- role never issued a raw column-level UPDATE for role anyway — it
-- always calls the RPC — so this simply makes that the *only* way an
-- API caller with just a user JWT could do it; it does not affect the
-- Supabase SQL editor/service role, which run as the table owner).
revoke update (role) on public.profiles from authenticated;

-- =====================================================================
-- STEP 4 — VERIFY
-- =====================================================================
select id, email, full_name, role from public.profiles order by created_at desc;

-- =====================================================================
-- END OF MIGRATION
-- After running this:
--   1. Confirm the account you meant to promote now shows role = 'admin'
--      in the STEP 4 output.
--   2. Fully close and reopen the UniCheck app (or log out and back in)
--      so RoleRouter re-fetches the now-correct profile.
--   3. From now on, always use Admin Dashboard → Teacher Management to
--      change a role, never a raw UPDATE — the app now also gives you a
--      much clearer error if that RPC itself fails (see LoginActivity/
--      RoleRouter/SyncManager changes shipped alongside this migration).
-- =====================================================================
