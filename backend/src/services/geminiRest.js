import { config, isGeminiConfigured } from "../config.js";
import { buildBillaSystemPrompt } from "./prompts.js";

const INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1/interactions";

function extractOutputText(interaction) {
  if (typeof interaction?.output_text === "string" && interaction.output_text) {
    return interaction.output_text.trim();
  }
  const steps = Array.isArray(interaction?.steps) ? interaction.steps : [];
  const texts = [];
  for (let i = steps.length - 1; i >= 0; i--) {
    const step = steps[i];
    if (step?.type === "model_output" && Array.isArray(step.content)) {
      for (const part of step.content) {
        if (part?.type === "text" && typeof part.text === "string") {
          texts.push(part.text);
        }
      }
      if (texts.length > 0) break;
    }
  }
  return texts.join("").trim();
}

function extractOutputImage(interaction) {
  if (interaction?.output_image?.data) return interaction.output_image;
  const steps = Array.isArray(interaction?.steps) ? interaction.steps : [];
  for (let i = steps.length - 1; i >= 0; i--) {
    const step = steps[i];
    if (step?.type === "model_output" && Array.isArray(step.content)) {
      for (let j = step.content.length - 1; j >= 0; j--) {
        const part = step.content[j];
        if (part?.type === "image" && part.data) {
          return { data: part.data, mime_type: part.mime_type || "image/png" };
        }
      }
    }
  }
  return null;
}

function extractSearchSources(interaction) {
  const sources = [];
  for (const step of interaction?.steps || []) {
    if (step?.type === "google_search_result") {
      const results = Array.isArray(step.result)
        ? step.result
        : Array.isArray(step.results)
          ? step.results
          : [];
      for (const r of results.slice(0, 5)) {
        if (r?.url || r?.title) {
          sources.push({ title: r.title || r.url, url: r.url || "" });
        }
      }
    }
  }
  return sources;
}

async function callInteractions(payload) {
  if (!isGeminiConfigured()) {
    const err = new Error(
      "GEMINI_API_KEY is not configured on the backend server. Add GEMINI_API_KEY to enable live AI generation."
    );
    err.code = "GEMINI_API_KEY_NOT_CONFIGURED";
    err.status = 503;
    throw err;
  }

  const resp = await fetch(INTERACTIONS_URL, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": config.geminiApiKey,
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(120_000),
  });

  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) {
    const msg =
      data?.error?.message ||
      data?.message ||
      `Gemini API returned HTTP ${resp.status}`;
    const err = new Error(msg);
    err.code = "GEMINI_API_ERROR";
    err.status = resp.status >= 400 && resp.status < 600 ? resp.status : 502;
    throw err;
  }
  return data;
}

export async function runChatInteraction({
  message,
  language = "hi-IN",
  userName = "Aniket",
  memories = [],
  previousInteractionId = undefined,
  useSearch = false,
  imageBase64 = undefined,
  imageMimeType = "image/jpeg",
  documentText = undefined,
}) {
  const systemInstruction = buildBillaSystemPrompt({
    userName,
    language,
    memories,
  });

  const combinedText = documentText
    ? `${message}\n\n--- Attached Document Content ---\n${documentText.slice(0, 40_000)}`
    : message;

  const input = imageBase64
    ? [
        { type: "image", mime_type: imageMimeType, data: imageBase64 },
        { type: "text", text: combinedText },
      ]
    : combinedText;

  const payload = {
    model: config.geminiTextModel,
    input,
    system_instruction: systemInstruction,
    store: true,
  };
  if (previousInteractionId) {
    payload.previous_interaction_id = previousInteractionId;
  }
  if (useSearch) {
    payload.tools = [{ type: "google_search" }];
  }

  const interaction = await callInteractions(payload);
  return {
    text: extractOutputText(interaction),
    interactionId: interaction.id || null,
    model: config.geminiTextModel,
    usedSearch: useSearch,
    sources: extractSearchSources(interaction),
  };
}

export async function generateStructuredText({
  prompt,
  systemInstruction,
  useSearch = false,
}) {
  const payload = {
    model: config.geminiTextModel,
    input: prompt,
    system_instruction: systemInstruction,
    store: false,
  };
  if (useSearch) {
    payload.tools = [{ type: "google_search" }];
  }
  const interaction = await callInteractions(payload);
  return {
    text: extractOutputText(interaction),
    model: config.geminiTextModel,
  };
}

export async function generateImage({
  prompt,
  aspectRatio = "1:1",
  style = "cinematic",
  referenceImageBase64 = undefined,
  referenceMimeType = "image/jpeg",
}) {
  const styleSuffix =
    style === "krishna"
      ? "divine ethereal artwork inspired by Lord Krishna, warm golden lighting, peacock feathers, glowing flute, intricate Indian classical aesthetic blended with cinematic ultra-detail"
      : style === "3d"
        ? "stylized 3D Pixar-grade render, subsurface scattering, volumetric studio lighting, ultra-detailed textures"
        : style === "thumbnail"
          ? "high-contrast YouTube thumbnail composition, bold focal subject, vibrant rim lighting, clean negative space for title text"
          : style === "portrait"
            ? "editorial studio portrait photography, shallow depth of field, natural skin texture, soft cinematic lighting"
            : "cinematic ultra-detailed digital photography, dramatic lighting, crisp focus";

  const fullPrompt = `${prompt.trim()}. Style direction: ${styleSuffix}.`;

  const input = referenceImageBase64
    ? [
        { type: "image", mime_type: referenceMimeType, data: referenceImageBase64 },
        { type: "text", text: fullPrompt },
      ]
    : fullPrompt;

  const interaction = await callInteractions({
    model: config.geminiImageModel,
    input,
    response_modalities: ["text", "image"],
    response_format: {
      type: "image",
      aspect_ratio: aspectRatio,
      image_size: "1K",
    },
    store: false,
  });

  const img = extractOutputImage(interaction);
  if (!img?.data) {
    const err = new Error(
      extractOutputText(interaction) ||
        "The image model did not return image data. Try refining your prompt."
    );
    err.status = 502;
    err.code = "NO_IMAGE_RETURNED";
    throw err;
  }

  return {
    imageBase64: img.data,
    mimeType: img.mime_type || "image/png",
    caption: extractOutputText(interaction),
    model: config.geminiImageModel,
    aspectRatio,
  };
}
