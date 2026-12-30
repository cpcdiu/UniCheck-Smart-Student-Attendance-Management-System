-- 007_nfc_cards.sql — Phase 4: student NFC card registrations.
-- Additive and idempotent. Does not modify or drop existing tables.
-- Local mirror: SQLite table nfc_cards (DatabaseHelper DB_VER 5).
-- SECURITY: card_identifier is a bookkeeping UID, NOT a secure credential
-- (see nfc/UidCardAuthenticator.java). Never treat it as proof of possession.

create table if not exists public.student_nfc_cards (
    id               uuid primary key,                       -- client-generated UUID
    student_id       uuid not null references public.students(id) on delete cascade,
    class_id         uuid not null references public.classes(id) on delete cascade,
    owner_id         uuid not null references auth.users(id) on delete cascade,
    card_identifier  text not null check (length(card_identifier) between 4 and 64),
    card_type        text not null default 'NFC-A-UID',
    is_active        boolean not null default true,
    registered_at    timestamptz not null default now(),
    deactivated_at   timestamptz,
    created_at       timestamptz not null default now()
);

-- Business rules enforced by the database, not only by the app:
-- at most one ACTIVE registration per physical card id, and one ACTIVE card per student.
create unique index if not exists idx_student_nfc_active_card
    on public.student_nfc_cards (card_identifier) where is_active;
create unique index if not exists idx_student_nfc_active_student
    on public.student_nfc_cards (student_id) where is_active;
create index if not exists idx_student_nfc_owner on public.student_nfc_cards (owner_id);

alter table public.student_nfc_cards enable row level security;

drop policy if exists "student_nfc_select_own" on public.student_nfc_cards;
create policy "student_nfc_select_own" on public.student_nfc_cards for select
    using (owner_id = auth.uid());

drop policy if exists "student_nfc_select_admin" on public.student_nfc_cards;
create policy "student_nfc_select_admin" on public.student_nfc_cards for select
    using (get_my_role() = 'admin');

-- Writes are limited to the teacher who owns the class, and the row must reference that class.
drop policy if exists "student_nfc_insert_via_class" on public.student_nfc_cards;
create policy "student_nfc_insert_via_class" on public.student_nfc_cards for insert
    with check (owner_id = auth.uid() and exists (
        select 1 from public.classes c
        where c.id = student_nfc_cards.class_id and c.owner_id = auth.uid())
      -- Phase 7 review fix: the student must belong to the SAME class as the card row.
      and exists (
        select 1 from public.students st
        where st.id = student_nfc_cards.student_id and st.class_id = student_nfc_cards.class_id));

drop policy if exists "student_nfc_update_own" on public.student_nfc_cards;
create policy "student_nfc_update_own" on public.student_nfc_cards for update
    using (owner_id = auth.uid())
    with check (owner_id = auth.uid());

drop policy if exists "student_nfc_delete_own" on public.student_nfc_cards;
create policy "student_nfc_delete_own" on public.student_nfc_cards for delete
    using (owner_id = auth.uid());

-- Same belt-and-suspenders grants as the other tables: no anon access at all.
revoke all on public.student_nfc_cards from anon;
grant select, insert, update, delete on public.student_nfc_cards to authenticated;
