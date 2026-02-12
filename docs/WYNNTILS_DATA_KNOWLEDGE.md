# Wynntils Data Structure & Environment Knowledge

## System Environment
- **OS**: Arch Linux
- **Minecraft Launcher**: MultiMC
- **Minecraft Version**: 1.21.11
- **Mod Loader**: Fabric
- **Instance Path**: `~/.local/share/multimc/instances/1.21.11/.minecraft/`
- **Wynntils Version**: 4.0.0-beta.3-fabric+MC-1.21.11
- **Wynntils Data Path**: `~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/`

## Wynntils Directory Structure

```
wynntils/
├── backups/           # Config/data backups with timestamps
├── cache/            # Static game data (item databases, etc.)
├── config/           # User configuration and settings
├── lootruns/         # Lootrun-specific data
├── secrets/          # Authentication data (master_key)
├── storage/          # Player-specific data
├── translationcache/ # Translation files
└── updates/          # Update-related files
```

## Critical Data Files

### 1. Item Databases (cache/)
**Location**: `~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/cache/`

#### dataStaticGear (2.9MB)
- **Purpose**: Complete Wynncraft gear database
- **Format**: Single-line JSON object
- **Contains**: All weapons, armor, accessories with full stats
- **Key for matching**: `icon.value.customModelData.rangeDispatch[0]`

**Structure Example**:
```json
{
  "Item Name": {
    "rarity": "legendary",
    "type": "weapon",
    "weaponType": "bow",
    "armourType": "chestplate",  // for armor
    "accessoryType": "ring",      // for accessories
    "level": 96,
    "attackSpeed": "normal",
    "averageDps": 820,
    "powderSlots": 3,
    "requirements": {
      "level": 96,
      "classRequirement": "archer",
      "strength": 45,
      "dexterity": 45,
      "intelligence": 0,
      "defence": 45,
      "agility": 20
    },
    "icon": {
      "format": "attribute",
      "value": {
        "customModelData": {
          "rangeDispatch": [1674]  // UNIQUE IDENTIFIER FOR MATCHING
        },
        "id": "minecraft:potion",
        "name": "bow.multi3"
      }
    },
    "base": {
      "baseHealth": 100,
      "baseDamage": {"min": 100, "max": 120, "raw": 100},
      "baseFireDamage": {"min": 190, "max": 310, "raw": 190}
    },
    "identifications": {
      "healthRegen": {"min": 10, "max": 20, "raw": 15},
      "manaRegen": 10,
      "lifeSteal": {"min": 100, "max": 200, "raw": 150},
      "walkSpeed": {"min": 5, "max": 10, "raw": 8},
      "xpBonus": {"min": 10, "max": 20, "raw": 15}
      // ... many more stat modifiers
    },
    "majorIds": {
      "Major ID Name": "Description HTML"
    },
    "internalName": "A16-L31 Handheld Mortar",
    "dropRestriction": "never"
  }
}
```

#### dataStaticIngredients (836KB)
- **Purpose**: Crafting ingredients database
- **Format**: Same as gear
- **Structure**: Similar to gear but with ingredient-specific properties

**Additional Properties**:
```json
{
  "Ingredient Name": {
    "tier": 2,
    "type": "ingredient",
    "requirements": {
      "level": 90,
      "skills": ["armouring", "weaponsmithing", "woodworking"]
    },
    "ingredientPositionModifiers": {
      "above": 0,
      "left": 0,
      "right": 0,
      "under": 0,
      "touching": 0,
      "not_touching": 0
    },
    "itemOnlyIDs": {
      "durabilityModifier": -98000,
      "strengthRequirement": 0,
      "dexterityRequirement": -12,
      // ... requirement modifiers
    },
    "consumableOnlyIDs": {
      "charges": 0,
      "duration": 0
    }
  }
}
```

### 2. Player Storage (storage/)
**Location**: `~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/storage/808384b82ac74ee394ac96bd9e7ed2f4.data.json`

**Note**: Character ID `bb3bf6fa` represents the player's character.

**Structure**:
```json
{
  "service.itemRecord.savedItems": [
    {
      "base64": "AAABAAJGbHVtbW94AAMHAQEuEh6mBG8YMi4JRVVNHFMSHH093gJMIR1oBAIA/w==",
      "categories": ["Uncategorized"],
      "itemStack": {
        "id": "minecraft:leather_leggings",
        "count": 1,
        "components": {
          "minecraft:custom_model_data": {
            "floats": [8.0]  // MATCHING KEY
          },
          "minecraft:unbreakable": {}
        }
      }
    }
  ],
  "model.bank.customAccountBankPageCustomizations": { /* bank metadata */ },
  "model.aspect.ownedAspects": { /* owned aspects */ },
  // ... other player data
}
```

**Important Notes**:
- `service.itemRecord.savedItems` contains ONLY manually saved items (favorites)
- **Does NOT contain real-time inventory data**
- Bank customizations are metadata only, not actual contents
- Files do NOT update in real-time during gameplay

### 3. Configuration (config/)
**Location**: `~/.local/share/multimc/instances/1.21.11/.minecraft/wynntils/config/808384b82ac74ee394ac96bd9e7ed2f4.conf.json`

