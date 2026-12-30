# Architecture

```mermaid
flowchart LR
  subgraph Phone["Android phone"]
    UI["Compose screens"] --> Repo["Repositories"]
    Guard["Live protection<br/>apps, Wi-Fi, settings, message notifications"] --> Engine
    Repo --> Engine[":engine module<br/>rules + language model + link checks + fusion"]
    Repo --> Room[("Room<br/>sealed content")]
    Repo --> Alerts[("Official lists")]
  end
  Repo -. "only if the server is chosen" .-> API
  subgraph Server["ScamShield server"]
    API["REST API"] --> PyEngine["Python engine"]
    API --> PG[("PostgreSQL<br/>lists, anonymous reports")]
  end
  API --> ScamAI["scam.ai<br/>text analysis, sandboxed browser"]
  API --> RDAP["Domain registry (RDAP)"]
  Alerts -. "daily" .-> Lists["Bank Negara + Securities Commission<br/>copies by OpenSanctions"]
  PG -. "daily" .-> Lists
  Shared["shared/detection.json + model.json"] --> Engine
  Shared --> PyEngine
```

## Where a check runs

The person picks one place, and every check runs there.

- **On this phone.** Nothing is sent. Links are read, never opened.
- **On the ScamShield server.** The phone sends the item and shows the answer. It analyses nothing itself. If the server does not answer, the app says so. For a message or a number it offers a check on the phone; for a link it does not. A Wi-Fi QR code holds a password, so it is always read on the phone.

Live protection always runs on the phone, whatever was picked.

## One engine, two languages

The rules, brand list, advice, thresholds and trained model live in `shared/`. The phone (Kotlin) and the server (Python) both read those files. `shared/parity.json` holds 324 inputs with the Python engine's outputs, and `ParityTest.kt` fails the Android build if Kotlin gives a different score, level, category, highlight or action.

## How a message becomes a score

1. **Clean.** Unicode is normalised, invisible characters are dropped and digit-for-letter swaps are undone. Every character keeps its original position, so highlights land on the user's own text.
2. **Rules.** 55 bilingual warning signs are matched sentence by sentence. "Never share your OTP" cancels the OTP sign. A bank name alone counts for nothing.
3. **Language model.** Logistic regression over word and character n-grams gives log-odds. It does not see links, only the words around them. This small model, `lr-ngram`, is the fallback: mmBERT takes its place wherever it can run (below).
4. **Links.** Every address is parsed and inspected without opening it.
5. **Fusion.** A calibrated logistic layer turns the three into 0 to 100. Weights cannot be negative, so each part can be shown as "this added 40".
6. **Official links.** When every link in a message really belongs to one brand, ordinary signs in such a notice stop counting: a courier may mention a parcel, a bank may mention an account. One sign that is never ordinary, such as asking for a code, a mobile number to call, or a second hidden address keeps them all.
7. **Words instead of a score.** A text in a language the model never learned, a number nobody has a record of, and an official short number get a sentence, not a number (`details.verdict`). An outside check that finds something brings the score back.
8. **Lists.** An official list match is handled apart from the model: status `confirmed`, score at least 90. User reports are `unverified`, show up only after three different phones reported the same item, and can never push a score past High.
9. **scam.ai, server only.** Shown as its own part with its own sources. "Likely scam" lifts a score to at least 80 and "suspicious" to at least 50. It never lowers a score and never counts as confirmed.

## Evidence has a status

| Status | Meaning | Source |
|---|---|---|
| `confirmed` | On an official or licensed list | Bank Negara, Securities Commission, configured feeds |
| `unverified` | Reported by users | Server reports |
| `suspicion` | A pattern or model output | The engine, scam.ai |
| `info` | Context, adds nothing to the score | The engine |

Only a list can produce `confirmed`. Tests enforce this on both sides.

## Android

- Kotlin, Jetpack Compose, Material 3, Navigation Compose, Hilt, Room, DataStore, WorkManager, Retrofit, CameraX, ML Kit (bundled, so it works offline), BiometricPrompt.
- MVVM with repositories. `:engine` is a plain Kotlin module with no Android dependency.
- Storage, encryption, settings and network calls sit behind interfaces, so repositories and ViewModels are tested without a device.

## Working without internet

