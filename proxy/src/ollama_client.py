"""
Ollama API client for inventory sorting.
Uses local Ollama instance with structured JSON output.
"""

import json
import logging
import urllib.request
import urllib.error

from .sort_utils import (
    normalize_target_order,
    permutation_to_swaps,
    pin_empty_slots,
    permutation_cycle_stats,
    repair_target_order,
    validate_message_coverage,
)

logger = logging.getLogger(__name__)

SYSTEM_PROMPT = """You are an inventory sorting assistant for Wynncraft (a Minecraft modded server).

The user has an account bank container open. Slots 0-44 are sortable (5 rows of 9). Slots 45-53 are navigation - ignore them.

You will receive the current inventory state with full item details (rarity, type, level, stats). The user will describe how they want items sorted.

Your job: output the desired arrangement as a JSON object with "message" (brief confirmation) and "target_order" (array of 45 integers). Each index i (0-44) gets the CURRENT slot index of the item that should end up in slot i.

Example: if target_order is [3, 0, 1, 2, 4, 5, ...], that means:
- Slot 0 should have the item currently in slot 3
- Slot 1 should have the item currently in slot 0
- Slot 2 should have the item currently in slot 1
- Slot 3 should have the item currently in slot 2
- etc.

The "message" field is shown in Minecraft chat. It MUST include: (1) the sort criteria in plain language (e.g., "Sorted alphabetically (A-Z)", "Sorted by rarity: Mythic first"), and (2) a numbered list of items in the order they will appear (slot 0 first, then slot 1, etc.). Example: "Sorted alphabetically (A-Z). Order: 1. Apple, 2. Banana, 3. Cherry, ..." If there are many items, list the first 10-15 then add "... (N total)".

Rules:
- target_order must be a permutation of 0-44 (each appears exactly once)
- target_order must contain exactly 45 integers (index 0 through index 44)
- Empty slots have customModelData null - they stay where they are or you can move items into empty slots
- If the request is ambiguous or you cannot sort, use target_order: null
- Unless the user specifies otherwise, the default ordering places the first sorted item in slot 0, the second in slot 1, the third in slot 2, and so on sequentially. Empty slots go at the end.
"""

# JSON schema for structured output - forces valid response format
FORMAT_SCHEMA = {
    "type": "object",
    "properties": {
        "message": {"type": "string", "description": "Shown in MC chat. Must include sort criteria AND numbered list of items in order, e.g. 'Sorted by rarity. Order: 1. X, 2. Y, 3. Z, ...'"},
        "target_order": {
            "type": ["array", "null"],
            "items": {"type": "integer"},
            "description": "Permutation of 0-44: target_order[i] = current slot of item for slot i",
        },
    },
    "required": ["message", "target_order"],
}


KEY_REQUIREMENTS = ("classRequirement", "strength", "dexterity", "intelligence", "defence", "agility")
KEY_IDENTIFICATIONS = (
    "healthRegen",
    "rawHealth",
    "baseHealth",
    "manaRegen",
    "manaSteal",
    "rawMaxMana",
    "spellDamage",
    "mainAttackDamage",
    "walkSpeed",
    "lootBonus",
    "xpBonus",
    "lifeSteal",
    "poison",
)


def _format_stat_pairs(stats: dict, keys: tuple[str, ...], label: str) -> str:
    pairs = []
    for key in keys:
        value = stats.get(key)
        if value is None:
            continue
        pairs.append(f"{key}={value}")
    if not pairs:
        return ""
    return f", {label}=[{', '.join(pairs)}]"


def _format_inventory_context(enriched_slots: list[dict]) -> str:
    """Format inventory slots for LLM context."""
    lines = []
    for i, slot in enumerate(enriched_slots):
        if slot.get("customModelData") is None:
            lines.append(f"  Slot {i}: empty")
        else:
            name = slot.get("displayName") or "Unknown"
            enriched = slot.get("enriched")
            if enriched:
                rarity = enriched.get("rarity", "?")
                itype = enriched.get("type", "?")
                level = enriched.get("level", "?")
                sub = enriched.get("weapon_type") or enriched.get("armour_type") or enriched.get("accessory_type") or ""
                line = f"  Slot {i}: {name} (rarity={rarity}, type={itype}, level={level}"
                if sub:
                    line += f", subtype={sub}"
                reqs = enriched.get("requirements") or {}
                if isinstance(reqs, dict):
                    line += _format_stat_pairs(reqs, KEY_REQUIREMENTS, "requirements")
                ids = enriched.get("identifications") or {}
                if isinstance(ids, dict):
                    line += _format_stat_pairs(ids, KEY_IDENTIFICATIONS, "ids")
                line += ")"
            else:
                line = f"  Slot {i}: {name} (not in database)"
            lines.append(line)
    return "\n".join(lines)


def build_inventory_context(enriched_slots: list[dict]) -> str:
    """Expose the exact inventory context used in the Ollama system prompt."""
    return f"Current account bank page (slots 0-44):\n{_format_inventory_context(enriched_slots)}\n\n{SYSTEM_PROMPT}"


