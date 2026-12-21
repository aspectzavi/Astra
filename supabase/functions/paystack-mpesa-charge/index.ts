const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

const normalizePhone = (value: string) => {
  const compact = value.replace(/[\s-]/g, "");
  if (compact.startsWith("07")) return `+254${compact.slice(1)}`;
  if (compact.startsWith("01")) return `+254${compact.slice(1)}`;
  if (compact.startsWith("254")) return `+${compact}`;
  return compact;
};

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ ok: false, message: "Method not allowed" }, 405);

  try {
    const body = await request.json();
    const token = request.headers.get("Authorization")?.replace("Bearer ", "");
    if (!token) return json({ ok: false, message: "Please sign in again." }, 401);
    const email = String(body.email ?? "").trim();
    const firstName = String(body.firstName ?? "").trim();
    const lastName = String(body.lastName ?? "").trim();
    const phone = normalizePhone(String(body.phone ?? ""));
    const planCode = String(body.planCode ?? "");
    const secret = Deno.env.get("PAYSTACK_SECRET_KEY");
    const provider = Deno.env.get("PAYSTACK_MOBILE_MONEY_PROVIDER") ?? "mpesa";

    if (!secret) return json({ ok: false, message: "Payment service is not configured." }, 503);
    const adminClient = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    const { data: userData, error: userError } = await adminClient.auth.getUser(token);
    if (userError || !userData.user || userData.user.email?.toLowerCase() !== email.toLowerCase()) {
      return json({ ok: false, message: "Please sign in again." }, 401);
    }
    const { data: plan, error: planError } = await adminClient
      .from("plans")
      .select("code,name,credits,duration_days,price_kes,active")
      .eq("code", planCode)
      .eq("active", true)
      .maybeSingle();
    if (planError || !plan || !email || !firstName || !lastName || !/^\+254(?:7|1)\d{8}$/.test(phone)) {
      return json({ ok: false, message: "Select a package and enter a valid Kenyan phone number." }, 400);
    }

    const authHeaders = { Authorization: `Bearer ${secret}`, "Content-Type": "application/json" };
    const customerPayload = {
      email,
      first_name: firstName,
      last_name: lastName,
      phone,
      metadata: { source: "astra" },
    };

    // Paystack creates customers from email-only charges. Create or update
    // the customer first so the dashboard retains the name and phone.
    const existingCustomerResponse = await fetch(
      `https://api.paystack.co/customer/${encodeURIComponent(email)}`,
      { headers: { Authorization: `Bearer ${secret}` } },
    );
    if (existingCustomerResponse.ok) {
      const existingCustomer = await existingCustomerResponse.json();
      const customerCode = existingCustomer.data?.customer_code;
      if (customerCode) {
        await fetch(`https://api.paystack.co/customer/${customerCode}`, {
          method: "PUT",
          headers: authHeaders,
          body: JSON.stringify(customerPayload),
        });
      }
    } else {
      await fetch("https://api.paystack.co/customer", {
        method: "POST",
        headers: authHeaders,
        body: JSON.stringify(customerPayload),
      });
    }

    const paystackResponse = await fetch("https://api.paystack.co/charge", {
      method: "POST",
      headers: { Authorization: `Bearer ${secret}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        email,
        amount: plan.price_kes * 100,
        currency: "KES",
        mobile_money: { phone, provider },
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
      }),
    });
    const result = await paystackResponse.json();
    const reference = String(result.data?.reference ?? "");
    if (reference) {
      await adminClient.from("payment_transactions").upsert({
        user_id: userData.user.id,
        provider: "paystack",
        provider_reference: reference,
        plan_code: plan.code,
        amount_kes: plan.price_kes,
        status: result.status ? "pending" : "failed",
        provider_message: String(result.message ?? ""),
        updated_at: new Date().toISOString(),
      }, { onConflict: "provider,provider_reference" });
    }
    return json({
      ok: Boolean(result.status),
      status: result.data?.status ?? result.status,
      message: result.message,
      reference,
      display_text: result.data?.display_text,
    }, paystackResponse.ok ? 200 : 502);
  } catch (_) {
    return json({ ok: false, message: "Payment could not be started." }, 400);
  }
});
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
