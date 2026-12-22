-- Live presence and AI-call monitoring for the admin dashboard.
create table if not exists public.user_presence (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  last_seen_at timestamptz not null default now(),
  app_version text,
  platform text not null default 'android',
  updated_at timestamptz not null default now()
);

create table if not exists public.ai_call_activity (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  event_type text not null,
  model text,
  status text not null default 'active' check (status in ('active', 'completed', 'failed')),
  started_at timestamptz not null default now(),
  completed_at timestamptz
);

create index if not exists user_presence_last_seen_idx on public.user_presence(last_seen_at desc);
create index if not exists ai_call_activity_status_started_idx on public.ai_call_activity(status, started_at desc);

alter table public.user_presence enable row level security;
alter table public.ai_call_activity enable row level security;

drop policy if exists presence_self_read on public.user_presence;
create policy presence_self_read on public.user_presence for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists presence_self_write on public.user_presence;
create policy presence_self_write on public.user_presence for insert with check (user_id = auth.uid());
create policy presence_self_update on public.user_presence for update using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists ai_activity_self_read on public.ai_call_activity;
create policy ai_activity_self_read on public.ai_call_activity for select using (user_id = auth.uid() or public.is_admin());

grant select, insert, update on public.user_presence to authenticated;
grant select on public.ai_call_activity to authenticated;

create or replace function public.record_user_presence(p_app_version text default null, p_platform text default 'android')
returns void language plpgsql security definer set search_path = public
as $$
begin
  if auth.uid() is null then return; end if;
  insert into public.user_presence(user_id, last_seen_at, app_version, platform, updated_at)
  values (auth.uid(), now(), left(nullif(trim(p_app_version), ''), 32), left(coalesce(nullif(trim(p_platform), ''), 'android'), 24), now())
  on conflict (user_id) do update set last_seen_at = excluded.last_seen_at, app_version = excluded.app_version, platform = excluded.platform, updated_at = excluded.updated_at;
end;
$$;

grant execute on function public.record_user_presence(text, text) to authenticated;
