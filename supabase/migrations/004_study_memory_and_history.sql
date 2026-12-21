-- Conversation history and opt-in long-term study memory.
create table if not exists public.study_sessions (
  id uuid primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  title text not null default 'Untitled study session',
  source text not null default 'screen_scan',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  ended_at timestamptz
);

create table if not exists public.scan_pages (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references public.study_sessions(id) on delete cascade,
  page_number integer not null check (page_number > 0),
  ocr_text text not null,
  content_hash text not null,
  created_at timestamptz not null default now(),
  unique(session_id, page_number),
  unique(session_id, content_hash)
);

create table if not exists public.conversation_messages (
  id uuid primary key default gen_random_uuid(),
  session_id uuid not null references public.study_sessions(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  role text not null check (role in ('user', 'assistant', 'system')),
  content text not null,
  event_type text not null default 'study_chat',
  created_at timestamptz not null default now()
);

create table if not exists public.study_memory (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  memory_type text not null check (memory_type in ('preference', 'weak_topic', 'saved_note', 'flashcard')),
  content text not null,
  source_session_id uuid references public.study_sessions(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists study_sessions_user_updated_idx on public.study_sessions(user_id, updated_at desc);
create index if not exists conversation_messages_session_created_idx on public.conversation_messages(session_id, created_at);
create index if not exists study_memory_user_updated_idx on public.study_memory(user_id, updated_at desc);

alter table public.study_sessions enable row level security;
alter table public.scan_pages enable row level security;
alter table public.conversation_messages enable row level security;
alter table public.study_memory enable row level security;

drop policy if exists study_sessions_self on public.study_sessions;
create policy study_sessions_self on public.study_sessions for all using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists scan_pages_self on public.scan_pages;
create policy scan_pages_self on public.scan_pages for all using (exists (select 1 from public.study_sessions s where s.id = session_id and s.user_id = auth.uid())) with check (exists (select 1 from public.study_sessions s where s.id = session_id and s.user_id = auth.uid()));
drop policy if exists conversation_messages_self on public.conversation_messages;
create policy conversation_messages_self on public.conversation_messages for all using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists study_memory_self on public.study_memory;
create policy study_memory_self on public.study_memory for all using (user_id = auth.uid()) with check (user_id = auth.uid());

grant select, insert, update, delete on public.study_sessions, public.scan_pages, public.conversation_messages, public.study_memory to authenticated;
