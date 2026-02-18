"""
Claude API client for inventory sorting.
Single request, no tools. Claude returns target arrangement as JSON.
"""

import json
import logging
import re

from anthropic import Anthropic

from .sort_utils import (
    normalize_target_order,
    permutation_to_swaps,
    repair_target_order,
    validate_message_coverage,
)

logger = logging.getLogger(__name__)

SYSTEM_PROMPT = """You are an inventory sorting assistant for Wynncraft (a Minecraft modded server).

The user has an account bank container open. Slots 0-44 are sortable (5 rows of 9). Slots 45-53 are navigation - ignore them.

You will receive the current inventory state with full item details (rarity, type, level, stats). The user will describe how they want items sorted.

Your job: output the desired arrangement as a JSON array of 45 integers. Each index i (0-44) gets the CURRENT slot index of the item that should end up in slot i.

Example: if target_order is [3, 0, 1, 2, 4, 5, ...], that means:
- Slot 0 should have the item currently in slot 3
- Slot 1 should have the item currently in slot 0
- Slot 2 should have the item currently in slot 1
- Slot 3 should have the item currently in slot 2
- etc.

Output format - you MUST respond with a JSON block in this exact format:
```json
{"message": "Brief confirmation for the user", "target_order": [0,1,2,...,44]}
```

The "message" field is shown in Minecraft chat. It MUST include: (1) the sort criteria in plain language (e.g., "Sorted alphabetically (A-Z)", "Sorted by rarity: Mythic first"), and (2) a numbered list of items in the order they will appear (slot 0 first, then slot 1, etc.). Example: "Sorted alphabetically (A-Z). Order: 1. Apple, 2. Banana, 3. Cherry, ..." If there are many items, list the first 10-15 then add "... (N total)".

Rules:
- target_order must be a permutation of 0-44 (each appears exactly once)
- target_order must contain exactly 45 integers (index 0 through index 44)
- Empty slots have customModelData null - they stay where they are or you can move items into empty slots
- Put your JSON in a ```json code block
- If the request is ambiguous or you cannot sort, respond with {"message": "Explanation", "target_order": null}

Alphabetical sorting (A-Z by display name): The first item in the sorted list goes in slot 0, the second in slot 1, the third in slot 2, and so on. Empty slots go at the end. So target_order[0] = current slot index of the alphabetically first item, target_order[1] = current slot of the second, etc.
"""


class ClaudeClient:
    def __init__(self, api_key: str, model: str = "claude-sonnet-4-20250514"):
        self.client = Anthropic(api_key=api_key)
        self.model = model

    def _format_inventory_context(self, enriched_slots: list[dict]) -> str:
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
                    line += ")"
                else:
                    line = f"  Slot {i}: {name} (not in database)"
                lines.append(line)
        return "\n".join(lines)

    def send_message(
        self,
        user_message: str,
        enriched_slots: list[dict],
        conversation_history: list[dict],
        container_type: str = "account_bank",
    ) -> tuple[str, list[dict]]:
        """
        Single API call. Claude returns target_order (permutation of 0-44).
        We compute swaps from target_order and return them.
        """
        inventory_context = self._format_inventory_context(enriched_slots)

        system_content = f"Current account bank page (slots 0-44):\n{inventory_context}\n\n"
        messages = [{"role": "user", "content": f"{user_message}\n\nOutput the target_order JSON."}]

        response = self.client.messages.create(
            model=self.model,
            max_tokens=4096,
            system=f"{system_content}\n{SYSTEM_PROMPT}",
            messages=messages,
        )

        text = "".join(block.text for block in response.content if block.type == "text")
        logger.debug("Claude raw response: %s", text if text else "(empty)")

        message, target_order = self._parse_response(text, enriched_slots)
        missing_items = validate_message_coverage(message, enriched_slots)
        if missing_items:
            logger.warning(
                "Claude message coverage warning: omitted %d non-empty items: %s",
                len(missing_items),
                missing_items,
            )

        if target_order is None:
            logger.warning("Claude: target_order not parsed, swaps will be empty. Full response: %s", text if text else "(empty)")
            return message or "Could not parse response.", []

        swaps = permutation_to_swaps(target_order)
        logger.info("Claude: parsed target_order, computed %d swaps", len(swaps))
        return message or "Sorted!", swaps

    def _parse_response(self, text: str, enriched_slots: list[dict]) -> tuple[str, list[int] | None]:
        """Extract message and target_order from Claude's response."""
        message = ""
        target_order = None

        # Try 1: Find ```json ... ``` block - greedy match to get full JSON object
        match = re.search(r"```(?:json)?\s*(\{[\s\S]*\})\s*```", text)
        if match:
            try:
                data = json.loads(match.group(1))
                message = data.get("message", "")
                target_order = data.get("target_order")
            except json.JSONDecodeError:
                pass

        # Try 2: Fallback - parse entire response as JSON (some models return raw JSON)
        if target_order is None and text.strip():
            try:
                data = json.loads(text.strip())
                message = data.get("message", message)
                target_order = data.get("target_order")
            except json.JSONDecodeError:
                pass

        if target_order is None:
            return text[:200] if not message else message, None

        if not isinstance(target_order, list) or len(target_order) == 0:
            return message or "Invalid target_order.", None

        raw_len = len(target_order) if isinstance(target_order, list) else "n/a"
        repaired_target_order, repair_warnings = repair_target_order(target_order, enriched_slots)
        for warning in repair_warnings:
            logger.warning("Claude target_order repair: %s", warning)
        if repaired_target_order is None:
            logger.warning(
                "Claude target_order repair failed: raw_type=%s raw_len=%s",
                type(target_order).__name__,
                raw_len,
            )
            return message or "Invalid target_order.", None

        target_order = normalize_target_order(repaired_target_order)
        if target_order is None:
            logger.warning(
                "Claude target_order normalization FAILED: raw_len=%s repaired_len=%d",
                raw_len,
                len(repaired_target_order),
            )
            return message or "Invalid target_order (duplicate or out-of-range indices).", None

        return message, target_order
