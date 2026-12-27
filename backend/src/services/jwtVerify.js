import crypto from "node:crypto";
import { config } from "../config.js";

const CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

let cachedCerts = null;
let certsExpiresAt = 0;

function base64UrlDecode(str) {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/");
  const padLen = (4 - (padded.length % 4)) % 4;
  return Buffer.from(padded + "=".repeat(padLen), "base64");
}

async function getGoogleCerts() {
  if (cachedCerts && Date.now() < certsExpiresAt) {
    return cachedCerts;
  }
  const resp = await fetch(CERTS_URL, { signal: AbortSignal.timeout(8000) });
  if (!resp.ok) {
    throw new Error(`Failed to fetch Firebase public certs (HTTP ${resp.status})`);
  }
  const cacheControl = resp.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const ttlMs = maxAgeMatch ? Number(maxAgeMatch[1]) * 1000 : 3600_000;
  cachedCerts = await resp.json();
  certsExpiresAt = Date.now() + ttlMs;
  return cachedCerts;
}

export async function verifyFirebaseIdToken(idToken) {
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT token.");
  }
  const [headerB64, payloadB64, signatureB64] = parts;
  const header = JSON.parse(base64UrlDecode(headerB64).toString("utf8"));
  const payload = JSON.parse(base64UrlDecode(payloadB64).toString("utf8"));

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported JWT algorithm or missing key ID.");
  }

  const certs = await getGoogleCerts();
  const certPem = certs[header.kid];
  if (!certPem) {
    // Force refresh once in case keys rotated
    certsExpiresAt = 0;
    const freshCerts = await getGoogleCerts();
    if (!freshCerts[header.kid]) {
      throw new Error("Unknown Firebase signing key ID.");
    }
    return verifySignatureAndClaims(headerB64, payloadB64, signatureB64, payload, freshCerts[header.kid]);
  }
  return verifySignatureAndClaims(headerB64, payloadB64, signatureB64, payload, certPem);
}

function verifySignatureAndClaims(headerB64, payloadB64, signatureB64, payload, certPem) {
  const verifier = crypto.createVerify("RSA-SHA256");
  verifier.update(`${headerB64}.${payloadB64}`);
  verifier.end();
  const sigBuf = base64UrlDecode(signatureB64);
  if (!verifier.verify(certPem, sigBuf)) {
    throw new Error("Invalid Firebase ID token signature.");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const projectId = config.firebaseProjectId;
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;

  if (payload.aud !== projectId) {
    throw new Error("Token audience mismatch.");
  }
  if (payload.iss !== expectedIssuer) {
    throw new Error("Token issuer mismatch.");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new Error("Token has expired.");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 60) {
    throw new Error("Token issued-at time is invalid.");
  }
  if (!payload.sub || typeof payload.sub !== "string") {
    throw new Error("Token missing subject UID.");
  }

  return {
    uid: payload.sub,
    email: payload.email || "",
    name: payload.name || "Aniket",
    provider: payload.firebase?.sign_in_provider || "unknown",
  };
}
