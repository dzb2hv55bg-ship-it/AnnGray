begin;
alter table public.room_members add column if not exists display_name text not null default ''
  check (char_length(display_name)<=60);
alter table public.room_members add column if not exists avatar_color text not null default 'blue'
  check (avatar_color in ('blue','sage','clay','plum'));

create or replace function public.momento_update_room_identity(member_name text, member_color text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise insufficient_privilege; end if;
  update public.room_members
    set display_name=btrim(member_name), avatar_color=member_color
    where user_id=auth.uid();
end $$;
revoke all on function public.momento_update_room_identity(text,text) from public;
grant execute on function public.momento_update_room_identity(text,text) to authenticated;
commit;
