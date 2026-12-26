# Security and privacy

## Data flow

| Data | Phone | Server |
|---|---|---|
| Text, links, numbers, QR content | Analysed in memory. Encrypted if kept. Unsaved scans are deleted after a day | Sent only in server or edge mode, after consent. Stored only when `save` is set |
| Pictures | Read on the phone, never stored | Never sent |
| Account | Session encrypted with an Android Keystore key | Argon2id password hash, hashed refresh tokens |
| Reports | Encrypted | Encrypted, matched by keyed hash, shown as unverified |
| Anonymous results (opt-in) | Not kept separately | Score, category, indicator names and day |

The app asks for the camera only on the QR screen, and for notifications only from Settings. It has no permission for SMS, contacts, call log, location or storage. A device test checks this.

## Threats and controls

| Threat | Control | Tested |
|---|---|---|
| Reading another user's scans | Every query filters by owner. Others get 404, not 403 | Yes |
| Stolen refresh token | One use each. Re-use revokes the whole session family | Yes |
| Password guessing | Argon2id, rate limit, same amount of work for unknown accounts | Yes |
| Finding out who has an account | Register, forgot and resend answer the same either way | Yes |
| Guessing emailed codes | Six digits, 15 minutes, five tries, stored as a keyed hash | Yes |
| Forged tokens | HS256 only, expiry required, type checked | Yes |
| Secrets in logs or errors | Validation errors omit input. No access log. Content is never logged | Yes |
| Server-side request forgery | The address being checked is never requested | Yes |
| Prompt injection into the LLM | It never sees the user's message and cannot change the score | Yes |
| Report flooding | Verified email, one report per person per item, score capped below Critical | Yes |
| Re-identifying people by state | States with fewer than five reports are hidden | Yes |
| Oversized requests | 64 KB body limit, 10,000 characters per field | Yes |
| Traffic interception | HTTPS only in release builds | Configuration |
| Reading the phone's backup | Backup and device transfer are disabled | Configuration |

## Known gaps before a public launch

- No independent penetration test has been done.
- The rate limiter is per process. Behind several workers, add a limit at the proxy.
- The privacy policy and terms are drafts and need a lawyer, including a check against the Personal Data Protection Act.
- There is no certificate pinning, because the server address is chosen by the user.
- `DATA_KEY` rotation is manual. Changing it makes stored scans and report matching unreadable.

## Secrets

Everything sensitive comes from environment variables. The release signing key is a GitHub Actions secret and is not in the repository. The server refuses to start in production without `JWT_SECRET` and `DATA_KEY`.

## Retention

Saved server scans expire after 180 days, or the user's own setting of 1 to 730. `python -m app.cli purge` removes expired scans, sessions, codes and audit rows older than 90 days. Docker Compose runs it daily.
