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

-- Privacy-preserving friend request by shareable friend code (e.g. YP-8K4M).
-- Never exposes the target user's uid, display_name, or avatar_url before acceptance.
create or replace function public.request_friend_by_code(p_code text)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_code text := upper(trim(coalesce(p_code, '')));
    v_target uuid;
    v_existing text;
begin
    if v_me is null then
        raise exception 'Authentication required';
    end if;
    if char_length(v_code) < 6 or char_length(v_code) > 16 then
        raise exception 'Enter a valid friend code (e.g. YP-XXXX)';
    end if;

    select p.uid into v_target
    from public.twins_profiles p
    where upper(p.friend_code) = v_code
    limit 1;

    if v_target is null then
        raise exception 'No TWINS account found with code %', v_code;
    end if;
    if v_target = v_me then
        raise exception 'You cannot add your own friend code';
    end if;

    select f.status into v_existing
    from public.twins_friends f
    where (f.owner_uid = v_me and f.friend_uid = v_target)
       or (f.owner_uid = v_target and f.friend_uid = v_me)
    limit 1;

    if v_existing = 'accepted' then
        return 'already_friends';
    elsif v_existing = 'pending' then
        return 'already_pending';
    elsif v_existing = 'blocked' then
        raise exception 'Cannot send friend request';
    end if;

    insert into public.twins_friends (owner_uid, friend_uid, status)
    values (v_me, v_target, 'pending');
    return 'sent';
end;
$$;

revoke all on function public.request_friend_by_code(text) from public, anon;
grant execute on function public.request_friend_by_code(text) to authenticated;
