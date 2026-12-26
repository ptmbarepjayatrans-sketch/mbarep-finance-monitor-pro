export interface Env {
  ELEVENLABS_API_KEY?: string;
  ELEVENLABS_VOICE_ID?: string;
  ALLOWED_ORIGIN?: string;
}

const DEFAULT_VOICE_ID = "T7g6fhf5s2l98OTazQvd";

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors(env) });
    }
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405, env);
    if (!env.ELEVENLABS_API_KEY) return json({ error: "Voice provider is not configured" }, 503, env);
    if (!(request.headers.get("content-type") || "").toLowerCase().includes("application/json")) {
      return json({ error: "Content-Type must be application/json" }, 415, env);
    }
    const contentLength = Number(request.headers.get("content-length") || "0");
    if (contentLength > 8192) return json({ error: "Request too large" }, 413, env);

    try {
      const body = await request.json() as { text?: unknown };
      if (typeof body.text !== "string") return json({ error: "Text is required" }, 400, env);
      const text = body.text.trim();
      if (!text) return json({ error: "Text is required" }, 400, env);
      if (text.length > 600) return json({ error: "Text too long" }, 413, env);
      if (/\\b(otp|pin|password|kata sandi|kode verifikasi|verification code)\\b/i.test(text) ||
          /\\b(?:kode|code|otp)\\s*[:=-]?\\s*\\d{4,8}\\b/i.test(text)) {
        return json({ error: "Sensitive credential-like text blocked" }, 400, env);
      }

      const voiceId = env.ELEVENLABS_VOICE_ID || DEFAULT_VOICE_ID;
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
          body: JSON.stringify({
            text,
            model_id: "eleven_multilingual_v2",
            voice_settings: {
              stability: 0.48,
              similarity_boost: 0.82,
              style: 0.35,
              use_speaker_boost: true
            }
          })
        }
      );
      if (!upstream.ok) {
        // Expose only the upstream HTTP status for diagnosis; never return provider body or credentials.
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
      // Do not log or return request text, credentials, or provider response bodies.
      return json({ error: "Voice service could not reach the provider", diagnostic: error instanceof Error ? error.name : "UnknownError" }, 503, env);
    }
  }
};

function cors(env: Env): HeadersInit {
  return {
    "Access-Control-Allow-Origin": env.ALLOWED_ORIGIN || "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
    "Cache-Control": "no-store"
  };
}

function json(data: unknown, status: number, env: Env): Response {
  return Response.json(data, { status, headers: cors(env) });
}
