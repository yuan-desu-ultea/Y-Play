-- ============================================================================
-- Y-Play TWINS v3: Host-Authoritative Watch-Party Sync & In-Room Text Chat
-- ============================================================================
-- ADDITIVE migration — does NOT modify older migrations.
-- Enforces ALL permissions in Postgres RLS / SECURITY DEFINER RPCs:
--   - 1 active hosted room per user (partial unique index)
--   - Host-only control broadcasts, password vault, reorder/remove queue,
--     mute/kick/delete message, pass host, end room
--   - Member-only chat & append-to-queue writes through Postgres
--   - Private Realtime Authorization policies on realtime.messages
-- ============================================================================

create extension if not exists pgcrypto;

-- 1. Monotonic server clock RPC (NTP offset sample source)
create or replace function public.twins_server_time()
returns bigint
language sql
stable
security definer
set search_path = public
as $$
    select (extract(epoch from clock_timestamp()) * 1000)::bigint;
$$;

revoke all on function public.twins_server_time() from public, anon;
grant execute on function public.twins_server_time() to authenticated;

-- 2. Host-authoritative rooms table
create table if not exists public.twins_sync_rooms (
    id uuid primary key default gen_random_uuid(),
    room_code text unique not null check (char_length(room_code) between 4 and 8),
    room_name text not null default 'Movie Night' check (char_length(room_name) between 1 and 40),
    password_hash text not null,
    host_id uuid not null references auth.users(id) on delete cascade,
    host_epoch bigint not null default 1,
    seq bigint not null default 0,
    max_people integer not null default 6 check (max_people between 2 and 12),
    status text not null default 'active' check (status in ('active', 'ended')),
    snapshot jsonb not null default '{}'::jsonb,
    queue_version bigint not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '24 hours')
);

-- DB-enforced single active hosted room per user
create unique index if not exists twins_sync_rooms_one_active_host_idx
    on public.twins_sync_rooms (host_id)
    where status = 'active';

create index if not exists idx_twins_sync_rooms_expires
    on public.twins_sync_rooms (expires_at);

-- Private host-only password vault (never exposed in room SELECT or snapshot)
create table if not exists public.twins_sync_room_secrets (
    room_id uuid primary key references public.twins_sync_rooms(id) on delete cascade,
    room_password text not null
);

-- 3. Room members (tracks host/member role, mute, kick)
create table if not exists public.twins_room_members (
    room_id uuid not null references public.twins_sync_rooms(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    role text not null default 'member' check (role in ('host', 'member')),
    muted boolean not null default false,
    kicked boolean not null default false,
    joined_at timestamptz not null default now(),
    primary key (room_id, user_id)
);

-- 4. Versioned queue (everyone appends; host reorders/removes)
create table if not exists public.twins_room_queue (
    id uuid primary key default gen_random_uuid(),
    room_id uuid not null references public.twins_sync_rooms(id) on delete cascade,
    position integer not null,
    url text not null,
    title text not null,
    source text not null default 'Stream',
    duration_sec bigint not null default 0,
    thumb_url text not null default '',
    added_by uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now()
);

create index if not exists idx_twins_room_queue_room_pos
    on public.twins_room_queue (room_id, position asc);

-- 5. In-room text chat messages (Postgres write -> DB broadcast)
create table if not exists public.twins_room_messages (
    id uuid primary key default gen_random_uuid(),
    room_id uuid not null references public.twins_sync_rooms(id) on delete cascade,
    sender_id uuid not null references auth.users(id) on delete cascade,
    body text not null check (char_length(body) between 1 and 1000),
    link_preview jsonb,
    deleted_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists idx_twins_room_messages_room_created
    on public.twins_room_messages (room_id, created_at desc);

-- ============================================================================
-- Row Level Security (RLS)
-- ============================================================================
alter table public.twins_sync_rooms enable row level security;
alter table public.twins_sync_room_secrets enable row level security;
alter table public.twins_room_members enable row level security;
alter table public.twins_room_queue enable row level security;
alter table public.twins_room_messages enable row level security;

drop policy if exists "sync_rooms_member_select" on public.twins_sync_rooms;
create policy "sync_rooms_member_select" on public.twins_sync_rooms
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_room_members m
            where m.room_id = id
              and m.user_id = (select auth.uid())
              and not m.kicked
        )
    );

