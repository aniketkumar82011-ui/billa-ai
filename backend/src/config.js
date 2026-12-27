const parseOrigins = (raw) => {
  if (!raw) return [];
  return raw
    .split(",")
    .map((o) => o.trim())
    .filter(Boolean);
};

export const config = {
  port: Number(process.env.PORT || 8080),
  nodeEnv: process.env.NODE_ENV || "production",
  geminiApiKey: process.env.GEMINI_API_KEY?.trim() || "",
  geminiTextModel: process.env.GEMINI_TEXT_MODEL?.trim() || "gemini-helium",
  geminiImageModel:
    process.env.GEMINI_IMAGE_MODEL?.trim() || "gemini-nano-banana-2.1",
  geminiVideoModel:
    process.env.GEMINI_VIDEO_MODEL?.trim() || "gemini-omni-1.2-flash",
  firebaseProjectId:
    process.env.FIREBASE_PROJECT_ID?.trim() ||
    process.env.GOOGLE_CLOUD_PROJECT?.trim() ||
    "total-kit-g3zd3",
  firestoreDatabaseId:
    process.env.FIRESTORE_DATABASE_ID?.trim() || "aniket-ai-db",
  gnewsApiKey: process.env.GNEWS_API_KEY?.trim() || "",
  allowedOrigins: parseOrigins(process.env.ALLOWED_ORIGINS),
  rateLimitWindowMs: Number(process.env.RATE_LIMIT_WINDOW_MS || 60_000),
  rateLimitMax: Number(process.env.RATE_LIMIT_MAX || 60),
  aiRateLimitMax: Number(process.env.AI_RATE_LIMIT_MAX || 20),
  allowUnauthenticatedDev:
    process.env.ALLOW_UNAUTHENTICATED_DEV === "true" &&
    process.env.NODE_ENV !== "production",
};

export const isGeminiConfigured = () => Boolean(config.geminiApiKey);
