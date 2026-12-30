-- 007_verify.sql — read-only checks for 007_nfc_cards.sql.
-- Run in the Supabase SQL editor after the migration. Every row should be true.
-- Nothing here writes data.

select 'table exists' as check_name,
       to_regclass('public.student_nfc_cards') is not null as ok
union all
select 'rls enabled',
       (select relrowsecurity from pg_class where oid = 'public.student_nfc_cards'::regclass)
union all
select 'unique active card index',
       exists (select 1 from pg_indexes
               where schemaname='public' and indexname='idx_student_nfc_active_card'
                 and indexdef ilike '%unique%' and indexdef ilike '%where%is_active%')
union all
select 'unique active student index',
       exists (select 1 from pg_indexes
               where schemaname='public' and indexname='idx_student_nfc_active_student'
                 and indexdef ilike '%unique%' and indexdef ilike '%where%is_active%')
union all
select 'no anon privileges',
       not exists (select 1 from information_schema.role_table_grants
                   where table_schema='public' and table_name='student_nfc_cards'
                     and grantee='anon')
union all
select 'authenticated can read',
       exists (select 1 from information_schema.role_table_grants
               where table_schema='public' and table_name='student_nfc_cards'
                 and grantee='authenticated' and privilege_type='SELECT')
union all
select 'policy count is 5',
       (select count(*) = 5 from pg_policies
        where schemaname='public' and tablename='student_nfc_cards');
