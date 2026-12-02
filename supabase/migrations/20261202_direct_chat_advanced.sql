-- =====================================================================
-- Migration: Advanced Direct Chat (Presence, Links, Search, Manage & Delete)
-- File: supabase/migrations/20261202_direct_chat_advanced.sql
-- =====================================================================
begin;

-- ---------------------------------------------------------------------
-- 1. Online Presence on public.profiles + Realtime
-- ---------------------------------------------------------------------
alter table public.profiles
    add column if not exists is_online boolean not null default false,
    add column if not exists last_seen_at timestamptz;

create index if not exists profiles_online_last_seen_idx
    on public.profiles(is_online, last_seen_at);

do $$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'profiles'
    ) then
        alter publication supabase_realtime add table public.profiles;
    end if;
end $$;

alter table public.profiles replica identity full;

create or replace function public.is_user_online(
    p_is_online boolean,
    p_last_seen_at timestamptz
)
returns boolean
language sql
stable
set search_path = ''
as $$
    select coalesce(p_is_online, false)
       and p_last_seen_at is not null
       and p_last_seen_at > now() - interval '2 minutes';
$$;

create or replace function public.update_my_presence(
    p_is_online boolean default true
)
returns void
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
begin
    if v_actor is null then
        return;
    end if;

    update public.profiles
    set is_online = coalesce(p_is_online, false),
        last_seen_at = now()
    where id = v_actor;
end;
$$;

revoke all on function public.update_my_presence(boolean) from public, anon;
grant execute on function public.update_my_presence(boolean) to authenticated;

-- ---------------------------------------------------------------------
-- 2. Link Messages, Edit, Recall, Pin, and Per-User Deletion
-- ---------------------------------------------------------------------
alter table public.messages drop constraint if exists messages_type_check;
alter table public.messages add constraint messages_type_check
    check (type in ('text', 'image', 'file', 'document', 'link'));

alter table public.messages
    add column if not exists edited_at timestamptz,
    add column if not exists recalled_at timestamptz;

alter table public.conversations
    add column if not exists pinned_message_id uuid references public.messages(id) on delete set null;

alter table public.conversation_members
    add column if not exists hidden_when_empty boolean not null default false,
    add column if not exists cleared_at timestamptz;

create table if not exists public.message_deletions (
    message_id uuid not null references public.messages(id) on delete cascade,
    user_id uuid not null references public.profiles(id) on delete cascade,
    deleted_at timestamptz not null default now(),
    primary key (message_id, user_id)
);

create index if not exists message_deletions_user_idx
    on public.message_deletions(user_id, message_id);

alter table public.message_deletions enable row level security;

drop policy if exists "message_deletions_select_own" on public.message_deletions;
create policy "message_deletions_select_own"
on public.message_deletions
for select
using (auth.uid() = user_id);

drop policy if exists "message_deletions_insert_own" on public.message_deletions;
create policy "message_deletions_insert_own"
on public.message_deletions
for insert
with check (
    auth.uid() = user_id
    and exists (
        select 1 from public.messages m
        where m.id = message_id
          and public.is_conversation_member(m.conversation_id, auth.uid())
    )
);

drop policy if exists "message_deletions_delete_own" on public.message_deletions;
create policy "message_deletions_delete_own"
on public.message_deletions
for delete
using (auth.uid() = user_id);

grant select, insert, delete on public.message_deletions to authenticated;

-- Hide deleted-for-me messages automatically via RLS
drop policy if exists "messages_select_member" on public.messages;
create policy "messages_select_member"
on public.messages
for select
using (
    public.is_conversation_member(conversation_id, auth.uid())
    and public.direct_chat_available(conversation_id, auth.uid())
    and not exists (
        select 1 from public.message_deletions md
        where md.message_id = id and md.user_id = auth.uid()
    )
);

