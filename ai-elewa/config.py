import os
from dotenv import load_dotenv

load_dotenv()

# ---------------------------------------------------------------------------
# Provider selection â€” read once at startup, fail fast if invalid
# ---------------------------------------------------------------------------

AI_PROVIDER = os.getenv("AI_PROVIDER", "").lower()

SUPPORTED_PROVIDERS = {"groq", "openai", "anthropic", "google"}

if AI_PROVIDER not in SUPPORTED_PROVIDERS:
    raise ValueError(
        f"AI_PROVIDER='{AI_PROVIDER}' is not supported. "
        f"Must be one of: {', '.join(sorted(SUPPORTED_PROVIDERS))}. "
        f"Check your .env file."
    )

AI_API_KEY = os.getenv("AI_API_KEY", "")
if not AI_API_KEY:
    raise ValueError("AI_API_KEY is missing or empty. Check your .env file.")

# ---------------------------------------------------------------------------
# Model names per provider and per stage
# Switch provider by changing AI_PROVIDER in .env â€” nothing else changes
# ---------------------------------------------------------------------------

_MODELS = {
    "groq": {
        "stage2": "qwen/qwen3.8-27b",   # large â€” simplification
        "stage3": "qwen/qwen3.8-27b",       # fast  â€” verification
        "quiz":   "qwen/qwen3.8-27b",   # same as stage2
        "adaptive": "qwen/qwen3.8-27b",    # same as stage3
    },
    # OpenAI removes gpt-4o and gpt-4o-mini on 14 January 2027 and names
    # gpt-6-luna as the replacement for both.
    "openai": {
        "stage2":   "gpt-6-luna",
        "stage3":   "gpt-6-luna",
        "quiz":     "gpt-6-luna",
        "adaptive": "gpt-6-luna",
    },
    "anthropic": {
        "stage2":   "claude-sonnet-5-6",
        "stage3":   "claude-haiku-5-5",
        "quiz":     "claude-sonnet-5-6",
        "adaptive": "claude-haiku-5-5",
    },
    "google": {
        "stage2":   "gemini-3.8-flash",
        "stage3":   "gemini-3.8-flash",
        "quiz":     "gemini-3.8-flash",
        "adaptive": "gemini-3.8-flash",
    },
}

STAGE2_MODEL   = _MODELS[AI_PROVIDER]["stage2"]
STAGE3_MODEL   = _MODELS[AI_PROVIDER]["stage3"]
QUIZ_MODEL     = _MODELS[AI_PROVIDER]["quiz"]
ADAPTIVE_MODEL = _MODELS[AI_PROVIDER]["adaptive"]

# ---------------------------------------------------------------------------
# Backup provider. Used automatically when the main one fails, once both
# AI_BACKUP_PROVIDER and AI_BACKUP_API_KEY are set. One model does every job.
# It may be the same company with another AI_BACKUP_MODEL, but only a different
# company helps when the main provider itself is down.
# ---------------------------------------------------------------------------

_BACKUP_MODELS = {
    "groq":      "openai/gpt-oss-120b",
    "openai":    "gpt-6-luna",
    "anthropic": "claude-haiku-5-5",
    "google":    "gemini-3.8-flash",
}

BACKUP_PROVIDER = os.getenv("AI_BACKUP_PROVIDER", "").strip().lower()
BACKUP_API_KEY = os.getenv("AI_BACKUP_API_KEY", "").strip()
if BACKUP_PROVIDER and BACKUP_PROVIDER not in SUPPORTED_PROVIDERS:
    raise ValueError(f"AI_BACKUP_PROVIDER='{BACKUP_PROVIDER}' is not supported.")
BACKUP_MODEL = os.getenv("AI_BACKUP_MODEL", "").strip() or _BACKUP_MODELS.get(BACKUP_PROVIDER, "")
BACKUP_ENABLED = bool(BACKUP_PROVIDER and BACKUP_API_KEY)
if bool(BACKUP_PROVIDER) != bool(BACKUP_API_KEY):
    print("WARNING: set both AI_BACKUP_PROVIDER and AI_BACKUP_API_KEY. Running without a backup AI.")

# After this many failed requests in a row the main provider is skipped for a
# while, so learners do not wait for a timeout on every request.
BREAKER_FAILURES = 3
BREAKER_SECONDS = 60

# ---------------------------------------------------------------------------
# Embeddings for lesson search. Off until EMBEDDING_API_KEY is set. Any service
# with an OpenAI-style /embeddings address works. EMBEDDING_DIMENSIONS must match
# LessonIndex.DIMENSIONS in the backend.
# ---------------------------------------------------------------------------

EMBEDDING_API_KEY = os.getenv("EMBEDDING_API_KEY", "").strip()
EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "").strip() or "text-embedding-3-large"
EMBEDDING_BASE_URL = (os.getenv("EMBEDDING_BASE_URL", "").strip() or "https://api.openai.com/v1").rstrip("/")
EMBEDDING_DIMENSIONS = 1024

# ---------------------------------------------------------------------------
# Temperature constants â€” fixed regardless of provider
# ---------------------------------------------------------------------------

TEMPERATURE_SIMPLIFY = 0.3   # deterministic â€” content must be accurate
TEMPERATURE_QUIZ     = 0.5   # balanced â€” varied but structured
TEMPERATURE_ADAPTIVE = 0.7   # creative â€” personalised responses

# ---------------------------------------------------------------------------
# Content limits
# ---------------------------------------------------------------------------

MAX_WORDS = 5000              # requests above this return OVERSIZED error
MIN_CHARS = 1                 # below this return EMPTY_CONTENT error

# ---------------------------------------------------------------------------
# Stage 2 structured output
# qwen/qwen3.8-27b on Groq accepts response_format {"type": "json_object"} and
# max_completion_tokens — verified live against the configured model/key.
# The bound comfortably exceeds the largest legitimate LessonJSON (a 5000-word
# input) while preventing runaway completions; Pydantic validation remains the
# final authority regardless.
# ---------------------------------------------------------------------------
STAGE2_MAX_COMPLETION_TOKENS = 16384

print(f"Config loaded â€” provider: {AI_PROVIDER} | stage2: {STAGE2_MODEL} | stage3: {STAGE3_MODEL}")


