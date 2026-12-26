from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, EmailStr, Field, StringConstraints, model_validator

Str = lambda lo, hi: Annotated[str, StringConstraints(strip_whitespace=True, min_length=lo, max_length=hi)]  # noqa: E731
Password = Annotated[str, StringConstraints(min_length=10, max_length=128)]
Code = Annotated[str, StringConstraints(pattern=r"^\d{6}$")]


class In(BaseModel):
    model_config = ConfigDict(extra="forbid")

    @model_validator(mode="before")
    @classmethod
    def no_nul(cls, v):
        """PostgreSQL text cannot hold NUL, and no honest message contains one."""
        return {k: x.replace("\x00", "") if isinstance(x, str) else x for k, x in v.items()} if isinstance(v, dict) else v


class AnalyzeIn(In):
    content: Str(1, 10_000)
    save: bool = Field(False, description="Store this scan in your history. Needs an account.")
    share_anonymous: bool = Field(False, description="Keep score, category and indicator names, with no link to you.")


class LocalText(BaseModel):
    en: str
    ms: str


class Indicator(BaseModel):
    id: str
    source: str
    status: Literal["confirmed", "unverified", "suspicion", "info"]
    title: LocalText
    why: LocalText
    evidence: str = ""
    weight: float = 0


class Highlight(BaseModel):
    start: int
    end: int
    indicator: str


class Analysis(BaseModel):
    type: str
    score: int = Field(ge=0, le=100)
    level: Literal["low", "caution", "high", "critical"]
    category: str
    confidence: Literal["low", "medium", "high"]
    basis: Literal["model", "confirmed"]
    indicators: list[Indicator]
    highlights: list[Highlight]
    contributions: dict[str, float]
    actions: list[str]
    details: dict[str, str]
    engine_version: str
    model_version: str
    analyzed_at: str


class AnalyzeOut(BaseModel):
    scan_id: str | None = None
    result: Analysis


class RegisterIn(In):
    email: EmailStr
    password: Password
    display_name: Annotated[str, StringConstraints(strip_whitespace=True, max_length=60)] = ""


class LoginIn(In):
    email: EmailStr
    password: Annotated[str, StringConstraints(min_length=1, max_length=128)]


class RefreshIn(In):
    refresh_token: Str(20, 200)


class EmailIn(In):
    email: EmailStr


class VerifyIn(In):
    email: EmailStr
    code: Code


class ResetIn(In):
    email: EmailStr
    code: Code
    new_password: Password


class PasswordIn(In):
    password: Annotated[str, StringConstraints(min_length=1, max_length=128)]


class TokenOut(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"
    expires_in: int
    email_verified: bool
    display_name: str


class Msg(BaseModel):
    message: str


class MeOut(BaseModel):
    id: str
    email: str
    display_name: str
    email_verified: bool
    language: str
    retention_days: int


class PrefIn(In):
    display_name: Annotated[str, StringConstraints(strip_whitespace=True, max_length=60)] | None = None
    language: Literal["en", "ms"] | None = None
    retention_days: Annotated[int, Field(ge=1, le=730)] | None = None


class ScanOut(BaseModel):
    id: str
    type: str
    score: int
    level: str
    category: str
    created_at: str
    content: str
    result: Analysis


class ScanList(BaseModel):
    total: int
    items: list[ScanOut]


REGIONS = Literal["", "Johor", "Kedah", "Kelantan", "Melaka", "Negeri Sembilan", "Pahang", "Perak", "Perlis", "Pulau Pinang", "Sabah", "Sarawak", "Selangor", "Terengganu", "Kuala Lumpur", "Labuan", "Putrajaya"]


class ReportIn(In):
    kind: Literal["message", "url", "phone"]
    value: Str(1, 10_000)
    category: Str(1, 40)
    note: Annotated[str, StringConstraints(strip_whitespace=True, max_length=500)] = ""
    region: REGIONS = ""


class ReportOut(BaseModel):
    id: str
    kind: str
    category: str
    region: str
    status: str
    created_at: str
    value: str