-- ---------------------------------------------------------------------
-- 3. Update send_chat_message to support 'link' and unhide direct chats
-- ---------------------------------------------------------------------
create or replace function public.send_chat_message(
    p_conversation_id uuid,
    p_content text default null,
    p_type text default 'text',
    p_file_url text default null
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_sender_id uuid := auth.uid();
    v_type text := coalesce(p_type, 'text');
    v_conversation_type text;
    v_study_group_id uuid;
    v_msg record;
begin
    if v_sender_id is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    select c.type, c.study_group_id
    into v_conversation_type, v_study_group_id
    from public.conversations c
    where c.id = p_conversation_id;

    if not found or not public.is_conversation_member(p_conversation_id, v_sender_id) then
        raise exception 'user is not a member of this conversation' using errcode = '42501';
    end if;

    if v_conversation_type = 'direct'
       and not public.direct_chat_available(p_conversation_id, v_sender_id) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    if v_type = 'text' and (p_content is null or btrim(p_content) = '') then
        raise exception 'content cannot be empty for text message' using errcode = '22023';
    end if;

    if v_type in ('image', 'document', 'file', 'link')
       and (p_file_url is null or btrim(p_file_url) = '') then
        raise exception 'file_url cannot be empty for media/document/link message' using errcode = '22023';
    end if;

    if v_conversation_type = 'direct' then
        update public.messages
        set status = 'read'
        where conversation_id = p_conversation_id
          and sender_id <> v_sender_id
          and status not in ('read', 'seen');

        -- Unhide direct chat for both members when a new message arrives
        update public.conversation_members
        set hidden_when_empty = false
        where conversation_id = p_conversation_id
          and hidden_when_empty = true;
    end if;

    insert into public.messages (id, conversation_id, sender_id, type, content, file_url, status, created_at)
    values (gen_random_uuid(), p_conversation_id, v_sender_id, v_type, p_content, p_file_url, 'sent', now())
    returning * into v_msg;

    insert into public.conversation_members (conversation_id, user_id, role, last_read_at, hidden_when_empty)
    values (p_conversation_id, v_sender_id, 'member', now(), false)
    on conflict (conversation_id, user_id) do update
        set last_read_at = excluded.last_read_at,
            hidden_when_empty = false;

    return to_jsonb(v_msg);
end;
$$;

grant execute on function public.send_chat_message(uuid, text, text, text) to authenticated;

-- ---------------------------------------------------------------------
-- 4. Update list_my_conversations with peer presence + deletion/recall support
-- ---------------------------------------------------------------------
drop function if exists public.list_my_conversations();

create function public.list_my_conversations()
returns table (
    conversation_id uuid,
    type text,
    title text,
    avatar_url text,
    last_message_content text,
    last_message_type text,
    last_message_at timestamptz,
    unread_count bigint,
    study_group_id uuid,
    peer_user_id uuid,
    peer_is_online boolean,
    peer_last_seen_at timestamptz
)
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    return query
    with my_convs as (
        select m.conversation_id as cid,
               c.type as ctype,
               c.study_group_id as sgid,
               m.last_read_at as read_at,
               m.hidden_when_empty as hide_empty,
               null::text as group_title
        from public.conversation_members m
        join public.conversations c on c.id = m.conversation_id
        where m.user_id = v_actor
          and c.study_group_id is null
        union all
        select c.id,
               c.type,
               c.study_group_id,
               coalesce(cm.last_read_at, sgm.joined_at),
               false,
               g.name
        from public.study_group_members sgm
        join public.study_groups g on g.id = sgm.group_id and g.archived_at is null
        join public.conversations c on c.study_group_id = g.id
        left join public.conversation_members cm
          on cm.conversation_id = c.id and cm.user_id = v_actor
        where sgm.user_id = v_actor
          and exists (select 1 from public.profiles p where p.id = v_actor and not p.is_banned)
    ),
    direct_peers as (
        select distinct on (other_m.conversation_id)
               other_m.conversation_id as cid,
               p.id as peer_id,
               p.display_name as peer_name,
               p.avatar_url as peer_avatar,
               public.is_user_online(p.is_online, p.last_seen_at) as peer_online,
               p.last_seen_at as peer_last_seen
        from my_convs mc
        join public.conversation_members other_m
          on other_m.conversation_id = mc.cid and other_m.user_id <> v_actor
        join public.profiles p on p.id = other_m.user_id
        where mc.ctype = 'direct'
    ),
    conv_details as (
        select mc.cid as id,
               mc.ctype as ctype,
               mc.sgid as sgid,
               mc.read_at as read_at,
               mc.hide_empty as hide_empty,
               dp.peer_id,
               coalesce(dp.peer_online, false) as peer_online,
               dp.peer_last_seen,
               case
                   when mc.ctype = 'direct' then dp.peer_name
                   when mc.sgid is not null then mc.group_title
                   else c.name
               end as computed_title,
               case
                   when mc.ctype = 'direct' then dp.peer_avatar
                   when mc.sgid is not null then null
                   else c.avatar_url
               end as computed_avatar
        from my_convs mc
        join public.conversations c on c.id = mc.cid
        left join direct_peers dp on dp.cid = mc.cid
    ),
    last_msgs as (
        select distinct on (msg.conversation_id)
               msg.conversation_id as cid,
               case when msg.recalled_at is not null then null else msg.content end as content,
               case when msg.recalled_at is not null then 'recalled' else msg.type end as mtype,
               msg.created_at
        from public.messages msg
        join my_convs mc on mc.cid = msg.conversation_id
        where not exists (
            select 1 from public.message_deletions md
            where md.message_id = msg.id and md.user_id = v_actor
        )
        order by msg.conversation_id, msg.created_at desc
    ),
    unreads as (
        select msg.conversation_id as cid, count(*) as n
        from public.messages msg
        join my_convs mc on mc.cid = msg.conversation_id
        where msg.sender_id <> v_actor
          and msg.recalled_at is null
          and (mc.read_at is null or msg.created_at > mc.read_at)
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = msg.id and md.user_id = v_actor
          )
        group by msg.conversation_id
    )
    select cd.id,
           cd.ctype,
           coalesce(cd.computed_title, 'Trò chuyện'),
           cd.computed_avatar,
           lm.content,
           lm.mtype,
           lm.created_at,
           coalesce(u.n, 0),
           cd.sgid,
           cd.peer_id,
           cd.peer_online,
           cd.peer_last_seen
    from conv_details cd
    left join last_msgs lm on lm.cid = cd.id
    left join unreads u on u.cid = cd.id
    where (cd.ctype <> 'direct' or public.direct_chat_available(cd.id, v_actor))
      and (cd.sgid is null or lm.created_at is not null)
      and not (cd.hide_empty and lm.created_at is null)
    order by coalesce(lm.created_at, '1970-01-01'::timestamptz) desc;
