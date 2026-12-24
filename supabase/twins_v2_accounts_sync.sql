-- ============================================================================
-- Y-Play v1.8.0 (Phase 1): Additive Supabase Free Tier Migration
-- ============================================================================
-- Safe to run on top of existing `twins_e2ee_schema.sql` & `twins_friends_auth.sql`.
-- Preserves live v1.7.2-Stable compatibility (`twins_profiles` upgraded in-place).
-- Keeps push tokens strictly private inside `public.user_devices` (owner-only RLS).
-- ============================================================================

create extension if not exists pgcrypto;

-- Ensure private `avatars` Storage bucket exists (1 MB max, WebP only)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', false, 1048576, array['image/webp'])
on conflict (id) do update
  set file_size_limit = 1048576,
      allowed_mime_types = array['image/webp'];

-- ----------------------------------------------------------------------------
-- 1. Upgrade `public.twins_profiles` in-place (username + 7-day cooldown)
-- ----------------------------------------------------------------------------
alter table public.twins_profiles
    add column if not exists username text,
    add column if not exists username_updated_at timestamptz,
    add column if not exists tier_level integer not null default 1,
    add column if not exists updated_at timestamptz not null default now();

alter table public.twins_profiles
    drop constraint if exists twins_profiles_username_format,
    add constraint twins_profiles_username_format check (
        username is null
        or (char_length(username) between 3 and 24 and username ~ '^[a-zA-Z0-9._]+$')
    );

create unique index if not exists twins_profiles_username_lower_idx
    on public.twins_profiles (lower(username))
    where username is not null;

-- Reserved / brand handles blocked at SQL level
create or replace function public.is_reserved_username(p_candidate text)
returns boolean
language sql
immutable
as $$
    select lower(trim(coalesce(p_candidate, ''))) = any(array[
        'admin', 'administrator', 'support', 'help', 'yplay', 'y-play', 'y_play',
        'twins', 'mod', 'moderator', 'official', 'root', 'system', 'security',
        'staff', 'owner', 'null', 'undefined', 'api', 'auth', 'me', 'you', 'bot'
    ]);
$$;

-- Signup trigger so every new auth.users account gets an initial twins_profiles row
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    v_code text;
    v_name text;
begin
    v_name := left(coalesce(nullif(trim(new.raw_user_meta_data ->> 'display_name'), ''), split_part(new.email, '@', 1), 'User'), 24);
    v_code := 'YP-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 4));
    insert into public.twins_profiles (uid, display_name, avatar_url, friend_code)
    values (new.id, v_name, '', v_code)
    on conflict (uid) do nothing;
    return new;
end;
$$;

drop trigger if exists on_auth_user_created_yplay on auth.users;
create trigger on_auth_user_created_yplay
    after insert on auth.users
    for each row execute function public.handle_new_user();

-- Strict DB-enforced 7-day username cooldown
create or replace function public.enforce_username_cooldown()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    v_old text := lower(coalesce(old.username, ''));
    v_new text := lower(coalesce(new.username, ''));
    v_unlock timestamptz;
