import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

// Keep a slow Paystack response from making the Edge Function hang forever.
// The Android client treats a timeout as an unresolved payment and checks the
// transaction status before allowing another attempt.
const paystackFetch = (url: string, init: RequestInit = {}, timeoutMs = 30_000) =>
  fetch(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });

const normalizePhone = (value: string) => {
  const digits = value.replace(/\D/g, "");
  if (digits.startsWith("254")) return `+${digits}`;
  if (digits.startsWith("0")) return `+254${digits.slice(1)}`;
  if (digits.startsWith("7") || digits.startsWith("1")) return `+254${digits}`;
  return `+${digits}`;
};

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ ok: false, message: "Method not allowed" }, 405);

  try {
    const body = await request.json();
    const token = request.headers.get("Authorization")?.replace("Bearer ", "");
    if (!token) return json({ ok: false, code: "auth_required", message: "Please sign in again." }, 401);
    const email = String(body.email ?? "").trim();
    const firstName = String(body.firstName ?? "").trim();
    const lastName = String(body.lastName ?? "").trim();
    const phone = normalizePhone(String(body.phone ?? ""));
    const planCode = String(body.planCode ?? "");
    const amountKes = Number(body.amountKes);
    const secret = Deno.env.get("PAYSTACK_SECRET_KEY");

    if (!secret) return json({ ok: false, message: "Payment service is not configured." }, 503);
    const adminClient = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    const { data: userData, error: userError } = await adminClient.auth.getUser(token);
    if (userError || !userData.user || userData.user.email?.toLowerCase() !== email.toLowerCase()) {
      const code = userError ? "auth_required" : "email_mismatch";
      return json({ ok: false, code, message: "Please sign in again." }, 401);
    }
    if (body.preview === true) {
      const { data: setting, error: settingError } = await adminClient.from("system_settings").select("value").eq("key", "custom_credits_per_kes").maybeSingle();
      const rate = Number(setting?.value?.value ?? 1.5);
      const credits = Math.floor(amountKes * rate);
      if (settingError || !Number.isFinite(amountKes) || amountKes < 10 || !Number.isFinite(rate)) {
        return json({ ok: false, message: "Enter a valid custom amount of at least KES 10." }, 400);
      }
      return json({ ok: true, credits, rate, amountKes });
    }
    let plan: { code: string; name: string; credits: number; duration_days: number; price_kes: number; active: boolean } | null = null;
    if (planCode === "custom") {
      const { data: setting, error: settingError } = await adminClient.from("system_settings").select("value").eq("key", "custom_credits_per_kes").maybeSingle();
      const rate = Number(setting?.value?.value ?? 1.5);
      const credits = Math.floor(amountKes * rate);
      if (settingError || !Number.isFinite(amountKes) || amountKes < 10 || !Number.isFinite(rate) || credits < 1) {
        return json({ ok: false, message: "Enter a valid custom amount of at least KES 10." }, 400);
      }
      plan = { code: "custom", name: "Custom study credits", credits, duration_days: 30, price_kes: amountKes, active: true };
    } else {
      const { data: packagePlan, error: planError } = await adminClient
        .from("plans")
        .select("code,name,credits,duration_days,price_kes,active")
        .eq("code", planCode)
        .eq("active", true)
        .maybeSingle();
      if (!planError && packagePlan) plan = packagePlan;
    }
    if (!plan || !email || !firstName || !lastName || !/^\+254(?:7|1)\d{8}$/.test(phone)) {
      return json({ ok: false, code: !plan ? "invalid_plan" : "invalid_request", message: "Select a package and enter a valid Kenyan phone number." }, 400);
    }

    const authHeaders = { Authorization: `Bearer ${secret}`, "Content-Type": "application/json" };
    const customerPayload = {
      email,
      first_name: firstName,
      last_name: lastName,
      phone,
      metadata: { source: "astra" },
    };

    // Paystack's Kenya M-PESA charge requires KES and the international
    // Kenyan number. Keep this payload explicit so local 07xx/01xx input can
    // never leak into the provider request.
    const chargePayload = {
      email,
      amount: Number(plan.price_kes) * 100,
      currency: "KES",
      mobile_money: { phone, provider: "mpesa" },
      metadata: {
        custom_fields: [
          { display_name: "Astra user ID", variable_name: "user_id", value: userData.user.id },
          { display_name: "Astra package", variable_name: "plan_code", value: planCode },
          { display_name: "Credits", variable_name: "credits", value: String(plan.credits) },
          { display_name: "Duration days", variable_name: "duration_days", value: String(plan.duration_days) },
          { display_name: "First name", variable_name: "first_name", value: firstName },
          { display_name: "Last name", variable_name: "last_name", value: lastName },
          { display_name: "Phone", variable_name: "phone", value: phone },
        ],
        user_id: userData.user.id,
        plan_code: planCode,
        plan_name: plan.name,
        credits: plan.credits,
        duration_days: plan.duration_days,
      },
    };
    const paystackResponse = await paystackFetch("https://api.paystack.co/charge", {
      method: "POST",
      headers: { Authorization: `Bearer ${secret}`, "Content-Type": "application/json" },
      body: JSON.stringify(chargePayload),
    }, 45_000);
    const result = await paystackResponse.json();
    const reference = String(result.data?.reference ?? "");
    if (reference) {
      const { error: transactionError } = await adminClient.from("payment_transactions").upsert({
        user_id: userData.user.id,
        provider: "paystack",
        provider_reference: reference,
        plan_code: plan.code,
        amount_kes: plan.price_kes,
        status: result.status ? "pending" : "failed",
        provider_message: String(result.message ?? ""),
        initiated_at: new Date().toISOString(),
        prompt_sent_at: result.status ? new Date().toISOString() : null,
        customer_email: email,
        customer_name: `${firstName} ${lastName}`.trim(),
        customer_phone: phone,
        gateway_code: String(result.data?.status ?? (result.status ? "prompt_created" : "paystack_rejected")),
        prompt_status: result.status ? "sent" : "rejected",
        updated_at: new Date().toISOString(),
      }, { onConflict: "provider,provider_reference" });
      if (transactionError) {
        console.error("payment_transaction_insert_failed", transactionError.message);
      }
    }
    // Customer enrichment is deliberately after the charge. It must never
    // prevent Paystack from creating the M-Pesa prompt.
    if (result.status) {
      try {
        const existingCustomerResponse = await paystackFetch(
          `https://api.paystack.co/customer/${encodeURIComponent(email)}`,
          { headers: { Authorization: `Bearer ${secret}` } },
          5_000,
        );
        const existingCustomer = existingCustomerResponse.ok ? await existingCustomerResponse.json() : null;
        const customerCode = existingCustomer?.data?.customer_code;
        await paystackFetch(customerCode ? `https://api.paystack.co/customer/${customerCode}` : "https://api.paystack.co/customer", {
          method: customerCode ? "PUT" : "POST",
          headers: authHeaders,
          body: JSON.stringify(customerPayload),
        }, 5_000);
      } catch (_) {
        console.warn("payment_customer_enrichment_failed");
      }
    }
    const accepted = Boolean(paystackResponse.ok && result.status);
    return json({
      ok: accepted,
      status: result.data?.status ?? result.status,
      message: result.message,
      reference,
      display_text: result.data?.display_text,
      code: accepted ? null : "paystack_rejected",
    }, paystackResponse.ok ? 200 : 502);
  } catch (error) {
    const message = String(error instanceof Error ? error.message : error).toLowerCase();
    if (message.includes("abort") || message.includes("timeout")) {
      return json({ ok: false, code: "gateway_timeout", message: "Payment gateway timed out. Check your phone and refresh payment status before trying again." }, 504);
    }
    console.error("payment_charge_failed", message.slice(0, 160));
    return json({ ok: false, code: "charge_exception", message: "Payment could not be started." }, 400);
  }
});
