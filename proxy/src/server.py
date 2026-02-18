"""
Flask server for the Wynnventory proxy.
Accepts inventory + chat from mod, enriches with item data, forwards to LLM (Ollama or Anthropic).
"""

import json
import logging
import sys
import uuid
from pathlib import Path

import yaml
from flask import Flask, jsonify, request

from .claude_client import ClaudeClient
from .database import ItemDatabase
from .mock_client import MockClient
from .ollama_client import OllamaClient, build_inventory_context

logger = logging.getLogger(__name__)

app = Flask(__name__)

# Global state (loaded at startup)
db: ItemDatabase | None = None
llm: ClaudeClient | OllamaClient | MockClient | None = None
sort_result_path: Path | None = None

# Per-session conversation history (simple: one session per server run)
conversation_history: list[dict] = []


def _summarize_slots(slots: list[dict], limit: int = 12) -> str:
    summary_parts = []
    total_non_empty = 0
    for idx, slot in enumerate(slots[:45]):
        if slot.get("customModelData") is None:
            continue
        total_non_empty += 1
        if len(summary_parts) >= limit:
            continue
        name = slot.get("displayName") or (slot.get("enriched") or {}).get("name") or "Unknown"
        cmd = slot.get("customModelData")
        summary_parts.append(f"{idx}:{name}[cmd={cmd}]")
    if not summary_parts:
        return "(all empty)"
    if total_non_empty > len(summary_parts):
        summary_parts.append("...")
    return ", ".join(summary_parts)


def _validate_slots_payload(slots: object) -> str | None:
    if not isinstance(slots, list):
        return "inventory_slots must be a list"
    if len(slots) != 45:
        return f"inventory_slots must contain exactly 45 entries, got {len(slots)}"
    return None


def load_config() -> dict:
    config_path = Path(__file__).parent.parent / "config.yaml"
    if not config_path.exists():
        config_path = Path(__file__).parent.parent / "config.yaml.example"
        logger.warning("config.yaml not found, using example. Copy to config.yaml and configure.")
    with open(config_path) as f:
        data = yaml.safe_load(f)
        return data or {}


@app.route("/health", methods=["GET"])
def health():
    return jsonify({"status": "ok", "items_loaded": len(db.by_cmd) if db else 0})


@app.route("/chat", methods=["POST"])
def chat():
    global conversation_history

    data = request.get_json()
    if not data:
        return jsonify({"error": "JSON body required"}), 400

    message = data.get("message", "").strip()
    slots = data.get("inventory_slots", [])
    container_type = data.get("container_type", "unknown")
    dry_run = bool(data.get("dry_run", False))

    if not message:
        return jsonify({"error": "message required"}), 400

    slots_error = _validate_slots_payload(slots)
    if slots_error:
        return jsonify({"error": slots_error}), 400

    if not db or not llm:
        return jsonify({"error": "Server not initialized"}), 500

    request_id = uuid.uuid4().hex
    logger.info("Chat request_id=%s container_type=%s message=%r", request_id, container_type, message)

    if sort_result_path:
        try:
            sort_result_path.unlink(missing_ok=True)
        except OSError:
            logger.warning("request_id=%s failed to clear previous sort result at %s", request_id, sort_result_path, exc_info=True)

    enriched = db.enrich_slots(slots)
    non_empty_count = sum(1 for slot in enriched if slot.get("customModelData") is not None)
    logger.info(
        "request_id=%s enriched slots non_empty=%d/45 sample=%s",
        request_id,
        non_empty_count,
        _summarize_slots(enriched),
    )
    logger.debug("request_id=%s inventory context:\n%s", request_id, build_inventory_context(enriched))

    if dry_run:
        logger.info("request_id=%s dry_run=true, skipping llm call", request_id)
        return jsonify(
            {
                "response": "Dry run: validated inventory payload and enrichment.",
                "file_path": None,
                "request_id": request_id,
                "enriched_slots": enriched,
                "inventory_context": build_inventory_context(enriched),
            }
        )

    try:
        response_text, swaps = llm.send_message(
            user_message=message,
            enriched_slots=enriched,
            conversation_history=conversation_history,
            container_type=container_type,
        )
    except Exception as e:
        logger.exception("LLM API error")
        return jsonify({"error": str(e), "response": None, "file_path": None}), 500

    # Update conversation history
    conversation_history.append({"role": "user", "content": message})
    conversation_history.append({"role": "assistant", "content": response_text})

    # Build full inventory state and write to file
    file_path_str = None
    if sort_result_path and swaps:
        inventory_state = []
        for i, slot in enumerate(enriched):
            entry = dict(slot)
            entry["slot"] = i
            inventory_state.append(entry)

        sort_result = {
            "request_id": request_id,
            "chat_message": response_text,
            "swaps": swaps,
            "inventory": inventory_state,
        }
        try:
            sort_result_path.parent.mkdir(parents=True, exist_ok=True)
            with open(sort_result_path, "w", encoding="utf-8") as f:
                json.dump(sort_result, f, indent=2)
            file_path_str = str(sort_result_path.resolve())
            logger.info("Wrote sort result to %s", file_path_str)
        except OSError as e:
            logger.exception("Failed to write sort result file")
            return jsonify({"error": f"Failed to write sort result: {e}", "response": response_text, "file_path": None}), 500

    logger.info("request_id=%s chat response: %d swaps returned", request_id, len(swaps))
    logger.info("request_id=%s AI message to mod: %r", request_id, response_text)
    logger.debug("request_id=%s swaps detail: %s", request_id, swaps)

    return jsonify({
        "response": response_text,
        "file_path": file_path_str,
        "request_id": request_id,
    })


