# Malaysian intelligence sources

Checked on 27 December 2026.

| Source | Public API | What ScamShield does |
|---|---|---|
| Bank Negara Malaysia, Financial Consumer Alert | Announced in 2019 as part of the BNM Open API, but `api.bnm.gov.my/public/consumer-alert` answered 404 on 27 December 2026 | Tries that address first, then the copy OpenSanctions republishes daily. Matches websites on the phone and the server |
| Securities Commission Malaysia, Investor Alert List | None found, a web page only | Reads the copy OpenSanctions republishes daily |
| scam.ai | Yes, `POST https://api.scam.ai/v1/checks` with your own key | The server sends links, numbers and masked text, asks it not to keep them (`X-Check-Keep: no`), and shows its findings under its name. Built from the published documentation and tested against a stand-in, not yet with a real key |
| INTERPOL | No public list of scam numbers, sites or people for this purpose | Links to its advice on social engineering scams |
| PDRM Semak Mule | None found | Links to semakmule.rmp.gov.my for a manual check |
| National Scam Response Centre | None, phone service | Shows and dials 997 |
| Cyber999, CyberSecurity Malaysia | None found | Links to mycert.org.my |
| Phishing and malware feeds | Depends on the provider | `FEED_URLS` accepts plain-text lists you are licensed to use. Empty by default |
| Domain registry (RDAP) | Yes | Server looks up registration date. Many .my names return nothing |

## Licence of the alert lists

The OpenSanctions copies are CC BY-NC 4.0. It needs attribution, which the app shows, and allows **non-commercial use only**. Before any commercial release, get permission from Bank Negara Malaysia (openapi@bnm.gov.my is its published Open API contact) and the Securities Commission or buy an OpenSanctions data licence.

## Matching rules

- An ordinary site is matched by its registered domain. A page on a shared platform such as Facebook or Telegram is matched by its full path, so one listed page never condemns the platform.
- A company name inside a message is **not** matched automatically. Bank Negara lists clones that use the names of genuine firms, so a name match could accuse the real company. Users can search the lists by name in the Threats tab instead.

## Adding an authorised source

Implement `fetch`, `store` and `status` as in `OfficialList` (`backend/app/services/intel.py`), write rows to `threat_intelligence` with a clear `source`, and add it to `ADAPTERS`. Do not scrape portals or reuse someone else's access.

## Emergency details

Kept in `shared/build_shared.py` under `EMERGENCY`, with sources and the date they were checked. On 27 December 2026, malaysia.gov.my listed NSRC 997 as open daily for 24 hours and still advised a police report. Check again before each release and update `verified_on`.

## Update notices

The app hears about a new version in two ways. Either way, it compares the version with its own and opens only the page built into the app (`SCAMSHIELD_RELEASE_URL` at build time), never an address from the server. A message written by hand in the Firebase console can carry its own text and link, so protect that Google account.

1. **Once a day and when it opens**, it reads `latest_app_version` from `GET /api/v1/system/status`.
2. **Through Firebase Cloud Messaging**, which also reaches phones where the app is closed.

Phones join one Firebase topic, `updates`, after the terms are accepted. The server keeps no list of phones. People can switch notices off in Settings, which asks Google to delete the ID, or silence the "App updates" channel in Android. On Android 13 and newer nothing appears unless notifications are allowed.

### Setup

- `google-services.json` identifies the Firebase project. On GitHub it is the Actions secret `GOOGLE_SERVICES_JSON`. For a local build put the file in `android/app/`; git ignores it. It must list both `com.scamshield.ai` and `com.scamshield.ai.debug`. Without it the app builds, but gets no push messages.
- The server needs the Firebase private key: Project settings, Service accounts, Generate new private key. Run `base64 -w0 your-key.json` and put the result in `backend/.env` as `FCM_SERVICE_ACCOUNT_B64`. Anyone with this key can send notices to every phone, so keep it only on the server.

### Announcing a version

On Neon, see [NEON.md](NEON.md). With your own FastAPI server, set `LATEST_APP_VERSION` in `backend/.env` to the new **version code**, which is the number in the GitHub release notes and not "2.1.1", then run `docker compose up -d`. The server announces each version once and tries again daily if Firebase does not answer. By hand: `python -m app.cli announce`.

### Trying it without a server

In the Firebase console open Messaging and create a notification campaign with the topic `updates` as its target. Put the app in the background first: Android then shows the campaign's own text. With the app open, the notice only appears if you add custom data `version_code` with a number higher than the installed one.

### What is tested

The rules, the notice and the switch run on the emulator, and the server's sending is tested against a stand-in. Delivery by Google has to be tried on a real phone.
