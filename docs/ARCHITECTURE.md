# Architecture

```mermaid
flowchart LR
  subgraph Phone["Android phone"]
    UI["Compose screens"] --> VM["ViewModels"] --> Repo["Repositories"]
    Repo --> Engine[":engine module<br/>rules + language model + link checks + fusion"]
    Repo --> Room[("Room<br/>sealed content")]
    Repo --> Alerts[("Official alert list")]
  end
  Repo -. "only with consent" .-> Server
  Repo -. "only with consent" .-> Pi["Raspberry Pi 5<br/>edge mode"]
  subgraph Server["FastAPI server, optional"]
    API["REST API"] --> PyEngine["Python engine"]
    API --> PG[("PostgreSQL")]
    API --> Adapters["Intelligence adapters"]
  end
  Alerts -. "daily, if switched on" .-> BNM["Bank Negara alert list<br/>copy by OpenSanctions"]
  Adapters --> BNM
  Adapters --> RDAP["Domain registry (RDAP)"]
  Shared["shared/detection.json + model.json"] --> Engine
  Shared --> PyEngine
```

## One engine, two languages

The rules, brand list, advice, thresholds and trained model live in `shared/`. The phone (Kotlin) and the server (Python) both read those files. `shared/parity.json` holds 164 inputs with the Python engine's outputs, and `ParityTest.kt` fails the Android build if Kotlin gives a different score, level, category, highlight or action.

## How a message becomes a score

1. **Clean.** Unicode is normalised, invisible characters are dropped and digit-for-letter swaps are undone. Every character keeps its original position, so highlights land on the user's own text.
2. **Rules.** 25 bilingual warning signs are matched sentence by sentence. "Never share your OTP" cancels the OTP sign. A bank name alone counts for nothing.
3. **Language model.** Logistic regression over word and character n-grams gives log-odds.
4. **Links.** Every address is parsed and inspected without opening it.
5. **Fusion.** A calibrated logistic layer turns the three into 0 to 100. Weights cannot be negative, so each part can be shown as "this added 40".
6. **Lists.** An official list match is handled apart from the model: status `confirmed`, score at least 90. User reports are `unverified` and can never push a score past High.

## Evidence has a status

| Status | Meaning | Source |
|---|---|---|
| `confirmed` | On an official or licensed list | Bank Negara list, configured feeds |
| `unverified` | Reported by users | Server reports |
| `suspicion` | A pattern or model output | The engine |
| `info` | Context, adds nothing to the score | The engine |

Only a list can produce `confirmed`. Tests enforce this on both sides.

## Android

- Kotlin, Jetpack Compose, Material 3, Navigation Compose, Hilt, Room, DataStore, WorkManager, Retrofit, CameraX, ML Kit (bundled, so it works offline), BiometricPrompt.
- MVVM with repositories. `:engine` is a plain Kotlin module with no Android dependency.
- Storage, encryption, settings and network calls sit behind interfaces, so repositories and ViewModels are tested without a device.

## Server

FastAPI, SQLAlchemy, Alembic, PostgreSQL. The API reference is generated at `/docs`. `EDGE_MODE=true` starts the analysis routes alone, with no database.

| Table | Holds | Notes |
|---|---|---|
| `users`, `user_preferences` | Account | Deleting a user cascades |
| `refresh_tokens`, `one_time_codes` | Sessions and emailed codes | Hashes only |
| `scan_records`, `scan_indicators` | Saved scans | Content encrypted, expiry date per row |
| `threat_intelligence` | Official and licensed lists | Always has a source |
| `community_reports` | User reports | Value encrypted, matched by keyed hash, one per person per item |
| `research_records` | Opt-in anonymous results | No user, content or time of day |
| `model_versions`, `model_evaluations` | Model provenance | Filled by `app.cli register-model` |
| `audit_logs` | Security events | Actor is a keyed hash, kept 90 days |

## Model abstraction

`LANGUAGE_MODEL=portable` (default) uses the shipped model. `transformer` loads a fine-tuned checkpoint. `LLM_PROVIDER` can add a local Ollama model or any OpenAI-compatible server for one job: rephrasing findings. It never sees the user's message and cannot change the score.

## Decisions made where the brief was open

| Question | Decision | Why |
|---|---|---|
| Where to analyse by default | On the phone | Private, instant, works offline, and the demo cannot fail on venue Wi-Fi |
| Colour for low risk | Blue, never green | Green reads as "safe", which the app must not promise |
| Saving scans | Off until the user saves or switches it on | Minimal data collection |
| Redirect chains | Shorteners are flagged, not followed | Following them needs an isolated sandbox, which this project does not have |
| Domain age | From the public registry through the server | Never contacts the suspicious site |
| Plain HTTP | Blocked in release, allowed in debug | Lets developers use a laptop or Pi on a LAN |
