"""Relational schema. There are no accounts and scans are never stored."""
import uuid
from datetime import datetime

from sqlalchemy import JSON, DateTime, ForeignKey, Index, Integer, LargeBinary, String, Text, UniqueConstraint, Uuid, func
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    pass


def pk():
    return mapped_column(Uuid, primary_key=True, default=uuid.uuid4)


def now():
    return mapped_column(DateTime(timezone=True), server_default=func.now(), nullable=False)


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
    """Anonymous and unverified. Both hashes are keyed, so neither the phone nor the item can be read from them."""
    __tablename__ = "community_reports"
    __table_args__ = (Index("ix_report_match", "kind", "value_hash"), UniqueConstraint("reporter_hash", "kind", "value_hash", name="uq_report_once"))
    id: Mapped[uuid.UUID] = pk()
    reporter_hash: Mapped[str] = mapped_column(String(64), index=True)
    kind: Mapped[str] = mapped_column(String(10))
    value_hash: Mapped[str] = mapped_column(String(64))
    payload: Mapped[bytes] = mapped_column(LargeBinary)
    category: Mapped[str] = mapped_column(String(40))
    status: Mapped[str] = mapped_column(String(12), default="unverified", server_default="unverified")
    created_at: Mapped[datetime] = now()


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


class Announcement(Base):
    """App versions already announced, so a restart never sends the same notice twice."""
    __tablename__ = "announcements"
    version: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=False)
    created_at: Mapped[datetime] = now()