- **Checks** run on the phone and need nothing. The official lists, the scam guide and the practice are on the phone too.
- **Rules** (`data/Rules.kt`): once a day, and on request, the app asks the website for `/rules/3/manifest.json`. New rules or a new model are used only when their SHA-256 matches and a few known messages still get the expected score, and only from the next start. Otherwise the app keeps what it has.
- **Waiting line** (`data/Later.kt`): an answer to "Was this right?" or a request for a second opinion made without internet is kept on the phone and sent when there is a connection. The person chooses this for each item and can remove it on the Offline page.

- **The larger language model** (`data/Strong.kt`, `engine/Pieces.kt`): from version 3.8 the app fetches mmBERT once by itself (156 MB, from this repository's releases, through Android's download service, on Wi-Fi unless the person allows mobile data). The home screen says so while it lasts, and someone who stops or removes it is not offered it again. The app uses it only when its SHA-256 is the one built into the app, runs it with ONNX Runtime, and lets it go from memory two minutes after a check. It replaces step 3 only: rules, links and lists stay. It is not offered on phones with less than about 4 GB of memory, live protection keeps to the small model, and if it fails the small model answers.
- **The same model on the website** (`web/engine/reader.ts`): the small model answers at once. On computers, and on Android phones on Wi-Fi, the browser then fetches mmBERT in four parts from the branch `model`, checks its SHA-256, keeps it, and reads the message again. Other phones are asked first. iPhones and devices with less than 4 GB keep the small model, because their browsers close pages that need this much memory.
- **The same model on the server** (`neon/functions/_shared/big.ts`): each new copy of the function fetches the model and the runtime, which takes 10 to 15 seconds, and then reads a short message in about 1.6 seconds. Of a long message it always reads the beginning and the end, and the rest while there is time. After 25 seconds the small model answers instead. The answer's `model_version` says which one it was.
- **What cannot be talked away:** a sign with a weight of 1.5 or more, or a clearly false address, limits how much ordinary-sounding words can lower a score.

## Server

FastAPI, SQLAlchemy, Alembic, PostgreSQL. The API reference is generated at `/docs`.

| Table | Holds | Notes |
|---|---|---|
| `threat_intelligence` | Official and licensed lists | Always has a source |
| `community_reports` | Anonymous reports | Item encrypted, matched by keyed hash, one per phone per item, kept 365 days |
| `model_versions`, `model_evaluations` | Model provenance | Filled by `app.cli register-model` |

Scans are never stored. Migration `0002` deletes every account and saved scan that version 1 kept.

## Live protection

`LiveProtectionService` is a foreground service with a permanent notification. It starts only after the terms are accepted and the person agrees to a clear description. It looks once when the phone is unlocked (at most every ten minutes), when an app is installed and when the network changes.

| Check | How | Limit |
|---|---|---|
| New and installed apps | Launcher apps and accessibility services, installer name, SMS permission | Cannot see apps without an icon |
| Remote-control tools | Known package names | New tools are missed |
| Open Wi-Fi | Security type of the current network | Android 12 or newer |
| Screen lock, USB debugging, update age, device administrators | System settings | |
| Incoming messages | `MessageGuard`, a notification listener the person allows in Android settings | Only what the notification shows |

## Model abstraction

`LANGUAGE_MODEL=portable` (default) uses the shipped model. `transformer` loads a fine-tuned checkpoint. `LLM_PROVIDER` can add a local Ollama model or any OpenAI-compatible server for one job: rephrasing findings. It never sees the user's message and cannot change the score.

## Decisions made where the brief was open

| Question | Decision | Why |
|---|---|---|
| Where to analyse by default | On the phone | Private, instant, works offline, and the demo cannot fail on venue Wi-Fi |
| Colour for low risk | Blue, never green | Green reads as "safe", which the app must not promise |
| Saving scans | Off until the user saves or switches it on | Minimal data collection |
| Opening a link | Only inside scam.ai's sandbox | Neither the phone nor our server ever visits it |
| Domain age | From the public registry through the server | Never contacts the suspicious site |
| Plain HTTP | Blocked in release, allowed in debug | Lets developers use a laptop on the same network |
| The scam.ai key | Server only | scam.ai says never to put it in an app: anyone could take it out of an APK |
| Reading messages in the background | Off until allowed in Android settings, never uploaded | Other people wrote those messages |
| INTERPOL | A link to its advice | It publishes no list of scam numbers or websites |
