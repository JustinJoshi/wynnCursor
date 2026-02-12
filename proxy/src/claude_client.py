"""
Claude API client with tool use for inventory sorting.
"""

import logging
from typing import Any

from anthropic import Anthropic

from .tools import GET_INVENTORY_TOOL, SWAP_ITEMS_TOOL

logger = logging.getLogger(__name__)

SYSTEM_PROMPT = """You are an inventory sorting assistant for Wynncraft (a Minecraft modded server).

The user has an account bank container open. This is a 54-slot container (6 rows x 9 columns). Only slots 0-44 are sortable (5 rows of 9). Slots 45-53 are the navigation row (previous/next page) and must NOT be included in any swaps.

You have access to the current account bank page state with full item details (rarity, type, level, stats, etc.) from the Wynntils database.

When the user describes how they want their bank sorted, you should:
1. Analyze the enriched slots and the user's intent
2. Decide the desired arrangement (e.g. mythic first, then legendary, then by type; or weapons at top, then armor, etc.)
3. Use the swap_items tool to execute the swaps needed to achieve that arrangement

IMPORTANT:
- Slot indices are 0-44 only (top row 0-8, then 9-17, then 18-26, then 27-35, then 36-44). NEVER use slots 45-53.
- Generate the minimal set of swaps needed. Use a selection-sort style: for each target position, if the wrong item is there, swap it with the correct one.
- Empty slots have customModelData null and displayName null.
- Always respond with a brief confirmation in natural language before or after calling swap_items.
- If the user's request is ambiguous, ask for clarification.
- If you cannot execute (e.g. no items to sort), explain why.
"""


class ClaudeClient:
    def __init__(self, api_key: str):
        self.client = Anthropic(api_key=api_key)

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
        Send a message to Claude, handle tool calls, return response text and swap commands.
        Swaps are collected from Claude's swap_items tool calls and returned for the mod to execute.
        """
        inventory_context = self._format_inventory_context(enriched_slots)

        messages: list[dict] = []

        system_content = f"Current account bank page:\n{inventory_context}\n\n"

        for msg in conversation_history:
            messages.append(msg)

        messages.append({"role": "user", "content": user_message})

        tools = [SWAP_ITEMS_TOOL, GET_INVENTORY_TOOL]
        tool_choice = {"type": "any"}

        all_swaps: list[dict] = []
        all_text_parts: list[str] = []

        max_iterations = 10
        for _ in range(max_iterations):
            response = self.client.messages.create(
                model="claude-sonnet-4-20250514",
                max_tokens=4096,
                system=f"{system_content}\n{SYSTEM_PROMPT}",
                messages=messages,
                tools=tools,
                tool_choice=tool_choice,
            )

            text_parts = []
            tool_use_blocks = []

            for block in response.content:
                if block.type == "text":
                    text_parts.append(block.text)
                elif block.type == "tool_use":
                    tool_use_blocks.append(block)

            all_text_parts.extend(text_parts)
            if text_parts or tool_use_blocks:
                logger.debug("Claude response: %d text blocks, %d tool blocks", len(text_parts), len(tool_use_blocks))

            if not tool_use_blocks:
                return "".join(all_text_parts), all_swaps

            tool_results = []
            for block in tool_use_blocks:
                name = block.name
                args = block.input
                if name == "swap_items":
                    swaps = args.get("swaps", [])
                    all_swaps.extend(swaps)
                    tool_results.append(
                        {"type": "tool_result", "tool_use_id": block.id, "content": f"Queued {len(swaps)} swaps. The mod will execute them."}
                    )
                elif name == "get_inventory":
                    tool_results.append(
                        {"type": "tool_result", "tool_use_id": block.id, "content": inventory_context}
                    )
                else:
                    tool_results.append(
                        {"type": "tool_result", "tool_use_id": block.id, "content": "Unknown tool"}
                    )

            messages.append({"role": "assistant", "content": response.content})
            messages.append({"role": "user", "content": tool_results})

        return "".join(all_text_parts) or "Max iterations reached.", all_swaps
