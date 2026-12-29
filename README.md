# AccessAI — AI-Powered Universal Visual Assistance System

An accessible, voice-first Android application designed to help visually impaired users understand visual information through voice interaction, camera capture, on-device OCR, AI scene understanding, contextual visual question answering (VQA), and text-to-speech (TTS).

Developed as a B.Tech IT capstone project for **Lenovo Bharat Cares**, aligned with **United Nations Sustainable Development Goal 10 – Reduced Inequalities**.

> **Responsible AI Disclaimer:** AccessAI is an assistive information tool—not a replacement for a white cane, guide dog, or professional mobility assistance. AI-generated descriptions can occasionally be incomplete or inaccurate and must not be relied upon for hazardous or safety-critical navigation (such as crossing roads or verifying medicine dosages).

---

## Features Implemented

1. **Accessible Home Screen (`HomeActivity`):** 7 large (`>= 60dp`), high-contrast actions, bottom push-to-talk **Tap to Speak** bar, **Repeat / Pause / Stop** audio controls, TalkBack focus/live-region support, and English, Hindi, and Marathi strings.
2. **Push-to-Talk Voice Interaction (`SpeechCommandManager`, `TtsManager`):** Supports *"Describe surroundings"*, *"Capture"*, *"Read text"*, *"Identify objects"*, *"Ask a question"*, *"Repeat"*, *"Stop"*, *"Help"*, and *"Go back"* (English + common Hindi/Marathi phrases), with TTS collision prevention and sentence-level pause/resume.
3. **Smart Camera (`CameraActivity` + `ImageProcessor`):** CameraX live preview & capture, Android Photo Picker gallery selection, EXIF orientation fix, aspect-preserving resize (`<= 1024 px`), JPEG `80%` compression in temporary cache, and earcon audio cues.
4. **AI Visual Understanding (FastAPI + Gemini / OpenRouter):**
   - Scene description with spatial positioning, people/activities, food/products, and chart/diagram explanations.
   - Object identification returning structured object lists + positions.
   - Modular `VisionProvider` interface (`GeminiVisionProvider` primary, `OpenRouterVisionProvider` optional fallback).
5. **Smart Text Reader (`OcrActivity` + `MlKitOcrManager`):** Offline on-device **Google ML Kit Text Recognition v2** for **Latin (English)** and **Devanagari (Hindi / Marathi)**, plus AI summarization (`/api/ocr/summarize`) and optional cloud OCR fallback (`/api/ocr/read`).
6. **Contextual Multi-Turn Visual Q&A (`VqaActivity`):** Keeps captured image + up to 6 conversation turns in context (`POST /api/visual/ask`), supporting both voice-dictated and typed follow-up questions.
7. **Accessibility Settings & Local History (`SettingsActivity`, `HistoryActivity`):**
   - **DataStore:** Language (`en`, `hi`, `mr`), speech rate (`0.7x`–`1.6x`), high-contrast dark mode, large text toggle, save-history toggle, and editable backend server URL with live `/api/health` test.
   - **Room Database:** Text-only history (original photos are never saved by default), with Read Aloud, individual delete, and Clear All.

---

## Tech Stack

- **Android:** Kotlin, XML Layouts + ViewBinding, MVVM (`StateFlow`), CameraX `1.6.2`, Android `SpeechRecognizer` & `TextToSpeech`, Google ML Kit Text Recognition v2 (`19.0.1` Latin / `16.0.0` Devanagari), Retrofit `2.11.0`, OkHttp `4.12.0`, DataStore `1.3.0`, Room `2.8.0` (KSP).
- **Backend:** Python `3.13`, FastAPI, Pydantic / `pydantic-settings`, Pillow, `google-genai`, `httpx`, `pytest`.
- **Deployment:** Docker + `render.yaml` Blueprint for Render free tier.

---

## Local Setup & Run

### 1. Backend (FastAPI)

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
Copy-Item .env.example .env
```

Edit `backend/.env` locally and set your free [Google AI Studio](https://aistudio.google.com/) key:
```text
AI_PROVIDER=gemini
GEMINI_API_KEY=your_key_here
GEMINI_MODEL=gemini-3.1-flash-lite
```

Run tests and start the server:
```powershell
pytest -v
uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```
- Health check: `http://127.0.0.1:8000/api/health`
- Interactive Swagger UI: `http://127.0.0.1:8000/docs`

### 2. Android App

1. Open `android/` in Android Studio (ensure `android/local.properties` sets `sdk.dir`), or build from CLI:
   ```powershell
   cd android
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
2. Install `android/app/build/outputs/apk/debug/app-debug.apk` on your Android 8.0+ phone.
3. In **Settings → Backend Server URL**, enter your deployed Render HTTPS URL (default: `https://accessai-sakshi-backend.onrender.com/`).

---

## Deploying Backend to Render (Free Tier)

1. Push this repository to GitHub.
2. In [Render](https://render.com/), choose **New → Blueprint** and select this repository (`render.yaml` is at the root).
3. In Render's environment variables dashboard, set `GEMINI_API_KEY` (marked `sync: false` in `render.yaml` so secrets are never committed).
4. Wait for deploy, verify `https://<your-app>.onrender.com/api/health`, and paste that HTTPS URL into **Settings → Backend Server URL** inside the AccessAI app.
   *(Note: Render free tier spins down after 15 minutes of inactivity; the first request after idle takes ~50–60s to wake up.)*

---

## API Endpoints

| Method | Endpoint | Purpose |
| :--- | :--- | :--- |
| `GET` | `/api/health` | Service status, active provider/model, and `ai_configured` boolean |
| `POST` | `/api/visual/describe` | Scene description (`image`, `language`) |
| `POST` | `/api/visual/objects` | Structured object list + approximate positions (`image`, `language`) |
| `POST` | `/api/visual/ask` | Contextual VQA (`image`, `question`, `history` JSON, `language`) |
| `POST` | `/api/visual/currency` | Indian Rupee note identifier (`₹10`–`₹500`, anti-guessing safety prompt) |
| `POST` | `/api/agent/assist` | Agentic AI multi-tool planner (`check_image_quality` + vision tools + trace) |
| `POST` | `/api/ocr/read` | Optional cloud VLM OCR fallback (`image`, `language`) |
| `POST` | `/api/ocr/summarize` | Concise spoken summary of extracted text (`text`, `language`) |

---

## Documentation

- [System Architecture & Viva Decisions](docs/architecture.md)
- [Testing Log & Evaluation Matrix](docs/testing.md)
