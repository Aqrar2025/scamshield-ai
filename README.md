# ScamShield AI

**Detect. Verify. Protect.** A native Android app that explains why a message, link, QR code or phone number looks like a scam, in English and Malay. Detection runs on the phone, offline. A FastAPI server and a Raspberry Pi service are optional.

An independent research prototype for the Global Innovation Hackathon Malaysia 2027. Not run or endorsed by Bank Negara Malaysia, PDRM, NSRC, CyberSecurity Malaysia or any bank.

| Folder | Contents |
|---|---|
| `android/` | The app (`:app`) and the on-device detection engine (`:engine`) |
| `backend/` | FastAPI server, PostgreSQL schema, tests |
| `shared/` | Rules, brands, advice and the trained model, used by both |
| `ml/` | Dataset, training, evaluation, transformer comparison |
| `edge/` | Raspberry Pi 5 deployment |
| `docs/` | [Install](docs/INSTALL.md), [architecture](docs/ARCHITECTURE.md), [API](docs/API.md), [security and privacy](docs/SECURITY_AND_PRIVACY.md), [integrations](docs/INTEGRATIONS.md), [research report](docs/RESEARCH_REPORT.md), [demo script](docs/DEMO_SCRIPT.md) |

**Get the APK:** download `ScamShield-release.apk` from [Releases](https://github.com/Aqrar2025/scamshield-ai/releases). A release is only published after the unit, emulator and live server tests pass.

**What it cannot do:** it misses new kinds of scams and sometimes flags honest messages. The [research report](docs/RESEARCH_REPORT.md) has the measured numbers, good and bad.

Fonts: Atkinson Hyperlegible Next (SIL OFL 1.1). Data: UCI SMS Spam Collection (CC BY 4.0), Malaya-Dataset (Apache 2.0), Financial Consumer Alert list by Bank Negara Malaysia, copy by OpenSanctions (CC BY-NC 4.0).
