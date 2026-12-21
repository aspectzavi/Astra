-- Value-focused packages: every paid package grants at least one credit per
-- KES, with a visible bonus so the offer feels generous and transparent.
update public.plans set credits = 400, updated_at = now() where code = 'student';
update public.plans set credits = 1200, updated_at = now() where code = 'standard';
update public.plans set credits = 2500, updated_at = now() where code = 'premium';
