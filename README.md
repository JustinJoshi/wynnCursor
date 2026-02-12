# Wynnventory Sorter

AI-powered inventory sorting for Wynncraft. Describe how you want items organized in natural language, and Claude handles the rest.

## Setup

### 1. Python Proxy (run before Minecraft)

```bash
cd proxy
python -m venv .venv
source .venv/bin/activate  # or .venv\Scripts\activate on Windows
pip install -r requirements.txt

# Copy config and add your Anthropic API key
cp config.yaml.example config.yaml
# Edit config.yaml: set anthropic_api_key and wynntils_cache_path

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
3. Open your **account bank** (ender chest on Wynncraft) and click the **Sort** button
4. Type in natural language, e.g.:
   - "Sort by rarity, highest first"
   - "Organize weapons by level, then armor by type"
   - "Put mythic items first, then legendary"
5. Claude analyzes your bank page and executes the swaps

## Configuration

| Setting | Description |
|---------|-------------|
| `mock_mode` | Set to `true` to test without using Claude API credits (returns mock responses) |
| `anthropic_api_key` | Your Anthropic API key |
| `wynntils_cache_path` | Path to Wynntils cache (default: `~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/cache`) |
| `port` | Proxy port (default: 25580) |

## Project Structure

```
wynnCursor/
├── mod/       # Fabric mod (Java)
├── proxy/     # Python proxy + Claude
└── docs/      # Specs and knowledge
```

## Safety

- No item duplication or loss
- Swaps are validated before execution
- All processing happens locally (API key never leaves your machine)
