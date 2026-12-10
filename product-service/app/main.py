import logging
import re
import uuid
from contextlib import (
    asynccontextmanager,
)
from contextvars import ContextVar

import httpx

from fastapi import FastAPI, Request

from app.api.v1.api import (
    api_router,
)

from app.core.config import (
    settings,
)

from app.db.init_db import (
    init_db,
)

from app.db.seed import (
    seed_database,
)


# Identificador de correlación: se registra y se reenvía al servicio de usuarios.
request_id: ContextVar[str] = ContextVar("request_id", default="")
access_log = logging.getLogger("uvicorn.error")


async def forward_request_id(request: httpx.Request) -> None:
    if request_id.get():
        request.headers["X-Request-ID"] = request_id.get()


@asynccontextmanager
async def lifespan(
    app: FastAPI,
):

    print("🚀 Iniciando Product Service...")

    # ========================================
    # Base de datos
    # ========================================

    init_db()

    if settings.ENABLE_SEED:

        seed_database()

    # ========================================
    # Cliente HTTP compartido para
    # comunicación con User Service
    # ========================================

    timeout = httpx.Timeout(
        settings.USER_SERVICE_TIMEOUT_SECONDS,
        connect=2.0,
    )

    app.state.user_service_client = httpx.AsyncClient(
        base_url=(settings.USER_SERVICE_URL.rstrip("/")),
        timeout=timeout,
        follow_redirects=False,
        event_hooks={"request": [forward_request_id]},
    )

    print("✅ Product Service inicializado")

    try:

        yield

    finally:

        await app.state.user_service_client.aclose()

        print("🛑 Product Service detenido")


# Swagger bajo un prefijo propio del servicio para que el gateway lo enrute
# sin chocar con el /docs de los otros microservicios.
app = FastAPI(
    title=settings.APP_NAME,
    version=settings.APP_VERSION,
    description=("Microservicio de gestión " "de productos y categorías"),
    lifespan=lifespan,
    docs_url="/docs/products",
    openapi_url="/docs/products/openapi.json",
    redoc_url=None,
)


@app.middleware("http")
async def correlation(request: Request, call_next):
    received = request.headers.get("x-request-id", "")
    current = received if re.fullmatch(r"[A-Za-z0-9-]{1,64}", received) else str(uuid.uuid4())
    request_id.set(current)
    response = await call_next(request)
    response.headers["X-Request-ID"] = current
    if request.url.path != "/health":
        access_log.info("requestId=%s %s %s status=%s", current, request.method,
                        request.url.path, response.status_code)
    return response


# ============================================
# Health público
# ============================================


@app.get(
    "/health",
    tags=["Health"],
)
def health():

    return {
        "status": "ok",
        "service": settings.APP_NAME,
    }


# ============================================
# API
# ============================================

app.include_router(
    api_router,
    prefix=settings.API_V1_STR,
)