begin
    new.updated_at := now();

    if v_new <> v_old then
        if new.username is not null and public.is_reserved_username(new.username) then
            raise exception 'USERNAME_RESERVED';
        end if;
        if old.username_updated_at is not null and now() < (old.username_updated_at + interval '7 days') then
            v_unlock := old.username_updated_at + interval '7 days';
            raise exception 'USERNAME_COOLDOWN:%', to_char(v_unlock at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"');
        end if;
        if new.username is not null then
            new.username_updated_at := now();
        end if;
    else
        -- display_name / avatar_url updates never trigger or reset username cooldown
        new.username_updated_at := old.username_updated_at;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_enforce_username_cooldown on public.twins_profiles;
create trigger trg_enforce_username_cooldown
    before update on public.twins_profiles
    for each row execute function public.enforce_username_cooldown();

-- ----------------------------------------------------------------------------
-- 2. Disposable Email Domain Blocklist
-- ----------------------------------------------------------------------------
create table if not exists public.disposable_email_domains (
    domain text primary key
);

insert into public.disposable_email_domains (domain) values
    ('mailinator.com'), ('tempmail.com'), ('temp-mail.org'), ('10minutemail.com'),
    ('guerrillamail.com'), ('guerrillamail.net'), ('yopmail.com'), ('throwaway.email'),
    ('sharklasers.com'), ('getnada.com'), ('dispostable.com'), ('maildrop.cc'),
    ('trashmail.com'), ('fakeinbox.com'), ('mohmal.com'), ('emailondeck.com')
on conflict (domain) do nothing;

create or replace function public.is_disposable_email(p_email text)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.disposable_email_domains d
        where d.domain = lower(split_part(trim(coalesce(p_email, '')), '@', 2))
    );
$$;

grant execute on function public.is_disposable_email(text) to anon, authenticated;

-- ----------------------------------------------------------------------------
-- 3. Username Availability Check, Temporary Hold & Atomic Save
-- ----------------------------------------------------------------------------
create table if not exists public.username_reservations (
    username_lower text primary key,
    holder_id uuid not null references auth.users(id) on delete cascade,
    expires_at timestamptz not null
);

create index if not exists idx_username_res_holder on public.username_reservations (holder_id);
create index if not exists idx_username_res_expires on public.username_reservations (expires_at);

alter table public.username_reservations enable row level security;

drop policy if exists "username_res_own_delete" on public.username_reservations;
create policy "username_res_own_delete" on public.username_reservations
    for delete to authenticated
    using (holder_id = (select auth.uid()));

create or replace function public.is_username_available(p_candidate text)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
    v_clean text := lower(trim(regexp_replace(coalesce(p_candidate, ''), '^@+', '')));
    v_me uuid := auth.uid();
begin
    if char_length(v_clean) < 3 or char_length(v_clean) > 24 or v_clean !~ '^[a-z0-9._]+$' then
        return jsonb_build_object('available', false, 'reason', 'invalid');
    end if;
    if public.is_reserved_username(v_clean) then
        return jsonb_build_object('available', false, 'reason', 'reserved');
    end if;
    if exists (
        select 1 from public.twins_profiles p
        where lower(p.username) = v_clean and (v_me is null or p.uid <> v_me)
    ) then
        return jsonb_build_object('available', false, 'reason', 'taken');
    end if;
    if exists (
        select 1 from public.username_reservations r
        where r.username_lower = v_clean
          and r.expires_at > now()
          and (v_me is null or r.holder_id <> v_me)
    ) then
        return jsonb_build_object('available', false, 'reason', 'held');
    end if;
    return jsonb_build_object('available', true, 'reason', 'available');
end;
$$;

grant execute on function public.is_username_available(text) to anon, authenticated;

create or replace function public.claim_username_hold(p_candidate text, p_lock_seconds integer default 60)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_clean text := lower(trim(regexp_replace(coalesce(p_candidate, ''), '^@+', '')));
    v_ttl integer := greatest(15, least(120, coalesce(p_lock_seconds, 60)));
    v_exp timestamptz := now() + make_interval(secs => v_ttl);
    v_avail jsonb;
begin
    if v_me is null then
        raise exception 'Authentication required';
    end if;

    -- Purge expired holds and keep strictly 1 active hold per user
    delete from public.username_reservations where expires_at <= now() or holder_id = v_me;

    v_avail := public.is_username_available(v_clean);
    if not coalesce((v_avail ->> 'available')::boolean, false) then
        return v_avail;
    end if;

    insert into public.username_reservations (username_lower, holder_id, expires_at)
    values (v_clean, v_me, v_exp)
    on conflict (username_lower) do update
        set holder_id = excluded.holder_id, expires_at = excluded.expires_at
        where public.username_reservations.expires_at <= now()
           or public.username_reservations.holder_id = v_me;

    if not found then
        return jsonb_build_object('available', false, 'reason', 'held');
    end if;

    return jsonb_build_object('available', true, 'reason', 'held_by_you', 'expires_at', v_exp);
