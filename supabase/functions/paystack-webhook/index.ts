import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

const hex = (bytes: Uint8Array) => Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");

async function signature(secret: string, payload: string) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-512" }, false, ["sign"]);
  return hex(new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload))));
}

Deno.serve(async (request) => {
  if (request.method !== "POST") return json({ ok: false, message: "Method not allowed" }, 405);
  try {
    const raw = await request.text();
    const expected = await signature(Deno.env.get("PAYSTACK_SECRET_KEY") ?? "", raw);
    if (!expected || request.headers.get("x-paystack-signature") !== expected) return json({ ok: false }, 401);
    const event = JSON.parse(raw);
    const data = event.data ?? {};
    const metadata = data.metadata ?? {};
    const userId = String(metadata.user_id ?? "");
    const planCode = String(metadata.plan_code ?? "");
    const reference = String(data.reference ?? "");
    const eventName = String(event.event ?? "");
    const failedEvent = eventName === "charge.failed" || eventName === "charge.cancelled" || eventName === "charge.abandoned";
    if (!reference) return json({ ok: false, message: "Invalid payment reference" }, 400);

    const client = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    if (failedEvent) {
      await client.from("payment_transactions").update({
        status: eventName === "charge.cancelled" ? "cancelled" : "failed",
        provider_message: String(data.gateway_response ?? data.message ?? eventName),
        resolved_at: new Date().toISOString(),
        prompt_status: eventName === "charge.cancelled" ? "cancelled" : "failed",
        gateway_code: String(data.status ?? eventName),
        updated_at: new Date().toISOString(),
      }).eq("provider", "paystack").eq("provider_reference", reference);
      return json({ ok: true, recorded: true, status: "failed" });
    }
    if (eventName !== "charge.success") return json({ ok: true, ignored: true });
    if (!userId || !planCode) return json({ ok: false, message: "Invalid payment metadata" }, 400);
    const paidAmountKes = Number(data.amount) / 100;
    let plan: { code: string; credits: number; duration_days: number; price_kes: number; active: boolean } | null = null;
    if (planCode === "custom") {
      const { data: setting, error: settingError } = await client.from("system_settings").select("value").eq("key", "custom_credits_per_kes").maybeSingle();
      const rate = Number(setting?.value?.value ?? 1.5);
      const credits = Math.floor(paidAmountKes * rate);
      const metadataCredits = Number(metadata.credits);
      if (!settingError && Number.isFinite(paidAmountKes) && Number.isFinite(rate) && credits >= 1 && metadataCredits === credits) {
        plan = { code: "custom", credits, duration_days: 30, price_kes: paidAmountKes, active: true };
      }
    } else {
      const { data: packagePlan, error: planError } = await client.from("plans")
        .select("code,credits,duration_days,price_kes,active")
        .eq("code", planCode)
        .eq("active", true)
        .maybeSingle();
      if (!planError && packagePlan && Number.isFinite(paidAmountKes) && paidAmountKes === Number(packagePlan.price_kes)) plan = packagePlan;
    }
    if (!plan) {
      return json({ ok: false, message: "Invalid payment package or amount" }, 400);
    }
    await client.from("payment_transactions").upsert({
      user_id: userId,
      provider: "paystack",
      provider_reference: reference,
      plan_code: planCode,
      amount_kes: Number(plan.price_kes),
      status: "success",
      provider_message: String(data.gateway_response ?? "Payment successful"),
      resolved_at: new Date().toISOString(),
      prompt_status: "success",
      gateway_code: String(data.status ?? "success"),
      credits_granted: Number(plan.credits),
      access_granted_at: new Date().toISOString(),
      updated_at: new Date().toISOString(),
    }, { onConflict: "provider,provider_reference" });
    const { data: existing } = await client.from("subscriptions").select("id").eq("provider", "paystack").eq("provider_reference", reference).maybeSingle();
    if (existing) return json({ ok: true, duplicate: true });

    const periodEnd = new Date(Date.now() + Number(plan.duration_days) * 86400000).toISOString();
    const { error: subscriptionError } = await client.from("subscriptions").insert({ user_id: userId, provider: "paystack", provider_reference: reference, plan: planCode, status: "active", current_period_end: periodEnd });
    if (subscriptionError) throw subscriptionError;
    const { error: creditError } = await client.from("credit_ledger").insert({ user_id: userId, amount: Number(plan.credits), reason: `purchase:${planCode}`, reference_id: reference });
    if (creditError) throw creditError;
    return json({ ok: true, activated: true });
  } catch (_) {
    return json({ ok: false, message: "Webhook could not be processed." }, 400);
  }
});
