# UniCheck Supabase Backend

This directory contains the PostgreSQL schema, row-level security policies, helper
functions, triggers, and verification scripts for the UniCheck Supabase project.
The Android application is described in the [root README](../README.md).

## Contents

- [Role in the application](#role-in-the-application)
- [Database architecture](#database-architecture)
- [Tables and responsibilities](#tables-and-responsibilities)
- [Entity relationship diagram](#entity-relationship-diagram)
- [Authentication and profiles](#authentication-and-profiles)
- [Roles and access control](#roles-and-access-control)
- [Row-level security](#row-level-security)
- [Functions, triggers, and views](#functions-triggers-and-views)
- [Migration order](#migration-order)
- [Project configuration](#project-configuration)
- [Local and hosted setup](#local-and-hosted-setup)
- [Environment variables](#environment-variables)
- [Known issues](#known-issues)
- [Security practices](#security-practices)
- [Troubleshooting](#troubleshooting)

## Role in the application

Supabase provides three services to UniCheck:

- **Authentication (GoTrue)** for registration, sign-in, email confirmation, and password reset.
- **PostgreSQL** as the cloud copy of the data. The Android app keeps its own SQLite
  copy and uploads or restores data through the REST API.
- **PostgREST** exposes the tables over HTTPS. Each request runs with the signed-in
  user's identity, so row-level security applies to every query.

The app uses only the public anon key and the user's access token. It never uses a
service-role key.

## Database architecture

```mermaid
flowchart TB
    AUTH["auth.users<br/>(managed by Supabase Auth)"]
    PROF["profiles<br/>id = auth.users.id"]
    CLS["classes"]
    STU["students"]
    ATT["attendance"]
    RTN["routines"]
    EXM["exams"]
    CFG["system_config"]
    CARD["student_nfc_cards"]
    SESS["attendance_sessions"]
    SCAN["nfc_scan_logs"]
    VIEW["enrollments (view)"]

    AUTH -- "1:1 on signup" --> PROF
    AUTH -- "owner_id" --> CLS
    CLS -- "class_id" --> STU
    STU -- "student_id" --> ATT
    CLS -- "class_id" --> ATT
    CLS -- "course_id" --> RTN
    CLS -- "course_id" --> EXM
    STU -- "student_id" --> CARD
    CLS -- "class_id" --> CARD
    CLS -- "class_id" --> SESS
    SESS -- "session_id" --> SCAN
    STU -. "student_id (nullable)" .-> SCAN
    STU --> VIEW
    CLS --> VIEW
    PROF --> VIEW
```

Ownership flows from `auth.users`. Each row that belongs to a teacher stores that
teacher's user id in an `owner_id` or `teacher_id` column, and row-level security
compares that column with `auth.uid()`.

## Tables and responsibilities

| Table | Purpose | Key columns | Constraints |
|---|---|---|---|
| `profiles` | One row per account: name, role, and (for students) student ID | `id` (PK, FK to `auth.users`), `full_name`, `role`, `student_id_number`, `guardian_name`, `email` | `role` in `teacher`, `student`, `admin`; unique index on `student_id_number` |
| `classes` | Courses taught by a teacher | `id` (client UUID), `class_name`, `section`, `owner_id` | FK `owner_id` → `auth.users` |
| `students` | Roster entries for a class | `id` (client UUID), `student_name`, `student_id_number`, `class_id` | FK `class_id` → `classes`; unique (`class_id`, `student_id_number`) |
| `attendance` | Attendance per student, class, and day (the authoritative attendance record) | `id` (identity), `student_id`, `class_id`, `date`, `status`, `owner_id` | `status` in `present`, `absent`; unique (`student_id`, `class_id`, `date`) |
| `routines` | Weekly recurring slots | `course_id`, `teacher_id`, `day_of_week`, `start_time`, `end_time`, `room` | No overlapping slot for the same teacher or room (exclusion constraints) |
| `exams` | Dated exam schedule | `course_id`, `teacher_id`, `exam_type`, `exam_date`, `start_time`, `end_time`, `room` | Same overlap rules as `routines` |
| `system_config` | Single-row administrative settings | `id` (fixed row 1), `good_threshold`, `warning_threshold`, `critical_threshold`, `study_materials_url` | Seeded with row 1 |
| `student_nfc_cards` | Card registrations linked to students | `student_id`, `class_id`, `owner_id`, `card_identifier`, `card_type`, `is_active` | One active card per identifier; one active card per student |
| `attendance_sessions` | Card-based attendance sessions | `class_id`, `owner_id`, `session_date`, `status` (`open`/`closed`), `closed_at` | At most one open session per class |
| `nfc_scan_logs` | Append-only audit log of card taps | `session_id`, `student_id` (nullable), `card_identifier`, `scanned_at`, `scan_status` | Status limited to five values; no update or delete policies |

Client-generated UUIDs are used for `classes`, `students`, `student_nfc_cards`,
`attendance_sessions`, and `nfc_scan_logs`, so the app can create rows offline and
upload them later without id conflicts.

## Entity relationship diagram

```mermaid
erDiagram
    AUTH_USERS ||--|| PROFILES : "id"
    AUTH_USERS ||--o{ CLASSES : "owner_id"
    CLASSES ||--o{ STUDENTS : "class_id"
    STUDENTS ||--o{ ATTENDANCE : "student_id"
    CLASSES ||--o{ ATTENDANCE : "class_id"
    CLASSES ||--o{ ROUTINES : "course_id"
    CLASSES ||--o{ EXAMS : "course_id"
    STUDENTS ||--o{ STUDENT_NFC_CARDS : "student_id"
    CLASSES ||--o{ STUDENT_NFC_CARDS : "class_id"
    CLASSES ||--o{ ATTENDANCE_SESSIONS : "class_id"
    ATTENDANCE_SESSIONS ||--o{ NFC_SCAN_LOGS : "session_id"
    STUDENTS |o--o{ NFC_SCAN_LOGS : "student_id"

    PROFILES {
        uuid id PK
        text role
        text student_id_number
        text full_name
        text email
        text guardian_name
    }
    CLASSES {
        uuid id PK
        uuid owner_id FK
        text class_name
        text section
    }
    STUDENTS {
        uuid id PK
        uuid class_id FK
        text student_name
        text student_id_number
    }
    ATTENDANCE {
        bigint id PK
        uuid student_id FK
        uuid class_id FK
        date date
        text status
    }
```

The diagram omits `auth.users`, `system_config`, and the `enrollments` view. The
view is described under [Functions, triggers, and views](#functions-triggers-and-views).

## Authentication and profiles

- Accounts are created by Supabase Auth. The application sends the user's full
  name, role, and (for students) student ID and guardian name as signup metadata.
- The trigger `on_auth_user_created` runs `public.handle_new_user()`, which inserts
  the matching row into `profiles`. A duplicate student ID raises
  `duplicate_student_id_number`, which the application displays.
- Email confirmation and password reset are handled by Supabase Auth. Both use
  redirect URLs in the custom `unicheck` scheme (see [Project configuration](#project-configuration)).

**Important:** the current `handle_new_user()` trusts the `role` value in signup
metadata. See [Known issues](#known-issues), item 1, before deploying.

## Roles and access control

| Role | Set by | Can do |
|---|---|---|
| `teacher` | Default at signup | Manage their own classes, rosters, attendance, routines, exams, NFC cards, and sessions |
| `student` | Signup metadata | Read classes and records linked to their own student ID |
| `admin` | `public.admin_set_staff_role()` only | Read all profiles and records; change a teacher's role to `teacher` or `admin` |

- `public.get_my_role()` returns the role of the calling user. It is `SECURITY
  DEFINER` with a fixed `search_path`, so policies can check the role without
  recursing into the `profiles` policies.
- `public.admin_set_staff_role(target_user_id, new_role)` is the only supported way to
  change roles through the app. It raises an error unless the caller is an admin, the
  new role is `teacher` or `admin`, and the target is not a student.
- Administrator promotion through the SQL editor is possible, but it bypasses these checks.
  Use it only for initial setup.

## Row-level security

Row-level security is enabled on every application table. Anonymous access is revoked
from all of them. The `anon` role has no privileges on any table.

Policies by table (42 in total):

| Table | Policy | Command | Rule |
|---|---|---|---|
| `profiles` | `profiles_select_own` | SELECT | `id = auth.uid()` |
| | `profiles_select_admin_all` | SELECT | caller is admin |
| | `profiles_update_own` | UPDATE | `id = auth.uid()` (see [Known issues](#known-issues), item 2) |
| `classes` | `classes_select_own` | SELECT | `owner_id = auth.uid()` |
| | `classes_select_student` | SELECT | student is on a roster for the class |
| | `classes_select_admin` | SELECT | caller is admin |
| | `classes_insert_own` | INSERT | `owner_id = auth.uid()` |
| | `classes_update_own` | UPDATE | `owner_id = auth.uid()` |
| | `classes_delete_own` | DELETE | `owner_id = auth.uid()` |
| `students` | `students_select_own_row` | SELECT | the student's own roster row |
| | `students_select_via_class` | SELECT | the class belongs to the caller |
| | `students_select_admin` | SELECT | caller is admin |
| | `students_insert_via_class` | INSERT | the class belongs to the caller |
| | `students_update_via_class` | UPDATE | the class belongs to the caller |
| | `students_delete_via_class` | DELETE | the class belongs to the caller |
| `attendance` | `attendance_select_own` | SELECT | `owner_id = auth.uid()` |
| | `attendance_select_student` | SELECT | the record belongs to the student's own roster row |
| | `attendance_select_admin` | SELECT | caller is admin |
| | `attendance_insert_own` | INSERT | `owner_id = auth.uid()`, with class and student consistency |
| | `attendance_update_own` | UPDATE | `owner_id = auth.uid()` |
| | `attendance_delete_own` | DELETE | `owner_id = auth.uid()` |
| `routines` | `routines_select_relevant` | SELECT | caller is admin, owns the course, or is a student on the course's roster |
| | `routines_write_admin` | INSERT | caller is admin |
| | `routines_update_admin` | UPDATE | caller is admin |
| | `routines_delete_admin` | DELETE | caller is admin |
| `exams` | `exams_select_relevant` | SELECT | caller is admin, owns the course, or is a student on the course's roster |
| | `exams_write_admin` | INSERT | caller is admin |
| | `exams_update_admin` | UPDATE | caller is admin |
| | `exams_delete_admin` | DELETE | caller is admin |
| `system_config` | `system_config_select_all` | SELECT | no row restriction (`using (true)`); access is limited by the grant, and `anon` has none |
| | `system_config_update_admin` | UPDATE | caller is admin |
| `student_nfc_cards` | `student_nfc_select_own` | SELECT | `owner_id = auth.uid()` |
| | `student_nfc_select_admin` | SELECT | caller is admin |
| | `student_nfc_insert_via_class` | INSERT | class belongs to the caller, and the student belongs to that class |
| | `student_nfc_update_own` | UPDATE | `owner_id = auth.uid()` |
| | `student_nfc_delete_own` | DELETE | `owner_id = auth.uid()` |
| `attendance_sessions` | `sessions_select_own` | SELECT | `owner_id = auth.uid()` |
| | `sessions_insert_via_class` | INSERT | class belongs to the caller |
| | `sessions_update_own` | UPDATE | `owner_id = auth.uid()` |
| | `sessions_delete_own` | DELETE | `owner_id = auth.uid()` |
| `nfc_scan_logs` | `scan_logs_select_via_session` | SELECT | the session belongs to the caller |
| | `scan_logs_insert_via_session` | INSERT | session belongs to the caller, and the student (if any) is in the session's class |

There are no UPDATE or DELETE policies on `nfc_scan_logs`, so the log is append-only.

The policy definitions are in the migration files. Review them there rather than
relying on this table alone.

## Functions, triggers, and views

| Object | Type | Purpose |
|---|---|---|
| `public.handle_new_user()` | Function (`SECURITY DEFINER`) | Creates the `profiles` row for each new `auth.users` row |
| `on_auth_user_created` | Trigger on `auth.users` | Calls `handle_new_user()` after insert |
| `public.get_my_role()` | Function (`SECURITY DEFINER`) | Returns the calling user's role for use in policies |
| `public.admin_set_staff_role(uuid, text)` | Function (`SECURITY DEFINER`) | Admin-only role change, limited to `teacher` and `admin` |
| `public.normalize_profile_role()` | Function | Trims and lowercases the role before insert or update |
| `trg_normalize_profile_role` | Trigger on `profiles` | Calls `normalize_profile_role()` |
| `public.enrollments` | View | Joins students to classes and to a registered student's profile by student ID |

The `enrollments` view is not protected by row-level security as written. See
[Known issues](#known-issues), item 3.

Extensions used: `pgcrypto` and `btree_gist` (for the exclusion constraints on `routines` and `exams`).

## Migration order

Run the files in `supabase/` in this order. Each file is safe to run again.

| Step | File | Type | Notes |
|---|---|---|---|
| 1 | `001_schema.sql` | Migration | Base tables, indexes, RLS, signup trigger |
| 2 | `002_verify.sql` | Check | Confirms step 1 |
| 3 | `003_roles_and_academic_system.sql` | Migration | Roles, routines, exams, system settings, staff role function |
| 4 | `004_verify_roles.sql` | Check | Confirms step 3 |
| 5 | `005_repair_and_harden_roles.sql` | Migration | Repairs and hardens the role constraints |
| 6 | `006_fix_rls_recursion.sql` | Migration | Replaces recursive admin policies with `get_my_role()` (required) |
| 7 | `007_nfc_cards.sql` | Migration | Student NFC card registrations |
| 8 | `007_verify.sql` | Check | Confirms step 7 |
| 9 | `008_attendance_sessions.sql` | Migration | Card attendance sessions and append-only scan logs |
| 10 | `008_verify.sql` | Check | Confirms step 9 |
| 11 | `009_security_hardening.sql` | Migration (proposed) | Not applied. Review and test first. See [Known issues](#known-issues) |

Run each file as a whole in the SQL Editor, and stop at the first error. The
verify scripts are read-only and should report `true` (or no rows with `false`) for every check.

The folder is not a Supabase CLI project (there is no `supabase/config.toml`), so the
files are applied with the SQL Editor or `psql`, not with `supabase db push`.

## Project configuration

Complete these steps once for each Supabase project.

1. **Email authentication.** In Authentication → Providers → Email, enable email sign-up.
   Enable email confirmation if registration should require it.
2. **Redirect URLs.** In Authentication → URL Configuration → Redirect URLs, add:
   - `unicheck://reset-password`
   - `unicheck://confirm-email`

   Without these entries, the password-reset and confirmation links do not return to the app.
3. **Site URL.** Set it to any valid URL. The app does not use it, but Supabase requires one.
4. **API keys.** Copy the project URL and the anon public key from Project Settings → API
   into `local.properties` (see the root README).

## Local and hosted setup

**Hosted project (recommended).**

1. Create a project in the Supabase Dashboard.
2. Run the migrations in the [order above](#migration-order) in SQL Editor.
3. Complete [Project configuration](#project-configuration).
4. Create the first administrator through the SQL editor after the account exists:

   ```sql
   update public.profiles
   set role = 'admin'
   where id = (select id from auth.users where email = 'admin@example.com');
   ```

**Local project.** Supabase local development (Docker) runs the same SQL. Run the
migrations against the local database with `psql`:

```bash
psql "postgresql://postgres:<local-password>@localhost:54322/postgres" -f 001_schema.sql
```

Repeat for each file in order. Local auth must be configured with the same redirect
URLs. The app's `local.properties` must point at the local API URL.

## Environment variables

These values are not stored in this repository.

| Name | Used by | Where it lives |
|---|---|---|
| Project URL | Android app (`SUPABASE_URL`) | `local.properties` |
| Anon public key | Android app (`SUPABASE_ANON_KEY`) | `local.properties` |
| Database password | `psql` and the SQL Editor | Your password manager, never the repository |
| Service-role key | Not used by the app | Keep out of the repository and the device |

## Known issues

These issues were found while preparing this documentation. They are not fixed in the
migrations in this repository. Fix them, or accept the risk, before deploying.

1. **Critical: a user can sign up as an administrator.** `handle_new_user()` (migration
   003) sets `profiles.role` from `raw_user_meta_data.role`. The client sends that field
   at signup, and anyone who calls the Auth API directly can send `"role": "admin"`.
   *Fix:* in `009_security_hardening.sql`, the signup trigger accepts only `student`
   and assigns `teacher` for everything else.

2. **Users may be able to change their own role.** The `profiles_update_own` policy
   lets a user update their own row. The migration revokes UPDATE on the `role`
   column, but a table-level `GRANT UPDATE` on `profiles` still applies to the column,
   so the column-level revoke probably has no effect. This has not been tested.
   *Fix:* the trigger `trg_prevent_role_self_change` in `009` rejects any role change
   from a caller who is not an administrator. Test the change with a non-admin account.

3. **The `enrollments` view bypasses row-level security.** The view does not set
   `security_invoker`, so it runs with its owner's privileges. Any authenticated user can
   read every student, class, and profile link through it. The comment in migration 003
   states the opposite. *Fix:* `alter view public.enrollments set (security_invoker = true)`
   and `revoke all ... from anon`, both in `009`. After the fix, a teacher sees only
   the rows their policies allow. Check the teacher roster screens, because the view
   may return fewer linked profiles.

4. **Signup accepts any student ID.** Only uniqueness is enforced. Nothing checks that
   the ID exists on a roster. This is a design gap, not a vulnerability by itself.

5. **Local data can be included in Android backups** (app setting, not a database issue).

The proposed fix for items 1 to 3 is in `009_security_hardening.sql`. It has not been
run against any database.

## Security practices

- Never place the service-role key or database password in the app, the repository,
  or client-side code.
- Keep row-level security enabled on every table. Add a policy for each new table before
  granting it to `authenticated`.
- Use `security definer` functions only with a fixed `search_path`, as the existing
  functions do.
- Do not edit a migration that has already run on a shared project. Add a new
  numbered file instead.
- Rotate the anon key and reset the database password if either has been committed or shared.
- Run the verify scripts after every migration, and the cross-account checks listed in
  `docs/CONFLICTS.md` before a release.

## Troubleshooting

| Symptom | Likely cause | Action |
|---|---|---|
| Upload fails with "server error 500" | The account has no `profiles` row, or its role is not `teacher` | Check the row with `select * from public.profiles where id = ...` and insert or update it. Read the Postgres log for the exact error |
| `Could not find the 'x' column ... schema cache` | A migration did not finish, or the API cache is stale | Re-run the failed migration, then wait a minute or reload the schema in the dashboard |
| `duplicate_student_id_number` at signup | The student ID already belongs to another account | Use the correct ID, or ask an administrator to fix the existing profile |
| Password-reset link opens a browser error | The redirect URL is missing from the allow list | Add `unicheck://reset-password` (see [Project configuration](#project-configuration)) |
| Confirmation link does not return to the app | The redirect URL is missing | Add `unicheck://confirm-email` |
| `Only an admin can change staff roles` | The caller is not an administrator | Promote the account through the SQL editor, as shown in [Local and hosted setup](#local-and-hosted-setup) |
| Exclusion constraint error on routine or exam save | Two bookings overlap for the same teacher or room | Choose a different time or room |
| Upload reports `409` for a card | The card is already active on another device or account | See [`docs/CONFLICTS.md`](../docs/CONFLICTS.md) |
