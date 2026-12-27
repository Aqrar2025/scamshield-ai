# The ScamShield server on Supabase

The same server as `backend/`, rewritten to run on Supabase, so it needs no computer of its own. It answers on the same addresses, so the app works with either one.

**Address for the app:** `https://sgymwxfipxxexfjtsjih.supabase.co/functions/v1`
In ScamShield: Settings, "Where checks run", ScamShield server, paste the address, test, agree to uploads, save.

| Part | What it does |
|---|---|
| `functions/api` | Checks, batches, reports, official lists, status |
| `functions/daily` | Refreshes the two official lists, deletes reports older than a year, sends the update notice. Only the database's scheduler has its key |
| `functions/_shared/engine.ts` | The detection engine. It must pass the same `shared/parity.json` cases as the Python and Kotlin engines |
| `migrations/` | Tables, roles and row-level security |
| `schedule.sql` | The daily jobs, just after 3 in the morning in Malaysia |
| `tests/run.sh` | All tests, against a real Postgres. GitHub runs them on every change |

## How it is protected

- **No key in the app.** The app talks to the `api` function only. The tables are in a schema that Supabase's public Data API does not serve, so the project's public key opens nothing.
- **Row-level security on every table, and it applies to the server too.** Before each query the function steps down to a role that can read lists, add an unverified report, and delete only the reports of the phone that asks. It cannot change a report's status, read its content, or touch the lists.
- **Encryption.** Reports are encrypted with a key that exists only in the function's secrets. Phones and reported items are stored as keyed hashes.
- **Bot protection.** Each sender gets 40 checks and 8 reports a minute, counted in the database so it holds across every copy of the server. The address counted is set by Supabase's gateway and cannot be chosen by the sender. It is hashed, and gone within about two minutes.
- **Input.** Known fields only, bounded sizes, and errors that never repeat what was sent.

## Settings (Supabase dashboard, Edge Functions, Secrets)

| Name | Meaning |
|---|---|
| `DATA_KEY`, `DAILY_KEY` | Set at random during setup and shown to nobody. Changing `DATA_KEY` makes existing reports unreadable and lets phones report the same item again. `DAILY_KEY` must equal the Vault secret `scamshield_daily_key` |
| `SCAMAI_API_KEY` | Your scam.ai key. Without it, scam.ai is shown as not set up. `SCAMAI_DAILY_LIMIT` caps the paid checks per day (500) |
| `FCM_SERVICE_ACCOUNT_B64` | The Firebase private key file, base64 on one line. Needed for update notices |
| `LATEST_APP_VERSION` | The newest app's version code. Raising it sends one notice to every phone at the next daily run |
| `RELEASE_URL`, `RATE_ANALYZE_PER_MINUTE`, `RDAP_ENABLED` | Optional |

Type secrets into the dashboard yourself. Never put them in the repository or a chat.

## Changing it

1. Push to GitHub and wait for the **Supabase** workflow. It uploads the two built files as `functions`.
2. Deploy each file as the function of the same name, with "Verify JWT" off: the app has no accounts, so it has no token to show.
3. New database changes go in a new file under `migrations/`.

## Limits to know about

- **Supabase pauses free projects that get little use for a week.** Open the dashboard and press Restore before a demo. Paid projects are not paused.
- **Supabase keeps its own request logs**, with internet addresses and request paths, for a day on the free plan. The content of checks is not in them. The app's privacy policy does not mention this yet, and must before other people use this server.
- Free plan: 500,000 requests a month.
- Not included here, only in `backend/`: the optional plain-words explanation by a language model, extra phishing feeds, custom score thresholds, and the commands for reviewing reports.
- scam.ai and update notices are tested against stand-ins only.
