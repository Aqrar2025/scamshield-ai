"""Relational schema. Personal rows hang off users and cascade; research_records has no link to a person."""
import uuid
from datetime import date, datetime

from sqlalchemy import JSON, Boolean, CheckConstraint, Date, DateTime, Float, ForeignKey, Index, Integer, LargeBinary, String, Text, UniqueConstraint, Uuid, func
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    pass


def pk():
    return mapped_column(Uuid, primary_key=True, default=uuid.uuid4)


def now():
    return mapped_column(DateTime(timezone=True), server_default=func.now(), nullable=False)


def owner(nullable=False, on="CASCADE"):
    return mapped_column(Uuid, ForeignKey("users.id", ondelete=on), nullable=nullable, index=True)


class User(Base):
    __tablename__ = "users"
    id: Mapped[uuid.UUID] = pk()
    email: Mapped[str] = mapped_column(String(254), unique=True)
    password_hash: Mapped[str] = mapped_column(String(255))
    display_name: Mapped[str] = mapped_column(String(60), default="")
    is_moderator: Mapped[bool] = mapped_column(Boolean, default=False, server_default="false")
    email_verified_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    created_at: Mapped[datetime] = now()


class UserPreference(Base):
    __tablename__ = "user_preferences"
    user_id: Mapped[uuid.UUID] = mapped_column(Uuid, ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    language: Mapped[str] = mapped_column(String(5), default="en")
    retention_days: Mapped[int] = mapped_column(Integer, default=180)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), server_default=func.now(), onupdate=func.now())


class RefreshToken(Base):
    __tablename__ = "refresh_tokens"
    id: Mapped[uuid.UUID] = pk()
    user_id: Mapped[uuid.UUID] = owner()
    family: Mapped[uuid.UUID] = mapped_column(Uuid, index=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    revoked_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    created_at: Mapped[datetime] = now()


class OneTimeCode(Base):
    __tablename__ = "one_time_codes"
    id: Mapped[uuid.UUID] = pk()
    user_id: Mapped[uuid.UUID] = owner()
    purpose: Mapped[str] = mapped_column(String(10))
    code_hash: Mapped[str] = mapped_column(String(64))
    attempts: Mapped[int] = mapped_column(Integer, default=0)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    created_at: Mapped[datetime] = now()


class ScanRecord(Base):
    __tablename__ = "scan_records"
    __table_args__ = (Index("ix_scans_owner_time", "user_id", "created_at"), CheckConstraint("score BETWEEN 0 AND 100", name="ck_scan_score"))
    id: Mapped[uuid.UUID] = pk()
    user_id: Mapped[uuid.UUID] = mapped_column(Uuid, ForeignKey("users.id", ondelete="CASCADE"))
    type: Mapped[str] = mapped_column(String(10))
    score: Mapped[int] = mapped_column(Integer)
    level: Mapped[str] = mapped_column(String(10))
    category: Mapped[str] = mapped_column(String(40))
    payload: Mapped[bytes] = mapped_column(LargeBinary)  # encrypted content + full result
    model_version: Mapped[str] = mapped_column(String(60))
    created_at: Mapped[datetime] = now()
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), index=True)


class ScanIndicator(Base):
    __tablename__ = "scan_indicators"
    id: Mapped[uuid.UUID] = pk()
    scan_id: Mapped[uuid.UUID] = mapped_column(Uuid, ForeignKey("scan_records.id", ondelete="CASCADE"), index=True)
    indicator: Mapped[str] = mapped_column(String(40))
    source: Mapped[str] = mapped_column(String(10))
    status: Mapped[str] = mapped_column(String(12))
    weight: Mapped[float] = mapped_column(Float)


class ThreatIntelligence(Base):
    """Verified entries only: imported from an official or licensed list, with its source."""
    __tablename__ = "threat_intelligence"
    __table_args__ = (UniqueConstraint("kind", "value", "source", name="uq_threat"), Index("ix_threat_lookup", "kind", "value"))
    id: Mapped[uuid.UUID] = pk()
    kind: Mapped[str] = mapped_column(String(10))  # url | phone | name
    value: Mapped[str] = mapped_column(String(500))
    name: Mapped[str] = mapped_column(String(500))
    source: Mapped[str] = mapped_column(String(80), index=True)
    added_on: Mapped[str] = mapped_column(String(20), default="")
    fetched_at: Mapped[datetime] = now()


class CommunityReport(Base):
    """Unverified. value_hash allows matching without exposing what was reported."""
    __tablename__ = "community_reports"
    __table_args__ = (Index("ix_report_match", "kind", "value_hash"), UniqueConstraint("user_id", "kind", "value_hash", name="uq_report_once"))
    id: Mapped[uuid.UUID] = pk()
    user_id: Mapped[uuid.UUID | None] = owner(True, "SET NULL")
    kind: Mapped[str] = mapped_column(String(10))
    value_hash: Mapped[str] = mapped_column(String(64))
    payload: Mapped[bytes] = mapped_column(LargeBinary)
    category: Mapped[str] = mapped_column(String(40))
    region: Mapped[str] = mapped_column(String(30), default="")
    status: Mapped[str] = mapped_column(String(12), default="unverified", server_default="unverified")
    demo: Mapped[bool] = mapped_column(Boolean, default=False, server_default="false")
    created_at: Mapped[datetime] = now()


class ResearchRecord(Base):
    """Anonymised, opt-in. No user, no content, no time of day."""
    __tablename__ = "research_records"
    id: Mapped[uuid.UUID] = pk()
    day: Mapped[date] = mapped_column(Date, index=True)
    type: Mapped[str] = mapped_column(String(10))
    score: Mapped[int] = mapped_column(Integer)
    level: Mapped[str] = mapped_column(String(10))
    category: Mapped[str] = mapped_column(String(40))
    indicators: Mapped[list] = mapped_column(JSON)
    model_version: Mapped[str] = mapped_column(String(60))
    demo: Mapped[bool] = mapped_column(Boolean, default=False, server_default="false")


class ModelVersion(Base):
    __tablename__ = "model_versions"
    version: Mapped[str] = mapped_column(String(60), primary_key=True)
    description: Mapped[str] = mapped_column(Text, default="")
    checksum: Mapped[str] = mapped_column(String(64))
    created_at: Mapped[datetime] = now()


class ModelEvaluation(Base):
    __tablename__ = "model_evaluations"
    id: Mapped[uuid.UUID] = pk()
    version: Mapped[str] = mapped_column(String(60), ForeignKey("model_versions.version", ondelete="CASCADE"), index=True)
    dataset: Mapped[str] = mapped_column(String(80))
    metrics: Mapped[dict] = mapped_column(JSON)
    created_at: Mapped[datetime] = now()


class AuditLog(Base):
    """Security events. Actors are stored as a keyed hash; message contents are never logged."""
    __tablename__ = "audit_logs"
    id: Mapped[uuid.UUID] = pk()
    actor: Mapped[str] = mapped_column(String(64), index=True)
    action: Mapped[str] = mapped_column(String(40))
    created_at: Mapped[datetime] = now()
