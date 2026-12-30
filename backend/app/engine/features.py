"""Text normalisation and n-gram features. Must stay identical to TextFeatures.kt."""
import math
import re
import unicodedata

URL_RE = re.compile(
    r"(?:https?://|www\.)[^\s<>\"']+"
    r"|(?<![\w@.-])[a-z0-9][a-z0-9-]*(?:\.[a-z0-9-]+)*\.(?:com|net|org|my|xyz|top|click|icu|vip|shop|live|cc|info|online|site|club|link|me|ly|gd|co|io|app|store|website|cfd|sbs|buzz|biz|pw|asia|id|sg)(?![\w.-]*@)(?![\w-])(?:/[^\s<>\"']*)?",
    re.IGNORECASE)
MONEY_RE = re.compile(r"(?:\brm|\bmyr|\$|£|€)\s?\d[\d,.]*(?:k|juta|ribu)?")
NUM_RE = re.compile(r"\d+")
TOKEN_RE = re.compile(r"[a-z0-9]+")
WORD_RE = re.compile(r"[a-z\u00c0-\u024f\u1e00-\u1eff]+")


INVISIBLE = set("\u200b\u200c\u200d\u200e\u200f\u2060\ufeff\u00ad")
QUOTES = {"\u2019": "'", "\u2018": "'", "\u201c": '"', "\u201d": '"'}
LEET_RE = re.compile(r"(?<=[a-z])[0134@$](?=[a-z])|\b0(?=tp\b)")
LEET = {"0": "o", "1": "i", "3": "e", "4": "a", "@": "a", "$": "s"}


def clean_map(text: str) -> tuple[str, list[tuple[int, int]]]:
    """Lower-cased NFKC text without invisible characters or digit-for-letter swaps, plus each char's source range.

    Ranges are UTF-16 offsets, the unit Android uses, so highlights land correctly after an emoji."""
    out, idx, pos = [], [], 0
    for ch in text:
        i, pos = pos, pos + (2 if ord(ch) > 0xFFFF else 1)
        if ch in INVISIBLE:
            continue
        for c in unicodedata.normalize("NFKC", QUOTES.get(ch, ch)).lower():
            out.append(c)
            idx.append((i, pos))
    t = "".join(out)
    masked = URL_RE.sub(lambda m: "\x00" * len(m.group(0)), t)  # leave addresses untouched
    fold = {m.start(): LEET[m.group(0)] for m in LEET_RE.finditer(masked)}
    return ("".join(fold.get(i, c) for i, c in enumerate(t)) if fold else t), idx


FOREIGN_SHARE, FOREIGN_LEAST, WORDS_LEAST, KNOWN_SHARE = .5, 2, 8, .13


def is_latin(ch: str) -> bool:
    """The letters of English, Malay and their neighbours. Written as ranges so that every copy of the engine agrees."""
    return ord(ch) < 0x250 or 0x1E00 <= ord(ch) < 0x1F00


def unreadable(text: str, common: frozenset) -> bool:
    """True for a text mostly in a language the model never learned: another alphabet, or hardly one everyday English or Malay word."""
    t = URL_RE.sub(" ", clean_map(text)[0])
    letters = [c for c in t if unicodedata.category(c)[0] == "L"]
    other = sum(not is_latin(c) for c in letters)
    if other >= FOREIGN_LEAST and other >= FOREIGN_SHARE * len(letters):
        return True
    words = [w for w in dict.fromkeys(WORD_RE.findall(t)) if len(w) > 1]
    return len(words) >= WORDS_LEAST and sum(w in common for w in words) < KNOWN_SHARE * len(words)


def tokens(text: str, link: str = " ") -> list[str]:
    """The words the language model reads. Addresses are left out: a link is judged by its own part of the engine, not by being there."""
    t = clean_map(text)[0]
    t = URL_RE.sub(link, t)
    t = MONEY_RE.sub(" xxmoney ", t)
    t = NUM_RE.sub("0", t)
    return TOKEN_RE.findall(t)


def ngrams(text: str) -> dict[str, int]:
    toks = tokens(text)
    out: dict[str, int] = {}
    def add(k):
        out[k] = out.get(k, 0) + 1
    for i, w in enumerate(toks):
        add("w:" + w)
        if i:
            add("w:" + toks[i - 1] + " " + w)
        p = f" {w} "
        for n in (3, 4, 5):
            for j in range(0, len(p) - n + 1):
                add("c:" + p[j:j + n])
    return out


def score(text: str, m: dict) -> tuple[float, list[tuple[str, float]]]:
    """Returns the log-odds and each word's share of it."""
    vocab = m["vocab"]
    vec, norm = {}, 0.0
    for k, c in ngrams(text).items():
        if (e := vocab.get(k)) is not None:
            v = (1 + math.log(c)) * e[0]
            vec[k] = v
            norm += v * v
    if not norm:
        return m["intercept"], []
    norm = math.sqrt(norm)
    contrib = {k: v / norm * vocab[k][1] for k, v in vec.items()}
    logit = m["intercept"] + sum(contrib.values())
    # attribute char n-grams back to the words containing them
    words = {}
    for w in dict.fromkeys(tokens(text)):
        p = f" {w} "
        s = contrib.get("w:" + w, 0.0)
        for n in (3, 4, 5):
            for j in range(0, len(p) - n + 1):
                s += contrib.get("c:" + p[j:j + n], 0.0)
        words[w] = s
    return logit, sorted(words.items(), key=lambda x: (-x[1], x[0]))
