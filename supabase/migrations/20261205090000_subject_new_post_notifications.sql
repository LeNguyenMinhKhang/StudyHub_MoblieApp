-- Notification 10.4: a new post in a subject the recipient follows.
-- Idempotent so the same body can be mirrored in supabase/schema.sql.
-- Depends on 20261106120000_notification_center.sql (+ _delivery for realtime fan-out).
--
-- Rules:
--   * Producer is an AFTER INSERT trigger on posts; recipients come only from
--     subject_follows, never from client input.
--   * The author, blocked/banned peers and followers who cannot see the post
--     (friends-only / private) are skipped. Visibility is re-checked at read
--     time by notification_visible, so later edits/blocks still hide the row.
--   * No new preference category: unfollowing the subject is the opt-out.
--   * Deleting the post cascades the notification (notifications.post_id).
begin;

-- 1. Allow the new source kind. NOT VALID keeps the upgrade safe for existing rows.
alter table public.notifications drop constraint if exists notifications_source_kind_check;
alter table public.notifications add constraint notifications_source_kind_check
  check (source_kind is null or source_kind in ('friendship','like','comment','post')) not valid;

-- The type list already includes new_post in schema.sql; restate it for databases
-- created before it was added.
alter table public.notifications drop constraint if exists notifications_type_check;
alter table public.notifications add constraint notifications_type_check
  check (type in ('like','comment','friend_request','friend_accept','best_answer','group_added','new_post')) not valid;

create index if not exists subject_follows_subject_idx on public.subject_follows(subject_id);

-- 2. Producer.
create or replace function studyhub_private.notify_subject_followers() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if new.subject_id is null then return null; end if;
  if not exists (select 1 from public.profiles where id = new.author_id and not is_banned) then
    return null;
  end if;
  insert into public.notifications(user_id, actor_id, type, post_id, source_kind, source_id, event_key, template_version)
    select f.user_id, new.author_id, 'new_post', new.id, 'post', new.id, 'new_post:' || new.id::text, 1
    from public.subject_follows f
    where f.subject_id = new.subject_id
      and f.user_id <> new.author_id
      and studyhub_private.friend_peer_available(new.author_id, f.user_id)
      and studyhub_private.post_viewable(f.user_id, new.id)
    on conflict (user_id, event_key) where event_key is not null do nothing;
  return null;
end;
$$;

drop trigger if exists notifications_subject_new_post on public.posts;
create trigger notifications_subject_new_post after insert on public.posts
  for each row execute function studyhub_private.notify_subject_followers();

revoke all on function studyhub_private.notify_subject_followers() from public, anon, authenticated;

notify pgrst, 'reload schema';
commit;
