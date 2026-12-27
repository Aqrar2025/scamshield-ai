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
