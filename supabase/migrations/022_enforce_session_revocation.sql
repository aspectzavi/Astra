create or replace function public.record_user_session(p_session_key text, p_app_version text default null, p_platform text default 'android')
returns jsonb language plpgsql security definer set search_path = public
as $$
begin
  if auth.uid() is null or nullif(trim(p_session_key), '') is null then return jsonb_build_object('ok', false); end if;
  if exists (select 1 from public.user_sessions where user_id = auth.uid() and session_key = left(trim(p_session_key), 120) and revoked_at is not null) then
    return jsonb_build_object('ok', false, 'revoked', true);
  end if;
  insert into public.user_sessions(user_id, session_key, app_version, platform, last_seen_at, revoked_at)
  values (auth.uid(), left(trim(p_session_key), 120), left(nullif(trim(p_app_version), ''), 32), left(coalesce(nullif(trim(p_platform), ''), 'android'), 24), now(), null)
  on conflict (user_id, session_key) do update set app_version = excluded.app_version, platform = excluded.platform, last_seen_at = excluded.last_seen_at;
  return jsonb_build_object('ok', true, 'revoked', false);
end;
$$;
grant execute on function public.record_user_session(text, text, text) to authenticated;
