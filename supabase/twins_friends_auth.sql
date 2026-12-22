-- ============================================================================
-- TWINS — by Y Play: Auth-Backed Private Profiles & Friends (Strict RLS)
-- ============================================================================
-- Privacy rule:
--   - `uid` is NEVER publicly browsable.
--   - Strangers CANNOT see your user ID, display name, or PFP.
--   - Only YOU or an ACCEPTED friend can read your `display_name` & `avatar_url`.
-- ============================================================================

create table if not exists public.twins_profiles (
    uid uuid primary key default auth.uid(),
    display_name text not null check (char_length(display_name) between 1 and 24),
    avatar_url text not null default '' check (char_length(avatar_url) <= 512),
    friend_code text unique not null check (char_length(friend_code) between 6 and 16),
    created_at timestamptz not null default now()
);

create table if not exists public.twins_friends (
    owner_uid uuid not null default auth.uid(),
    friend_uid uuid not null,
    status text not null default 'pending' check (status in ('pending', 'accepted', 'blocked')),
    created_at timestamptz not null default now(),
    primary key (owner_uid, friend_uid),
    check (owner_uid <> friend_uid)
);

alter table public.twins_profiles enable row level security;
alter table public.twins_friends enable row level security;

-- Only manage your own profile
drop policy if exists "twins_profiles_insert_own" on public.twins_profiles;
create policy "twins_profiles_insert_own" on public.twins_profiles
    for insert to authenticated
    with check (uid = (select auth.uid()));

drop policy if exists "twins_profiles_update_own" on public.twins_profiles;
create policy "twins_profiles_update_own" on public.twins_profiles
    for update to authenticated
    using (uid = (select auth.uid()))
    with check (uid = (select auth.uid()));

-- STRICT PRIVACY: Read ONLY your own profile or an ACCEPTED friend's profile
drop policy if exists "twins_profiles_select_self_or_friend" on public.twins_profiles;
create policy "twins_profiles_select_self_or_friend" on public.twins_profiles
    for select to authenticated
    using (
        uid = (select auth.uid())
        or exists (
            select 1 from public.twins_friends f
            where f.status = 'accepted'
              and (
                (f.owner_uid = (select auth.uid()) and f.friend_uid = twins_profiles.uid)
                or (f.friend_uid = (select auth.uid()) and f.owner_uid = twins_profiles.uid)
              )
        )
    );

-- Friends table: strictly scoped to the two participants
drop policy if exists "twins_friends_select_participant" on public.twins_friends;
create policy "twins_friends_select_participant" on public.twins_friends
    for select to authenticated
    using (owner_uid = (select auth.uid()) or friend_uid = (select auth.uid()));

drop policy if exists "twins_friends_insert_owner" on public.twins_friends;
create policy "twins_friends_insert_owner" on public.twins_friends
    for insert to authenticated
    with check (owner_uid = (select auth.uid()) and status = 'pending');

drop policy if exists "twins_friends_update_participant" on public.twins_friends;
create policy "twins_friends_update_participant" on public.twins_friends
    for update to authenticated
    using (owner_uid = (select auth.uid()) or friend_uid = (select auth.uid()))
    with check (owner_uid = (select auth.uid()) or friend_uid = (select auth.uid()));

drop policy if exists "twins_friends_delete_participant" on public.twins_friends;
create policy "twins_friends_delete_participant" on public.twins_friends
    for delete to authenticated
    using (owner_uid = (select auth.uid()) or friend_uid = (select auth.uid()));
