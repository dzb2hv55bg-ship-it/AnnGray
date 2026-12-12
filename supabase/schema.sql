begin;
create table if not exists public.rooms (
  id uuid primary key,
  name text not null check (char_length(btrim(name)) between 1 and 60),
  owner_id uuid not null references auth.users(id),
  invite_code uuid unique not null,
  created_at timestamptz not null default now()
);
create table if not exists public.room_members (
  room_id uuid not null references public.rooms on delete cascade,
  user_id uuid not null references auth.users on delete cascade,
  joined_at timestamptz not null default now(),
  primary key(room_id,user_id)
);
create table if not exists public.room_clips (
  id uuid primary key,
  room_id uuid not null references public.rooms on delete cascade,
  author_id uuid not null references auth.users,
  author_name text not null check (char_length(author_name) between 1 and 64),
  filter_id text not null check (filter_id in ('natural','warm','film','cool','mono','fade')),
  duration_ms integer not null check (duration_ms between 2000 and 5000),
  recorded_at timestamptz not null,
  posted_at timestamptz not null default now(),
  storage_path text unique not null,
  unique(room_id,id),
  check (storage_path in (room_id::text||'/'||author_id::text||'/'||id::text||'.mp4',
                           room_id::text||'/'||author_id::text||'/'||id::text||'.webm'))
);
create table if not exists public.clip_reactions (
  room_id uuid not null,
  clip_id uuid not null,
  author_id uuid not null references auth.users,
  reaction text not null check (reaction in ('heart','spark','pulse')),
  primary key (clip_id,author_id),
  foreign key(room_id,clip_id) references public.room_clips(room_id,id) on delete cascade
);
create table if not exists public.clip_notes (
  id uuid primary key,
  room_id uuid not null,
  clip_id uuid not null,
  author_id uuid not null references auth.users,
  author_name text not null check (char_length(author_name) between 1 and 64),
  text text not null check (char_length(btrim(text)) between 1 and 120),
  position_ms integer not null check(position_ms between 0 and 5000),
  created_at timestamptz not null default now(),
  foreign key(room_id,clip_id) references public.room_clips(room_id,id) on delete cascade
);
create index if not exists room_clips_timeline on public.room_clips(room_id,recorded_at,id);
create index if not exists room_reactions_room on public.clip_reactions(room_id);
create index if not exists room_notes_room on public.clip_notes(room_id,created_at,id);
alter table public.rooms enable row level security;
alter table public.room_members enable row level security;
alter table public.room_clips enable row level security;
alter table public.clip_reactions enable row level security;
alter table public.clip_notes enable row level security;

create or replace function public.momento_is_member(target uuid) returns boolean
language sql stable security definer set search_path = ''
as $$ select exists(select 1 from public.room_members where room_id=target and user_id=auth.uid()) $$;
revoke all on function public.momento_is_member(uuid) from public;
grant execute on function public.momento_is_member(uuid) to authenticated;

create or replace function public.momento_create_room(room_key uuid, room_name text, room_code uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise insufficient_privilege; end if;
  insert into public.rooms(id,name,owner_id,invite_code)
    values(room_key,btrim(room_name),auth.uid(),room_code) on conflict(id) do nothing;
  if not exists(select 1 from public.rooms where id=room_key and owner_id=auth.uid() and invite_code=room_code) then
    raise insufficient_privilege;
  end if;
  insert into public.room_members(room_id,user_id) values(room_key,auth.uid()) on conflict do nothing;
end $$;
create or replace function public.momento_join_room(room_code uuid)
returns table(id uuid,name text) language plpgsql security definer set search_path = '' as $$
declare room_match public.rooms%rowtype;
begin
  if auth.uid() is null then raise insufficient_privilege; end if;
  select r.* into room_match from public.rooms r where r.invite_code=room_code;
  if not found then return; end if;
  insert into public.room_members(room_id,user_id) values(room_match.id,auth.uid()) on conflict do nothing;
  return query select room_match.id,room_match.name;
end $$;
revoke all on function public.momento_create_room(uuid,text,uuid),public.momento_join_room(uuid) from public;
grant execute on function public.momento_create_room(uuid,text,uuid),public.momento_join_room(uuid) to authenticated;

revoke all on public.rooms,public.room_members,public.room_clips,public.clip_reactions,public.clip_notes from anon,authenticated;
grant select(id,name,owner_id,created_at) on public.rooms to authenticated;
grant select on public.room_members,public.room_clips,public.clip_reactions,public.clip_notes to authenticated;
grant insert on public.room_clips,public.clip_notes to authenticated;
grant insert,update,delete on public.clip_reactions to authenticated;

drop policy if exists room_select on public.rooms;
create policy room_select on public.rooms for select to authenticated using (public.momento_is_member(id));
drop policy if exists membership_select on public.room_members;
create policy membership_select on public.room_members for select to authenticated using(public.momento_is_member(room_id));
drop policy if exists clip_select on public.room_clips;
create policy clip_select on public.room_clips for select to authenticated using(public.momento_is_member(room_id));
drop policy if exists clip_insert on public.room_clips;
create policy clip_insert on public.room_clips for insert to authenticated with check(
  author_id=auth.uid() and public.momento_is_member(room_id)
  and exists(select 1 from storage.objects where bucket_id='momento-room-clips' and name=storage_path)
);
drop policy if exists reaction_select on public.clip_reactions;
create policy reaction_select on public.clip_reactions for select to authenticated using(public.momento_is_member(room_id));
drop policy if exists reaction_write on public.clip_reactions;
create policy reaction_write on public.clip_reactions for all to authenticated
  using(author_id=auth.uid() and public.momento_is_member(room_id))
  with check(author_id=auth.uid() and public.momento_is_member(room_id));
drop policy if exists note_select on public.clip_notes;
create policy note_select on public.clip_notes for select to authenticated using(public.momento_is_member(room_id));
drop policy if exists note_insert on public.clip_notes;
create policy note_insert on public.clip_notes for insert to authenticated with check(
  author_id=auth.uid() and public.momento_is_member(room_id)
  and exists(select 1 from public.room_clips c where c.id=clip_id and position_ms<=c.duration_ms)
);

insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values('momento-room-clips','momento-room-clips',false,52428800,array['video/mp4','video/webm'])
on conflict(id) do update set public=false,file_size_limit=excluded.file_size_limit,allowed_mime_types=excluded.allowed_mime_types;
drop policy if exists momento_clip_upload on storage.objects;
create policy momento_clip_upload on storage.objects for insert to authenticated with check (
  bucket_id='momento-room-clips' and name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\.(mp4|webm)$'
  and (storage.foldername(name))[2]=auth.uid()::text
  and public.momento_is_member(case when (storage.foldername(name))[1] ~ '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$'
    then (storage.foldername(name))[1]::uuid end)
);
drop policy if exists momento_clip_download on storage.objects;
create policy momento_clip_download on storage.objects for select to authenticated using (
  bucket_id='momento-room-clips' and (
    ((storage.foldername(name))[2]=auth.uid()::text and public.momento_is_member(case
      when (storage.foldername(name))[1] ~ '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$' then (storage.foldername(name))[1]::uuid end))
    or exists(select 1 from public.room_clips c where c.storage_path=name and public.momento_is_member(c.room_id))
  )
);
commit;
