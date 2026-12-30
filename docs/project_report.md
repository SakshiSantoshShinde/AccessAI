# AccessAI — AI-Powered Universal Visual Assistance System
**Short Capstone Project Report**

- **Program:** B.Tech Information Technology Capstone Project — **Lenovo Bharat Cares**
- **SDG Alignment:** United Nations **SDG 10 – Reduced Inequalities**
- **Source Repository:** `https://github.com/SakshiSantoshShinde/AccessAI`
- **Deployed Backend (HTTPS):** `https://accessai-sakshi-backend.onrender.com/`

---

## 1. Abstract
**AccessAI** is a voice-first, accessible Android application designed to help visually impaired users understand physical surroundings, read printed text, identify Indian currency notes, ask contextual follow-up questions about images, and place direct emergency calls. Built with a **hybrid edge-and-cloud architecture** (Kotlin MVVM on Android + Python FastAPI with Google Gemini on Render), AccessAI combines offline reliability, multilingual support (**English, Hindi, Marathi**), strong API security, and privacy-first local storage at zero subscription cost.

---

## 2. Problem Statement & Background
Visually impaired individuals face constant informational barriers when navigating indoor spaces, reading printed notices, books, or medicine labels, handling Indian currency, and interpreting visual scenes. Existing tools often:
- Depend heavily on visual screens and small touch buttons instead of hands-free voice control.
- Solve only a single task (e.g., plain English OCR without scene understanding or follow-up Q&A).
- Lack Indian regional language support (**Hindi** and **Marathi**) or reliable TalkBack accessibility.
- Require paid subscriptions or expose user photos and API keys insecurely.

---

## 3. Objectives
1. Provide a **voice-first, TalkBack-compatible** Android interface usable without relying on sight.
2. Deliver real-time **AI scene understanding, object localization, and multi-turn Visual Q&A (VQA)**.
3. Support **offline on-device OCR** for English (`Latin`) and Hindi/Marathi (`Devanagari`) printed text, with optional AI summarization.
4. Safely identify **Indian Rupee currency notes (`₹10`–`₹500`)** without guessing on unclear/folded photos.
5. Include hands-free **flashlight**, **volume-button capture**, and **direct emergency caregiver calling**.
6. Ensure **privacy and Responsible AI**: never store original photos permanently and keep API keys strictly on the backend.

---

## 4. Proposed Solution & System Architecture
AccessAI splits work cleanly between the **Android client (Edge)** and a **stateless FastAPI server (Cloud)**:

```text
Android App (Kotlin + XML + MVVM) ──HTTPS Multipart JPEG──▶ FastAPI Backend (Render) ──▶ Google Gemini VLM
   ├── Hands-Free Voice (SpeechRecognizer + TtsManager)        ├── Image Validation & EXIF Prep (Pillow)
   ├── CameraX + Torch + Volume Shutter                        ├── Anti-Hallucination & en/hi/mr Prompts
   ├── Offline OCR (ML Kit v2 Latin & Devanagari)              ├── Modular VisionProvider (Gemini / OpenRouter)
   ├── Local History (Room DB) & Settings (DataStore)          └── Agentic Quality-Check Loop (/api/agent/assist)
   └── Direct Emergency Call (ACTION_CALL)
```

- **Why Hybrid Architecture?** Running OCR, TTS, speech commands, history, and emergency calls on the phone ensures offline availability and zero latency, while offloading heavy multimodal VLM inference to FastAPI keeps `GEMINI_API_KEY` hidden on Render (never inside the APK).

---

## 5. Technology Stack

| Layer | Technologies Used |
| :--- | :--- |
| **Android Frontend** | Kotlin, XML Layouts, ViewBinding, MVVM (`ViewModel` + `StateFlow`), Coroutines |
| **Camera & Image Prep** | Jetpack CameraX (`1.6.2`), `ExifInterface`, Android Photo Picker, `ImageProcessor` (`<= 1024px` JPEG) |
| **Voice & Accessibility** | Android `SpeechRecognizer`, `TextToSpeech`, `AudioManager`, `ToneGenerator`, TalkBack APIs |
| **On-Device OCR** | Google ML Kit Text Recognition v2 (Latin `19.0.1` + Devanagari `16.0.0`) |
| **Local Storage** | Jetpack Room Database (`2.8.0`, KSP) for text history; DataStore (`1.3.0`) for preferences |
| **Networking** | Retrofit (`2.11.0`), OkHttp (`4.12.0`), Gson, HTTPS-only `network_security_config.xml` |
| **Backend & AI** | Python `3.13`, FastAPI, Uvicorn, Pydantic, Pillow, `google-genai` (`gemini-3.1-flash-lite`) |
| **Deployment & VCS** | Render Free Tier (`render.yaml`), Docker (`python:3.13-slim`), Git & GitHub |

