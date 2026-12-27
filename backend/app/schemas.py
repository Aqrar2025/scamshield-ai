from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

Str = lambda lo, hi: Annotated[str, StringConstraints(strip_whitespace=True, min_length=lo, max_length=hi)]  # noqa: E731


class In(BaseModel):
    model_config = ConfigDict(extra="forbid")

    @model_validator(mode="before")
    @classmethod
    def no_nul(cls, v):
        """PostgreSQL text cannot hold NUL, and no honest message contains one."""
        return {k: x.replace("\x00", "") if isinstance(x, str) else x for k, x in v.items()} if isinstance(v, dict) else v


Language = Literal["en", "ms"]
Region = Annotated[str, StringConstraints(pattern=r"^[A-Z]{2}$")]


class AnalyzeIn(In):
    content: Str(1, 10_000)
    language: Language = "en"
    home: Region = Field("MY", description="Country assumed for phone numbers without a country code.")


class BatchIn(In):
    kind: Literal["url", "phone"]
    items: Annotated[list[Str(1, 2_048)], Field(min_length=1, max_length=20)]
    language: Language = "en"
    home: Region = "MY"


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
    result: Analysis


class BatchItem(BaseModel):
    content: str
    result: Analysis


class BatchOut(BaseModel):
    items: list[BatchItem]


class Msg(BaseModel):
    message: str


InstallId = Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9_-]{20,64}$")]


class ReportIn(In):
    install_id: InstallId = Field(description="Random value made by the app. Only a keyed hash of it is kept.")
    kind: Literal["message", "url", "phone"]
    value: Str(1, 10_000)
    category: Str(1, 40)
    note: Annotated[str, StringConstraints(strip_whitespace=True, max_length=500)] = ""


class ForgetIn(In):
    install_id: InstallId