Contains Wynntils settings, feature toggles, UI positions, etc. Not relevant for inventory sorting.

## Item Matching Strategy

### Primary Matching Method: customModelData

**In Database**:
```json
"icon": {
  "value": {
    "customModelData": {
      "rangeDispatch": [1674]
    }
  }
}
```

**In Minecraft ItemStack** (from NBT/components):
```json
"components": {
  "minecraft:custom_model_data": {
    "floats": [1674.0]
  }
}
```

**Matching Algorithm**:
1. Extract `customModelData` value from ItemStack
2. Look up in gear/ingredient database by this value
3. Retrieve full item properties

### Available Item Properties for Sorting

**Basic Properties**:
- `rarity`: normal, unique, rare, set, legendary, fabled, mythic
- `type`: weapon, armour, accessory, ingredient
- `weaponType`: bow, wand, spear, dagger, relik
- `armourType`: helmet, chestplate, leggings, boots
- `accessoryType`: ring, bracelet, necklace
- `level`: minimum level requirement
- `attackSpeed`: superSlow, verySlow, slow, normal, fast, veryFast, superFast
- `averageDps`: calculated damage per second
- `powderSlots`: 0-3+

**Requirements**:
- `level`: level requirement
- `classRequirement`: archer, mage, warrior, assassin, shaman
- `strength`, `dexterity`, `intelligence`, `defence`, `agility`: stat requirements

**Identifications (stats)**:
- Health: `healthRegen`, `rawHealth`, `baseHealth`
- Mana: `manaRegen`, `manaSteal`, `rawMaxMana`
- Damage: `mainAttackDamage`, `spellDamage`, element-specific damages
- Defense: element-specific defenses, `reflection`, `thorns`
- Movement: `walkSpeed`, `sprint`, `jumpHeight`
- Loot/XP: `lootBonus`, `xpBonus`, `stealing`, `emeraldStealing`
- Attack: `rawAttackSpeed`, `rawMainAttackDamage`
- Spell costs: `1stSpellCost`, `2ndSpellCost`, `3rdSpellCost`, `4thSpellCost`
- Combat: `lifeSteal`, `poison`, `exploding`, `weakenEnemy`
- ... and many more (50+ possible identification types)

## Data Access Patterns

### What We CAN Access:
✅ Complete item database with all stats (static, loaded once)
✅ Player configuration and settings
✅ Manually saved favorite items

### What We CANNOT Access via Files:
❌ Real-time inventory contents
❌ Current equipped items
❌ Bank contents
❌ Container/chest contents

### Solution: Fabric Mod Integration
Since real-time data is not in files, we need a Fabric companion mod to:
1. Hook into Minecraft's inventory system
2. Read ItemStack data from containers
3. Extract `customModelData` from components
4. Export inventory state to file or HTTP endpoint
5. Listen for sorting commands
6. Execute item swaps internally (no mouse control needed)

## Wynncraft-Specific Context

**Server**: Multiplayer server (Wynncraft)
- No local playerdata files (server-side storage)
- Client-side: only Wynntils caching and preferences
- Resource packs from server in `server-resource-packs/`

**Item System**:
- Items are custom Wynncraft items, not vanilla Minecraft
- Visual appearance controlled by `customModelData`
- Stats parsed and displayed by Wynntils mod
- Item tooltips show full stats in-game

**Character System**:
- Multiple characters possible (character ID: `bb3bf6fa`)
- Class-restricted items (archer, mage, warrior, assassin, shaman)
- Level-based progression (items have level requirements)

## Technical Constraints

### Wayland vs X11
- System uses Wayland or X11 (need to check `$XDG_SESSION_TYPE`)
- Mouse control libraries need appropriate support
- Mod-based item swapping avoids this issue entirely

### File Access
- All Wynntils files are in user directory (no special permissions needed)
- Files are JSON (easy parsing)
- Large files (2.9MB gear DB) need efficient loading/indexing

### Mod Development
- Fabric mod for Minecraft 1.21.11
- Need to use Fabric API
- Can access Wynntils' classes (it's already loaded)
- Gradle build system

## Key Design Decisions

### Option A: Vision-Based (Not Recommended)
- Screenshot inventory
- Match items visually using customModelData
- Control mouse to move items
- Issues: Wayland compatibility, speed, reliability

### Option B: Mod-Based (Recommended)
- Fabric companion mod exports inventory state
- Python app calculates sorting
- Mod executes item swaps internally
- Advantages: Fast, reliable, no mouse control issues

## Summary for Implementation

**Data Flow**:
1. Load `dataStaticGear` and `dataStaticIngredients` at startup (Python)
2. Index by `customModelData` for O(1) lookups
3. Companion mod reads inventory → exports with customModelData values
4. Python matches items, applies sorting rules
5. Python sends sorting commands to mod
6. Mod executes item swaps instantly

**No Need For**:
- OCR or complex computer vision
- Parsing base64 item encodings
- Mouse automation (if using mod approach)
- Real-time file monitoring

**Core Technology**:
- Python for sorting logic and GUI
- Fabric mod (Java) for Minecraft integration
- JSON for data exchange
- Anthropic API for AI-powered sorting (optional)
