-- New post in a followed subject (10.4): recipients, visibility, blocks, idempotency, cleanup.
-- Runs as supabase_admin inside one transaction that is always rolled back.
\set ON_ERROR_STOP 1
begin;

insert into public.subjects(id, name) values
  ('30000000-0000-0000-0000-000000000001', 'nt subject followed'),
  ('30000000-0000-0000-0000-000000000002', 'nt subject other');

do $$
declare a uuid := nt.uid('a'); b uuid := nt.uid('b'); c uuid := nt.uid('c'); d uuid := nt.uid('d');
  s1 uuid := '30000000-0000-0000-0000-000000000001'; s2 uuid := '30000000-0000-0000-0000-000000000002';
  post uuid; n record; jobs_before bigint;
begin
  -- A, C and the author B follow s1; D follows nothing.
  insert into public.subject_follows(subject_id, user_id) values (s1, a), (s1, b), (s1, c);

  -- Public post in s1: every follower except the author is notified once, with delivery.
  jobs_before := nt.jobs(a);
  insert into public.posts(author_id, subject_id, title, type) values (b, s1, 'public', 'question:public')
    returning id into post;
  select * into n from public.notifications where user_id = a and type = 'new_post';
  assert n.actor_id = b and n.post_id = post and n.source_kind = 'post' and n.source_id = post
     and n.event_key = 'new_post:' || post and n.template_version = 1 and not n.is_read, 'new_post shape';
  assert nt.inbox(c, 'new_post') = 1, 'other follower notified';
  assert nt.inbox(b, 'new_post') = 0, 'author not notified';
  assert nt.inbox(d, 'new_post') = 0, 'non-follower not notified';
  assert nt.jobs(a) = jobs_before + 1, 'new_post enqueues delivery';

  -- Visible through the inbox RPC and opens to the post.
  perform nt.act_as(a);
  assert (public.list_my_notifications_v2('all', 20)->'items'->0->>'type') = 'new_post', 'listed for follower';
  assert (public.open_my_notification(n.id)->>'post_id')::uuid = post, 'opens the post';
  perform nt.reset_role();

  -- Deleting the post removes its notifications.
  delete from public.posts where id = post;
  assert (select count(*) from public.notifications where type = 'new_post') = 0, 'post delete cascades';

  -- Posts without a subject or in an unfollowed subject notify nobody.
  insert into public.posts(author_id, subject_id, title, type) values (b, null, 'no subject', 'question:public');
  insert into public.posts(author_id, subject_id, title, type) values (b, s2, 'other', 'question:public');
  assert (select count(*) from public.notifications where type = 'new_post') = 0, 'only followed subjects';

  -- Friends-only and private posts skip followers who cannot see them (A and C are not B's friends).
  insert into public.posts(author_id, subject_id, title, type) values (b, s1, 'friends', 'none:friends');
  insert into public.posts(author_id, subject_id, title, type) values (b, s1, 'private', 'private');
  assert (select count(*) from public.notifications where type = 'new_post') = 0, 'invisible posts do not notify';

  -- A blocked pair is skipped; the other follower still gets it.
  insert into public.blocks(blocker_id, blocked_id) values (a, b);
  insert into public.posts(author_id, subject_id, title, type) values (b, s1, 'after block', 'question:public')
    returning id into post;
  assert nt.inbox(a, 'new_post') = 0, 'blocked follower skipped';
  assert nt.inbox(c, 'new_post') = 1, 'unblocked follower notified';
  delete from public.blocks where blocker_id = a and blocked_id = b;

  -- Retrying the producer for the same post keeps one row per recipient.
  insert into public.notifications(user_id, actor_id, type, post_id, source_kind, source_id, event_key, template_version)
    values (c, b, 'new_post', post, 'post', post, 'new_post:' || post, 1)
    on conflict (user_id, event_key) where event_key is not null do nothing;
  assert nt.inbox(c, 'new_post') = 1, 'idempotent event key';

  -- Banned authors notify nobody.
  update public.profiles set is_banned = true where id = b;
  insert into public.posts(author_id, subject_id, title, type) values (b, s1, 'banned', 'question:public');
  assert nt.inbox(c, 'new_post') = 1, 'banned author skipped';
  update public.profiles set is_banned = false where id = b;

  assert not has_function_privilege('authenticated',
    'studyhub_private.notify_subject_followers()', 'execute'), 'producer stays private';
end $$;

select 'PASS 04_new_post' as result;
rollback;
