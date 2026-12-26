from functools import lru_cache

from sqlalchemy import create_engine
from sqlalchemy.orm import Session, sessionmaker

from .config import settings


@lru_cache
def factory() -> sessionmaker:
    return sessionmaker(create_engine(settings().database_url, pool_pre_ping=True), expire_on_commit=False)


def get_db():
    with factory()() as s:
        yield s


__all__ = ["Session", "factory", "get_db"]
