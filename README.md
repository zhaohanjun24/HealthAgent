# HealthAgent

An Android health-monitoring chatbot that pairs with a remote AI agent to provide real-time medical guidance, fall detection, emergency response automation, and daily health analysis.

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Prerequisites](#prerequisites)
- [Setup & Configuration](#setup--configuration)
- [Building & Running](#building--running)
- [API Endpoints](#api-endpoints)
- [Permissions](#permissions)
- [Database Schema](#database-schema)

## Overview

HealthAgent is a Kotlin/Jetpack Compose Android application that acts as a conversational health assistant. Users can communicate with an AI agent via text or voice, log symptoms, manage a medical profile, and designate emergency contacts. A background service continuously monitors the device's gyroscope; if a fall or sudden impact is detected the app automatically:

1. Sends the event to the AI agent for real-time supportive guidance (text + audio).
2. Notifies emergency contacts via SMS with incident details, location, and time.
3. Sends an incident report to a preset email address.
4. Displays the patient's Medical ID on the lock screen so first responders can read it without unlocking the phone.
5. Launches the full chat interface over the lock screen so the patient can continue interacting.

## Features

| Feature | Description |
|---|---|
| **AI Chat** | Send text or voice messages to a remote LLM agent; responses are displayed in chat and spoken aloud via server-side TTS. |
| **Voice Input** | Records 16 kHz mono WAV audio, sends it to `/api/voice`, and displays both transcription and reply. |
| **Server-side TTS** | Agent replies are synthesized on the server (`/api/tts`) with emotion-aware speed and temperature parameters, then streamed back and played through `MediaPlayer`. |
| **Fall Detection** | A foreground `GyroscopeService` monitors rotational acceleration. When the combined magnitude across all three axes exceeds 1 rad/s, it triggers the emergency flow. |
| **Emergency SMS** | Automatically sends a detailed SMS to all saved emergency contacts including incident type, patient name, location, and time. |
| **Email Incident Report** | Composes and sends a structured incident report to a configured email address. |
| **Lock-Screen Access** | During an emergency the activity launches over the lock screen (`showWhenLocked`, `turnScreenOn`) with a full-screen intent notification, and a persistent Medical ID notification stays visible. |
| **Medical ID Notification** | A high-priority, always-visible notification displays the patient's age, sex, blood type, conditions, medications, allergies, physician, and insurance — readable without unlocking the device. |
| **Medical Profile** | Collects and stores identity, physical stats, medical history, care team info, and an emergency report email. |
| **Symptom Journal** | Log symptoms with severity (0–10), duration, body area, and notes. Symptoms can be marked as resolved or deleted. |
| **Emergency Contacts** | Manage a list of contacts (name, phone, relationship) who are auto-notified during emergencies. |
| **Daily Analysis** | A `WorkManager` job runs once per day, asking the agent to review the last 10 days of conversation and surface any relevant health conclusions or suggestions. |
| **Boot Persistence** | A `BootReceiver` restarts the gyroscope monitoring service after device reboot. |

## Architecture

The app follows an **MVVM** (Model-View-ViewModel) pattern with a clear separation of concerns:

```
UI (Compose Screens)
  └── ViewModels (state holders, business logic)
        └── Repositories (ChatRepository, UserRepository)
              ├── Room DAOs (local persistence)
              ├── DataStore (lightweight preferences)
              └── Retrofit ApiService (remote AI agent)
```

**Key architectural decisions:**

- **Room** for structured local data (messages, profiles, contacts, symptoms) with explicit migrations.
- **DataStore Preferences** for lightweight key-value state (login status, session ID, feature flags).
- **Retrofit + OkHttp** for all network communication with the AI agent server.
- **Foreground Service** (`GyroscopeService`) to ensure continuous sensor monitoring that survives background process killing.
- **WorkManager** for the daily analysis job, which survives app restarts and respects battery optimization.
- **Coroutines + Flow** for asynchronous operations and reactive UI updates.

## Project Structure

```
app/src/main/
├── AndroidManifest.xml
├── java/com/example/healthagent/
│   ├── MainActivity.kt                    # Entry point, permissions, lock-screen flags
│   ├── data/
│   │   ├── local/
│   │   │   ├── AppDatabase.kt             # Room DB (v4) with migrations
│   │   │   ├── MessageDao.kt
│   │   │   ├── UserProfileDao.kt
│   │   │   ├── EmergencyContactDao.kt
│   │   │   └── SymptomDao.kt
│   │   ├── model/
│   │   │   ├── Message.kt                 # Chat message entity
│   │   │   ├── UserProfile.kt             # Patient medical profile entity
│   │   │   ├── EmergencyContact.kt        # Contact entity
│   │   │   └── Symptom.kt                 # Symptom journal entity
│   │   ├── remote/
│   │   │   ├── ApiModels.kt               # ChatRequest, ChatResponse, TtsRequest, etc.
│   │   │   ├── ApiService.kt              # Retrofit interface
│   │   │   └── RetrofitInstance.kt         # Singleton HTTP client
│   │   └── repository/
│   │       ├── ChatRepository.kt           # Message CRUD + API calls with history
│   │       └── UserRepository.kt           # Profile, contacts, symptoms, DataStore
│   ├── receiver/
│   │   └── BootReceiver.kt                # Restarts GyroscopeService on boot
│   ├── service/
│   │   └── GyroscopeService.kt            # Foreground service: fall detection + emergency flow
│   ├── ui/
│   │   ├── navigation/
│   │   │   └── AppNavigation.kt           # NavHost with all routes
│   │   ├── screen/
│   │   │   ├── SplashScreen.kt            # Login-state check
│   │   │   ├── RegisterScreen.kt          # Account creation
│   │   │   ├── ChatScreen.kt              # Main chat interface
│   │   │   ├── MedicalProfileScreen.kt    # Patient profile editor
│   │   │   ├── EmergencyContactsScreen.kt # Contact management
│   │   │   └── SymptomLogScreen.kt        # Symptom journal
│   │   ├── theme/                         # Material3 theming
│   │   └── viewmodel/
│   │       ├── AuthViewModel.kt
│   │       ├── ChatViewModel.kt
│   │       ├── MedicalProfileViewModel.kt
│   │       ├── EmergencyContactsViewModel.kt
│   │       └── SymptomViewModel.kt
│   ├── util/
│   │   ├── AudioRecorder.kt              # 16 kHz WAV recorder
│   │   ├── LocationHelper.kt             # Fused location provider
│   │   └── SmsHelper.kt                  # Multi-part SMS sender
│   └── worker/
│       └── DailyAnalysisWorker.kt         # Periodic health review prompt
└── res/
    ├── xml/
    │   └── network_security_config.xml    # Cleartext traffic for LAN dev
    └── ...
```

## Prerequisites

- **Android Studio** Ladybug (2024.2+) or newer
- **JDK 11**
- **Android SDK** with compileSdk 36 (Android 16 preview) and minSdk 26 (Android 8.0)
- **AI Agent server** running at a reachable network address (see [API Endpoints](#api-endpoints))

## Setup & Configuration

1. **Clone the repository** and open it in Android Studio.

2. **Set the agent server URL.** Edit `RetrofitInstance.kt` and replace the `BASE_URL` with your server's address:

   ```kotlin
   // app/src/main/java/com/example/healthagent/data/remote/RetrofitInstance.kt
   private const val BASE_URL = "http://<YOUR_SERVER_IP>:5000/"
   ```

   - If running the server on the same machine as the Android emulator, use `http://10.0.2.2:5000/`.
   - If running on a physical device on the same LAN or Tailscale VPN, use the server's LAN/Tailscale IP.

3. **Network security.** The app is pre-configured to allow cleartext HTTP traffic via `network_security_config.xml`. For production, switch to HTTPS and update accordingly.

4. **Sync Gradle** — Android Studio should automatically resolve all dependencies from the version catalog (`gradle/libs.versions.toml`).

## Building & Running

```bash
# From the project root:
./gradlew assembleDebug

# Install on a connected device/emulator:
./gradlew installDebug
```

Or simply click **Run** in Android Studio.

**First launch flow:**

1. **Register** — enter a name and email.
2. **Medical Profile** — fill in patient details (or skip).
3. **Chat** — start conversing with the AI health assistant.

The gyroscope monitoring service starts automatically. Emergency contacts and symptom logging are accessible from the chat screen's top bar.

## API Endpoints

The app communicates with a Python-based AI agent server. All endpoints are relative to the configured `BASE_URL`.

| Method | Endpoint | Content-Type | Description |
|--------|----------|-------------|-------------|
| `POST` | `/api/chat` | `application/json` | Send a text message with conversation history. Request body: `{ "message": "...", "history": [...] }`. Returns `{ "reply", "emotion", "tts_speed", "tts_temp" }`. |
| `POST` | `/api/voice` | `multipart/form-data` | Send a WAV audio file (field name: `audio`). Returns the same response shape as `/api/chat` plus a `transcript` field. |
| `POST` | `/api/tts` | `application/json` | Request text-to-speech synthesis. Body: `{ "text", "voice_id", "speed", "temp" }`. Returns raw audio bytes. |
| `GET`  | `/api/voices` | — | List available TTS voices. Returns `[{ "id", "name", "gender", "accent", "desc" }]`. |

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Communicate with the AI agent server |
| `RECORD_AUDIO` | Voice message recording |
| `SEND_SMS` | Notify emergency contacts during a fall event |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Include location in emergency alerts |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Keep gyroscope monitoring alive |
| `RECEIVE_BOOT_COMPLETED` | Restart monitoring after device reboot |
| `VIBRATE` | Haptic feedback on fall alert notifications |
| `POST_NOTIFICATIONS` | Display notifications (required on Android 13+) |
| `CALL_PHONE` | Dial emergency services |
| `USE_FULL_SCREEN_INTENT` | Show alert activity over the lock screen |

## Database Schema

Room database `health_agent_db` — version 4.

| Table | Key Columns |
|---|---|
| `messages` | `id`, `content`, `role` (USER/AGENT), `type`, `timestamp`, `sessionId`, `emotion` |
| `user_profile` | `id` (singleton), `name`, `preferredName`, `dateOfBirth`, `age`, `sex`, `weight`, `height`, `bloodType`, `conditions`, `medications`, `allergies`, `primaryPhysician`, `insuranceInfo`, `emergencyEmail`, `notes` |
| `emergency_contacts` | `id`, `name`, `phone`, `relationship` |
| `symptoms` | `id`, `name`, `severity` (0–10), `duration`, `bodyArea`, `notes`, `timestamp`, `status` (active/resolved) |

**Migrations:** 1→2 (profile fields + symptoms table), 2→3 (message emotion), 3→4 (emergency email).
