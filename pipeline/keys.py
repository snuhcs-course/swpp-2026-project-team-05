"""API keys come from the environment only; this module only reports which ones are missing (never their values).

  NAVER_CLIENT_ID, NAVER_CLIENT_SECRET   Naver news search (comparison candidates)
  GEMINI_API_KEY                         only when a gemini-* model is chosen
  OPENROUTER_API_KEY                     only when a vendor/model (OpenRouter) model is chosen
"""
import os
import sys

NAMES = {"NAVER_CLIENT_ID", "NAVER_CLIENT_SECRET"}


def load_keys() -> None:
    missing = sorted(n for n in NAMES if not os.environ.get(n, "").strip())
    if missing:
        print("missing environment variables: " + ", ".join(missing), file=sys.stderr)
