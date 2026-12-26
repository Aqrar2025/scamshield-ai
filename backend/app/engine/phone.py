"""Phone number analysis using libphonenumber metadata. Mirrored by PhoneAnalyzer.kt."""
import math
import re
from dataclasses import dataclass, field

import phonenumbers as pn

from .data import detection

COUNTRY = {"MY": "Malaysia", "SG": "Singapore", "ID": "Indonesia", "TH": "Thailand", "PH": "Philippines", "VN": "Vietnam", "KH": "Cambodia", "MM": "Myanmar", "LA": "Laos", "BN": "Brunei", "CN": "China", "HK": "Hong Kong", "TW": "Taiwan", "JP": "Japan", "KR": "South Korea", "IN": "India", "BD": "Bangladesh", "PK": "Pakistan", "NP": "Nepal", "LK": "Sri Lanka", "AU": "Australia", "NZ": "New Zealand", "GB": "United Kingdom", "US": "United States", "CA": "Canada", "AE": "United Arab Emirates", "SA": "Saudi Arabia", "NG": "Nigeria", "GH": "Ghana", "KE": "Kenya", "ZA": "South Africa", "RU": "Russia", "TR": "Türkiye", "DE": "Germany", "FR": "France", "IT": "Italy", "ES": "Spain", "NL": "Netherlands", "BR": "Brazil", "MX": "Mexico"}


@dataclass
class PhoneResult:
    raw: str
    e164: str
    display: str
    region: str
    country: str
    kind: str
    valid: bool
    score: int
    indicators: list = field(default_factory=list)


def analyze(raw: str) -> PhoneResult:
    D = detection()
    digits = re.sub(r"\D", "", raw)
    for line in D["officialLines"]:
        nums = {re.sub(r"\D", "", line["number"]), line.get("alt", "")}
        if digits and digits in nums:
            return PhoneResult(raw, line["number"], line.get("alt") or line["number"], "MY", "Malaysia", "short_code", True, 0, [("official_line", {"name": line["name"]})])
    ind = []
    region, e164, display, kind, valid = "", raw.strip(), raw.strip(), "unknown", False
    try:
        n = pn.parse(raw, "MY")
        valid = pn.is_valid_number(n)
        region = pn.region_code_for_number(n) or pn.region_code_for_country_code(n.country_code) or ""
        e164 = pn.format_number(n, pn.PhoneNumberFormat.E164)
        display = pn.format_number(n, pn.PhoneNumberFormat.INTERNATIONAL)
        kind = {0: "landline", 1: "mobile", 2: "landline_or_mobile", 3: "toll_free", 4: "premium", 5: "shared_cost", 6: "voip"}.get(pn.number_type(n), "unknown")
    except pn.NumberParseException:
        pass
    country = COUNTRY.get(region, region)
    if not valid:
        ind.append(("invalid_number", {}))
    if region and region not in ("MY", "ZZ", "001"):
        ind.append(("foreign_number", {"country": country}))
    if kind == "premium":
        ind.append(("premium_rate", {}))
    if re.search(r"(\d)\1{4,}", digits):
        ind.append(("repeated_digits", {}))
    s = sum(D["phoneIndicators"][i]["weight"] for i, _ in ind)
    # A pattern alone can never push a number past "Caution": unknown is not the same as scam.
    score = min(round(100 * (1 - math.exp(-s))), D["thresholds"]["high"] - 1)
    ind.append(("unknown_number", {}))
    return PhoneResult(raw, e164, display, region, country, kind, valid, score, ind)
