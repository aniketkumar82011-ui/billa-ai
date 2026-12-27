import http from "node:http";
import { config, isGeminiConfigured } from "./config.js";
import { verifyFirebaseIdToken } from "./services/jwtVerify.js";
import {
  isFirestoreAvailable,
  listCollection,
  createDocument,
  setDocument,
  getDocument,
  deleteDocument,
} from "./services/firestoreRest.js";
import {
  runChatInteraction,
  generateStructuredText,
  generateImage,
} from "./services/geminiRest.js";
import {
  buildBillaSystemPrompt,
  containsSensitiveSecret,
} from "./services/prompts.js";
import { fetchWeather } from "./services/weather.js";
import { fetchYouTubeMetadata } from "./services/youtube.js";
import { evaluateMath, convertUnit } from "./services/math.js";

// --- Sliding-window in-memory rate limiter ---
const buckets = new Map();

function checkRateLimit(key, max) {
  const now = Date.now();
  const windowMs = config.rateLimitWindowMs;
  const entry = buckets.get(key) || { count: 0, resetAt: now + windowMs };
  if (now >= entry.resetAt) {
    entry.count = 0;
    entry.resetAt = now + windowMs;
  }
  entry.count += 1;
  buckets.set(key, entry);
  if (buckets.size > 5000) {
    for (const [k, v] of buckets) {
      if (now >= v.resetAt) buckets.delete(k);
    }
  }
  return entry.count <= max;
}

function nowIso() {
  return new Date().toISOString();
}

function sendJson(res, status, obj, origin = "") {
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
    "Access-Control-Allow-Methods": "GET,POST,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type,Authorization",
  };
  if (
    !origin ||
    config.allowedOrigins.length === 0 ||
    config.allowedOrigins.includes(origin)
  ) {
    headers["Access-Control-Allow-Origin"] = origin || "*";
  }
  res.writeHead(status, headers);
  res.end(JSON.stringify(obj));
}

function readJsonBody(req, maxBytes = 12 * 1024 * 1024) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        const err = new Error("Request body too large.");
        err.status = 413;
        err.code = "PAYLOAD_TOO_LARGE";
        reject(err);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      const raw = Buffer.concat(chunks).toString("utf8").trim();
      if (!raw) return resolve({});
      try {
        const parsed = JSON.parse(raw);
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          const err = new Error("JSON body must be an object.");
          err.status = 400;
          err.code = "INVALID_JSON";
          return reject(err);
        }
        resolve(parsed);
      } catch {
        const err = new Error("Malformed JSON request body.");
        err.status = 400;
        err.code = "INVALID_JSON";
        reject(err);
      }
    });
    req.on("error", reject);
  });
}

function handleError(res, err, origin) {
  const status = err.status || 500;
  const code = err.code || "INTERNAL_ERROR";
  console.error(`[error] ${code} (${status}):`, err.message);
  sendJson(
    res,
    status,
    {
      error: code,
      message:
        status >= 500 && code === "INTERNAL_ERROR"
          ? "An unexpected server error occurred."
          : err.message,
      setupRequired: code === "GEMINI_API_KEY_NOT_CONFIGURED",
    },
    origin
  );
}

async function authenticate(req) {
  const authHeader = req.headers.authorization || "";
  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!match) {
    if (config.allowUnauthenticatedDev) {
      return {
        uid: "dev-local-user",
        email: "dev@localhost",
        name: "Aniket",
        isDev: true,
      };
    }
    const err = new Error("Missing Authorization Bearer Firebase ID token.");
    err.status = 401;
    err.code = "UNAUTHENTICATED";
    throw err;
  }
  try {
    return await verifyFirebaseIdToken(match[1].trim());
  } catch (e) {
    const err = new Error(`Invalid Firebase ID token: ${e.message}`);
    err.status = 401;
    err.code = "INVALID_TOKEN";
    throw err;
  }
}

