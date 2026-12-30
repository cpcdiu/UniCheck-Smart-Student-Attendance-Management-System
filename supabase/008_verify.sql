-- 008_verify.sql — read-only checks for 008_attendance_sessions.sql. Every row should be true.
select 'sessions table exists' as check_name, to_regclass('public.attendance_sessions') is not null as ok
union all
select 'scan logs table exists', to_regclass('public.nfc_scan_logs') is not null
union all
select 'rls on sessions', (select relrowsecurity from pg_class where oid='public.attendance_sessions'::regclass)
union all
select 'rls on scan logs', (select relrowsecurity from pg_class where oid='public.nfc_scan_logs'::regclass)
union all
select 'one open session per class index',
       exists (select 1 from pg_indexes where schemaname='public'
               and indexname='idx_one_open_session_per_class' and indexdef ilike '%where%open%')
union all
select 'scan logs have no update or delete policy',
       not exists (select 1 from pg_policies where schemaname='public' and tablename='nfc_scan_logs'
                   and cmd in ('UPDATE','DELETE'))
union all
select 'no anon privileges on either table',
       not exists (select 1 from information_schema.role_table_grants
                   where table_schema='public' and grantee='anon'
                     and table_name in ('attendance_sessions','nfc_scan_logs'));
