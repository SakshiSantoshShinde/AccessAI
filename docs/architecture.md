# AccessAI Architecture

## 1. High-Level Hybrid Architecture

AccessAI separates **edge accessibility & offline processing** (Android) from **AI inference & secret management** (FastAPI):

```text
Visually Impaired User (Voice / Touch / TalkBack)
        │
        ▼
Android App (Kotlin + XML + ViewBinding + MVVM)
  ├── UI Screens
  │     ├── HomeActivity      (7 accessible actions, Repeat/Pause/Stop, Push-to-Talk)
  │     ├── CameraActivity    (CameraX capture, Photo Picker, spoken cues, VLM routing)
  │     ├── OcrActivity       (Offline ML Kit Latin+Devanagari, AI summarize, cloud fallback)
  │     ├── VqaActivity       (Persistent image + 6-turn follow-up Q&A via voice or text)
  │     ├── HistoryActivity   (Room text-only history: Read Aloud, delete, Clear All)
  │     └── SettingsActivity  (DataStore: en/hi/mr, speech rate, contrast, large text, URL)
  ├── Voice Layer             (SpeechCommandManager, VoiceCommandParser, TtsManager, AudioCueHelper)
  ├── Image Layer             (ImageProcessor: EXIF rotation, <= 1024px, JPEG 80% temp cache)
  ├── OCR Layer               (MlKitOcrManager: on-device Latin + Devanagari script selection)
  └── Data Layer              (VisionRepository + Retrofit/OkHttp, SettingsDataStore, Room)
        │
        │  HTTPS REST + Multipart JPEG (never stores API keys in APK)
        ▼
FastAPI Backend (Python 3.13)
  ├── Validation & Preprocessing  (image_service.py: Pillow verify, EXIF transpose, in-memory JPEG)
  ├── Safety & Language Prompts   (prompts.py: concise TTS rules, en/hi/mr, honest uncertainty)
  └── Modular AI Layer            (VisionProvider interface)
        ├── Primary:  GeminiVisionProvider (google-genai SDK)
        └── Fallback: OpenRouterVisionProvider (httpx, OpenAI-compatible :free VLMs)
```

## 2. Key Architectural Decisions (Viva Reference)

1. **Why XML + MVVM instead of Jetpack Compose?**
   XML layouts with ViewBinding are straightforward to inspect and maintain, while MVVM (`StateFlow` + `ViewModel`) decouples business/UI state from Android lifecycle events and enables fast JVM unit tests.
2. **Why a separate FastAPI backend instead of calling Gemini directly from Android?**
   Shipping an API key inside an Android APK exposes it to reverse engineering. FastAPI keeps all secrets inside server environment variables, validates and resizes images before spending tokens, and lets us switch AI providers without updating the APK.
3. **Why Hybrid On-Device OCR + Cloud VLM?**
   Google ML Kit Text Recognition v2 runs offline, supports both Latin (English) and Devanagari (Hindi/Marathi) scripts, and reads printed text verbatim with lower hallucination risk. Cloud VLMs handle open-ended scene understanding, spatial relationships, charts, and multi-turn visual Q&A.
4. **Why no custom model training?**
   Pretrained Vision-Language Models and ML Kit v2 outperform small custom-trained models for a universal assistant and keep the project focused on reliable accessibility engineering.
5. **How does Agentic Smart Assist work at \$0 cost?**
   `POST /api/agent/assist` uses native Gemini tool calling (`max_steps = 3`) with a local Pillow `check_image_quality` tool (brightness, contrast, sharpness) plus modular vision tools (`read_visible_text`, `detect_objects_layout`, `identify_indian_currency`, `summarize_for_speech`), returning a live `agent_steps` reasoning trace alongside the final spoken response.
6. **Why stateless VQA (`history` JSON sent per request)?**
   Render's free tier has an ephemeral filesystem and spins down after inactivity. Sending the last 6 Q&A turns from Android keeps the backend 100% stateless and scalable.
6. **Privacy & Responsible AI by design:**
   - Uploaded images exist only in memory during the backend request and are never written to disk.
   - Room history stores text outputs only—never original camera photos by default.
   - Prompts explicitly instruct the VLM to state uncertainty rather than guess unreadable text, medicine dosages, or traffic hazards.