function requireString(obj, field, { min = 1, max = 16000, required = true } = {}) {
  const val = obj[field];
  if (val === undefined || val === null || val === "") {
    if (!required) return "";
    const err = new Error(`Field '${field}' is required.`);
    err.status = 400;
    err.code = "VALIDATION_ERROR";
    throw err;
  }
  if (typeof val !== "string" || val.length < min || val.length > max) {
    const err = new Error(`Field '${field}' must be a string (${min}-${max} chars).`);
    err.status = 400;
    err.code = "VALIDATION_ERROR";
    throw err;
  }
  return val;
}

function allowEnum(val, allowed, fallback) {
  if (val === undefined || val === null || val === "") return fallback;
  if (!allowed.includes(val)) {
    const err = new Error(`Invalid value '${val}'. Allowed: ${allowed.join(", ")}.`);
    err.status = 400;
    err.code = "VALIDATION_ERROR";
    throw err;
  }
  return val;
}

async function route(req, res) {
  const origin = req.headers.origin || "";
  if (req.method === "OPTIONS") {
    return sendJson(res, 204, {}, origin);
  }

  const parsedUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  const path = parsedUrl.pathname;
  const clientIp =
    String(req.headers["x-forwarded-for"] || "").split(",")[0].trim() ||
    req.socket?.remoteAddress ||
    "unknown";

  console.log(`${nowIso()} ${req.method} ${path} ip=${clientIp}`);

  if (path.startsWith("/api/") && !checkRateLimit(`gen:${clientIp}`, config.rateLimitMax)) {
    return sendJson(
      res,
      429,
      { error: "RATE_LIMITED", message: "Too many requests. Please slow down." },
      origin
    );
  }

  try {
    // --- Public Health & Capability Status ---
    if (req.method === "GET" && path === "/") {
      return sendJson(
        res,
        200,
        {
          service: "BILLA Backend",
          status: "online",
          version: "1.0.0",
          runtime: `node ${process.version}`,
          endpoints: {
            health: "/health",
            status: "/api/status",
            weather: "/api/weather?city=New+Delhi",
            youtubeMetadata: "/api/youtube/metadata?url=...",
            calculate: "POST /api/tools/calculate",
            convert: "POST /api/tools/convert",
          },
        },
        origin
      );
    }

    if (req.method === "GET" && path === "/health") {
      return sendJson(res, 200, { status: "ok", timestamp: nowIso() }, origin);
    }

    if (req.method === "GET" && path === "/api/status") {
      const fsAvail = await isFirestoreAvailable();
      return sendJson(
        res,
        200,
        {
          service: "BILLA Backend",
          version: "1.0.0",
          capabilities: {
            geminiChat: isGeminiConfigured(),
            geminiSearch: isGeminiConfigured(),
            imageGeneration: isGeminiConfigured(),
            videoPromptStudio: isGeminiConfigured(),
            videoDirectGeneration: {
              supported: isGeminiConfigured(),
              model: config.geminiVideoModel,
              note: "Direct video rendering via Gemini Omni 1.2 Flash requires GEMINI_API_KEY with paid video tier enabled.",
            },
            firebaseAuth: true,
            firestoreMemory: fsAvail,
            weatherLive: true,
            youtubeOEmbed: true,
            newsLive: Boolean(config.gnewsApiKey || isGeminiConfigured()),
            calculator: true,
            unitConverter: true,
          },
          models: {
            text: config.geminiTextModel,
            image: config.geminiImageModel,
            video: config.geminiVideoModel,
          },
          firestoreDatabaseId: config.firestoreDatabaseId,
        },
        origin
      );
    }

    // --- Public Real Utility Tools ---
    if (req.method === "GET" && path === "/api/weather") {
      const city = (parsedUrl.searchParams.get("city") || "").trim() || undefined;
      const latRaw = parsedUrl.searchParams.get("lat");
      const lonRaw = parsedUrl.searchParams.get("lon");
      const lat = latRaw !== null ? Number(latRaw) : undefined;
      const lon = lonRaw !== null ? Number(lonRaw) : undefined;
      const data = await fetchWeather({
        city,
        lat: Number.isFinite(lat) ? lat : undefined,
        lon: Number.isFinite(lon) ? lon : undefined,
      });
      return sendJson(res, data.found ? 200 : 404, data, origin);
    }

    if (req.method === "POST" && path === "/api/tools/calculate") {
      const body = await readJsonBody(req);
      const expression = requireString(body, "expression", { min: 1, max: 200 });
      try {
        const result = evaluateMath(expression);
        return sendJson(res, 200, { expression, result }, origin);
      } catch (e) {
        return sendJson(res, 400, { error: "MATH_ERROR", message: e.message }, origin);
      }
    }

    if (req.method === "POST" && path === "/api/tools/convert") {
      const body = await readJsonBody(req);
      const value = Number(body.value);
      const from = requireString(body, "from", { min: 1, max: 16 });
      const to = requireString(body, "to", { min: 1, max: 16 });
      if (!Number.isFinite(value)) {
        return sendJson(res, 400, { error: "VALIDATION_ERROR", message: "Field 'value' must be a finite number." }, origin);
      }
      try {
        const result = convertUnit({ value, from, to, category: body.category });
        return sendJson(res, 200, { value, from, to, result }, origin);
      } catch (e) {
        return sendJson(res, 400, { error: "CONVERSION_ERROR", message: e.message }, origin);
      }
    }

    if (req.method === "GET" && path === "/api/youtube/metadata") {
      const url = (parsedUrl.searchParams.get("url") || "").trim();
      if (!url) {
        return sendJson(res, 400, { error: "MISSING_URL", message: "Query parameter 'url' is required." }, origin);
      }
      const meta = await fetchYouTubeMetadata(url);
      return sendJson(res, meta.valid ? 200 : 400, meta, origin);
    }

    // --- Authenticated Routes ---
    if (path.startsWith("/api/")) {
      const user = await authenticate(req);

      const isAiRoute = [
        "/api/chat",
        "/api/youtube/analyze",
        "/api/instagram/generate",
        "/api/image/generate",
        "/api/video/studio",
        "/api/email/assist",
      ].includes(path);

      if (isAiRoute && !checkRateLimit(`ai:${user.uid}`, config.aiRateLimitMax)) {
        return sendJson(
          res,
          429,
          { error: "AI_RATE_LIMITED", message: "Too many AI requests per minute. Please wait a moment." },
          origin
        );
      }

      if (req.method === "POST" && path === "/api/chat") {
        const body = await readJsonBody(req);
        const message = requireString(body, "message", { min: 1, max: 16000 });
        const language = allowEnum(body.language, ["hi-IN", "en-IN", "hinglish"], "hi-IN");
        const useSearch = Boolean(body.useSearch);
        const previousInteractionId = requireString(body, "previousInteractionId", {
          min: 1,
          max: 256,
          required: false,
        }) || undefined;
        let conversationId = requireString(body, "conversationId", {
          min: 1,
          max: 128,
          required: false,
        }) || undefined;

        let memories = [];
        if (!user.isDev && (await isFirestoreAvailable())) {
          try {
            memories = await listCollection(`users/${user.uid}/memories`, 15);
          } catch (e) {
            console.warn("[memory] Load skipped:", e.message);
          }
        }

        const aiResult = await runChatInteraction({
          message,
          language,
          userName: user.name || "Aniket",
          memories,
          previousInteractionId,
          useSearch,
          imageBase64: typeof body.imageBase64 === "string" ? body.imageBase64 : undefined,
          imageMimeType: typeof body.imageMimeType === "string" ? body.imageMimeType : "image/jpeg",
          documentText: typeof body.documentText === "string" ? body.documentText : undefined,
        });

        if (!user.isDev && body.saveToFirestore !== false && (await isFirestoreAvailable())) {
          try {
            const ts = nowIso();
            if (conversationId) {
              const existing = await getDocument(`users/${user.uid}/conversations/${conversationId}`);
              await setDocument(`users/${user.uid}/conversations/${conversationId}`, {
                title: existing?.title || message.slice(0, 60),
                language,
                messageCount: Number(existing?.messageCount || 0) + 2,
                lastMessagePreview: aiResult.text.slice(0, 120),
                createdAt: existing?.createdAt || ts,
                updatedAt: ts,
              });
            } else {
              const created = await createDocument(`users/${user.uid}/conversations`, {
                title: message.slice(0, 60),
                language,
                messageCount: 2,
                lastMessagePreview: aiResult.text.slice(0, 120),
                createdAt: ts,
                updatedAt: ts,
              });
              conversationId = created.id;
            }
            const msgCol = `users/${user.uid}/conversations/${conversationId}/messages`;
            await createDocument(msgCol, {
              role: "user",
              text: message.slice(0, 16000),
              language,
              createdAt: ts,
            });
            await createDocument(msgCol, {
              role: "assistant",
              text: aiResult.text.slice(0, 32000),
              language,
              interactionId: aiResult.interactionId || "",
              createdAt: new Date(Date.now() + 1).toISOString(),
            });
          } catch (e) {
            console.warn("[firestore] Save chat skipped:", e.message);
          }
        }

        return sendJson(
          res,
          200,
          {
            reply: aiResult.text,
            conversationId: conversationId || null,
            interactionId: aiResult.interactionId,
            model: aiResult.model,
            usedSearch: aiResult.usedSearch,
            sources: aiResult.sources,
          },
          origin
        );
      }

      if (req.method === "POST" && path === "/api/youtube/analyze") {
        const body = await readJsonBody(req);
        const url = requireString(body, "url", { min: 5, max: 500, required: false });
        const transcript = requireString(body, "transcript", { min: 1, max: 40000, required: false });
        const topic = requireString(body, "topic", { min: 1, max: 500, required: false });
        const task = allowEnum(
          body.task,
          ["summary", "titles", "description", "tags", "shorts_script", "thumbnail", "growth"],
          "summary"
        );
        const language = allowEnum(body.language, ["hi-IN", "en-IN", "hinglish"], "hi-IN");

        const metadata = url ? await fetchYouTubeMetadata(url) : null;
        const honestyNote =
          url && !transcript
            ? "IMPORTANT: Only public oEmbed metadata was fetched — full video transcript was NOT provided. Do NOT pretend to have watched the video."
            : "";

        const result = await generateStructuredText({
          prompt: `Task: ${task}\nLanguage: ${language}\n${metadata ? `Metadata: ${JSON.stringify(metadata)}` : ""}\n${topic ? `Topic: ${topic}` : ""}\n${transcript ? `Transcript/Comments:\n${transcript}` : "No transcript provided."}\n${honestyNote}`,
          systemInstruction: buildBillaSystemPrompt({
            userName: user.name || "Aniket",
            language,
            includeDeviceActionGuide: false,
          }),
        });
        return sendJson(
          res,
          200,
          { metadata, transcriptAnalyzed: Boolean(transcript), analysis: result.text, model: result.model },
          origin
        );
      }

      if (req.method === "POST" && path === "/api/instagram/generate") {
        const body = await readJsonBody(req);
        const topic = requireString(body, "topic", { min: 2, max: 1000 });
        const type = allowEnum(
          body.type,
          ["caption", "hashtags", "post_ideas", "reels_script", "reply", "schedule"],
          "caption"
        );
        const tone = requireString(body, "tone", { min: 1, max: 100, required: false }) || "engaging and authentic";
        const language = allowEnum(body.language, ["hi-IN", "en-IN", "hinglish"], "hi-IN");

        const result = await generateStructuredText({
          prompt: `Create Instagram ${type} content.\nTopic: ${topic}\nTone: ${tone}\nLanguage: ${language}\nDo not claim you posted to Instagram. Provide copy-ready output for user confirmation.`,
          systemInstruction: buildBillaSystemPrompt({
            userName: user.name || "Aniket",
            language,
            includeDeviceActionGuide: false,
          }),
        });
        return sendJson(res, 200, { output: result.text, model: result.model }, origin);
      }

      if (req.method === "POST" && path === "/api/image/generate") {
        const body = await readJsonBody(req);
        const prompt = requireString(body, "prompt", { min: 3, max: 2000 });
        const aspectRatio = allowEnum(body.aspectRatio, ["1:1", "16:9", "9:16", "4:3", "3:4"], "1:1");
        const style = allowEnum(
          body.style,
          ["cinematic", "3d", "krishna", "thumbnail", "portrait", "custom"],
          "cinematic"
        );
        const img = await generateImage({
          prompt,
          aspectRatio,
          style,
          referenceImageBase64: typeof body.referenceImageBase64 === "string" ? body.referenceImageBase64 : undefined,
          referenceMimeType: typeof body.referenceMimeType === "string" ? body.referenceMimeType : "image/jpeg",
        });
        return sendJson(res, 200, img, origin);
      }

      if (req.method === "POST" && path === "/api/video/studio") {
        const body = await readJsonBody(req);
        const idea = requireString(body, "idea", { min: 3, max: 2000 });
        const mode = allowEnum(
          body.mode,
          ["text_to_video", "image_to_video", "cinematic_scenes", "animation_3d", "voiceover_script"],
          "text_to_video"
        );
        const durationSeconds = Math.min(Math.max(Number(body.durationSeconds) || 30, 3), 180);
        const language = allowEnum(body.language, ["hi-IN", "en-IN", "hinglish"], "hi-IN");

        const result = await generateStructuredText({
          prompt: `Act as an AI Film Director for BILLA Video Studio.\nMode: ${mode}\nTarget Duration: ${durationSeconds}s\nLanguage: ${language}\nConcept: ${idea}\nInclude: scene breakdown with timing, copy-ready English video prompts (camera/lens/lighting), character consistency guide, voiceover script in ${language}, and editing/audio notes.`,
          systemInstruction: buildBillaSystemPrompt({
            userName: user.name || "Aniket",
            language,
            includeDeviceActionGuide: false,
          }),
        });
        return sendJson(
          res,
          200,
          {
            blueprint: result.text,
            model: result.model,
            externalVideoApiNote: `Direct MP4 rendering uses ${config.geminiVideoModel} (paid tier video API). This blueprint is ready for supported video generators.`,
          },
          origin
        );
      }

      if (req.method === "POST" && path === "/api/email/assist") {
        const body = await readJsonBody(req);
        const task = allowEnum(body.task, ["draft", "reply", "summarize", "translate"], "draft");
        const content = requireString(body, "content", { min: 2, max: 20000 });
        const targetLanguage = allowEnum(body.targetLanguage, ["hi-IN", "en-IN", "hinglish"], "en-IN");

        const result = await generateStructuredText({
          prompt: `Communication task: ${task}\nTarget language: ${targetLanguage}\nContent:\n${content}\nRemind the user to confirm before sending any email or message.`,
          systemInstruction: buildBillaSystemPrompt({
            userName: user.name || "Aniket",
            language: targetLanguage,
            includeDeviceActionGuide: false,
          }),
        });
        return sendJson(res, 200, { output: result.text, model: result.model }, origin);
      }

      if (req.method === "GET" && path === "/api/news") {
        const topic = (parsedUrl.searchParams.get("topic") || "India technology").trim();
        const language = parsedUrl.searchParams.get("language") || "hi-IN";
        if (config.gnewsApiKey) {
          const gUrl = `https://gnews.io/api/v4/search?q=${encodeURIComponent(topic)}&lang=en&country=in&max=5&apikey=${encodeURIComponent(config.gnewsApiKey)}`;
          const r = await fetch(gUrl, { signal: AbortSignal.timeout(8000) });
          if (r.ok) {
            const j = await r.json();
            return sendJson(
              res,
              200,
              {
                source: "GNews",
                articles: (j.articles || []).map((a) => ({
                  title: a.title,
                  description: a.description,
                  url: a.url,
                  source: a.source?.name,
                  publishedAt: a.publishedAt,
                })),
              },
              origin
            );
          }
        }
        if (isGeminiConfigured()) {
          const aiRes = await runChatInteraction({
            message: `Summarize the top 5 latest verified news headlines about "${topic}" with brief bullet points and sources.`,
            language,
            userName: user.name || "Aniket",
            useSearch: true,
          });
          return sendJson(
            res,
            200,
            { source: "Gemini Google Search Grounding", summary: aiRes.text, sources: aiRes.sources },
            origin
          );
        }
        return sendJson(
          res,
          503,
          {
            error: "NEWS_API_NOT_CONFIGURED",
            message: "Live news requires either GNEWS_API_KEY or GEMINI_API_KEY on the backend.",
            setupRequired: true,
          },
          origin
        );
      }

      // --- Firestore Memories ---
      if (req.method === "GET" && path === "/api/memories") {
        const memories = await listCollection(`users/${user.uid}/memories`, 100);
        return sendJson(res, 200, { memories }, origin);
      }

      if (req.method === "POST" && path === "/api/memories") {
        const body = await readJsonBody(req);
        const content = requireString(body, "content", { min: 2, max: 2000 });
        if (containsSensitiveSecret(content)) {
          return sendJson(
            res,
            400,
            {
              error: "SENSITIVE_DATA_REJECTED",
              message: "Passwords, API keys, OTPs, and secrets cannot be saved in conversational memory.",
            },
            origin
          );
        }
        const category = allowEnum(
          body.category,
          ["preference", "project", "fact", "instruction", "reminder"],
          "fact"
        );
        const importance = Math.min(Math.max(Number(body.importance) || 3, 1), 5);
        const ts = nowIso();
        const created = await createDocument(`users/${user.uid}/memories`, {
          content,
          category,
          importance,
          source: "user",
          createdAt: ts,
          updatedAt: ts,
        });
        return sendJson(res, 201, created, origin);
      }

      const memDeleteMatch = path.match(/^\/api\/memories\/([A-Za-z0-9_-]+)$/);
      if (req.method === "DELETE" && memDeleteMatch) {
        await deleteDocument(`users/${user.uid}/memories/${memDeleteMatch[1]}`);
        return sendJson(res, 200, { deleted: true, id: memDeleteMatch[1] }, origin);
      }

      // --- Firestore Conversations ---
      if (req.method === "GET" && path === "/api/conversations") {
        const conversations = await listCollection(`users/${user.uid}/conversations`, 50);
        return sendJson(res, 200, { conversations }, origin);
      }

      const convMsgsMatch = path.match(/^\/api\/conversations\/([A-Za-z0-9_-]+)\/messages$/);
      if (req.method === "GET" && convMsgsMatch) {
        const messages = await listCollection(
          `users/${user.uid}/conversations/${convMsgsMatch[1]}/messages`,
          200
        );
        return sendJson(res, 200, { messages }, origin);
      }

      const convDelMatch = path.match(/^\/api\/conversations\/([A-Za-z0-9_-]+)$/);
      if (req.method === "DELETE" && convDelMatch) {
        await deleteDocument(`users/${user.uid}/conversations/${convDelMatch[1]}`);
        return sendJson(res, 200, { deleted: true, id: convDelMatch[1] }, origin);
      }
    }

    return sendJson(
      res,
      404,
      { error: "NOT_FOUND", message: `Route ${req.method} ${path} not found.` },
      origin
    );
  } catch (err) {
    return handleError(res, err, origin);
  }
}

export const server = http.createServer(route);

if (process.argv[1] && process.argv[1].endsWith("server.js")) {
  server.listen(config.port, "0.0.0.0", () => {
    console.log(
      `[billa-ai-backend] v1.0.0 (zero-dep Node ${process.version}) listening on 0.0.0.0:${config.port} | Gemini: ${
        isGeminiConfigured() ? "configured" : "NOT SET"
      } | Firestore DB: ${config.firestoreDatabaseId}`
    );
  });
}
