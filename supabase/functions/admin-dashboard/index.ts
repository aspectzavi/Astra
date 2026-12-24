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

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? Deno.env.get("SUPABASE_SECRET_KEY");
  const publicKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  const dataKey = serviceKey ?? publicKey;
  if (!url || !dataKey) {
    const error = new Error("Admin service is not configured.");
    (error as Error & { code?: string }).code = "admin_missing_supabase_key";
    throw error;
  }

  // Authenticate the bearer token server-side. The service client is kept
  // inside the Edge Function and avoids relying on a separately configured
  // anon/publishable secret or a profile RLS policy for admin bootstrap.
  const client = createClient(url, dataKey, {
    // When the service key is unavailable, use the signed-in admin token so
    // the normal Supabase RLS policies can authorize the dashboard reads.
    global: serviceKey ? undefined : { headers: { Authorization: `Bearer ${token}` } },
    auth: { autoRefreshToken: false, persistSession: false },
  });
  const authClient = createClient(url, dataKey, {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { autoRefreshToken: false, persistSession: false },
  });
  const { data: userData, error: userError } = await authClient.auth.getUser(token);
  if (userError || !userData.user) throw new Error("Unauthorized");

  const { data: profile, error: profileError } = await client
    .from("profiles")
    .select("id,email,role,status,permissions,mfa_required")
    .eq("id", userData.user.id)
    .maybeSingle();
  if (profileError) {
    console.error("admin profile query failed", {
      code: profileError.code,
      message: profileError.message,
      details: profileError.details,
      hint: profileError.hint,
      userId: userData.user.id,
    });
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_profile_query_failed";
    throw error;
  }
  if (!profile) {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_profile_missing";
    throw error;
  }
  const staffRoles = new Set(["admin", "owner", "billing", "support", "analyst"]);
  if (!staffRoles.has(profile.role)) {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_role_missing";
    throw error;
  }
  if (profile.status !== "active") {
    const error = new Error("Forbidden");
    (error as Error & { code?: string }).code = "admin_status_inactive";
    throw error;
  }
  return {
    client,
    authClient,
    adminId: userData.user.id,
    role: profile.role,
    mfaRequired: Boolean(profile.mfa_required),
    permissions: profile.permissions ?? {},
  };
}

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  let failureStage = "bootstrap";
  try {
    const { client, authClient, adminId, role, mfaRequired, permissions } = await requireAdmin(request);
    const can = (permission: string) =>
      role === "owner" || role === "admin" || permissions[permission] === true;
    const isOwner = role === "owner";

    if (mfaRequired) {
      const { data: assurance } = await authClient.auth.mfa.getAuthenticatorAssuranceLevel();
      if (assurance?.currentLevel !== "aal2") {
        return json({ error: "Multi-factor authentication is required for this admin account.", code: "mfa_required" }, 403);
      }
    }

    if (request.method === "GET") {
      if (!can("view_dashboard")) return json({ error: "Dashboard access is not enabled for this team member." }, 403);
      const requestedUserId = new URL(request.url).searchParams.get("userId");
      if (requestedUserId) {
        const [{ data: profile, error: profileError }, { data: subscriptions, error: subscriptionsError }, { data: ledger, error: ledgerError }, { data: usage, error: usageError }, { data: payments, error: paymentsError }, { data: referrals, error: referralsError }, { data: appEvents, error: appEventsError }] = await Promise.all([
          client.from("profiles").select("id,email,first_name,last_name,phone,email_verified_at,role,status,referral_code,support_tags,ai_disabled_until,anonymized_at,created_at,updated_at").eq("id", requestedUserId).single(),
          client.from("subscriptions").select("provider,provider_reference,plan,status,current_period_end,created_at,updated_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }),
          client.from("credit_ledger").select("id,amount,reason,reference_id,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(100),
          client.from("usage_events").select("id,event_type,credits_used,metadata,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(100),
          client.from("payment_transactions").select("id,provider,provider_reference,plan_code,amount_kes,status,provider_message,reconciliation_status,customer_email,customer_name,customer_phone,gateway_code,prompt_status,initiated_at,prompt_sent_at,resolved_at,credits_granted,access_granted_at,access_revoked_at,created_at,updated_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }),
          client.from("referrals").select("id,referral_code,referrer_user_id,referred_user_id,referrer_credits,referred_credits,created_at").or(`referrer_user_id.eq.${requestedUserId},referred_user_id.eq.${requestedUserId}`).order("created_at", { ascending: false }),
          client.from("app_events").select("id,event_name,category,status,duration_ms,error_code,app_version,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(200),
        ]);
        const detailError = profileError || subscriptionsError || ledgerError || usageError || paymentsError || referralsError || appEventsError;
        if (detailError) throw detailError;
        const [{ data: presence }, { data: calls }, { data: notes }, { data: supportRequests }, { data: sessions }] = await Promise.all([
          client.from("user_presence").select("last_seen_at,app_version,platform,updated_at").eq("user_id", requestedUserId).maybeSingle(),
          client.from("ai_call_activity").select("id,event_type,model,status,started_at,completed_at,cost_usd").eq("user_id", requestedUserId).order("started_at", { ascending: false }).limit(100),
          client.from("support_notes").select("id,author_id,body,created_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(100),
          client.from("support_requests").select("id,request_type,target_user_id,reason,status,requested_by,approved_by,created_at,resolved_at").eq("user_id", requestedUserId).order("created_at", { ascending: false }).limit(50),
          client.from("user_sessions").select("id,session_key,platform,app_version,last_seen_at,created_at,revoked_at").eq("user_id", requestedUserId).order("last_seen_at", { ascending: false }).limit(20),
        ]);
        const timeline = [
          ...(appEvents ?? []).map((item) => ({ type: "Product", title: item.event_name, detail: [item.status, item.category, item.duration_ms ? `${item.duration_ms} ms` : null].filter(Boolean).join(" · "), created_at: item.created_at })),
          ...(payments ?? []).map((item) => ({ type: "Payment", title: `${item.plan_code} · KES ${item.amount_kes ?? 0}`, detail: item.status, created_at: item.created_at })),
          ...(ledger ?? []).map((item) => ({ type: "Credits", title: `${item.amount > 0 ? "+" : ""}${item.amount} credits`, detail: item.reason, created_at: item.created_at })),
          ...(usage ?? []).map((item) => ({ type: "AI usage", title: item.event_type, detail: `${item.credits_used} credits`, created_at: item.created_at })),
          ...(calls ?? []).map((item) => ({ type: "AI call", title: item.event_type, detail: `${item.status} · ${item.model || "unknown model"}`, created_at: item.started_at })),
          ...(referrals ?? []).map((item) => ({ type: "Referral", title: item.referral_code, detail: `${item.referrer_credits ?? 0}/${item.referred_credits ?? 0} credits`, created_at: item.created_at })),
          ...(notes ?? []).map((item) => ({ type: "Support", title: "Internal note", detail: item.body, created_at: item.created_at })),
          ...(supportRequests ?? []).map((item) => ({ type: "Support", title: `${item.request_type} request`, detail: `${item.status} · ${item.reason}`, created_at: item.created_at })),
        ].sort((a, b) => String(b.created_at).localeCompare(String(a.created_at))).slice(0, 250);
        return json({ profile, subscriptions: subscriptions ?? [], ledger: ledger ?? [], usage: usage ?? [], payments: payments ?? [], referrals: referrals ?? [], appEvents: appEvents ?? [], timeline, presence: presence ?? null, aiCalls: calls ?? [], notes: notes ?? [], supportRequests: supportRequests ?? [], sessions: sessions ?? [] });
      }
      failureStage = "system_settings";
      const { data: settings, error: settingsError } = await client.from("system_settings").select("key,value,updated_at").order("key");
      if (settingsError) throw settingsError;
      failureStage = "admin_team";
      const { data: team, error: teamError } = await client.from("profiles").select("id,email,first_name,last_name,role,status,permissions,mfa_required,email_verified_at,created_at,updated_at").in("role", ["admin", "owner", "billing", "support", "analyst"]).order("role", { ascending: true }).order("created_at", { ascending: true });
      if (teamError) throw teamError;
      failureStage = "plan_history";
      const { data: planHistory, error: planHistoryError } = await client.from("plan_change_history").select("id,plan_code,changed_by,previous_values,new_values,created_at").order("created_at", { ascending: false }).limit(50);
      if (planHistoryError) throw planHistoryError;
      failureStage = "dashboard_summary";
      const [{ count: totalUsers }, { count: verifiedUsers }, { count: activeSubscriptions }, { count: events }, { data: transactions }, { data: plans }, { data: auditLogs }] = await Promise.all([
        client.from("profiles").select("id", { count: "exact", head: true }),
        client.from("profiles").select("id", { count: "exact", head: true }).not("email_verified_at", "is", null),
        client.from("subscriptions").select("id", { count: "exact", head: true }).eq("status", "active"),
        client.from("usage_events").select("id", { count: "exact", head: true }),
        client.from("payment_transactions").select("id,provider_reference,user_id,plan_code,amount_kes,status,provider_message,reconciliation_status,reconciliation_note,refund_requested_at,refunded_at,customer_name,customer_phone,gateway_code,prompt_status,initiated_at,prompt_sent_at,resolved_at,credits_granted,access_granted_at,access_revoked_at,created_at,updated_at").order("created_at", { ascending: false }).limit(1000),
        client.from("plans").select("code,name,description,credits,duration_days,price_kes,active").order("price_kes", { ascending: true }),
        client.from("admin_audit_log").select("id,admin_user_id,target_user_id,action,details,created_at").order("created_at", { ascending: false }).limit(100),
      ]);

      failureStage = "user_profiles";
      const { data: profiles, error: usersError } = await client
        .from("profiles")
        .select("id,email,first_name,last_name,phone,email_verified_at,role,status,created_at")
        .order("created_at", { ascending: false })
        .limit(200);
      if (usersError) throw usersError;

      const userIds = (profiles ?? []).map((profile) => profile.id);
      failureStage = "credit_ledger";
      const [{ data: subscriptions }, { data: creditLedger, error: creditLedgerError }] = await Promise.all([
        client.from("subscriptions").select("user_id,plan,status,current_period_end").in("user_id", userIds),
        // Read the ledger directly. This avoids making the whole dashboard
        // depend on a security-invoker view whose RLS/permissions can differ
        // between projects and cause a misleading 500 during admin login.
        // Keep the initial dashboard compatible with projects that have not
        // yet applied the optional expiring-credit migration.
        client.from("credit_ledger").select("user_id,amount").in("user_id", userIds),
      ]);
      if (creditLedgerError) throw creditLedgerError;
      const now = Date.now();
      const creditsByUser = new Map<string, number>();
      for (const row of creditLedger ?? []) {
        creditsByUser.set(row.user_id, (creditsByUser.get(row.user_id) ?? 0) + Number(row.amount ?? 0));
      }
      const users = (profiles ?? []).map((profile) => ({
        ...profile,
        subscription: (subscriptions ?? []).find((item) => item.user_id === profile.id) ?? null,
        credits: Math.max(creditsByUser.get(profile.id) ?? 0, 0),
      }));
      const emailById = new Map((profiles ?? []).map((profile) => [profile.id, profile.email]));

      failureStage = "recent_usage";
      const { data: recentUsage, error: usageError } = await client
        .from("usage_events")
        .select("id,user_id,event_type,credits_used,created_at")
        .order("created_at", { ascending: false })
        .limit(20);
      if (usageError) throw usageError;

      failureStage = "app_events";
      const { data: recentAppEvents, error: appEventsError } = await client
        .from("app_events")
        .select("id,user_id,event_name,category,status,app_version,platform,duration_ms,error_code,metadata,created_at")
        .order("created_at", { ascending: false })
        .limit(100);
      if (appEventsError) throw appEventsError;

      failureStage = "live_monitoring";
      const [{ data: presence, error: presenceError }, { data: activeCalls, error: activeCallsError }, { data: usageForRanking, error: rankingError }] = await Promise.all([
        client.from("user_presence").select("user_id,last_seen_at,app_version,platform").gte("last_seen_at", new Date(Date.now() - 2 * 60 * 1000).toISOString()).order("last_seen_at", { ascending: false }),
        client.from("ai_call_activity").select("id,user_id,event_type,model,started_at").eq("status", "active").gte("started_at", new Date(Date.now() - 10 * 60 * 1000).toISOString()).order("started_at", { ascending: false }),
        client.from("usage_events").select("user_id,event_type,credits_used,created_at").gte("created_at", new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString()).limit(5000),
      ]);
      if (presenceError || activeCallsError || rankingError) throw presenceError || activeCallsError || rankingError;

      failureStage = "ai_usage";
      const { data: aiUsage, error: aiUsageError } = await client
        .from("ai_call_activity")
        .select("user_id,event_type,model,status,cost_usd,started_at,completed_at")
        .gte("started_at", new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString())
        .order("started_at", { ascending: false })
        .limit(5000);
      if (aiUsageError) throw aiUsageError;

      const ranking = new Map<string, { events: number; credits: number; lastActivity: string | null }>();
      for (const event of usageForRanking ?? []) {
        const row = ranking.get(event.user_id) ?? { events: 0, credits: 0, lastActivity: null };
        row.events += 1;
        row.credits += Number(event.credits_used ?? 0);
        if (!row.lastActivity || event.created_at > row.lastActivity) row.lastActivity = event.created_at;
        ranking.set(event.user_id, row);
      }
      const mostActiveUsers = [...ranking.entries()]
        .sort(([, a], [, b]) => b.events - a.events || b.credits - a.credits)
        .slice(0, 10)
        .map(([userId, row]) => ({ userId, email: emailById.get(userId) ?? userId, ...row }));

      const eventTotals = new Map<string, { count: number; failed: number; durationMs: number }>();
      for (const item of recentAppEvents ?? []) {
        const row = eventTotals.get(item.event_name) ?? { count: 0, failed: 0, durationMs: 0 };
        row.count += 1;
        if (item.status === "failed") row.failed += 1;
        row.durationMs += Number(item.duration_ms ?? 0);
        eventTotals.set(item.event_name, row);
      }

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
          paymentsNeedingReview: (transactions ?? []).filter((item) => ["unreviewed", "needs_review", "refund_requested"].includes(item.reconciliation_status ?? "unreviewed")).length,
          paymentPromptSent: (transactions ?? []).filter((item) => item.prompt_status === "sent").length,
          paymentPromptSuccess: (transactions ?? []).filter((item) => item.prompt_status === "success" || item.status === "success").length,
          paymentPromptFailed: (transactions ?? []).filter((item) => ["failed", "cancelled", "rejected"].includes(item.prompt_status ?? "") || ["failed", "cancelled"].includes(item.status)).length,
          paymentPromptPending: (transactions ?? []).filter((item) => item.status === "pending").length,
          averagePaymentSeconds: (() => {
            const resolved = (transactions ?? []).filter((item) => item.initiated_at && item.resolved_at);
            return resolved.length ? Math.round(resolved.reduce((sum, item) => sum + (new Date(item.resolved_at).getTime() - new Date(item.initiated_at).getTime()) / 1000, 0) / resolved.length) : 0;
          })(),
          creditsGranted: (transactions ?? []).filter((item) => item.status === "success").reduce((sum, item) => sum + Number(item.credits_granted ?? 0), 0),
          aiCalls30d: aiUsage?.length ?? 0,
          aiCostUsd30d: (aiUsage ?? []).reduce((sum, item) => sum + Number(item.cost_usd ?? 0), 0),
          onlineUsers: presence?.length ?? 0,
          activeAiCalls: activeCalls?.length ?? 0,
          activeUsersToday: new Set((usageForRanking ?? []).filter((item) => item.created_at >= new Date(new Date().setHours(0, 0, 0, 0)).toISOString()).map((item) => item.user_id)).size,
          trackedEvents100: recentAppEvents?.length ?? 0,
        },
        users: users ?? [],
        recentUsage: (recentUsage ?? []).map((item) => ({ ...item, profiles: { email: emailById.get(item.user_id) ?? null } })),
        recentAppEvents: (recentAppEvents ?? []).map((item) => ({ ...item, profiles: { email: emailById.get(item.user_id) ?? null } })),
        eventTotals: [...eventTotals.entries()].map(([eventName, values]) => ({ eventName, ...values })),
        transactions: transactions ?? [],
        plans: plans ?? [],
        planHistory: planHistory ?? [],
        settings: settings ?? [],
        team: can("manage_team") ? (team ?? []) : [],
        auditLogs: auditLogs ?? [],
        live: {
          onlineUsers: (presence ?? []).map((item) => ({ ...item, profiles: { email: emailById.get(item.user_id) ?? null } })),
          activeAiCalls: (activeCalls ?? []).map((item) => ({ ...item, profiles: { email: emailById.get(item.user_id) ?? null } })),
          mostActiveUsers,
          aiUsage: (aiUsage ?? []).map((item) => ({ ...item, profiles: { email: emailById.get(item.user_id) ?? null } })),
        },
        admin: { role, mfaRequired, permissions },
      });
    }

    if (request.method === "POST") {
      const body = await request.json();
      const userId = String(body.userId ?? "");
      const action = String(body.action ?? "");
      const targetUserId = userId;
      const supportReason = String(body.reason ?? "").trim().slice(0, 1000);
      const auditSupport = async (details: Record<string, unknown> = {}) => {
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: targetUserId || null, action, details: { ...details, reason: supportReason } });
      };
      if (["verify_email", "resend_verification", "force_password_reset", "terminate_sessions", "revoke_session", "edit_profile", "set_support_tags", "add_support_note", "set_ai_disabled", "grant_support_credit", "anonymize_user", "request_merge", "request_impersonation"].includes(action)) {
        if (!can("manage_users")) return json({ error: "You do not have permission to use support controls." }, 403);
        if (!targetUserId || !supportReason) return json({ error: "Select a user and enter a reason." }, 400);
        const { data: target, error: targetError } = await client.from("profiles").select("id,email,first_name,last_name,phone").eq("id", targetUserId).maybeSingle();
        if (targetError) throw targetError;
        if (!target) return json({ error: "User not found." }, 404);
        if (action === "verify_email") {
          const { error } = await client.auth.admin.updateUserById(targetUserId, { email_confirm: true });
          if (error) throw error;
          const { error: profileError } = await client.from("profiles").update({ email_verified_at: new Date().toISOString(), updated_at: new Date().toISOString() }).eq("id", targetUserId);
          if (profileError) throw profileError;
          await auditSupport({ email: target.email });
        } else if (action === "resend_verification") {
          const { error } = await client.auth.resend({ type: "signup", email: target.email });
          if (error) throw error;
          await auditSupport({ email: target.email });
        } else if (action === "force_password_reset") {
          const { error } = await client.auth.resetPasswordForEmail(target.email, { redirectTo: body.redirectTo ? String(body.redirectTo) : undefined });
          if (error) throw error;
          await auditSupport({ email: target.email });
        } else if (action === "terminate_sessions") {
          const { error } = await client.auth.admin.signOut(targetUserId, "global");
          if (error) throw error;
          await auditSupport({ scope: "global" });
        } else if (action === "revoke_session") {
          const sessionId = String(body.sessionId ?? "");
          if (!sessionId) return json({ error: "Select a device session." }, 400);
          const { error } = await client.from("user_sessions").update({ revoked_at: new Date().toISOString() }).eq("id", sessionId).eq("user_id", targetUserId);
          if (error) throw error;
          await auditSupport({ sessionId, revoked: true });
        } else if (action === "edit_profile") {
          const values = { first_name: String(body.firstName ?? "").trim().slice(0, 80) || null, last_name: String(body.lastName ?? "").trim().slice(0, 80) || null, phone: String(body.phone ?? "").trim().slice(0, 30) || null };
          const { error } = await client.from("profiles").update({ ...values, updated_at: new Date().toISOString() }).eq("id", targetUserId);
          if (error) throw error;
          await auditSupport(values);
        } else if (action === "set_support_tags") {
          const tags = [...new Set((Array.isArray(body.tags) ? body.tags : []).map((tag: unknown) => String(tag).trim().toLowerCase()).filter(Boolean))].slice(0, 20);
          const { error } = await client.from("profiles").update({ support_tags: tags, updated_at: new Date().toISOString() }).eq("id", targetUserId);
          if (error) throw error;
          await auditSupport({ tags });
        } else if (action === "add_support_note") {
          const note = String(body.note ?? "").trim().slice(0, 4000);
          if (!note) return json({ error: "Enter a support note." }, 400);
          const { error } = await client.from("support_notes").insert({ user_id: targetUserId, author_id: adminId, body: note });
          if (error) throw error;
          await auditSupport({ noteLength: note.length });
        } else if (action === "set_ai_disabled") {
          const until = body.disabled ? new Date(String(body.until)).toISOString() : null;
          if (body.disabled && (!until || new Date(until).getTime() <= Date.now())) return json({ error: "Choose a future AI suspension time." }, 400);
          const { error } = await client.from("profiles").update({ ai_disabled_until: until, updated_at: new Date().toISOString() }).eq("id", targetUserId);
          if (error) throw error;
          await auditSupport({ disabled: Boolean(body.disabled), until });
        } else if (action === "grant_support_credit") {
          const amount = Number(body.amount);
          const expiresAt = new Date(String(body.expiresAt));
          if (!Number.isInteger(amount) || amount < 1 || amount > 100000 || Number.isNaN(expiresAt.getTime()) || expiresAt.getTime() <= Date.now()) return json({ error: "Enter a valid credit amount and future expiry." }, 400);
          const { error } = await client.from("credit_ledger").insert({ user_id: targetUserId, amount, expires_at: expiresAt.toISOString(), reason: "admin_support_grant: " + supportReason, reference_id: adminId });
          if (error) throw error;
          await auditSupport({ amount, expiresAt: expiresAt.toISOString() });
        } else if (action === "anonymize_user") {
          if (!isOwner) return json({ error: "Only the owner can anonymize an account." }, 403);
          if (targetUserId === adminId) return json({ error: "You cannot anonymize your own account." }, 400);
          const maskedEmail = `deleted+${targetUserId}@invalid.astra.local`;
          const { error } = await client.from("profiles").update({ email: maskedEmail, first_name: null, last_name: null, phone: null, status: "suspended", support_tags: [], anonymized_at: new Date().toISOString(), updated_at: new Date().toISOString() }).eq("id", targetUserId);
          if (error) throw error;
          await client.auth.admin.updateUserById(targetUserId, { email: maskedEmail, ban_duration: "876000h" });
          await auditSupport({ anonymized: true });
        } else {
          const type = action === "request_merge" ? "merge" : "impersonation";
          const target = body.targetUserId ? String(body.targetUserId) : null;
          if (type === "merge" && (!target || target === targetUserId)) return json({ error: "Choose a different target account for a merge request." }, 400);
          const { error } = await client.from("support_requests").insert({ user_id: targetUserId, requested_by: adminId, request_type: type, target_user_id: target, reason: supportReason });
          if (error) throw error;
          await auditSupport({ requestType: type, targetUserId: target });
        }
        return json({ ok: true });
      }
      if (action === "update_setting") {
        if (!can("manage_settings")) return json({ error: "You do not have permission to change settings." }, 403);
        const allowed = new Set(["free_trial_credits", "referral_referrer_credits", "referral_welcome_credits", "default_ai_credit_cost", "custom_credits_per_kes", "ai_cost_screen_question", "ai_cost_photo_question", "ai_cost_pdf_question", "ai_cost_quiz_answer", "ai_cost_tutor_session", "maintenance_mode", "maintenance_message"]);
        const key = String(body.key ?? "");
        if (!allowed.has(key)) return json({ error: "Unknown setting." }, 400);
        let value: number | boolean | string = body.value;
        if (key === "maintenance_mode") value = Boolean(body.value);
        else if (key === "maintenance_message") value = String(body.value ?? "").trim().slice(0, 240);
        else { value = Number(body.value); const validRate = key === "custom_credits_per_kes" ? Number.isFinite(value) && value >= 0.01 && value <= 100 : Number.isInteger(value) && value >= 0 && value <= 100000; if (!validRate) return json({ error: "Enter a valid non-negative number." }, 400); }
        const { error } = await client.from("system_settings").upsert({ key, value: { value }, updated_at: new Date().toISOString(), updated_by: adminId });
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action, details: { key, value } });
        return json({ ok: true });
      }
      if (action === "update_team_member") {
        if (!can("manage_team")) return json({ error: "You do not have permission to manage the team." }, 403);
        if (userId === adminId) return json({ error: "You cannot change your own team access." }, 400);
        const role = String(body.role ?? "support");
        const status = String(body.status ?? "active");
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        const permissions = body.permissions && typeof body.permissions === "object" ? body.permissions : {};
        if (!["admin", "owner", "billing", "support", "analyst"].includes(role) || !["active", "suspended"].includes(status)) return json({ error: "Invalid team role or status." }, 400);
        if (role === "owner" && !isOwner) return json({ error: "Only an owner can assign the owner role." }, 403);
        if (role === "admin" && !isOwner && !can("manage_team")) return json({ error: "Only an owner can assign the legacy administrator role." }, 403);
        if (!reason) return json({ error: "Enter a reason for this sensitive access change." }, 400);
        const { data: previous, error: previousError } = await client.from("profiles").select("role,status").eq("id", userId).single();
        if (previousError) throw previousError;
        if (previous.role === "owner" && role !== "owner") {
          const { count } = await client.from("profiles").select("id", { count: "exact", head: true }).eq("role", "owner").eq("status", "active");
          if ((count ?? 0) <= 1) return json({ error: "The last active owner cannot be demoted." }, 400);
        }
        const allowedPermissions = ["view_dashboard", "manage_users", "manage_billing", "manage_packages", "manage_settings", "manage_team"];
        const cleanPermissions = Object.fromEntries(allowedPermissions.map((key) => [key, Boolean(permissions[key])]));
        if (["admin", "owner"].includes(role)) Object.assign(cleanPermissions, { view_dashboard: true, manage_users: true, manage_billing: true, manage_packages: true, manage_settings: true, manage_team: true });
        const { error } = await client.from("profiles").update({ role, status, permissions: cleanPermissions, mfa_required: Boolean(body.mfaRequired), updated_at: new Date().toISOString() }).eq("id", userId);
        if (error) throw error;
        await client.from("admin_role_history").insert({ target_user_id: userId, changed_by: adminId, previous_role: previous.role, new_role: role, previous_status: previous.status, new_status: status });
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: userId, action, details: { role, status, permissions: cleanPermissions, reason } });
        return json({ ok: true });
      }
      if (action === "add_team_member") {
        if (!can("manage_team")) return json({ error: "You do not have permission to manage the team." }, 403);
        const email = String(body.email ?? "").trim().toLowerCase();
        const role = String(body.role ?? "support");
        const status = String(body.status ?? "active");
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        const permissions = body.permissions && typeof body.permissions === "object" ? body.permissions : {};
        if (!email || !email.includes("@") || !["admin", "owner", "billing", "support", "analyst"].includes(role) || !["active", "suspended"].includes(status)) return json({ error: "Enter an existing user email and valid team access." }, 400);
        if (role === "owner" && !isOwner) return json({ error: "Only an owner can assign the owner role." }, 403);
        if (!reason) return json({ error: "Enter a reason for this sensitive access change." }, 400);
        const allowedPermissions = ["view_dashboard", "manage_users", "manage_billing", "manage_packages", "manage_settings", "manage_team"];
        const cleanPermissions = Object.fromEntries(allowedPermissions.map((key) => [key, Boolean(permissions[key])]));
        if (["admin", "owner"].includes(role)) Object.assign(cleanPermissions, { view_dashboard: true, manage_users: true, manage_billing: true, manage_packages: true, manage_settings: true, manage_team: true });
        const { data: target, error: targetError } = await client.from("profiles").select("id,email").eq("email", email).maybeSingle();
        if (targetError) throw targetError;
        if (!target) return json({ error: "No Astra user exists with that email." }, 404);
        const { error } = await client.from("profiles").update({ role, status, permissions: cleanPermissions, mfa_required: Boolean(body.mfaRequired), updated_at: new Date().toISOString() }).eq("id", target.id);
        if (error) throw error;
        await client.from("admin_role_history").insert({ target_user_id: target.id, changed_by: adminId, previous_role: "user", new_role: role, previous_status: "active", new_status: status });
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: target.id, action, details: { email, role, status, permissions: cleanPermissions, reason } });
        return json({ ok: true, userId: target.id });
      }
      if (action === "set_mfa_required") {
        if (!isOwner) return json({ error: "Only an owner can change MFA enforcement." }, 403);
        if (userId === adminId) return json({ error: "Use a second owner account before changing your own MFA requirement." }, 400);
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!reason) return json({ error: "Enter a reason for this MFA policy change." }, 400);
        const required = Boolean(body.required);
        const { error } = await client.from("profiles").update({ mfa_required: required, updated_at: new Date().toISOString() }).eq("id", userId);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: userId, action, details: { required, reason } });
        return json({ ok: true });
      }
      if (action === "reset_credits") {
        if (!can("manage_billing")) return json({ error: "You do not have permission to reset credits." }, 403);
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!userId || !reason) return json({ error: "Select a user and enter a reason for the credit reset." }, 400);
        const { data: balance, error: balanceError } = await client.from("user_credit_balances").select("credits").eq("user_id", userId).maybeSingle();
        if (balanceError) throw balanceError;
        const currentCredits = Number(balance?.credits ?? 0);
        if (currentCredits > 0) {
          const { error } = await client.from("credit_ledger").insert({ user_id: userId, amount: -currentCredits, reason: "admin_credit_reset", reference_id: adminId });
          if (error) throw error;
        }
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: userId, action, details: { previousCredits: currentCredits, reason } });
        return json({ ok: true, previousCredits: currentCredits });
      }
      if (action === "revoke_access") {
        if (!can("manage_users")) return json({ error: "You do not have permission to revoke access." }, 403);
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!userId || !reason) return json({ error: "Select a user and enter a reason for revoking access." }, 400);
        const { error } = await client.from("subscriptions").update({ status: "cancelled", updated_at: new Date().toISOString() }).eq("user_id", userId).eq("status", "active");
        if (error) throw error;
        const { error: profileError } = await client.from("profiles").update({ status: "suspended", updated_at: new Date().toISOString() }).eq("id", userId);
        if (profileError) throw profileError;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: userId, action, details: { reason } });
        return json({ ok: true });
      }
      if (action === "request_refund") {
        if (!can("manage_billing")) return json({ error: "You do not have permission to manage refunds." }, 403);
        const paymentId = String(body.paymentId ?? "");
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!paymentId || !reason) return json({ error: "Select a payment and enter a refund reason." }, 400);
        const { data: payment, error: paymentError } = await client.from("payment_transactions").select("id,user_id,status").eq("id", paymentId).single();
        if (paymentError) throw paymentError;
        if (payment.status !== "success") return json({ error: "Only successful payments can be sent for refund review." }, 400);
        const { error } = await client.from("payment_transactions").update({ refund_requested_at: new Date().toISOString(), refund_reason: reason, reconciliation_status: "refund_requested", reconciled_by: adminId, reconciled_at: new Date().toISOString(), reconciliation_note: reason, updated_at: new Date().toISOString() }).eq("id", paymentId);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: payment.user_id, action, details: { paymentId, reason } });
        return json({ ok: true });
      }
      if (action === "reconcile_payment") {
        if (!can("manage_billing")) return json({ error: "You do not have permission to reconcile payments." }, 403);
        const paymentId = String(body.paymentId ?? "");
        const reconciliationStatus = String(body.reconciliationStatus ?? "");
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!paymentId || !["matched", "needs_review", "refund_requested", "refunded"].includes(reconciliationStatus) || !reason) return json({ error: "Choose a reconciliation state and enter a note." }, 400);
        const { data: payment, error: paymentError } = await client.from("payment_transactions").select("user_id").eq("id", paymentId).single();
        if (paymentError) throw paymentError;
        const values = { reconciliation_status: reconciliationStatus, reconciled_by: adminId, reconciled_at: new Date().toISOString(), reconciliation_note: reason, ...(reconciliationStatus === "refunded" ? { refunded_at: new Date().toISOString() } : {}), updated_at: new Date().toISOString() };
        const { error } = await client.from("payment_transactions").update(values).eq("id", paymentId);
        if (error) throw error;
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, target_user_id: payment.user_id, action, details: { paymentId, reconciliationStatus, reason } });
        return json({ ok: true });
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
        const { data: previousPlan, error: previousPlanError } = await client.from("plans").select("name,description,credits,duration_days,price_kes,active").eq("code", code).single();
        if (previousPlanError) throw previousPlanError;
        const newValues = { name, description, credits, duration_days: durationDays, price_kes: priceKes, active };
        const { error } = await client.from("plans").update({ ...newValues, updated_at: new Date().toISOString() }).eq("code", code);
        if (error) throw error;
        await client.from("plan_change_history").insert({ plan_code: code, changed_by: adminId, previous_values: previousPlan, new_values: newValues });
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action, details: { code, ...newValues } });
        return json({ ok: true });
      }
      const bulkUserIds = Array.isArray(body.userIds) ? [...new Set(body.userIds.map((value: unknown) => String(value)).filter(Boolean))] : [];
      if (bulkUserIds.length) {
        if (!can("manage_users")) return json({ error: "You do not have permission to manage users." }, 403);
        const reason = String(body.reason ?? "").trim().slice(0, 240);
        if (!reason) return json({ error: "Enter a reason for the bulk action." }, 400);
        if (bulkUserIds.length > 200 || !["suspend", "activate", "grant_credits"].includes(action)) return json({ error: "Invalid bulk action or selection size." }, 400);
        if (action === "suspend" && bulkUserIds.includes(adminId)) return json({ error: "You cannot suspend your own admin account." }, 400);
        if (action === "grant_credits") {
          const amount = Number(body.amount);
          if (!Number.isInteger(amount) || amount <= 0 || amount > 100000) return json({ error: "Invalid credit amount" }, 400);
          const rows = bulkUserIds.map((userId: string) => ({ user_id: userId, amount, reason: "admin_bulk_grant: " + reason, reference_id: adminId }));
          const { error } = await client.from("credit_ledger").insert(rows);
          if (error) throw error;
        } else {
          const { error } = await client.from("profiles").update({ status: action === "suspend" ? "suspended" : "active", updated_at: new Date().toISOString() }).in("id", bulkUserIds);
          if (error) throw error;
        }
        await client.from("admin_audit_log").insert({ admin_user_id: adminId, action: `bulk_${action}`, details: { userIds: bulkUserIds, amount: body.amount ?? null, count: bulkUserIds.length, reason } });
        return json({ ok: true, count: bulkUserIds.length });
      }
      if (!userId || !["suspend", "activate", "grant_credits"].includes(action)) {
        return json({ error: "Invalid admin action" }, 400);
      }
      const reason = String(body.reason ?? "").trim().slice(0, 240);
      if (!reason) return json({ error: "Enter a reason for this account action." }, 400);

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
          reason: "admin_grant: " + reason,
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
    console.error("admin-dashboard request failed", { message, method: request.method, path: new URL(request.url).pathname });
    const status = message === "Unauthorized" ? 401 : message === "Forbidden" ? 403 : 500;
    const errorRecord = error && typeof error === "object" ? error as { code?: string; message?: string; details?: string; hint?: string } : undefined;
    const code = error instanceof Error ? (error as Error & { code?: string }).code : errorRecord?.code;
    console.error("admin-dashboard failure detail", { stage: failureStage, code, message: errorRecord?.message, details: errorRecord?.details, hint: errorRecord?.hint });
    const safeCode = code ? `db_${code}_${failureStage}` : (status === 500 ? `admin_${failureStage}` : undefined);
    return json({ error: status === 500 ? "Admin request failed" : message, code: safeCode }, status);
  }
});
