import asyncio
import json
from types import SimpleNamespace

import pytest

import config
from endpoints.embed import EmbedRequest, embed


def run(monkeypatch, status=200, vectors=None, key="k"):
    monkeypatch.setattr(config, "EMBEDDING_API_KEY", key)
    sent = {}

    async def post(url, headers, json):
        sent.update(url=url, body=json)
        data = [{"index": i, "embedding": v} for i, v in enumerate(vectors or [])]
        return SimpleNamespace(status_code=status, json=lambda: {"data": data[::-1], "usage": {"prompt_tokens": 9}})

    request = SimpleNamespace(app=SimpleNamespace(state=SimpleNamespace(http_client=SimpleNamespace(post=post))))
    return asyncio.run(embed(EmbedRequest(texts=["one", "two"]), request)), sent


def vector(value):
    return [value] * config.EMBEDDING_DIMENSIONS


def test_vectors_come_back_in_the_order_of_the_texts(monkeypatch):
    response, sent = run(monkeypatch, vectors=[vector(1.0), vector(2.0)])
    assert [v[0] for v in response.vectors] == [1.0, 2.0]
    assert sent["body"]["dimensions"] == config.EMBEDDING_DIMENSIONS


@pytest.mark.parametrize("kwargs,http_status,code", [
    ({"key": ""}, 500, "EMBEDDINGS_OFF"),
    ({"status": 429}, 429, "RATE_LIMIT"),
    ({"status": 400}, 422, "SCHEMA_INVALID"),
    ({"status": 503}, 500, "EMBEDDING_FAILED"),
    ({"vectors": [[1.0], [2.0]]}, 500, "EMBEDDING_FAILED"),
    ({"vectors": [vector(1.0)]}, 500, "EMBEDDING_FAILED"),
])
def test_failures_have_a_code_the_backend_understands(monkeypatch, kwargs, http_status, code):
    response, _ = run(monkeypatch, **kwargs)
    assert response.status_code == http_status
    content = getattr(response, "content", None) or json.loads(response.body)
    assert content["error_code"] == code
