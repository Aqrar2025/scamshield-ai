"""remove accounts and stored scans, make reports anonymous

Everything tied to a person is deleted. Older reports are dropped too, because they were linked to accounts.

Revision ID: 0002
Revises: 0001
"""
import sqlalchemy as sa

from alembic import op

revision = "0002"
down_revision = "0001"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.execute("DELETE FROM community_reports")
    op.drop_constraint("uq_report_once", "community_reports", type_="unique")
    op.drop_index("ix_community_reports_user_id", table_name="community_reports")
    for c in ("user_id", "region", "demo"):
        op.drop_column("community_reports", c)
    op.add_column("community_reports", sa.Column("reporter_hash", sa.String(64), nullable=False))
    op.create_index("ix_community_reports_reporter_hash", "community_reports", ["reporter_hash"])
    op.create_unique_constraint("uq_report_once", "community_reports", ["reporter_hash", "kind", "value_hash"])
    for t in ("scan_indicators", "scan_records", "user_preferences", "refresh_tokens", "one_time_codes", "research_records", "audit_logs", "users"):
        op.drop_table(t)


def downgrade() -> None:
    raise RuntimeError("The account data was deleted and cannot be restored")
