# AccessAI Testing & Evaluation Log

> **Integrity Policy:** Automated tests listed below were executed directly in this repository and verified with passing exit codes. Physical-device, live-API, and TalkBack checks remain marked *Pending user device test* until executed on your target Android phone.

---

## 1. Automated Verification Summary

### Backend (`backend/.venv/Scripts/pytest.exe -v`)
- **Total:** `14 passed`
- **Covered modules:**
  - `tests/test_health.py` — `/api/health` and `/` return valid status without exposing secrets.
  - `tests/test_visual_api.py` — empty upload (`400`), corrupt bytes (`400`), valid image upload without key (`503 AI_NOT_CONFIGURED`), invalid VQA history JSON (`400`), valid VQA history (`503`), OCR summarize validation (`422`).
  - `tests/test_ai_providers.py` — missing-key guard (`503`), markdown JSON fence stripping + plain-text fallback for object lists, mocked `VisionProvider` latency/history passing, `429` rate-limit and `401` auth error mapping.

### Android (`android/gradlew.bat testDebugUnitTest assembleDebug`)
- **Unit test classes:**
  - `HomeViewModelTest` — initial welcome state and all 8 `HomeAction` state transitions.
  - `VoiceCommandParserTest` — English commands, Hindi/Marathi Devanagari commands (preserving `\p{M}` matras), unknown fallback, English + Devanagari sentence splitting.
  - `CameraViewModelTest` — mode selection, image prep metadata, permission denial.
  - `VisionRepositoryTest` — URL normalization, FastAPI `{detail, error_code}` parsing, `429`/`503` fallbacks.
  - `MlKitOcrSelectorTest` — Latin vs. Devanagari script selection and blank handling.
  - `VqaViewModelTest` — multi-turn appending, 6-turn history cap, conversation reset.
  - `SettingsDataStoreTest` — language normalization (`en`, `hi`, `mr`, fallback).
- **APK Build:** `android/app/build/outputs/apk/debug/app-debug.apk` compiles cleanly (`versionName = "1.0.0"`).

---

## 2. Physical-Device & Live Evaluation Checklist (Capstone Sign-Off)

Record your real device model, Android version, and measured results below during testing:

| Scenario | Test Input / Condition | Expected Behavior | Observed Result & Latency | Status |
| :--- | :--- | :--- | :--- | :--- |
| Welcome & Voice Flow | Open app → say *"Describe surroundings"* → *"Capture"* | Speaks welcome, opens camera, captures & reads scene | _Record latency (ms)_ | Pending user device test |
| Clear Indoor & Outdoor Scenes | Desk, kitchen, hallway, outdoor daytime | Accurate spatial layout, concise 2–4 sentences | | Pending user device test |
| Multiple Objects & Products | Table with 3–5 everyday/food items | Identifies items & left/center/right positions | | Pending user device test |
| Poor Lighting & Blurry Photo | Dim room / motion blur | States image is unclear instead of guessing | | Pending user device test |
| Offline Printed English OCR | Book/notice with Airplane Mode ON | Extracts text offline & reads aloud | | Pending user device test |
| Offline Hindi & Marathi OCR | Printed Devanagari notice/label | Extracts Devanagari accurately | | Pending user device test |
| Long Document Summarization | Multi-paragraph page → **Summarize with AI** | Short spoken summary preserving key facts | | Pending user device test |
| Charts & Diagrams | Bar/line chart photo → **Ask a Question** | Explains axes/trend accurately | | Pending user device test |
| Multi-Turn Follow-Up VQA | *"What is on the table?"* → *"What color is it?"* | Second answer uses first turn's context | | Pending user device test |
| Internet Disconnection | Wi-Fi/Data OFF during VLM call | Clear spoken network error; offline OCR still works | | Pending user device test |
| API Quota / `429` Error | Simulated or real rate-limit | Clear spoken rate-limit message, no crash | | Pending user device test |
| Camera / Mic Permission Denial | Deny permissions once | Clear spoken rationale + Gallery/touch fallback | | Pending user device test |
| Language & Speech Settings | Switch `en` / `hi` / `mr`, rate slider, high contrast | Persists via DataStore; warns if TTS pack missing | | Pending user device test |
| Room History & Privacy | Save result → **Read Aloud** → **Delete** / **Clear All** | Only text saved; deletion works cleanly | | Pending user device test |
| Full TalkBack Audit | Eyes-closed swipe through all 6 screens | Logical focus order, no silent buttons, no double speech | | Pending user device test |
