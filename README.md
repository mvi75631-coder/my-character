# My Character

Offline character roleplay AI chat app for **Android** and **Windows**, powered locally by embedded **llama.cpp** (`GGUF` models) with zero cloud dependencies after model download.

## Features

- **100% Offline Inference**: Runs Qwen3.5 GGUF models directly inside the app via embedded `llama.cpp` — no Ollama, LM Studio, or external server required.
- **Model Selection & In-App Installer**:
  - **Qwen3.5 0.8B (Q4_K_M)** — 508 MiB (0.53 GB)
  - **Qwen3.5 2B (Q4_K_M)** — 1.19 GiB (1.28 GB) *(default balanced preset)*
  - **Qwen3.5 4B (IQ4_XS)** — 2.31 GiB (2.48 GB)
  - **Qwen3.5 4B (Q4_K_M)** — 2.55 GiB (2.74 GB)
- **Character & Multi-Persona System**:
  - Create custom AI characters with name, avatar, background/persona prompt, and opening message.
  - Manage multiple user personas (**My Personas**) with avatars and assign personas per chat or globally.
  - Persistent character prompt + active user persona injected into every conversation (`16K` / `32K` context window).
- **Rich Local Chat Experience**:
  - Token-by-token streaming replies with KV-cache prefix reuse and third-person narration formatting.
  - Edit or delete individual messages, regenerate the last assistant response, and send an empty message to prompt continuation.
  - Multiple separate chat sessions per character, draft persistence across restarts, and local-only storage.

## Project Structure

- `shared/` — Kotlin Multiplatform shared UI (Compose Multiplatform), state management, local storage, and `llama.cpp` bindings.
- `androidApp/` — Android application target.
- `desktopApp/` — Windows desktop application target + WinForms installer (`desktopApp/installer/MyCharacterSetup.cs`).

## Build & Test

### Run unit tests
```powershell
.\gradlew.bat :shared:jvmTest
```

### Build Android APK (release)
```powershell
.\gradlew.bat :androidApp:assembleRelease
```

### Run Windows Desktop app
```powershell
.\gradlew.bat :desktopApp:run
```

## Privacy & Offline Storage

After downloading your chosen GGUF model inside the app, all characters, personas, and chat logs stay strictly on your local device.
