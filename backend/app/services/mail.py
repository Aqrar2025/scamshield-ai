"""Sends one-time codes by SMTP. Without SMTP in development, mail is written to a local folder instead."""
import logging
import smtplib
import uuid
from email.message import EmailMessage
from pathlib import Path

from ..config import settings

log = logging.getLogger("scamshield.mail")
TEXT = {
    "verify": ("Your ScamShield AI verification code", "Your code is {code}. It works for 15 minutes.\n\nIf you did not create an account, ignore this email.\n\nKod anda ialah {code}. Ia sah selama 15 minit.\n"),
    "reset": ("Reset your ScamShield AI password", "Your code is {code}. It works for 15 minutes.\n\nIf you did not ask for this, ignore this email. Your password has not changed.\n\nKod anda ialah {code}. Ia sah selama 15 minit.\n"),
}


def send_code(to: str, purpose: str, code: str) -> None:
    s = settings()
    subject, body = TEXT[purpose]
    m = EmailMessage()
    m["Subject"], m["From"], m["To"] = subject, s.smtp_from, to
    m.set_content(body.format(code=code))
    if s.smtp_host:
        try:
            with smtplib.SMTP(s.smtp_host, s.smtp_port, timeout=15) as c:
                c.starttls()
                if s.smtp_user:
                    c.login(s.smtp_user, s.smtp_password)
                c.send_message(m)
        except (smtplib.SMTPException, OSError):
            log.error("mail delivery failed")  # no address, no code
    elif s.environment != "production":
        d = Path(s.mail_outbox)
        d.mkdir(parents=True, exist_ok=True)
        (d / f"{uuid.uuid4()}.eml").write_bytes(m.as_bytes())
    else:
        log.error("SMTP_HOST is not set; codes cannot be delivered")
