"""
Load and index Wynntils item databases by customModelData.
Provides O(1) lookup for enriching inventory with full item details.
"""

import logging
from pathlib import Path
from typing import Any

import orjson
from pydantic import BaseModel

logger = logging.getLogger(__name__)


class ItemInfo(BaseModel):
    """Minimal item info for sorting context - full raw data preserved."""

    name: str
    rarity: str = "normal"
    type: str = "misc"
    level: int = 0
    weapon_type: str | None = None
    armour_type: str | None = None
    accessory_type: str | None = None
    requirements: dict[str, Any] = {}
    identifications: dict[str, Any] = {}
    raw: dict[str, Any] = {}

    class Config:
        extra = "allow"


class ItemDatabase:
    """Indexes Wynntils gear and ingredients by customModelData."""

    def __init__(self, cache_path: Path):
        self.by_cmd: dict[int, ItemInfo] = {}
        self._load_databases(cache_path)

    def _load_databases(self, cache_path: Path) -> None:
        cache = Path(cache_path).expanduser().resolve()

        gear_file = cache / "dataStaticGear"
        if gear_file.exists():
            try:
                with open(gear_file, "rb") as f:
                    data = orjson.loads(f.read())
                self._index_gear(data)
                logger.info("Loaded %d gear items from dataStaticGear", len(data))
            except Exception as e:
                logger.error("Failed to load dataStaticGear: %s", e)

        ingredients_file = cache / "dataStaticIngredients"
        if ingredients_file.exists():
            try:
                with open(ingredients_file, "rb") as f:
                    data = orjson.loads(f.read())
                self._index_ingredients(data)
                logger.info("Loaded %d ingredients from dataStaticIngredients", len(data))
            except Exception as e:
                logger.error("Failed to load dataStaticIngredients: %s", e)

        logger.info("Total indexed items: %d", len(self.by_cmd))

    def _extract_cmd(self, item_data: dict) -> int | None:
        try:
            if not isinstance(item_data, dict):
                return None
            icon = item_data.get("icon")
            if not isinstance(icon, dict):
                return None
            value = icon.get("value")
            if not isinstance(value, dict):
                return None
            cmd_obj = value.get("customModelData")
            if not isinstance(cmd_obj, dict):
                return None
            range_dispatch = cmd_obj.get("rangeDispatch", [])
            if range_dispatch and range_dispatch[0] is not None:
                return int(range_dispatch[0])
        except (TypeError, ValueError, KeyError):
            pass
        return None

    def _index_gear(self, data: dict[str, Any]) -> None:
        for name, item_data in data.items():
            if not isinstance(item_data, dict):
                continue
            cmd = self._extract_cmd(item_data)
            if cmd is None:
                continue

            reqs = item_data.get("requirements") or {}
            ids = item_data.get("identifications") or {}
            if not isinstance(reqs, dict):
                reqs = {}
            if not isinstance(ids, dict):
                ids = {}

            # Flatten identifications for easier Claude consumption
            flat_ids: dict[str, Any] = {}
            for k, v in ids.items():
                if isinstance(v, dict) and "raw" in v:
                    flat_ids[k] = v["raw"]
                elif isinstance(v, (int, float)):
                    flat_ids[k] = v

            info = ItemInfo(
                name=name,
                rarity=item_data.get("rarity", "normal"),
                type=item_data.get("type", "misc"),
                level=item_data.get("level", 0) or reqs.get("level", 0),
                weapon_type=item_data.get("weaponType"),
                armour_type=item_data.get("armourType"),
                accessory_type=item_data.get("accessoryType"),
                requirements=reqs,
                identifications=flat_ids,
                raw=item_data,
            )
            self.by_cmd[cmd] = info

    def _index_ingredients(self, data: dict[str, Any]) -> None:
        for name, item_data in data.items():
            if not isinstance(item_data, dict):
                continue
            cmd = self._extract_cmd(item_data)
            if cmd is None:
                continue
            if cmd in self.by_cmd:
                continue  # gear takes precedence

            reqs = item_data.get("requirements", {})
            info = ItemInfo(
                name=name,
                rarity="normal",
                type=item_data.get("type", "ingredient"),
                level=reqs.get("level", 0),
                requirements=reqs,
                identifications={},
                raw=item_data,
            )
            self.by_cmd[cmd] = info

    def lookup(self, custom_model_data: int) -> ItemInfo | None:
        return self.by_cmd.get(custom_model_data)

    def enrich_slots(self, slots: list[dict]) -> list[dict]:
        """Add full item details to each slot for Claude context."""
        enriched = []
        for slot in slots:
            copy = dict(slot)
            cmd = slot.get("customModelData")
            if cmd is not None:
                info = self.lookup(int(cmd))
                if info:
                    copy["enriched"] = info.model_dump(exclude={"raw"})
                else:
                    copy["enriched"] = None
            else:
                copy["enriched"] = None
            enriched.append(copy)
        return enriched
