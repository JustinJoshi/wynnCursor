"""
Flask server for the Wynnventory proxy.
Accepts inventory + chat from mod, enriches with item data, forwards to Claude.
"""

import logging
from pathlib import Path

import yaml
from flask import Flask, jsonify, request

from .claude_client import ClaudeClient
from .database import ItemDatabase
from .mock_client import MockClient

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = Flask(__name__)

# Global state (loaded at startup)
db: ItemDatabase | None = None
claude: ClaudeClient | MockClient | None = None

# Per-session conversation history (simple: one session per server run)
conversation_history: list[dict] = []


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

    if not message:
        return jsonify({"error": "message required"}), 400

    if not db or not claude:
        return jsonify({"error": "Server not initialized"}), 500

    enriched = db.enrich_slots(slots)

    try:
        response_text, swaps = claude.send_message(
            user_message=message,
            enriched_slots=enriched,
            conversation_history=conversation_history,
            container_type=container_type,
        )
    except Exception as e:
        logger.exception("Claude API error")
        return jsonify({"error": str(e), "response": None, "swaps": []}), 500

    # Update conversation history
    conversation_history.append({"role": "user", "content": message})
    conversation_history.append({"role": "assistant", "content": response_text})

    return jsonify({
        "response": response_text,
        "swaps": swaps,
    })


@app.route("/chat/reset", methods=["POST"])
def chat_reset():
    global conversation_history
    conversation_history = []
    return jsonify({"status": "ok"})


def main():
    global db, claude

    config = load_config()
    mock_mode = config.get("mock_mode", False)
    api_key = config.get("anthropic_api_key")

    if not mock_mode and (not api_key or api_key == "your-api-key-here"):
        logger.error("Set anthropic_api_key in config.yaml (or enable mock_mode for testing)")
        return

    cache_path = Path(config.get("wynntils_cache_path", "~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/cache")).expanduser()
    port = config.get("port", 25580)

    logger.info("Loading Wynntils databases from %s", cache_path)
    db = ItemDatabase(cache_path)
    claude = MockClient() if mock_mode else ClaudeClient(api_key=api_key)
    if mock_mode:
        logger.info("MOCK MODE: Using MockClient - no API credits will be used")

    logger.info("Starting proxy on port %d", port)
    app.run(host="127.0.0.1", port=port, debug=False, threaded=True)


if __name__ == "__main__":
    main()
