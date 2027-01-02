import time
import logging
from contextvars import ContextVar
from typing import Optional
import config
from langfuse_client import trace_ai_call
from utils.guardrails import strip_reasoning
from utils.style_names import neutral_text, style_label
from models.errors import AIServiceError, ErrorResponse, ERROR_TIMEOUT, ERROR_RATE_LIMIT, ERROR_SCHEMA_INVALID

logger = logging.getLogger(__name__)

# Per-request usage accumulator: populated by complete() and emitted as
# response headers by main.py so the backend can record token usage without
# changing any public JSON response contract.
_usage_acc: ContextVar[Optional[dict]] = ContextVar("ai_usage_acc", default=None)


def reset_usage_acc() -> dict:
    acc = {
        "input_tokens": 0,
        "output_tokens": 0,
        "calls": 0,
        "model": None,
        "provider": config.AI_PROVIDER,
        "reported": False,
        "fallback": False,
    }
    _usage_acc.set(acc)
    return acc


def get_usage_acc() -> dict:
    return _usage_acc.get() or {}


def record_usage_in_acc(model: str, input_tokens: int, output_tokens: int, provider: Optional[str] = None) -> None:
    acc = _usage_acc.get()
    if acc is None:
        return
    acc["calls"] = acc.get("calls", 0) + 1
    acc["model"] = model
    if provider:
        acc["provider"] = provider
    if input_tokens or output_tokens:
        acc["reported"] = True
        acc["input_tokens"] = acc.get("input_tokens", 0) + int(input_tokens)
        acc["output_tokens"] = acc.get("output_tokens", 0) + int(output_tokens)

# ---------------------------------------------------------------------------
# Module-level async clients, one per (provider, key), reused on every request
# ---------------------------------------------------------------------------
_clients: dict[str, object] = {}   # "main" and "backup"


def _make_client(provider: str, api_key: str):
    # Retry authority is the application layer (utils/retry.py). SDK retries are
    # off: they multiplied with ours (3 x 3 = 9 calls) and could block ~75s.
    if provider == "groq":
        from groq import AsyncGroq
        import httpx
        timeout = httpx.Timeout(connect=5.0, read=25.0, write=5.0, pool=5.0)
        return AsyncGroq(api_key=api_key, max_retries=0, timeout=timeout)
    if provider == "openai":
        from openai import AsyncOpenAI
        return AsyncOpenAI(api_key=api_key, max_retries=0, timeout=25.0)
    if provider == "anthropic":
        from anthropic import AsyncAnthropic
        return AsyncAnthropic(api_key=api_key, max_retries=0, timeout=25.0)
    if provider == "google":
        import google.generativeai as genai
        # This SDK keeps one global key, so main and backup cannot both be Google.
        genai.configure(api_key=api_key)
        return genai
    raise ValueError(f"Unknown provider: {provider}")


def init_ai_clients():
    _clients["main"] = _make_client(config.AI_PROVIDER, config.AI_API_KEY)
    logger.info(f"✅ AI provider ready: {config.AI_PROVIDER}")
    if config.BACKUP_ENABLED:
        _clients["backup"] = _make_client(config.BACKUP_PROVIDER, config.BACKUP_API_KEY)
        logger.info(f"✅ Backup AI ready: {config.BACKUP_PROVIDER} ({config.BACKUP_MODEL})")


# ---------------------------------------------------------------------------
# Internal provider call functions. Each returns (text, input_tokens, output_tokens).
# `slot` says which client to use: "main" or "backup".
# ---------------------------------------------------------------------------

async def _chat_completion(slot, system_prompt, user_prompt, model, **params) -> tuple[str, int, int]:
    response = await _clients[slot].chat.completions.create(
        model=model,
        messages=[
            {"role": "system", "content": system_prompt},
            {"role": "user",   "content": user_prompt},
        ],
        **params,
    )
    text = response.choices[0].message.content or ""
    input_tokens  = response.usage.prompt_tokens     if response.usage else 0
    output_tokens = response.usage.completion_tokens if response.usage else 0
    return text, input_tokens, output_tokens