@app.route("/chat/reset", methods=["POST"])
def chat_reset():
    global conversation_history
    conversation_history = []
    return jsonify({"status": "ok"})


@app.route("/chat/validate", methods=["POST"])
def chat_validate():
    data = request.get_json()
    if not data:
        return jsonify({"error": "JSON body required"}), 400
    if not db:
        return jsonify({"error": "Server not initialized"}), 500

    slots = data.get("inventory_slots", [])
    slots_error = _validate_slots_payload(slots)
    if slots_error:
        return jsonify({"error": slots_error}), 400

    request_id = uuid.uuid4().hex
    enriched = db.enrich_slots(slots)
    logger.info(
        "Validate request_id=%s non_empty=%d/45 sample=%s",
        request_id,
        sum(1 for slot in enriched if slot.get("customModelData") is not None),
        _summarize_slots(enriched),
    )
    return jsonify(
        {
            "status": "ok",
            "request_id": request_id,
            "enriched_slots": enriched,
            "inventory_context": build_inventory_context(enriched),
        }
    )


def main():
    global db, llm, sort_result_path

    config = load_config()

    # Logging: stdout + optional log file
    log_level = getattr(logging, config.get("log_level", "INFO").upper(), logging.INFO)
    log_file = config.get("log_file")
    handlers = [logging.StreamHandler(sys.stdout)]
    if log_file:
        log_path = Path(log_file).expanduser()
        if not log_path.is_absolute():
            # Resolve relative to proxy directory (where config.yaml lives)
            log_path = Path(__file__).parent.parent / log_path
        log_path.parent.mkdir(parents=True, exist_ok=True)
        handlers.append(logging.FileHandler(log_path, encoding="utf-8"))
    logging.basicConfig(
        level=log_level,
        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
        handlers=handlers,
        force=True,
    )
    if log_file:
        logger.info("Logging to %s", log_path)

    mock_mode = config.get("mock_mode", False)
    llm_backend = config.get("llm_backend", "ollama")

    cache_path = Path(config.get("wynntils_cache_path", "~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/cache")).expanduser()
    port = config.get("port", 25580)
    sort_result_path = Path(config.get("sort_result_path", "/tmp/wynnventory_sort_result.json")).expanduser().resolve()

    logger.info("Loading Wynntils databases from %s", cache_path)
    db = ItemDatabase(cache_path)

    if mock_mode:
        llm = MockClient()
        logger.info("MOCK MODE: Using MockClient - no API credits will be used")
    elif llm_backend == "ollama":
        ollama_url = config.get("ollama_base_url", "http://localhost:11434")
        ollama_model = config.get("ollama_model", "llama3.2")
        llm = OllamaClient(base_url=ollama_url, model=ollama_model)
        logger.info("Using Ollama: %s model %s", ollama_url, ollama_model)
    elif llm_backend == "anthropic":
        api_key = config.get("anthropic_api_key")
        if not api_key or api_key == "your-api-key-here":
            logger.error("Set anthropic_api_key in config.yaml for Anthropic backend")
            return
        model = config.get("model", "claude-sonnet-4-20250514")
        llm = ClaudeClient(api_key=api_key, model=model)
        logger.info("Using Anthropic model: %s", model)
    else:
        logger.error("Unknown llm_backend: %s. Use 'ollama' or 'anthropic'", llm_backend)
        return

    logger.info("Starting proxy on port %d", port)
    app.run(host="127.0.0.1", port=port, debug=False, threaded=True)


if __name__ == "__main__":
    main()
