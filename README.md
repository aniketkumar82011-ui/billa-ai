# BILLA — Personal AI Assistant (Android + Render Backend)

**BILLA** is a dark cyan, voice-first Android personal AI assistant built with **Kotlin + Jetpack Compose + Material 3**, paired with a **zero-dependency Node.js 22 backend** ready for **1-click deployment on Render** (with `render.yaml`) or Google Cloud Run.

---

## Deploy Backend on Render (Free — Set `GEMINI_API_KEY` Safely!)

No ZIP files needed — all files are pushed cleanly to GitHub!

1. Open [Render Dashboard](https://dashboard.render.com/) and sign in with GitHub.
2. Click **New + → Blueprint** (or **Web Service**).
3. Select this repository: **`aniketkumar82011-ui/billa-ai`**.
4. Render automatically reads **`render.yaml`** (`rootDir: backend`, `runtime: node`, `startCommand: npm start`, `healthCheckPath: /health`).
5. When Render asks for environment variables:
   - **`GEMINI_API_KEY`** → paste your key from [Google AI Studio](https://aistudio.google.com/apikey) *(stored encrypted by Render — never inside the APK or GitHub!)*
   - *(Optional)* **`GNEWS_API_KEY`** → for live GNews headlines.
6. Click **Apply / Deploy**. In ~1 minute, Render gives you a live HTTPS URL like `https://billa-ai-backend.onrender.com`.
7. Open the **BILLA** Android app → **Settings → Backend Endpoint** → paste your Render HTTPS URL → tap **Save & Test Connection**.
   *(No APK rebuild needed! **Gemini AI Brain** and **AI Image Studio** turn green immediately.)*

---

## Repository Structure (Raw Files — No ZIP)

```
billa-ai/
├── render.yaml                   # Render 1-click Blueprint deployment config
├── app/                          # Android Kotlin + Jetpack Compose project (com.billa.ai)
│   ├── src/main/java/com/billa/ai/
│   │   ├── BillaAiApplication.kt
│   │   ├── MainActivity.kt       # Navigation + dark Snackbar + Google Voice dialog fallback
│   │   ├── automation/           # Phone control, Torch, Battery, Camera, Maps, Timer, Dialer, Accessibility & Notification services
│   │   ├── data/                 # Models, LocalStore, OkHttp ApiClient, FirebaseRepository
│   │   ├── voice/                # Hindi/English SpeechRecognizer (code 11 auto-retry) + TTS
│   │   └── ui/                   # BillaOrb, Home, Studios, Tools & Quick Controls, Settings
│   └── google-services.json      # Real Firebase Android config for com.billa.ai (total-kit-g3zd3)
├── backend/                      # Zero-dependency Node.js 22 API (Render + Cloud Run ready)
│   ├── package.json
│   └── src/
│       ├── server.js
│       ├── config.js
│       └── services/             # Gemini REST, Firebase JWT RS256 verify, Firestore REST, Weather, YouTube oEmbed, Math
├── firestore.rules               # Audited owner-only Firestore security rules (4/5)
└── docs/android-build.yml        # GitHub Actions APK build workflow template
```

---

## What Works Immediately in BILLA v1.0.0
- **BILLA Orb UI & Hindi/English/Hinglish Voice** (inline Mic + Google Voice System Dialog fallback + TTS)
- **Smart Offline Brain** (greetings, time/date, inline math, voice memory & task capture)
- **Quick Controls Center** (Torch ON/OFF, Battery level, Camera, Maps, Wi-Fi, Bluetooth, Vol+/Vol-, Scroll↓)
- **Apps & Actions** (YouTube open/search, Instagram, Gmail, Chrome/Google search, WhatsApp, Dialer, Alarm, Timer)
- **Live Open-Meteo Weather**, **YouTube oEmbed Metadata**, **Calculator & Unit Converter**, **Notes & To-Do Tasks**
- **Firebase Auth** (Anonymous Sign-In enabled on `total-kit-g3zd3`)
- **Live Gemini AI Chat, Search Grounding, Image Studio, Video Blueprints, YouTube/Instagram/Email AI** — turn green automatically once `GEMINI_API_KEY` is added on Render!

---

## Building the APK
- **GitHub Actions (Automatic):** Download **`BILLA-debug-apk`** from the **Actions** tab → **Artifacts**.
- **Android Studio:** Open this repo folder → **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
