# API

Interactive reference: `/docs` on a running server. Schema: `/openapi.json`. There are no accounts.

| Method and path | Purpose |
|---|---|
| POST `/api/v1/analyze/message`, `/url`, `/qr`, `/phone` | Check `content`. Optional `language` (`en`, `ms`) and `home`, the country assumed for numbers without a code |
| POST `/api/v1/analyze/batch` | Check up to 20 links or phone numbers: `kind`, `items` |
| POST `/api/v1/analyze/explain` | Rephrase findings with the optional LLM |
| GET `/api/v1/official`, `/api/v1/official/search?q=` | Bank Negara and Securities Commission alert lists |
| POST `/api/v1/reports` | Anonymous report: `install_id`, `kind`, `value`, `category`, `note` |
| POST `/api/v1/reports/forget` | Delete every report made with an `install_id` |
| GET `/api/v1/system/status`, `/health` | Model, lists, whether scam.ai is active |
| GET `/api/v1/guidance/emergency` | 997 steps and sources |

```bash
curl -s localhost:8000/api/v1/analyze/batch -H 'Content-Type: application/json' \
  -d '{"kind":"url","items":["http://maybank2u-my.top/pay","https://www.maybank2u.com.my"]}'
```

`details.scamai` always says whether scam.ai took part: a verdict (`LIKELY_SCAM`, `SUSPICIOUS`, `NO_SCAM_SIGNS`, `INCONCLUSIVE`) or `not_set_up`, `limit`, `no_credit`, `failed`, `not_applicable`.

Highlights use UTF-16 offsets, the unit Android strings use. Errors never repeat what was sent.
