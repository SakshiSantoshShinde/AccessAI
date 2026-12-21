# AccessAI — AI-Powered Universal Visual Assistance System

An accessible, voice-first Android application designed to help visually impaired users understand visual information through voice interaction, camera capture, on-device OCR, AI scene understanding, visual question answering (VQA), and text-to-speech (TTS).

Developed as a B.Tech IT capstone project for **Lenovo Bharat Cares**, aligned with **United Nations SDG 10 – Reduced Inequalities**.

> **Responsible AI Disclaimer:** AccessAI is an assistive information tool, not a replacement for a white cane, guide dog, or professional mobility assistance. AI-generated descriptions can be incomplete or inaccurate and should not be relied upon for hazardous or safety-critical navigation (such as crossing roads or verifying medicine dosages).

## Project Status

- **Current Phase:** Phase 6 – Accessibility Settings (DataStore), Local History (Room) & TalkBack Polish Complete
- **Completed:**
  - Phase 1: Project structure, FastAPI backend skeleton, Android MVVM skeleton, accessible Home Screen (English/Hindi/Marathi).
  - Phase 2: `TtsManager`, `SpeechCommandManager` + `VoiceCommandParser` (English/Hindi/Marathi), `AudioCueHelper`, `ImageProcessor`, accessible `CameraActivity`.
  - Phase 3: Full FastAPI REST endpoints, Pillow in-memory validation/preprocessing, Android Retrofit/OkHttp + `VisionRepository`, network security config.
  - Phase 4: Modular `VisionProvider` interface, safety-aware prompts (`en`/`hi`/`mr`), real **Google Gemini API** provider, optional **OpenRouter** fallback, automatic capture-to-AI-to-TTS MVP loop.
  - Phase 5: On-device **ML Kit OCR v2** (`Latin` + `Devanagari` offline), `OcrActivity`, and `VqaActivity` (contextual multi-turn Q&A).
  - Phase 6: `SettingsDataStore` (language, speech rate, high-contrast dark mode, large text, save-history toggle, editable backend URL), `AccessAiDatabase` + `HistoryRepository` (Room text-only history, individual delete & Clear All), `SettingsActivity`, `HistoryActivity`, and TalkBack startup overlap protection.
- **Upcoming:**
  - Phase 7: Final end-to-end testing, Render deployment, final APK build, and complete documentation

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