async def _call_groq(system_prompt: str, user_prompt: str, model: str, temperature: float,
                     extra_params: Optional[dict] = None, slot: str = "main") -> tuple[str, int, int]:
    return await _chat_completion(slot, system_prompt, user_prompt, model,
                                  temperature=temperature, **(extra_params or {}))


# Current OpenAI and Anthropic models may refuse a custom temperature, so the
# calls below leave it at the provider's default.

async def _call_openai(system_prompt: str, user_prompt: str, model: str, temperature: float,
                       extra_params: Optional[dict] = None, slot: str = "main") -> tuple[str, int, int]:
    return await _chat_completion(slot, system_prompt, user_prompt, model, **(extra_params or {}))


async def _call_anthropic(system_prompt: str, user_prompt: str, model: str, temperature: float,
                          extra_params: Optional[dict] = None, slot: str = "main") -> tuple[str, int, int]:
    response = await _clients[slot].messages.create(
        model=model,
        max_tokens=(extra_params or {}).get("max_completion_tokens", 4096),
        system=system_prompt,
        messages=[{"role": "user", "content": user_prompt}],
    )
    # A reply can start with a non-text block, so take the text ones.
    text = "".join(b.text for b in response.content if getattr(b, "type", "") == "text")
    input_tokens  = response.usage.input_tokens  if response.usage else 0
    output_tokens = response.usage.output_tokens if response.usage else 0
    return text, input_tokens, output_tokens


async def _call_google(system_prompt: str, user_prompt: str, model: str, temperature: float,
                       extra_params: Optional[dict] = None, slot: str = "main") -> tuple[str, int, int]:
    genai = _clients[slot]
    # The system prompt is part of the model object, so it cannot be reused:
    # caching it by name gave every learner the first caller's writing style.
    gmodel = genai.GenerativeModel(model_name=model, system_instruction=system_prompt)
    response = await gmodel.generate_content_async(
        user_prompt,
        generation_config=genai.GenerationConfig(temperature=temperature),
        request_options={"timeout": 25},
    )
    text = response.text or ""
    # Google doesn't always expose token counts — default to 0
    input_tokens  = getattr(response.usage_metadata, "prompt_token_count",     0) or 0
    output_tokens = getattr(response.usage_metadata, "candidates_token_count", 0) or 0
    return text, input_tokens, output_tokens


# ---------------------------------------------------------------------------
# Provider dispatch table — avoids if/elif chain in complete()
# ---------------------------------------------------------------------------

_DISPATCH = {
    "groq":      _call_groq,
    "openai":    _call_openai,
    "anthropic": _call_anthropic,
    "google":    _call_google,
}


# ---------------------------------------------------------------------------
# Main-provider health: skip it for a while after repeated failures
# ---------------------------------------------------------------------------

_failures_in_a_row = 0
_skip_main_until = 0.0


def _main_is_resting() -> bool:
    return config.BACKUP_ENABLED and time.monotonic() < _skip_main_until


def _note_main_result(ok: bool) -> None:
    global _failures_in_a_row, _skip_main_until
    _failures_in_a_row = 0 if ok else _failures_in_a_row + 1
    if _failures_in_a_row >= config.BREAKER_FAILURES:
        _skip_main_until = time.monotonic() + config.BREAKER_SECONDS


# ---------------------------------------------------------------------------
# Public interface — the only function the pipeline ever calls
# ---------------------------------------------------------------------------

async def complete(
    system_prompt: str,
    user_prompt: str,
    model: str,
    temperature: float,
    stage: str,
    profile: str,
    extra_params: Optional[dict] = None,
) -> str:
    """
    Makes one AI completion call, normalised across all providers.
    When a backup AI is configured, the main provider gets one try and the
    backup takes over on any failure. Without one, the main provider is retried.
    Logs every successful call to Langfuse.
    Returns a plain str — pipeline never sees SDK objects.
    """

    # Last line of defence: no profile label reaches the provider or Langfuse.
    system_prompt = neutral_text(system_prompt)
    profile = style_label(profile)

    async def run(slot: str, provider: str, slot_model: str, retries: int) -> str:
        return await _complete_with(slot, provider, slot_model, retries, system_prompt, user_prompt,
                                    temperature, stage, profile, extra_params)

    if not _main_is_resting():
        try:
            text = await run("main", config.AI_PROVIDER, model, 0 if config.BACKUP_ENABLED else 2)
            _note_main_result(ok=True)
            return text
        except AIServiceError as e:
            _note_main_result(ok=False)
            if not config.BACKUP_ENABLED:
                raise
            logger.warning(f"Main AI failed on {stage} ({e.error_response.error_code}); using the backup")

    text = await run("backup", config.BACKUP_PROVIDER, config.BACKUP_MODEL, 1)
    acc = _usage_acc.get()
    if acc is not None:
        acc["fallback"] = True
    return text


