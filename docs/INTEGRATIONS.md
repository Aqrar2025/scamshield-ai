# Malaysian intelligence sources

Checked on 27 December 2026.

| Source | Public API | What ScamShield does |
|---|---|---|
| Bank Negara Malaysia, Financial Consumer Alert | Announced in 2019 as part of the BNM Open API, but `api.bnm.gov.my/public/consumer-alert` answered 404 on 27 December 2026 | Tries that address first, then the copy OpenSanctions republishes daily. Matches websites on the phone and the server |
| PDRM Semak Mule | None found | Links to semakmule.rmp.gov.my for a manual check |
| National Scam Response Centre | None, phone service | Shows and dials 997 |
| Cyber999, CyberSecurity Malaysia | None found | Links to mycert.org.my |
| Phishing and malware feeds | Depends on the provider | `FEED_URLS` accepts plain-text lists you are licensed to use. Empty by default |
| Domain registry (RDAP) | Yes | Server looks up registration date. Many .my names return nothing |

## Licence of the alert list

The OpenSanctions copy is CC BY-NC 4.0. It needs attribution, which the app shows, and allows **non-commercial use only**. Before any commercial release, get permission from Bank Negara Malaysia (openapi@bnm.gov.my is its published Open API contact) or buy an OpenSanctions data licence.

## Matching rules

- An ordinary site is matched by its registered domain. A page on a shared platform such as Facebook or Telegram is matched by its full path, so one listed page never condemns the platform.
- A company name inside a message is **not** matched automatically. Bank Negara lists clones that use the names of genuine firms, so a name match could accuse the real company. Users can search the list by name in the Threats tab instead.

## Adding an authorised source

Implement `fetch`, `store` and `status` as in `BnmConsumerAlert` (`backend/app/services/intel.py`), write rows to `threat_intelligence` with a clear `source`, and add it to `ADAPTERS`. Do not scrape portals or reuse someone else's access.

## Emergency details

Kept in `shared/build_shared.py` under `EMERGENCY`, with sources and the date they were checked. On 27 December 2026, malaysia.gov.my listed NSRC 997 as open daily for 24 hours and still advised a police report. Check again before each release and update `verified_on`.
