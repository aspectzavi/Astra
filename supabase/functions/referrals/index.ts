import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  try {
    const token = request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
    if (!token) return json({ error: "Authentication required." }, 401);
    const url = Deno.env.get("SUPABASE_URL")!;
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
    const client = createClient(url, anonKey, { global: { headers: { Authorization: `Bearer ${token}` } } });
    const { data: userData, error: userError } = await client.auth.getUser(token);
    if (userError || !userData.user) return json({ error: "Authentication required." }, 401);

    if (request.method === "GET") {
      const { data, error } = await client.from("profiles").select("referral_code").eq("id", userData.user.id).single();
      if (error || !data?.referral_code) return json({ error: "Referral code unavailable." }, 500);
      return json({ code: data.referral_code, referrerCredits: 50, welcomeCredits: 25 });
    }
    if (request.method === "POST") {
      const body = await request.json();
      const code = String(body.code ?? "").trim();
      if (!code) return json({ error: "Enter a referral code." }, 400);
      const { data, error } = await client.rpc("redeem_referral", { p_code: code });
      if (error) return json({ error: "Referral could not be redeemed." }, 400);
      const result = data ?? {};
      if (!result.ok) {
        const messages: Record<string, string> = {
          invalid_code: "That referral code is not valid.",
          self_referral: "You cannot redeem your own referral code.",
          already_redeemed: "A referral code has already been redeemed on this account.",
        };
        return json({ error: messages[result.reason] ?? "Referral could not be redeemed." }, 400);
      }
      return json(result);
    }
    return json({ error: "Method not allowed" }, 405);
  } catch (_) {
    return json({ error: "Referral service is temporarily unavailable." }, 500);
  }
});