end;
$$;

revoke all on function public.claim_username_hold(text, integer) from public, anon;
grant execute on function public.claim_username_hold(text, integer) to authenticated;

create or replace function public.save_username_atomic(p_candidate text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_clean text := trim(regexp_replace(coalesce(p_candidate, ''), '^@+', ''));
    v_lower text := lower(v_clean);
    v_hold_owner uuid;
    v_updated_at timestamptz;
begin
    if v_me is null then
        raise exception 'Authentication required';
    end if;
    if char_length(v_clean) < 3 or char_length(v_clean) > 24 or v_clean !~ '^[a-zA-Z0-9._]+$' then
        raise exception 'USERNAME_INVALID';
    end if;
    if public.is_reserved_username(v_clean) then
        raise exception 'USERNAME_RESERVED';
    end if;

    select r.holder_id into v_hold_owner
    from public.username_reservations r
    where r.username_lower = v_lower and r.expires_at > now()
    for update;

    if v_hold_owner is not null and v_hold_owner <> v_me then
        raise exception 'USERNAME_HELD';
    end if;

    update public.twins_profiles
    set username = v_clean
    where uid = v_me
    returning username_updated_at into v_updated_at;

    delete from public.username_reservations where holder_id = v_me or username_lower = v_lower;

    return jsonb_build_object('username', v_clean, 'username_updated_at', v_updated_at);
end;
$$;

revoke all on function public.save_username_atomic(text) from public, anon;
grant execute on function public.save_username_atomic(text) to authenticated;

-- ----------------------------------------------------------------------------
-- 4. Friends by @username + Daily Watch Streak (once per UTC day)
-- ----------------------------------------------------------------------------
alter table public.twins_friends
    add column if not exists streak_days integer not null default 0,
    add column if not exists last_watched_at date;

create or replace function public.request_friend_by_username(p_username text)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_clean text := lower(trim(regexp_replace(coalesce(p_username, ''), '^@+', '')));
    v_target uuid;
    v_existing text;
begin
    if v_me is null then
        raise exception 'Authentication required';
    end if;
    if char_length(v_clean) < 3 or char_length(v_clean) > 24 then
        raise exception 'Enter a valid username';
    end if;

    select p.uid into v_target
    from public.twins_profiles p
    where lower(p.username) = v_clean
    limit 1;

    if v_target is null then
        raise exception 'User not found';
    end if;
    if v_target = v_me then
        raise exception 'Cannot add yourself';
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
        raise exception 'Cannot send request';
    end if;

    insert into public.twins_friends (owner_uid, friend_uid, status)
    values (v_me, v_target, 'pending');
    return 'sent';
end;
$$;

revoke all on function public.request_friend_by_username(text) from public, anon;
grant execute on function public.request_friend_by_username(text) to authenticated;

create or replace function public.record_friend_watch_streak(p_friend_uid uuid)
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_today date := (now() at time zone 'UTC')::date;
    v_last date;
    v_streak integer;
begin
    if v_me is null or p_friend_uid is null or p_friend_uid = v_me then
        return 0;
    end if;

    select f.last_watched_at, f.streak_days
      into v_last, v_streak
    from public.twins_friends f
    where f.status = 'accepted'
      and ((f.owner_uid = v_me and f.friend_uid = p_friend_uid)
        or (f.owner_uid = p_friend_uid and f.friend_uid = v_me))
    for update;

    if not found then
        return 0;
    end if;

    if v_last = v_today then
        return v_streak; -- Already recorded today (zero redundant churn)
    elsif v_last = v_today - 1 then
        v_streak := coalesce(v_streak, 0) + 1;
    else
        v_streak := 1;
    end if;

    update public.twins_friends
    set streak_days = v_streak, last_watched_at = v_today
    where status = 'accepted'
      and ((owner_uid = v_me and friend_uid = p_friend_uid)
        or (owner_uid = p_friend_uid and friend_uid = v_me));

    return v_streak;
end;
$$;

revoke all on function public.record_friend_watch_streak(uuid) from public, anon;
grant execute on function public.record_friend_watch_streak(uuid) to authenticated;

-- ----------------------------------------------------------------------------
-- 5. Private Push Tokens (`public.user_devices`) — Owner-Only RLS
-- ----------------------------------------------------------------------------
create table if not exists public.user_devices (
    user_id uuid not null references auth.users(id) on delete cascade,
    device_id text not null check (char_length(device_id) between 4 and 128),
    platform text not null check (platform in ('android', 'desktop')),
    fcm_token text,
    updated_at timestamptz not null default now(),
    primary key (user_id, device_id)
);

alter table public.user_devices enable row level security;

drop policy if exists "user_devices_owner_all" on public.user_devices;
create policy "user_devices_owner_all" on public.user_devices
    for all to authenticated
    using (user_id = (select auth.uid()))
    with check (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 6. Notifications Table (Zero Direct Client Insert Spoofing)
-- ----------------------------------------------------------------------------
create table if not exists public.notifications (
    id uuid primary key default gen_random_uuid(),
    recipient_id uuid not null references auth.users(id) on delete cascade,
    actor_id uuid references auth.users(id) on delete set null,
    kind text not null check (kind in ('friend_request', 'friend_accept', 'room_invite', 'mention')),
    title text not null check (char_length(title) <= 120),
    body text not null default '' check (char_length(body) <= 280),
    read_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists idx_notifications_recipient on public.notifications (recipient_id, created_at desc);

alter table public.notifications enable row level security;

drop policy if exists "notifications_select_own" on public.notifications;
create policy "notifications_select_own" on public.notifications
    for select to authenticated
    using (recipient_id = (select auth.uid()));

drop policy if exists "notifications_update_read_own" on public.notifications;
create policy "notifications_update_read_own" on public.notifications
    for update to authenticated
    using (recipient_id = (select auth.uid()))
    with check (recipient_id = (select auth.uid()));

-- Server-only insert helper (prevents client spoofing)
revoke insert on public.notifications from anon, authenticated;

-- ----------------------------------------------------------------------------
-- 7. Storage RLS for `avatars` bucket (<uid>/avatar.webp)
-- ----------------------------------------------------------------------------
drop policy if exists "avatars_owner_write" on storage.objects;
create policy "avatars_owner_write" on storage.objects
    for insert to authenticated
    with check (
        bucket_id = 'avatars'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    );

drop policy if exists "avatars_owner_update" on storage.objects;
create policy "avatars_owner_update" on storage.objects
    for update to authenticated
    using (
        bucket_id = 'avatars'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    )
    with check (
        bucket_id = 'avatars'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    );

drop policy if exists "avatars_owner_delete" on storage.objects;
create policy "avatars_owner_delete" on storage.objects
    for delete to authenticated
    using (
        bucket_id = 'avatars'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    );

drop policy if exists "avatars_read_self_or_friend" on storage.objects;
create policy "avatars_read_self_or_friend" on storage.objects
    for select to authenticated
    using (
        bucket_id = 'avatars'
        and (
            (storage.foldername(name))[1] = (select auth.uid())::text
            or exists (
                select 1 from public.twins_friends f
                where f.status = 'accepted'
                  and (
                      (f.owner_uid = (select auth.uid()) and f.friend_uid::text = (storage.foldername(name))[1])
                      or (f.friend_uid = (select auth.uid()) and f.owner_uid::text = (storage.foldername(name))[1])
                  )
            )
        )
    );
