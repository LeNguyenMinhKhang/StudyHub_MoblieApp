
-- ============================================================
-- StudyHub - Report Management
-- 1. submit_content_report
-- 2. admin_list_reports
-- 3. admin_resolve_report
-- 4. admin_get_report_stats
-- ============================================================


-- ============================================================
-- 1. USER SUBMITS A REPORT
-- ============================================================

create or replace function public.submit_content_report(
    p_target_type text,
    p_target_id uuid,
    p_reason text
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_reporter_id uuid := auth.uid();
    v_report_id uuid;
    v_target_exists boolean := false;
begin
    if v_reporter_id is null then
        raise exception 'authentication required'
            using errcode = '42501';
    end if;

    if p_target_type not in ('post', 'comment', 'user') then
        raise exception 'invalid target type';
    end if;

    if p_target_id is null then
        raise exception 'target id is required';
    end if;

    if p_reason is null
       or length(btrim(p_reason)) < 5
       or length(btrim(p_reason)) > 500 then
        raise exception 'reason must contain 5 to 500 characters';
    end if;

    -- Validate target existence.
    if p_target_type = 'post' then
        select exists (
            select 1 from public.posts
            where id = p_target_id
        ) into v_target_exists;

    elsif p_target_type = 'comment' then
        select exists (
            select 1 from public.comments
            where id = p_target_id
        ) into v_target_exists;

    elsif p_target_type = 'user' then
        select exists (
            select 1 from public.profiles
            where id = p_target_id
        ) into v_target_exists;
    end if;

    if not v_target_exists then
        raise exception 'reported target does not exist';
    end if;

    -- Do not allow reporting yourself.
    if p_target_type = 'user'
       and p_target_id = v_reporter_id then
        raise exception 'cannot report yourself';
    end if;

    -- Prevent duplicate pending reports from the same user.
    if exists (
        select 1
        from public.reports r
        where r.reporter_id = v_reporter_id
          and r.target_type = p_target_type
          and r.target_id = p_target_id
          and r.status = 'pending'
    ) then
        raise exception 'you have already reported this target';
    end if;

    insert into public.reports (
        reporter_id,
        target_type,
        target_id,
        reason,
        status
    )
    values (
        v_reporter_id,
        p_target_type,
        p_target_id,
        btrim(p_reason),
        'pending'
    )
    returning id into v_report_id;

    return v_report_id;
end;
$$;


-- ============================================================
-- 2. ADMIN LIST REPORTS
-- ============================================================

create or replace function public.admin_list_reports(
    p_status text default 'pending',
    p_limit integer default 50,
    p_offset integer default 0
)
returns table (
    report_id uuid,
    reporter_id uuid,
    target_type text,
    target_id uuid,
    reason text,
    status text,
    created_at timestamptz,
    reporter_username text,
    reporter_display_name text,
    target_preview text,
    target_owner_id uuid,
    target_owner_username text,
    target_owner_display_name text
)
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_limit integer := p_limit;
    v_offset integer := p_offset;
begin
    if auth.uid() is null or not exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.role = 'admin'
          and not p.is_banned
    ) then
        raise exception 'admin access required'
            using errcode = '42501';
    end if;

    if p_status is not null
       and p_status not in ('all', 'pending', 'resolved') then
        raise exception 'invalid report status';
    end if;

    if v_limit is null or v_limit < 1 or v_limit > 100 then
        v_limit := 50;
    end if;

    if v_offset is null or v_offset < 0 then
        v_offset := 0;
    end if;

    return query
    select
        r.id,
        r.reporter_id,
        r.target_type,
        r.target_id,
        r.reason,
        r.status,
        r.created_at,

        reporter.username::text,
        reporter.display_name::text,

        case
            when r.target_type = 'post' then
                coalesce(
                    nullif(btrim(post.title), ''),
                    left(coalesce(post.content, ''), 200)
                )

            when r.target_type = 'comment' then
                left(coalesce(comment.content, ''), 200)

            when r.target_type = 'user' then
                coalesce(
                    nullif(btrim(target_user.display_name), ''),
                    target_user.username
                )

            else ''
        end::text,

        case
            when r.target_type = 'post' then post.author_id
            when r.target_type = 'comment' then comment.user_id
            when r.target_type = 'user' then target_user.id
            else null
        end,

        target_owner.username::text,
        target_owner.display_name::text

    from public.reports r

    left join public.profiles reporter
        on reporter.id = r.reporter_id

    left join public.posts post
        on r.target_type = 'post'
       and post.id = r.target_id

    left join public.comments comment
        on r.target_type = 'comment'
       and comment.id = r.target_id

    left join public.profiles target_user
        on r.target_type = 'user'
       and target_user.id = r.target_id

    left join public.profiles target_owner
        on target_owner.id = case
            when r.target_type = 'post' then post.author_id
            when r.target_type = 'comment' then comment.user_id
            when r.target_type = 'user' then target_user.id
            else null
        end

    where
        p_status is null
        or p_status = 'all'
        or r.status = p_status

    order by r.created_at desc, r.id

    limit v_limit
    offset v_offset;
end;
$$;


-- ============================================================
-- 3. ADMIN RESOLVES A REPORT
-- ============================================================

create or replace function public.admin_resolve_report(
    p_report_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_updated_count integer;
begin
    if auth.uid() is null or not exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.role = 'admin'
          and not p.is_banned
    ) then
        raise exception 'admin access required'
            using errcode = '42501';
    end if;

    update public.reports
    set status = 'resolved'
    where id = p_report_id
      and status = 'pending';

    get diagnostics v_updated_count = row_count;

    return v_updated_count > 0;
end;
$$;


-- ============================================================
-- 4. ADMIN REPORT STATISTICS
-- ============================================================

create or replace function public.admin_get_report_stats()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_result jsonb;
begin
    if auth.uid() is null or not exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.role = 'admin'
          and not p.is_banned
    ) then
        raise exception 'admin access required'
            using errcode = '42501';
    end if;

    select jsonb_build_object(
        'total',
        count(*),

        'pending',
        count(*) filter (
            where status = 'pending'
        ),

        'resolved',
        count(*) filter (
            where status = 'resolved'
        )
    )
    into v_result
    from public.reports;

    return v_result;
end;
$$;


-- ============================================================
-- 5. INDEXES
-- ============================================================

create index if not exists reports_status_created_at_idx
on public.reports(status, created_at desc);

create index if not exists reports_target_idx
on public.reports(target_type, target_id);

create index if not exists reports_reporter_idx
on public.reports(reporter_id);


-- ============================================================
-- 6. PERMISSIONS
-- ============================================================

revoke all on function public.submit_content_report(text, uuid, text)
from public, anon;

revoke all on function public.admin_list_reports(text, integer, integer)
from public, anon;

revoke all on function public.admin_resolve_report(uuid)
from public, anon;

revoke all on function public.admin_get_report_stats()
from public, anon;


grant execute on function public.submit_content_report(text, uuid, text)
to authenticated;

grant execute on function public.admin_list_reports(text, integer, integer)
to authenticated;

grant execute on function public.admin_resolve_report(uuid)
to authenticated;

grant execute on function public.admin_get_report_stats()
to authenticated;


notify pgrst, 'reload schema';
