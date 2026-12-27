import { config } from "../config.js";

const METADATA_TOKEN_URL =
  "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token";

let cachedToken = null;
let tokenExpiresAt = 0;

async function getAccessToken() {
  if (process.env.GOOGLE_OAUTH_ACCESS_TOKEN) {
    return process.env.GOOGLE_OAUTH_ACCESS_TOKEN;
  }
  if (cachedToken && Date.now() < tokenExpiresAt - 60_000) {
    return cachedToken;
  }
  try {
    const resp = await fetch(METADATA_TOKEN_URL, {
      headers: { "Metadata-Flavor": "Google" },
      signal: AbortSignal.timeout(3000),
    });
    if (!resp.ok) return null;
    const data = await resp.json();
    cachedToken = data.access_token;
    tokenExpiresAt = Date.now() + Number(data.expires_in || 3600) * 1000;
    return cachedToken;
  } catch {
    return null;
  }
}

function dbBaseUrl() {
  return `https://firestore.googleapis.com/v1/projects/${config.firebaseProjectId}/databases/${config.firestoreDatabaseId}/documents`;
}

function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val)
      ? { integerValue: String(val) }
      : { doubleValue: val };
  }
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map(toFirestoreValue) } };
  }
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

function fromFirestoreValue(v) {
  if (!v || typeof v !== "object") return null;
  if ("stringValue" in v) return v.stringValue;
  if ("booleanValue" in v) return v.booleanValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("nullValue" in v) return null;
  if ("timestampValue" in v) return v.timestampValue;
  if ("arrayValue" in v) return (v.arrayValue.values || []).map(fromFirestoreValue);
  if ("mapValue" in v) return fromFirestoreFields(v.mapValue.fields || {});
  return null;
}

function fromFirestoreFields(fields = {}) {
  const out = {};
  for (const [k, v] of Object.entries(fields)) {
    out[k] = fromFirestoreValue(v);
  }
  return out;
}

function toFirestoreDoc(obj) {
  const fields = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v !== undefined) fields[k] = toFirestoreValue(v);
  }
  return { fields };
}

export async function isFirestoreAvailable() {
  return Boolean(await getAccessToken());
}

export async function listCollection(path, limit = 50) {
  const token = await getAccessToken();
  if (!token) throw new Error("Firestore access token unavailable in this environment.");
  const url = `${dbBaseUrl()}/${path}?pageSize=${Math.min(limit, 200)}`;
  const resp = await fetch(url, {
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(8000),
  });
  if (resp.status === 404) return [];
  if (!resp.ok) {
    throw new Error(`Firestore list failed (HTTP ${resp.status})`);
  }
  const data = await resp.json();
  return (data.documents || []).map((doc) => ({
    id: doc.name.split("/").pop(),
    ...fromFirestoreFields(doc.fields),
  }));
}

export async function createDocument(collectionPath, obj) {
  const token = await getAccessToken();
  if (!token) throw new Error("Firestore access token unavailable in this environment.");
  const url = `${dbBaseUrl()}/${collectionPath}`;
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(toFirestoreDoc(obj)),
    signal: AbortSignal.timeout(8000),
  });
  if (!resp.ok) {
    throw new Error(`Firestore create failed (HTTP ${resp.status})`);
  }
  const doc = await resp.json();
  return { id: doc.name.split("/").pop(), ...fromFirestoreFields(doc.fields) };
}

export async function setDocument(docPath, obj) {
  const token = await getAccessToken();
  if (!token) throw new Error("Firestore access token unavailable in this environment.");
  const url = `${dbBaseUrl()}/${docPath}`;
  const resp = await fetch(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(toFirestoreDoc(obj)),
    signal: AbortSignal.timeout(8000),
  });
  if (!resp.ok) {
    throw new Error(`Firestore write failed (HTTP ${resp.status})`);
  }
  const doc = await resp.json();
  return { id: doc.name.split("/").pop(), ...fromFirestoreFields(doc.fields) };
}

export async function getDocument(docPath) {
  const token = await getAccessToken();
  if (!token) return null;
  const url = `${dbBaseUrl()}/${docPath}`;
  const resp = await fetch(url, {
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(8000),
  });
  if (resp.status === 404) return null;
  if (!resp.ok) {
    throw new Error(`Firestore get failed (HTTP ${resp.status})`);
  }
  const doc = await resp.json();
  return { id: doc.name.split("/").pop(), ...fromFirestoreFields(doc.fields) };
}

export async function deleteDocument(docPath) {
  const token = await getAccessToken();
  if (!token) throw new Error("Firestore access token unavailable in this environment.");
  const url = `${dbBaseUrl()}/${docPath}`;
  const resp = await fetch(url, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(8000),
  });
  if (!resp.ok && resp.status !== 404) {
    throw new Error(`Firestore delete failed (HTTP ${resp.status})`);
  }
  return true;
}
