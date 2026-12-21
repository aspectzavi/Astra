// Set these public values before hosting the panel. Never put a service-role key here.
const SUPABASE_URL = "https://xsjdoveqifhnwgzjbumo.supabase.co";
const SUPABASE_PUBLISHABLE_KEY = "sb_publishable_gNdz8zwpxmkoDG1cT5kEcw_X7xt3Cc6";
const ADMIN_FUNCTION_URL = `${SUPABASE_URL}/functions/v1/admin-dashboard`;
const loginStatus = () => document.getElementById("login-status");
window.addEventListener("error", () => {
  const status = document.getElementById("login-status");
  if (status && !status.textContent.includes("Signing in")) {
    status.textContent = "Panel script error. Refresh the page or disable browser extensions and try again.";
  }
});
if (!window.supabase) {
  loginStatus().textContent = "Authentication service failed to load. Check your internet connection and refresh.";
  throw new Error("Supabase client failed to load");
}
const supabase = window.supabase.createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY);

const $ = (id) => document.getElementById(id);
let users = [];
let lastAdminError = null;

function showDashboard(show) {
  $("login-view").hidden = show;
  $("dashboard-view").hidden = !show;
}

async function callAdmin(path = "", options = {}) {
  const { data: { session } } = await supabase.auth.getSession();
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
    const signIn = supabase.auth.signInWithPassword({ email: $("email").value.trim(), password: $("password").value });
    const { error } = await Promise.race([
      signIn,
      new Promise((resolve) => setTimeout(() => resolve({ error: new Error("Authentication timed out. Check your connection and try again.") }), 15000)),
    ]);
    if (error) {
      const message = String(error.message || "").toLowerCase();
      if (message.includes("confirm")) throw new Error("Confirm your email before signing in, then try again.");
      throw new Error("Invalid email or password.");
    }
    const { data: { user } } = await supabase.auth.getUser();
    $("admin-email").textContent = user?.email || "";
    showDashboard(true);
    const loaded = await loadDashboard();
    if (!loaded) {
      await supabase.auth.signOut();
      showDashboard(false);
      if (lastAdminError?.status === 500) {
        throw new Error("Your password was accepted, but the admin service is unavailable. The admin-dashboard function needs to be deployed and configured in Supabase.");
      }
      if (lastAdminError?.status === 401) {
        throw new Error("Your password was accepted, but the admin session was rejected. Refresh and try again.");
      }
      throw new Error("Your password was accepted, but this account is not an active Astra admin. Check the admin profile link.");
    }
    $("login-status").textContent = "";
  } catch (error) {
    showDashboard(false);
    $("login-error").textContent = error.message || "Unable to sign in. Try again.";
    $("login-status").textContent = "";
  } finally {
    button.disabled = false;
  }
});

$("refresh").addEventListener("click", loadDashboard);
$("user-filter").addEventListener("input", renderUsers);
$("logout").addEventListener("click", async () => { await supabase.auth.signOut(); showDashboard(false); });
$("users-body").addEventListener("click", async (event) => {
  const button = event.target.closest("button[data-action]"); if (!button) return;
  let amount;
  if (button.dataset.action === "grant_credits") { amount = Number(window.prompt("Credits to add:")); if (!Number.isInteger(amount) || amount <= 0) return; }
  if (button.dataset.action === "set_role" && !window.confirm(`Change this user's role to ${button.dataset.role}?`)) return;
  try { await callAdmin("", { method: "POST", body: JSON.stringify({ userId: button.dataset.user, action: button.dataset.action, amount, role: button.dataset.role }) }); await loadDashboard(); }
  catch (error) { $("dashboard-error").textContent = error.message; }
});

supabase.auth.getSession().then(({ data: { session } }) => { if (session) { showDashboard(true); loadDashboard(); } });
