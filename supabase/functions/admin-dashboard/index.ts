import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

async function requireAdmin(request: Request) {
  const token = request.headers.get("Authorization")?.replace("Bearer ", "");
  if (!token) throw new Error("Unauthorized");

  // Use the signed-in admin session instead of depending on a service-role
  // secret being present in the Edge Function environment. RLS policies grant
  // active admins access to the dashboard tables.
  const client = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_ANON_KEY")!,
    {
      global: { headers: { Authorization: `Bearer ${token}` } },
      auth: { autoRefreshToken: false, persistSession: false },
    },
  );
  const { data: userData, error: userError } = await client.auth.getUser(token);
  if (userError || !userData.user) throw new Error("Unauthorized");

  const { data: profile, error: profileError } = await client
    .from("profiles")
    .select("id,email,role,status,permissions")
    .eq("id", userData.user.id)
    .single();
  if (profileError) {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_profile_query_failed";
    throw error;
  }
  if (!profile) {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_profile_missing";
    throw error;
  }
  if (profile.role !== "admin") {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_role_missing";
    throw error;
  }
  if (profile.status !== "active") {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_status_inactive";
    throw error;
  }
  return { client, adminId: userData.user.id, permissions: profile.permissions ?? {} };
}

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  try {
    const { client, adminId, permissions } = await requireAdmin(request);
    const can = (permission: string) => permissions.manage_team === true || permissions[permission] === true;

    if (request.method === "GET") {
      if (!can("view_dashboard")) return json({ error: "Dashboard access is not enabled for this team member." }, 403);
      const requestedUserId = new URL(request.url).searchParams.get("userId");
      if (requestedUserId) {
        const [{ data: profile, error: profileError }, { data: subscriptions, error: subscriptionsError }, { data: ledger, error: ledgerError }, { data: usage, error: usageError }, { data: payments, error: paymentsError }, { data: referrals, error: referralsError }] = await Promise.all([
          client.from("profiles").select("id,email,email_verified_at,role,status,referral_code,created_at,updated_at").eq("id", requestedUserId).single(),
          client.from("subscriptions").select("provider,provider_reference,plan,status,current_period_end,created_at,updated_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }),
          client.from("credit_ledger").select("id,amount,reason,reference_id,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(100),
          client.from("usage_events").select("id,event_type,credits_used,metadata,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(100),
          client.from("payment_transactions").select("id,provider,provider_reference,plan_code,amount_kes,status,provider_message,created_at,updated_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }),
          client.from("referrals").select("id,referral_code,referrer_user_id,referred_user_id,referrer_credits,referred_credits,created_at").or(`referrer_user_id.eq.${requestedUserId},referred_user_id.eq.${requestedUserId}`).order("created_at", { ascending: false }),
        ]);
        const detailError = profileError || subscriptionsError || ledgerError || usageError || paymentsError || referralsError;
        if (detailError) throw detailError;
        return json({ profile, subscriptions: subscriptions ?? [], ledger: ledger ?? [], usage: usage ?? [], payments: payments ?? [], referrals: referrals ?? [] });
      }
      const { data: settings, error: settingsError } = await client.from("system_settings").select("key,value,updated_at").order("key");
      if (settingsError) throw settingsError;
      const { data: team, error: teamError } = await client.from("profiles").select("id,email,first_name,last_name,role,status,permissions,email_verified_at,created_at,updated_at").order("role", { ascending: true }).order("created_at", { ascending: true });
      if (teamError) throw teamError;
      const [{ count: totalUsers }, { count: verifiedUsers }, { count: activeSubscriptions }, { count: events }, { data: transactions }, { data: plans }, { data: auditLogs }] = await Promise.all([
        client.from("profiles").select("id", { count: "exact", head: true }),
        client.from("profiles").select("id", { count: "exact", head: true }).not("email_verified_at", "is", null),
        client.from("subscriptions").select("id", { count: "exact", head: true }).eq("status", "active"),
        client.from("usage_events").select("id", { count: "exact", head: true }),
        client.from("payment_transactions").select("id,provider_reference,user_id,plan_code,amount_kes,status,provider_message,created_at,updated_at").order("created_at", { ascending: false }).limit(100),
        client.from("plans").select("code,name,description,credits,duration_days,price_kes,active").order("price_kes", { ascending: true }),
        client.from("admin_audit_log").select("id,admin_user_id,target_user_id,action,details,created_at").order("created_at", { ascending: false }).limit(50),
      ]);

      const { data: profiles, error: usersError } = await client
        .from("profiles")
        .select("id,email,email_verified_at,role,status,created_at")
        .order("created_at", { ascending: false })
        .limit(200);
      if (usersError) throw usersError;

      const userIds = (profiles ?? []).map((profile) => profile.id);
      const [{ data: subscriptions }, { data: balances }] = await Promise.all([
        client.from("subscriptions").select("user_id,plan,status,current_period_end").in("user_id", userIds),
        client.from("user_credit_balances").select("user_id,credits").in("user_id", userIds),
      ]);
      const users = (profiles ?? []).map((profile) => ({
        ...profile,
        subscription: (subscriptions ?? []).find((item) => item.user_id === profile.id) ?? null,
        credits: (balances ?? []).find((item) => item.user_id === profile.id)?.credits ?? 0,
      }));

      const { data: recentUsage, error: usageError } = await client
        .from("usage_events")
        .select("id,user_id,event_type,credits_used,created_at,profiles(email)")
        .order("created_at", { ascending: false })
        .limit(20);
      if (usageError) throw usageError;

      const [{ data: presence, error: presenceError }, { data: activeCalls, error: activeCallsError }, { data: usageForRanking, error: rankingError }] = await Promise.all([
        client.from("user_presence").select("user_id,last_seen_at,app_version,platform,profiles(email)").gte("last_seen_at", new Date(Date.now() - 2 * 60 * 1000).toISOString()).order("last_seen_at", { ascending: false }),
        client.from("ai_call_activity").select("id,user_id,event_type,model,started_at,profiles(email)").eq("status", "active").gte("started_at", new Date(Date.now() - 10 * 60 * 1000).toISOString()).order("started_at", { ascending: false }),
        client.from("usage_events").select("user_id,event_type,credits_used,created_at").gte("created_at", new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString()).limit(5000),
      ]);
      if (presenceError || activeCallsError || rankingError) throw presenceError || activeCallsError || rankingError;

      const ranking = new Map<string, { events: number; credits: number; lastActivity: string | null }>();
      for (const event of usageForRanking ?? []) {
        const row = ranking.get(event.user_id) ?? { events: 0, credits: 0, lastActivity: null };
        row.events += 1;
        row.credits += Number(event.credits_used ?? 0);
        if (!row.lastActivity || event.created_at > row.lastActivity) row.lastActivity = event.created_at;
        ranking.set(event.user_id, row);
      }
      const emailById = new Map((profiles ?? []).map((profile) => [profile.id, profile.email]));
      const mostActiveUsers = [...ranking.entries()]
        .sort(([, a], [, b]) => b.events - a.events || b.credits - a.credits)
        .slice(0, 10)
        .map(([userId, row]) => ({ userId, email: emailById.get(userId) ?? userId, ...row }));

      return json({
        stats: {
          totalUsers: totalUsers ?? 0,
          verifiedUsers: verifiedUsers ?? 0,
          activeSubscriptions: activeSubscriptions ?? 0,
          usageEvents: events ?? 0,
          successfulPayments: (transactions ?? []).filter((item) => item.status === "success").length,
          pendingPayments: (transactions ?? []).filter((item) => item.status === "pending").length,
          failedPayments: (transactions ?? []).filter((item) => ["failed", "cancelled"].includes(item.status)).length,
          revenueKes: (transactions ?? []).filter((item) => item.status === "success").reduce((sum, item) => sum + Number(item.amount_kes ?? 0), 0),
          onlineUsers: presence?.length ?? 0,
          activeAiCalls: activeCalls?.length ?? 0,
          activeUsersToday: new Set((usageForRanking ?? []).filter((item) => item.created_at >= new Date(new Date().setHours(0, 0, 0, 0)).toISOString()).map((item) => item.user_id)).size,
        },
        users: users ?? [],
        recentUsage: recentUsage ?? [],
        transactions: transactions ?? [],
        plans: plans ?? [],
        settings: settings ?? [],
        team: can("manage_team") ? (team ?? []).filter((member) => member.role === "admin") : [],
        auditLogs: auditLogs ?? [],
        live: { onlineUsers: presence ?? [], activeAiCalls: activeCalls ?? [], mostActiveUsers },
      });
    }

    if (request.method === "POST") {
      const body = await request.json();
      const userId = String(body.userId ?? "");
      const action = String(body.action ?? "");
      if (action === "update_setting") {
        if (!can("manage_settings")) return json({ error: "You do not have permission to change settings." }, 403);
        const allowed = new Set(["free_trial_credits", "referral_referrer_credits", "referral_welcome_credits", "default_ai_credit_cost", "maintenance_mode", "maintenance_message"]);
        const key = String(body.key ?? "");
        if (!allowed.has(key)) return json({ error: "Unknown setting." }, 400);
        let value: number | boolean | string = body.value;
        if (key === "maintenance_mode") value = Boolean(body.value);
        else if (key === "maintenance_message") value = String(body.value ?? "").trim().slice(0, 240);
        else { value = Number(body.value); if (!Number.isInteger(value) || value < 0 || value > 100000) return json({ error: "Enter a valid non-negative number." }, 400); }
        const { error } = await client.from("system_settings").upsert({ key, value: { value }, updated_at: new Date().toISOString(), updated_by: adminId });
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action, details: { key, value } });
        return json({ ok: true });
      }
      if (action === "update_team_member") {
        if (!can("manage_team")) return json({ error: "You do not have permission to manage the team." }, 403);
        if (userId === adminId) return json({ error: "You cannot change your own team access." }, 400);
        const role = String(body.role ?? "user");
        const status = String(body.status ?? "active");
        const permissions = body.permissions && typeof body.permissions === "object" ? body.permissions : {};
        if (!["admin", "user"].includes(role) || !["active", "suspended"].includes(status)) return json({ error: "Invalid team role or status." }, 400);
        const allowedPermissions = ["view_dashboard", "manage_users", "manage_billing", "manage_packages", "manage_settings", "manage_team"];
        const cleanPermissions = Object.fromEntries(allowedPermissions.map((key) => [key, Boolean(permissions[key])]));
        if (role === "admin") cleanPermissions.view_dashboard = true;
        const { error } = await client.from("profiles").update({ role, status, permissions: cleanPermissions, updated_at: new Date().toISOString() }).eq("id", userId);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: userId, action, details: { role, status, permissions: cleanPermissions } });
        return json({ ok: true });
      }
      if (action === "add_team_member") {
        if (!can("manage_team")) return json({ error: "You do not have permission to manage the team." }, 403);
        const email = String(body.email ?? "").trim().toLowerCase();
        const role = String(body.role ?? "admin");
        const status = String(body.status ?? "active");
        const permissions = body.permissions && typeof body.permissions === "object" ? body.permissions : {};
        if (!email || !email.includes("@") || role !== "admin" || !["active", "suspended"].includes(status)) return json({ error: "Enter an existing user email and valid team access." }, 400);
        const allowedPermissions = ["view_dashboard", "manage_users", "manage_billing", "manage_packages", "manage_settings", "manage_team"];
        const cleanPermissions = Object.fromEntries(allowedPermissions.map((key) => [key, Boolean(permissions[key])]));
        cleanPermissions.view_dashboard = true;
        const { data: target, error: targetError } = await client.from("profiles").select("id,email").eq("email", email).maybeSingle();
        if (targetError) throw targetError;
        if (!target) return json({ error: "No Astra user exists with that email." }, 404);
        const { error } = await client.from("profiles").update({ role: "admin", status, permissions: cleanPermissions, updated_at: new Date().toISOString() }).eq("id", target.id);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: target.id, action, details: { email, role, status, permissions: cleanPermissions } });
        return json({ ok: true, userId: target.id });
      }
      if (action === "update_plan") {
        if (!can("manage_packages")) return json({ error: "You do not have permission to manage packages." }, 403);
        const code = String(body.code ?? "").trim();
        const name = String(body.name ?? "").trim();
        const description = String(body.description ?? "").trim();
        const credits = Number(body.credits);
        const durationDays = Number(body.durationDays);
        const priceKes = Number(body.priceKes);
        const active = Boolean(body.active);
        if (!code || !name || !Number.isInteger(credits) || credits < 0 || !Number.isInteger(durationDays) || durationDays < 1 || !Number.isInteger(priceKes) || priceKes < 0) {
          return json({ error: "Enter a valid package name, credits, duration, and price." }, 400);
        }
        const { error } = await client.from("plans").update({ name, description, credits, duration_days: durationDays, price_kes: priceKes, active, updated_at: new Date().toISOString() }).eq("code", code);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action, details: { code, name, credits, durationDays, priceKes, active } });
        return json({ ok: true });
      }
      const bulkUserIds = Array.isArray(body.userIds) ? [...new Set(body.userIds.map((value: unknown) => String(value)).filter(Boolean))] : [];
      if (bulkUserIds.length) {
        if (!can("manage_users")) return json({ error: "You do not have permission to manage users." }, 403);
        if (bulkUserIds.length > 200 || !["suspend", "activate", "grant_credits"].includes(action)) return json({ error: "Invalid bulk action or selection size." }, 400);
        if (action === "suspend" && bulkUserIds.includes(adminId)) return json({ error: "You cannot suspend your own admin account." }, 400);
        if (action === "grant_credits") {
          const amount = Number(body.amount);
          if (!Number.isInteger(amount) || amount <= 0 || amount > 100000) return json({ error: "Invalid credit amount" }, 400);
          const rows = bulkUserIds.map((userId: string) => ({ user_id: userId, amount, reason: "admin_bulk_grant", reference_id: adminId }));
          const { error } = await client.from("credit_ledger").insert(rows);
          if (error) throw error;
        } else {
          const { error } = await client.from("profiles").update({ status: action === "suspend" ? "suspended" : "active", updated_at: new Date().toISOString() }).in("id", bulkUserIds);
          if (error) throw error;
        }
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action: `bulk_${action}`, details: { userIds: bulkUserIds, amount: body.amount ?? null, count: bulkUserIds.length } });
        return json({ ok: true, count: bulkUserIds.length });
      }
      if (!userId || !["suspend", "activate", "grant_credits"].includes(action)) {
        return json({ error: "Invalid admin action" }, 400);
      }

      if (userId === adminId && action === "suspend") return json({ error: "You cannot suspend your own admin account." }, 400);

      if (action === "grant_credits") {
        if (!can("manage_billing")) return json({ error: "You do not have permission to grant credits." }, 403);
        const amount = Number(body.amount);
        if (!Number.isInteger(amount) || amount <= 0 || amount > 100000) {
          return json({ error: "Invalid credit amount" }, 400);
        }
        const { error } = await client.from("credit_ledger").insert({
          user_id: userId,
          amount,
          reason: "admin_grant",
          reference_id: adminId,
        });
        if (error) throw error;
      } else {
        if (!can("manage_users")) return json({ error: "You do not have permission to manage users." }, 403);
        const status = action === "suspend" ? "suspended" : "active";
        const { error } = await client.from("profiles").update({ status, updated_at: new Date().toISOString() }).eq("id", userId);
        if (error) throw error;
      }

      await client.from("admin_audit_log").insert({
        admin_user_id: adminId,
        target_user_id: userId,
        action,
        details: body,
      });
      return json({ ok: true });
    }

    return json({ error: "Method not allowed" }, 405);
  } catch (error) {
    const message = error instanceof Error ? error.message : "Request failed";
    const status = message === "Unauthorized" ? 401 : message === "Forbidden" ? 403 : 500;
    const code = error instanceof Error ? (error as Error & { code?: string }).code : undefined;
    return json({ error: status === 500 ? "Admin request failed" : message, code }, status);
  }
});
