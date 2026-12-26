# API

Interactive reference: `/docs` on a running server. Schema: `/openapi.json`.

| Method and path | Login | Purpose |
|---|---|---|
| POST `/api/v1/analyze/message`, `/url`, `/qr`, `/phone` | No (yes to save) | Analyse `content`. Optional `save`, `share_anonymous` |
| POST `/api/v1/analyze/explain` | No | Rephrase findings with the optional LLM |
| POST `/api/v1/auth/register`, `/verify`, `/verify/resend` | No | Sign up and confirm the email |
| POST `/api/v1/auth/login`, `/refresh`, `/logout` | No | Sessions |
| POST `/api/v1/auth/forgot`, `/reset` | No | New password by emailed code |
| GET, PATCH, DELETE `/api/v1/me` | Yes | Profile, preferences, erase account |
| GET, DELETE `/api/v1/scans` and `/api/v1/scans/{id}` | Yes | Own saved scans only |
| POST, GET `/api/v1/reports` | Yes, verified email to post | Report an item, list your own |
| GET `/api/v1/intelligence/overview`, `/trends` | No | Aggregates in three separate blocks |
| GET `/api/v1/system/status`, `/health` | No | Model, adapters, uptime |
| GET `/api/v1/guidance/emergency` | No | 997 steps and sources |

```bash
curl -s localhost:8000/api/v1/analyze/message -H 'Content-Type: application/json' \
  -d '{"content":"Tahniah! Anda menang RM5000, bayar RM50 duit proses"}'
```

Highlights use UTF-16 offsets, the unit Android strings use. Errors never repeat what was sent.
