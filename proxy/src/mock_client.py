"""
Mock Claude client for testing without using API credits.
Returns canned responses based on message keywords.
"""


class MockClient:
    """Drop-in replacement for ClaudeClient that returns fake responses without calling the API."""

    def send_message(
        self,
        user_message: str,
        enriched_slots: list[dict],
        conversation_history: list[dict],
        container_type: str = "account_bank",
    ) -> tuple[str, list[dict]]:
        """
        Return mock response and swaps based on message content.
        No API calls are made.
        """
        msg_lower = user_message.lower()

        if "rarity" in msg_lower:
            return "I'll sort your items by rarity now!", [
                {"from_slot": 0, "to_slot": 1},
                {"from_slot": 2, "to_slot": 3},
            ]
        if "type" in msg_lower:
            return "Sorting by item type!", [{"from_slot": 0, "to_slot": 5}]
        if "empty" in msg_lower or "clear" in msg_lower:
            return "Mock response: I see your inventory.", []

        return "Mock response: I see your inventory.", []
