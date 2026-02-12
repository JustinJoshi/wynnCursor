"""
Claude tool definitions for inventory sorting.
"""

SWAP_ITEMS_TOOL = {
    "name": "swap_items",
    "description": "Execute item swaps in the account bank. Call this with a list of swaps to move items. Each swap is {from_slot: int, to_slot: int}. Slot indices are 0-44 only (the 5 sortable rows of the bank; slots 45-53 are navigation and must not be used). Use this to physically rearrange items according to the user's request.",
    "input_schema": {
        "type": "object",
        "properties": {
            "swaps": {
                "type": "array",
                "description": "List of swap operations",
                "items": {
                    "type": "object",
                    "properties": {
                        "from_slot": {"type": "integer", "description": "Source slot index"},
                        "to_slot": {"type": "integer", "description": "Destination slot index"},
                    },
                    "required": ["from_slot", "to_slot"],
                },
            }
        },
        "required": ["swaps"],
    },
}

GET_INVENTORY_TOOL = {
    "name": "get_inventory",
    "description": "Get the current enriched account bank state. Use this if you need to see the full bank page again (e.g. after swaps or if context was unclear).",
    "input_schema": {
        "type": "object",
        "properties": {},
    },
}
