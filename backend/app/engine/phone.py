"""Phone number analysis using libphonenumber metadata. Mirrored by PhoneAnalyzer.kt."""
import math
import re
from dataclasses import dataclass, field

import phonenumbers as pn

from .data import detection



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


def country_name(region: str, lang: str = "en") -> str:
    c = detection()["countries"].get(region)
    return c[lang] if c else region


def parse(raw: str, home: str):
    """Numbers from any country. Without a + the home country is tried first, then the digits as an international number."""
    n = pn.parse(raw, home)
    digits = re.sub(r"\D", "", raw)
    if not pn.is_valid_number(n) and "+" not in raw and 8 <= len(digits) <= 15 and not digits.startswith("0"):
        try:
            m = pn.parse("+" + digits, None)
            if pn.is_valid_number(m):
                return m
        except pn.NumberParseException:
            pass
    return n


def analyze(raw: str, home: str = "MY") -> PhoneResult:
    D = detection()
    home = home if home in D["countries"] else "MY"
    digits = re.sub(r"\D", "", raw)
    for line in D["officialLines"] if home == "MY" else []:
        nums = {re.sub(r"\D", "", line["number"]), line.get("alt", "")}
        if digits and digits in nums:
            return PhoneResult(raw, line["number"], line.get("alt") or line["number"], "MY", "Malaysia", "short_code", True, 0, [("official_line", {"name": line["name"]})])
    ind = []
    region, e164, display, kind, valid = "", raw.strip(), raw.strip(), "unknown", False
    try:
        n = parse(raw, home)
        valid = pn.is_valid_number(n)
        region = pn.region_code_for_number(n) or pn.region_code_for_country_code(n.country_code) or ""
        e164 = pn.format_number(n, pn.PhoneNumberFormat.E164)
        display = pn.format_number(n, pn.PhoneNumberFormat.INTERNATIONAL)
        kind = {0: "landline", 1: "mobile", 2: "landline_or_mobile", 3: "toll_free", 4: "premium", 5: "shared_cost", 6: "voip"}.get(pn.number_type(n), "unknown")
    except pn.NumberParseException:
        pass
    country = country_name(region)
    if not valid:
        ind.append(("invalid_number", {}))
    if region and region not in (home, "ZZ", "001"):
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
