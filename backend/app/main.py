"""ScamShield AI API. Run: uvicorn app.main:app  (docs at /docs)"""
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from sqlalchemy.exc import SQLAlchemyError

from .config import settings
from .engine import get_analyzer
from .services import language_models

log = logging.getLogger("scamshield")


@asynccontextmanager
async def lifespan(_: FastAPI):
    log.info("model %s", language_models.install(get_analyzer()))
    yield


class BodyLimit:
    """Rejects oversized requests, including chunked ones that hide their size."""

    def __init__(self, app, limit: int):
        self.app, self.limit = app, limit

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        size = dict(scope["headers"]).get(b"content-length", b"0")
        if size.isdigit() and int(size) > self.limit:
            return await JSONResponse({"detail": "Request is too large"}, 413)(scope, receive, send)
        seen = 0

        async def counted():
            nonlocal seen
            m = await receive()
            seen += len(m.get("body", b""))
            return {"type": "http.disconnect"} if seen > self.limit else m
        await self.app(scope, counted, send)


def create_app() -> FastAPI:
    s = settings()
    app = FastAPI(title="ScamShield AI", version="1.0.0", lifespan=lifespan,
                  description="Explainable scam detection for Malaysia. Scores are estimates, never proof, and a low score does not mean safe.")
    app.add_middleware(BodyLimit, limit=s.max_body_bytes)
    if s.cors_origins:
        app.add_middleware(CORSMiddleware, allow_origins=[o.strip() for o in s.cors_origins.split(",")], allow_methods=["GET", "POST", "PATCH", "DELETE"], allow_headers=["Authorization", "Content-Type"])

    @app.middleware("http")
    async def headers(request: Request, call_next):
        r = await call_next(request)
        r.headers["X-Content-Type-Options"] = "nosniff"
        r.headers["Referrer-Policy"] = "no-referrer"
        r.headers["Cache-Control"] = "no-store"
        if s.environment == "production":
            r.headers["Strict-Transport-Security"] = "max-age=31536000"
        return r

    @app.exception_handler(RequestValidationError)
    async def invalid(_: Request, e: RequestValidationError):
        # Never echo the input back or into logs: it may hold a password or a private message.
        return JSONResponse({"detail": [{"field": ".".join(str(x) for x in i["loc"][1:]), "problem": i["type"]} for i in e.errors()]}, 422)

    @app.exception_handler(SQLAlchemyError)
    async def database(_: Request, e: SQLAlchemyError):
        log.error("database error: %s", type(e).__name__)
        return JSONResponse({"detail": "The server had a problem"}, 503)

    from .api import analyze, public
    app.include_router(public.system)
    if s.edge_mode:
        app.include_router(analyze.edge)
    else:
        from .api import auth, records
        for r in (analyze.router, auth.router, auth.me, records.scans, records.reports, public.intelligence):
            app.include_router(r)
    return app


app = create_app()
