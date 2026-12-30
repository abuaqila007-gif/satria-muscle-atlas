import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

async function sha256(value: string) {
  const bytes = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return new Response(JSON.stringify({ ok: false, message: "Method not allowed" }), { status: 405, headers: { ...cors, "Content-Type": "application/json" } });

  try {
    const { token, device_id } = await req.json();
    if (typeof token !== "string" || token.trim().length < 20 || typeof device_id !== "string" || device_id.length < 12 || device_id.length > 200) {
      return new Response(JSON.stringify({ ok: false, message: "Token atau identitas perangkat tidak valid." }), { status: 400, headers: { ...cors, "Content-Type": "application/json" } });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    if (!supabaseUrl || !serviceKey) throw new Error("Server license belum dikonfigurasi.");

    const token_hash = await sha256(token.trim());
    const device_hash = await sha256(device_id);
    const response = await fetch(`${supabaseUrl}/rest/v1/rpc/satria_activate_license`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "apikey": serviceKey,
        "Authorization": `Bearer ${serviceKey}`,
      },
      body: JSON.stringify({ p_token_hash: token_hash, p_device_hash: device_hash }),
    });
    if (!response.ok) throw new Error("Validasi lisensi gagal di server.");
    const result = await response.json();
    return new Response(JSON.stringify(result), { status: 200, headers: { ...cors, "Content-Type": "application/json" } });
  } catch (error) {
    return new Response(JSON.stringify({ ok: false, message: error instanceof Error ? error.message : "Terjadi kesalahan server." }), { status: 500, headers: { ...cors, "Content-Type": "application/json" } });
  }
});
