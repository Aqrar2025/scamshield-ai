# ScamShield AI

**Detect. Prevent. Stay safe.** A native Android app that explains why a message, link, QR code or phone number looks like a scam, in English and Malay. Checks run on the phone, offline, or on the ScamShield server, which adds scam.ai. Live protection can watch for risky changes in the background, on the phone only.

An independent research prototype for the Global Innovation Hackathon Malaysia 2027. Not run or endorsed by Bank Negara Malaysia, the Securities Commission Malaysia, PDRM, NSRC, CyberSecurity Malaysia, INTERPOL, scam.ai or any bank.

| Folder | Contents |
|---|---|
| `android/` | The app (`:app`) and the on-device detection engine (`:engine`) |
| `backend/` | FastAPI server, PostgreSQL schema, tests |
| `neon/` | The same server as it runs online, on [Neon](docs/NEON.md): functions, database rules, tests |
| `web/` | The [website](https://scamshield-ai-seven-sable.vercel.app): checker in the browser, accounts, download page ([notes](docs/WEBSITE.md)) |
| `design/` | Draws the pictures and cuts the heading font used by the app and the website |
| `shared/` | Rules, brands, advice and the trained model, used by both |
| `ml/` | Dataset, training, evaluation, transformer comparison |
| `docs/` | [Install](docs/INSTALL.md), [architecture](docs/ARCHITECTURE.md), [API](docs/API.md), [security and privacy](docs/SECURITY_AND_PRIVACY.md), [integrations](docs/INTEGRATIONS.md), [research report](docs/RESEARCH_REPORT.md), [demo script](docs/DEMO_SCRIPT.md) |

**Get the APK:** download `ScamShield-release.apk` from [Releases](https://github.com/Aqrar2025/scamshield-ai/releases). A release is only published after the unit, emulator and live server tests pass.

**What it cannot do:** it misses new kinds of scams and sometimes flags honest messages. The [research report](docs/RESEARCH_REPORT.md) has the measured numbers, good and bad.

Fonts: Atkinson Hyperlegible Next and Figtree (SIL OFL 1.1). Outline of Malaysia: Natural Earth. Data: UCI SMS Spam Collection (CC BY 4.0), Malaya-Dataset (Apache 2.0), Financial Consumer Alert by Bank Negara Malaysia and Investor Alert List by the Securities Commission Malaysia, copies by OpenSanctions (CC BY-NC 4.0).
