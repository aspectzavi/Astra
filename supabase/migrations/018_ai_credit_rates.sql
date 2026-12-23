-- Admin-configurable credit cost for each AI study action.
insert into public.system_settings (key, value) values
  ('ai_cost_screen_question', '{"value":1}'::jsonb),
  ('ai_cost_photo_question', '{"value":2}'::jsonb),
  ('ai_cost_pdf_question', '{"value":3}'::jsonb),
  ('ai_cost_quiz_answer', '{"value":3}'::jsonb),
  ('ai_cost_tutor_session', '{"value":5}'::jsonb)
on conflict (key) do nothing;