async def _complete_with(slot, provider, model, retries, system_prompt, user_prompt,
                         temperature, stage, profile, extra_params) -> str:
    """One provider, with its own retries. Both prompts are already cleaned by complete()."""
    from utils.retry import with_retry

    call_fn = _DISPATCH.get(provider)
    if call_fn is None:
        raise AIServiceError(ErrorResponse(
            error_code="SCHEMA_INVALID",
            message=f"Unknown provider: {provider}",
            stage=stage,
        ))

    async def _attempt(attempt: int = 0) -> str:
        start = time.monotonic()
        try:
            # On schema retry, append a correction note to the user prompt
            prompt = user_prompt
            if attempt > 0:
                prompt += (
                    "\n\n[CORRECTION NOTE: Your previous response did not match "
                    "the required JSON schema. Return ONLY valid JSON, no markdown "
                    "fences, no extra text, exactly matching the schema specified.]"
                )

            text, input_tokens, output_tokens = await call_fn(
                system_prompt, prompt, model, temperature, extra_params,
                **({"slot": slot} if slot != "main" else {}),
            )
            text = strip_reasoning(text)

            latency_ms = (time.monotonic() - start) * 1000

            if not text.strip():
                raise AIServiceError(ErrorResponse(
                    error_code=ERROR_SCHEMA_INVALID,
                    message="Model returned an empty response.",
                    stage=stage,
                    retried=attempt > 0,
                ))

            # Record usage for the per-request response headers (backend accounting).
            record_usage_in_acc(model, input_tokens, output_tokens, provider)

            # Log successful call to Langfuse
            trace_ai_call(
                stage=stage,
                profile=profile,
                model=model,
                provider=provider,
                input_tokens=input_tokens,
                output_tokens=output_tokens,
                latency_ms=latency_ms,
                retried=attempt > 0,
                retry_cause=None,
            )

            return text

        except AIServiceError:
            raise  # already structured — let retry.py handle it

        except Exception as e:
            latency_ms = (time.monotonic() - start) * 1000
            error_str = str(e).lower()

            # Map provider SDK errors to our error codes
            if "429" in error_str or "rate limit" in error_str or "rate_limit" in error_str:
                # Carry a provider Retry-After hint when the SDK exception
                # exposes the HTTP response; utils/retry.py honors it (bounded).
                # Absent or non-numeric headers fall back to our own backoff.
                retry_after: Optional[float] = None
                provider_response = getattr(e, "response", None)
                if provider_response is not None and hasattr(provider_response, "headers"):
                    raw_retry_after = provider_response.headers.get("retry-after")
                    if raw_retry_after is not None:
                        try:
                            retry_after = float(raw_retry_after)
                        except (TypeError, ValueError):
                            retry_after = None
                raise AIServiceError(ErrorResponse(
                    error_code=ERROR_RATE_LIMIT,
                    message="AI provider rate limit reached.",
                    stage=stage,
                    retried=attempt > 0,
                    retry_after_seconds=retry_after,
                ))
            if "timeout" in error_str or "timed out" in error_str:
                raise AIServiceError(ErrorResponse(
                    error_code=ERROR_TIMEOUT,
                    message="AI model did not respond in time.",
                    stage=stage,
                    retried=attempt > 0,
                ))

            # Unexpected error — wrap it
            logger.error(f"Unexpected AI client error on {stage}: {e}")
            raise AIServiceError(ErrorResponse(
                error_code=ERROR_SCHEMA_INVALID,
                message=f"Unexpected error from AI provider: {str(e)}",
                stage=stage,
                retried=attempt > 0,
            ))

    return await with_retry(
        _attempt,
        stage=stage,
        profile=profile,
        model=model,
        provider=provider,
        max_retries=retries,
    )

