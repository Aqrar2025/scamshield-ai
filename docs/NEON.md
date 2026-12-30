# The ScamShield server on Neon

The same server as `backend/`, written for Neon, so it needs no computer of its own. The app has its address built in: people choose **ScamShield server** and agree, with nothing to type.

- Server: `https://br-raspy-dream-bro1ttlu-api.compute.c-6.ap-southeast-1.aws.neon.tech/`
- Neon project "ScamShield AI", id `shy-brook-07650823`, main branch, Singapore, free plan

| Part | What it does |
|---|---|
| `neon/functions/api` | Checks, batches, reports, official lists, status |
| `neon/functions/daily` | Refreshes the two official lists, applies retention, sends the update notice |
| `neon/functions/_shared/engine.ts` | The detection engine. It must pass the same `shared/parity.json` cases as the Python and Kotlin engines |
| `neon/migrations/` | Tables, roles and row-level security |
| `neon/tests/run.sh` | All tests, against a real Postgres. GitHub runs them on every change |

Three schedules call `daily`: `/bnm_fca`, `/sc_ial` and `/tidy`, between 3:11 and 3:17 in the morning in Malaysia.

## How it is protected

- **Two narrow logins.** `api` signs in as `scamshield_api`, `daily` as `scamshield_daily`. Neither owns anything. `api` can read lists, add an unverified report, and delete only the reports of the phone that asks. It cannot change a report's status, read its content, or touch the lists. Row-level security is on for every table.
- **Encryption.** Reports are encrypted with a key that exists only in the functions' secrets. Phones and reported items are stored as keyed hashes. Database connections check Neon's certificate.
- **Bot protection.** Each sender gets 40 checks and 8 reports a minute, counted in the database so it holds across every copy of the server. Neon's gateway sets the address that is counted, so a sender cannot make one up. It is hashed, and erased when the server is next used or at night.
- **The scheduler.** Neon removes `X-Neon-*` headers from outside requests, so only its own scheduler can start the daily job. `DAILY_KEY` is for running a job by hand.
- **Input.** Known fields only, bounded sizes, errors that never repeat what was sent. Every request is read to its end: leftovers of a huge one once stalled the next visitor.

## Secrets

Neon keeps these per function and never shows them again: `DATABASE_URL`, `DATA_KEY`, `DAILY_KEY`. `DATA_KEY` must be the same for both functions. Changing it makes existing reports unreadable and lets phones report the same item again.

`DATABASE_URL` is set by hand on purpose. The one Neon provides names whichever role comes first, without a password.

To set one yourself, from your own computer, never in a chat or the repository:

```
curl -X POST https://console.neon.tech/api/v2/projects/shy-brook-07650823/branches/br-raspy-dream-bro1ttlu/functions/api/deployments \
  -H "Authorization: Bearer YOUR_NEON_API_KEY" -F 'environment={"SCAMAI_API_KEY":"your-key"}'
```

Names you leave out keep their value. Change `functions/api` to `functions/daily` for the other function.

| Name | Function | Meaning |
|---|---|---|
| `SCAMAI_API_KEY` | api | Your scam.ai key. `SCAMAI_DAILY_LIMIT` caps the paid checks per day (500) |
| `LATEST_APP_VERSION` | api, daily | The newest app's version code, from the GitHub release notes. Phones ask once a day and tell their owner once |
| `FCM_SERVICE_ACCOUNT_B64` | daily | Optional: the Firebase private key file, base64 on one line, to send the notice at once as well |
| `RATE_ANALYZE_PER_MINUTE`, `RDAP_ENABLED` | api | Optional |

## Changing it

1. Push to GitHub and wait for the **Neon** workflow. It uploads the two built files as `functions`.
2. Deploy each `index.mjs` as the function of the same name. The old version can answer for up to a minute.
3. New database changes go in a new file under `neon/migrations/`, run as the owner. After a fresh install, give both roles a password with `alter role ... login password '...'`.

## Limits to know about

- After a few quiet minutes the database rests, so the first check takes a second or two longer.
- Free plan each month: 1 million requests, 100 compute-unit hours for the database, 5 GB of traffic. When it runs out, the server stops until the next month and the app offers to check on the phone.
- Neon keeps technical records of requests for up to 30 days, and the database's history for 6 hours, so a deleted report is truly gone after that. The privacy policy says both.
- Only in `backend/`: explanations by a language model, extra phishing feeds, custom score thresholds, and the commands for reviewing reports.
- mmBERT runs as WebAssembly on one processor, because Neon runs no machine code that a function fetched, and uploads through Composio stop at about 4 MB. Uploading the native runtime with the function, straight to Neon's API, would make it several times faster. `MMBERT=off` turns it off, `MMBERT_WAIT_MS` sets how long a check may wait for it.
- scam.ai and Firebase sending are tested against stand-ins only.