drop policy if exists "sync_room_secrets_host_only" on public.twins_sync_room_secrets;
create policy "sync_room_secrets_host_only" on public.twins_sync_room_secrets
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_sync_rooms r
            where r.id = room_id
              and r.host_id = (select auth.uid())
              and r.status = 'active'
        )
    );

drop policy if exists "room_members_select" on public.twins_room_members;
create policy "room_members_select" on public.twins_room_members
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_room_members me
            where me.room_id = room_id
              and me.user_id = (select auth.uid())
              and not me.kicked
        )
    );

drop policy if exists "room_queue_select" on public.twins_room_queue;
create policy "room_queue_select" on public.twins_room_queue
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_room_members m
            where m.room_id = room_id
              and m.user_id = (select auth.uid())
              and not m.kicked
        )
    );

drop policy if exists "room_queue_append" on public.twins_room_queue;
create policy "room_queue_append" on public.twins_room_queue
    for insert to authenticated
    with check (
        added_by = (select auth.uid())
        and exists (
            select 1 from public.twins_room_members m
            where m.room_id = room_id
              and m.user_id = (select auth.uid())
              and not m.kicked
        )
    );

drop policy if exists "room_queue_host_update" on public.twins_room_queue;
create policy "room_queue_host_update" on public.twins_room_queue
    for update to authenticated
    using (
        exists (
            select 1 from public.twins_sync_rooms r
            where r.id = room_id
              and r.host_id = (select auth.uid())
              and r.status = 'active'
        )
    );

drop policy if exists "room_queue_host_delete" on public.twins_room_queue;
create policy "room_queue_host_delete" on public.twins_room_queue
    for delete to authenticated
    using (
        exists (
            select 1 from public.twins_sync_rooms r
            where r.id = room_id
              and r.host_id = (select auth.uid())
              and r.status = 'active'
        )
    );

drop policy if exists "room_messages_select" on public.twins_room_messages;
create policy "room_messages_select" on public.twins_room_messages
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_room_members m
            where m.room_id = room_id
              and m.user_id = (select auth.uid())
              and not m.kicked
        )
    );

drop policy if exists "room_messages_insert" on public.twins_room_messages;
create policy "room_messages_insert" on public.twins_room_messages
    for insert to authenticated
    with check (
        sender_id = (select auth.uid())
        and exists (
            select 1 from public.twins_room_members m
            where m.room_id = room_id
              and m.user_id = (select auth.uid())
              and not m.kicked
              and not m.muted
        )
    );

-- ============================================================================
-- Private Realtime Authorization (`realtime.messages`)
-- Topics: room:<room_uuid>:control and room:<room_uuid>:chat
-- ============================================================================
drop policy if exists "rt_room_receive_member" on realtime.messages;
create policy "rt_room_receive_member" on realtime.messages
    for select to authenticated
    using (
        realtime.topic() ~ '^room:[0-9a-f-]{36}:(control|chat)$'
        and exists (
            select 1 from public.twins_room_members m
            where m.room_id = split_part(realtime.topic(), ':', 2)::uuid
              and m.user_id = (select auth.uid())
              and not m.kicked
        )
    );

-- Only the active host can broadcast directly on :control
-- Chat messages go through Postgres + DB broadcast trigger below
drop policy if exists "rt_control_send_host_only" on realtime.messages;
create policy "rt_control_send_host_only" on realtime.messages
    for insert to authenticated
    with check (
        realtime.topic() ~ '^room:[0-9a-f-]{36}:control$'
        and exists (
            select 1 from public.twins_sync_rooms r
            where r.id = split_part(realtime.topic(), ':', 2)::uuid
              and r.host_id = (select auth.uid())
              and r.status = 'active'
        )
    );