end;
$$;

grant execute on function public.list_my_conversations() to authenticated;

-- Also update get_or_create_direct_conversation to unhide when opened from Profile
create or replace function public.get_or_create_direct_conversation(
    p_target_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'studyhub_private', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_conversation_id uuid;
    v_target_name text;
    v_target_avatar text;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    if p_target_id is null or p_target_id = v_actor then
        raise exception 'invalid target user' using errcode = '22023';
    end if;

    if not studyhub_private.friend_peer_available(v_actor, p_target_id) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    select p.display_name, p.avatar_url
    into v_target_name, v_target_avatar
    from public.profiles p
    where p.id = p_target_id and not p.is_banned;

    if not found then
        raise exception 'target user unavailable' using errcode = 'P0002';
    end if;

    select c.id into v_conversation_id
    from public.conversations c
    where c.type = 'direct'
      and exists (select 1 from public.conversation_members m where m.conversation_id = c.id and m.user_id = v_actor)
      and exists (select 1 from public.conversation_members m where m.conversation_id = c.id and m.user_id = p_target_id)
    limit 1;

    if v_conversation_id is null then
        insert into public.conversations (type, created_by)
        values ('direct', v_actor)
        returning id into v_conversation_id;

        insert into public.conversation_members (conversation_id, user_id, role)
        values
            (v_conversation_id, v_actor, 'admin'),
            (v_conversation_id, p_target_id, 'member')
        on conflict (conversation_id, user_id) do nothing;
    else
        update public.conversation_members
        set hidden_when_empty = false
        where conversation_id = v_conversation_id and user_id = v_actor;
    end if;

    return jsonb_build_object(
        'conversation_id', v_conversation_id,
        'target_user_id', p_target_id,
        'target_display_name', v_target_name,
        'target_avatar_url', v_target_avatar
    );
end;
$$;

grant execute on function public.get_or_create_direct_conversation(uuid) to authenticated;

-- ---------------------------------------------------------------------
-- 5. Direct Chat Details, Message Management, Search & Deletion RPCs
-- ---------------------------------------------------------------------
create or replace function public.get_direct_chat_details(
    p_conversation_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_conv record;
    v_peer record;
    v_pinned jsonb;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    select c.id, c.type, c.pinned_message_id
    into v_conv
    from public.conversations c
    where c.id = p_conversation_id;

    if not found or v_conv.type <> 'direct'
       or not public.is_conversation_member(p_conversation_id, v_actor)
       or not public.direct_chat_available(p_conversation_id, v_actor) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    select p.id, p.display_name, p.avatar_url,
           public.is_user_online(p.is_online, p.last_seen_at) as peer_is_online,
           p.last_seen_at
    into v_peer
    from public.conversation_members cm
    join public.profiles p on p.id = cm.user_id
    where cm.conversation_id = p_conversation_id
      and cm.user_id <> v_actor
    limit 1;

    if not found then
        raise exception 'peer not found' using errcode = 'P0002';
    end if;

    if v_conv.pinned_message_id is not null then
        select to_jsonb(m)
        into v_pinned
        from public.messages m
        where m.id = v_conv.pinned_message_id
          and m.conversation_id = p_conversation_id
          and m.recalled_at is null
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = m.id and md.user_id = v_actor
          );
    end if;

    return jsonb_build_object(
        'conversation_id', v_conv.id,
        'peer_user_id', v_peer.id,
        'peer_display_name', v_peer.display_name,
        'peer_avatar_url', v_peer.avatar_url,
        'peer_is_online', coalesce(v_peer.peer_is_online, false),
        'peer_last_seen_at', v_peer.last_seen_at,
        'pinned_message', v_pinned
    );
end;
$$;

grant execute on function public.get_direct_chat_details(uuid) to authenticated;

create or replace function public.edit_direct_message(
    p_message_id uuid,
    p_content text
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_msg public.messages;
    v_type text;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    if p_content is null or btrim(p_content) = '' then
        raise exception 'content cannot be empty' using errcode = '22023';
    end if;

    select m.*, c.type as conv_type
    into v_msg
    from public.messages m
    join public.conversations c on c.id = m.conversation_id
    where m.id = p_message_id;

    if not found then
        raise exception 'message not found' using errcode = 'P0002';
    end if;

    if v_msg.sender_id <> v_actor then
        raise exception 'not message owner' using errcode = '42501';
    end if;

    select c.type into v_type from public.conversations c where c.id = v_msg.conversation_id;
    if v_type <> 'direct' or not public.direct_chat_available(v_msg.conversation_id, v_actor) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    if v_msg.recalled_at is not null or v_msg.type not in ('text', 'link') then
        raise exception 'message cannot be edited' using errcode = '22023';
    end if;

    update public.messages
    set content = btrim(p_content),
        edited_at = now()
    where id = p_message_id
    returning * into v_msg;

    return to_jsonb(v_msg);
end;
$$;

grant execute on function public.edit_direct_message(uuid, text) to authenticated;

create or replace function public.recall_direct_message(
    p_message_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_msg public.messages;
    v_conv_type text;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    select * into v_msg from public.messages where id = p_message_id;
    if not found then
        raise exception 'message not found' using errcode = 'P0002';
    end if;

    if v_msg.sender_id <> v_actor then
        raise exception 'not message owner' using errcode = '42501';
    end if;

    select c.type into v_conv_type from public.conversations c where c.id = v_msg.conversation_id;
    if v_conv_type <> 'direct' or not public.direct_chat_available(v_msg.conversation_id, v_actor) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    update public.conversations
    set pinned_message_id = null
    where id = v_msg.conversation_id
      and pinned_message_id = p_message_id;

    update public.messages
    set recalled_at = now(),
        content = null,
        file_url = null
    where id = p_message_id
    returning * into v_msg;

    return to_jsonb(v_msg);
end;
$$;

grant execute on function public.recall_direct_message(uuid) to authenticated;

create or replace function public.delete_messages_for_me(
    p_message_ids uuid[]
)
returns int
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_count int := 0;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    if p_message_ids is null or cardinality(p_message_ids) = 0 then
        return 0;
    end if;

    insert into public.message_deletions (message_id, user_id)
    select m.id, v_actor
    from public.messages m
    where m.id = any(p_message_ids)
      and public.is_conversation_member(m.conversation_id, v_actor)
    on conflict (message_id, user_id) do nothing;

    get diagnostics v_count = row_count;
    return v_count;
end;
$$;

grant execute on function public.delete_messages_for_me(uuid[]) to authenticated;

create or replace function public.clear_direct_conversation_history(
    p_conversation_id uuid,
    p_hide_conversation boolean default false
)
returns int
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_conv_type text;
    v_count int := 0;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    select c.type into v_conv_type from public.conversations c where c.id = p_conversation_id;
    if not found or v_conv_type <> 'direct'
       or not public.is_conversation_member(p_conversation_id, v_actor) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    insert into public.message_deletions (message_id, user_id)
    select m.id, v_actor
    from public.messages m
    where m.conversation_id = p_conversation_id
    on conflict (message_id, user_id) do nothing;

    get diagnostics v_count = row_count;

    update public.conversation_members
    set hidden_when_empty = coalesce(p_hide_conversation, false),
        cleared_at = now(),
        last_read_at = now()
    where conversation_id = p_conversation_id
      and user_id = v_actor;

    return v_count;
end;
$$;

grant execute on function public.clear_direct_conversation_history(uuid, boolean) to authenticated;

create or replace function public.pin_direct_message(
    p_conversation_id uuid,
    p_message_id uuid default null
)
returns jsonb
language plpgsql
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
declare
    v_actor uuid := auth.uid();
    v_conv_type text;
    v_msg public.messages;
begin
    if v_actor is null then
        raise exception 'not authenticated' using errcode = '42501';
    end if;

    select c.type into v_conv_type from public.conversations c where c.id = p_conversation_id;
    if not found or v_conv_type <> 'direct'
       or not public.is_conversation_member(p_conversation_id, v_actor)
       or not public.direct_chat_available(p_conversation_id, v_actor) then
        raise exception 'direct conversation unavailable' using errcode = '42501';
    end if;

    if p_message_id is null then
        update public.conversations
        set pinned_message_id = null
        where id = p_conversation_id;
        return null;
    end if;

    select * into v_msg
    from public.messages m
    where m.id = p_message_id
      and m.conversation_id = p_conversation_id
      and m.recalled_at is null
      and not exists (
          select 1 from public.message_deletions md
          where md.message_id = m.id and md.user_id = v_actor
      );

    if not found then
        raise exception 'message cannot be pinned' using errcode = 'P0002';
    end if;

    update public.conversations
    set pinned_message_id = p_message_id
    where id = p_conversation_id;

    return to_jsonb(v_msg);
end;
$$;

grant execute on function public.pin_direct_message(uuid, uuid) to authenticated;

create or replace function public.search_conversation_messages(
    p_conversation_id uuid,
    p_query text
)
returns setof public.messages
language sql
stable
security definer
set search_path = 'public', 'auth', 'pg_temp'
as $$
    select m.*
    from public.messages m
    where m.conversation_id = p_conversation_id
      and auth.uid() is not null
      and public.is_conversation_member(p_conversation_id, auth.uid())
      and public.direct_chat_available(p_conversation_id, auth.uid())
      and m.recalled_at is null
      and not exists (
          select 1 from public.message_deletions md
          where md.message_id = m.id and md.user_id = auth.uid()
      )
      and btrim(coalesce(p_query, '')) <> ''
      and (
          coalesce(m.content, '') ilike '%' || replace(replace(replace(btrim(p_query), '\', '\\'), '%', '\%'), '_', '\_') || '%' escape '\'
          or coalesce(m.file_url, '') ilike '%' || replace(replace(replace(btrim(p_query), '\', '\\'), '%', '\%'), '_', '\_') || '%' escape '\'
      )
    order by m.created_at desc
    limit 100;
$$;

grant execute on function public.search_conversation_messages(uuid, text) to authenticated;

notify pgrst, 'reload schema';
commit;