---

## 6. Key Implemented Features
1. **Hands-Free Voice Control & Spoken Feedback:** Continuous listening (`SpeechCommandManager`) that automatically pauses while `TtsManager` speaks (avoiding mic-speaker echo) and supports English, Hindi, and Marathi commands plus sentence-level **Repeat / Pause / Stop**.
2. **Smart Camera & Accessible Controls:** Live CameraX capture triggered by voice (`"Capture"`), physical **Volume Up/Down buttons**, or touch; includes **Flashlight** toggle and gallery image selection.
3. **Describe & Ask AI (Scene Understanding + VQA):** Explains surroundings, spatial positions (`left/center/right`), people, products, and charts (`/api/visual/describe`), then supports multi-turn follow-up questions (`/api/visual/ask`) keeping up to 6 turns in context.
4. **Identify Objects:** Detects visible items and their positions in structured JSON (`/api/visual/objects`).
5. **Smart Text Reader (OCR):** Extracts English and Hindi/Marathi text **offline** via ML Kit v2, reads it aloud, and provides AI summarization (`/api/ocr/summarize`) plus Cloud OCR fallback (`/api/ocr/read`).
6. **Indian Currency Identifier:** Identifies `₹10`–`₹500` notes (`/api/visual/currency`) and explicitly reports `"uncertain"` when notes are folded, dark, or blurred.
7. **Direct Emergency Call:** Places an immediate `ACTION_CALL` to a saved caregiver contact via touch or `"Emergency call"` voice command (with `ACTION_DIAL` fallback if permission is denied).
8. **Privacy-First History & Settings:** Room saves text-only results (no photos stored); DataStore manages language, speech rate (`0.7x–1.6x`), high-contrast dark mode, large text, and backend server URL (`/api/health` test).

---

## 7. Security, Privacy & Responsible AI
- **Secret Isolation:** `GEMINI_API_KEY` stays solely in Render environment variables (`sync: false`); HTTPS-only traffic is enforced (`cleartextTrafficPermitted="false"`).
- **Zero Photo Retention:** Captured photos exist only temporarily in Android `cacheDir` and are processed purely in server memory on FastAPI without disk storage.
- **Safety Guardrails:** System prompts forbid guessing unreadable medicine labels, traffic safety, or unclear currency notes. AccessAI is strictly positioned as an assistive tool, not a substitute for a white cane, guide dog, or professional aid.

---

## 8. Testing & Verification
- **Backend (`pytest -v`):** **19/19 tests passed** covering `/api/health`, empty/corrupt image rejection (`400`), missing-key handling (`503`), VQA history parsing, mocked AI provider flows, `429`/`401` error mapping, Pillow image quality metrics, and currency parsing.
- **Android (`gradlew.bat testDebugUnitTest assembleDebug`):** **7 unit test suites passing** (`VoiceCommandParserTest`, `MlKitOcrSelectorTest`, `VisionRepositoryTest`, `SettingsDataStoreTest`, `HomeViewModelTest`, `CameraViewModelTest`, `VqaViewModelTest`) and Debug APK compiled cleanly.
- **Device Testing:** Installed and verified on a physical Android device (**Motorola Edge 60 Fusion**) connected to the live Render HTTPS backend.

---

## 9. Limitations & Future Scope
- **Limitations:** Cloud AI modes require internet and depend on Gemini free-tier limits/Render free-tier cold starts; currency mode checks denomination visually and does not detect counterfeit notes.
- **Future Scope:** On-device quantized small VLMs for offline scene description, real-time obstacle/distance alerts, barcode/medicine expiry verification, and smart-glasses audio integration.