-- ============================================================================
-- DB Broadcast Trigger for Chat Messages
-- ============================================================================
create or replace function public.twins_broadcast_chat_message()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    v_topic text := 'room:' || new.room_id::text || ':chat';
begin
    perform realtime.send(
        jsonb_build_object(
            'op', tg_op,
            'id', new.id,
            'room_id', new.room_id,
            'sender_id', new.sender_id,
            'body', case when new.deleted_at is null then new.body else '' end,
            'link_preview', case when new.deleted_at is null then new.link_preview else null end,
            'deleted_at', new.deleted_at,
            'created_at', new.created_at
        ),
        'chat_message',
        v_topic,
        true
    );
    return new;
end;
$$;

drop trigger if exists trg_twins_broadcast_chat on public.twins_room_messages;
create trigger trg_twins_broadcast_chat
    after insert or update on public.twins_room_messages
    for each row execute function public.twins_broadcast_chat_message();

-- ============================================================================
-- Host-Authoritative & Membership RPCs
-- ============================================================================
create or replace function public.twins_create_room(
    p_room_code text,
    p_room_name text,
    p_password text,
    p_max_people integer default 6
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_room public.twins_sync_rooms;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if char_length(trim(coalesce(p_password, ''))) < 4 then
        raise exception 'PASSWORD_TOO_SHORT';
    end if;

    insert into public.twins_sync_rooms (room_code, room_name, password_hash, host_id, max_people)
    values (
        upper(trim(p_room_code)),
        left(coalesce(nullif(trim(p_room_name), ''), 'Movie Night'), 40),
        crypt(p_password, gen_salt('bf')),
        v_me,
        greatest(2, least(12, coalesce(p_max_people, 6)))
    )
    returning * into v_room;

    insert into public.twins_sync_room_secrets (room_id, room_password)
    values (v_room.id, p_password);

    insert into public.twins_room_members (room_id, user_id, role)
    values (v_room.id, v_me, 'host');

    return jsonb_build_object(
        'room_id', v_room.id,
        'room_code', v_room.room_code,
        'host_epoch', v_room.host_epoch,
        'seq', v_room.seq,
        'host_id', v_room.host_id
    );
end;
$$;

create or replace function public.twins_join_room(p_room_code text, p_password text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_room public.twins_sync_rooms;
    v_kicked boolean;
    v_count integer;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;

    select * into v_room
    from public.twins_sync_rooms
    where room_code = upper(trim(p_room_code))
      and status = 'active'
      and expires_at > now()
    limit 1;

    if not found then raise exception 'ROOM_NOT_FOUND'; end if;
    if crypt(coalesce(p_password, ''), v_room.password_hash) <> v_room.password_hash then
        raise exception 'WRONG_PASSWORD';
    end if;

    select m.kicked into v_kicked
    from public.twins_room_members m
    where m.room_id = v_room.id and m.user_id = v_me;

    if coalesce(v_kicked, false) then raise exception 'USER_KICKED'; end if;

    select count(*) into v_count
    from public.twins_room_members
    where room_id = v_room.id and not kicked;

    if v_kicked is null and v_count >= v_room.max_people then
        raise exception 'ROOM_FULL';
    end if;

    insert into public.twins_room_members (room_id, user_id, role)
    values (v_room.id, v_me, case when v_room.host_id = v_me then 'host' else 'member' end)
    on conflict (room_id, user_id) do nothing;

    return jsonb_build_object(
        'room_id', v_room.id,
        'room_code', v_room.room_code,
        'room_name', v_room.room_name,
        'host_id', v_room.host_id,
        'host_epoch', v_room.host_epoch,
        'seq', v_room.seq,
        'snapshot', v_room.snapshot,
        'queue_version', v_room.queue_version
    );
end;
$$;

create or replace function public.twins_get_room_password(p_room_id uuid)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_pw text;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    select s.room_password into v_pw
    from public.twins_sync_room_secrets s
    join public.twins_sync_rooms r on r.id = s.room_id
    where s.room_id = p_room_id and r.host_id = v_me and r.status = 'active';
    if not found then raise exception 'HOST_ONLY'; end if;
    return v_pw;
end;
$$;

create or replace function public.twins_update_snapshot(
    p_room_id uuid,
    p_host_epoch bigint,
    p_seq bigint,
    p_snapshot jsonb
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    update public.twins_sync_rooms
    set seq = p_seq,
        snapshot = p_snapshot,
        updated_at = now()
    where id = p_room_id
      and host_id = v_me
      and status = 'active'
      and host_epoch = p_host_epoch
      and seq <= p_seq;
    return found;
end;
$$;

create or replace function public.twins_pass_host(p_room_id uuid, p_new_host_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_new_epoch bigint;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_room_members
        where room_id = p_room_id and user_id = p_new_host_id and not kicked
    ) then
        raise exception 'TARGET_NOT_MEMBER';
    end if;

    update public.twins_sync_rooms
    set host_id = p_new_host_id,
        host_epoch = host_epoch + 1,
        seq = 0,
        updated_at = now()
    where id = p_room_id and host_id = v_me and status = 'active'
    returning host_epoch into v_new_epoch;

    if not found then raise exception 'HOST_ONLY'; end if;

    update public.twins_room_members
    set role = case when user_id = p_new_host_id then 'host' else 'member' end
    where room_id = p_room_id;

    perform realtime.send(
        jsonb_build_object('event', 'HOST_CHANGED', 'new_host_id', p_new_host_id, 'host_epoch', v_new_epoch),
        'host_changed',
        'room:' || p_room_id::text || ':control',
        true
    );

    return jsonb_build_object('host_id', p_new_host_id, 'host_epoch', v_new_epoch);
end;
$$;

create or replace function public.twins_end_room(p_room_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    delete from public.twins_sync_rooms
    where id = p_room_id and host_id = v_me;
    return found;
end;
$$;

create or replace function public.twins_moderate_member(
    p_room_id uuid,
    p_target_user_id uuid,
    p_action text -- 'mute' | 'unmute' | 'kick'
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_sync_rooms
        where id = p_room_id and host_id = v_me and status = 'active'
    ) then
        raise exception 'HOST_ONLY';
    end if;

    if p_action = 'mute' then
        update public.twins_room_members set muted = true where room_id = p_room_id and user_id = p_target_user_id;
    elsif p_action = 'unmute' then
        update public.twins_room_members set muted = false where room_id = p_room_id and user_id = p_target_user_id;
    elsif p_action = 'kick' then
        update public.twins_room_members set kicked = true where room_id = p_room_id and user_id = p_target_user_id;
        perform realtime.send(
            jsonb_build_object('event', 'MEMBER_KICKED', 'target_user_id', p_target_user_id),
            'member_kicked',
            'room:' || p_room_id::text || ':control',
            true
        );
    else
        raise exception 'INVALID_ACTION';
    end if;
    return found;
end;
$$;

create or replace function public.twins_delete_message(p_room_id uuid, p_message_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_sync_rooms
        where id = p_room_id and host_id = v_me and status = 'active'
    ) then
        raise exception 'HOST_ONLY';
    end if;
    update public.twins_room_messages
    set deleted_at = now()
    where id = p_message_id and room_id = p_room_id;
    return found;
end;
$$;

create or replace function public.twins_append_queue(
    p_room_id uuid,
    p_url text,
    p_title text,
    p_source text default 'Stream',
    p_duration_sec bigint default 0,
    p_thumb_url text default ''
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_next_pos integer;
    v_ver bigint;
    v_item public.twins_room_queue;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_room_members
        where room_id = p_room_id and user_id = v_me and not kicked
    ) then
        raise exception 'NOT_MEMBER';
    end if;

    select coalesce(max(position), -1) + 1 into v_next_pos
    from public.twins_room_queue where room_id = p_room_id;

    insert into public.twins_room_queue (room_id, position, url, title, source, duration_sec, thumb_url, added_by)
    values (p_room_id, v_next_pos, p_url, p_title, p_source, p_duration_sec, p_thumb_url, v_me)
    returning * into v_item;

    update public.twins_sync_rooms
    set queue_version = queue_version + 1, updated_at = now()
    where id = p_room_id
    returning queue_version into v_ver;

    return jsonb_build_object('id', v_item.id, 'position', v_item.position, 'queue_version', v_ver);
end;
$$;

create or replace function public.twins_leave_room(p_room_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    delete from public.twins_room_members
    where room_id = p_room_id and user_id = v_me;
    return found;
end;
$$;

create or replace function public.twins_reorder_queue(p_room_id uuid, p_item_ids uuid[])
returns bigint
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_ver bigint;
    v_id uuid;
    v_idx integer := 0;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_sync_rooms
        where id = p_room_id and host_id = v_me and status = 'active'
    ) then
        raise exception 'HOST_ONLY';
    end if;

    foreach v_id in array coalesce(p_item_ids, array[]::uuid[]) loop
        update public.twins_room_queue
        set position = v_idx
        where id = v_id and room_id = p_room_id;
        v_idx := v_idx + 1;
    end loop;

    update public.twins_sync_rooms
    set queue_version = queue_version + 1, updated_at = now()
    where id = p_room_id
    returning queue_version into v_ver;
    return v_ver;
end;
$$;

create or replace function public.twins_remove_queue(p_room_id uuid, p_item_id uuid)
returns bigint
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_ver bigint;
begin
    if v_me is null then raise exception 'AUTH_REQUIRED'; end if;
    if not exists (
        select 1 from public.twins_sync_rooms
        where id = p_room_id and host_id = v_me and status = 'active'
    ) then
        raise exception 'HOST_ONLY';
    end if;

    delete from public.twins_room_queue
    where id = p_item_id and room_id = p_room_id;

    update public.twins_sync_rooms
    set queue_version = queue_version + 1, updated_at = now()
    where id = p_room_id
    returning queue_version into v_ver;
    return v_ver;
end;
$$;

revoke all on function public.twins_create_room(text, text, text, integer) from public, anon;
revoke all on function public.twins_join_room(text, text) from public, anon;
revoke all on function public.twins_leave_room(uuid) from public, anon;
revoke all on function public.twins_get_room_password(uuid) from public, anon;
revoke all on function public.twins_update_snapshot(uuid, bigint, bigint, jsonb) from public, anon;
revoke all on function public.twins_pass_host(uuid, uuid) from public, anon;
revoke all on function public.twins_end_room(uuid) from public, anon;
revoke all on function public.twins_moderate_member(uuid, uuid, text) from public, anon;
revoke all on function public.twins_delete_message(uuid, uuid) from public, anon;
revoke all on function public.twins_append_queue(uuid, text, text, text, bigint, text) from public, anon;
revoke all on function public.twins_reorder_queue(uuid, uuid[]) from public, anon;
revoke all on function public.twins_remove_queue(uuid, uuid) from public, anon;

grant execute on function public.twins_create_room(text, text, text, integer) to authenticated;
grant execute on function public.twins_join_room(text, text) to authenticated;
grant execute on function public.twins_leave_room(uuid) to authenticated;
grant execute on function public.twins_get_room_password(uuid) to authenticated;
grant execute on function public.twins_update_snapshot(uuid, bigint, bigint, jsonb) to authenticated;
grant execute on function public.twins_pass_host(uuid, uuid) to authenticated;
grant execute on function public.twins_end_room(uuid) to authenticated;
grant execute on function public.twins_moderate_member(uuid, uuid, text) to authenticated;
grant execute on function public.twins_delete_message(uuid, uuid) to authenticated;
grant execute on function public.twins_append_queue(uuid, text, text, text, bigint, text) to authenticated;
grant execute on function public.twins_reorder_queue(uuid, uuid[]) to authenticated;
grant execute on function public.twins_remove_queue(uuid, uuid) to authenticated;
