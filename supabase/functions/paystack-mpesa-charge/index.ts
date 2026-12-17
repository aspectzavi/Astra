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
    const email = String(body.email ?? "").trim();
    const firstName = String(body.firstName ?? "").trim();
    const lastName = String(body.lastName ?? "").trim();
    const phone = normalizePhone(String(body.phone ?? ""));
    const amountKes = Number(body.amountKes);
    const secret = Deno.env.get("PAYSTACK_SECRET_KEY");
    const provider = Deno.env.get("PAYSTACK_MOBILE_MONEY_PROVIDER") ?? "mpesa";

    if (!secret) return json({ ok: false, message: "Payment service is not configured." }, 503);
    if (!email || !firstName || !lastName || !/^\+254(?:7|1)\d{8}$/.test(phone) || !Number.isFinite(amountKes) || amountKes <= 0) {
      return json({ ok: false, message: "Enter a name, valid amount, and Kenyan phone number." }, 400);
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
        amount: Math.round(amountKes * 100),
        currency: "KES",
        mobile_money: { phone, provider },
        metadata: {
          custom_fields: [
            { display_name: "First name", variable_name: "first_name", value: firstName },
            { display_name: "Last name", variable_name: "last_name", value: lastName },
            { display_name: "Phone", variable_name: "phone", value: phone },
          ],
        },
      }),
    });
    const result = await paystackResponse.json();
    return json({
      ok: Boolean(result.status),
      status: result.data?.status ?? result.status,
      message: result.message,
      reference: result.data?.reference,
      display_text: result.data?.display_text,
    }, paystackResponse.ok ? 200 : 502);
  } catch (_) {
    return json({ ok: false, message: "Payment could not be started." }, 400);
  }
});
