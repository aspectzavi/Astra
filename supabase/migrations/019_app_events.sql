-- Unified product analytics events. Never store OCR text, prompts, answers,
-- phone numbers, payment secrets, or other sensitive content in metadata.
create table if not exists public.app_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  event_name text not null,
  category text not null default 'product',
  status text not null default 'success' check (status in ('started', 'success', 'failed', 'cancelled')),
  source text not null default 'android',
  app_version text,
  platform text not null default 'android',
  session_id text,
  duration_ms bigint,
  error_code text,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists app_events_user_created_idx on public.app_events(user_id, created_at desc);
create index if not exists app_events_name_created_idx on public.app_events(event_name, created_at desc);
create index if not exists app_events_category_created_idx on public.app_events(category, created_at desc);

alter table public.app_events enable row level security;
drop policy if exists app_events_self_read on public.app_events;
create policy app_events_self_read on public.app_events for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists app_events_self_insert on public.app_events;
create policy app_events_self_insert on public.app_events for insert with check (user_id = auth.uid());

grant select, insert on public.app_events to authenticated;

create or replace function public.record_app_event(
  p_event_name text,
  p_category text default 'product',
  p_status text default 'success',
  p_source text default 'android',
  p_session_id text default null,
  p_duration_ms bigint default null,
  p_error_code text default null,
  p_metadata jsonb default '{}'::jsonb
)
returns uuid
language plpgsql
security definer set search_path = public
as $$
declare
  inserted_id uuid;
begin
  if auth.uid() is null then return null; end if;
  if nullif(trim(coalesce(p_event_name, '')), '') is null then return null; end if;
  if p_status not in ('started', 'success', 'failed', 'cancelled') then p_status := 'failed'; end if;
  insert into public.app_events(user_id, event_name, category, status, source, app_version, platform, session_id, duration_ms, error_code, metadata)
  values (auth.uid(), left(trim(p_event_name), 80), left(coalesce(nullif(trim(p_category), ''), 'product'), 40), p_status,
          left(coalesce(nullif(trim(p_source), ''), 'android'), 40), nullif(left(current_setting('request.headers', true)::jsonb->>'x-astra-app-version', 32), ''),
          left(coalesce(current_setting('request.headers', true)::jsonb->>'x-astra-platform', 'android'), 24), left(p_session_id, 120), p_duration_ms,
          nullif(left(p_error_code, 120), ''), coalesce(p_metadata, '{}'::jsonb))
  returning id into inserted_id;
  return inserted_id;
end;
$$;

grant execute on function public.record_app_event(text, text, text, text, text, bigint, text, jsonb) to authenticated;
