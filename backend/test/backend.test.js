import test from "node:test";
import assert from "node:assert/strict";
import { evaluateMath, convertUnit } from "../src/services/math.js";
import { extractYouTubeVideoId } from "../src/services/youtube.js";
import { containsSensitiveSecret, buildBillaSystemPrompt } from "../src/services/prompts.js";

test("evaluateMath computes valid arithmetic safely", () => {
  assert.equal(evaluateMath("2 + 3 * 4"), 14);
  assert.equal(evaluateMath("(10 + 5) / 3"), 5);
  assert.equal(evaluateMath("2^10"), 1024);
  assert.equal(evaluateMath("-5 + 12"), 7);
});

test("evaluateMath rejects code injection and division by zero", () => {
  assert.throws(() => evaluateMath("process.exit(1)"));
  assert.throws(() => evaluateMath("10 / 0"));
  assert.throws(() => evaluateMath("(2+3"));
});

test("convertUnit converts length, weight, temperature, and data", () => {
  assert.equal(convertUnit({ value: 1, from: "km", to: "m" }), 1000);
  assert.equal(convertUnit({ value: 100, from: "c", to: "f" }), 212);
  assert.equal(convertUnit({ value: 1, from: "gb", to: "mb" }), 1024);
  assert.ok(Math.abs(convertUnit({ value: 1, from: "kg", to: "lb" }) - 2.204622622) < 0.0001);
});

test("extractYouTubeVideoId extracts ID from watch, short, and youtu.be URLs", () => {
  assert.equal(extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), "dQw4w9WgXcQ");
  assert.equal(extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ"), "dQw4w9WgXcQ");
  assert.equal(extractYouTubeVideoId("https://www.youtube.com/shorts/abc123DEF45"), "abc123DEF45");
  assert.equal(extractYouTubeVideoId("https://example.com/not-youtube"), null);
});

test("containsSensitiveSecret detects passwords and API keys", () => {
  assert.equal(containsSensitiveSecret("my api key is AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz1234"), true);
  assert.equal(containsSensitiveSecret("remember my password is hello"), true);
  assert.equal(containsSensitiveSecret("Aniket prefers dark mode and Hindi voice replies"), false);
});

test("buildBillaSystemPrompt includes Hindi preference and memory block", () => {
  const prompt = buildBillaSystemPrompt({
    userName: "Aniket",
    language: "hi-IN",
    memories: [{ category: "preference", content: "Prefers concise Hindi answers" }],
  });
  assert.match(prompt, /BILLA/);
  assert.match(prompt, /Aniket/);
  assert.match(prompt, /Prefers concise Hindi answers/);
});
