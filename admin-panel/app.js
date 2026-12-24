// Set these public values before hosting the panel. Never put a service-role key here.
const ADMIN_PANEL_BUILD = "control-plane-3";
const SUPABASE_URL = "https://xsjdoveqifhnwgzjbumo.supabase.co";
const SUPABASE_PUBLISHABLE_KEY = "sb_publishable_gNdz8zwpxmkoDG1cT5kEcw_X7xt3Cc6";
const ADMIN_FUNCTION_URL = `${SUPABASE_URL}/functions/v1/admin-dashboard`;
const AUTH_URL = `${SUPABASE_URL}/auth/v1/token?grant_type=password`;
const SESSION_KEY = "astra_admin_session";
const readSession = () => { try { return JSON.parse(localStorage.getItem(SESSION_KEY) || "null"); } catch { return null; } };
const saveSession = (session) => localStorage.setItem(SESSION_KEY, JSON.stringify(session));
const clearSession = () => localStorage.removeItem(SESSION_KEY);
async function signIn(email, password) {
  const response = await fetch(AUTH_URL, { method: "POST", headers: { apikey: SUPABASE_PUBLISHABLE_KEY, "Content-Type": "application/json" }, body: JSON.stringify({ email, password }) });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) { const error = new Error(body.error_description || body.msg || body.message || "Authentication failed."); error.status = response.status; throw error; }
  saveSession(body);
  return body;
}
function signInWithTimeout(email, password) {
  return Promise.race([
    signIn(email, password),
    new Promise((_, reject) => setTimeout(() => reject(new Error("Authentication timed out. Check your connection and try again.")), 15000)),
  ]);
}

const $ = (id) => document.getElementById(id);
let users = [];
let transactions = [];
let lastAdminError = null;

function showDashboard(show) {
  $("login-view").hidden = show;
  $("dashboard-view").hidden = !show;
}

