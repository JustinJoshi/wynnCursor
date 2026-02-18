# Wynnventory Sorter

AI-powered inventory sorting for Wynncraft. Describe how you want items organized in natural language, and the LLM handles the rest.

## Setup

### 1. Python Proxy (run before Minecraft)

```bash
cd proxy
python -m venv .venv
source .venv/bin/activate  # or .venv\Scripts\activate on Windows
pip install -r requirements.txt

# Copy config and configure
cp config.yaml.example config.yaml
# Edit config.yaml: set llm_backend (ollama or anthropic), wynntils_cache_path

# Start the proxy (with venv activated)
python main.py
```

The proxy runs on `http://127.0.0.1:25580` and loads the Wynntils item database (dataStaticGear, dataStaticIngredients) for item matching.

### 2. Fabric Mod

```bash
cd mod
./gradlew build
```

Copy `mod/build/libs/wynnventory-0.1.0.jar` to your MultiMC instance's `mods/` folder.

**Requirements:**
- Minecraft 1.21.11
- Fabric Loader
- Fabric API
- Wynntils (optional, for Wynncraft item display)

## Usage

1. Start the Python proxy: `python proxy/main.py` (or use `mock_mode: true` in config.yaml to test without API credits)
2. Launch Minecraft with the mod + Wynntils
3. Open your **account bank** (ender chest on Wynncraft) and click the **Sort** button (or press Y)
4. The sort chat appears as an overlay – the bank stays visible while you type
5. Type in natural language, e.g.:
   - "Sort by rarity, highest first"
   - "Organize weapons by level, then armor by type"
   - "Put mythic items first, then legendary"
6. The LLM returns the target arrangement; the mod executes the swaps

## Configuration

| Setting | Description |
|---------|-------------|
| `mock_mode` | Set to `true` to test without using any API (returns mock responses) |
| `llm_backend` | `"ollama"` (local) or `"anthropic"` (cloud). Default: `ollama` |
| `ollama_base_url` | Ollama API URL (default: `http://localhost:11434`) |
| `ollama_model` | Ollama model (default: `llama3.2`) |
| `anthropic_api_key` | Your Anthropic API key (when using `llm_backend: anthropic`) |
| `model` | Claude model (when using Anthropic) |
| `wynntils_cache_path` | Path to Wynntils cache |
| `port` | Proxy port (default: 25580) |
| `log_file` | Optional path to log file (e.g. `wynnventory.log`). Use `tail -f wynnventory.log` in another terminal |
| `log_level` | Optional: `DEBUG`, `INFO`, `WARNING`, `ERROR` |

## API Validation and Dry Run

Use these endpoints to verify slot capture and enrichment before spending LLM calls.

### Validate inventory payload only (`/chat/validate`)

`inventory_slots` must contain exactly 45 entries (slots `0-44`).

```bash
python - <<'PY' | curl -sS http://127.0.0.1:25580/chat/validate \
  -H 'Content-Type: application/json' \
  --data-binary @-
import json
slots = [
    {"index": i, "count": 0, "minecraftId": "minecraft:air", "displayName": None, "customModelData": None}
    for i in range(45)
]
slots[0] = {"index": 0, "count": 1, "minecraftId": "minecraft:potion", "displayName": "Example Item", "customModelData": 1674}
print(json.dumps({"inventory_slots": slots}))
PY
```

Response fields:
- `status`: `ok`
- `request_id`: unique request id used for tracing logs
- `enriched_slots`: slot list with `enriched` item data attached when found in Wynntils DB
- `inventory_context`: exact context text that would be sent to the LLM

### Dry-run the normal chat route (`/chat` with `dry_run: true`)

This validates payload and enrichment using the same `/chat` route, but skips the LLM call and does not write swaps.

```bash
python - <<'PY' | curl -sS http://127.0.0.1:25580/chat \
  -H 'Content-Type: application/json' \
  --data-binary @-
import json
slots = [
    {"index": i, "count": 0, "minecraftId": "minecraft:air", "displayName": None, "customModelData": None}
    for i in range(45)
]
print(json.dumps({
    "message": "Sort by rarity",
    "container_type": "account_bank",
    "dry_run": True,
    "inventory_slots": slots
}))
PY
```

Response fields:
- `response`: dry-run confirmation message
- `request_id`: unique request id
- `file_path`: always `null` during dry run
- `enriched_slots`: validated and enriched slot data
- `inventory_context`: full prompt inventory context for inspection

## How It Works

1. **Mod** reads the current account bank page (slots 0-44) and sends raw slot data to the proxy
2. **Proxy** enriches slots with Wynntils item data (rarity, type, level, stats) from the cache
3. **Proxy** sends enriched inventory + your message to the LLM (Ollama or Anthropic) in a **single API request**
4. **LLM** returns a target arrangement (structured JSON): which item should end up in each slot
5. **Proxy** computes the minimal swap sequence from the target arrangement
6. **Mod** receives swaps and executes them in-game

One sort = one API call. No tool-use loops or rate-limit-heavy multi-round requests.

## Project Structure

```
wynnCursor/
├── mod/       # Fabric mod (Java)
├── proxy/     # Python proxy + Ollama/Anthropic
└── docs/      # Specs and knowledge
```

## Safety

- No item duplication or loss
- Swaps are validated before execution
- All processing happens locally (API key never leaves your machine)
