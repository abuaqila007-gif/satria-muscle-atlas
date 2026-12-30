import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

async function sha256(value: string) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function makeToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  const raw = [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("").toUpperCase();
  return "BR007-" + raw;
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  const headers = { ...cors, "Content-Type": "application/json" };
  if (req.method !== "POST") return new Response(JSON.stringify({ ok: false, message: "Method not allowed" }), { status: 405, headers });

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
    if (!supabaseUrl || !serviceKey || !anonKey) throw new Error("Konfigurasi server belum lengkap.");

    const authHeader = req.headers.get("Authorization") ?? "";
    const accessToken = authHeader.replace(/^Bearer\s+/i, "");
    if (!accessToken) return new Response(JSON.stringify({ ok: false, message: "Login Admin diperlukan." }), { status: 401, headers });

    const userResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { apikey: anonKey, Authorization: `Bearer ${accessToken}` },
    });
    if (!userResponse.ok) return new Response(JSON.stringify({ ok: false, message: "Sesi login tidak valid. Silakan login ulang." }), { status: 401, headers });
    const user = await userResponse.json();
    if ((user.email ?? "").toLowerCase() !== "satriarecovery27@gmail.com") {
      return new Response(JSON.stringify({ ok: false, message: "Akun ini tidak memiliki akses Admin." }), { status: 403, headers });
    }

    const body = await req.json();
    const buyerName = typeof body.buyer_name === "string" ? body.buyer_name.trim() : "";
    const buyerWhatsapp = typeof body.buyer_whatsapp === "string" ? body.buyer_whatsapp.trim() : "";
    if (buyerName.length < 2 || buyerName.length > 120 || buyerWhatsapp.length < 8 || buyerWhatsapp.length > 24) {
      return new Response(JSON.stringify({ ok: false, message: "Nama pembeli atau WhatsApp tidak valid." }), { status: 400, headers });
    }
    if (body.payment_confirmed !== true) {
      return new Response(JSON.stringify({ ok: false, message: "Konfirmasi pembayaran Rp50.000 terlebih dahulu." }), { status: 400, headers });
    }

    const token = makeToken();
    const tokenHash = await sha256(token);
    const licenseResponse = await fetch(`${supabaseUrl}/rest/v1/satria_premium_licenses`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
        Prefer: "return=representation",
      },
      body: JSON.stringify({
        token_hash: tokenHash,
        license_type: "standard",
        max_devices: 2,
        is_active: true,
        note: `Pembeli: ${buyerName}`,
      }),
    });
    if (!licenseResponse.ok) throw new Error("Gagal menyimpan lisensi ke database.");
    const licenses = await licenseResponse.json();
    const licenseId = licenses?.[0]?.id;
    if (!licenseId) throw new Error("Lisensi tersimpan tetapi ID tidak diterima.");

    const orderResponse = await fetch(`${supabaseUrl}/rest/v1/satria_premium_orders`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
        Prefer: "return=minimal",
      },
      body: JSON.stringify({
        license_id: licenseId,
        buyer_name: buyerName,
        buyer_whatsapp: buyerWhatsapp,
        amount: 50000,
        payment_status: "paid",
      }),
    });
    if (!orderResponse.ok) {
      await fetch(`${supabaseUrl}/rest/v1/satria_premium_licenses?id=eq.${licenseId}`, {
        method: "PATCH",
        headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}`, "Content-Type": "application/json" },
        body: JSON.stringify({ is_active: false }),
      });
      throw new Error("Pencatatan pembayaran gagal; lisensi dinonaktifkan untuk keamanan.");
    }

    return new Response(JSON.stringify({
      ok: true,
      token,
      buyer_name: buyerName,
      buyer_whatsapp: buyerWhatsapp,
      amount: 50000,
      max_devices: 2,
    }), { status: 200, headers });
  } catch (error) {
    return new Response(JSON.stringify({ ok: false, message: error instanceof Error ? error.message : "Terjadi kesalahan server." }), { status: 500, headers });
  }
});