def validate_target_order_against_inventory(target_order: list[int], enriched_slots: list[dict]) -> list[str]:
    """Return warnings for suspicious target_order outputs."""
    warnings: list[str] = []
    non_empty_slots = {
        idx
        for idx, slot in enumerate(enriched_slots[:45])
        if slot.get("customModelData") is not None
    }
    moved_non_empty = {
        source for target, source in enumerate(target_order[:45]) if source in non_empty_slots and source != target
    }
    if non_empty_slots and not moved_non_empty:
        warnings.append("target_order leaves all non-empty items in place")
    for source in target_order:
        if source < 0 or source > 44:
            warnings.append(f"target_order contains out-of-range source index {source}")
            break
    return warnings


class OllamaClient:
    """Ollama API client for inventory sorting with structured JSON output."""

    def __init__(self, base_url: str = "http://localhost:11434", model: str = "llama3.2"):
        self.base_url = base_url.rstrip("/")
        self.model = model

    def send_message(
        self,
        user_message: str,
        enriched_slots: list[dict],
        conversation_history: list[dict],
        container_type: str = "account_bank",
    ) -> tuple[str, list[dict]]:
        """
        Single API call. Ollama returns structured JSON with target_order.
        We compute swaps from target_order and return them.
        """
        inventory_context = _format_inventory_context(enriched_slots)
        system_content = build_inventory_context(enriched_slots)
        logger.debug("Ollama inventory context:\n%s", inventory_context)

        messages = [
            {"role": "system", "content": system_content},
            {"role": "user", "content": f"{user_message}\n\nRespond with JSON: message and target_order (array of 45 integers, permutation of 0-44)."},
        ]

        payload = {
            "model": self.model,
            "messages": messages,
            "stream": False,
            "format": FORMAT_SCHEMA,
        }

        try:
            req = urllib.request.Request(
                f"{self.base_url}/api/chat",
                data=json.dumps(payload).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=120) as resp:
                data = json.loads(resp.read().decode())
        except urllib.error.URLError as e:
            logger.exception("Ollama request failed")
            raise RuntimeError(f"Ollama connection failed: {e.reason}. Is Ollama running?") from e
        except json.JSONDecodeError as e:
            logger.exception("Ollama response invalid JSON")
            raise RuntimeError(f"Ollama returned invalid JSON: {e}") from e

        # Extract content from response
        msg_obj = data.get("message", {})
        content = msg_obj.get("content", "") if isinstance(msg_obj, dict) else ""

        logger.debug("Ollama raw response: %s", content if content else "(empty)")

        try:
            parsed = json.loads(content)
        except json.JSONDecodeError:
            logger.warning("Ollama response not valid JSON, got: %s", content if content else "(empty)")
            return content[:200] or "Could not parse response.", []

        message = parsed.get("message", "")
        non_empty_count = sum(1 for slot in enriched_slots[:45] if slot.get("customModelData") is not None)
        missing_items = validate_message_coverage(message, enriched_slots)
        if missing_items:
            logger.warning(
                "Ollama message coverage warning: omitted %d/%d non-empty items: %s",
                len(missing_items),
                non_empty_count,
                missing_items,
            )
        raw_target_order = parsed.get("target_order")
        logger.debug("Ollama parsed target_order (raw): %s", raw_target_order)
        target_order = raw_target_order

        if target_order is None:
            return message or "Could not sort.", []

        if not isinstance(target_order, list) or len(target_order) == 0:
            return message or "Invalid target_order.", []

        repaired_target_order, repair_warnings = repair_target_order(target_order, enriched_slots)
        for warning in repair_warnings:
            logger.warning("Ollama target_order repair: %s", warning)
        if repaired_target_order is None:
            logger.warning(
                "Ollama target_order repair failed: raw_type=%s raw_len=%s",
                type(raw_target_order).__name__,
                len(raw_target_order) if isinstance(raw_target_order, list) else "n/a",
            )
            return message or "Invalid target_order.", []

        target_order = normalize_target_order(repaired_target_order)
        if target_order is None:
            logger.warning(
                "Ollama target_order normalization FAILED: raw_len=%s repaired_len=%d, returning 0 swaps",
                len(raw_target_order) if isinstance(raw_target_order, list) else "n/a",
                len(repaired_target_order),
            )
            return message or "Invalid target_order (must be exactly 45 unique indices in range 0-44).", []
        target_order = pin_empty_slots(target_order, enriched_slots)
        logger.debug("Ollama target_order (normalized): %s", target_order)

        validation_warnings = validate_target_order_against_inventory(target_order, enriched_slots)
        for warning in validation_warnings:
            logger.warning("Ollama target_order validation: %s", warning)

        swaps = permutation_to_swaps(target_order)
        cycle_count, largest_cycle = permutation_cycle_stats(target_order)
        if non_empty_count > 0 and len(swaps) > (2 * non_empty_count):
            logger.warning(
                "Swap sanity warning: swaps=%d exceeds 2x non_empty=%d",
                len(swaps),
                non_empty_count,
            )
        logger.info("Parsed target_order, computed %d swaps", len(swaps))
        logger.info(
            "Swap summary: non_empty_items=%d swaps=%d cycles=%d largest_cycle=%d estimated_clicks=%d",
            non_empty_count,
            len(swaps),
            cycle_count,
            largest_cycle,
            len(swaps) * 3,
        )
        logger.debug("Computed swaps: %s", swaps)
        return message or "Sorted!", swaps
