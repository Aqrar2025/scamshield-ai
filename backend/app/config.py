"""All configuration comes from environment variables (or a git-ignored .env)."""
from functools import lru_cache

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")
    environment: str = "development"           # development | test | production
    edge_mode: bool = False                    # Raspberry Pi: analysis and status only, no database, no accounts
    database_url: str = "postgresql+psycopg://scamshield@localhost/scamshield"
    jwt_secret: str = ""                       # required outside development, 32+ characters
    data_key: str = ""                         # Fernet key for stored scan content and report values
    access_minutes: int = 15
    refresh_days: int = 30
    scan_retention_days: int = 180
    rate_analyze_per_minute: int = 40
    rate_auth_per_minute: int = 8
    trust_proxy: bool = False                  # read X-Forwarded-For only behind a proxy you control
    max_body_bytes: int = 64_000
    threshold_caution: int | None = None       # override the calibrated defaults in shared/detection.json
    threshold_high: int | None = None
    threshold_critical: int | None = None
    region_min_group: int = 5                  # states with fewer reports are hidden
    rdap_enabled: bool = True                  # asks the public domain registry for a domain's age
    bnm_enabled: bool = True
    bnm_url: str = "https://api.bnm.gov.my/public/consumer-alert"
    feed_urls: str = ""                        # comma-separated plain-text phishing feeds you are licensed to use
    smtp_host: str = ""
    smtp_port: int = 587
    smtp_user: str = ""
    smtp_password: str = ""
    smtp_from: str = "ScamShield AI <no-reply@localhost>"
    mail_outbox: str = "outbox"                # development only: mail is written here when SMTP is not set
    llm_provider: str = "none"                 # none | ollama | openai (any OpenAI-compatible server)
    llm_url: str = "http://localhost:11434"
    llm_model: str = "qwen2.5:3b"
    llm_api_key: str = ""
    language_model: str = "portable"           # portable | transformer
    transformer_dir: str = "ml/checkpoints/transformer"
    cors_origins: str = Field(default="", description="comma-separated; empty = no browser access")

    @model_validator(mode="after")
    def check(self):
        if self.environment == "production" and not self.edge_mode and (len(self.jwt_secret) < 32 or not self.data_key):
            raise ValueError("JWT_SECRET (32+ characters) and DATA_KEY are required in production")
        return self

    def thresholds(self) -> dict:
        return {k: v for k, v in dict(caution=self.threshold_caution, high=self.threshold_high, critical=self.threshold_critical).items() if v is not None}


@lru_cache
def settings() -> Settings:
    return Settings()