async function callAdmin(path = "", options = {}) {
  const session = readSession();
  if (!session) throw new Error("Your admin session has expired.");
  const response = await fetch(`${ADMIN_FUNCTION_URL}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      apikey: SUPABASE_PUBLISHABLE_KEY,
      Authorization: `Bearer ${session.access_token}`,
    },
  });
  const body = await response.json();
  if (!response.ok) {
    const error = new Error(body.error || "Admin request failed.");
    error.status = response.status;
    error.code = body.code;
    throw error;
  }
  return body;
}

function formatDate(value) { return value ? new Date(value).toLocaleString() : "—"; }
function verified(user) { return user.email_verified_at ? '<span class="pill good">Verified</span>' : '<span class="pill warn">Unverified</span>'; }
function escapeHtml(value) { return String(value ?? "").replace(/[&<>\'"]/g, (char) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "'": "&#39;", '"': "&quot;" }[char])); }

function renderPayments(transactions = []) {
  const query = $("payment-filter")?.value.toLowerCase() || "";
  const status = $("payment-status")?.value || "all";
  const filtered = transactions.filter((item) => {
    const matchesSearch = [item.user_id, item.provider_reference, item.plan_code].some((value) => String(value ?? "").toLowerCase().includes(query));
    return matchesSearch && (status === "all" || item.status === status);
  });
  $("payments-body").innerHTML = filtered.map((item) => `<tr><td>${escapeHtml(item.user_id)}</td><td>${escapeHtml(item.provider_reference)}</td><td>${escapeHtml(item.plan_code)}</td><td>KES ${item.amount_kes ?? 0}</td><td><span class="pill ${item.status === "success" ? "good" : item.status === "pending" ? "warn" : "bad"}">${escapeHtml(item.status)}</span></td><td>${escapeHtml(item.prompt_status || "—")}</td><td><span class="pill ${item.reconciliation_status === "matched" ? "good" : "warn"}">${escapeHtml(item.reconciliation_status || "unreviewed")}</span></td><td>${formatDate(item.created_at)}</td><td class="row-actions"><button class="payment-reconcile" data-payment='${escapeHtml(JSON.stringify(item))}'>Review</button>${item.status === "success" ? `<button class="payment-refund" data-payment-id="${escapeHtml(item.id)}" data-user-id="${escapeHtml(item.user_id)}">Request refund</button>` : ""}</td></tr>`).join("") || '<tr><td colspan="9" class="muted">No matching payments.</td></tr>';
}

function renderAudit(logs = []) {
  $("audit-body").innerHTML = logs.map((item) => `<tr><td>${escapeHtml(item.action)}</td><td>${escapeHtml(item.admin_user_id)}</td><td>${escapeHtml(item.target_user_id || "—")}</td><td>${formatDate(item.created_at)}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No admin actions recorded yet.</td></tr>';
}

function renderPlans(plans = []) {
  $("plans-body").innerHTML = plans.map((plan) => `<tr><td><strong>${escapeHtml(plan.name)}</strong><br><small class="muted">${escapeHtml(plan.code)}</small></td><td>${escapeHtml(plan.description)}</td><td>${plan.credits}</td><td>${plan.duration_days} days</td><td>KES ${Number(plan.price_kes ?? 0).toLocaleString()}</td><td><span class="pill ${plan.active ? "good" : "warn"}">${plan.active ? "Active" : "Hidden"}</span></td><td><button class="secondary plan-edit" data-plan='${escapeHtml(JSON.stringify(plan))}'>Edit</button></td></tr>`).join("") || '<tr><td colspan="7" class="muted">No packages configured.</td></tr>';
}

function renderPlanHistory(history = []) {
  $("plan-history-body").innerHTML = history.map((item) => "<tr><td>" + escapeHtml(item.plan_code) + "</td><td><code>" + escapeHtml(JSON.stringify(item.previous_values)) + "</code></td><td><code>" + escapeHtml(JSON.stringify(item.new_values)) + "</code></td><td>" + formatDate(item.created_at) + "</td></tr>").join("") || '<tr><td colspan="4" class="muted">No package changes recorded.</td></tr>';
}

function renderBars(items, formatter = (value) => value) {
  const max = Math.max(...items.map((item) => item.value), 1);
  return items.map((item) => `<div class="bar-row"><div class="bar-label"><span>${escapeHtml(item.label)}</span><strong>${formatter(item.value)}</strong></div><div class="bar-track"><i style="width:${Math.max((item.value / max) * 100, item.value ? 4 : 0)}%"></i></div></div>`).join("") || '<p class="muted">No data yet.</p>';
}

function renderAnalytics(data) {
  const paymentItems = ["success", "pending", "failed", "cancelled"].map((status) => ({ label: status, value: transactions.filter((item) => item.status === status).length })).filter((item) => item.value);
  const packageTotals = {};
  transactions.filter((item) => item.status === "success").forEach((item) => { packageTotals[item.plan_code] = (packageTotals[item.plan_code] || 0) + Number(item.amount_kes || 0); });
  const usageTotals = {};
  (data.recentUsage || []).forEach((item) => { usageTotals[item.event_type] = (usageTotals[item.event_type] || 0) + Number(item.credits_used || 0); });
  const verified = users.filter((user) => user.email_verified_at).length;
  const successfulPayments = transactions.filter((item) => item.status === "success").length;
  const paymentConversion = transactions.length ? Math.round((successfulPayments / transactions.length) * 100) : 0;
  const subscribed = users.filter((user) => user.subscription?.status === "active").length;
  const totalCredits = users.reduce((sum, user) => sum + Number(user.credits || 0), 0);
  const averageCredits = users.length ? Math.round(totalCredits / users.length) : 0;
  const aiCalls = data.live?.aiUsage || [];
  const modelTotals = {};
  aiCalls.forEach((item) => { const model = item.model || "Unknown"; modelTotals[model] = (modelTotals[model] || 0) + 1; });
  const paymentStats = data.stats || {};
  $("analytics-content").innerHTML = `<div class="analytics-summary"><article class="analytics-kpi"><span>Verification rate</span><strong>${users.length ? Math.round((verified / users.length) * 100) : 0}%</strong><small>${verified} of ${users.length} users</small></article><article class="analytics-kpi"><span>Subscription rate</span><strong>${users.length ? Math.round((subscribed / users.length) * 100) : 0}%</strong><small>${subscribed} active subscriptions</small></article><article class="analytics-kpi"><span>Payment conversion</span><strong>${paymentConversion}%</strong><small>${successfulPayments} successful payments</small></article><article class="analytics-kpi"><span>Average credits</span><strong>${averageCredits}</strong><small>${totalCredits.toLocaleString()} credits remaining</small></article><article class="analytics-kpi"><span>Revenue per payment</span><strong>KES ${successfulPayments ? Math.round((data.stats?.revenueKes || 0) / successfulPayments).toLocaleString() : 0}</strong><small>Successful payments only</small></article><article class="analytics-kpi"><span>AI calls · 30 days</span><strong>${data.stats?.aiCalls30d || 0}</strong><small>Cost: $${Number(data.stats?.aiCostUsd30d || 0).toFixed(2)}</small></article></div><div class="analytics-card"><h3>Payment funnel</h3><p class="muted">Prompt sent: ${paymentStats.paymentPromptSent ?? 0} · Successful: ${paymentStats.paymentPromptSuccess ?? 0} · Failed/expired: ${paymentStats.paymentPromptFailed ?? 0} · Pending: ${paymentStats.paymentPromptPending ?? 0}</p><strong>Average resolution: ${paymentStats.averagePaymentSeconds ?? 0} seconds</strong></div><div class="analytics-card"><h3>Revenue by package</h3>${renderBars(Object.entries(packageTotals).map(([label, value]) => ({ label, value })), (value) => `KES ${value.toLocaleString()}`)}</div><div class="analytics-card"><h3>Payment status</h3>${renderBars(paymentItems)}</div><div class="analytics-card"><h3>User verification</h3>${renderBars([{ label: "Verified", value: verified }, { label: "Unverified", value: Math.max(users.length - verified, 0) }])}</div><div class="analytics-card"><h3>Credits by study event</h3>${renderBars(Object.entries(usageTotals).map(([label, value]) => ({ label, value })))}</div><div class="analytics-card"><h3>AI calls by model</h3>${renderBars(Object.entries(modelTotals).map(([label, value]) => ({ label, value })))}</div>`;
}

function settingValue(settings, key, fallback) { return settings.find((item) => item.key === key)?.value?.value ?? fallback; }
function renderSettings(settings = []) { $("setting-free-trial").value = settingValue(settings, "free_trial_credits", 10); $("setting-referrer").value = settingValue(settings, "referral_referrer_credits", 50); $("setting-welcome").value = settingValue(settings, "referral_welcome_credits", 25); $("setting-ai-cost").value = settingValue(settings, "default_ai_credit_cost", 1); $("setting-custom-rate").value = settingValue(settings, "custom_credits_per_kes", 1.5); $("setting-cost-screen").value = settingValue(settings, "ai_cost_screen_question", 1); $("setting-cost-photo").value = settingValue(settings, "ai_cost_photo_question", 2); $("setting-cost-pdf").value = settingValue(settings, "ai_cost_pdf_question", 3); $("setting-cost-quiz").value = settingValue(settings, "ai_cost_quiz_answer", 3); $("setting-cost-tutor").value = settingValue(settings, "ai_cost_tutor_session", 5); $("setting-maintenance").checked = Boolean(settingValue(settings, "maintenance_mode", false)); $("setting-message").value = settingValue(settings, "maintenance_message", ""); updateRateCalculator(); }
function updateRateCalculator() { const count = (id) => Math.max(0, Number($(id)?.value || 0)); const cost = (id, fallback) => Math.max(1, Number($(id)?.value || fallback)); const credits = count("calc-screen") * cost("setting-cost-screen", 1) + count("calc-photo") * cost("setting-cost-photo", 2) + count("calc-pdf") * cost("setting-cost-pdf", 3) + count("calc-quiz") * cost("setting-cost-quiz", 3) + count("calc-tutor") * cost("setting-cost-tutor", 5); const rate = Math.max(0.01, Number($("setting-custom-rate")?.value || 1.5)); $("calc-total-credits").textContent = `${credits.toLocaleString()} credits`; $("calc-total-kes").textContent = `Estimated custom-rate cost: KES ${(credits / rate).toFixed(2)}`; $("calc-package-costs").textContent = `Package equivalent: Student KES ${(credits * 299 / 400).toFixed(2)} · Standard KES ${(credits * 999 / 1500).toFixed(2)} · Premium KES ${(credits * 1999 / 3500).toFixed(2)}`; }

function renderLiveMonitoring(live = {}) {
  const online = live.onlineUsers || [];
  const calls = live.activeAiCalls || [];
  const leaders = live.mostActiveUsers || [];
  $("online-body").innerHTML = online.map((item) => `<tr><td>${escapeHtml(item.profiles?.email || item.user_id)}</td><td>${escapeHtml(item.platform || "android")} ${item.app_version ? `<small class="muted">${escapeHtml(item.app_version)}</small>` : ""}</td><td>${formatDate(item.last_seen_at)}</td></tr>`).join("") || '<tr><td colspan="3" class="muted">No users online right now.</td></tr>';
  $("calls-body").innerHTML = calls.map((item) => `<tr><td>${escapeHtml(item.profiles?.email || item.user_id)}</td><td>${escapeHtml(item.event_type)}</td><td>${formatDate(item.started_at)}</td></tr>`).join("") || '<tr><td colspan="3" class="muted">No active AI calls.</td></tr>';
  $("leaders-body").innerHTML = leaders.map((item) => `<tr><td>${escapeHtml(item.email)}</td><td>${item.events}</td><td>${item.credits}</td><td>${formatDate(item.lastActivity)}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No usage ranking yet.</td></tr>';
  $("live-updated").textContent = `Updated ${new Date().toLocaleTimeString()}`;
}

function openPlanEditor(plan) {
  $("plan-code").value = plan.code; $("plan-name").value = plan.name; $("plan-description").value = plan.description || "";
  $("plan-credits").value = plan.credits; $("plan-duration").value = plan.duration_days; $("plan-price").value = plan.price_kes; $("plan-active").checked = Boolean(plan.active);
  $("plan-error").textContent = ""; $("plan-modal").hidden = false;
}

function renderUsers() {
  const filter = $("user-filter").value.toLowerCase();
  $("users-body").innerHTML = users.filter((user) => [user.email, user.first_name, user.last_name, user.phone, user.id].some((value) => String(value || "").toLowerCase().includes(filter))).map((user) => `
    <tr>
      <td><input class="user-checkbox" type="checkbox" data-user-checkbox="${user.id}" /></td><td><strong>${escapeHtml([user.first_name, user.last_name].filter(Boolean).join(" ") || user.email || "No email")}</strong><br><small class="muted">${escapeHtml(user.email || user.phone || user.id)}</small></td>
      <td>${verified(user)}</td>
      <td>${user.subscription?.plan || "free"}</td>
      <td>${user.credits ?? 0}</td>
      <td><span class="pill ${user.status === "active" ? "good" : "warn"}">${user.status}</span></td>
      <td class="row-actions"><button data-view-user="${user.id}">View</button><button data-action="${user.status === "active" ? "suspend" : "activate"}" data-user="${user.id}">${user.status === "active" ? "Suspend" : "Activate"}</button><button data-action="grant_credits" data-user="${user.id}">Add credits</button></td>
    </tr>`).join("") || '<tr><td colspan="8" class="muted">No users found.</td></tr>';
}

function renderTeam(team = []) {
  const keys = ["manage_users", "manage_billing", "manage_packages", "manage_settings", "manage_team"];
  $("team-body").innerHTML = team.map((member) => {
    const name = [member.first_name, member.last_name].filter(Boolean).join(" ") || member.email;
    const permissions = member.permissions || {};
    return `<tr><td><strong>${escapeHtml(name)}</strong><br><small class="muted">${escapeHtml(member.email || "")}</small></td><td><span class="pill ${member.status === "active" ? "good" : "warn"}">${escapeHtml(member.status)}</span></td><td>${verified(member)}</td><td>${keys.filter((key) => permissions[key]).map((key) => `<span class="pill">${escapeHtml(key.replaceAll("_", " "))}</span>`).join(" ") || '<span class="muted">View only</span>'}</td><td><button class="team-edit" data-team='${escapeHtml(JSON.stringify(member))}'>Manage access</button></td></tr>`;
  }).join("") || '<tr><td colspan="5" class="muted">No admin team members found.</td></tr>';
}

function selectedUserIds() { return [...document.querySelectorAll("[data-user-checkbox]:checked")].map((input) => input.dataset.userCheckbox); }
function updateBulkState() { const count = selectedUserIds().length; $("selection-count").textContent = `${count} selected`; $("apply-bulk").disabled = !count || !$("bulk-action").value; }

function detailRows(items, columns, empty = "No records yet.") {
  return items.length ? items.map((item) => `<tr>${columns.map((column) => `<td>${column(item)}</td>`).join("")}</tr>`).join("") : `<tr><td colspan="${columns.length}" class="muted">${empty}</td></tr>`;
}

async function openUserDrawer(userId) {
  $("user-drawer").hidden = false;
  $("drawer-content").innerHTML = '<p class="muted">Loading account details…</p>';
  $("drawer-error").textContent = "";
  try {
    const data = await callAdmin(`?userId=${encodeURIComponent(userId)}`);
    const profile = data.profile;
    $("drawer-title").textContent = profile.email || "User account";
    $("drawer-content").innerHTML = `
      <div class="detail-grid"><div><span>Verification</span><strong>${profile.email_verified_at ? "Verified" : "Unverified"}</strong></div><div><span>Status</span><strong>${escapeHtml(profile.status)}</strong></div><div><span>Role</span><strong>${escapeHtml(profile.role)}</strong></div><div><span>Referral code</span><strong>${escapeHtml(profile.referral_code || "—")}</strong></div><div><span>Created</span><strong>${formatDate(profile.created_at)}</strong></div><div><span>Updated</span><strong>${formatDate(profile.updated_at)}</strong></div></div>
      <h3>Subscriptions</h3><div class="table-wrap"><table><thead><tr><th>Plan</th><th>Status</th><th>Expires</th><th>Provider</th></tr></thead><tbody>${detailRows(data.subscriptions, [(item) => escapeHtml(item.plan), (item) => escapeHtml(item.status), (item) => formatDate(item.current_period_end), (item) => escapeHtml(item.provider)])}</tbody></table></div>
      <h3>Payments</h3><div class="table-wrap"><table><thead><tr><th>Package</th><th>Amount</th><th>Status</th><th>Date</th></tr></thead><tbody>${detailRows(data.payments, [(item) => escapeHtml(item.plan_code), (item) => `KES ${item.amount_kes ?? 0}`, (item) => escapeHtml(item.status), (item) => formatDate(item.created_at)])}</tbody></table></div>
      <h3>Credit ledger</h3><div class="table-wrap"><table><thead><tr><th>Change</th><th>Reason</th><th>Reference</th><th>Date</th></tr></thead><tbody>${detailRows(data.ledger, [(item) => `<span class="${item.amount < 0 ? "negative" : "positive"}">${item.amount > 0 ? "+" : ""}${item.amount}</span>`, (item) => escapeHtml(item.reason), (item) => escapeHtml(item.reference_id || "—"), (item) => formatDate(item.created_at)])}</tbody></table></div>
      <h3>Usage history</h3><div class="table-wrap"><table><thead><tr><th>Event</th><th>Credits</th><th>Date</th></tr></thead><tbody>${detailRows(data.usage, [(item) => escapeHtml(item.event_type), (item) => item.credits_used, (item) => formatDate(item.created_at)])}</tbody></table></div>`;
    $("drawer-content").insertAdjacentHTML("beforeend", `<h3>Account timeline</h3><div class="table-wrap"><table><thead><tr><th>Type</th><th>Event</th><th>Details</th><th>Time</th></tr></thead><tbody>${detailRows(data.timeline || [], [(item) => escapeHtml(item.type), (item) => escapeHtml(item.title), (item) => escapeHtml(item.detail || "—"), (item) => formatDate(item.created_at)], "No timeline events yet.")}</tbody></table></div>`);
    $("drawer-content").insertAdjacentHTML("afterbegin", `<div class="detail-grid"><div><span>Name</span><strong>${escapeHtml([profile.first_name, profile.last_name].filter(Boolean).join(" ") || "—")}</strong></div><div><span>Phone</span><strong>${escapeHtml(profile.phone || "—")}</strong></div><div><span>Last seen</span><strong>${data.presence ? formatDate(data.presence.last_seen_at) : "Not recorded"}</strong></div></div><div class="row-actions drawer-actions"><button data-drawer-action="reset_credits" data-user="${escapeHtml(profile.id)}">Reset credits</button><button data-drawer-action="revoke_access" data-user="${escapeHtml(profile.id)}">Revoke access</button></div><h3>AI calls</h3><div class="table-wrap"><table><thead><tr><th>Action</th><th>Model</th><th>Status</th><th>Cost</th></tr></thead><tbody>${detailRows(data.aiCalls || [], [(item) => escapeHtml(item.event_type), (item) => escapeHtml(item.model || "—"), (item) => escapeHtml(item.status), (item) => `$${Number(item.cost_usd || 0).toFixed(4)}`])}</tbody></table></div>`);
    $("drawer-content").insertAdjacentHTML("afterbegin", "<div class=\"detail-grid\"><div><span>Name</span><strong>" + escapeHtml([profile.first_name, profile.last_name].filter(Boolean).join(" ") || "—") + "</strong></div><div><span>Phone</span><strong>" + escapeHtml(profile.phone || "—") + "</strong></div><div><span>Last seen</span><strong>" + (data.presence ? formatDate(data.presence.last_seen_at) : "Not recorded") + "</strong></div></div><div class=\"row-actions drawer-actions\"><button data-drawer-action=\"reset_credits\" data-user=\"" + escapeHtml(profile.id) + "\">Reset credits</button><button data-drawer-action=\"revoke_access\" data-user=\"" + escapeHtml(profile.id) + "\">Revoke access</button></div><h3>AI calls</h3><div class=\"table-wrap\"><table><thead><tr><th>Action</th><th>Model</th><th>Status</th><th>Cost</th></tr></thead><tbody>" + detailRows(data.aiCalls || [], [(item) => escapeHtml(item.event_type), (item) => escapeHtml(item.model || "—"), (item) => escapeHtml(item.status), (item) => "$" + Number(item.cost_usd || 0).toFixed(4)]) + "</tbody></table></div>");
    const drawerActions = $("drawer-content").querySelectorAll(".drawer-actions");
    if (drawerActions.length > 1) {
      for (let index = 0; index < 4; index += 1) $("drawer-content").firstElementChild?.remove();
    }
    const tags = Array.isArray(profile.support_tags) ? profile.support_tags.join(", ") : "";
    $("drawer-content").insertAdjacentHTML("beforeend", `<h3>Support controls</h3><div class="detail-grid support-form"><label>First name<input id="support-first-name" value="${escapeHtml(profile.first_name || "")}"></label><label>Last name<input id="support-last-name" value="${escapeHtml(profile.last_name || "")}"></label><label>Phone<input id="support-phone" value="${escapeHtml(profile.phone || "")}"></label><label>Tags<input id="support-tags" value="${escapeHtml(tags)}" placeholder="VIP, student, payment_issue"></label></div><div class="row-actions"><button data-drawer-action="edit_profile" data-user="${escapeHtml(profile.id)}">Save profile</button><button data-drawer-action="set_support_tags" data-user="${escapeHtml(profile.id)}">Save tags</button><button data-drawer-action="verify_email" data-user="${escapeHtml(profile.id)}">Verify email</button><button data-drawer-action="resend_verification" data-user="${escapeHtml(profile.id)}">Resend verification</button><button data-drawer-action="force_password_reset" data-user="${escapeHtml(profile.id)}">Force password reset</button><button data-drawer-action="terminate_sessions" data-user="${escapeHtml(profile.id)}">Terminate sessions</button></div><div class="row-actions"><button data-drawer-action="add_support_note" data-user="${escapeHtml(profile.id)}">Add internal note</button><button data-drawer-action="set_ai_disabled" data-user="${escapeHtml(profile.id)}">Toggle AI access</button><button data-drawer-action="grant_support_credit" data-user="${escapeHtml(profile.id)}">Grant expiring credit</button><button data-drawer-action="request_merge" data-user="${escapeHtml(profile.id)}">Request merge</button><button data-drawer-action="request_impersonation" data-user="${escapeHtml(profile.id)}">Request support access</button><button data-drawer-action="anonymize_user" data-user="${escapeHtml(profile.id)}">Anonymize account</button><button data-export-user="${escapeHtml(profile.id)}">Export user data</button></div><p class="muted">AI disabled until: ${profile.ai_disabled_until ? formatDate(profile.ai_disabled_until) : "not disabled"}</p><h4>Active devices and sessions</h4><div class="table-wrap"><table><thead><tr><th>Device</th><th>Last seen</th><th>Status</th><th></th></tr></thead><tbody>${(data.sessions || []).map((session) => `<tr><td>${escapeHtml(session.platform)} · ${escapeHtml(session.app_version || "unknown")}</td><td>${formatDate(session.last_seen_at)}</td><td>${session.revoked_at ? "Revoked" : "Active"}</td><td>${session.revoked_at ? "" : `<button data-drawer-action="revoke_session" data-user="${escapeHtml(profile.id)}" data-session-id="${escapeHtml(session.id)}">Revoke</button>`}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No device sessions recorded yet.</td></tr>'}</tbody></table></div><h4>Internal notes</h4><div class="support-notes">${(data.notes || []).map((note) => `<p><strong>${formatDate(note.created_at)}</strong> ${escapeHtml(note.body)}</p>`).join("") || '<p class="muted">No internal notes.</p>'}</div><h4>Support requests</h4><div class="support-notes">${(data.supportRequests || []).map((item) => `<p><strong>${escapeHtml(item.request_type)}</strong> · ${escapeHtml(item.status)} · ${escapeHtml(item.reason)}</p>`).join("") || '<p class="muted">No pending support requests.</p>'}</div>`);
  } catch (error) { $("drawer-error").textContent = error.message || "Unable to load account details."; }
}

async function loadDashboard() {
  $("dashboard-error").textContent = "";
  lastAdminError = null;
  try {
    const data = await callAdmin();
    users = data.users || [];
    transactions = data.transactions || [];
    $("total-users").textContent = data.stats.totalUsers;
    $("verified-users").textContent = data.stats.verifiedUsers;
    $("active-subscriptions").textContent = data.stats.activeSubscriptions;
    $("usage-events").textContent = data.stats.usageEvents;
    $("successful-payments").textContent = data.stats.successfulPayments ?? 0;
    $("pending-payments").textContent = data.stats.pendingPayments ?? 0;
    $("failed-payments").textContent = data.stats.failedPayments ?? 0;
    $("revenue-kes").textContent = Number(data.stats.revenueKes ?? 0).toLocaleString();
    $("online-users").textContent = data.stats.onlineUsers ?? 0;
    $("active-ai-calls").textContent = data.stats.activeAiCalls ?? 0;
    $("active-users-today").textContent = data.stats.activeUsersToday ?? 0;
    $("payments-review").textContent = data.stats.paymentsNeedingReview ?? 0;
    $("ai-calls-30d").textContent = data.stats.aiCalls30d ?? 0;
    $("ai-cost-30d").textContent = `$${Number(data.stats.aiCostUsd30d ?? 0).toFixed(2)}`;
    renderUsers();
    $("usage-body").innerHTML = (data.recentUsage || []).map((event) => `<tr><td>${event.profiles?.email || event.user_id}</td><td>${event.event_type}</td><td>${event.credits_used}</td><td>${formatDate(event.created_at)}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No usage recorded yet.</td></tr>';
    $("app-events-body").innerHTML = (data.recentAppEvents || []).map((event) => `<tr><td>${escapeHtml(event.profiles?.email || event.user_id)}</td><td>${escapeHtml(event.event_name)}</td><td>${escapeHtml(event.category)}</td><td><span class="pill ${event.status === "success" ? "good" : event.status === "failed" ? "bad" : "warn"}">${escapeHtml(event.status)}</span></td><td>${event.duration_ms ? `${Number(event.duration_ms).toLocaleString()} ms` : "—"}</td><td>${escapeHtml(event.app_version || "—")}</td><td>${formatDate(event.created_at)}</td></tr>`).join("") || '<tr><td colspan="7" class="muted">No product events recorded yet. Apply migration 019 and update the app.</td></tr>';
    renderPayments(transactions);
    renderPlans(data.plans || []);
    renderPlanHistory(data.planHistory || []);
    renderAudit(data.auditLogs || []);
    renderAnalytics(data);
    renderSettings(data.settings || []);
    renderLiveMonitoring(data.live || {});
    renderTeam(data.team || []);
    applyAdminPermissions(data.admin || {});
    return true;
  } catch (error) {
    lastAdminError = error;
    $("dashboard-error").textContent = error.status === 403
      ? "Your account signed in, but it is not linked to an active Astra admin profile. Ask the owner to run the admin SQL check."
      : error.status === 401
        ? "Your admin session was rejected. Sign out, refresh, and sign in again."
        : error.message || `The admin dashboard could not load (${ADMIN_PANEL_BUILD}).`;
    return false;
  }
}

$("login-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const button = $("sign-in-button");
  $("login-error").textContent = "";
  $("login-status").textContent = "Signing in...";
  button.disabled = true;
  try {
    const session = await signInWithTimeout($("email").value.trim(), $("password").value);
    $("admin-email").textContent = session.user?.email || $("email").value.trim();
    $("sidebar-admin-email").textContent = $("admin-email").textContent;
    showDashboard(true);
    const loaded = await loadDashboard();
    if (!loaded) {
      clearSession();
      showDashboard(false);
      if (lastAdminError?.status === 500) {
        const code = lastAdminError?.code ? ` (${lastAdminError.code})` : "";
        throw new Error(`Your password was accepted, but the dashboard data request failed${code}. Refresh and check the Supabase function logs.`);
      }
      if (lastAdminError?.status === 401) {
        throw new Error("Your password was accepted, but the admin session was rejected. Refresh and try again.");
      }
      const reason = lastAdminError?.code === "admin_profile_missing"
        ? "the matching profile row is missing"
        : lastAdminError?.code === "admin_profile_query_failed"
          ? "the admin service cannot read the profiles table"
        : lastAdminError?.code === "admin_role_missing"
          ? "the profile role is not admin"
        : lastAdminError?.code === "admin_status_inactive"
            ? "the profile status is not active"
            : lastAdminError?.code === "mfa_required"
              ? "multi-factor authentication is required for this staff account"
            : "the admin profile check failed";
      throw new Error(`Your password was accepted, but ${reason}.`);
    }
    $("login-status").textContent = "";
  } catch (error) {
    showDashboard(false);
    const message = String(error.message || "").toLowerCase();
    $("login-error").textContent = message.includes("confirm")
      ? "Confirm your email before signing in, then try again."
      : error.status === 400 || message.includes("invalid")
        ? "Invalid email or password."
        : error.message || "Unable to sign in. Try again.";
    $("login-status").textContent = "";
  } finally {
    button.disabled = false;
  }
});

$("refresh").addEventListener("click", loadDashboard);
$("user-filter").addEventListener("input", renderUsers);
$("users-body").addEventListener("change", updateBulkState);
$("select-all-users").addEventListener("change", (event) => { document.querySelectorAll("[data-user-checkbox]").forEach((input) => { input.checked = event.target.checked; }); updateBulkState(); });
$("bulk-action").addEventListener("change", (event) => { $("bulk-amount").hidden = event.target.value !== "grant_credits"; updateBulkState(); });
$("apply-bulk").addEventListener("click", async () => {
  const userIds = selectedUserIds(); const action = $("bulk-action").value; const amount = Number($("bulk-amount").value);
  if (!userIds.length || !action || (action === "grant_credits" && (!Number.isInteger(amount) || amount <= 0))) return;
  if (!window.confirm(`Apply ${action.replace("_", " ")} to ${userIds.length} user(s)?`)) return;
  const reason = window.prompt("Reason for this bulk action:"); if (!reason?.trim()) return;
  try { await callAdmin("", { method: "POST", body: JSON.stringify({ userIds, action, amount, reason: reason.trim() }) }); await loadDashboard(); $("select-all-users").checked = false; updateBulkState(); }
  catch (error) { $("dashboard-error").textContent = error.message; }
});
$("export-users").addEventListener("click", () => {
  const headers = ["id", "email", "email_verified_at", "role", "status", "credits", "plan"];
  const csv = [headers.join(","), ...users.map((user) => headers.map((key) => `"${String(key === "plan" ? user.subscription?.plan ?? "free" : user[key] ?? "").replaceAll('"', '""')}"`).join(","))].join("\n");
  const link = document.createElement("a"); link.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" })); link.download = `astra-users-${new Date().toISOString().slice(0, 10)}.csv`; link.click(); URL.revokeObjectURL(link.href);
});
$("payment-filter").addEventListener("input", () => renderPayments(transactions));
$("payment-status").addEventListener("change", () => renderPayments(transactions));
$("export-payments").addEventListener("click", () => {
  const headers = ["user_id", "provider_reference", "plan_code", "amount_kes", "status", "created_at"];
  const csv = [headers.join(","), ...transactions.map((item) => headers.map((key) => `"${String(item[key] ?? "").replaceAll('"', '""')}"`).join(","))].join("\n");
  const link = document.createElement("a"); link.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" })); link.download = `astra-payments-${new Date().toISOString().slice(0, 10)}.csv`; link.click(); URL.revokeObjectURL(link.href);
});
document.querySelector(".nav")?.addEventListener("click", (event) => {
  const button = event.target.closest("button[data-scroll-target]");
  if (!button) return;
  event.preventDefault();
  showScreen(button.dataset.scrollTarget);
  document.querySelectorAll(".nav-item").forEach((item) => item.classList.remove("active"));
  button.classList.add("active");
  const label = button.querySelector(".nav-label")?.textContent || button.querySelector("span")?.textContent || button.textContent.trim();
  $("current-section").textContent = label.toUpperCase();
  $("page-title").textContent = label === "Overview" ? "Operations dashboard" : `${label} management`;
});
function showScreen(targetId) {
  ["overview-section", "monitoring-section", "analytics-section", "users-section", "team-section", "payments-section", "usage-section", "plans-section", "audit-section", "settings-section"].forEach((id) => {
    const screen = document.getElementById(id);
    if (!screen) return;
    const active = id === targetId;
    screen.classList.toggle("is-active", active);
    screen.hidden = !active;
  });
}
function applyAdminPermissions(admin = {}) {
  const role = admin.role || "analyst";
  const permissions = admin.permissions || {};
  const full = role === "owner" || role === "admin";
  const allowed = (permission) => full || permissions[permission] === true;
  const targets = { "users-section": "manage_users", "payments-section": "manage_billing", "plans-section": "manage_packages", "settings-section": "manage_settings", "team-section": "manage_team" };
  document.querySelectorAll("[data-scroll-target]").forEach((button) => {
    const target = button.dataset.scrollTarget;
    button.hidden = Boolean(targets[target]) && !allowed(targets[target]);
  });
}
showScreen("overview-section");
$("sidebar-admin-email").textContent = $("admin-email").textContent;
const sidebar = document.querySelector(".sidebar");
const sidebarToggle = $("sidebar-toggle");
if (sidebarToggle && sidebar) {
  const collapsed = localStorage.getItem("astra_admin_sidebar_collapsed") === "1";
  sidebar.classList.toggle("collapsed", collapsed);
  sidebar.parentElement.classList.toggle("sidebar-collapsed", collapsed);
  sidebarToggle.setAttribute("aria-expanded", String(!collapsed));
  sidebarToggle.textContent = collapsed ? "›" : "‹";
  sidebarToggle.addEventListener("click", () => {
    const next = !sidebar.classList.contains("collapsed");
    sidebar.classList.toggle("collapsed", next);
    sidebar.parentElement.classList.toggle("sidebar-collapsed", next);
    localStorage.setItem("astra_admin_sidebar_collapsed", next ? "1" : "0");
    sidebarToggle.setAttribute("aria-expanded", String(!next));
    sidebarToggle.textContent = next ? "›" : "‹";
  });
}
$("users-body").addEventListener("click", (event) => { const button = event.target.closest("button[data-view-user]"); if (button) openUserDrawer(button.dataset.viewUser); });
document.querySelectorAll("[data-close-drawer]").forEach((element) => element.addEventListener("click", () => { $("user-drawer").hidden = true; }));
$("sidebar-logout").addEventListener("click", () => { clearSession(); showDashboard(false); });
$("settings-form").addEventListener("submit", async (event) => {
  event.preventDefault(); $("settings-status").textContent = "Saving…";
  const values = { free_trial_credits: Number($("setting-free-trial").value), referral_referrer_credits: Number($("setting-referrer").value), referral_welcome_credits: Number($("setting-welcome").value), default_ai_credit_cost: Number($("setting-ai-cost").value), custom_credits_per_kes: Number($("setting-custom-rate").value), ai_cost_screen_question: Number($("setting-cost-screen").value), ai_cost_photo_question: Number($("setting-cost-photo").value), ai_cost_pdf_question: Number($("setting-cost-pdf").value), ai_cost_quiz_answer: Number($("setting-cost-quiz").value), ai_cost_tutor_session: Number($("setting-cost-tutor").value), maintenance_mode: $("setting-maintenance").checked, maintenance_message: $("setting-message").value.trim() };
  try { for (const [key, value] of Object.entries(values)) await callAdmin("", { method: "POST", body: JSON.stringify({ action: "update_setting", key, value }) }); $("settings-status").textContent = "Saved"; await loadDashboard(); } catch (error) { $("settings-status").textContent = error.message || "Unable to save settings."; }
});
["calc-screen", "calc-photo", "calc-pdf", "calc-quiz", "calc-tutor", "setting-cost-screen", "setting-cost-photo", "setting-cost-pdf", "setting-cost-quiz", "setting-cost-tutor", "setting-custom-rate"].forEach((id) => $(id)?.addEventListener("input", updateRateCalculator));
updateRateCalculator();
$("users-body").addEventListener("click", async (event) => {
  const button = event.target.closest("button[data-action]"); if (!button) return;
  let amount;
  const reason = window.prompt("Reason for this account action:"); if (!reason?.trim()) return;
  if (button.dataset.action === "grant_credits") { amount = Number(window.prompt("Credits to add:")); if (!Number.isInteger(amount) || amount <= 0) return; }
  if (button.dataset.action === "set_role" && !window.confirm(`Change this user's role to ${button.dataset.role}?`)) return;
  try { await callAdmin("", { method: "POST", body: JSON.stringify({ userId: button.dataset.user, action: button.dataset.action, amount, role: button.dataset.role, reason: reason.trim() }) }); await loadDashboard(); }
  catch (error) { $("dashboard-error").textContent = error.message; }
});
$("drawer-content").addEventListener("click", async (event) => {
  const button = event.target.closest("[data-drawer-action]"); if (!button) return;
  const action = button.dataset.drawerAction;
  let reason = window.prompt("Reason for " + action.replaceAll("_", " ") + ":"); if (!reason?.trim()) return;
  if (!window.confirm("Confirm " + button.dataset.drawerAction.replaceAll("_", " ") + "?")) return;
  const payload = { userId: button.dataset.user, action, reason: reason.trim() };
  if (action === "revoke_session") payload.sessionId = button.dataset.sessionId;
  if (action === "edit_profile") Object.assign(payload, { firstName: $("support-first-name")?.value, lastName: $("support-last-name")?.value, phone: $("support-phone")?.value });
  if (action === "set_support_tags") payload.tags = $("support-tags")?.value.split(",").map((tag) => tag.trim()).filter(Boolean);
  if (action === "add_support_note") { payload.note = window.prompt("Internal note:"); if (!payload.note?.trim()) return; }
  if (action === "set_ai_disabled") { payload.disabled = window.confirm("Disable AI for this user? Cancel will re-enable it."); payload.until = payload.disabled ? new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString() : null; }
  if (action === "grant_support_credit") { payload.amount = Number(window.prompt("Temporary credits to grant:", "25")); payload.expiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString(); }
  if (action === "request_merge") { payload.targetUserId = window.prompt("Target user ID for merge request:"); if (!payload.targetUserId) return; }
  if (action === "anonymize_user" && !window.confirm("This masks personal data and suspends the account. Continue?")) return;
  try { await callAdmin("", { method: "POST", body: JSON.stringify(payload) }); await loadDashboard(); await openUserDrawer(button.dataset.user); }
  catch (error) { $("drawer-error").textContent = error.message || "Unable to complete account action."; }
});
$("drawer-content").addEventListener("click", (event) => {
  const button = event.target.closest("[data-export-user]"); if (!button) return;
  callAdmin(`?userId=${encodeURIComponent(button.dataset.exportUser)}`).then((data) => { const link = document.createElement("a"); link.href = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: "application/json" })); link.download = `astra-user-${button.dataset.exportUser}.json`; link.click(); URL.revokeObjectURL(link.href); }).catch((error) => { $("drawer-error").textContent = error.message || "Unable to export user data."; });
});
$("payments-body").addEventListener("click", async (event) => {
  const review = event.target.closest(".payment-reconcile");
  const refund = event.target.closest(".payment-refund");
  if (refund) {
    const reason = window.prompt("Reason for refund review:"); if (!reason?.trim()) return;
    if (!window.confirm("Send this payment for refund review?")) return;
    try { await callAdmin("", { method: "POST", body: JSON.stringify({ action: "request_refund", paymentId: refund.dataset.paymentId, reason: reason.trim() }) }); await loadDashboard(); }
    catch (error) { $("dashboard-error").textContent = error.message || "Unable to request refund."; }
    return;
  }
  if (review) {
    const payment = JSON.parse(review.dataset.payment);
    const reconciliationStatus = window.prompt("Reconciliation status: matched, needs_review, refund_requested, or refunded", payment.reconciliation_status || "matched");
    if (!["matched", "needs_review", "refund_requested", "refunded"].includes(reconciliationStatus)) return;
    const reason = window.prompt("Reconciliation note:"); if (!reason?.trim()) return;
    try { await callAdmin("", { method: "POST", body: JSON.stringify({ action: "reconcile_payment", paymentId: payment.id, reconciliationStatus, reason: reason.trim() }) }); await loadDashboard(); }
    catch (error) { $("dashboard-error").textContent = error.message || "Unable to reconcile payment."; }
  }
});
$("plans-body").addEventListener("click", (event) => { const button = event.target.closest(".plan-edit"); if (button) openPlanEditor(JSON.parse(button.dataset.plan)); });
function openTeamEditor(member) {
  $("team-user-id").value = member.id; $("team-email").value = member.email || ""; $("team-email-field").hidden = true; $("team-member-label").textContent = member.email || member.id; $("team-role").value = member.role || "admin"; $("team-status").value = member.status || "active";
  const permissions = member.permissions || {};
  $("perm-users").checked = Boolean(permissions.manage_users); $("perm-billing").checked = Boolean(permissions.manage_billing); $("perm-packages").checked = Boolean(permissions.manage_packages); $("perm-settings").checked = Boolean(permissions.manage_settings); $("perm-team").checked = Boolean(permissions.manage_team); $("team-mfa").checked = Boolean(member.mfa_required); $("team-reason").value = "";
  $("team-error").textContent = ""; $("team-modal").hidden = false;
}
$("team-body").addEventListener("click", (event) => { const button = event.target.closest(".team-edit"); if (button) openTeamEditor(JSON.parse(button.dataset.team)); });
$("add-team-member").addEventListener("click", () => { $("team-user-id").value = ""; $("team-email").value = ""; $("team-email-field").hidden = false; $("team-member-label").textContent = "Select an existing Astra user by email."; $("team-role").value = "support"; $("team-status").value = "active"; $("team-mfa").checked = false; $("team-reason").value = ""; ["users", "billing", "packages", "settings", "team"].forEach((key) => { $("perm-" + key).checked = false; }); $("team-error").textContent = ""; $("team-modal").hidden = false; });
document.querySelectorAll("[data-close-team]").forEach((element) => element.addEventListener("click", () => { $("team-modal").hidden = true; }));
$("team-form").addEventListener("submit", async (event) => {
  event.preventDefault(); $("team-error").textContent = "Saving…";
  const permissions = { view_dashboard: true, manage_users: $("perm-users").checked, manage_billing: $("perm-billing").checked, manage_packages: $("perm-packages").checked, manage_settings: $("perm-settings").checked, manage_team: $("perm-team").checked };
  const isNew = !$("team-user-id").value; const payload = { action: isNew ? "add_team_member" : "update_team_member", userId: $("team-user-id").value, email: $("team-email").value.trim(), role: $("team-role").value, status: $("team-status").value, permissions, mfaRequired: $("team-mfa").checked, reason: $("team-reason").value.trim() };
  if (!payload.reason) { $("team-error").textContent = "A reason is required for staff access changes."; return; }
  try { await callAdmin("", { method: "POST", body: JSON.stringify(payload) }); $("team-modal").hidden = true; await loadDashboard(); } catch (error) { $("team-error").textContent = error.message || "Unable to update team access."; }
});
document.querySelectorAll("[data-close-plan]").forEach((element) => element.addEventListener("click", () => { $("plan-modal").hidden = true; }));
$("plan-form").addEventListener("submit", async (event) => {
  event.preventDefault(); $("plan-error").textContent = "Saving…";
  try {
    await callAdmin("", { method: "POST", body: JSON.stringify({ action: "update_plan", code: $("plan-code").value, name: $("plan-name").value.trim(), description: $("plan-description").value.trim(), credits: Number($("plan-credits").value), durationDays: Number($("plan-duration").value), priceKes: Number($("plan-price").value), active: $("plan-active").checked }) });
    $("plan-modal").hidden = true; await loadDashboard();
  } catch (error) { $("plan-error").textContent = error.message || "Unable to save package."; }
});

const existingSession = readSession();
if (existingSession?.access_token) { $("admin-email").textContent = existingSession.user?.email || ""; $("sidebar-admin-email").textContent = $("admin-email").textContent; showDashboard(true); loadDashboard(); }
setInterval(() => { if (!$("dashboard-view").hidden) loadDashboard(); }, 30000);
