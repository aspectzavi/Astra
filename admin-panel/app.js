// Set these public values before hosting the panel. Never put a service-role key here.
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
  $("payments-body").innerHTML = transactions.map((item) => `<tr><td>${escapeHtml(item.user_id)}</td><td>${escapeHtml(item.provider_reference)}</td><td>${escapeHtml(item.plan_code)}</td><td>KES ${item.amount_kes ?? 0}</td><td><span class="pill ${item.status === "success" ? "good" : item.status === "pending" ? "warn" : "bad"}">${escapeHtml(item.status)}</span></td><td>${formatDate(item.created_at)}</td></tr>`).join("") || '<tr><td colspan="6" class="muted">No payments recorded yet.</td></tr>';
}

function renderAudit(logs = []) {
  $("audit-body").innerHTML = logs.map((item) => `<tr><td>${escapeHtml(item.action)}</td><td>${escapeHtml(item.admin_user_id)}</td><td>${escapeHtml(item.target_user_id || "—")}</td><td>${formatDate(item.created_at)}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No admin actions recorded yet.</td></tr>';
}

function renderUsers() {
  const filter = $("user-filter").value.toLowerCase();
  $("users-body").innerHTML = users.filter((user) => (user.email || "").toLowerCase().includes(filter)).map((user) => `
    <tr>
      <td><strong>${user.email || "No email"}</strong><br><small class="muted">${user.id}</small></td>
      <td>${verified(user)}</td>
      <td>${user.subscription?.plan || "free"}</td>
      <td>${user.credits ?? 0}</td>
      <td><span class="pill">${user.role || "user"}</span></td>
      <td><span class="pill ${user.status === "active" ? "good" : "warn"}">${user.status}</span></td>
      <td class="row-actions"><button data-action="${user.status === "active" ? "suspend" : "activate"}" data-user="${user.id}">${user.status === "active" ? "Suspend" : "Activate"}</button><button data-action="grant_credits" data-user="${user.id}">Add credits</button><button data-action="set_role" data-role="${user.role === "admin" ? "user" : "admin"}" data-user="${user.id}">${user.role === "admin" ? "Make user" : "Make admin"}</button></td>
    </tr>`).join("") || '<tr><td colspan="6" class="muted">No users found.</td></tr>';
}

async function loadDashboard() {
  $("dashboard-error").textContent = "";
  lastAdminError = null;
  try {
    const data = await callAdmin();
    users = data.users || [];
    $("total-users").textContent = data.stats.totalUsers;
    $("verified-users").textContent = data.stats.verifiedUsers;
    $("active-subscriptions").textContent = data.stats.activeSubscriptions;
    $("usage-events").textContent = data.stats.usageEvents;
    $("successful-payments").textContent = data.stats.successfulPayments ?? 0;
    $("revenue-kes").textContent = Number(data.stats.revenueKes ?? 0).toLocaleString();
    renderUsers();
    $("usage-body").innerHTML = (data.recentUsage || []).map((event) => `<tr><td>${event.profiles?.email || event.user_id}</td><td>${event.event_type}</td><td>${event.credits_used}</td><td>${formatDate(event.created_at)}</td></tr>`).join("") || '<tr><td colspan="4" class="muted">No usage recorded yet.</td></tr>';
    renderPayments(data.transactions || []);
    renderAudit(data.auditLogs || []);
    return true;
  } catch (error) {
    lastAdminError = error;
    $("dashboard-error").textContent = error.status === 403
      ? "Your account signed in, but it is not linked to an active Astra admin profile. Ask the owner to run the admin SQL check."
      : error.status === 401
        ? "Your admin session was rejected. Sign out, refresh, and sign in again."
        : error.message || "The admin dashboard could not load.";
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
    showDashboard(true);
    const loaded = await loadDashboard();
    if (!loaded) {
      clearSession();
      showDashboard(false);
      if (lastAdminError?.status === 500) {
        throw new Error("Your password was accepted, but the admin service is unavailable. The admin-dashboard function needs to be deployed and configured in Supabase.");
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
$("logout").addEventListener("click", () => { clearSession(); showDashboard(false); });
$("users-body").addEventListener("click", async (event) => {
  const button = event.target.closest("button[data-action]"); if (!button) return;
  let amount;
  if (button.dataset.action === "grant_credits") { amount = Number(window.prompt("Credits to add:")); if (!Number.isInteger(amount) || amount <= 0) return; }
  if (button.dataset.action === "set_role" && !window.confirm(`Change this user's role to ${button.dataset.role}?`)) return;
  try { await callAdmin("", { method: "POST", body: JSON.stringify({ userId: button.dataset.user, action: button.dataset.action, amount, role: button.dataset.role }) }); await loadDashboard(); }
  catch (error) { $("dashboard-error").textContent = error.message; }
});

const existingSession = readSession();
if (existingSession?.access_token) { $("admin-email").textContent = existingSession.user?.email || ""; showDashboard(true); loadDashboard(); }
