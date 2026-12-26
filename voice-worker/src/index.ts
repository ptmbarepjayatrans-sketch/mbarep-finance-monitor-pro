export interface Env {
  ELEVENLABS_API_KEY: string;
  ELEVENLABS_VOICE_ID?: string;
  ALLOWED_ORIGIN?: string;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors(env) });
    }
    if (request.method !== "POST") return new Response("Method not allowed", { status: 405 });
    if (!env.ELEVENLABS_API_KEY) {
      return Response.json({ error: "Voice provider is not configured" }, { status: 503, headers: cors(env) });
    }
    try {
      const body = await request.json() as { text?: string };
      const text = (body.text || "").trim().slice(0, 600);
      if (!text) return Response.json({ error: "Text is required" }, { status: 400, headers: cors(env) });
      // Refuse common credential patterns before any third-party transmission.
      if (/\b(otp|pin|password|kata sandi|kode verifikasi)\b/i.test(text)) {
        return Response.json({ error: "Sensitive credential-like text blocked" }, { status: 400, headers: cors(env) });
      }
      const voiceId = env.ELEVENLABS_VOICE_ID || "T7g6fhf5s2l98OTazQvd";
      const upstream = await fetch(`https://api.elevenlabs.io/v1/text-to-speech/${encodeURIComponent(voiceId)}?output_format=mp3_44100_128`, {
        method: "POST",
        headers: { "xi-api-key": env.ELEVENLABS_API_KEY, "Content-Type": "application/json", "Accept": "audio/mpeg" },
        body: JSON.stringify({
          text,
          model_id: "eleven_multilingual_v2",
          voice_settings: { stability: 0.48, similarity_boost: 0.82, style: 0.35, use_speaker_boost: true }
        })
      });
      if (!upstream.ok) return Response.json({ error: "Neural voice provider error" }, { status: 502, headers: cors(env) });
      return new Response(upstream.body, {
        headers: { ...cors(env), "Content-Type": "audio/mpeg", "Cache-Control": "no-store, private", "Pragma": "no-cache" }
      });
    } catch {
      return Response.json({ error: "Invalid request" }, { status: 400, headers: cors(env) });
    }
  }
};
function cors(env: Env): HeadersInit {
  return { "Access-Control-Allow-Origin": env.ALLOWED_ORIGIN || "*", "Access-Control-Allow-Methods": "POST, OPTIONS", "Access-Control-Allow-Headers": "Content-Type" };
}
