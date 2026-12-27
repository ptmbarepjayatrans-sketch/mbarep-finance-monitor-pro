export interface Env {
  ELEVENLABS_API_KEY?: string;
  ELEVENLABS_VOICE_ID?: string;
  ALLOWED_ORIGIN?: string;
}

const DEFAULT_VOICE_ID = "T7g6fhf5s2l98OTazQvd";

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors(env) });
    if (!env.ELEVENLABS_API_KEY) return json({ error: "Voice provider is not configured" }, 503, env);

    if (url.pathname === "/voices" && request.method === "GET") {
      try {
        const catalog = await fetch("https://api.elevenlabs.io/v1/voices", {
          headers: { "xi-api-key": env.ELEVENLABS_API_KEY, "Accept": "application/json" }
        });
        if (!catalog.ok) return json({ error: "Voice catalog unavailable", provider_status: catalog.status }, 502, env);
        const payload = await catalog.json() as { voices?: Array<{ voice_id: string; name: string; category?: string; labels?: Record<string, string>; preview_url?: string }> };
        const voices = (payload.voices || []).map(v => ({
          voice_id: v.voice_id, name: v.name, category: v.category || "",
          labels: v.labels || {}, preview_url: v.preview_url || null
        }));
        return json({ voices }, 200, env);
      } catch {
        return json({ error: "Voice catalog unavailable" }, 502, env);
      }
    }

    if (url.pathname !== "/" && url.pathname !== "/tts") return json({ error: "Not found" }, 404, env);
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405, env);
    if (!(request.headers.get("content-type") || "").toLowerCase().includes("application/json")) {
      return json({ error: "Content-Type must be application/json" }, 415, env);
    }
    const contentLength = Number(request.headers.get("content-length") || "0");
    if (contentLength > 8192) return json({ error: "Request too large" }, 413, env);

    try {
      const body = await request.json() as {
        text?: unknown; voiceId?: unknown;
        voiceSettings?: { stability?: number; similarity_boost?: number; style?: number; speed?: number; use_speaker_boost?: boolean };
      };
      if (typeof body.text !== "string") return json({ error: "Text is required" }, 400, env);
      const text = body.text.trim();
      if (!text) return json({ error: "Text is required" }, 400, env);
      if (text.length > 600) return json({ error: "Text too long" }, 413, env);
      if (/\b(otp|pin|password|kata sandi|kode verifikasi|verification code)\b/i.test(text) ||
          /\b(?:kode|code|otp)\s*[:=-]?\s*\d{4,8}\b/i.test(text)) {
        return json({ error: "Sensitive credential-like text blocked" }, 400, env);
      }

      const voiceId = typeof body.voiceId === "string" && body.voiceId.trim()
        ? body.voiceId.trim()
        : env.ELEVENLABS_VOICE_ID || DEFAULT_VOICE_ID;
      const raw = body.voiceSettings || {};
      const clamp = (value: unknown, min: number, max: number, fallback: number) =>
        typeof value === "number" && Number.isFinite(value) ? Math.min(max, Math.max(min, value)) : fallback;
      const voiceSettings = {
        stability: clamp(raw.stability, 0, 1, 0.34),
        similarity_boost: clamp(raw.similarity_boost, 0, 1, 0.88),
        style: clamp(raw.style, 0, 1, 0.52),
        speed: clamp(raw.speed, 0.7, 1.2, 0.92),
        use_speaker_boost: raw.use_speaker_boost !== false
      };

      const upstream = await fetch(
        "https://api.elevenlabs.io/v1/text-to-speech/" +
          encodeURIComponent(voiceId) +
          "?output_format=mp3_44100_128",
        {
          method: "POST",
          headers: {
            "xi-api-key": env.ELEVENLABS_API_KEY,
            "Content-Type": "application/json",
            "Accept": "audio/mpeg"
          },
          body: JSON.stringify({ text, model_id: "eleven_multilingual_v2", voice_settings: voiceSettings })
        }
      );
      if (!upstream.ok) {
        return json({ error: "Neural voice provider rejected the request", provider_status: upstream.status }, 502, env);
      }
      return new Response(upstream.body, {
        status: 200,
        headers: {
          ...cors(env),
          "Content-Type": "audio/mpeg",
          "Cache-Control": "no-store, private, max-age=0",
          "Pragma": "no-cache",
          "X-Content-Type-Options": "nosniff"
        }
      });
    } catch (error) {
      return json({ error: "Voice service could not reach the provider", diagnostic: error instanceof Error ? error.name : "UnknownError" }, 503, env);
    }
  }
};

function cors(env: Env): HeadersInit {
  return {
    "Access-Control-Allow-Origin": env.ALLOWED_ORIGIN || "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
    "Cache-Control": "no-store"
  };
}

function json(data: unknown, status: number, env: Env): Response {
  return Response.json(data, { status, headers: cors(env) });
}
