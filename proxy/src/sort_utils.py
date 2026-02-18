"""
Shared utilities for converting target_order permutations to swap sequences.
Used by both ClaudeClient and OllamaClient.
"""

import re


def _strip_minecraft_formatting(text: str) -> str:
    """Remove § color codes from Minecraft display names."""
    return re.sub(r"§.", "", text) if text else ""


def format_sort_order_message(
    target_order: list[int],
    enriched_slots: list[dict],
    criteria: str = "Sorted",
    max_items: int = 15,
) -> str:
    """
    Build a plain-language message listing the sort order for MC chat.
    criteria: e.g. "Sorted alphabetically (A-Z)" or "Sorted by rarity"
    """
    if len(enriched_slots) < 45 or len(target_order) < 45:
        return criteria + "."

    order_names = []
    for i in range(min(45, len(target_order))):
        src = target_order[i]
        if src < len(enriched_slots):
            slot = enriched_slots[src]
            if slot.get("customModelData") is not None:
                raw = slot.get("displayName") or (slot.get("enriched") or {}).get("name") or "?"
                name = _strip_minecraft_formatting(str(raw)).strip()
                order_names.append(name)

    if not order_names:
        return criteria + "."

    # Build list: "1. ItemA, 2. ItemB, ..." - truncate if too long for MC chat
    parts = [f"{i + 1}. {n}" for i, n in enumerate(order_names[:max_items])]
    list_str = ", ".join(parts)
    if len(order_names) > max_items:
        list_str += f", ... ({len(order_names)} total)"
    return f"{criteria}. Order: {list_str}"


def validate_message_coverage(message: str, enriched_slots: list[dict]) -> list[str]:
    """
    Return non-empty slot item names that are not explicitly present in the message.
    Uses simple case-insensitive substring matching with multiplicity checks.
    """
    msg_lower = (message or "").lower()
    required_names: list[str] = []
    for slot in enriched_slots[:45]:
        if slot.get("customModelData") is None:
            continue
        raw = slot.get("displayName") or (slot.get("enriched") or {}).get("name") or ""
        name = _strip_minecraft_formatting(str(raw)).strip()
        if name:
            required_names.append(name)

    remaining_mentions: dict[str, int] = {}
    missing: list[str] = []
    for name in required_names:
        key = name.lower()
        if key not in remaining_mentions:
            remaining_mentions[key] = msg_lower.count(key)
        if remaining_mentions[key] <= 0:
            missing.append(name)
        else:
            remaining_mentions[key] -= 1
    return missing


def normalize_target_order(target_order: list) -> list[int] | None:
    """Validate target_order as an exact permutation of 0..44."""
    if not isinstance(target_order, list) or len(target_order) != 45:
        return None

    used_sources = set()
    result = []
    for src in target_order:
        if not isinstance(src, (int, float)) or src < 0 or src > 44 or src in used_sources:
            return None
        result.append(int(src))
        used_sources.add(int(src))
    if len(used_sources) != 45:
        return None
    return result


def repair_target_order(raw_target_order: object, enriched_slots: list[dict]) -> tuple[list[int] | None, list[str]]:
    """
    Best-effort repair for malformed target_order values before strict normalization.
    Returns (candidate_list_or_none, warnings).
    """
    _ = enriched_slots  # Reserved for future slot-aware repair heuristics.
    if raw_target_order is None:
        return None, []
    if not isinstance(raw_target_order, list):
        return None, [f"target_order is {type(raw_target_order).__name__}, expected list"]
    if len(raw_target_order) == 0:
        return None, ["target_order is empty"]

    warnings: list[str] = []
    full_set = set(range(45))
    used: set[int] = set()
    result: list[int] = []
    duplicate_positions: list[int] = []

    for idx, src in enumerate(raw_target_order):
        if not isinstance(src, (int, float)):
            duplicate_positions.append(idx)
            continue
        value = int(src)
        if value < 0 or value > 44 or value in used:
            duplicate_positions.append(idx)
            continue
        used.add(value)
        result.append(value)

    missing = sorted(full_set - used)
    if len(raw_target_order) < 45:
        warnings.append(f"target_order length {len(raw_target_order)} < 45, filling {45 - len(raw_target_order)} slots")
    if len(raw_target_order) > 45:
        warnings.append(f"target_order length {len(raw_target_order)} > 45, trimming extras")
    if duplicate_positions:
        warnings.append(
            f"target_order had {len(duplicate_positions)} invalid/duplicate entries at positions {duplicate_positions[:8]}"
        )

    # Fill all invalid/duplicate holes plus any truncation gaps with missing indices.
    result.extend(missing)
    if len(result) > 45:
        result = result[:45]

    if len(result) != 45:
        return None, warnings + [f"repair produced invalid length {len(result)}"]

    return result, warnings


def pin_empty_slots(target_order: list[int], enriched_slots: list[dict]) -> list[int]:
    """
    Keep empty slots stable: if source and target are both empty, force identity mapping.
    This reduces pointless air<->air movement while preserving item placement intent.
    """
    n = min(45, len(target_order), len(enriched_slots))
    if n <= 0:
        return target_order

    result = list(target_order)
    empty_slots = {
        i for i in range(n)
        if enriched_slots[i].get("customModelData") is None
    }

    for target in range(n):
        source = result[target]
        if target in empty_slots and source in empty_slots:
            result[target] = target

    return result


def permutation_cycle_stats(target_order: list[int]) -> tuple[int, int]:
    """Return (cycle_count, largest_cycle_length) for a permutation."""
    n = len(target_order)
    if n == 0:
        return 0, 0

    inv = [0] * n
    for i in range(n):
        inv[target_order[i]] = i

    visited = [False] * n
    cycle_count = 0
    largest_cycle = 1

    for start in range(n):
        if visited[start]:
            continue
        cycle_len = 0
        idx = start
        while not visited[idx]:
            visited[idx] = True
            cycle_len += 1
            idx = inv[idx]
        if cycle_len > 1:
            cycle_count += 1
            largest_cycle = max(largest_cycle, cycle_len)

    return cycle_count, largest_cycle


def permutation_to_swaps(target_order: list[int]) -> list[dict]:
    """
    target_order[i] = current slot of item that should end up in slot i.
    Compute inverse: inv[s] = slot where item from s should go.
    Decompose inv into cycles. For each cycle, swap (cycle[0], cycle[i]) for i=1..k-1.
    """
    n = len(target_order)
    inv = [0] * n
    for i in range(n):
        inv[target_order[i]] = i

    swaps = []
    visited = [False] * n

    for start in range(n):
        if visited[start]:
            continue
        cycle = []
        idx = start
        while not visited[idx]:
            visited[idx] = True
            cycle.append(idx)
            idx = inv[idx]
        if len(cycle) <= 1:
            continue
        for i in range(1, len(cycle)):
            swaps.append({"from_slot": cycle[0], "to_slot": cycle[i]})

    return swaps
