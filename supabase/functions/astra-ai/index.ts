import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status,
  headers: { ...corsHeaders, "Content-Type": "application/json" },
});

const defaultCosts: Record<string, number> = {
  screen_question: 1,
  photo_question: 2,
  pdf_question: 3,
  quiz_answer: 3,
  tutor_session: 5,
};

const adminClient = () => createClient(
  Deno.env.get("SUPABASE_URL")!,
  Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  { auth: { persistSession: false, autoRefreshToken: false } },
);

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

  try {
    const token = request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "");
    if (!token) return json({ error: "Authentication required" }, 401);

    const url = Deno.env.get("SUPABASE_URL")!;
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
    const userClient = createClient(url, anonKey, {
      global: { headers: { Authorization: `Bearer ${token}` } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: userData, error: userError } = await userClient.auth.getUser(token);
    if (userError || !userData.user) return json({ error: "Authentication required" }, 401);

    const body = await request.json();
    const eventType = String(body.eventType ?? "screen_question");
    const messages = Array.isArray(body.messages) ? body.messages : [];
    const sessionId = String(body.sessionId ?? "");
    if (messages.length === 0 || messages.length > 20) return json({ error: "Invalid study request" }, 400);

    const historyClient = adminClient();
    const { data: costSettings } = await historyClient.from("system_settings").select("key,value").in("key", [
      "ai_cost_screen_question", "ai_cost_photo_question", "ai_cost_pdf_question", "ai_cost_quiz_answer", "ai_cost_tutor_session",
    ]);
    const configuredCosts = Object.fromEntries((costSettings ?? []).map((item) => [item.key.replace("ai_cost_", ""), Number(item.value?.value)]));
    const creditCost = Number.isInteger(configuredCosts[eventType]) && configuredCosts[eventType] > 0
      ? configuredCosts[eventType]
      : defaultCosts[eventType] ?? 1;
    const validSessionId = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(sessionId);
    if (validSessionId) {
      await historyClient.from("study_sessions").upsert({
        id: sessionId,
        user_id: userData.user.id,
        title: eventType === "tutor_session" ? "Astra follow-up study session" : "Screen study session",
        source: "screen_scan",
        updated_at: new Date().toISOString(),
      }, { onConflict: "id" });
      const latestUserMessage = [...messages].reverse().find((message) => message?.role === "user" && typeof message?.content === "string");
      if (latestUserMessage) {
        await historyClient.from("conversation_messages").insert({
          session_id: sessionId,
          user_id: userData.user.id,
          role: "user",
          content: latestUserMessage.content,
          event_type: eventType,
        });
      }
    }

    const { data: access, error: accessError } = await userClient.rpc("consume_ai_credit", {
      p_event_type: eventType,
      p_credits: creditCost,
      p_metadata: { model: String(body.model ?? ""), message_count: messages.length },
    });
    if (accessError) return json({ error: "Access could not be checked" }, 500);
    if (!access?.allowed) {
      const reason = access?.reason === "insufficient_credits" ? "You have used your available Astra credits." :
        access?.reason === "email_not_verified" ? "Verify your email before using Astra." :
        "Your Astra access is not active.";
      return json({ error: reason, reason, credits: access?.credits ?? 0 }, 402);
    }

    // Long-term context is opt-in: only rows explicitly saved to study_memory
    // are included, and only a small recent set is sent to the provider.
    const { data: savedMemories } = await historyClient
      .from("study_memory")
      .select("memory_type,content")
      .eq("user_id", userData.user.id)
      .order("updated_at", { ascending: false })
      .limit(8);
    const memoryContext = (savedMemories ?? [])
      .filter((memory) => typeof memory.content === "string" && memory.content.trim())
      .map((memory) => `[${memory.memory_type}] ${memory.content.trim()}`)
      .join("\n");
    const providerMessages = memoryContext
      ? [
          { role: "system", content: `Student-approved study memory. Use it only when relevant; do not mention this memory block unless asked:\n${memoryContext}` },
          ...messages,
        ]
      : messages;

    const providerKey = Deno.env.get("NVIDIA_API_KEY");
    if (!providerKey) return json({ error: "Astra AI is not configured yet." }, 503);
    const { data: activity } = await historyClient.from("ai_call_activity").insert({
      user_id: userData.user.id,
      event_type: eventType,
      model: Deno.env.get("NVIDIA_MODEL") ?? "nvidia/nemotron-3.5-bolt-e4b",
      status: "active",
    }).select("id").single();
    const providerResponse = await fetch("https://integrate.api.nvidia.com/v1/chat/completions", {
      method: "POST",
      headers: { "Authorization": `Bearer ${providerKey}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: Deno.env.get("NVIDIA_MODEL") ?? "nvidia/nemotron-3.5-bolt-e4b",
        messages: providerMessages,
        temperature: 0.2,
        max_tokens: 1024,
      }),
    });
    if (activity?.id) {
      await historyClient.from("ai_call_activity").update({
        status: providerResponse.ok ? "completed" : "failed",
        completed_at: new Date().toISOString(),
      }).eq("id", activity.id);
    }
    const providerBody = await providerResponse.json().catch(() => ({}));
    if (!providerResponse.ok) return json({ error: "Astra AI is temporarily unavailable." }, 502);
    if (validSessionId) {
      const assistantContent = providerBody?.choices?.[0]?.message?.content;
      if (typeof assistantContent === "string" && assistantContent.trim()) {
        await historyClient.from("conversation_messages").insert({
          session_id: sessionId,
          user_id: userData.user.id,
          role: "assistant",
          content: assistantContent,
          event_type: eventType,
        });
      }
    }
    return json({ ...providerBody, creditsRemaining: access.credits });
  } catch (_error) {
    return json({ error: "Astra could not complete that study request." }, 500);
  }
});
