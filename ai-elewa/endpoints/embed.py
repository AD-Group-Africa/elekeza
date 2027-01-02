"""
Turns lesson text into embeddings (lists of numbers that place similar texts
close together) for the backend's lesson search. Off until EMBEDDING_API_KEY is
set. Internal only, like every endpoint except /health.
"""
import logging
from typing import Annotated

from fastapi import APIRouter, Request
from pydantic import BaseModel, Field

import config
from ai_client import record_usage_in_acc
from models.errors import ERROR_RATE_LIMIT, ERROR_SCHEMA_INVALID, ERROR_TIMEOUT, ErrorResponse
from utils.error_handler import error_json_response

logger = logging.getLogger(__name__)
router = APIRouter()

PROVIDER_NAME = "embeddings"


class EmbedRequest(BaseModel):
    texts: list[Annotated[str, Field(min_length=1, max_length=4_000)]] = Field(..., min_length=1, max_length=64)


class EmbedResponse(BaseModel):
    model: str
    vectors: list[list[float]]


@router.get("/ai/embed/status")
async def embed_status():
    """Lets the backend find out, without a paid call, whether lesson search can run."""
    return {
        "enabled": bool(config.EMBEDDING_API_KEY),
        "model": config.EMBEDDING_MODEL,
        "dimensions": config.EMBEDDING_DIMENSIONS,
    }


def _error(code: str, message: str):
    return error_json_response(ErrorResponse(error_code=code, message=message, stage="embed"))


@router.post("/ai/embed", response_model=EmbedResponse)
async def embed(body: EmbedRequest, request: Request):
    if not config.EMBEDDING_API_KEY:
        return _error("EMBEDDINGS_OFF", "EMBEDDING_API_KEY is not set.")
    try:
        response = await request.app.state.http_client.post(
            f"{config.EMBEDDING_BASE_URL}/embeddings",
            headers={"Authorization": f"Bearer {config.EMBEDDING_API_KEY}"},
            json={
                "model": config.EMBEDDING_MODEL,
                "input": body.texts,
                "dimensions": config.EMBEDDING_DIMENSIONS,
                "encoding_format": "float",
            },
        )
    except Exception as e:
        logger.warning(f"Embedding provider unreachable: {type(e).__name__}")
        return _error(ERROR_TIMEOUT, "The embedding provider did not answer.")

    if response.status_code != 200:
        # The body can repeat the lesson text, so only the status is logged.
        logger.warning(f"Embedding provider returned {response.status_code}")
        # 400: this text was refused, others may be fine. The backend skips the lesson.
        code = {429: ERROR_RATE_LIMIT, 400: ERROR_SCHEMA_INVALID}.get(response.status_code, "EMBEDDING_FAILED")
        return _error(code, f"The embedding provider returned {response.status_code}.")

    data = response.json()
    rows = sorted(data.get("data", []), key=lambda row: row["index"])
    vectors = [row["embedding"] for row in rows]
    if len(vectors) != len(body.texts) or any(len(v) != config.EMBEDDING_DIMENSIONS for v in vectors):
        return _error("EMBEDDING_FAILED", "The embedding provider returned an unexpected shape.")
    record_usage_in_acc(config.EMBEDDING_MODEL, data.get("usage", {}).get("prompt_tokens", 0), 0, PROVIDER_NAME)
    return EmbedResponse(model=config.EMBEDDING_MODEL, vectors=vectors)
