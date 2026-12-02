import { handleWebhook } from "./webhook.mjs";

Deno.serve((request) => handleWebhook(request, {
  secret: Deno.env.get("SEPAY_WEBHOOK_SECRET"),
  async apply(transfer) {
    const url = Deno.env.get("SUPABASE_URL");
    const secretKeys = Deno.env.get("SUPABASE_SECRET_KEYS");
    const key = (secretKeys && JSON.parse(secretKeys).default) || Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    if (!url || !key) throw new Error("Missing Supabase service configuration");

    const response = await fetch(new URL("/rest/v1/rpc/apply_sepay_transfer", url), {
      method: "POST",
      headers: {
        apikey: key,
        ...(key.startsWith("sb_secret_") ? {} : { Authorization: `Bearer ${key}` }),
        "Content-Type": "application/json",
      },
      body: JSON.stringify(transfer),
      signal: AbortSignal.timeout(15_000),
    });
    if (!response.ok) throw new Error(`Payment RPC HTTP ${response.status}`);
  },
}));
