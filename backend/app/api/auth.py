import hashlib

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException
from sqlalchemy import select, update
from sqlalchemy.exc import IntegrityError

from ..config import settings
from ..db import Session, get_db
from ..models import RefreshToken, User, UserPreference
from ..schemas import EmailIn, LoginIn, MeOut, Msg, PasswordIn, PrefIn, RefreshIn, RegisterIn, ResetIn, TokenOut, VerifyIn
from ..security import access_token, audit, current_user, hash_password, issue_code, limit_auth, new_refresh, revoke_all, rotate_refresh, use_code, utcnow, verify_password
from ..services.mail import send_code

router = APIRouter(prefix="/api/v1/auth", tags=["account"], dependencies=[Depends(limit_auth)])
me = APIRouter(prefix="/api/v1/me", tags=["account"])
SENT = "If the address can receive it, a code is on its way."


def by_email(db: Session, email: str) -> User | None:
    return db.scalar(select(User).where(User.email == email.strip().lower()))


def tokens(db: Session, u: User, refresh: str) -> TokenOut:
    return TokenOut(access_token=access_token(u), refresh_token=refresh, expires_in=settings().access_minutes * 60, email_verified=u.email_verified_at is not None, display_name=u.display_name)


@router.post("/register", status_code=201, response_model=Msg, summary="Create an account and email a code")
def register(b: RegisterIn, bg: BackgroundTasks, db: Session = Depends(get_db)):
    """Answers the same way whether or not the address already has an account."""
    pw = hash_password(b.password)
    if by_email(db, b.email) is None:
        u = User(email=b.email.lower(), password_hash=pw, display_name=b.display_name)
        db.add(u)
        try:
            db.flush()
        except IntegrityError:
            db.rollback()
            return Msg(message=SENT)
        db.add(UserPreference(user_id=u.id, retention_days=settings().scan_retention_days))
        code = issue_code(db, u, "verify")
        audit(db, str(u.id), "register")
        db.commit()
        bg.add_task(send_code, u.email, "verify", code)
    return Msg(message=SENT)


@router.post("/login", response_model=TokenOut)
def login(b: LoginIn, db: Session = Depends(get_db)):
    u = by_email(db, b.email)
    if not verify_password(u.password_hash if u else None, b.password):
        audit(db, b.email.lower(), "login_failed")
        db.commit()
        raise HTTPException(401, "Email and password do not match")
    r = new_refresh(db, u.id)
    audit(db, str(u.id), "login")
    db.commit()
    return tokens(db, u, r)


@router.post("/refresh", response_model=TokenOut)
def refresh(b: RefreshIn, db: Session = Depends(get_db)):
    u, r = rotate_refresh(db, b.refresh_token)
    db.commit()
    return tokens(db, u, r)


@router.post("/logout", response_model=Msg)
def logout(b: RefreshIn, db: Session = Depends(get_db)):
    fam = db.scalar(select(RefreshToken.family).where(RefreshToken.token_hash == hashlib.sha256(b.refresh_token.encode()).hexdigest()))
    if fam:
        db.execute(update(RefreshToken).where(RefreshToken.family == fam, RefreshToken.revoked_at.is_(None)).values(revoked_at=utcnow()))
        db.commit()
    return Msg(message="Logged out")


@router.post("/verify", response_model=Msg)
def verify(b: VerifyIn, db: Session = Depends(get_db)):
    u = by_email(db, b.email)
    use_code(db, u, "verify", b.code)
    u.email_verified_at = utcnow()
    db.commit()
    return Msg(message="Email verified")


@router.post("/verify/resend", response_model=Msg)
def resend(b: EmailIn, bg: BackgroundTasks, db: Session = Depends(get_db)):
    u = by_email(db, b.email)
    if u and u.email_verified_at is None:
        code = issue_code(db, u, "verify")
        db.commit()
        bg.add_task(send_code, u.email, "verify", code)
    return Msg(message=SENT)


@router.post("/forgot", response_model=Msg)
def forgot(b: EmailIn, bg: BackgroundTasks, db: Session = Depends(get_db)):
    if u := by_email(db, b.email):
        code = issue_code(db, u, "reset")
        audit(db, str(u.id), "reset_requested")
        db.commit()
        bg.add_task(send_code, u.email, "reset", code)
    return Msg(message=SENT)


@router.post("/reset", response_model=Msg)
def reset(b: ResetIn, db: Session = Depends(get_db)):
    u = by_email(db, b.email)
    use_code(db, u, "reset", b.code)
    u.password_hash = hash_password(b.new_password)
    u.email_verified_at = u.email_verified_at or utcnow()
    revoke_all(db, u.id)
    audit(db, str(u.id), "password_reset")
    db.commit()
    return Msg(message="Password changed. Log in again.")


def me_out(db: Session, u: User) -> MeOut:
    p = db.get(UserPreference, u.id)
    return MeOut(id=str(u.id), email=u.email, display_name=u.display_name, email_verified=u.email_verified_at is not None, language=p.language if p else "en", retention_days=p.retention_days if p else settings().scan_retention_days)


@me.get("", response_model=MeOut)
def read_me(u: User = Depends(current_user), db: Session = Depends(get_db)):
    return me_out(db, u)


@me.patch("", response_model=MeOut)
def update_me(b: PrefIn, u: User = Depends(current_user), db: Session = Depends(get_db)):
    p = db.get(UserPreference, u.id) or UserPreference(user_id=u.id)
    if b.display_name is not None:
        u.display_name = b.display_name
    if b.language:
        p.language = b.language
    if b.retention_days:
        p.retention_days = b.retention_days
    db.add(p)
    db.commit()
    return me_out(db, u)


@me.delete("", response_model=Msg, dependencies=[Depends(limit_auth)])
def delete_me(b: PasswordIn, u: User = Depends(current_user), db: Session = Depends(get_db)):
    """Erases the account, scans, codes and sessions. Reports stay, detached from the person."""
    if not verify_password(u.password_hash, b.password):
        raise HTTPException(401, "Password does not match")
    audit(db, str(u.id), "account_deleted")
    db.delete(u)
    db.commit()
    return Msg(message="Account deleted")
