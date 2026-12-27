"""All configuration comes from environment variables (or a git-ignored .env)."""
from functools import lru_cache

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")
    environment: str = "development"           # development | test | production
    database_url: str = "postgresql+psycopg://scamshield@localhost/scamshield"
    data_key: str = ""                         # Fernet key for reports; required in production
    rate_analyze_per_minute: int = 40          # items, so a batch of 20 counts as 20
    rate_report_per_minute: int = 8
    batch_max: int = 20
    report_min_devices: int = 3                # a reported item shows up only after this many different phones
    report_retention_days: int = 365
    trust_proxy: bool = False                  # read X-Forwarded-For only behind a proxy you control
    max_body_bytes: int = 64_000
    threshold_caution: int | None = None       # override the calibrated defaults in shared/detection.json
    threshold_high: int | None = None
    threshold_critical: int | None = None
    scamai_api_key: str = ""                   # a universal key from your scam.ai dashboard; empty = not used
    scamai_url: str = "https://api.scam.ai/v1/checks"
    scamai_timeout: float = 60
    scamai_daily_limit: int = 500              # checks cost credits, so spending is capped per day
    rdap_enabled: bool = True                  # asks the public domain registry for a domain's age
    lists_enabled: bool = True                 # Bank Negara and Securities Commission alert lists
    bnm_url: str = "https://api.bnm.gov.my/public/consumer-alert"
    feed_urls: str = ""                        # comma-separated plain-text phishing feeds you are licensed to use
    llm_provider: str = "none"                 # none | ollama | openai (any OpenAI-compatible server)
    llm_url: str = "http://localhost:11434"
    llm_model: str = "qwen2.5:3b"
    llm_api_key: str = ""
    language_model: str = "portable"           # portable | transformer
    transformer_dir: str = "ml/checkpoints/transformer"
    cors_origins: str = Field(default="", description="comma-separated; empty = no browser access")
    latest_app_version: int = 0                # newest app versionCode; the app prompts to update when it is behind
    fcm_service_account_b64: str = ""          # Firebase private key file, base64 on one line; empty = no push messages
    release_url: str = "https://github.com/Aqrar2025/scamshield-ai/releases/latest"  # where to send people to update

    @model_validator(mode="after")
    def check(self):
        if self.environment == "production" and not self.data_key:
            raise ValueError("DATA_KEY is required in production")
        return self

    def thresholds(self) -> dict:
        return {k: v for k, v in dict(caution=self.threshold_caution, high=self.threshold_high, critical=self.threshold_critical).items() if v is not None}


@lru_cache
def settings() -> Settings:
    return Settings()
