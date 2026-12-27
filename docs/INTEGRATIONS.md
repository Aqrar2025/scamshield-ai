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

## Update notifications

Two layers, so the app can tell people to update without any third party, and optionally push harder with Firebase.

### Working now: on-launch check (no account, no Google)

When a server is configured, the app reads `latest_app_version` and `release_url` from `GET /system/status`
on launch (`guard/Updates.kt`). If the server's number is higher than the installed `versionCode`, it raises a
notification on its own **"App updates"** channel — so a user can silence just updates in system settings and
still get scam warnings. Nothing about the phone is sent; it only reads the public status endpoint.

Set it on the server: `LATEST_APP_VERSION=<newest versionCode>` and `RELEASE_URL=<where to update>` in
`backend/.env`. With the Supabase backend, set the same two keys in the `app_meta` table.

### Optional: Firebase Cloud Messaging (server-initiated push)

This reaches a user who has **not** opened the app. It needs **your own Firebase project**, so it is kept out
of the shipping build (and out of the privacy-first default) until you opt in. It is **not tested here**.

To activate:

1. Create a Firebase project, add an Android app with id `com.scamshield.ai`, download `google-services.json`
   into `android/app/`.
2. In `android/app/build.gradle.kts`, apply the plugin only when that file exists (keeps CI green without it):
   ```kotlin
   if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")
   ```
   and add `implementation(platform("com.google.firebase:firebase-bom:33.7.0"))` +
   `implementation("com.google.firebase:firebase-messaging")`.
3. Add a service (guard it so the app still runs with no Firebase config):
   ```kotlin
   class ScamShieldMessaging : FirebaseMessagingService() {
       override fun onMessageReceived(m: RemoteMessage) {
           // Reuse the same channel + text as the on-launch check:
           Alerts(applicationContext, …).update(m.data["release_url"])
       }
       override fun onNewToken(token: String) { /* POST to your server to store for broadcast */ }
   }
   ```
   and register it in `AndroidManifest.xml` with the `MESSAGING_EVENT` intent filter.
4. Send from your server (or Supabase function) with the FCM HTTP v1 API using a service-account key held
   **only** on the server.

**Privacy note.** FCM registers a device token with Google — a real shift for an app built to be account-free
and to keep everything on the phone. The on-launch check above has no such cost, so prefer it unless you truly
need to reach closed apps. Whichever you use, let people turn update notices off (the dedicated channel does).
