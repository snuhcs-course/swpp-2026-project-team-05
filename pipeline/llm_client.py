"""One way to ask a model for a JSON answer, whichever model it is. Nothing else in the article pipeline knows which
model or provider runs; swapping the model is a setting (article_config.Settings).

  ask(log_dir, step, prompt, schema, model)            -> dict that follows the JSON schema
  ask_fixed(..., check, needs_fix)                     -> the same, with the checker's problems sent back once

Providers, chosen by the model name:
  claude-* / opus / sonnet / haiku   the Claude Code CLI (`claude -p`), on the user's subscription; `effort` passes --effort
  gemini-*                           the Gemini API with the team key (keys.py, never printed); billed by the key's plan
  vendor/model (google/gemini-3.8-flash)  OpenRouter, key from OPENROUTER_API_KEY in the environment only; the billed
                                     cost of each call is logged

Every call is logged to <log_dir>/<step>.json in one form: step, model, prompt size, seconds, tokens per model, and the
answer. Calls to one provider are limited to LIMITS at once across all threads of the process.
"""
import json
import os
import shutil
import subprocess
import tempfile
import threading
import time
from pathlib import Path

LIMITS = {"claude": 12, "gemini": 8, "openrouter": 10}
_slots = {name: threading.BoundedSemaphore(n) for name, n in LIMITS.items()}
OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"


def provider(model: str) -> str:
    if "/" in model:  # OpenRouter model ids name the vendor: google/gemini-3.8-flash
        return "openrouter"
    return "gemini" if model.startswith("gemini") else "claude"


def _openrouter(model: str, prompt: str, schema: dict, effort: str = "") -> tuple[dict, dict, float | None]:
    """OpenRouter chat completions with a strict JSON schema, as the server's client sends them. The key is read from
    OPENROUTER_API_KEY in the environment only."""
    import httpx
    request = {"model": model, "messages": [{"role": "user", "content": prompt}],
               "response_format": {"type": "json_schema", "json_schema": {"name": "answer", "strict": True, "schema": schema}},
               "provider": {"require_parameters": True}, "max_tokens": 65536, "usage": {"include": True}}
    if effort:
        request["reasoning"] = {"effort": effort}
    headers = {"Authorization": f"Bearer {os.environ['OPENROUTER_API_KEY']}"}
    for attempt in range(4):
        response = httpx.post(OPENROUTER_URL, json=request, headers=headers, timeout=600)
        if response.status_code == 200:
            break
        if response.status_code not in (408, 429, 500, 502, 503, 504) or attempt == 3:
            raise RuntimeError(f"OpenRouter HTTP {response.status_code}: {response.text[:200]}")
        print(f"    OpenRouter HTTP {response.status_code}, retry in {5 * 2 ** attempt}s", flush=True)
        time.sleep(5 * 2 ** attempt)
    payload = response.json()
    choice = payload["choices"][0]
    if choice.get("finish_reason") == "length":
        raise RuntimeError("OpenRouter answer cut at the token limit")
    try:
        output = json.loads(choice["message"]["content"])
    except (json.JSONDecodeError, TypeError):
        raise RuntimeError("OpenRouter returned no JSON") from None
    u = payload.get("usage") or {}
    details = u.get("prompt_tokens_details") or {}
    usage = {model: {"inputTokens": u.get("prompt_tokens", 0), "outputTokens": u.get("completion_tokens", 0),
                     "cacheReadInputTokens": details.get("cached_tokens", 0), "cacheCreationInputTokens": 0}}
    return output, usage, u.get("cost")


def claude_exe() -> str:
    found = os.environ.get("FRAMELESS_CLAUDE_EXE") or shutil.which("claude")
    if not found:  # the CLI bundled with the VS Code extension
        bundled = sorted(Path.home().glob(".vscode/extensions/anthropic.claude-code-*/resources/native-binary/claude.exe"),
                         key=lambda p: p.stat().st_mtime)
        if bundled:
            found = str(bundled[-1])
    if not found:
        raise RuntimeError("Claude Code CLI not found; set FRAMELESS_CLAUDE_EXE")
    return found


# Every instruction a step needs is in its prompt. The CLI's own coding-agent system prompt, the account's MCP
# connectors, plugins, skills and settings added about 120k tokens to every call (12/7-12/11 logs); without them a
# call carries about 1k tokens besides its prompt.
CLAUDE_SYSTEM = "You are a careful annotator. Follow the instructions in the user message and answer only with JSON that follows the given schema."
CLAUDE_CWD = Path(tempfile.gettempdir()) / "frameless_llm_cwd"  # empty folder: no CLAUDE.md, AGENTS.md or memory


