# Security and privacy

## Data flow

| Data | Phone | Server |
|---|---|---|
| Text, links, numbers, QR content | Analysed in memory. Encrypted if kept. Unsaved scans are deleted after a day | Sent only when the server is chosen, after consent. Never stored or logged |
| Pictures | Read on the phone, never stored | Never sent |
| Message notifications | Checked in memory if allowed. Kept, encrypted, for 7 days only when flagged | Never sent |
| ID for update notices | Made by Google Firebase after the terms are accepted. Deleted when switched off | Google, with the app and Android version. The ScamShield server never gets it |
| Apps and settings seen by live protection | Kept in memory. Warnings kept for 7 days | Never sent |
| Optional account | Name, address, plan and this phone's key, encrypted. The password is typed in the app, sent once to Clerk and never stored or logged | The website holds hashes of the key and passes sign-in requests on to Clerk (docs/WEBSITE.md) |
| Item for a second opinion | Sent only on pressing "Ask scam.ai" | Passed to scam.ai, never stored. Date, type and score are kept in the account |
| Reports | Encrypted | Encrypted, matched by keyed hash, no name or account, deleted on request or after 365 days |

scam.ai receives what the server checks, with card, MyKad and account numbers and one-time codes blanked, and personal values removed from links. Pattern matching cannot catch everything, so the consent text says so. Wi-Fi codes never leave the phone.

The app asks for the camera only on the QR screen, for notifications once after the introduction (warnings and update notices), and for notification access only through Android's own settings. It has no permission for SMS, contacts, call log, microphone, location, storage or the full app list. A device test checks this.

## Threats and controls

| Threat | Control | Tested |
|---|---|---|
| Someone else's scans or reports | Scans are not stored. Reports have no read route | Yes |
| Taking the scam.ai key out of the app | It is only on the server | Yes |
| Running up the scam.ai bill | Daily cap, ten-minute cache, per-address rate limit that counts every item in a batch | Yes |
| A failed scam.ai check looking like a clean one | The result and the app name the state | Yes |
| Screens opened by other apps through our notification intent | Only three harmless routes are accepted | Configuration |
| Secrets in logs or errors | Validation errors omit input. No access log. Content is never logged | Yes |
| Server-side request forgery | This server never requests the address being checked. scam.ai opens it in its own sandbox | Yes |
| Prompt injection into the LLM | It never sees the user's message and cannot change the score | Yes |
| Report flooding | One report per phone per item, three phones before anyone sees it, rate limit, score capped below Critical. Someone who fakes many phones from many addresses could still pass, so moderators can reject an item | Partly |
| Oversized requests | 64 KB body limit, 10,000 characters per field | Yes |
| Traffic interception | HTTPS only in release builds | Configuration |
| Reading the phone's backup | Backup and device transfer are disabled | Configuration |

## Known gaps before a public launch

- No independent penetration test has been done.
- The rate limiter is per process. Behind several workers, add a limit at the proxy.
- The privacy policy and terms are drafts and need a lawyer, including a check against the Personal Data Protection Act.
- There is no certificate pinning, because the hosting company replaces the server's certificate regularly.
- `DATA_KEY` rotation is manual. Changing it makes stored reports and report matching unreadable.
- Reading notifications is powerful. Google Play reviews apps that ask for it, and may refuse or require changes.
- scam.ai has only been tested through a stand-in. Read its terms and data policy before real users rely on it.

## Secrets

Everything sensitive comes from environment variables. The release signing key is a GitHub Actions secret and is not in the repository. The server refuses to start in production without `DATA_KEY`.

## Retention

On the phone: unsaved scans one day, live protection warnings seven days, saved scans until deleted. On the server: reports 365 days, removed by `python -m app.cli purge`, which Docker Compose runs daily, or by the nightly job on Neon.
