# AccessAI — AI-Powered Universal Visual Assistance System

An accessible, voice-first Android application designed to help visually impaired users understand visual information through voice interaction, camera capture, on-device OCR, AI scene understanding, visual question answering (VQA), and text-to-speech (TTS).

Developed as a B.Tech IT capstone project for **Lenovo Bharat Cares**, aligned with **United Nations SDG 10 – Reduced Inequalities**.

> **Responsible AI Disclaimer:** AccessAI is an assistive information tool, not a replacement for a white cane, guide dog, or professional mobility assistance. AI-generated descriptions can be incomplete or inaccurate and should not be relied upon for hazardous or safety-critical navigation (such as crossing roads or verifying medicine dosages).

## Project Status

- **Current Phase:** Phase 5 – On-Device ML Kit OCR & Contextual Visual Q&A Complete
- **Completed:**
  - Phase 1: Project structure, FastAPI backend skeleton, Android MVVM skeleton, accessible Home Screen (English/Hindi/Marathi).
  - Phase 2: `TtsManager`, `SpeechCommandManager` + `VoiceCommandParser` (English/Hindi/Marathi), `AudioCueHelper`, `ImageProcessor` (EXIF fix, <= 1024px resize), accessible `CameraActivity`.
  - Phase 3: Full FastAPI REST endpoints, Pillow in-memory validation/preprocessing, Android Retrofit/OkHttp + `VisionRepository`, network security config.
  - Phase 4: Modular `VisionProvider` interface, accessibility-first safety-aware prompts (`en`/`hi`/`mr`), real **Google Gemini API** provider (`google-genai` SDK), optional **OpenRouter** fallback provider, `latency_ms` tracking, automatic capture-to-AI-to-TTS MVP loop.
  - Phase 5: On-device **Google ML Kit Text Recognition v2** (`Latin` + `Devanagari` offline), `OcrActivity` (Auto/English/Hindi-Marathi script modes, TTS playback, AI summarization, optional cloud OCR fallback), and `VqaActivity` (contextual multi-turn voice/text follow-up Q&A with 6-turn history).
- **Upcoming:**
  - Phase 6: Accessibility settings (DataStore), history (Room), full TalkBack polish
  - Phase 7: Testing, Render deployment, APK build, and final documentation

## Architecture Overview

- **`android/`** — Kotlin + XML + MVVM Android app (CameraX, SpeechRecognizer, TextToSpeech, ML Kit v2, Retrofit, DataStore, Room)
- **`backend/`** — Python + FastAPI backend (image validation/preprocessing, modular AI provider layer, API key protection)
- **`docs/`** — Architecture notes (`architecture.md`) and test log (`testing.md`)

API keys live strictly on the backend inside `backend/.env` (never inside the Android APK).

## Quick Start (Phase 1)

### Android
1. Open `android/` in Android Studio (ensure `android/local.properties` points `sdk.dir` to your Android SDK).
2. Let Gradle sync (AGP `9.2.1`, Gradle `9.4.1`, JDK `21`, `compileSdk = 36`).
3. Run the `app` configuration on an emulator or physical Android device (Android 8.0 / API 26+).

### Backend
```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
Copy-Item .env.example .env
uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```
Open `http://localhost:8000/api/health` or `http://localhost:8000/docs` in your browser.