def _claude(model: str, prompt: str, schema: dict, effort: str) -> tuple[dict, dict]:
    args = [claude_exe(), "-p", "--model", model, *(["--effort", effort] if effort else []), "--output-format", "json",
            "--json-schema", json.dumps(schema), "--tools", "", "--no-session-persistence",
            "--system-prompt", CLAUDE_SYSTEM, "--strict-mcp-config", "--disable-slash-commands", "--setting-sources", ""]
    CLAUDE_CWD.mkdir(exist_ok=True)
    # Without the non-essential traffic switch the CLI also sends each prompt to a small model on the side.
    proc = subprocess.run(args, input=prompt, capture_output=True, text=True, encoding="utf-8", cwd=CLAUDE_CWD,
                          timeout=3600, env={**os.environ, "CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC": "1"})
    try:
        reply = json.loads(proc.stdout)
    except json.JSONDecodeError:
        raise RuntimeError(f"CLI exit {proc.returncode}: {(proc.stderr or proc.stdout)[:300]}") from None
    if reply.get("is_error") or not isinstance(reply.get("structured_output"), dict):
        raise RuntimeError(f"{reply.get('subtype')}: {str(reply.get('result'))[:300]}")
    usage = {m: {k: u.get(k, 0) for k in ("inputTokens", "outputTokens", "cacheReadInputTokens", "cacheCreationInputTokens")}
             for m, u in (reply.get("modelUsage") or {}).items()}
    return reply["structured_output"], usage


def _gemini(model: str, prompt: str, schema: dict, effort: str = "") -> tuple[dict, dict]:
    from google import genai
    from google.genai import errors, types
    from keys import load_keys
    load_keys()
    client = genai.Client(api_key=os.environ["GEMINI_API_KEY"], http_options=types.HttpOptions(timeout=900_000))
    # The same effort words as the Claude CLI, as Gemini thinking levels; no effort leaves the model's default.
    thinking = types.ThinkingConfig(thinking_level=effort.upper()) if effort in ("minimal", "low", "medium", "high") else None
    config = types.GenerateContentConfig(response_mime_type="application/json", response_json_schema=schema, max_output_tokens=65536,
                                         thinking_config=thinking)
    for attempt in range(4):
        try:
            response = client.models.generate_content(model=model, contents=prompt, config=config)
            break
        except errors.APIError as exc:  # rate limits and server errors wait and retry; anything else stops the step
            if exc.code not in (429, 500, 502, 503, 504) or attempt == 3:
                raise RuntimeError(f"Gemini HTTP {exc.code}") from None
            print(f"    Gemini HTTP {exc.code}, retry in {15 * 2 ** attempt}s", flush=True)
            time.sleep(15 * 2 ** attempt)
    try:
        output = json.loads(response.text or "")
    except json.JSONDecodeError:
        finish = response.candidates[0].finish_reason if response.candidates else "?"
        raise RuntimeError(f"Gemini returned no JSON (finish {finish})") from None
    u = response.usage_metadata
    usage = {model: {"inputTokens": u.prompt_token_count or 0, "outputTokens": (u.candidates_token_count or 0) + (u.thoughts_token_count or 0),
                     "cacheReadInputTokens": u.cached_content_token_count or 0, "cacheCreationInputTokens": 0}}
    return output, usage


def ask(log_dir: Path, step: str, prompt: str, schema: dict, model: str, effort: str = "") -> dict:
    """One call. A Claude CLI failure (no JSON back) is tried once more before it stops the step."""
    log_dir.mkdir(parents=True, exist_ok=True)
    which = provider(model)
    with _slots[which]:
        started = time.monotonic()
        cost = None
        for attempt in (1, 2):
            try:
                if which == "openrouter":
                    output, usage, cost = _openrouter(model, prompt, schema, effort)
                elif which == "gemini":
                    output, usage = _gemini(model, prompt, schema, effort)
                else:
                    output, usage = _claude(model, prompt, schema, effort)
                break
            except RuntimeError as exc:
                if which == "gemini" or attempt == 2:
                    raise RuntimeError(f"{step}: {exc}") from None
        seconds = round(time.monotonic() - started)
    # list_price_usd: what OpenRouter billed for the call; None for the subscription CLI and the team Gemini key.
    (log_dir / f"{step}.json").write_text(json.dumps({"step": step, "model": model, "prompt_chars": len(prompt), "seconds": seconds,
                                                      "models": usage, "list_price_usd": cost, "output": output},
                                                     ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"  {step}: {seconds}s ({model})", flush=True)
    return output


def ask_fixed(log_dir: Path, step: str, prompt: str, schema: dict, model: str, check, needs_fix=lambda problems: True,
              effort: str = "") -> dict:
    """Ask; if check(answer) finds problems and needs_fix(problems) says so, send them back once. The answer is kept
    either way: the caller drops what it still cannot use, which is cheaper than resending a long prompt again."""
    answer = ask(log_dir, step, prompt, schema, model, effort)
    problems = check(answer)
    if problems and needs_fix(problems):
        print(f"  {step}: {len(problems)} problems, asking for a fix", flush=True)
        answer = ask(log_dir, f"{step}-fix1", f"{prompt}\n\n# Your previous answer\n{json.dumps(answer, ensure_ascii=False)}\n\n"
                     "# Problems found by the checker\n" + "\n".join(f"- {p}" for p in problems[:40]) + "\n\nReturn the corrected full answer.",
                     schema, model, effort)
    return answer
