-- ============================================================================
-- TWINS — by Y Play: Strict E2EE Blind-Relay Schema for Supabase (Postgres)
-- ============================================================================
-- ZERO plaintext messages, names, URLs, room codes, or passwords are stored.
-- Clients derive an AES-256-GCM key locally via PBKDF2WithHmacSHA256 and send
-- ONLY opaque Base64 ciphertext (`cipher_b64`) + SHA-256(`room_code`) hash.
--
-- IMPORTANT:
--   1. Only place SUPABASE_URL and the public ANON key in the Android app.
--   2. NEVER place the `service_role` key inside any APK or git repository.
--   3. Enable Anonymous Sign-Ins in Supabase Auth so `auth.uid()` is signed.
-- ============================================================================

create extension if not exists pgcrypto;

create table if not exists public.twins_rooms (
    room_hash text primary key check (char_length(room_hash) = 64),
    salt_b64 text not null check (char_length(salt_b64) between 16 and 64),
    max_people integer not null default 6 check (max_people between 2 and 12),
    host_uid uuid not null default auth.uid(),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '24 hours')
);

create table if not exists public.twins_frames (
    id bigserial primary key,
    room_hash text not null references public.twins_rooms(room_hash) on delete cascade,
    sender_uid uuid not null default auth.uid(),
    -- Opaque AES-256-GCM payload (random 12-byte IV + ciphertext + 128-bit auth tag).
    -- Contains encrypted JSON for chat, link preview, queue, countdown, or sync.
    cipher_b64 text not null check (char_length(cipher_b64) between 20 and 8192),
    created_at timestamptz not null default now()
);

create index if not exists idx_twins_frames_room_id on public.twins_frames (room_hash, id asc);
create index if not exists idx_twins_rooms_expires on public.twins_rooms (expires_at);

-- Strict Row-Level Security (RLS)
alter table public.twins_rooms enable row level security;
alter table public.twins_frames enable row level security;

-- Authenticated (including Anonymous Auth) users can create a room with valid expiry
drop policy if exists "twins_rooms_insert" on public.twins_rooms;
create policy "twins_rooms_insert" on public.twins_rooms
    for insert to authenticated
    with check (
        host_uid = auth.uid()
        and expires_at <= now() + interval '24 hours'
    );

-- Anyone with the SHA-256 room_hash can read room salt/cap while unexpired
drop policy if exists "twins_rooms_select" on public.twins_rooms;
create policy "twins_rooms_select" on public.twins_rooms
    for select to authenticated
    using (expires_at > now());

-- Only the host can delete (burn) the room immediately
drop policy if exists "twins_rooms_delete_host" on public.twins_rooms;
create policy "twins_rooms_delete_host" on public.twins_rooms
    for delete to authenticated
    using (host_uid = auth.uid());

-- Authenticated peers can append ONLY encrypted frames to an unexpired room
drop policy if exists "twins_frames_insert" on public.twins_frames;
create policy "twins_frames_insert" on public.twins_frames
    for insert to authenticated
    with check (
        sender_uid = auth.uid()
        and exists (
            select 1 from public.twins_rooms r
            where r.room_hash = twins_frames.room_hash
              and r.expires_at > now()
        )
    );

-- Authenticated peers can read ONLY opaque encrypted frames from unexpired rooms
drop policy if exists "twins_frames_select" on public.twins_frames;
create policy "twins_frames_select" on public.twins_frames
    for select to authenticated
    using (
        exists (
            select 1 from public.twins_rooms r
            where r.room_hash = twins_frames.room_hash
              and r.expires_at > now()
        )
    );

-- Auto-cleanup helper (schedule via pg_cron or Supabase Edge Function every hour)
create or replace function public.purge_expired_twins_rooms()
returns integer
language plpgsql
security definer
as $$
declare
    deleted_count integer;
begin
    delete from public.twins_rooms where expires_at <= now();
    get diagnostics deleted_count = row_count;
    return deleted_count;
end;
$$;
