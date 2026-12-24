import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
};

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status,
  headers: { ...corsHeaders, "Content-Type": "application/json" },
});

const paystackFetch = (url: string, init: RequestInit = {}, timeoutMs = 20_000) =>
  fetch(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "GET") return json({ error: "Method not allowed" }, 405);
  try {
    const token = request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
    const reference = new URL(request.url).searchParams.get("reference")?.trim() ?? "";
    if (!token || !reference) return json({ error: "Authentication and payment reference are required." }, 400);

    const url = Deno.env.get("SUPABASE_URL")!;
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
    const userClient = createClient(url, anonKey, { global: { headers: { Authorization: `Bearer ${token}` } } });
    const { data: userData, error: userError } = await userClient.auth.getUser(token);
    if (userError || !userData.user) return json({ error: "Authentication required." }, 401);

    const adminClient = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    const { data: transaction } = await adminClient.from("payment_transactions")
      .select("status,provider_message,amount_kes,plan_code")
      .eq("provider", "paystack")
      .eq("provider_reference", reference)
      .eq("user_id", userData.user.id)
      .maybeSingle();
    if (!transaction) return json({ error: "Payment not found." }, 404);

    if (transaction.status === "pending") {
      const secret = Deno.env.get("PAYSTACK_SECRET_KEY");
      if (secret) {
        const providerResponse = await paystackFetch(`https://api.paystack.co/transaction/verify/${encodeURIComponent(reference)}`, {
          headers: { Authorization: `Bearer ${secret}` },
        });
        if (providerResponse.ok) {
          const providerBody = await providerResponse.json();
          const providerStatus = String(providerBody.data?.status ?? "").toLowerCase();
          const nextStatus = providerStatus === "success" ? "success" : ["failed", "abandoned", "cancelled"].includes(providerStatus) ? providerStatus === "cancelled" ? "cancelled" : "failed" : "pending";
          if (nextStatus !== "pending") {
            await adminClient.from("payment_transactions").update({ status: nextStatus, provider_message: String(providerBody.data?.gateway_response ?? providerStatus), updated_at: new Date().toISOString() }).eq("provider", "paystack").eq("provider_reference", reference);
            return json({ status: nextStatus, message: providerBody.data?.gateway_response ?? providerStatus });
          }
        }
      }
    }
    return json({ status: transaction.status, message: transaction.provider_message, amountKes: transaction.amount_kes, planCode: transaction.plan_code });
  } catch (error) {
    const message = String(error instanceof Error ? error.message : error).toLowerCase();
    if (message.includes("abort") || message.includes("timeout")) {
      return json({ status: "pending", message: "Payment verification is taking longer than expected." }, 200);
    }
    return json({ error: "Payment status is temporarily unavailable." }, 500);
  }
});
